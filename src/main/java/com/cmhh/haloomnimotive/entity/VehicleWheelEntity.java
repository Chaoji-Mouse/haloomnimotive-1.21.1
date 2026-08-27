package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

// Generic wheel-physics vehicle entity (haloomnimotive:vehicle_wheel). Its appearance and physics
// are driven by the content-pack registry (see docs/architecture.md §4): the synced `vehicle` id
// resolves to a base part (drives the main GeoModel and gates the wheel physics) plus layered parts
// (wheel/engine/turret/... rendered on the base's bones). A bare/unknown vehicle is a static
// placeholder (placeholder model, no physics, not drivable). The wheel physics itself is the early
// S1-2 driving physics (see docs/physics.md): W/S accelerate & brake, A/D steer with a fixed turn
// radius, lateral-G drift, gravity + vanilla maxUpStep 2-block climbing. Physics run server-side
// only; the driver's client predicts, others follow synced position/yaw.
public class VehicleWheelEntity extends Entity implements GeoEntity {
    // --- Physics constants (docs/physics.md) ---
    private static final double DT = 1.0 / 20.0;           // seconds per tick
    private static final double MAX_SPEED = 100.0 / 3.6;   // 100 km/h = 27.78 m/s
    private static final double ACCEL = 2.5;               // m/s^2 (W)
    private static final double BRAKE = 8.0;               // m/s^2 (S)
    private static final double NATURAL_DECEL = 2.5;       // m/s^2 (no input)
    private static final double REVERSE_MAX_SPEED = 10.0;  // m/s, reverse gear cap (~36 km/h)
    private static final double REVERSE_ACCEL = 2.0;       // m/s^2, S accelerates backward
    private static final double REVERSE_BRAKE = 6.0;       // m/s^2, W brakes the reverse
    private static final double REVERSE_ENTER_SPEED = 0.5; // m/s, below this holding S starts reversing
    private static final double TURN_RADIUS = 8.0;         // m at full lock (below cap)
    private static final double OMEGA_CAP = 2.0;           // rad/s
    private static final double DRIFT_MIN_OMEGA = 1.5;     // rad/s, floor for the drift target yaw rate (kills low-speed understeer)
    private static final double DRIFT_FLOOR_START = 4.0;   // m/s: the drift min-omega floor starts ramping in at this speed
    private static final double DRIFT_FLOOR_FULL = 9.0;    // m/s: the drift min-omega floor is fully active at this speed (~drift entry)
    private static final double STOP_DRIFT_SPEED = 0.5;    // m/s: below this the drift ends (vehicle effectively stopped)
    private static final double DRIFT_STEER_INERTIA = 6.5;   // 1/s, yaw rate follows input during a drift at FULL slide (with-turn fine-tune); lower = inward steering at big slide is less eager (over-rotate less)
    private static final double DRIFT_COUNTER_RESISTANCE = 2.0; // 1/s, counter-steer resistance at full slide angle (unchanged feel)
    private static final double DRIFT_LOW_INERTIA_RESPONSE = 30.0; // 1/s, drift-model response at ~0 slide angle (eases the gripped->drift transition; lower = less eager to swing into a big slide)
    private static final double DRIFT_SMALL_RAMP_RATE = 2.0;    // rad/s^2, small-angle drift WITH-TURN steering ramp (duller than gripped 3.0 so a drift can't whip into a big slide)
    private static final double DRIFT_SMALL_COUNTER_RAMP = 2.0; // rad/s^2, small-angle drift COUNTER-steer ramp (duller in both directions)
    private static final double DRIFT_COUNTER_FULL_ANGLE = 30.0; // degrees of slide at which the drift inertia reaches its full DRIFT_STEER_INERTIA / DRIFT_COUNTER_RESISTANCE
    private static final double INERTIA_SPEED_SCALE = 0.12;  // per m/s: drift inertia grows with speed
    private static final double TURN_DRAG_COEFF = 0.06;      // turning bleeds speed: decel = coeff × speed × |yawRate| (gripped + drift; not massScaled, grip decel is mass-independent)
    private static final double STEER_RAMP_RATE = 3.0;       // rad/s^2, linear steering-rate ramp (gripped, no instant lock)
    private static final double STEER_COUNTER_RAMP_RATE = 3.0; // rad/s^2, ramp when counter-steering (wheel not back to center yet; same as base for now, tunable separately)
    private static final double GRAVITY = 9.81;            // m/s^2
    private static final double DRIFT_G_ENTER = 1.0;       // grip limit: steering lateral G needed to start a drift (~25 km/h with R=5)
    private static final double SLIP_DECAY_RATE = 0.8;     // 1/s, accumulated steering load bleeds off when the wheel is released (slow: rapid taps keep it climbing)
    private static final double SLIP_CAP = 4.0;            // G, clamp on the accumulated steering load
    private static final double DRIFT_MIN_TIME = 0.4;      // s, a fresh drift cannot exit until the slide has had time to develop
    private static final double DRIFT_G_EXIT = 0.4;        // slide-based G below which a drift ends
    private static final double DRIFT_SLIDE_FULL_G_DEG = 50.0; // slide angle that counts as 1.0 slide-G
    private static final double GRIP_RECOVERY = 3.0;       // 1/s, exponential ease rate for realigning the velocity direction to the heading after a drift
    private static final double STEP_HEIGHT = 2.0;         // max obstacle height auto-stepped (vanilla maxUpStep)

    // --- Model animation (client-side visuals, see docs/m12-animation.md) ---
    private static final double MODEL_SCALE = 5.0 / 68.0;  // model units -> blocks (z-extent ~68 units renders ~5 blocks, user-measured)
    private static final double WHEEL_HALF_X = 18.32 * MODEL_SCALE; // half-track from model pivot
    private static final double WHEEL_FRONT_Z = -30.2 * MODEL_SCALE; // front axle model pivot (blocks, - = front)
    private static final double WHEEL_REAR_Z = 32.8 * MODEL_SCALE;   // rear axle model pivot (blocks)
    private static final double WHEELBASE = WHEEL_REAR_Z - WHEEL_FRONT_Z; // front-rear axle distance (blocks)
    private static final double TRACK = 2.0 * WHEEL_HALF_X;           // left-right axle distance (blocks)
    // Local offsets of the 4 wheel locators (x = lateral half-track, z = longitudinal half-wheelbase),
    // +z = forward: 0=front-left, 1=front-right, 2=rear-left, 3=rear-right.
    private static final double[][] WHEEL_LOCAL = {
            {-WHEEL_HALF_X, +WHEELBASE / 2.0},
            {+WHEEL_HALF_X, +WHEELBASE / 2.0},
            {-WHEEL_HALF_X, -WHEELBASE / 2.0},
            {+WHEEL_HALF_X, -WHEELBASE / 2.0},
    };
    private static final double WHEEL_RADIUS = 0.7;                   // blocks, effective rolling radius for the spin (larger = slower spin; user found 0.5 too fast, tune visually)
    private static final float STEER_SMOOTH_RATE = 8.0f;              // 1/s, front-wheel visual steer follow rate
    private static final double TILT_RATE = 4.0;                      // 1/s, visual pitch/roll smoothing
    private static final double MAX_TILT = 45.0;                      // degrees, clamp for visual pitch/roll
    private static final double TILT_DEG_PER_G = 6.0;                 // degrees of body lean per g of acceleration (user-specified 6°/g)
    private static final double TILT_RAY_RANGE = 8.0;                 // blocks, downward raycast range below the locator

    // --- Vehicle dimensions (blocks; the ~6 block long model overhangs the square box, tune in-game) ---
    public static final float WIDTH = 2.0f;   // square collision footprint side (user changed 2.6 -> 2)
    public static final float HEIGHT = 2.2f;  // collision height
    private static final double MAX_FALL_SPEED = 15.0; // m/s, terminal fall velocity (off ledges)

    // --- Mass & weight scaling (data-driven from the resolved chassis, see docs/m12datasample.md) ---
    // All force-driven accelerations scale as a = F/m with the vehicle's mass: the accel constants
    // above are the reference values at REF_MASS. Heavier -> weaker accel/brake/reverse, shorter
    // coast, and more yaw inertia + counter-steer resistance (harder to throw around). The lateral
    // grip limit in G does NOT scale (mu*N cancels m*v^2/R), so the drift-entry threshold stays
    // mass-independent.
    private static final double REF_MASS = 3000.0;  // kg, reference mass the accel constants were tuned for
    private double mass = REF_MASS;                 // kg, final = base + attachments

    public double getMass() {
        return this.mass;
    }

    public void setMass(double mass) {
        this.mass = Math.max(0.1, mass);
    }

    // a = F/m: effective acceleration for the current mass (tuned constants are at REF_MASS).
    private double massScaled(double baseAccel) {
        return baseAccel * REF_MASS / this.mass;
    }

