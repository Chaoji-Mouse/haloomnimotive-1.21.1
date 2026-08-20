package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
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

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

// M12 Warthog vehicle entity (S1-2 early driving physics, see docs/physics.md).
// Ground-hugging custom physics: W/S accelerate & brake, A/D steer with a fixed turn
// radius, lateral-G drift, angle-based collision penalties, and 2-block climbing.
// Physics run server-side only; the client follows synced position/yaw.
public class M12Vehicle extends Entity implements GeoEntity {
    // --- Physics constants (docs/physics.md) ---
    private static final double DT = 1.0 / 20.0;           // seconds per tick
    private static final double MAX_SPEED = 100.0 / 3.6;   // 100 km/h = 27.78 m/s
    private static final double ACCEL = 2.5;               // m/s^2 (W)
    private static final double BRAKE = 8.0;               // m/s^2 (S)
    private static final double NATURAL_DECEL = 2.5;       // m/s^2 (no input)
    private static final double TURN_RADIUS = 8.0;         // m at full lock (below cap)
    private static final double OMEGA_CAP = 2.0;           // rad/s
    private static final double DRIFT_MIN_OMEGA = 1.5;     // rad/s, floor for the drift target yaw rate (kills low-speed understeer)
    private static final double DRIFT_FLOOR_START = 4.0;   // m/s: the drift min-omega floor starts ramping in at this speed
    private static final double DRIFT_FLOOR_FULL = 9.0;    // m/s: the drift min-omega floor is fully active at this speed (~drift entry)
    private static final double STOP_DRIFT_SPEED = 0.5;    // m/s: below this the drift ends (vehicle effectively stopped)
    private static final double DRIFT_STEER_INERTIA = 8.0;   // 1/s, yaw rate follows input during a drift (with-turn fine-tune)
    private static final double DRIFT_COUNTER_RESISTANCE = 2.0; // 1/s, much stronger resistance when counter-steering
    private static final double INERTIA_SPEED_SCALE = 0.12;  // per m/s: drift inertia grows with speed
    private static final double STEER_RAMP_RATE = 3.0;       // rad/s^2, linear steering-rate ramp (gripped, no instant lock)
    private static final double STEER_COUNTER_RAMP_RATE = 3.0; // rad/s^2, ramp when counter-steering (wheel not back to center yet; same as base for now, tunable separately)
    private static final double GRAVITY = 9.81;            // m/s^2
    private static final double DRIFT_G_ENTER = 1.0;       // grip limit: steering lateral G needed to start a drift (~25 km/h with R=5)
    private static final double DRIFT_G_EXIT = 0.4;        // slide-based G below which a drift ends
    private static final double DRIFT_SLIDE_FULL_G_DEG = 50.0; // slide angle that counts as 1.0 slide-G
    private static final double GRIP_RECOVERY = 2.0;       // rad/s, smooth realign after a drift
    private static final double STEP_HEIGHT = 2.0;         // max climbable obstacle height (blocks)

    // --- Vehicle dimensions (blocks; the ~6 block long model overhangs the square box, tune in-game) ---
    public static final float WIDTH = 2.6f;   // square collision footprint side
    public static final float HEIGHT = 2.2f;  // collision height
    private static final double SNAP_DISTANCE = 16.0;  // blocks: terrain raycast range for the descent
    private static final double MAX_FALL_SPEED = 15.0; // m/s, max descent rate toward the ground

    // --- Physics state (server-side) ---
    private double speed;        // m/s along the velocity direction
    private float velocityYaw;   // horizontal direction of travel (degrees)
    private double yawRate;      // rad/s, heading angular velocity (steering inertia)
    private boolean drifting;    // grip lost, sliding
    private boolean recovering;  // realigning velocity toward heading after a drift
    private double fallSpeed;    // m/s, downward when airborne

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public M12Vehicle(EntityType<? extends M12Vehicle> type, Level level) {
        super(type, level);
    }

