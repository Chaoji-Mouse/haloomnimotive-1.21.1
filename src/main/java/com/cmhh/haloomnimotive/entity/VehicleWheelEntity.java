package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.StabilityNode;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

// Generic wheel-physics vehicle entity (haloomnimotive:vehicle_wheel). Its appearance and physics
// are driven by the content-pack registry (see docs/architecture.md §4): the synced `vehicle` id
// resolves to a base part (drives the main GeoModel and gates the wheel physics) plus layered parts
// (wheel/engine/turret/... rendered on the base's bones). A bare/unknown vehicle is a static
// placeholder (placeholder model, no physics, not drivable). The wheel physics itself is the early
// S1-2 driving physics (see docs/new-physics.md): W/S accelerate & brake, A/D steer with a fixed turn
// radius, lateral-G drift, gravity + vanilla maxUpStep 2-block climbing. Physics run server-side
// only; the driver's client predicts, others follow synced position/yaw.
public class VehicleWheelEntity extends Entity implements GeoEntity {
    // --- Physics constants (docs/new-physics.md) ---
    private static final double DT = 1.0 / 20.0;           // seconds per tick
    private static final double MAX_SPEED = 100.0 / 3.6;   // 100 km/h = 27.78 m/s
    private static final double ACCEL = 2.5;               // m/s^2 (W)
    private static final double BRAKE_REF = 11.0;          // m/s^2 (S): reference brake at REF_MASS & grip 1.0; the actual brake = BRAKE_REF x (grip/REF_GRIP) x (REF_MASS/mass) via brakeAccel (docs/new-physics.md §7)
    private static final double REF_GRIP = 1.0;            // default tire grip limit (no tire); the brake's grip factor is relative to this
    private static final double NATURAL_DECEL = 2.5;       // m/s^2 (no input), mass-scaled (a = F/m): heavier coasts longer
    private static final double REVERSE_ACCEL = 2.0;       // m/s^2, S accelerates backward (mass-scaled)
    private static final double REVERSE_BRAKE = 6.0;       // m/s^2, W brakes the reverse (mass-scaled)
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
    private static final double SLIP_DECAY_RATE = 0.8;     // 1/s, accumulated steering load bleeds off when the wheel is released (slow: rapid taps keep it climbing)
    private static final double SLIP_CAP = 4.0;            // G, clamp on the accumulated steering load
    private static final double DRIFT_MIN_TIME = 0.4;      // s, a fresh drift cannot exit until the slide has had time to develop
    private static final double DRIFT_SLIDE_FULL_G_DEG = 50.0; // slide angle that counts as 1.0 slide-G
    private static final double GRIP_RECOVERY = 3.0;       // 1/s, exponential ease rate for realigning the velocity direction to the heading after a drift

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
    private static final double TILT_DEG_PER_G = 6.0;                 // degrees of body lean per g of acceleration at REF_MASS (user-specified 6°/g; scaled by mass via tiltDegPerG)
    private static final double TILT_RAY_RANGE = 8.0;                 // blocks, downward raycast range below the locator

    // --- Vehicle dimensions (blocks; the ~6 block long model overhangs the square box, tune in-game) ---
    public static final float WIDTH = 2.0f;   // square collision footprint side (user changed 2.6 -> 2)
    public static final float HEIGHT = 2.2f;  // collision height
    private static final double MAX_FALL_SPEED = 15.0; // m/s, terminal fall velocity (off ledges)

    // --- Mass & weight scaling (data-driven from the resolved chassis, see docs/m12datasample.md) ---
    // All force-driven accelerations scale as a = F/m with the vehicle's mass: the accel constants
    // above are the reference values at REF_MASS. Heavier -> weaker accel/brake/reverse, shorter
    // coast, and more yaw inertia + counter-steer resistance (harder to throw around). The brake
    // additionally scales with the tire grip limit (brakeAccel) and the G-force body lean scales with
    // mass too (tiltDegPerG) - see docs/new-physics.md §7. The lateral grip limit in G does NOT scale
    // (mu*N cancels m*v^2/R), so the drift-entry threshold stays mass-independent.
    private static final double REF_MASS = 3000.0;  // kg, reference mass the accel constants were tuned for
    private double mass = REF_MASS;                 // kg, final = base + attachments

    public double getMass() {
        return this.mass;
    }

    public void setMass(double mass) {
        this.mass = Math.max(0.1, mass);
    }

    // a = F/m: effective acceleration for the current mass (tuned constants are at REF_MASS). Weight
    // has a stronger-than-linear influence ((REF_MASS/mass)^1.5), so heavier vehicles lose accel /
    // brake / natural decel / drift steering more than a plain 1/mass scaling would.
    private double massScaled(double baseAccel) {
        return baseAccel * Math.pow(REF_MASS / this.mass, 1.5);
    }