    // --- Data-driven chassis attributes (set on resolve, defaults = the m12-tuned constants) ---
    private double turnRadius = TURN_RADIUS;   // m, from the chassis "turning radius"
    private float maxHealth = MAX_HEALTH;      // HP, base + attachments
    private double lockTriggerRatio = 0.5;     // "high-speed steering lock" trigger (fraction of max speed)
    private double lockMaxRatio = 0.7;         // lock retained at max speed
    private double reliability = 0.0;          // damage reduction (fraction, can be negative)

    // Full-lock front-wheel visual angle, from the chassis turning radius (bicycle model).
    private float steerMaxDeg() {
        return (float) Math.toDegrees(Math.atan(WHEELBASE / this.turnRadius));
    }

    // Speed damping factor for the steering: 1.0 below the lock trigger speed, linearly down to
    // `lockMaxRatio` at max speed (chassis "high-speed steering lock"). Applied to the steering INPUT
    // ramp AND the max steering rate (omega cap), so a fast car both steers to lock more slowly and
    // reaches a smaller max lock.
    private double steerSpeedDamp() {
        double t = Mth.clamp((this.speed - MAX_SPEED * this.lockTriggerRatio)
                / (MAX_SPEED * this.lockTriggerRatio), 0.0, 1.0);
        return 1.0 - (1.0 - this.lockMaxRatio) * t;
    }

    // Steering ramp damping: the faster the car, the slower it reaches full lock (see steerSpeedDamp).
    // Applied to the steering INPUT ramps only; releasing returns at the base rate.
    private double speedScaledSteerRamp(double baseRamp) {
        return baseRamp * this.steerSpeedDamp();
    }

    // --- Health (S1-2: collision damage only; no attack damage, no knockback, no damage resistance) ---
    public static final float MAX_HEALTH = 100.0f;               // vehicle HP (HUD uses hud/hp0-28)
    private static final double COLLISION_DAMAGE_THRESHOLD = 4.0; // m/s impact below which a hit does no damage
    private static final double COLLISION_DAMAGE_COEFF = 2.0;     // HP lost per m/s above the threshold
    private float health = MAX_HEALTH;                           // current HP

    // --- Physics state (server-side) ---
    private double speed;        // m/s along the velocity direction
    private float velocityYaw;   // horizontal direction of travel (degrees)
    private double yawRate;      // rad/s, heading angular velocity (steering inertia)
    private boolean drifting;    // grip lost, sliding
    private boolean recovering;  // realigning velocity toward heading after a drift
    private double slip;         // G, accumulated steering load for drift entry (builds while steering, decays on release)
    private double driftTimer;   // s, time since the drift started (minimum-duration gate before slide-based exit)
    private boolean reversing;   // reverse gear engaged (S while stopped)
    private double fallSpeed;    // m/s, downward when airborne
    private boolean wasLocallyControlled; // client-only: previous isControlledByLocalInstance (for re-entry resync)

    // --- Remote position-lerp state (mirrors vanilla Boat; Entity has no lerp fields in 1.21.1) ---
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYRot;
    private double lerpXRot;

    // --- Wall collision state (see docs/physics.md §6) ---
    // While sliding along a wall (an obstacle taller than maxUpStep), the velocity is kept on the
    // wall plane (perpendicular component zeroed) and the gripped logic doesn't re-aim it into the
    // wall. wallSideX/Z record which side the wall is on (+1/-1), cleared when a probe finds the
    // wall is gone.
    private boolean wallSliding;
    private int wallSideX;
    private int wallSideZ;
    private boolean wasInCollision; // previous tick's horizontalCollision (rising edge = impact burst)

    // --- Placeholder appearance (no base part / unresolvable vehicle id) ---
    public static final ResourceLocation PLACEHOLDER_MODEL =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/vehicle_wheel.json");
    public static final ResourceLocation PLACEHOLDER_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/entity/vehicle_wheel.png");
    public static final ResourceLocation PLACEHOLDER_ANIMATION =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/vehicle_wheel.animation.json");