    // --- GeckoLib (no animations yet) ---
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    // --- Synced data / save (nothing custom for S1-2; base data is registered in the Entity constructor) ---
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    // --- Riding (single driver seat for S1-2) ---
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty() && passenger instanceof Player;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return this.getFirstPassenger() instanceof LivingEntity living ? living : null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!this.level().isClientSide && this.getPassengers().isEmpty() && !player.isShiftKeyDown()) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return super.interact(player, hand);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        // Driver seat: slightly left of the vehicle center, at cabin height, rotated with the body.
        // Vec3.yRot takes radians and negated yaw (matches vanilla Boat).
        return new Vec3(-0.9, this.cabinSeatHeight(), 0.0).yRot(-this.getYRot() * (float) (Math.PI / 180.0));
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
        if (this.level().isClientSide) {
            // The driver's client predicts the vehicle (isControlledByLocalInstance is true when the
            // controlling passenger is the local player), so it renders smoothly with zero input lag;
            // server position packets are skipped for it, so prediction is the only mover. Remote and
            // parked vehicles are not locally controlled and just follow the server's synced stream.
            if (this.isControlledByLocalInstance()) {
                this.runPhysicsAndMove();
            }
            return;
        }
        this.runPhysicsAndMove();
    }

    // Server-side physics + movement (and client-side prediction for the local driver).
    private void runPhysicsAndMove() {
        boolean debugLog = !this.level().isClientSide && this.tickCount % 20 == 0;
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("M12 tick={} pos={} yaw={} speed={} driver={}",
                    this.tickCount, this.blockPosition(), this.getYRot(), (float) this.speed,
                    this.getControllingPassenger() instanceof Player d ? d.getName().getString() : "-");
        }

        this.updatePhysics();
        this.tryClimb();
        // Natural movement: a capped descent rate toward the terrain below is combined with the
        // horizontal displacement, and move() collision stops the vehicle exactly at the surface.
        this.updateFallSpeed();
        Vec3 h = this.horizontalDisplacement();
        Vec3 disp = new Vec3(h.x, -this.fallSpeed * DT, h.z);
        this.setDeltaMovement(disp);
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("M12 move pre  pos={} disp=({},{},{}) speed={} fall={}",
                    this.position(), (float) disp.x, (float) disp.y, (float) disp.z, (float) this.speed, (float) this.fallSpeed);
        }
        this.move(MoverType.SELF, this.getDeltaMovement());
        if (debugLog) {
            HaloOmniMotive.LOGGER.info("M12 move post pos={} hColl={}",
                    this.position(), this.horizontalCollision);
        }
        if (this.verticalCollisionBelow) {
            this.fallSpeed = 0.0;
        }
    }

    private void updatePhysics() {
        Player driver = this.getControllingPassenger() instanceof Player p ? p : null;
        boolean w = driver != null && driver.zza > 0.0f;
        boolean s = driver != null && driver.zza < 0.0f;
        boolean a = driver != null && driver.xxa > 0.0f;
        boolean d = driver != null && driver.xxa < 0.0f;

        // DEBUG: throttled diagnostics (server only, remove after tuning)
        if (driver != null && !this.level().isClientSide && this.tickCount % 20 == 0) {
            HaloOmniMotive.LOGGER.info("M12 input zza={} xxa={} w={} s={} a={} d={} speed={} drifting={}",
                    driver.zza, driver.xxa, w, s, a, d, (float) this.speed, this.drifting);
        }

        // Steering. Gripped steering ramps up linearly (no instant full lock); during a drift the
        // heading carries inertia that scales with speed (higher speed -> stronger resistance).
        boolean steering = a != d;
        double omega = steering ? Math.min(this.speed / TURN_RADIUS, OMEGA_CAP) : 0.0;
        // During a drift the rear slides out, so the target yaw rate may exceed the kinematic
        // (gripped) turn rate. Floor it so a low-speed drift actually rotates instead of pushing
        // wide (understeer): at low speed speed/8 is tiny, which keeps the drift radius pinned to
        // TURN_RADIUS. The floor is ramped in with speed so a car slowing toward a stop loses its
        // drift rotation instead of spinning in place (the raw floor would force 1.5 rad/s even at
        // 0 speed); it is fully active by the drift-entry speed and phases out once speed/8 exceeds
        // DRIFT_MIN_OMEGA (>12 m/s), with OMEGA_CAP bounding it above. Gripped steering keeps using
        // the kinematic omega; the drift-entry lateral-G check below uses the ACTUAL yaw rate.
        double floorRamp = Mth.clamp((this.speed - DRIFT_FLOOR_START) / (DRIFT_FLOOR_FULL - DRIFT_FLOOR_START), 0.0, 1.0);
        double driftOmega = steering
                ? Math.min(Math.max(this.speed / TURN_RADIUS, DRIFT_MIN_OMEGA * floorRamp), OMEGA_CAP)
                : 0.0;
        int turn = a ? -1 : 1; // A = left = decreasing yaw (sign to verify in-game)
        if (this.drifting) {
            // Drift steering carries inertia: the yaw rate follows input but builds/decays slowly,
            // and the resistance scales with speed. With no input the current rotation is HELD
            // (the drift keeps turning); counter-steering (input opposite the current rotation)
            // faces much stronger resistance, so the player has to fight the drift's momentum.
            double targetYawRate = steering ? turn * driftOmega : this.yawRate;
            boolean counterSteer = steering && (turn * this.yawRate) < 0.0;
            double base = counterSteer ? DRIFT_COUNTER_RESISTANCE : DRIFT_STEER_INERTIA;
            double response = base / (1.0 + this.speed * INERTIA_SPEED_SCALE);
            this.yawRate += (targetYawRate - this.yawRate) * response * DT;
            this.setYRot(this.getYRot() + (float) (this.yawRate * DT * 180.0 / Math.PI));
        } else {
            // Gripped: the steering rate ramps up/down linearly toward the target - pressing A/D
            // does not instantly snap to full lock, and releasing linearly returns to center.
            // Counter-steering (input opposite the current rotation, the wheel hasn't returned to
            // center yet) uses its own ramp rate; once the yaw rate matches the input side it
            // falls back to the base rate.
            double targetYawRate = steering ? turn * omega : 0.0;
            double rampRate = (steering && (turn * this.yawRate) < 0.0)
                    ? STEER_COUNTER_RAMP_RATE : STEER_RAMP_RATE;
            if (this.yawRate < targetYawRate) {
                this.yawRate = Math.min(targetYawRate, this.yawRate + rampRate * DT);
            } else if (this.yawRate > targetYawRate) {
                this.yawRate = Math.max(targetYawRate, this.yawRate - rampRate * DT);
            }
            this.setYRot(this.getYRot() + (float) (this.yawRate * DT * 180.0 / Math.PI));
        }

        // Lateral G the vehicle is ACTUALLY experiencing - used to ENTER a drift. Uses the real
        // yaw rate (updated above) instead of the target omega, so a drift starts only when the
        // car is actually cornering above the grip limit (a quick A/D tap doesn't build enough
        // yaw to trip it). At full lock the settled yaw rate still equals the kinematic omega,
        // so the trigger speed (~32 km/h) is unchanged.
        double lateralG = steering ? this.speed * Math.abs(this.yawRate) / GRAVITY : 0.0;

        // Drift state machine.
        // A drift is entered from steering lateral G. While steering input is held it never exits,
        // so the slide has time to develop (otherwise the slide is still ~0 right after entry and
        // the exit check would end the drift instantly). It resolves when the player releases the
        // turn and the slide (angle between velocity and heading) drops below the exit threshold.
        if (this.drifting) {
            float slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            double driftG = slide / DRIFT_SLIDE_FULL_G_DEG;
            // The drift also ends once the vehicle effectively stops - a stopped car isn't
            // drifting, and holding the steering must not let it rotate in place.
            if ((!steering && driftG < DRIFT_G_EXIT) || this.speed < STOP_DRIFT_SPEED) {
                this.drifting = false;
                this.recovering = true;
            }
        } else if (!this.recovering && lateralG > DRIFT_G_ENTER) {
            this.drifting = true;
            this.recovering = false;
        }

        // Decompose the velocity into a forward component (along the heading) and a lateral
        // component (perpendicular). Forward is driven by W/S; during a drift the LATERAL
        // component bleeds off at the braking rate, so a drift loses sideways speed, not the
        // whole speed.
        double slideRad = Math.toRadians(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        double forward = this.speed * Math.cos(slideRad);
        double lateral = this.speed * Math.sin(slideRad);

        if (w) {
            forward += ACCEL * DT;
        } else if (s) {
            forward -= BRAKE * DT;
        } else {
            forward -= NATURAL_DECEL * DT;
        }
        // No reverse gear: the forward component never goes negative. Without this clamp, an
        // overshot decel makes `forward` negative and the rebuilt velocity points backwards
        // (speed = |forward|, yaw + 180), so the vehicle keeps reversing with no input.
        if (forward < 0.0) {
            forward = 0.0;
        }

        if (this.drifting) {
            double latDecay = BRAKE * DT; // lateral loss at the same efficiency as braking
            if (Math.abs(lateral) <= latDecay) {
                lateral = 0.0;
            } else {
                lateral -= Math.copySign(latDecay, lateral);
            }
        } else if (!this.recovering) {
            lateral = 0.0; // gripped: velocity locked to the heading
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

        // Recovering: realign the velocity toward the heading smoothly at the grip rate.
        if (this.recovering) {
            float diff = Mth.wrapDegrees(this.velocityYaw - this.getYRot());
            float step = (float) (GRIP_RECOVERY * DT * 180.0 / Math.PI);
            if (Math.abs(diff) <= step) {
                this.velocityYaw = this.getYRot();
                this.recovering = false;
            } else {
                this.velocityYaw -= Math.copySign(step, diff);
            }
        }
    }

    // Per-tick horizontal displacement (blocks) along the velocity direction.
    // MC yaw convention: forward = (-sin(yaw), cos(yaw)) (see Vec3.directionFromRotation).
    private Vec3 horizontalDisplacement() {
        double yawRad = Math.toRadians(this.velocityYaw);
        double dist = this.speed * DT;
        return new Vec3(-dist * Math.sin(yawRad), 0.0, dist * Math.cos(yawRad));
    }

    // Step up obstacles up to 2 blocks high (probe the column ahead of the vehicle)
    private void tryClimb() {
        if (this.speed <= 0.0) {
            return;
        }
        // Probe along the direction of travel (velocity), at the front of the collision box
        double yawRad = Math.toRadians(this.velocityYaw);
        double frontX = this.getX() - Math.sin(yawRad) * (WIDTH / 2.0 + 0.3);
        double frontZ = this.getZ() + Math.cos(yawRad) * (WIDTH / 2.0 + 0.3);
        double bottom = this.getY(); // AABB bottom is at the entity position

        // +epsilon so the flat-ground block right below the bottom isn't mistaken for a wall
        BlockPos front = BlockPos.containing(frontX, bottom + 0.001, frontZ);
        int climb = 0;
        for (int dy = 0; dy <= (int) STEP_HEIGHT; dy++) {
            BlockState state = this.level().getBlockState(front.above(dy));
            if (state.isAir() || state.canBeReplaced()) {
                break;
            }
            climb = dy + 1;
        }
        if (climb <= 0 || climb > STEP_HEIGHT) {
            return;
        }
        // The space above the wall must be passable so the vehicle can drive over
        BlockState aboveTop = this.level().getBlockState(front.above(climb));
        if (!aboveTop.isAir() && !aboveTop.canBeReplaced()) {
            return;
        }
        double wallTopY = Math.floor(bottom) + climb;
        if (wallTopY > this.getY() + 0.01) {
            this.setPos(this.getX(), wallTopY, this.getZ());
        }
    }

    // Descent rate toward the terrain below, capped at MAX_FALL_SPEED. Applied via deltaMovement
    // + move(), so the vehicle settles on the surface through collision instead of a setPos teleport.
    private void updateFallSpeed() {
        double bottom = this.getY(); // AABB bottom is at the entity position
        Vec3 from = new Vec3(this.getX(), bottom + 0.1, this.getZ());
        Vec3 to = new Vec3(this.getX(), bottom - SNAP_DISTANCE, this.getZ());
        BlockHitResult hit = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            double gap = bottom - hit.getLocation().y;
            this.fallSpeed = gap > 0.01 ? Math.min(gap / DT, MAX_FALL_SPEED) : 0.0;
        } else {
            this.fallSpeed += GRAVITY * DT; // no ground within range: fall naturally
            this.fallSpeed = Math.min(this.fallSpeed, MAX_FALL_SPEED);
        }
    }

}