    // --- Data-driven chassis attributes (set on resolve, defaults = the m12-tuned constants) ---
    private double turnRadius = TURN_RADIUS;   // m, chassis "turning radius" x suspension multiplier
    private float maxHealth = MAX_HEALTH;      // HP, base + attachments
    private double lockTriggerRatio = 0.5;     // "high-speed steering lock" trigger (fraction of max speed)
    private double lockMaxRatio = 0.7;         // lock retained at max speed
    private double reliability = 0.0;          // damage reduction (fraction, can be negative)
    private double tankSize;                   // fuel capacity, base + attachments (fuel system: S2)
    private double maxLateralG = 1.0;          // tire grip limit - drift entry threshold
    private double overcomingHeights = 2.0;    // tire max climb -> maxUpStep
    private List<StabilityNode> electronicStability = List.of(); // drift slide-angle -> with-turn steering sensitivity (electronic stability; empty = off)
    private List<AccelPhase> accelerationPhases = List.of(new AccelPhase(0, 2.5), new AccelPhase(100, 0));
    private String fuel = "";                  // engine fuel type
    private double maxFuelConsumption;         // engine max fuel use (mb/tick)
    private double maxSpeed = MAX_SPEED;       // m/s, engine curve top speed

    // Full-lock front-wheel visual angle, from the chassis turning radius (bicycle model).
    private float steerMaxDeg() {
        return (float) Math.toDegrees(Math.atan(WHEELBASE / this.turnRadius));
    }

    // Speed damping factor for the steering: 1.0 below the lock trigger speed, linearly down to
    // `lockMaxRatio` at max speed (chassis "high-speed steering lock"). Applied to the steering INPUT
    // ramp AND the max steering rate (omega cap), so a fast car both steers to lock more slowly and
    // reaches a smaller max lock.
    private double steerSpeedDamp() {
        double max = this.getMaxSpeed();
        double t = Mth.clamp((this.speed - max * this.lockTriggerRatio)
                / (max * this.lockTriggerRatio), 0.0, 1.0);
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
    // SEATS: available-seat index -> passenger UUID (see the riding section); server-authoritative,
    // auto-synced so every client seats each rider at the same spot (and agrees on the controller).
    private static final EntityDataAccessor<CompoundTag> SEATS = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.COMPOUND_TAG);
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
        builder.define(SEATS, new CompoundTag());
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
        this.turnRadius = Math.max(0.5, v.base().turningRadius() * v.turnRadiusMultiplier());
        this.lockTriggerRatio = v.lockTriggerRatio();
        this.lockMaxRatio = v.lockMaxRatio();
        this.reliability = v.reliability();
        this.tankSize = v.tankSize();
        this.maxLateralG = Math.max(0.1, v.maxLateralG());
        this.overcomingHeights = Math.max(0.1, v.overcomingHeights());
        this.electronicStability = v.electronicStability();
        this.accelerationPhases = v.accelerationPhases();
        this.fuel = v.fuel();
        this.maxFuelConsumption = v.maxFuelConsumption();
        this.maxSpeed = Math.max(1.0, v.maxSpeed());