    // --- Synced data (server -> remote clients, for wheel animation without physics) ---
    // VEHICLE: the content-pack chassis id that drives appearance + physics ("" = bare placeholder).
    // PARTS: equipped attachments ({partType: appearanceId}), e.g. {wheel: "offroad"}.
    private static final EntityDataAccessor<String> VEHICLE = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> PARTS = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> STEER = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LAT_G = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LONG_G = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> REVERSING = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);

    // --- Animation state (client-side visuals; see docs/m12-animation.md) ---
    private float wheelAngle;        // rad, accumulated wheel spin (from speed)
    private float prevWheelAngle;    // rad, for partial-tick interpolation
    private float steerAngle;        // degrees, front-wheel visual steering
    private float prevSteerAngle;    // degrees, for partial-tick interpolation
    private float visualPitch;       // degrees, client-side total tilt (terrain + G-force), nose up/down
    private float visualRoll;        // degrees, client-side total tilt (terrain + G-force), lean
    private float prevVisualPitch;   // degrees, for partial-tick interpolation
    private float prevVisualRoll;    // degrees, for partial-tick interpolation

    // --- Client-side damage camera kick (local driver): on damage the view smoothly rotates to a
    // random offset then smoothly rotates back (sin curve). Set in updateVisualState. ---
    private static final int KICK_TOTAL_TICKS = 16; // ~0.8s: 8 ticks out, 8 ticks back
    private float prevHealthClient = -1.0f; // last tick's synced HP (damage detection)
    private int kickTicks;                  // progress through the kick animation
    private double kickTargetYaw;           // random peak yaw offset (degrees)
    private double kickTargetPitch;         // random peak pitch offset (degrees)
    private double kickTargetRoll;          // random peak roll offset (degrees)

    // --- Client-side driver camera (smoothly follows the velocity direction with a free-look
    // offset; see HaloOmniMotiveClient) ---
    private double followYaw = Double.NaN; // smoothed velocity yaw (catches up, no snap)
    private float cameraYaw = Float.NaN;   // camera yaw last applied (player yRot)
    private float cameraPitch = Float.NaN; // camera pitch last seen (mouse-move detection)
    private double lookOffset;             // player's free-look offset from followYaw
    private int cameraIdleTicks;           // ticks since the mouse last moved

    // --- G-force state (physics-derived, for 10°/g body lean; see docs/m12-animation.md) ---
    private double signedLatG;       // signed lateral acceleration in g (speed * yawRate / g)
    private double longG;            // longitudinal acceleration in g (dSpeed/dt / g), + = accel / - = decel
    private double prevSpeed;        // m/s, previous tick speed (for longitudinal G)

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public VehicleWheelEntity(EntityType<? extends VehicleWheelEntity> type, Level level) {
        super(type, level);
    }

    // --- GeckoLib (no animation controllers; wheel spin is procedural in VehicleWheelModel) ---
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    // --- Synced data / save ---
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // speed / steer are set server-side every tick so remote clients can animate the wheel
        // spin and front-wheel steering without running the physics locally (see docs/m12-animation.md).
        builder.define(VEHICLE, "");
        builder.define(PARTS, new CompoundTag());
        builder.define(SPEED, 0.0F);
        builder.define(STEER, 0.0F);
        builder.define(LAT_G, 0.0F);
        builder.define(LONG_G, 0.0F);
        builder.define(REVERSING, false);
        builder.define(HEALTH, MAX_HEALTH);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // Server-side, before the first tick; synced to clients on spawn.
        this.entityData.set(VEHICLE, tag.getString("vehicle"));
        if (tag.contains("parts")) {
            this.entityData.set(PARTS, tag.getCompound("parts"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("vehicle", this.entityData.get(VEHICLE));
        if (!this.entityData.get(PARTS).isEmpty()) {
            tag.put("parts", this.entityData.get(PARTS));
        }
    }

    // --- Vehicle resolution (synced id + parts -> content-pack registry -> appearance + physics) ---
    private String resolvedVehicleId = "";
    private Map<String, String> resolvedParts = Map.of();
    private ResolvedVehicle resolvedVehicle;

    public void setVehicleId(String id) {
        this.entityData.set(VEHICLE, id == null ? "" : id);
    }

    // Set the equipped attachments ({partType: appearanceId}); syncs to clients.
    public void setParts(Map<String, String> parts) {
        CompoundTag tag = new CompoundTag();
        if (parts != null) {
            for (Map.Entry<String, String> e : parts.entrySet()) {
                tag.putString(e.getKey(), e.getValue());
            }
        }
        this.entityData.set(PARTS, tag);
    }

    private static Map<String, String> readPartsFromTag(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return Map.of();
        }
        Map<String, String> parts = new LinkedHashMap<>();
        for (String key : tag.getAllKeys()) {
            parts.put(key, tag.getString(key));
        }
        return parts;
    }

    // Lazy resolution (identical on server and client - PackManager reads the same packs). Also
    // applies the resolved attributes (mass/health/turn radius/lock/reliability) to this instance.
    private ResolvedVehicle resolveVehicle() {
        String id = this.entityData.get(VEHICLE);
        Map<String, String> parts = readPartsFromTag(this.entityData.get(PARTS));
        if (this.resolvedVehicle == null || !id.equals(this.resolvedVehicleId) || !parts.equals(this.resolvedParts)) {
            boolean firstResolve = this.resolvedVehicle == null;
            this.resolvedVehicle = PackManager.resolve(id, parts);
            this.resolvedVehicleId = id;
            this.resolvedParts = parts;
            if (this.resolvedVehicle != null) {
                this.applyResolvedAttributes(this.resolvedVehicle);
                if (firstResolve) {
                    this.health = this.maxHealth; // a fresh vehicle starts at full HP
                    if (!this.level().isClientSide) {
                        this.entityData.set(HEALTH, this.health);
                    }
                }
            }
        }
        return this.resolvedVehicle;
    }

    // Copy the chassis + attachment aggregated attributes onto the instance fields used by physics
    // and rendering (both sides resolve, so the local driver's prediction uses them too).
    private void applyResolvedAttributes(ResolvedVehicle v) {
        this.mass = Math.max(0.1, v.mass());
        this.maxHealth = (float) Math.max(1.0, v.health());
        this.turnRadius = Math.max(0.5, v.base().turningRadius());
        this.lockTriggerRatio = v.base().lockTriggerRatio();
        this.lockMaxRatio = v.base().lockMaxRatio();
        this.reliability = v.reliability();
    }

    // True when the vehicle resolves to a chassis with the "vehicle_wheel" physics - only then do the
    // driving physics run. A bare/unknown vehicle is a static placeholder.
    public boolean hasPhysics() {
        ResolvedVehicle v = this.resolveVehicle();
        return v != null && v.hasPhysics();
    }

    // Resolved chassis appearance -> drives the entity's main GeoModel (VehicleWheelModel).
    public ResourceLocation getModelLocation() {
        ResolvedVehicle v = this.resolveVehicle();
        return v != null ? v.base().model() : PLACEHOLDER_MODEL;
    }

    public ResourceLocation getTextureLocation() {
        ResolvedVehicle v = this.resolveVehicle();
        return v != null ? v.base().texture() : PLACEHOLDER_TEXTURE;
    }

    public ResourceLocation getAnimationLocation() {
        ResolvedVehicle v = this.resolveVehicle();
        return v != null && v.base().animation() != null ? v.base().animation() : PLACEHOLDER_ANIMATION;
    }

    // Equipped attachment appearances (wheel, engine, turret, ...) rendered by VehiclePartLayer.
    public Map<String, PartAppearance> getEquippedParts() {
        ResolvedVehicle v = this.resolveVehicle();
        return v == null ? Map.of() : v.equippedParts();
    }

    public Map<String, AttachmentBinding> getBindings() {
        ResolvedVehicle v = this.resolveVehicle();
        return v == null ? Map.of() : v.bindings();
    }

    // The wheel 6-slot bone mapping (from the wheel attachment's binding), for the steering animation.
    public Map<String, String> getWheelBones() {
        ResolvedVehicle v = this.resolveVehicle();
        if (v == null) {
            return null;
        }
        for (AttachmentBinding b : v.bindings().values()) {
            if (b.wheelBones() != null) {
                return b.wheelBones();
            }
        }
        return null;
    }

    // --- Riding (single driver seat for S1-2) ---
    private boolean forceDismount; // allow a passenger off even while sneaking (vehicle destroyed)

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        // Only a vehicle with driving physics can be ridden; a bare placeholder is a static prop.
        return this.hasPhysics() && this.getPassengers().isEmpty() && passenger instanceof Player;
    }

    // Dismounting: the vanilla Shift-to-dismount (Player.rideTick -> wantsToStopRiding -> stopRiding
    // -> removeVehicle -> removePassenger) is blocked here so Shift no longer leaves the vehicle -
    // only the hold-J dismount (passenger NOT sneaking) or a forced eject (vehicle destroyed) does.
    // Runs on both the client and server copies, so the local player can't sneak-dismount either.
    private static final Field VEHICLE_FIELD = ObfuscationReflectionHelper.findField(Entity.class, "vehicle");

    @Override
    protected void removePassenger(Entity passenger) {
        if (!this.forceDismount && passenger.isShiftKeyDown()) {
            // removeVehicle() already nulled the passenger's vehicle reference; restore it so the
            // passenger stays mounted (getVehicle() keeps working on both sides - otherwise the
            // hold-J dismount can never trigger after a blocked Shift-dismount).
            try {
                VEHICLE_FIELD.set(passenger, this);
            } catch (IllegalAccessException e) {
                HaloOmniMotive.LOGGER.error("Failed to restore vehicle_wheel passenger vehicle reference", e);
            }
            return; // Shift pressed while riding: don't dismount
        }
        this.forceDismount = false;
        super.removePassenger(passenger);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return this.getFirstPassenger() instanceof LivingEntity living ? living : null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!this.level().isClientSide && this.hasPhysics()
                && this.getPassengers().isEmpty() && !player.isShiftKeyDown()) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return super.interact(player, hand);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        // Driver seat: on the vehicle's left half, closer to center. The renderer rotates the model
        // by (180 - yaw) while this attachment uses -yaw, so the local X sign is flipped relative to
        // the rendered model - +0.5 here places the seat on the model's left, near center.
        // Vec3.yRot takes radians and negated yaw (matches vanilla Boat).
        return new Vec3(0.5, this.cabinSeatHeight(), 0.0).yRot(-this.getYRot() * (float) (Math.PI / 180.0));
    }

    // Tune to the model's cabin height
    private double cabinSeatHeight() {
        return 0.9;
    }

    // --- Interaction flags ---
    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // Vanilla auto-step during move(): the collision step-up in Entity.collide lifts the vehicle
    // onto obstacles up to 2 blocks high when it is grounded and its forward movement is blocked.
    // Walls higher than STEP_HEIGHT cannot be climbed. (No custom teleport - this is how vanilla
    // entities step up slabs/stairs, just with a larger step for the vehicle.)
    @Override
    public float maxUpStep() {
        return (float) STEP_HEIGHT;
    }

    // Driving control flow uses the vanilla default isControlledByLocalInstance():
    // - The driver's client (controlling passenger is a LocalPlayer) is locally controlled: it runs
    //   its own prediction and sends ServerboundMoveVehiclePacket with fresh positions each tick.
    //   Server position packets are NOT applied to it (ClientPacketListener.handleMoveEntity skips
    //   locally-controlled entities), so prediction is the only mover - smooth, zero input latency.
    // - On the server it is NOT locally controlled (passenger is a ServerPlayer): the server runs the
    //   authoritative physics and ServerGamePacketListenerImpl.handleMoveVehicle re-anchors the server
    //   vehicle to the driver's predicted position each tick.
    // - Remote clients / parked vehicles are not locally controlled and follow the synced position.
    // (The previous "return false" override existed when the client did not predict and kept sending
    // stale spawn positions that pinned the vehicle - "only moved after dismount". Prediction now
    // sends fresh positions, so the override is removed.)

    // Collision box: default vanilla-style box from the EntityType's sized(width, height).
    // Square footprint, bottom at the entity position. (Previously a custom rectangular box
    // snapped to the nearest axis, which jumped orientation at 45-degree headings.)

    // --- Tick / physics ---
    @Override
    public void tick() {
        super.tick();
        this.tickLerp();
        if (this.level().isClientSide) {
            // The driver's client predicts the vehicle (isControlledByLocalInstance is true when the
            // controlling passenger is the local player), so it renders smoothly with zero input lag;
            // server position packets are skipped for it, so prediction is the only mover. Remote and
            // parked vehicles are not locally controlled and just follow the server's synced stream.
            // A placeholder (no resolvable vehicle / base part) is never mounted and has no physics,
            // so it only draws - no prediction, no visual-tilt raycasts.
            boolean controlled = this.hasPhysics() && this.isControlledByLocalInstance();
            if (controlled && !this.wasLocallyControlled) {
                // Re-entering control (player just mounted): while not locally controlled the physics
                // state was frozen, so re-sync from the synced authoritative values before resuming
                // prediction (otherwise the vehicle inherits its pre-dismount speed).
                this.syncPhysicsFromServer();
            }
            this.wasLocallyControlled = controlled;
            if (controlled) {
                this.runPhysicsAndMove();
            }
            if (this.hasPhysics()) {
                // Wheel spin / steering / terrain tilt are visuals: computed on every client instance
                // (driver from its predicted speed, remote from the synced speed/steer).
                this.updateVisualState();
            }
            return;
        }
        if (this.hasPhysics()) {
            this.runPhysicsAndMove();
        } else {
            this.placeholderTick();
        }
    }

    // Static-prop tick for a placeholder (no vehicle / no base part): only gravity + move() so the
    // prop falls and rests on the terrain. No driving physics and it can't be ridden.
    private void placeholderTick() {
        this.updateGravity();
        this.setDeltaMovement(0.0, -this.fallSpeed * DT, 0.0);
        this.move(MoverType.SELF, this.getDeltaMovement());
        if (this.verticalCollisionBelow) {
            this.fallSpeed = 0.0;
        }
    }

    // Re-initialize the client's physics state from the synced (server-authoritative) values when
    // resuming local prediction after the vehicle was a remote/parked entity. Only the local
    // driver's client runs this.
    private void syncPhysicsFromServer() {
        this.speed = this.entityData.get(SPEED);
        this.velocityYaw = this.getYRot();
        this.yawRate = 0.0;
        this.drifting = false;
        this.recovering = false;
        this.slip = 0.0;
        this.driftTimer = 0.0;
        this.wallSliding = false;
        this.wallSideX = 0;
        this.wallSideZ = 0;
        this.wasInCollision = false;
        this.fallSpeed = 0.0;
        this.health = this.entityData.get(HEALTH); // server-authoritative HP
    }

    // --- Remote position following (mirrors vanilla Boat) ---
    // While the vehicle is locally controlled the client predicts it (server position packets are
    // skipped). On dismount it becomes non-local, so the client starts receiving server positions -
    // the default Entity.lerpTo would INSTANTLY setPos (a visible teleport from the last predicted
    // spot to the server position). Buffering the target here + stepping toward it in tickLerp()
    // makes the transition (and remote viewing) smooth, like a vanilla boat.
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYRot = yRot;
        this.lerpXRot = xRot;
        this.lerpSteps = steps;
    }

    @Override
    public double lerpTargetX() {
        return this.lerpSteps > 0 ? this.lerpX : this.getX();
    }

    @Override
    public double lerpTargetY() {
        return this.lerpSteps > 0 ? this.lerpY : this.getY();
    }

    @Override
    public double lerpTargetZ() {
        return this.lerpSteps > 0 ? this.lerpZ : this.getZ();
    }

    // Move a fraction toward the buffered server target each tick (called from tick()).
    private void tickLerp() {
        if (this.isControlledByLocalInstance()) {
            this.lerpSteps = 0;
            this.syncPacketPositionCodec(this.getX(), this.getY(), this.getZ());
        }
        if (this.lerpSteps > 0) {
            this.lerpPositionAndRotationStep(this.lerpSteps, this.lerpX, this.lerpY, this.lerpZ, this.lerpYRot, this.lerpXRot);
            this.lerpSteps--;
        }
    }

    // Server-side physics + movement (and client-side prediction for the local driver).
    private void runPhysicsAndMove() {
        boolean debugLog = !this.level().isClientSide && this.tickCount % 20 == 0;
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("vehicle_wheel tick={} pos={} yaw={} speed={} driver={}",
                    this.tickCount, this.blockPosition(), this.getYRot(), (float) this.speed,
                    this.getControllingPassenger() instanceof Player d ? d.getName().getString() : "-");
        }

        this.updatePhysics();
        // Gravity supplies the downward speed; move() collision settles the vehicle on the terrain
        // and drops it off ledges. Obstacles up to 2 blocks are auto-stepped by vanilla maxUpStep
        // inside move() (see maxUpStep()).
        this.updateGravity();
        Vec3 h = this.horizontalDisplacement();
        Vec3 disp = new Vec3(h.x, -this.fallSpeed * DT, h.z);
        this.setDeltaMovement(disp);
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("vehicle_wheel move pre  pos={} disp=({},{},{}) speed={} fall={}",
                    this.position(), (float) disp.x, (float) disp.y, (float) disp.z, (float) this.speed, (float) this.fallSpeed);
        }
        double oldX = this.getX();
        double oldZ = this.getZ();
        this.move(MoverType.SELF, this.getDeltaMovement());
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("vehicle_wheel move post pos={} hColl={}",
                    this.position(), this.horizontalCollision);
        }
        // Wall collision (obstacles taller than maxUpStep = 2, which the vehicle cannot climb):
        // zero the velocity component into the wall so the vehicle slides along it. Cleared when a
        // probe finds the wall is gone.
        if (this.horizontalCollision) {
            this.applyWallCollision(h, this.getX() - oldX, this.getZ() - oldZ);
            // Impact speed = how much the wall stopped this tick (the into-wall component).
            double blockedX = Math.abs(h.x) - Math.abs(this.getX() - oldX);
            double blockedZ = Math.abs(h.z) - Math.abs(this.getZ() - oldZ);
            double impactSpeed = Math.max(0.0, Math.hypot(blockedX, blockedZ)) / DT;
            // Lava-burst sparks + collision damage only on the FIRST tick of a collision (rising
            // edge), so a wall slam pops/bleeds once instead of continuously while scraping.
            if (!this.wasInCollision) {
                if (!this.level().isClientSide) {
                    this.spawnCollisionSparks(impactSpeed);
                    this.applyCollisionDamage(impactSpeed);
                }
                this.wasInCollision = true;
            }
        } else {
            this.wasInCollision = false;
            if (this.wallSliding && !this.stillAgainstWall()) {
                this.wallSliding = false;
                this.wallSideX = 0;
                this.wallSideZ = 0;
            }
        }
        if (this.verticalCollisionBelow) {
            this.fallSpeed = 0.0;
        }

        // Drift tire smoke: campfire-smoke particles at the 4 wheel locators so the driver and
        // nearby players see the rear kicking out. Spawned server-side only (the driver's client
        // predicts but does not spawn, so there is no double smoke).
        if (!this.level().isClientSide && this.drifting) {
            this.spawnTireSmoke();
        }

        // Wheel dust: block particles kicked up under the tires while driving on the ground
        // (server-side only, count/height/force scale with speed).
        if (!this.level().isClientSide && this.verticalCollisionBelow) {
            this.spawnWheelDust();
        }

        // Damaged-vehicle effects (grey smoke <50% HP, black smoke <30%, lava <25%), scaled by HP.
        if (!this.level().isClientSide) {
            this.spawnDamageEffects();
        }
    }

    private void updatePhysics() {
        Player driver = this.getControllingPassenger() instanceof Player p ? p : null;
        boolean w = driver != null && driver.zza > 0.0f;
        boolean s = driver != null && driver.zza < 0.0f;
        boolean a = driver != null && driver.xxa > 0.0f;
        boolean d = driver != null && driver.xxa < 0.0f;
        double prevSpeed = this.speed; // for longitudinal G (accel/decel) this tick

        // DEBUG: throttled diagnostics (server only, remove after tuning)
        if (driver != null && !this.level().isClientSide && this.tickCount % 20 == 0) {
            HaloOmniMotive.LOGGER.info("vehicle_wheel input zza={} xxa={} w={} s={} a={} d={} speed={} drifting={}",
                    driver.zza, driver.xxa, w, s, a, d, (float) this.speed, this.drifting);
        }

        // Steering. Gripped steering ramps up linearly (no instant full lock); during a drift the
        // heading carries inertia that scales with speed (higher speed -> stronger resistance).
        boolean steering = a != d;
        // Max steering rate is also speed-damped (see steerSpeedDamp): below 50% of max speed the
        // car reaches the full OMEGA_CAP, at 100% of max speed only 70% of it - a fast car can't
        // turn as sharply (larger high-speed radius). The drift-entry intended-G check below uses
        // this damped omega, so high-speed drifts load up slightly slower too.
        double omega = steering ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp()) : 0.0;
        // During a drift the rear slides out, so the target yaw rate may exceed the kinematic
        // (gripped) turn rate. Floor it so a low-speed drift actually rotates instead of pushing
        // wide (understeer): at low speed speed/8 is tiny, which keeps the drift radius pinned to
        // TURN_RADIUS. The floor is ramped in with speed so a car slowing toward a stop loses its
        // drift rotation instead of spinning in place (the raw floor would force 1.5 rad/s even at
        // 0 speed); it is fully active by the drift-entry speed and phases out once speed/8 exceeds
        // DRIFT_MIN_OMEGA (>12 m/s), with the (speed-damped) cap bounding it above. Gripped steering
        // keeps using the kinematic omega; the drift-entry lateral-G check below uses the ACTUAL
        // yaw rate.
        double floorRamp = Mth.clamp((this.speed - DRIFT_FLOOR_START) / (DRIFT_FLOOR_FULL - DRIFT_FLOOR_START), 0.0, 1.0);
        double driftOmega = steering
                ? Math.min(Math.max(this.speed / this.turnRadius, DRIFT_MIN_OMEGA * floorRamp), OMEGA_CAP * this.steerSpeedDamp())
                : 0.0;
        // A = left = decreasing yaw (sign to verify in-game). In reverse the steering effect on the
        // backward path is mirrored (real-car behavior), so flip the turn sign while reversing.
        int turn = this.reversing ? (a ? 1 : -1) : (a ? -1 : 1);

        // Visual front-wheel steering angle: follows the steering input toward the max lock,
        // smoothing back to 0 when released. Server-side this is broadcast so remote clients
        // can show it without running physics. (Sign flipped in-game if needed.)
        this.prevSteerAngle = this.steerAngle;
        float targetSteer = (driver != null && driver.xxa != 0.0f) ? -driver.xxa * this.steerMaxDeg() : 0.0f;
        this.steerAngle += (targetSteer - this.steerAngle) * Mth.clamp(STEER_SMOOTH_RATE * DT, 0.0f, 1.0f);

        if (this.drifting) {
            // Small-angle drifts steer like GRIPPED driving: the yaw ramps linearly toward the
            // kinematic turn rate (omega) and releasing straightens the car - responsive, direct,
            // normal feel. As the slide develops the steering blends into the DRIFT model: an
            // exponential approach to the higher drift rotation (driftOmega) with the heavy tuned
            // inertia, and releases hold the drift's momentum. The blend is continuous over the
            // slide angle (fully gripped at ~0, fully drift at DRIFT_COUNTER_FULL_ANGLE).
            double slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            double angleFactor = Mth.clamp(slide / DRIFT_COUNTER_FULL_ANGLE, 0.0, 1.0);

            // Gripped-feel yaw update (mirrors the gripped branch below). The steering INPUT uses a
            // dedicated, slightly slower ramp than normal gripped driving so a small-angle drift
            // doesn't whip into a big slide; releasing returns at the normal gripped rate.
            double grippedTarget = steering ? turn * omega : 0.0;
            double grippedRamp = !steering
                    ? STEER_RAMP_RATE
                    : this.speedScaledSteerRamp((turn * this.yawRate) < 0.0 ? DRIFT_SMALL_COUNTER_RAMP : DRIFT_SMALL_RAMP_RATE);
            double grippedYaw = this.yawRate < grippedTarget
                    ? Math.min(grippedTarget, this.yawRate + grippedRamp * DT)
                    : Math.max(grippedTarget, this.yawRate - grippedRamp * DT);

            // Drift-feel yaw update: exponential approach toward driftOmega with inertia, held on
            // release; counter-steer faces stronger resistance so the player fights the drift.
            double driftTarget = steering ? turn * driftOmega : this.yawRate;
            boolean counterSteer = steering && (turn * this.yawRate) < 0.0;
            double base = counterSteer
                    ? Mth.lerp(angleFactor, massScaled(DRIFT_LOW_INERTIA_RESPONSE), massScaled(DRIFT_COUNTER_RESISTANCE))
                    : Mth.lerp(angleFactor, massScaled(DRIFT_LOW_INERTIA_RESPONSE), massScaled(DRIFT_STEER_INERTIA));
            double response = base / (1.0 + this.speed * INERTIA_SPEED_SCALE);
            // Clamp the exponential factor so a high base can't overshoot past the target yaw rate.
            double driftYaw = this.yawRate + (driftTarget - this.yawRate) * Math.min(response * DT, 1.0);

            this.yawRate = Mth.lerp(angleFactor, grippedYaw, driftYaw);
            this.setYRot(this.getYRot() + (float) (this.yawRate * DT * 180.0 / Math.PI));
        } else {
            // Gripped: the steering rate ramps up/down linearly toward the target - pressing A/D
            // does not instantly snap to full lock, and releasing linearly returns to center.
            // Counter-steering (input opposite the current rotation, the wheel hasn't returned to
            // center yet) uses its own ramp rate; once the yaw rate matches the input side it
            // falls back to the base rate. The steering INPUT ramp is damped by speed (faster car =
            // slower to full lock); releasing returns at the base rate.
            double targetYawRate = steering ? turn * omega : 0.0;
            double rampRate;
            if (steering) {
                double base = (turn * this.yawRate) < 0.0 ? STEER_COUNTER_RAMP_RATE : STEER_RAMP_RATE;
                rampRate = this.speedScaledSteerRamp(base);
            } else {
                rampRate = STEER_RAMP_RATE;
            }
            if (this.yawRate < targetYawRate) {
                this.yawRate = Math.min(targetYawRate, this.yawRate + rampRate * DT);
            } else if (this.yawRate > targetYawRate) {
                this.yawRate = Math.max(targetYawRate, this.yawRate - rampRate * DT);
            }
            this.setYRot(this.getYRot() + (float) (this.yawRate * DT * 180.0 / Math.PI));
        }

        // Slip accumulation for drift entry. Grip breaks when the accumulated steering load
        // (integrated INTENDED lateral G at full lock) exceeds the grip limit. The intended G is
        // used rather than the actual yaw rate because a quick steering input loads the tires
        // before the heading actually turns - so rapid repeated taps build up to a slide instead
        // of never accumulating enough real yaw rate (the reported bug). The load decays while the
        // wheel is released, so a single brief tap barely registers while sustained or repeated
        // steering crosses the threshold.
        double intendedLatG = steering ? this.speed * omega / GRAVITY : 0.0;
        if (steering) {
            this.slip = Math.min(this.slip + intendedLatG * DT, SLIP_CAP);
        } else {
            this.slip = Math.max(0.0, this.slip - SLIP_DECAY_RATE * DT);
        }

        // Drift state machine.
        // A drift is entered once the accumulated steering load passes the grip limit (and the car
        // is fast enough that a full-lock turn would exceed the grip: intendedLatG > 1, keeping
        // the ~32 km/h trigger speed). While steering input is held it never exits, so the slide
        // has time to develop (otherwise the slide is still ~0 right after entry and the exit
        // check would end the drift instantly). It resolves when the player releases the turn and
        // the slide (angle between velocity and heading) drops below the exit threshold. The exit
        // always goes into `recovering` (smooth velocity realign, see below); re-entry during that
        // realign is allowed, so rapid re-taps re-slip the car instead of leaving it gripped.
        if (this.drifting) {
            this.driftTimer += DT;
            float slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            double driftG = slide / DRIFT_SLIDE_FULL_G_DEG;
            // The drift also ends once the vehicle effectively stops - a stopped car isn't
            // drifting, and holding the steering must not let it rotate in place. The slide-based
            // exit (released + slide below threshold) is gated on DRIFT_MIN_TIME so rapid taps -
            // which release the wheel before the slide has grown - don't kill the drift in the
            // very first release gap before the rear has kicked out.
            if ((this.driftTimer > DRIFT_MIN_TIME && !steering && driftG < DRIFT_G_EXIT) || this.speed < STOP_DRIFT_SPEED) {
                this.drifting = false;
                this.recovering = true;
                this.driftTimer = 0.0;
                this.slip = 0.0;  // grip re-engages: clear the spent load so a re-drift has to re-accumulate it
            }
        } else if (!this.reversing && intendedLatG > DRIFT_G_ENTER && this.slip > DRIFT_G_ENTER) {
            // The entry is intentionally NOT blocked while recovering: re-steering hard enough during
            // the (now longer) velocity realign re-slips the car, which is what makes rapid re-taps
            // keep it sliding (the old `!recovering` guard left it gripped for the whole realign).
            // Because slip was reset on recovery entry, re-entry needs a genuine fresh load build-up,
            // so a casual steer during the settle does not instantly re-slip.
            this.drifting = true;
            this.recovering = false;
            this.slip = 0.0;        // the accumulated load was spent breaking grip
            this.driftTimer = 0.0;  // start the minimum-duration window (slide needs time to kick out)
        }

        // Decompose the velocity into a forward component (along the heading) and a lateral
        // component (perpendicular). Forward is driven by W/S; during a drift the LATERAL
        // component bleeds off at the braking rate, so a drift loses sideways speed, not the
        // whole speed.
        double slideRad = Math.toRadians(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        double forward = this.speed * Math.cos(slideRad);
        double lateral = this.speed * Math.sin(slideRad);

        // Forward/brake/reverse: W accelerates forward, S brakes then reverses once stopped,
        // releasing coasts to a stop. While reversing, `forward` (the component along the heading)
        // goes negative, so the rebuilt velocity points backward (velocityYaw = yaw + 180).
        if (this.reversing) {
            // Reverse gear: S accelerates backward, W brakes it, releasing coasts to a stop.
            if (s) {
                forward -= massScaled(REVERSE_ACCEL) * DT;
            } else if (w) {
                forward += massScaled(REVERSE_BRAKE) * DT;
            } else {
                forward += massScaled(NATURAL_DECEL) * DT;
            }
            forward = Math.max(forward, -REVERSE_MAX_SPEED); // cap reverse speed
            if (forward >= 0.0) {
                forward = 0.0;
                this.reversing = false; // braked/coasted to a stop: exit reverse
            }
        } else if (w) {
            forward += massScaled(ACCEL) * DT;
        } else if (s) {
            forward -= massScaled(BRAKE) * DT;
            if (forward < 0.0) {
                forward = 0.0; // brake to a stop
            }
            // Stopped (or nearly) while still holding S -> engage reverse (drift/recover cleared).
            if (this.speed < REVERSE_ENTER_SPEED) {
                this.reversing = true;
                this.drifting = false;
                this.recovering = false;
                this.slip = 0.0; // fresh load for reverse (no instant drift after exiting reverse)
            }
        } else {
            forward -= massScaled(NATURAL_DECEL) * DT;
            if (forward < 0.0) {
                forward = 0.0;
            }
        }

        // Turning bleeds speed: cornering drag proportional to the actual turn rate, opposing the
        // direction of travel (sharper/faster turns cost more). Applies in grip and drift alike.
        if (this.yawRate != 0.0) {
            double turnDrag = TURN_DRAG_COEFF * this.speed * Math.abs(this.yawRate) * DT;
            if (forward > 0.0) {
                forward = Math.max(0.0, forward - turnDrag);
            } else if (forward < 0.0) {
                forward = Math.min(0.0, forward + turnDrag);
            }
        }

        if (this.drifting) {
            double latDecay = massScaled(BRAKE) * DT; // lateral loss at the same efficiency as braking (== brake distance, same value)
            if (Math.abs(lateral) <= latDecay) {
                lateral = 0.0;
            } else {
                lateral -= Math.copySign(latDecay, lateral);
            }
        } else if (!this.recovering && !this.wallSliding) {
            lateral = 0.0; // gripped: velocity locked to the heading (unless sliding along a wall)
        }

        // Rebuild speed and velocity direction.
        this.speed = Math.sqrt(forward * forward + lateral * lateral);
        if (this.speed > MAX_SPEED) {
            this.speed = MAX_SPEED;
        }
        if (this.speed < 1.0e-3) {
            this.speed = 0.0;
            this.velocityYaw = this.getYRot();
        } else {
            this.velocityYaw = this.getYRot() + (float) Math.toDegrees(Math.atan2(lateral, forward));
        }

        // Recovering: realign the velocity toward the heading. This is an exponential ease-out -
        // the closing rate is proportional to the remaining slide angle, not a fixed angular speed -
        // so the drift->grip transition is continuous with the drift's lateral-decay rotation at
        // handoff (the fixed 2 rad/s realign was ~4x faster than the drift tail and read as a snap)
        // and eases out instead of stopping dead when the slide is gone. GRIP_RECOVERY is the
        // exponential rate (1/s): higher closes faster, lower gives a longer, floatier transition.
        if (this.recovering) {
            float diff = Mth.wrapDegrees(this.velocityYaw - this.getYRot());
            double remaining = diff * (1.0 - Mth.clamp(GRIP_RECOVERY * DT, 0.0, 1.0));
            if (Math.abs(remaining) < 0.5) { // within ~0.5 deg of the heading: grip is fully re-established
                this.velocityYaw = this.getYRot();
                this.recovering = false;
            } else {
                this.velocityYaw = this.getYRot() + (float) remaining;
            }
        }

        // While sliding along a wall, keep the velocity on the wall plane (zero the into-wall
        // component) so the vehicle doesn't re-aim into the wall every tick (see docs/physics.md §6).
        if (this.wallSliding) {
            this.clampVelocityToWall();
        }

        // G-forces for the 10°/g body lean: signed lateral G (speed * yawRate / g, direction =
        // lean side) and longitudinal G (actual speed change / dt / g, + accel / - decel).
        this.signedLatG = this.speed * this.yawRate / GRAVITY;
        this.longG = (this.speed - prevSpeed) / DT / GRAVITY;

        // Broadcast physics-derived animation state so remote clients can animate the wheel spin,
        // front-wheel steering and G-force lean without running the physics locally. (On the
        // driver's client this just stores the values its prediction already computed; the
        // server's copy is what actually syncs.)
        this.entityData.set(SPEED, (float) this.speed);
        this.entityData.set(STEER, this.steerAngle);
        this.entityData.set(LAT_G, (float) this.signedLatG);
        this.entityData.set(LONG_G, (float) this.longG);
        this.entityData.set(REVERSING, this.reversing);
    }

    // Per-tick horizontal displacement (blocks) along the velocity direction.
    // MC yaw convention: forward = (-sin(yaw), cos(yaw)) (see Vec3.directionFromRotation).
    private Vec3 horizontalDisplacement() {
        double yawRad = Math.toRadians(this.velocityYaw);
        double dist = this.speed * DT;
        return new Vec3(-dist * Math.sin(yawRad), 0.0, dist * Math.cos(yawRad));
    }

    // Gravity: accumulate downward speed; move() applies it and collision settles the vehicle on
    // the terrain / drops it off ledges naturally. The grounded reset (fallSpeed = 0) is done at
    // the end of runPhysicsAndMove(). No raycast ground-snapping - climbing is vanilla maxUpStep.
    private void updateGravity() {
        this.fallSpeed = Math.min(this.fallSpeed + GRAVITY * DT, MAX_FALL_SPEED);
    }

    // --- Wall collision (see docs/physics.md §6) ---
    // A wall is any obstacle taller than maxUpStep (= 2 blocks) that the vehicle cannot climb.
    // move() reports it via horizontalCollision. Response: zero the velocity component into the
    // wall (keep the parallel one) so the vehicle slides along the wall instead of stopping dead
    // or jittering into it.

    // Called after move() when horizontalCollision: record which side(s) the wall is on and zero
    // the into-wall velocity. intended is the horizontal displacement that was attempted.
    private void applyWallCollision(Vec3 intended, double movedX, double movedZ) {
        boolean blockX = intended.x != 0.0 && Math.abs(movedX) < Math.abs(intended.x) - 1.0e-4;
        boolean blockZ = intended.z != 0.0 && Math.abs(movedZ) < Math.abs(intended.z) - 1.0e-4;
        this.wallSideX = blockX ? (intended.x > 0.0 ? 1 : -1) : 0;
        this.wallSideZ = blockZ ? (intended.z > 0.0 ? 1 : -1) : 0;
        if (blockX || blockZ) {
            this.wallSliding = true;
            this.clampVelocityToWall();
        }
    }

    // Project the current velocity onto the wall plane: zero any component moving toward the wall
    // side, keep the rest, and rebuild speed / velocityYaw. (MC walls are axis-aligned, so this is
    // just zeroing vx and/or vz.)
    private void clampVelocityToWall() {
        if (this.wallSideX == 0 && this.wallSideZ == 0) {
            return;
        }
        double yawRad = Math.toRadians(this.velocityYaw);
        double vx = -this.speed * Math.sin(yawRad);
        double vz = this.speed * Math.cos(yawRad);
        if (this.wallSideX != 0 && (vx * this.wallSideX) > 0.0) {
            vx = 0.0;
        }
        if (this.wallSideZ != 0 && (vz * this.wallSideZ) > 0.0) {
            vz = 0.0;
        }
        this.speed = Math.sqrt(vx * vx + vz * vz);
        if (this.speed < 1.0e-3) {
            this.speed = 0.0;
            this.velocityYaw = this.getYRot();
        } else {
            // inverse of vx = -speed*sin(yaw), vz = speed*cos(yaw)
            this.velocityYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
        }
    }

    // Probe just beyond the box edge on the wall side(s) to check the wall is still there, so the
    // wall-sliding state is cleared once the vehicle leaves it.
    private boolean stillAgainstWall() {
        if (this.wallSideX == 0 && this.wallSideZ == 0) {
            return false;
        }
        double y = this.getY() + 1.0; // mid-height of the 2.2 block box
        if (this.wallSideX != 0) {
            double px = this.getX() + this.wallSideX * (WIDTH / 2.0 + 0.1);
            BlockState state = this.level().getBlockState(BlockPos.containing(px, y, this.getZ()));
            if (!state.isAir() && !state.canBeReplaced()) {
                return true;
            }
        }
        if (this.wallSideZ != 0) {
            double pz = this.getZ() + this.wallSideZ * (WIDTH / 2.0 + 0.1);
            BlockState state = this.level().getBlockState(BlockPos.containing(this.getX(), y, pz));
            if (!state.isAir() && !state.canBeReplaced()) {
                return true;
            }
        }
        return false;
    }

    // --- Client-side animation state (see docs/m12-animation.md) ---

    // Wheel spin accumulation + terrain tilt. Runs on every client instance (not just the local
    // driver): the driver uses its predicted speed, remote/parked vehicles use the synced SPEED.
    private void updateVisualState() {
        // Client-side damage kick: when the synced HP drops, start a smooth camera kick - random
        // yaw/pitch offset peaked by the damage, animated out-and-back (see getKickOffsetYaw/Pitch).
        float hp = this.entityData.get(HEALTH);
        if (this.prevHealthClient < 0.0f) {
            this.prevHealthClient = hp; // first read: baseline, no kick
        } else if (hp < this.prevHealthClient) {
            float dmg = this.prevHealthClient - hp;
            double mag = Math.min(1.0, dmg / 15.0);
            this.kickTargetYaw = (this.random.nextDouble() * 2.0 - 1.0) * 30.0 * mag;
            this.kickTargetPitch = (this.random.nextDouble() * 2.0 - 1.0) * 20.0 * mag;
            this.kickTargetRoll = (this.random.nextDouble() * 2.0 - 1.0) * 15.0 * mag;
            this.kickTicks = 0;
        }
        this.prevHealthClient = hp;
        if (this.kickTicks < KICK_TOTAL_TICKS) {
            this.kickTicks++;
        }

        // Wheel spin angle = distance travelled / wheel radius. Bounded to one revolution so the
        // accumulated float never loses precision.
        this.prevWheelAngle = this.wheelAngle;
        double animSpeed = this.isControlledByLocalInstance() ? this.speed : this.entityData.get(SPEED);
        double spinSign = this.isReversing() ? -1.0 : 1.0; // wheels roll backward in reverse
        if (animSpeed > 1.0e-3) {
            // No modulo: keep the accumulated angle unbounded so reverse is smooth; getWheelAngle
            // unwraps the per-frame interpolation.
            this.wheelAngle = (float) (this.wheelAngle + spinSign * animSpeed * DT / WHEEL_RADIUS);
        }

        // Remote/parked vehicles never run the physics, so track the synced steer here (the local
        // driver's steerAngle is updated inside updatePhysics -> runPhysicsAndMove earlier in tick).
        if (!this.isControlledByLocalInstance()) {
            this.prevSteerAngle = this.steerAngle;
            this.steerAngle = this.entityData.get(STEER);
        }

        this.updateVisualTilt();
    }

    // World position of the i-th wheel locator (i in 0..3, see WHEEL_LOCAL), rotated by the current
    // heading. Used by both the terrain tilt and the drift tire smoke.
    private Vec3 wheelLocatorPos(int i) {
        double yawRad = Math.toRadians(this.getYRot());
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad); // vehicle forward (+local z)
        double rgtX = Math.cos(yawRad),  rgtZ = Math.sin(yawRad); // vehicle right (+local x)
        double lx = WHEEL_LOCAL[i][0], lz = WHEEL_LOCAL[i][1];
        return new Vec3(this.getX() + rgtX * lx + fwdX * lz, this.getY(), this.getZ() + rgtZ * lx + fwdZ * lz);
    }

    // Server-side only: emit vanilla campfire smoke particles at the 4 wheel locators while
    // drifting, so the driver and nearby players see the rear kicking out. Called from
    // runPhysicsAndMove when drifting. Particle count scales with the drift slide angle: no smoke
    // at ~0 slide, up to 4 per wheel at 45°+.
    private void spawnTireSmoke() {
        double slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        int count = (int) Math.round(Mth.clamp(slide / 45.0 * 4.0, 0.0, 4.0));
        if (count <= 0) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            Vec3 p = this.wheelLocatorPos(i);
            // ServerLevel.sendParticles broadcasts to all players in range (Level.sendParticles was
            // removed in 1.21.1).
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, p.x, p.y + 0.5, p.z, count, 0.1, 0.1, 0.1, 0.02);
        }
    }

    // Server-side only: lava-burst sparks at the impact point when the vehicle first hits a wall.
    // Count scales with the impact speed (harder hits throw more sparks); spawned at the vehicle's
    // edge against the wall side. Called from runPhysicsAndMove on the collision rising edge.
    private void spawnCollisionSparks(double impactSpeed) {
        int count = (int) Math.min(2 + impactSpeed * 0.5, 10);
        double px = this.getX() + this.wallSideX * (WIDTH / 2.0);
        double pz = this.getZ() + this.wallSideZ * (WIDTH / 2.0);
        ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA, px, this.getY() + 0.4, pz, count, 0.3, 0.3, 0.3, 0.12);
    }

    // Collision damage: HP lost scales with the impact speed (none below the threshold). The vehicle
    // has no damage resistance (full damage), and hurt() returning false blocks knockback.
    private void applyCollisionDamage(double impactSpeed) {
        if (impactSpeed < COLLISION_DAMAGE_THRESHOLD) {
            return;
        }
        double damage = (impactSpeed - COLLISION_DAMAGE_THRESHOLD) * COLLISION_DAMAGE_COEFF;
        this.setHealth(this.health - (float) damage);
    }

    // Server-side only: damaged-vehicle effects from the engine, scaled by HP - grey campfire smoke
    // below 50% HP, black smoke below 30%, lava bursts below 25%; each thicker as HP drops.
    private void spawnDamageEffects() {
        if (this.tickCount % 2 != 0) {
            return; // every other tick keeps the combined effect moderate
        }
        double hpRatio = this.health / MAX_HEALTH;
        if (hpRatio >= 0.5) {
            return;
        }
        double x = this.getX();
        double y = this.getY() + 0.8; // engine/hood height
        double z = this.getZ();
        ServerLevel level = (ServerLevel) this.level();
        if (hpRatio < 0.5) {
            int count = (int) Math.round((0.5 - hpRatio) / 0.5 * 4.0);
            level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x, y, z, Math.max(1, count), 0.1, 0.1, 0.1, 0.02);
        }
        if (hpRatio < 0.3) {
            // LARGE_SMOKE = the big black smoke rising from burning fire blocks.
            int count = (int) Math.round((0.3 - hpRatio) / 0.3 * 4.0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, Math.max(1, count), 0.1, 0.1, 0.1, 0.02);
        }
        if (hpRatio < 0.25) {
            int count = (int) Math.round((0.25 - hpRatio) / 0.25 * 3.0);
            level.sendParticles(ParticleTypes.LAVA, x, y, z, Math.max(1, count), 0.2, 0.2, 0.2, 0.1);
        }
    }

    // Server-side only: kick up block-particle dust under the 4 wheels while driving on the ground
    // (simulates tyre dust). Count and kick force/height scale with speed - faster = more dust
    // thrown higher. Called from runPhysicsAndMove each tick while grounded.
    private void spawnWheelDust() {
        if (this.speed < 3.0) {
            return; // creeping/parked: no dust
        }
        int count = (int) Mth.clamp(1.0 + (this.speed - 3.0) / 24.0 * 2.0, 1.0, 3.0);
        double force = 0.08 + this.speed * 0.012; // particle velocity magnitude (dust height/force)
        double ySpread = 0.05 + this.speed * 0.015; // vertical spawn spread
        double gy = this.getY() - 0.1; // just below the box = ground level
        for (int i = 0; i < 4; i++) {
            Vec3 p = this.wheelLocatorPos(i);
            BlockState ground = this.level().getBlockState(BlockPos.containing(p.x, gy, p.z));
            if (ground.isAir() || ground.canBeReplaced()) {
                continue; // wheel over a gap: no ground to kick up
            }
            ((ServerLevel) this.level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                    p.x, this.getY() + 0.1, p.z, count, 0.15, ySpread, 0.15, force);
        }
    }

    // Raycast down at the 4 wheel locator points (code constants from the model pivots x MODEL_SCALE)
    // and derive the visual pitch/roll from the height differences, smoothed over time. Visual only:
    // the collision box stays level (see docs/m12-animation.md).
    private void updateVisualTilt() {
        double yawRad = Math.toRadians(this.getYRot());
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad); // vehicle forward (+local z)
        double rgtX = Math.cos(yawRad),  rgtZ = Math.sin(yawRad); // vehicle right (+local x)

        // Locator local offsets (WHEEL_LOCAL): front wheels ahead of center (+z = forward), rear behind.
        double[] h = new double[4];
        for (int i = 0; i < 4; i++) {
            double wx = this.getX() + rgtX * WHEEL_LOCAL[i][0] + fwdX * WHEEL_LOCAL[i][1];
            double wz = this.getZ() + rgtZ * WHEEL_LOCAL[i][0] + fwdZ * WHEEL_LOCAL[i][1];
            h[i] = this.groundHeightAt(wx, wz);
        }
        double frontAvg = (h[0] + h[1]) * 0.5;
        double rearAvg = (h[2] + h[3]) * 0.5;
        double leftAvg = (h[0] + h[2]) * 0.5;
        double rightAvg = (h[1] + h[3]) * 0.5;

        double terrainPitch = Math.toDegrees(Math.atan2(frontAvg - rearAvg, WHEELBASE));
        double terrainRoll = Math.toDegrees(Math.atan2(leftAvg - rightAvg, TRACK));

        // Add the 10°/g body lean from G-forces (cornering roll + accel/brake pitch). The local
        // driver uses its own predicted G values; remote/parked vehicles use the synced ones.
        double latG = this.isControlledByLocalInstance() ? this.signedLatG : this.entityData.get(LAT_G);
        double lonG = this.isControlledByLocalInstance() ? this.longG : this.entityData.get(LONG_G);
        double gPitch = TILT_DEG_PER_G * lonG; // accel -> squat (nose up), brake -> dive (nose down)
        double gRoll = TILT_DEG_PER_G * latG;  // cornering -> lean (sign verified in-game)

        double targetPitch = Mth.clamp(terrainPitch + gPitch, -MAX_TILT, MAX_TILT);
        double targetRoll = Mth.clamp(terrainRoll + gRoll, -MAX_TILT, MAX_TILT);

        this.prevVisualPitch = this.visualPitch;
        this.prevVisualRoll = this.visualRoll;
        double t = Mth.clamp(TILT_RATE * DT, 0.0, 1.0);
        this.visualPitch = (float) (this.visualPitch + (targetPitch - this.visualPitch) * t);
        this.visualRoll = (float) (this.visualRoll + (targetRoll - this.visualRoll) * t);
    }

    // Terrain height (block top) straight below a point, raycast down from just above the vehicle.
    private double groundHeightAt(double wx, double wz) {
        Vec3 from = new Vec3(wx, this.getY() + 2.0, wz);
        Vec3 to = new Vec3(wx, this.getY() - TILT_RAY_RANGE, wz);
        BlockHitResult hit = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation().y;
        }
        return this.getY() - TILT_RAY_RANGE; // no ground within range: tilt toward max
    }

    // Reverse gear state: the local driver / server use the physics flag, remote viewers use the
    // synced value (so their wheels spin the right way).
    public boolean isReversing() {
        if (this.level().isClientSide && !this.isControlledByLocalInstance()) {
            return this.entityData.get(REVERSING);
        }
        return this.reversing;
    }

    // Current speed for the HUD: the local driver uses its predicted speed, remote/parked vehicles
    // use the synced SPEED (matches the synced wheel spin).
    public double getDisplaySpeed() {
        return this.isControlledByLocalInstance() ? this.speed : this.entityData.get(SPEED);
    }

    // Signed lateral G for the HUD (- = left turn, + = right): local driver uses its predicted
    // value, remote/parked vehicles use the synced LAT_G.
    public double getDisplayLatG() {
        return this.isControlledByLocalInstance() ? this.signedLatG : this.entityData.get(LAT_G);
    }

    // Velocity direction in degrees (MC yaw convention) - the driver's camera follows this.
    public double getVelocityYaw() {
        return this.velocityYaw;
    }

    // Client-side damage camera kick offsets (degrees) for the driver's camera: a sin curve
    // 0 -> peak -> 0 over KICK_TOTAL_TICKS, so the view smoothly kicks out then back.
    public double getKickOffsetYaw() {
        if (this.kickTicks >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        double t = this.kickTicks / (double) KICK_TOTAL_TICKS;
        return this.kickTargetYaw * Math.sin(Math.PI * t);
    }

    public double getKickOffsetPitch() {
        if (this.kickTicks >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        double t = this.kickTicks / (double) KICK_TOTAL_TICKS;
        return this.kickTargetPitch * Math.sin(Math.PI * t);
    }

    public double getKickOffsetRoll() {
        if (this.kickTicks >= KICK_TOTAL_TICKS) {
            return 0.0;
        }
        double t = this.kickTicks / (double) KICK_TOTAL_TICKS;
        return this.kickTargetRoll * Math.sin(Math.PI * t);
    }

    // Client-side driver camera (called from HaloOmniMotiveClient.onClientTick while driving): the
    // view smoothly follows the velocity direction through a low-pass filtered followYaw (so sudden
    // velocity changes like wall hits / reversing don't snap the camera), and the player's mouse
    // input becomes a free-look offset on top of it. After ~1s idle the offset re-centers onto the
    // velocity direction. Returns the new player yaw.
    public float updateDriverCamera(float playerYaw, float playerPitch) {
        float velYaw = (float) this.velocityYaw;
        if (Float.isNaN(this.cameraYaw)) {
            // Fresh mount: baseline, no smoothing kick-in.
            this.followYaw = velYaw;
            this.lookOffset = Mth.wrapDegrees(playerYaw - velYaw);
            this.cameraYaw = playerYaw;
            this.cameraPitch = playerPitch;
            return playerYaw;
        }
        // The mouse moved if the player's yaw/pitch changed from what we last applied (vanilla does
        // not auto-sync a rider's view, so this is purely mouse input).
        float mouseDelta = Mth.wrapDegrees(playerYaw - this.cameraYaw);
        boolean mouseMoved = Math.abs(mouseDelta) > 0.05 || Math.abs(playerPitch - this.cameraPitch) > 0.05;
        this.cameraIdleTicks = mouseMoved ? 0 : this.cameraIdleTicks + 1;
        this.cameraPitch = playerPitch;

        // Mouse input is a free-look offset on top of the velocity direction.
        this.lookOffset = Mth.wrapDegrees(this.lookOffset + mouseDelta);

        // Smoothly follow the velocity direction (low-pass: no snap on sudden changes).
        this.followYaw = Mth.rotLerp(0.3f, (float) this.followYaw, velYaw);

        // After ~1s of no mouse input, smoothly re-center the offset onto the velocity direction.
        if (this.cameraIdleTicks > 20) {
            this.lookOffset = Mth.rotLerp(0.15f, (float) this.lookOffset, 0.0f);
        }

        this.cameraYaw = (float) Mth.wrapDegrees(this.followYaw + this.lookOffset);
        return this.cameraYaw;
    }

    // Re-establish the camera baseline on the next updateDriverCamera call (used when the follow
    // starts, so a stale baseline from a free-look period doesn't cause a jump).
    public void resetDriverCamera() {
        this.cameraYaw = Float.NaN;
    }

    // Current HP. Client always reads the server-authoritative synced HEALTH (this.health is
    // server-only; the client must not overwrite the sync with a stale local copy).
    public float getHealth() {
        if (this.level().isClientSide) {
            return this.entityData.get(HEALTH);
        }
        return this.health;
    }

    public void setHealth(float health) {
        this.health = Mth.clamp(health, 0.0f, this.maxHealth);
        if (!this.level().isClientSide) {
            this.entityData.set(HEALTH, this.health); // sync HP changes (collision + attack) immediately
        }
        if (this.health <= 0.0f && !this.level().isClientSide) {
            // Destroyed: eject the driver (even if they happen to be sneaking) and remove the vehicle.
            this.forceDismount = true;
            this.ejectPassengers();
            this.discard();
        }
    }

    // Max HP for this vehicle (base + attachments).
    public float getMaxHealth() {
        return this.maxHealth;
    }

    // Attacks damage the vehicle, reduced by the chassis reliability (damage-type dependent). It is
    // never knocked back (vanilla only applies knockback to LivingEntity targets). HP is also reduced
    // by collisions (applyCollisionDamage).
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide || this.isRemoved()) {
            return false;
        }
        // The driver cannot damage their own vehicle (melee or indirect projectiles - getEntity()
        // is the owner/cause, e.g. the player who fired an arrow).
        if (source.getEntity() == this.getControllingPassenger()) {
            return false;
        }
        // Reliability damage reduction, per damage type: explosion x0.2, melee (direct, non-projectile
        // attacker) x0.8, ranged/unknown x1. Negative reliability amplifies the damage.
        double typeMult = 1.0;
        if (source.is(DamageTypes.EXPLOSION)) {
            typeMult = 0.2;
        } else if (source.getDirectEntity() instanceof Entity direct && !(direct instanceof Projectile)) {
            typeMult = 0.8;
        }
        double reduction = Math.min(1.0, this.reliability * typeMult);
        this.setHealth(this.health - (float) (amount * (1.0 - reduction)));
        return true;
    }

    // Max forward speed in km/h, for the HUD gauge frame mapping (frame 56 = max).
    public static double getMaxSpeedKmh() {
        return MAX_SPEED * 3.6;
    }

    // --- Render accessors (partial-tick interpolated) ---
    // wheelAngle is in radians (converted to degrees in the model); the rest are degrees.
    public float getWheelAngle(float partialTick) {
        // Unwrap the interpolation so it never sweeps a full circle backward at the 2pi wrap
        // (e.g. prev=350°, current=10° should interpolate 350->370°, not 350->10° backward).
        float current = this.wheelAngle;
        float delta = current - this.prevWheelAngle;
        if (delta > Math.PI) {
            current -= (float) (Math.PI * 2);
        } else if (delta < -Math.PI) {
            current += (float) (Math.PI * 2);
        }
        return Mth.lerp(partialTick, this.prevWheelAngle, current);
    }

    public float getSteerAngle(float partialTick) {
        return Mth.lerp(partialTick, this.prevSteerAngle, this.steerAngle);
    }

    public float getPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualPitch, this.visualPitch);
    }

    public float getRoll(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualRoll, this.visualRoll);
    }

}