        // Server-side diagnostic: confirms the resolved stability curve. Empty [] = the electronics
        // part isn't loaded/equipped (a stale config/haloomnimotive/packs copy without the new file).
        if (!this.level().isClientSide) {
            HaloOmniMotive.LOGGER.info("vehicle_wheel '{}' resolved: mass={}kg grip={}g topSpeed={}km/h electronicStability={}",
                    this.entityData.get(VEHICLE), (int) this.mass, this.maxLateralG,
                    (int) this.getMaxSpeedKmh(), this.electronicStability);
        }
    }

    // Engine forward acceleration (m/s^2, reference mass) at the current speed - linear between the
    // "Acceleration phase" curve nodes (node speeds in km/h). The last node caps the top speed.
    private double getAcceleration(double speedMs) {
        List<AccelPhase> phases = this.accelerationPhases;
        if (phases.isEmpty()) {
            return ACCEL;
        }
        double kmh = speedMs * 3.6;
        if (kmh <= phases.get(0).speedKmh()) {
            return phases.get(0).acceleration();
        }
        for (int i = 1; i < phases.size(); i++) {
            AccelPhase a = phases.get(i - 1);
            AccelPhase b = phases.get(i);
            if (kmh <= b.speedKmh()) {
                double t = (kmh - a.speedKmh()) / Math.max(0.001, b.speedKmh() - a.speedKmh());
                return a.acceleration() + (b.acceleration() - a.acceleration()) * t;
            }
        }
        return phases.get(phases.size() - 1).acceleration();
    }

    // Top speed (m/s) - the engine curve's last node (acceleration reaches 0 there).
    public double getMaxSpeed() {
        return this.maxSpeed;
    }

    // Max forward speed in km/h, for the HUD gauge frame mapping (frame 56 = max).
    public double getMaxSpeedKmh() {
        return this.maxSpeed * 3.6;
    }

    // Braking deceleration (m/s^2): the reference brake at REF_MASS & grip 1.0 (BRAKE_REF) scaled by
    // the tire grip limit (a high-grip tire brakes harder; the offroad 0.8g reduces it) and the weight
    // (a = F/m). Used for S braking and the drift's lateral speed bleed. Tuned a bit stronger than the
    // old flat 8.0 for the m12 (its 0.8g / 2865kg config: ~9.2 vs ~8.4 m/s^2). Docs: new-physics.md §7.
    private double brakeAccel() {
        return massScaled(BRAKE_REF * (this.maxLateralG / REF_GRIP));
    }

    // Reverse gear's top speed: 1/6 of the engine curve's top speed (docs/new-physics.md §7).
    private double reverseMaxSpeed() {
        return this.getMaxSpeed() / 6.0;
    }

    // Body lean per G, weight-scaled: the reference TILT_DEG_PER_G is tuned for REF_MASS; heavier
    // vehicles lean less per G (more planted), lighter ones lean more. The m12 (2865 kg) stays close
    // to the tuned 6 deg/g (~6.3) - see docs/new-physics.md §7.
    private double tiltDegPerG() {
        return TILT_DEG_PER_G * (REF_MASS / this.mass);
    }

    // Electronic stability curve: drift slide angle (deg, |velocityYaw - yaw|) -> with-turn steering
    // LOCK multiplier (the with-turn steering TARGET is scaled by it, capping how far the yaw can
    // rotate into the slide; the response rate is unchanged). Linear between nodes, clamped at both
    // ends. Sensitivity 1 = no lock (the FIRST node must be 1 - no lock at small angles); lower
    // values cap the with-turn steering (正打) harder. Counter-steering is never affected.
    private double stabilitySensitivity(double slideDeg) {
        List<StabilityNode> curve = this.electronicStability;
        if (curve.isEmpty()) {
            return 1.0;
        }
        if (slideDeg <= curve.get(0).angle()) {
            return curve.get(0).sensitivity();
        }
        for (int i = 1; i < curve.size(); i++) {
            StabilityNode a = curve.get(i - 1);
            StabilityNode b = curve.get(i);
            if (slideDeg <= b.angle()) {
                double t = (slideDeg - a.angle()) / Math.max(0.001, b.angle() - a.angle());
                return a.sensitivity() + (b.sensitivity() - a.sensitivity()) * t;
            }
        }
        return curve.get(curve.size() - 1).sensitivity();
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
    // The lazily-resolved vehicle (base + aggregated attributes). Used by the render model to apply
    // the chassis's "default appearance" bone hiding.
    public ResolvedVehicle getResolvedVehicle() {
        return this.resolveVehicle();
    }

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

    // --- Riding (data-driven seats from the chassis `passenger` list, docs/m12datasample.md) ---
    // Each rider is bound to a specific available seat (SEATS map: available-seat index -> passenger
    // UUID, server-authoritative and auto-synced), NOT to their position in the passenger list - so a
    // rider keeps their seat when others mount/dismount (vanilla's passenger-list compaction never
    // re-seats them; there is no auto take-over of the driver seat). The rider sitting in the driver
    // seat is the controlling passenger; a rider presses X (SwitchSeatPayload) to move to the next
    // free seat (e.g. a passenger taking over after the driver left). Seat capacity = the number of
    // seats whose `incompatible` attachment tags are not among the equipped parts; a chassis with no
    // `passenger` data keeps the legacy single driver seat.
    private boolean forceDismount; // allow a passenger off even while sneaking (vehicle destroyed)

    // The seats currently available to riders: the chassis `passenger` list filtered by the equipped
    // attachments - a seat is removed when an `incompatible` tag is equipped, and only exists while all
    // its `prerequisites` tags are equipped (docs/m12datasample.md).
    private List<SeatDef> availableSeats() {
        ResolvedVehicle v = this.resolveVehicle();
        if (v == null) {
            return List.of(SeatDef.DRIVER_DEFAULT);
        }
        List<SeatDef> seats = v.base().seats();
        if (seats == null || seats.isEmpty()) {
            return List.of(SeatDef.DRIVER_DEFAULT); // no seats defined: legacy single driver seat
        }
        Set<String> equippedTags = new HashSet<>();
        for (PartAppearance app : v.equippedParts().values()) {
            if (app.tag() != null) {
                equippedTags.add(app.tag());
            }
        }
        return seats.stream()
                .filter(s -> s.incompatible().stream().noneMatch(equippedTags::contains))
                .filter(s -> s.prerequisites().stream().allMatch(equippedTags::contains))
                .toList();
    }

    // --- Seat binding (SEATS: available-seat index -> passenger UUID). Mutations are server-only;
    // the map auto-syncs through the entity data watcher and is read on both sides. A binding whose
    // UUID no longer matches a current passenger counts as free (self-heals stale entries). ---

    private CompoundTag seatsMap() {
        return this.entityData.get(SEATS);
    }

    // The passenger seated at the given available-seat index (null = free / stale binding).
    private Entity passengerAt(int seatIdx) {
        String uuid = this.seatsMap().getString(Integer.toString(seatIdx));
        if (uuid.isEmpty()) {
            return null;
        }
        for (Entity p : this.getPassengers()) {
            if (uuid.equals(p.getUUID().toString())) {
                return p;
            }
        }
        return null;
    }

    // The available-seat index a passenger is bound to (-1 if not bound yet).
    private int seatIndexOf(Entity passenger) {
        String uuid = passenger.getUUID().toString();
        for (String k : this.seatsMap().getAllKeys()) {
            if (uuid.equals(this.seatsMap().getString(k))) {
                try {
                    return Integer.parseInt(k);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    private void setSeatBinding(Entity passenger, int seatIdx) {
        CompoundTag tag = this.seatsMap().copy();
        String uuid = passenger.getUUID().toString();
        for (String k : tag.getAllKeys()) { // drop the passenger's previous binding
            if (uuid.equals(tag.getString(k))) {
                tag.remove(k);
            }
        }
        tag.putString(Integer.toString(seatIdx), uuid);
        this.entityData.set(SEATS, tag);
    }

    private void clearSeatBinding(Entity passenger) {
        CompoundTag tag = this.seatsMap().copy();
        String uuid = passenger.getUUID().toString();
        boolean dirty = false;
        for (String k : tag.getAllKeys()) {
            if (uuid.equals(tag.getString(k))) {
                tag.remove(k);
                dirty = true;
            }
        }
        if (dirty) {
            this.entityData.set(SEATS, tag);
        }
    }

    // Lowest available-seat index not occupied by a current passenger (-1 if full). Also used as the
    // client-side fallback seat while a fresh binding is still syncing.
    private int firstFreeSeat() {
        List<SeatDef> seats = this.availableSeats();
        for (int i = 0; i < seats.size(); i++) {
            if (this.passengerAt(i) == null) {
                return i;
            }
        }
        return -1;
    }

    private boolean hasFreeSeat() {
        return this.getPassengers().size() < this.availableSeats().size();
    }

    // Server-only (called each server tick): reconcile the SEATS map with the actual passenger list -
    // drop bindings whose UUID no longer matches a rider, then bind any rider that has no seat to the
    // lowest free seat (the first rider / seat 0 = the driver seat). Repairs a lost binding (e.g. the
    // vehicle was reloaded while ridden) so every rider - the driver in particular - keeps a seat to
    // sit in, drive from, and X-switch away from. No-op when the map is already consistent.
    private void reconcileSeatBindings() {
        if (this.level().isClientSide) {
            return;
        }
        List<Entity> riders = this.getPassengers();
        CompoundTag map = this.seatsMap().copy();
        boolean dirty = false;
        if (riders.isEmpty()) {
            if (!map.isEmpty()) {
                this.entityData.set(SEATS, new CompoundTag());
            }
            return;
        }
        for (String key : List.copyOf(map.getAllKeys())) { // drop stale bindings
            String uuid = map.getString(key);
            boolean match = false;
            for (Entity p : riders) {
                if (uuid.equals(p.getUUID().toString())) {
                    match = true;
                    break;
                }
            }
            if (!match) {
                map.remove(key);
                dirty = true;
            }
        }
        int n = this.availableSeats().size();
        for (Entity p : riders) { // bind any rider missing a seat
            String uuid = p.getUUID().toString();
            boolean bound = false;
            for (String key : map.getAllKeys()) {
                if (uuid.equals(map.getString(key))) {
                    bound = true;
                    break;
                }
            }
            if (bound) {
                continue;
            }
            for (int i = 0; i < n; i++) {
                String key = Integer.toString(i);
                if (!map.contains(key)) {
                    map.putString(key, uuid);
                    dirty = true;
                    break;
                }
            }
        }
        if (dirty) {
            this.entityData.set(SEATS, map);
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        // Only a vehicle with driving physics can be ridden, by players, and only while a seat is free.
        return this.hasPhysics() && passenger instanceof Player && this.hasFreeSeat();
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        // Bind the new rider to the lowest free seat (server only - the synced SEATS map drives the
        // clients' seating). The first rider into an empty vehicle takes the driver seat.
        if (!this.level().isClientSide) {
            int seat = this.firstFreeSeat();
            if (seat >= 0) {
                this.setSeatBinding(passenger, seat);
            }
        }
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
        // Free the rider's seat on the server; the synced SEATS map then tells every client who is
        // left sitting where (a departed rider's stale binding is treated as free anyway).
        if (!this.level().isClientSide) {
            this.clearSeatBinding(passenger);
        }
    }

    @Override
    public LivingEntity getControllingPassenger() {
        // The rider bound to the driver seat drives. If nobody sits in the driver seat (the driver
        // left or moved to a passenger seat), the vehicle is NOT driven - passengers never take over
        // automatically (they press X to move into the free driver seat).
        List<SeatDef> seats = this.availableSeats();
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).driver()) {
                Entity driver = this.passengerAt(i);
                return driver instanceof LivingEntity living ? living : null;
            }
        }
        return null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // Car key: right-click a configured vehicle to save its chassis + parts into the key and
        // despawn it. Takes priority over mounting. A key binds exactly one vehicle - once bound it
        // does nothing to other vehicles (no re-bind, no swallow).
        ItemStack held = player.getItemInHand(hand);
        if (held.is(HaloOmniMotive.CAR_KEY.get())) {
            if (CarKeyItem.isBound(held)) {
                return InteractionResult.FAIL; // already holds a vehicle record - leave this one alone
            }
            String id = this.entityData.get(VEHICLE);
            if (!id.isEmpty()) {
                if (!this.level().isClientSide) {
                    CarKeyItem.bindVehicle(held, id, readPartsFromTag(this.entityData.get(PARTS)));
                    this.discard();
                }
                return InteractionResult.SUCCESS;
            }
            // bare placeholder (no configured chassis): fall through to the normal mount behaviour.
        }
        // Mount a free seat (the empty vehicle's first rider becomes the driver at seat 0; further
        // riders take the next available passenger seat). A bare placeholder has no physics, so it is
        // never ridable. Sneaking is blocked (vanilla) - riders exit via the hold-J dismount instead.
        if (!this.level().isClientSide && this.hasPhysics()
                && this.hasFreeSeat() && !player.isShiftKeyDown()) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return super.interact(player, hand);
    }

    // The seat a rider is bound to (or the nearest fallback while a fresh binding syncs), or null when
    // the entity is not a passenger of this vehicle.
    private SeatDef riderSeat(Entity rider) {
        if (!this.hasPassenger(rider)) {
            return null;
        }
        List<SeatDef> seats = this.availableSeats();
        if (seats.isEmpty()) {
            return null;
        }
        int seatIdx = this.seatIndexOf(rider);
        if (seatIdx < 0) {
            // Binding not synced yet (right after a mount): approximate with the lowest free seat so a
            // still-seated passenger never snaps into the driver seat.
            seatIdx = this.firstFreeSeat();
        }
        if (seatIdx < 0) {
            seatIdx = 0;
        }
        return seats.get(Math.min(seatIdx, seats.size() - 1));
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        // Seat offsets come from the chassis `passenger` data (vehicle-local, see docs/m12datasample.md)
        // and are selected by the rider's bound seat (SEATS), not by passenger-list index - so riders
        // keep their seat when others come and go. The renderer rotates the model by (180 - yaw) while
        // this attachment uses -yaw, so the local X sign is flipped relative to the rendered model: the
        // m12 data's driver seat at x=+0.5 sits on the model's left (the driver side), the front
        // passenger at x=-0.5 on the right (co-driver). Vec3.yRot takes radians and negated yaw.
        SeatDef seat = this.riderSeat(entity);
        if (seat == null) {
            seat = SeatDef.DRIVER_DEFAULT;
        }
        return new Vec3(seat.x(), seat.y(), seat.z()).yRot(-this.getYRot() * (float) (Math.PI / 180.0));
    }

    // Whether a rider's seat restricts their look to a yaw arc (SeatDef yaw min/max).
    public boolean seatRestrictsYaw(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        return seat != null && seat.hasYawRange();
    }

    // The world-space point a rider's first-person camera is bound to when their seat has "use advanced
    // first-person": the seat's "advanced first-person offset" (a vehicle-local point, relative to the
    // model's base bone pivot = the vehicle origin) rotated with the vehicle's yaw, same local frame as
    // the seat offsets. Null when the seat does not bind the first-person view.
    public Vec3 firstPersonCameraAnchor(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasAdvancedFirstPerson()) {
            return null;
        }
        Vec3 local = seat.cameraOffset();
        if (local == null) {
            return null;
        }
        Vec3 rotated = new Vec3(local.x, local.y, local.z).yRot(-this.getYRot() * (float) (Math.PI / 180.0));
        return new Vec3(this.getX() + rotated.x, this.getY() + rotated.y, this.getZ() + rotated.z);
    }

    // The world-space anchor of a rider's advanced third-person back camera (their seat's "advanced
    // third-person offset".anchor rotated with the vehicle's yaw - the chase camera's rotation center),
    // or null when the seat does not enable advanced third-person. The vehicle's own position/yaw are
    // interpolated by the render partial tick so the anchor (and thus the camera) tracks the smoothed
    // model instead of stepping once per tick (which made the view jitter).
    public Vec3 thirdPersonCameraAnchor(Entity rider, float partialTick) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasAdvancedThirdPerson()) {
            return null;
        }
        Vec3 local = seat.thirdPersonAnchor();
        if (local == null) {
            return null;
        }
        double px = Mth.lerp(partialTick, this.xo, this.getX());
        double py = Mth.lerp(partialTick, this.yo, this.getY());
        double pz = Mth.lerp(partialTick, this.zo, this.getZ());
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        Vec3 rotated = new Vec3(local.x, local.y, local.z).yRot(-yaw * (float) (Math.PI / 180.0));
        return new Vec3(px + rotated.x, py + rotated.y, pz + rotated.z);
    }

    // The retreat distance (blocks) from the anchor for a rider's advanced third-person back camera,
    // or -1 when the seat does not enable it.
    public double thirdPersonCameraDistance(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        return (seat != null && seat.hasAdvancedThirdPerson()) ? seat.thirdPersonDistance() : -1.0;
    }

    // Clamp a rider's look yaw (degrees) into their seat's allowed arc (max < min = the back half).
    public float clampRiderYaw(Entity rider, float yaw) {
        SeatDef seat = this.riderSeat(rider);
        return seat == null ? yaw : (float) seat.clampYaw(yaw);
    }

    // Server-only: keep every rider's look inside their seat's yaw arc (e.g. a rear hitch can only face
    // backward). Enforced on the authoritative copy so remote viewers see it too; the rider's own client
    // clamps identically (HaloOmniMotiveClient), so there is no fight between the two sides.
    private void clampRiderYaws() {
        if (this.level().isClientSide) {
            return;
        }
        for (Entity passenger : this.getPassengers()) {
            SeatDef seat = this.riderSeat(passenger);
            if (seat != null && seat.hasYawRange()) {
                passenger.setYRot((float) seat.clampYaw(passenger.getYRot()));
            }
        }
    }

    // Server-side (X key, SwitchSeatPayload): move a rider to the next free available seat, cycling
    // forward from their current one. A passenger who lands on the driver seat becomes the driver; a
    // driver who moves to a passenger seat hands over control. Does nothing when no other seat is free.
    public void switchToNextFreeSeat(Entity rider) {
        if (this.level().isClientSide) {
            return;
        }
        int cur = this.seatIndexOf(rider);
        if (cur < 0) {
            return; // not seated
        }
        int n = this.availableSeats().size();
        if (n < 2) {
            return;
        }
        for (int step = 1; step <= n; step++) {
            int candidate = (cur + step) % n;
            if (this.passengerAt(candidate) == null) {
                this.setSeatBinding(rider, candidate);
                return;
            }
        }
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
    // onto obstacles up to the tire's "Overcoming heights" when it is grounded and its forward
    // movement is blocked. Walls higher than that cannot be climbed.
    @Override
    public float maxUpStep() {
        return (float) this.overcomingHeights;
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
        // Server: keep the SEATS map aligned with the passenger list - bind any rider missing a seat
        // and drop stale entries. Heals riders whose binding was lost (e.g. the vehicle reloaded while
        // ridden), so the driver keeps a seat to drive and to X-switch away from. No-op when synced.
        this.reconcileSeatBindings();
        // Server: hold riders in yaw-constrained seats (rear hitch, etc.) to their seat's look arc.
        this.clampRiderYaws();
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

    // --- Physics subsystems (modular; see docs/new-physics.md). updatePhysics orchestrates; each
    // subsystem reads/writes entity state or returns a derived value, so every piece is readable
    // and every tunable is data-driven. ---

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

        boolean steering = a != d;
        // A = left = decreasing yaw (sign verified in-game); mirrored while reversing.
        int turn = this.reversing ? (a ? 1 : -1) : (a ? -1 : 1);
        // Gripped target turn rate, speed-damped (steerSpeedDamp): a fast car reaches a smaller max lock.
        double omega = steering ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp()) : 0.0;
        // Drift target may exceed the kinematic rate; floored so a low-speed drift rotates instead of
        // pushing wide, ramped in with speed (full by drift-entry speed, phases out above speed/8 > 1.5).
        double floorRamp = Mth.clamp((this.speed - DRIFT_FLOOR_START) / (DRIFT_FLOOR_FULL - DRIFT_FLOOR_START), 0.0, 1.0);
        double driftOmega = steering
                ? Math.min(Math.max(this.speed / this.turnRadius, DRIFT_MIN_OMEGA * floorRamp), OMEGA_CAP * this.steerSpeedDamp())
                : 0.0;

        this.updateSteering(steering, turn, omega, driftOmega, driver);
        double intendedLatG = steering ? this.speed * omega / GRAVITY : 0.0;
        this.updateSlipAndDrift(steering, intendedLatG);

        // Decompose the velocity into forward (along heading) and lateral (perpendicular) components.
        double slideRad = Math.toRadians(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        double forward = this.speed * Math.cos(slideRad);
        double lateral = this.speed * Math.sin(slideRad);

        forward = this.updateLongitudinal(w, s, forward);
        forward = this.updateTurnDrag(forward);
        lateral = this.updateLateral(lateral);

        this.rebuildVelocity(forward, lateral);
        this.updateRecovery();
        this.updateWallClamp();
        this.updateGForces(prevSpeed);
    }

    // Steering: the heading's yaw rate - gripped steering ramps linearly toward the target; during a
    // drift the small-angle gripped feel blends into the drift model (exponential approach to the
    // higher driftOmega with inertia, releases hold momentum). Also tracks the visual steerAngle.
    private void updateSteering(boolean steering, int turn, double omega, double driftOmega, Player driver) {
        this.prevSteerAngle = this.steerAngle;
        float targetSteer = (driver != null && driver.xxa != 0.0f) ? -driver.xxa * this.steerMaxDeg() : 0.0f;
        this.steerAngle += (targetSteer - this.steerAngle) * Mth.clamp(STEER_SMOOTH_RATE * DT, 0.0f, 1.0f);

        if (this.drifting) {
            double slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            double angleFactor = Mth.clamp(slide / DRIFT_COUNTER_FULL_ANGLE, 0.0, 1.0);

            boolean counterSteer = steering && (turn * this.yawRate) < 0.0;
            // Electronic stability ("balanced electronic devices"): during a drift the slide angle
            // (deg between the velocity and the heading) LOCKS with-turn steering (正打) - the
            // steering TARGET (omega/driftOmega) is scaled by the sensitivity curve, so the yaw rate
            // can't rotate further into the slide than the lock allows. The response rate is unchanged
            // (this is a lock, not a sensitivity change). Counter-steering (反打) / release unaffected.
            double stabSens = steering && !counterSteer ? this.stabilitySensitivity(slide) : 1.0;

            double grippedTarget = steering ? turn * omega * stabSens : 0.0;
            double grippedRamp = !steering
                    ? STEER_RAMP_RATE
                    : this.speedScaledSteerRamp((turn * this.yawRate) < 0.0 ? DRIFT_SMALL_COUNTER_RAMP : DRIFT_SMALL_RAMP_RATE);
            double grippedYaw = this.yawRate < grippedTarget
                    ? Math.min(grippedTarget, this.yawRate + grippedRamp * DT)
                    : Math.max(grippedTarget, this.yawRate - grippedRamp * DT);

            double driftTarget = steering ? turn * driftOmega * stabSens : this.yawRate;
            double base = counterSteer
                    ? Mth.lerp(angleFactor, massScaled(DRIFT_LOW_INERTIA_RESPONSE), massScaled(DRIFT_COUNTER_RESISTANCE))
                    : Mth.lerp(angleFactor, massScaled(DRIFT_LOW_INERTIA_RESPONSE), massScaled(DRIFT_STEER_INERTIA));
            double response = base / (1.0 + this.speed * INERTIA_SPEED_SCALE);
            double driftYaw = this.yawRate + (driftTarget - this.yawRate) * Math.min(response * DT, 1.0);

            this.yawRate = Mth.lerp(angleFactor, grippedYaw, driftYaw);
        } else {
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
        }
        this.setYRot(this.getYRot() + (float) (this.yawRate * DT * 180.0 / Math.PI));
    }

    // Slip accumulation + drift state machine. Grip breaks when the accumulated INTENDED lateral G
    // exceeds the tire's grip limit (maxLateralG); recovery when the slide-G drops below maxLateralG*0.5.
    private void updateSlipAndDrift(boolean steering, double intendedLatG) {
        if (steering) {
            this.slip = Math.min(this.slip + intendedLatG * DT, SLIP_CAP);
        } else {
            this.slip = Math.max(0.0, this.slip - SLIP_DECAY_RATE * DT);
        }

        if (this.drifting) {
            this.driftTimer += DT;
            float slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            double driftG = slide / DRIFT_SLIDE_FULL_G_DEG;
            // Ends once released and the slide drops below the grip-recovery threshold, or when the
            // vehicle effectively stops. Gated on DRIFT_MIN_TIME so rapid taps don't kill a fresh drift.
            if ((this.driftTimer > DRIFT_MIN_TIME && !steering && driftG < this.maxLateralG * 0.5) || this.speed < STOP_DRIFT_SPEED) {
                this.drifting = false;
                this.recovering = true;
                this.driftTimer = 0.0;
                this.slip = 0.0; // grip re-engages: clear the spent load so a re-drift has to re-accumulate it
            }
        } else if (!this.reversing && intendedLatG > this.maxLateralG && this.slip > this.maxLateralG) {
            // Entry is NOT blocked while recovering: rapid re-taps re-slip during the realign; slip
            // was reset on recovery entry, so a casual steer does not instantly re-slip.
            this.drifting = true;
            this.recovering = false;
            this.slip = 0.0;
            this.driftTimer = 0.0; // start the minimum-duration window (slide needs time to kick out)
        }
    }

    // Forward/brake/reverse: W accelerates via the engine curve, S brakes then reverses once stopped.
    private double updateLongitudinal(boolean w, boolean s, double forward) {
        if (this.reversing) {
            if (s) {
                forward -= massScaled(REVERSE_ACCEL) * DT;
            } else if (w) {
                forward += massScaled(REVERSE_BRAKE) * DT;
            } else {
                forward += massScaled(NATURAL_DECEL) * DT;
            }
            forward = Math.max(forward, -this.reverseMaxSpeed()); // cap reverse at 1/6 of top speed
            if (forward >= 0.0) {
                forward = 0.0;
                this.reversing = false; // braked/coasted to a stop: exit reverse
            }
        } else if (w) {
            forward += massScaled(this.getAcceleration(this.speed)) * DT;
        } else if (s) {
            forward -= this.brakeAccel() * DT;
            if (forward < 0.0) {
                forward = 0.0; // brake to a stop
            }
            // Stopped (or nearly) while still holding S -> engage reverse (drift/recover cleared).
            if (this.speed < REVERSE_ENTER_SPEED) {
                this.reversing = true;
                this.drifting = false;
                this.recovering = false;
                this.slip = 0.0;
            }
        } else {
            forward -= massScaled(NATURAL_DECEL) * DT;
            if (forward < 0.0) {
                forward = 0.0;
            }
        }
        return forward;
    }

    // Turning bleeds speed: cornering drag proportional to the actual turn rate.
    private double updateTurnDrag(double forward) {
        if (this.yawRate != 0.0) {
            double turnDrag = TURN_DRAG_COEFF * this.speed * Math.abs(this.yawRate) * DT;
            if (forward > 0.0) {
                forward = Math.max(0.0, forward - turnDrag);
            } else if (forward < 0.0) {
                forward = Math.min(0.0, forward + turnDrag);
            }
        }
        return forward;
    }

    // Lateral: during a drift it bleeds at the braking rate; gripped (not recovering / wall-sliding)
    // it locks the velocity to the heading.
    private double updateLateral(double lateral) {
        if (this.drifting) {
            double latDecay = this.brakeAccel() * DT; // lateral loss at the same efficiency as braking
            if (Math.abs(lateral) <= latDecay) {
                lateral = 0.0;
            } else {
                lateral -= Math.copySign(latDecay, lateral);
            }
        } else if (!this.recovering && !this.wallSliding) {
            lateral = 0.0;
        }
        return lateral;
    }

    // Rebuild speed + velocity direction from the forward/lateral components.
    private void rebuildVelocity(double forward, double lateral) {
        this.speed = Math.sqrt(forward * forward + lateral * lateral);
        if (this.speed > this.getMaxSpeed()) {
            this.speed = this.getMaxSpeed();
        }
        if (this.speed < 1.0e-3) {
            this.speed = 0.0;
            this.velocityYaw = this.getYRot();
        } else {
            this.velocityYaw = this.getYRot() + (float) Math.toDegrees(Math.atan2(lateral, forward));
        }
    }

    // Recovering: realign the velocity toward the heading (exponential ease-out, continuous with the
    // drift tail and no dead stop at the end - see docs/new-physics.md).
    private void updateRecovery() {
        if (this.recovering) {
            float diff = Mth.wrapDegrees(this.velocityYaw - this.getYRot());
            double remaining = diff * (1.0 - Mth.clamp(GRIP_RECOVERY * DT, 0.0, 1.0));
            if (Math.abs(remaining) < 0.5) { // within ~0.5 deg: grip is fully re-established
                this.velocityYaw = this.getYRot();
                this.recovering = false;
            } else {
                this.velocityYaw = this.getYRot() + (float) remaining;
            }
        }
    }

    // While sliding along a wall, keep the velocity on the wall plane (see docs/new-physics.md).
    private void updateWallClamp() {
        if (this.wallSliding) {
            this.clampVelocityToWall();
        }
    }

    // G-forces for the body lean + broadcast physics-derived animation state to remote clients.
    private void updateGForces(double prevSpeed) {
        this.signedLatG = this.speed * this.yawRate / GRAVITY;
        this.longG = (this.speed - prevSpeed) / DT / GRAVITY;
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
        double gDegPerG = this.tiltDegPerG();
        double gPitch = gDegPerG * lonG; // accel -> squat (nose up), brake -> dive (nose down)
        double gRoll = gDegPerG * latG;  // cornering -> lean (sign verified in-game)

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
        // Reliability damage reduction, halved overall (reliability * typeMult * 0.5).
        double reduction = Math.min(1.0, this.reliability * typeMult * 0.5);
        this.setHealth(this.health - (float) (amount * (1.0 - reduction)));
        return true;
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
