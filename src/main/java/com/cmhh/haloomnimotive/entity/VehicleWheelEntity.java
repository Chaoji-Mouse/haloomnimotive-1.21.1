package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.VehicleMenu;
import com.cmhh.haloomnimotive.mixin.LivingEntityJumpingAccessor;
import com.cmhh.haloomnimotive.network.VehicleBrakeStatePayload;
import com.cmhh.haloomnimotive.network.VehicleImpactEventPayload;
import com.cmhh.haloomnimotive.network.VehicleInfoPayload;
import com.cmhh.haloomnimotive.network.VehicleMotionStatePayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.ArmorMath;
import com.cmhh.haloomnimotive.pack.model.ArmorSet;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.Ballistics;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.ChassisSoundSpec;
import com.cmhh.haloomnimotive.pack.model.ObbUnit;
import com.cmhh.haloomnimotive.pack.model.EngineSoundSpec;
import com.cmhh.haloomnimotive.pack.model.GradePhysics;
import com.cmhh.haloomnimotive.pack.model.HitboxDef;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.PartSoundSpec;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.StabilityNode;
import com.cmhh.haloomnimotive.pack.model.TurretTraverse;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponEntry;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;
import com.cmhh.haloomnimotive.storage.PartStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Optional;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

// Generic vehicle entity (haloomnimotive:vehicle_wheel). Its appearance and physics are driven by the
// content-pack registry (see docs/architecture.md §4): the synced `vehicle` id resolves to a base part
// (drives the main GeoModel and gates the physics) plus layered parts (wheel/engine/turret/... rendered
// on the base's bones). A bare/unknown vehicle is a static placeholder (placeholder model, no physics,
// not drivable). The chassis `physics` field selects the driving model:
//   - vehicle_wheel: W/S accelerate & brake, A/D steer with a fixed turn radius, lateral-G drift,
//     holding SPACE is the handbrake (clutch out, engine idles, rear tires forced into the slip state);
//   - vehicle_track: differential track speeds, neutral steer with a dual-flow transmission, no drift
//     (docs/new-physics.md §11).
// Both share gravity + vanilla maxUpStep climbing. Physics run server-side only; the driver's client
// predicts, others follow synced position/yaw.
public class VehicleWheelEntity extends Entity implements GeoEntity {
    // --- Physics constants (docs/new-physics.md) ---
    private static final double DT = 1.0 / 20.0;           // seconds per tick
    private static final double MAX_SPEED = 100.0 / 3.6;   // 100 km/h = 27.78 m/s
    private static final double ACCEL = 2.5;               // m/s^2 (W)
    private static final double BRAKE_REF = 11.0;          // m/s^2 (S): reference brake at REF_MASS & grip 1.0; the actual brake = BRAKE_REF x (grip/REF_GRIP) x (REF_MASS/mass) x breaking efficiency via brakeAccel (docs/new-physics.md §7)
    private static final double REF_GRIP = 1.0;            // default tire grip limit (no tire); the brake's grip factor is relative to this
    private static final double NATURAL_DECEL = 2.5;       // m/s^2 (no input), mass- and breaking-efficiency-scaled: heavier/weaker brakes coasts longer
    private static final double REVERSE_ACCEL = 2.0;       // m/s^2, S accelerates backward (mass-scaled)
    private static final double REVERSE_BRAKE = 6.0;       // m/s^2, W brakes the reverse (mass- and breaking-efficiency-scaled)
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
    private static final double CLIMB_STEP = 0.125;        // blocks: airborne step-up search increment (see airborneClimbLift)
    private static final double SLIP_CAP = 4.0;            // G, clamp on the accumulated steering load
    private static final double DRIFT_MIN_TIME = 0.4;      // s, a fresh drift cannot exit until the slide has had time to develop
    private static final double DRIFT_SLIDE_FULL_G_DEG = 50.0; // slide angle that counts as 1.0 slide-G
    private static final double GRIP_RECOVERY = 3.0;       // 1/s, exponential ease rate for realigning the velocity direction to the heading after a drift

    // --- Handbrake (driver holds the jump key / SPACE) ---
    // The clutch is out, so the engine no longer drives the wheels and drops to idle (the third
    // engine-speed state in updateEngineSpeed), while the locked rear axle forces the tires into the
    // drift state even without the slip build-up a normal drift needs. The handbrake's own
    // deceleration is deliberately a fraction of the foot brake: it locks the rear axle only, not
    // all four wheels. Lateral grip is cut while it is held, so a steered handbrake keeps sliding
    // instead of scrubbing the slide off at the normal braking rate.
    private static final double HANDBRAKE_BRAKE_RATIO = 0.55;   // x brakeAccel()
    private static final double HANDBRAKE_LATERAL_GRIP = 0.35;  // x brakeAccel() lateral bleed while held
    private static final int HANDBRAKE_SMOKE_COUNT = 2;         // minimum smoke per wheel in a straight-line lock-up

    // --- Track physics ("vehicle_track", docs/new-physics.md §11) ---
    // A tracked chassis steers by DRIVING its two tracks at different speeds, not by pointing wheels.
    // The model here is a skid-steer one: the body's forward speed is the mean of the two track speeds
    // and its yaw rate is their difference over the track gauge. Steering is therefore available at a
    // standstill (with a dual-flow transmission, where the steering unit is a separate hydraulic flow
    // that counter-rotates the tracks), and it costs longitudinal thrust because the engine feeds both
    // the drive and the steering pumps.
    private static final double TRACK_STEER_OMEGA = 1.1;       // rad/s at full dual-flow steering authority (~63 deg/s)
    private static final double TRACK_STEER_IDLE = 0.5;        // fraction of that authority at zero throttle (steering pump at idle)
    private static final double TRACK_PIVOT_SPEED = 1.0;       // m/s below which a steered track vehicle is pivoting, not turning
    private static final double TRACK_SCRUB = 1.0;             // m/s^2 of speed lost per rad/s of yaw (tracks scrub sideways)
    private static final double TRACK_BRAKE_STEER_DECEL = 3.5; // m/s^2 extra drag while brake-steering (no dual flow)
    private static final double TRACK_STEER_POWER_SPLIT = 0.35; // fraction of drive thrust the steering pumps take at full yaw
    // rad/s of yaw a FULL thrust imbalance produces (one side driving, the other gone): see trackDriveAsymmetry.
    private static final double TRACK_ASYM_OMEGA = 0.9;
    private static final double TRACK_LONGITUDINAL_GRIP_SCALE = 1.30; // tracks pass ~30% more thrust than the tyre figure
    private static final double TRACK_DEFAULT_GAUGE = 2.7;     // blocks, fallback when the chassis declares no track locators

    // --- Model animation (client-side visuals, see docs/m12-animation.md) ---
    private static final double MODEL_SCALE = 5.0 / 68.0;  // model units -> blocks (z-extent ~68 units renders ~5 blocks, user-measured)
    private static final double WHEEL_HALF_X = 18.32 * MODEL_SCALE; // half-track from model pivot
    private static final double WHEEL_FRONT_Z = -30.2 * MODEL_SCALE; // front axle model pivot (blocks, - = front)
    private static final double WHEEL_REAR_Z = 32.8 * MODEL_SCALE;   // rear axle model pivot (blocks)
    private static final double DEFAULT_WHEELBASE = WHEEL_REAR_Z - WHEEL_FRONT_Z; // front-rear axle distance (blocks)
    private static final double DEFAULT_TRACK = 2.0 * WHEEL_HALF_X;           // left-right axle distance (blocks)
    // Local offsets of the 4 wheel locators (x = lateral half-track, z = longitudinal half-wheelbase),
    // +z = forward: 0=front-left, 1=front-right, 2=rear-left, 3=rear-right.
    private static final List<Vec3> DEFAULT_WHEEL_LOCATORS = List.of(
            new Vec3(-WHEEL_HALF_X, 0.0, +DEFAULT_WHEELBASE / 2.0),
            new Vec3(+WHEEL_HALF_X, 0.0, +DEFAULT_WHEELBASE / 2.0),
            new Vec3(-WHEEL_HALF_X, 0.0, -DEFAULT_WHEELBASE / 2.0),
            new Vec3(+WHEEL_HALF_X, 0.0, -DEFAULT_WHEELBASE / 2.0));
    private static final double DEFAULT_VISUAL_WHEEL_RADIUS = 0.7;    // blocks, effective rolling radius for the spin
    private static final float STEER_SMOOTH_RATE = 8.0f;              // 1/s, front-wheel visual steer follow rate
    private static final double TILT_RATE = 4.0;                      // 1/s, visual pitch/roll smoothing
    private static final double MAX_TILT = 45.0;                      // degrees, clamp for visual pitch/roll
    private static final double TILT_DEG_PER_G = 6.0;                 // degrees of body lean per g of acceleration at REF_MASS (user-specified 6°/g; scaled by mass via tiltDegPerG)
    private static final double TILT_RAY_RANGE = 8.0;                 // blocks, downward raycast range below the locator

    // --- Vehicle collision box (blocks) ---
    // The vanilla axis-aligned box the game actually collides the vehicle with: walls stop it, kerbs step it
    // up under maxUpStep, and F3+B draws it in white. Its size is DATA (the chassis `hitbox` field, see
    // HitboxDef) and is applied per vehicle, so a compact buggy and a tank can finally differ in what they
    // fit through.
    //
    // DEFAULTS are what the entity was hardcoded to before the field existed (2.0 x 2.2, the m12 tuning):
    //   - the EntityType is built with them, so an unresolved instance (design-desk preview, or a vehicle
    //     whose id has not synced yet) is still collidable, and
    //   - a chassis that authors no `hitbox` resolves to HitboxDef.DEFAULT, i.e. exactly the old behaviour.
    // Kept in sync with HitboxDef.DEFAULT by construction: both read these two constants.
    public static final float DEFAULT_WIDTH = HitboxDef.DEFAULT.width();
    public static final float DEFAULT_HEIGHT = HitboxDef.DEFAULT.height();
    // The live box, updated from the resolved chassis (applyResolvedAttributes). These two + getDimensions
    // are the whole mechanism - see the note on refreshDimensions there for how vanilla learns about them.
    private float boxWidth = DEFAULT_WIDTH;
    private float boxHeight = DEFAULT_HEIGHT;
    // Set when the resolved chassis changes the box, consumed by the next tick's refreshHitbox(). Deferred
    // rather than applied on the spot because resolution can happen while the vehicle is being loaded or
    // seated, and rebuilding the box there would move a vehicle that is mid-placement (see refreshHitbox).
    private boolean hitboxDirty;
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
    // --- Fuel system ---------------------------------------------------------------------------------
    // The tank holds `fuelLevel` in the engine's unit: mB for diesel/gasoline, FE for `electric`. Capacity is
    // `tankSize` (base + attachments). A vehicle with no tank, no consumption or no fuel type simply has no fuel
    // system and runs forever - which is exactly what every pack authored before this existed gets.
    private double fuelLevel;
    // A fresh vehicle comes with a FULL tank; after that the level is saved/loaded (`fuel` tag).
    private boolean fuelInitialised;
    private double maxSpeed = MAX_SPEED;       // m/s, engine curve top speed
    // Chassis braking efficiency ("breaking efficiency", >= 0, default 1 = no change). It multiplies
    // the coast-down and braking forces, and is deliberately SEPARATE from `engine efficiency`, which
    // only scales the DRIVE force (inside Powertrain / the legacy curve's speed nodes in PackManager):
    // a chassis can be strong on the throttle yet slow to stop, or the other way round.
    private double breakingEfficiency = 1.0;
    // Wheel geometry: data-driven per chassis (see BaseVehicleData), with the old m12 constants as
    // defaults so existing packs keep their previous behaviour.
    private double wheelbase = DEFAULT_WHEELBASE;
    private double track = DEFAULT_TRACK;
    private List<Vec3> wheelLocators = DEFAULT_WHEEL_LOCATORS;
    // Wheels that actually steer (front axle, or all four on a 4WS chassis). The body yaws around their
    // centroid, not around the entity origin, so the steering wheels stay on the steering axis.
    private List<Vec3> turningWheelLocators = DEFAULT_WHEEL_LOCATORS;
    private Vec3 steeringAxisLocal = Vec3.ZERO;
    private Vec3 steeringPivotDisplacement = Vec3.ZERO; // this tick's world-space origin shift (consumed by the move)
    private double visualWheelRadius = DEFAULT_VISUAL_WHEEL_RADIUS;
    // --- Tracked chassis (chassis `physics` == "vehicle_track", docs/new-physics.md §11) ---
    // Resolved once per attribute pass. `trackGauge` is the distance between the two track centres,
    // derived from the x spread of the chassis `track locators`; it is the lever that turns a track
    // speed difference into a yaw rate.
    private boolean trackPhysics;
    private boolean dualFlowTransmission;
    private boolean motorcycleCenterOfGravity;
    private double trackGauge = TRACK_DEFAULT_GAUGE;
    // HP loaded from entity NBT or a car key, applied on the first resolve after maxHealth is known.
    private float savedHealth = Float.NaN;
    private boolean hasSavedHealth;

    // --- Drivetrain (docs/powertrain.md) ---
    // Non-null only when the vehicle has BOTH an engine torque curve and a gearbox; otherwise every
    // path below falls back to the legacy accelerationPhases curve, byte-for-byte as before.
    private Powertrain powertrain;
    // Derived per tick, not synced-by-authority: the gear is a pure function of speed (Gearbox.gearFor)
    // so the client's prediction and the server's simulation agree by construction (docs §2.3). `gear`
    // caches that value for the HUD/sync, `shiftTimer` counts down the power interruption of a shift in
    // progress. It is decremented in updateGear() BEFORE forwardDriveAccel() reads it, so a `shift time`
    // of N cuts the drive for exactly N ticks (the last one at shiftTimer == 1).
    private int gear = 1;
    // Reverse gear (1 = lowest/creeper, last = fastest). Derived from |speed| while `reversing`, exactly
    // like the forward gear: the HUD still shows R, but the drivetrain/engine speed use this index.
    private int reverseGear = 1;
    private int reverseShiftCooldown; // ticks; stops R1/R2/R3 hunting at a shift threshold
    private int shiftTimer;
    // --- Two independent brakes on gear hunting, both requested explicitly ---
    //
    // 1) REVERSE-SHIFT COOLDOWN (0.5 s). After an upshift the next DOWNSHIFT is refused for
    //    GEAR_SHIFT_COOLDOWN_TICKS, and after a downshift the next UPSHIFT is. It blocks only the OPPOSITE
    //    direction, so consecutive shifts the same way - a drift stepping down, a climb stepping up - are
    //    never held up. That is the property that matters: a cooldown on BOTH directions would delay every
    //    legitimate shift, which a drift cannot afford (its speed falls fast enough to cross several
    //    thresholds inside the window).
    //
    // 2) ON-THROTTLE DOWNSHIFT HOLD (1 s). While the pedal is down, a demanded downshift has to persist for
    //    GEAR_DOWNSHIFT_HOLD_TICKS before it is taken. Off throttle it is immediate. A dip under power is
    //    usually a shift's own torque cut or a hill, not a reason to drop a gear; a real loss of speed
    //    persists, so it still downshifts - just a second later.
    //
    // The two cover different cases. The cooldown bounds how OFTEN the boundary can be crossed; the hold
    // rejects TRANSIENT demands. Neither changes where the thresholds are, so the shift points themselves
    // are untouched.
    private static final int GEAR_SHIFT_COOLDOWN_TICKS = 11;  // 0.55 s: see the note on decrement order
    // 1 s of unbroken demand on throttle. 21 rather than 20 because the counter is INCREMENTED on the same
    // tick it is tested, so the demand is satisfied on the tick the count BECOMES the target: 21 gives
    // exactly 1.00 s (measured), 20 gave 0.95 s.
    private static final int GEAR_DOWNSHIFT_HOLD_TICKS = 21;
    private int gearCooldownTicks;
    // Which direction the cooldown blocks: +1 = upshifts blocked (a downshift just happened),
    // -1 = downshifts blocked (an upshift just happened), 0 = nothing blocked.
    //
    // NOTE on the tick count: the cooldown is DECREMENTED at the top of updateGear and compared after, so
    // the tick that takes it to 0 is already unblocked. GEAR_SHIFT_COOLDOWN_TICKS is therefore one more than
    // the number of blocked ticks wanted - 11 gives 10 blocked ticks = 0.50 s (measured).
    private int gearCooldownDir;
    // Consecutive ticks a downshift has been demanded while the pedal is down (see above). Reset whenever
    // the demand goes away, so it measures an UNBROKEN demand.
    private int gearDownHoldTicks;
    // Cranking time left before the engine will run, in ticks (`startup time`). While this is positive the
    // engine makes no torque, no rpm and no noise - only the ignition one-shot plays.
    //
    // Derived on BOTH sides from the synced driver, with no extra synced field: `getControllingPassenger()`
    // reads the synced SEATS map, so both sides see the driver arrive on the same tick and count down
    // identically. That matters because the engine's torque is part of the physics the driver's client
    // predicts - a crank timer that disagreed between the two would be a speed divergence.
    private int startupTicksLeft;
    // The resolved `startup time`, cached for the HUD/sound side and to re-arm the crank on a mount.
    private int startupTicksTotal;
    // Whether a driver was aboard last tick, so the crank starts on the RISING edge (see updateEngineStart).
    private boolean hadDriverLastTick;
    // Turbo boost level in [0,1] - a first-order lag towards the rpm-dependent target, carried here
    // because it is stateful (docs §3.3). 0 whenever there is no turbo.
    private double boost;
    // The engine speed the tacho and the turbo see. Grounded it IS the derived `rpmAt(speed, gear)`;
    // airborne the wheels are unloaded, so it free-revs towards the throttle instead (docs §1.4), which
    // is also why it is a field rather than a pure function. Either way it NEVER feeds the thrust model
    // - driveAccel() derives its own rpm from road speed, so the gear/thrust path stays pure.
    private double displayRpm;

    // Throttle pedal magnitude 0..1 for THIS tick (0 = released), mirrored to remote clients through THROTTLE.
    // Drives the engine sound's on-throttle / coasting blend, so it is deliberately a plain 0..1 LEVEL rather
    // than the signed input: reverse counts as "pulling" too, and only "is the engine being asked to work"
    // matters to the audio. It is display state only - the thrust model reads the controller directly.
    private double throttleLevel;

    // --- Rev limiter (the "fuel cut" flicker at the redline) ---
    // A real limiter does not pin the engine speed: it cuts injection periodically, so the speed seesaws a
    // little below the redline and recovers, over and over. That wobble - most obvious free-revving, where an
    // unloaded engine climbs onto the limiter instantly - is what a driver hears as the limiter "bouncing".
    // Without it the tacho simply sits frozen on the redline and sounds synthetic.
    //
    // WHY 4 Hz AND NOT THE REAL 8-12 Hz: everything here is sampled once per TICK (20 Hz), and the audio adds
    // an rpm easing on top whose 0.7-per-tick factor is itself a ~4 Hz low-pass. A limiter rate of 9.5 Hz
    // gives only 2.1 samples per cycle - past what 20 Hz can represent, and squarely inside what the easing
    // removes - so the flicker would alias to a wrong pattern AND be smoothed out of the sound. Modelling the
    // cut as a duty-cycled switch at 4 Hz (8 ticks per cycle) puts it where both the readout and the audio
    // can actually carry it:
    //     3 ticks cut (saw down) + 5 ticks restored (recover) -> a fast, clearly audible stutter.
    // Raise LIMITER_HZ toward 8 for realism and the flicker gets progressively softer until it disappears.
    private static final double LIMITER_HZ = 4.0;         // cut-and-recover cycles per second
    private static final double LIMITER_DUTY = 0.4;       // fraction of each cycle spent with fuel cut
    private static final double LIMITER_DROP_RATIO = 0.05; // trough depth, as a fraction of the redline
    // Kept OFF the mechanical pitch jitter's 6.3 Hz (EngineSoundManager.JITTER_HZ) so the two cannot beat.
    private double limiterPhase;

    // Engine audio block from the equipped engine part's `sound` field (null = silent engine): the loop
    // folder plus its master gain and per-layer rev knots. Only the CLIENT reads it (the engine sound
    // system resolves which loops exist), but it is derived here so both sides agree and the client never
    // re-walks the pack.
    @Nullable
    private EngineSoundSpec engineSound;

    // The equipped engine's audio block, or null when there is no engine / it authors no `sound`.
    // The client's engine sound system resolves it into playing voices; see docs/engine-sound.md.
    // Resolves lazily (like getModelLocation) so it is valid even before this instance's first tick.
    @Nullable
    public EngineSoundSpec getEngineSound() {
        this.resolveVehicle();
        return this.engineSound;
    }

    // Chassis one-shot audio (fall / crash / hurt / skid / brake), resolved from the base spec. Never null -
    // a chassis that authors no audio yields ChassisSoundSpec.EMPTY. Read by the client's vehicle sound
    // system; see ChassisSoundSpec and docs/engine-sound.md.
    public ChassisSoundSpec getChassisSound() {
        ResolvedVehicle v = this.resolveVehicle();
        return v != null ? v.sound() : ChassisSoundSpec.EMPTY;
    }

    // The equipped WHEEL's one-shot audio, or null when no wheel is fitted / it authors no `sound`. A tire is
    // the natural home for skid, brake and blowout noise, so the sound system prefers this over the chassis
    // block for those events and falls back to the chassis when there is none (see VehicleSoundManager).
    @Nullable
    public PartSoundSpec getTireSound() {
        ResolvedVehicle v = this.resolveVehicle();
        if (v == null) {
            return null;
        }
        // New blueprints key equipped parts by SLOT TAG, old ones by partType. Scan by partType instead of
        // assuming either key, so wheel/engine audio keeps working for both formats.
        for (PartAppearance part : v.equippedParts().values()) {
            if ("wheel".equals(part.partType()) && part.partSound() != null) {
                return part.partSound();
            }
        }
        return null;
    }

    // Full-lock front-wheel visual angle, from the chassis turning radius (bicycle model).
    private float steerMaxDeg() {
        return (float) Math.toDegrees(Math.atan(this.wheelbase / this.turnRadius));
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
    // Crush damage to the LIVING ENTITIES the hull runs over (docs: obb layer). No damage below
    // CRUSH_SPEED_MIN_KMH, then a straight line: 1 HP at 50 km/h rising by CRUSH_DAMAGE_PER_KMH to 20 HP
    // at 100 km/h, and it keeps growing above 100 (no cap). Dealt through the vanilla hurt(), so the
    // target's 20-tick invulnerability window limits a sustained shove to roughly one hit per second
    // (though a hit that grows as the vehicle accelerates still adds the difference), and armour /
    // resistance apply as usual.
    private static final double CRUSH_SPEED_MIN_KMH = 50.0;
    private static final double CRUSH_DAMAGE_AT_MIN_KMH = 1.0;
    private static final double CRUSH_DAMAGE_PER_KMH =
            (20.0 - CRUSH_DAMAGE_AT_MIN_KMH) / (100.0 - CRUSH_SPEED_MIN_KMH);
    // How much harder than the vehicle's OWN motion a struck target is thrown. At 1.0 the target ends up
    // moving in lockstep with the vehicle, so it re-contacts the hull every tick and reads as "pushed
    // along" rather than hit; 1.5 makes it outrun the vehicle at every speed, which is what reads as
    // being knocked away.
    private static final double IMPACT_KNOCKBACK_SCALE = 1.5;
    // Block-smashing curve (unchanged): the hardest block the vehicle can break rises linearly from 0 at
    // 10 km/h to BREAK_HARDNESS_MAX at 14 km/h, and stays capped there. LOGS are the one special case -
    // smashable once the vehicle reaches BREAK_LOG_SPEED_KMH, regardless of the hardness curve.
    //
    // NOTE: destroying a block costs NO speed. A flat cost per block used to be charged here (10 km/h of
    // speed lost for each one), and it made driving through terrain feel like being braked by it: a row of
    // blocks stopped the vehicle almost dead even though each one broke instantly.
    private static final double BREAK_SPEED_MIN_KMH = 10.0;
    private static final double BREAK_SPEED_FULL_KMH = 14.0;
    private static final double BREAK_HARDNESS_MAX = 0.4;
    private static final double BREAK_LOG_SPEED_KMH = 30.0; // logs break at/above this speed
    // Extra upward reach of the smash sweep when the vehicle is pushed up into a ceiling: the roof
    // blocks are only known after move(), so the hull is swept a little further up to catch them.
    private static final double CEILING_SMASH_SWEEP = 0.2;
    // How far above the hull the climb band is swept - one block layer, i.e. the cells that block a
    // step-up (see smashBlocksWithObbs).
    private static final double ROOF_BAND_SWEEP = 1.0;
    // How far the swept-hull test grows the block cell HORIZONTALLY, so a hull resting exactly flush
    // against a vertical face still counts as touching it (pushOutAabb reports separation only when the
    // overlap is <= 0). Deliberately not vertical: the tilted hull dips a corner below the tyres and
    // would otherwise shave the ground blocks it merely grazes.
    private static final double SWEEP_EPS = 0.05;
    private float health = MAX_HEALTH;                           // current HP

    // --- Weapons (S1-4 turret, data-driven by the equipped part's `weapon` list, see WeaponDef) ---
    // A weapon slot is a chassis attachment tag with an `index` (e.g. the m12 "vertical turret" slot
    // index 0). The rider of the seat whose `turret index` equals that slot index is the gunner. The
    // server holds, per slot index, the gun's heat/overheat/round-interval state (see updateWeapons).
    // This state is server-authoritative only - nothing here is entity-data synced.
    private final Set<UUID> firingPlayers = new HashSet<>(); // gunners currently holding the trigger
    // Per (slot, weapon-spec) firing state: switching away and back keeps that weapon's magazine/heat,
    // instead of recreating a full magazine on every switch (which would duplicate ammo).
    private final Map<Long, TurretState> turretStates = new HashMap<>();

    // Per-slot firing state. heat climbs by `heat per shot` while the trigger is held; reaching the
    // weapon's `heat` cap latches the gun overheated, and it then cools by `cooldown` heat per tick until
    // heat is back at 0 before it can fire again. An idle trigger (or an unmanned slot) cools the same
    // way. Shot spacing is intervalTicks.
    //
    // `burstLeft` is the `rapid` fire mode's live burst (see updateWeaponSlot): while it is above 0 the gun
    // keeps shooting whether or not the trigger is still held, so a press commits to its whole burst, and
    // it stays 0 for every other fire mode. It is per-SLOT state like heat, so it belongs to the gun rather
    // than to the gunner - a gunner who bails mid-burst leaves the burst to finish on its own.
    private static final class TurretState {
        final WeaponDef weapon;
        int heat;
        boolean overheated;
        int shotCooldown;
        boolean triggerHeld; // last tick's trigger state: a non-automatic gun fires on the rising edge
        int burstLeft;       // rounds still to fire in the active `rapid` burst (0 = no burst running)
        int magazine;        // rounds currently racked (magazine-fed guns only; see updateReload)
        int reloadTicks;     // ticks left in the current loading cycle
        float spinRpm;       // current spin-up rate (fixed at weapon.rpm when the pack has no spin-up)
        boolean spinMaxed;   // latched once spinRpm reaches rpm; stays until the firing session ends
        boolean firingThisTick; // set each tick: true while this gun is actively firing (no spin-down)

        TurretState(WeaponDef weapon) {
            this.weapon = weapon;
            this.shotCooldown = weapon.intervalTicks(); // first round can leave immediately
            this.spinRpm = weapon.spinUp() ? weapon.effectiveRpmStart() : weapon.rpm();
            this.spinMaxed = this.spinRpm >= weapon.rpm();
            // A magazine-fed gun comes out of the crate LOADED, so mounting a turret gives the gunner a
            // full rack to spend instead of a silent wait while it hand-racks the first six rounds.
            this.magazine = weapon.magazineSize();
        }

        // Spin-up cools while the gun is NOT firing: each idle tick drops the current rate by `rpm cooldown`,
        // never below the burst's start rate. While firing, the rate is held (and `rpm per shot` can climb
        // to the cap); once at the cap it stays there until this firing session actually ends.
        void decaySpin() {
            if (!this.weapon.spinUp() || this.weapon.rpmCooldown() <= 0) {
                return;
            }
            if (this.firingThisTick) {
                return; // still firing: at max this is the hold; below max the next shots accelerate
            }
            this.spinMaxed = false;
            this.spinRpm = Math.max(this.weapon.effectiveRpmStart(),
                    this.spinRpm - this.weapon.rpmCooldown());
        }

        // Heat as a 0..1 fraction of the weapon's `heat` cap (the value the HUD tints the crosshair with).
        // A gun with no cap (`heat` <= 0, never overheats) always reads cold.
        float heatFraction() {
            return this.weapon.heat() > 0
                    ? Mth.clamp((float) this.heat / (float) this.weapon.heat(), 0.0f, 1.0f)
                    : 0.0f;
        }
    }

    // --- Physics state (server-side) ---
    private double speed;        // m/s along the velocity direction
    private float velocityYaw;   // horizontal direction of travel (degrees)
    private double yawRate;      // rad/s, heading angular velocity (steering inertia)
    private boolean drifting;    // grip lost, sliding
    private boolean handbrake;   // driver holds SPACE this tick: clutch out + rear axle locked
    private boolean braking;     // driver is braking this tick: S forward, W in reverse, or handbrake
    private boolean remoteBraking;    // client-only: brake state received for a non-locally-controlled vehicle
    private boolean lastSentBraking;  // server-only: edge detection for VehicleBrakeStatePayload
    // Server-only edge detection for the remote motion state. A plain packet is used because the class is
    // at the project's synched-accessor limit (and this state is only needed by nearby observers).
    private boolean lastSentDrifting;
    private boolean lastSentWheelSpin;
    private boolean lastSentWallSliding;
    private int lastSentGear = 1;
    private int lastSentShiftTimer;
    // Server-side movement sanity: the client owns the position packet (vanilla vehicle model), but a
    // teleporting client must not get a free pass to smash blocks/targets. The last accepted server
    // position is the anchor; a larger-than-possible jump is rejected and logged (rate-limited).
    private Vec3 lastServerPosition;
    private int lastMovementWarnTick = -100;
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
    // WEAPON_SELECTION: chassis attachment slot index -> selected index in that mount's `weapon` list.
    // Server-authoritative (cycle key), synced so the gunner HUD shows the same round/mode as the gun
    // that will actually fire.
    private static final EntityDataAccessor<CompoundTag> WEAPON_SELECTION = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.COMPOUND_TAG);
    // WEAPON_AMMO: slot index -> { magazine, reserve, creative, belt } for the SELECTED weapon, mirrored to
    // clients for the "loaded / reserve" HUD line. Updated server-side every tick only when it changes.
    private static final EntityDataAccessor<CompoundTag> WEAPON_AMMO = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.COMPOUND_TAG);
    // SEATS: available-seat index -> passenger UUID (see the riding section); server-authoritative,
    // auto-synced so every client seats each rider at the same spot (and agrees on the controller).
    private static final EntityDataAccessor<CompoundTag> SEATS = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> STEER = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LAT_G = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LONG_G = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> REVERSING = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    // Turret visual state (server-authoritative, see updateTurretState): TURRET_YAW/BARREL_PITCH are
    // the aim in degrees relative to the vehicle / gunner's pitch; TURRET_FIRING drives the fire clip.
    private static final EntityDataAccessor<Float> TURRET_YAW = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BARREL_PITCH = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> TURRET_FIRING = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.BOOLEAN);
    // Heat of the turret currently driving the visuals, normalized to the weapon's `heat` cap.
    // 0..1 = normal heat; NEGATIVE -0..-1 = latched overheated and cooling (HUD paints red). Packing the
    // overheat flag into the sign avoids a 20th SynchedEntityData accessor, which this class cannot have -
    // see the warning below.
    private static final EntityDataAccessor<Float> TURRET_HEAT = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    // Drivetrain readouts for the driver's HUD (docs/powertrain.md §7.2). RPM is the engine speed the
    // tacho shows; GEAR is -1 = reverse, 0 = neutral (stopped), 1..N = forward gear. These are NOT
    // load-bearing: the local driver reads its own prediction and nothing corrects from them (both sides
    // write these accessors every tick, so they cannot be treated as an authority).
    private static final EntityDataAccessor<Float> RPM = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> GEAR = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.INT);
    // Turbo boost level 0..1 for the driver's boost gauge (0 = no forced induction / off boost).
    private static final EntityDataAccessor<Float> BOOST = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    // Throttle pedal, 0..1 magnitude (0 = released). The engine SOUND system blends its on-throttle and
    // coasting (_i) layer sets by this, so remote viewers hear the same pedal as the driver. Synced for the
    // same reason the other display fields are: without it an observer could only guess.
    private static final EntityDataAccessor<Float> THROTTLE = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.FLOAT);
    // Bumped once per ATTACK / explosion that damaged the hull, and ONLY by those - collision and fall
    // damage go through setHealth directly and must not touch it. The client's sound system watches it
    // change to fire the `hurt` one-shot (VehicleSoundManager), which is the only reason it exists.
    //
    // It has to be its own field rather than a read of HEALTH: a wall hit drops HP just like a bullet does,
    // so HP alone cannot tell "I was shot" from "I hit a wall", and the two have different sounds. It also
    // has to be SYNCED rather than a packet because `hurt` is server-only (VehicleWheelEntity.hurt returns
    // immediately on the client) while the pack's one-shots can only be played by the client, which builds
    // its own `Sound` - see the note at the top of VehicleSoundManager.
    //
    // A counter rather than a flag so that two hits between two client ticks are not collapsed into one, and
    // typed long so it can never wrap onto a value the client has seen before.
    private static final EntityDataAccessor<Long> HURT_EVENTS = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.LONG);
    // Bumped once per round that actually LEAVES THE BARREL. The client's weapon sound system watches it
    // change to fire the shot's audio (VehicleSoundManager), which is the only reason it exists.
    //
    // It has to be synced rather than a packet because a pack's weapon audio is not registered in any
    // `sounds.json`, so only this mod's own client code can play it - the same reason every other pack
    // one-shot is detected client-side (see the note at the top of VehicleSoundManager). And it has to be
    // counted rather than derived from TURRET_FIRING, because that is a hold-trigger FLAG: it stays true for
    // a whole burst, so it says "firing" but not "fired one round", and at 600 rpm a burst is ten rounds a
    // second. A monotonic counter carries every shot.
    //
    // One counter for the whole vehicle rather than one per turret slot: `TURRET_COUNT` is a data-driven
    // fixed size and adding an accessor per slot for a value that is almost always zero is not worth it.
    //
    // KNOWN LIMIT, and it is a real one: the counter carries HOW MANY rounds were fired, not WHICH weapon
    // fired them. So with two weapons aboard that BOTH author a `sound` folder, one trigger pull would play
    // both folders at once (the client cannot tell which gun the count came from). It does not bite today -
    // `m79roc` is the only multi-weapon part and neither of its weapons (rocket, missile) ships audio, and
    // `updateWeaponSlot` only ever drives `weapons().get(0)` - but a second armed turret WOULD expose it.
    // Fixing it means syncing the firing slot alongside the count, which then needs a rule for two slots
    // firing in the same tick; that is worth doing when a second weapon actually gets audio, not before.
    private static final EntityDataAccessor<Long> WEAPON_FIRED = SynchedEntityData.defineId(VehicleWheelEntity.class, EntityDataSerializers.LONG);

    // ⚠️ DO NOT ADD ANOTHER `SynchedEntityData.defineId` FIELD TO THIS CLASS.
    //
    // It looks like a harmless, standard thing to do, and in this class it is FATAL. Verified in game:
    //
    //   19 accessors (this list)              -> the game runs, the design desk opens, no error
    //   20 accessors (+1 more, anywhere)      -> IllegalStateException: Entity class VehicleWheelEntity
    //                                            has not defined synched data value N
    //                                            thrown from Entity.<init> -> SynchedEntityData$Builder.build
    //
    // That kills the vehicle AND every screen that touches it (the design desk preview constructs one via
    // `VehicleViewport`), because the throw happens inside the entity CONSTRUCTOR, before any world data is
    // involved.
    //
    // Why: `ClassTreeIdRegistry.define` numbers an accessor `getLastIdFor(class) + 1`, and that lookup WALKS
    // UP THE SUPERCLASS TREE. Vanilla `Entity` registers EIGHT values under its own class
    // (DATA_SHARED_FLAGS_ID .. DATA_TICKS_FROZEN), so this class's accessors are numbered from 8 - measured
    // in game as `[8, 9, ... 26]`. `Builder.itemsById` is sized from the highest id + 1, which leaves slots
    // 0..7 that nothing in this class ever fills, and `Builder.build()` walks the array and throws on the
    // first null it finds. The headroom that makes 19 work is not understood well enough to rely on; the
    // only safe rule is to not add a field.
    //
    // If new per-vehicle state must reach remote clients, use a custom payload (`network/`) or derive it
    // from data that is already synced - not a new accessor.

    // --- Animation state (client-side visuals; see docs/m12-animation.md) ---
    private float wheelAngle;        // rad, accumulated wheel spin (from speed, or from slip)
    private float prevWheelAngle;    // rad, for partial-tick interpolation
    // Per-side track spin (radians), used instead of wheelAngle by a tracked chassis: a differential
    // drive has a different speed on each track, so one angle cannot represent both.
    private float trackAngleLeft;
    private float prevTrackAngleLeft;
    private float trackAngleRight;
    private float prevTrackAngleRight;
    private boolean prevWheelSpin;   // slip state last frame, for getWheelSpin(partialTick)
    private float steerAngle;        // degrees, front-wheel visual steering
    private float prevSteerAngle;    // degrees, for partial-tick interpolation
    private float visualPitch;       // degrees, client-side total tilt (terrain + G-force), nose up/down
    private float visualRoll;        // degrees, client-side total tilt (terrain + G-force), lean
    private float prevVisualPitch;   // degrees, for partial-tick interpolation
    private float prevVisualRoll;    // degrees, for partial-tick interpolation
    // Per-render-frame smoothing of the wheel terrain-adaptation lift (model units), keyed by the wheel
    // binding slot name. 0.25 = ~4 frames to catch up; prevents a tyre teleporting when it steps onto a
    // block. The first frame snaps (previous == null) so a loaded vehicle does not start sunk.
    private static final float TERRAIN_ADAPT_SMOOTH = 0.25f;
    private final Map<String, Float> terrainAdaptationSmooth = new HashMap<>();

    // --- Grade (slope) state, for the uphill deceleration (see GradePhysics) ---
    // The RAW terrain gradient at the wheels, in degrees, + = climbing in the forward direction.
    // Kept separate from visualPitch because that is deliberately SMOOTHED and mixed with the
    // G-force body lean, and physics wants the un-smoothed ground angle with no lean in it.
    //
    // Measured in updateVisualTilt, which runs on BOTH sides in the same order (updateObbState,
    // after the move), so client prediction and the server read the SAME slope and cannot drift -
    // the same reason the visual tilt was moved there for the OBB layer.
    private double terrainPitch;
    private double terrainRoll;
    private boolean terrainPitchValid; // false until the first measurement: no slope known, no drag

    // --- Client-side damage camera kick (local driver): on damage the view smoothly rotates to a
    // random offset then smoothly rotates back (sin curve). Set in updateVisualState. ---
    private static final int KICK_TOTAL_TICKS = 16; // ~0.8s: 8 ticks out, 8 ticks back
    private float prevHealthClient = -1.0f; // last tick's synced HP (damage detection)
    private int kickTicks;                  // increments while the kick advances, capped at KICK_TOTAL_TICKS
    private int prevKickTicks;              // last tick's progress, for partial-tick interpolation
    private double kickProgress;            // the animation's own clock; keeps counting PAST the cap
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

    // --- Client-side turret aim interpolation (synced from the server's updateTurretState) ---
    // Client-only: each station's aim, interpolated between ticks so a mount turns smoothly. `prev` is
    // the value seen on the previous client tick. Both are keyed by the station's slot index.
    private final Map<Integer, float[]> stationAimPrev = new HashMap<>();
    private final Map<Integer, float[]> stationAimCur = new HashMap<>();
    // Reserved key inside the WEAPON_SELECTION tag: the PRIMARY station (first manned, else the first
    // station). The per-station aim/heat/firing values live under "y<n>" / "p<n>" / "f<n>" / "h<n>" in the
    // same tag - this class may not define another SynchedEntityData value.
    private static final String AIM_SLOT_KEY = "aim";
    // Reserved key inside the same tag: the WRECK flag (see onDestroyed). A wreck is a burnt-out vehicle -
    // black, sealed, unboardable - and it rides here because no new SynchedEntityData accessor may be added.
    private static final String WRECK_KEY = "wreck";
    // Reserved key inside the same tag: the FUEL level (rounded up), so the driver's client can cut the engine
    // on the same tick the server does without a new SynchedEntityData accessor.
    private static final String FUEL_KEY = "fuel";

    // --- OBB collision boxes (docs: obb layer) ---
    // The resolved vehicle's obbs (ResolvedObb, vehicle-local) rebuilt into world space every tick
    // (updateObbState) from the body's actual orientation: yaw plus the visual terrain/G tilt, so the
    // boxes rotate AND pitch with the body exactly like the rendered model. A box that names a joint
    // (resolved turret/barrel part obbs) additionally follows the turret's yaw / the barrel's pitch.
    // These boxes never touch block collision (the vanilla box keeps that job) - they drive the entity
    // push-out and the projectile hit tests (obbRayClip). Empty list = no obbs authored: pure vanilla
    // behaviour.
    private List<OrientedBox> worldObbs = List.of();

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public VehicleWheelEntity(EntityType<? extends VehicleWheelEntity> type, Level level) {
        super(type, level);
    }

    // --- GeckoLib animation: the chassis's own "idle" clip (wheel spin is still procedural below) ---
    // The base model's .animation.json has always been resolved from the chassis (`getAnimationResource`),
    // but with no controller nothing played it. This controller loops the clip named "idle", which is the
    // convention the pack data (m808) uses for always-on body motion: scale, bob, breathing, etc. The pack
    // author edits that clip and it takes effect without touching code.
    //
    // A chassis whose animation file has no "idle" clip is a no-op: the baked file still exists, so
    // GeoModel#getAnimation returns null and the controller simply has nothing to play (it does NOT
    // spam an error - that only happens when the file itself is missing).
    //
    // Do not animate the wheel/spin bones from this clip with rotation: VehicleWheelModel applies the
    // procedural spin/steer AFTER the controller, so the animation cannot fight the physics readout.
    private static final RawAnimation IDLE_ANIMATION = RawAnimation.begin().thenLoop("idle");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "chassis_idle", 0,
                state -> state.setAndContinue(IDLE_ANIMATION)));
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
        builder.define(WEAPON_SELECTION, new CompoundTag());
        builder.define(WEAPON_AMMO, new CompoundTag());
        builder.define(SEATS, new CompoundTag());
        builder.define(SPEED, 0.0F);
        builder.define(STEER, 0.0F);
        builder.define(LAT_G, 0.0F);
        builder.define(LONG_G, 0.0F);
        builder.define(REVERSING, false);
        builder.define(HEALTH, MAX_HEALTH);
        builder.define(TURRET_YAW, 0.0F);
        builder.define(BARREL_PITCH, 0.0F);
        builder.define(TURRET_FIRING, false);
        builder.define(TURRET_HEAT, 0.0F);
        builder.define(RPM, 0.0F);
        builder.define(GEAR, 0);
        builder.define(BOOST, 0.0F);
        builder.define(THROTTLE, 0.0F);
        builder.define(HURT_EVENTS, 0L);
        builder.define(WEAPON_FIRED, 0L);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // Server-side, before the first tick; synced to clients on spawn.
        this.entityData.set(VEHICLE, tag.getString("vehicle"));
        if (tag.contains("parts")) {
            this.entityData.set(PARTS, tag.getCompound("parts"));
        }
        if (tag.contains("weapon selection")) {
            this.entityData.set(WEAPON_SELECTION, tag.getCompound("weapon selection"));
        }
        if (tag.contains("health")) {
            this.savedHealth = tag.getFloat("health");
            this.hasSavedHealth = true;
        }
        // A wreck stays a wreck across a reload.
        this.wrecked = tag.getBoolean("wreck");
        // Per-part structural damage: {partKey: {hp, damaged}}. Deliberately NOT in the synced PARTS tag
        // (only the server simulates damage), so a reloaded vehicle keeps its knocked-out parts.
        this.partDamage.clear();
        if (tag.contains("part damage")) {
            CompoundTag damage = tag.getCompound("part damage");
            for (String key : damage.getAllKeys()) {
                CompoundTag entry = damage.getCompound(key);
                this.partDamage.put(key, new PartDamage(entry.getFloat("hp"), entry.getBoolean("damaged")));
            }
        }
        // Per-part cargo. Kept as the raw tag until a hold is first touched, because a hold's size is only
        // known once the pack data has resolved (see storage / PartStorage).
        this.partStorages.clear();
        this.pendingStorageTag = tag.contains("part storage", Tag.TAG_COMPOUND)
                ? tag.getCompound("part storage").copy() : null;
        // Per-part repair cooldowns (the GUI counts each one down on its own card).
        this.partRepairReadyAt.clear();
        if (tag.contains("part repair ready", Tag.TAG_COMPOUND)) {
            CompoundTag cooldowns = tag.getCompound("part repair ready");
            for (String key : cooldowns.getAllKeys()) {
                this.partRepairReadyAt.put(key, cooldowns.getLong(key));
            }
        }
        // Banked COLLISION damage has to survive a reload as well: it is what keeps healing back (see
        // updateRepair), so dropping it here made a saved, damaged vehicle stop regenerating for good. Not
        // clamped to maxHealth on purpose - maxHealth is only known once the pack data resolves, and
        // updateRepair caps the heal at the missing HP anyway.
        this.repairPool = Math.max(0.0f, tag.getFloat("repair pool"));
        // Fuel level: a vehicle saved before the fuel system existed has no tag and therefore starts full.
        if (tag.contains("fuel")) {
            this.fuelLevel = Math.max(0.0, tag.getDouble("fuel"));
            this.fuelInitialised = true;
        }
        // Broken parts of the random malfunction system: they are a condition of the hull, so they survive a
        // reload exactly like knocked-out parts do.
        this.faultMask = tag.getInt("faults") & this.allFaultBits();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("vehicle", this.entityData.get(VEHICLE));
        if (!this.entityData.get(PARTS).isEmpty()) {
            tag.put("parts", this.entityData.get(PARTS));
        }
        if (!this.entityData.get(WEAPON_SELECTION).isEmpty()) {
            tag.put("weapon selection", this.entityData.get(WEAPON_SELECTION));
        }
        if (!this.partDamage.isEmpty()) {
            CompoundTag damage = new CompoundTag();
            for (Map.Entry<String, PartDamage> e : this.partDamage.entrySet()) {
                CompoundTag entry = new CompoundTag();
                entry.putFloat("hp", e.getValue().hp());
                entry.putBoolean("damaged", e.getValue().damaged());
                damage.put(e.getKey(), entry);
            }
            tag.put("part damage", damage);
        }
        if (this.wrecked) {
            tag.putBoolean("wreck", true);
        }
        // Per-part cargo holds. A hold that was never materialised keeps its saved tag untouched (see
        // `pendingStorageTag`), so untouched contents survive a save/load cycle verbatim.
        HolderLookup.Provider registries = this.registryAccess();
        CompoundTag stores = this.pendingStorageTag == null ? new CompoundTag() : this.pendingStorageTag.copy();
        for (Map.Entry<String, PartStorage> e : this.partStorages.entrySet()) {
            PartStorage hold = e.getValue();
            stores.put(e.getKey(), hold.save(registries));
        }
        if (!stores.isEmpty()) {
            tag.put("part storage", stores);
        }
        // Per-part repair cooldowns survive a reload, so re-logging does not hand out free repairs.
        if (!this.partRepairReadyAt.isEmpty()) {
            CompoundTag cooldowns = new CompoundTag();
            for (Map.Entry<String, Long> e : this.partRepairReadyAt.entrySet()) {
                cooldowns.putLong(e.getKey(), e.getValue());
            }
            tag.put("part repair ready", cooldowns);
        }
        tag.putFloat("health", this.health);
        if (this.repairPool > 0.0f) {
            tag.putFloat("repair pool", this.repairPool);
        }
        tag.putDouble("fuel", this.fuelLevel);
        if (this.faultMask != 0) {
            tag.putInt("faults", this.faultMask);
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
                    if (this.hasSavedHealth) {
                        this.health = Mth.clamp(this.savedHealth, 0.0f, this.maxHealth);
                        this.hasSavedHealth = false;
                    } else {
                        this.health = this.maxHealth; // a fresh vehicle starts at full HP
                    }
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
        if (this.fuelLevel > this.tankSize) {
            this.fuelLevel = Math.max(0.0, this.tankSize); // the pack shrank the tank
        }
        this.maxLateralG = Math.max(0.1, v.maxLateralG());
        this.overcomingHeights = Math.max(0.1, v.overcomingHeights());
        this.startupTicksTotal = Math.max(0, v.startupTicks());
        this.electronicStability = v.electronicStability();
        this.accelerationPhases = v.accelerationPhases();
        this.fuel = v.fuel();
        this.maxFuelConsumption = v.maxFuelConsumption();
        this.maxSpeed = Math.max(1.0, v.maxSpeed());
        this.breakingEfficiency = Math.max(0.0, v.base().breakingEfficiency());
        this.wheelbase = Math.max(0.1, v.base().wheelbase());
        this.track = Math.max(0.1, v.base().track());
        this.wheelLocators = v.base().wheelLocators();
        this.turningWheelLocators = v.base().turningWheelLocators();
        this.steeringAxisLocal = centroidXZ(this.turningWheelLocators);
        this.visualWheelRadius = Math.max(0.05, v.base().visualWheelRadius());
        // Tracked chassis: the physics type and the two extra pieces of geometry it needs. The TRACK
        // locators replace the wheel locators wholesale (terrain tilt, dust, smoke and the yaw pivot all
        // read the older fields), so a track chassis never inherits m12's wheel rectangle. A chassis that
        // authors no track locators keeps its wheel locators and the fallback gauge.
        this.trackPhysics = "vehicle_track".equals(v.base().physics());
        this.dualFlowTransmission = v.base().dualFlowTransmission();
        this.motorcycleCenterOfGravity = v.base().motorcycleCenterOfGravity();
        if (this.trackPhysics) {
            if (!v.base().trackLocators().isEmpty()) {
                this.wheelLocators = v.base().trackLocators();
            }
            this.turningWheelLocators = this.wheelLocators;
            this.steeringAxisLocal = centroidXZ(this.wheelLocators);
            this.trackGauge = Math.max(0.3, trackGaugeOf(this.wheelLocators));
        }
        // Engine audio block, straight off the equipped engine part's `sound` field. Only an ENGINE carries
        // one, so this is silent unless a real engine is fitted - and swapping engines swaps the loop set
        // with no extra bookkeeping (the client keys its sound off this spec). Scan by partType: equipped
        // parts are keyed by slot tag for new blueprints and by partType for old ones.
        PartAppearance enginePart = null;
        for (PartAppearance part : v.equippedParts().values()) {
            if ("engine".equals(part.partType()) && part.engine() != null) {
                enginePart = part;
                break;
            }
        }
        this.engineSound = enginePart != null ? enginePart.sound() : null;
        // The chassis's own collision box (see the field block above). Only the FIELDS are set here; the
        // entity's live box is rebuilt in tick() via refreshHitbox(), because vanilla's dimension refresh
        // carries side effects this entity must control (see there).
        HitboxDef hitbox = v.hitbox() != null ? v.hitbox() : HitboxDef.DEFAULT;
        if (this.boxWidth != hitbox.width() || this.boxHeight != hitbox.height()) {
            this.boxWidth = hitbox.width();
            this.boxHeight = hitbox.height();
            this.hitboxDirty = true;
        }
        // Drivetrain. A CHANGED drivetrain (or gaining/losing one) resets the derived state, so swapping
        // a gearbox can never leave a gear index the new one does not have (docs §2.8). Compared by
        // value, not identity: resolve() builds a fresh Powertrain per call, so an identity check would
        // also fire when an unrelated part (a bumper) is swapped. The records compare structurally.
        if (!Objects.equals(v.powertrain(), this.powertrain)) {
            this.powertrain = v.powertrain();
            this.gear = 1;
            this.reverseGear = 1;
            this.reverseShiftCooldown = 0;
            this.shiftTimer = 0;
            this.boost = 0.0;
            this.displayRpm = 0.0;
        }

        // Server-side diagnostic: confirms the resolved stability curve. Empty [] = the electronics
        // part isn't loaded/equipped (a stale config/haloomnimotive/packs copy without the new file).
        if (!this.level().isClientSide && HaloOmniMotive.LOGGER.isDebugEnabled()) {
            HaloOmniMotive.LOGGER.debug("vehicle_wheel '{}' resolved: mass={}kg grip={}g topSpeed={}km/h electronicStability={}",
                    this.entityData.get(VEHICLE), (int) this.mass, this.maxLateralG,
                    (int) this.getMaxSpeedKmh(), this.electronicStability);
        }
    }

    // Centre (x/z only; the steering axis is vertical) of the steering-wheel locators. The body yaws
    // around this point, not the entity origin. Empty -> origin, preserving pre-field behaviour.
    private static Vec3 centroidXZ(List<Vec3> locators) {
        if (locators == null || locators.isEmpty()) {
            return Vec3.ZERO;
        }
        double x = 0.0;
        double z = 0.0;
        int count = 0;
        for (Vec3 p : locators) {
            if (p == null) {
                continue;
            }
            x += p.x;
            z += p.z;
            count++;
        }
        return count == 0 ? Vec3.ZERO : new Vec3(x / count, 0.0, z / count);
    }

    // Distance between the two track centres, from the x spread of the contact patches. A four-corner
    // layout and a plain left/right pair both work: the mean |x| on each side gives the half-gauge.
    // Degenerate input (all points on the centreline) falls back to the default gauge.
    private static double trackGaugeOf(List<Vec3> locators) {
        double posSum = 0.0;
        int posCount = 0;
        double negSum = 0.0;
        int negCount = 0;
        for (Vec3 p : locators) {
            if (p == null) {
                continue;
            }
            if (p.x > 1.0e-4) {
                posSum += p.x;
                posCount++;
            } else if (p.x < -1.0e-4) {
                negSum += p.x;
                negCount++;
            }
        }
        if (posCount > 0 && negCount > 0) {
            return posSum / posCount - negSum / negCount;
        }
        return TRACK_DEFAULT_GAUGE;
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

    // --- Traction limit (when the tires break loose) ---------------------------------------------
    //
    // Until this existed the thrust model had NO friction limit: whatever the engine made went to the
    // ground. On the flat that is invisible, but on a climb it produces the wrong picture. Standing on a
    // slope, `driveAccel` asks for up to ~1.6 g while the tires can only ever pass mu*cos(theta) = 0.61 g,
    // and the model happily applied the 1.6 g - so instead of the wheels spinning and the vehicle staying
    // put, the vehicle held a speed the tires could not possibly have generated.
    //
    // The limit is a FORCE budget, so it is expressed as an acceleration and compared against what the
    // throttle is demanding. Gravity's own pull down the slope is not a traction cost - it does not come
    // through the contact patch - so it is left out of the demand; it just acts on the vehicle afterwards,
    // which is what produces the "spinning wheels, vehicle not climbing" behaviour for free.
    //
    // Longitudinal traction available, as a multiple of the tire's `maximum lateral g`.
    //
    // NOT a fudge factor: a tire's LONGITUDINAL friction limit really is higher than its LATERAL one, by
    // roughly 10-30% in practice, because a rolling contact patch develops its grip along the direction of
    // travel. `maximum lateral g` is by name the lateral figure, so this converts it into the traction
    // capacity the drive wheels actually have.
    //
    // The value is also what keeps the shipped data driving the way it always has, and that is not a
    // coincidence - it is the same physical fact. With the m12's `engine efficiency` of 1 the engines ask
    // for this much in 1st gear, against the offroad tire's 0.800 g lateral figure:
    //
    //     V8         0.873 g   -> gripped from 1.11x upward
    //     V12 / D-V12 0.908 g  -> gripped from 1.135x upward
    //
    // 1.15 is the smallest round value that leaves ALL the shipped engines gripping on level ground, so
    // flooring it from a standstill still moves the vehicle. Lower it and the V12s spin on the flat; the
    // limit then only bites once a slope has lowered the ceiling below what the drivetrain is asking for.
    //
    // Consequence worth stating plainly: the shipped vehicles are grip-limited at the very top of their
    // launch (0.87-0.91 g of thrust against 0.92 g of longitudinal grip). That is a property of the
    // existing tuning - a chassis with `engine efficiency` of 0.85-0.90, as docs/powertrain.md has long
    // suggested, would have margin here - and not of this feature.
    private static final double LONGITUDINAL_GRIP_SCALE = 1.15;

    // Grip while the tires are already spinning, as a fraction of the longitudinal ceiling. A sliding tire
    // grips LESS than a rolling one - that is the whole difference between static and kinetic friction, and
    // it is what makes losing grip a trap rather than a nuisance: the force that broke the tires loose can
    // no longer be passed once they have broken loose. Holding a slope therefore takes less throttle than
    // recovering from a spin on it, which is exactly how a real car on a steep grade behaves.
    private static final double SLIP_GRIP_FRACTION = 0.75;
    // How much faster than road speed the wheels are shown turning while they slip. Purely visual: the
    // wheels are the only readout of this state, so it has to be obvious (see updateWheelSpin).
    private static final double SLIP_WHEEL_VISUAL_SCALE = 3.0;
    // Smoke per wheel while slipping, matching a hard drift's count (which reaches 4 at 45 deg of slide).
    private static final int SLIP_SMOKE_COUNT = 3;

    private boolean wheelSpin;    // tires are slipping: they spin, the vehicle does not

    // Turn rate (rad/s) a spinning-wheel vehicle can still reach while the driver holds steering, i.e. the
    // donut rate: 1.4 rad/s is about 80 deg/s, a full rotation in ~4.5 s. Deliberately below OMEGA_CAP, and
    // it is reached through the normal steering ramp (3.0 rad/s^2), so the rotation winds up in ~0.5 s
    // rather than snapping on.
    //
    // Note this is a floor on the TARGET rate, not a bypass of the ramp or of steerSpeedDamp - at the ~zero
    // speed a wheelspin happens at, steerSpeedDamp is 1.0 anyway.
    private static final double SPIN_TURN_OMEGA = 1.4;

    // Braking deceleration (m/s^2): the reference brake at REF_MASS & grip 1.0 (BRAKE_REF) scaled by
    // the tire grip limit (a high-grip tire brakes harder; the offroad 0.8g reduces it), the weight
    // (a = F/m), and the chassis braking efficiency (`breaking efficiency`). Used for S braking and the
    // drift's lateral speed bleed. Tuned a bit stronger than the old flat 8.0 for the m12 (its
    // 0.8g / 2865kg config: ~9.2 vs ~8.4 m/s^2). Docs: new-physics.md §7.
    private double brakeAccel() {
        return this.brakingEfficiencyScaled(massScaled(BRAKE_REF * (this.gripLimit() / REF_GRIP)));
    }

    // Apply the chassis `breaking efficiency` to a coast/brake acceleration. 1.0 = unchanged. This is
    // a dedicated brake knob, so changing `engine efficiency` no longer changes how hard the vehicle
    // stops (that coupling was a stop-gap before this field existed); 0 = no coast-down and no brakes.
    private double brakingEfficiencyScaled(double accel) {
        return accel * this.breakingEfficiency;
    }

    // Handbrake deceleration (m/s^2): the rear axle is locked, so it can only scrub a fraction of what
    // the four-wheel foot brake can. Same grip/mass scaling as brakeAccel - a locked rear tire on a
    // low-grip surface slows less, and more mass slows less.
    private double handbrakeAccel() {
        return this.brakeAccel() * HANDBRAKE_BRAKE_RATIO;
    }

    // Whether the driver is holding the handbrake. The key is the vanilla jump flag (SPACE by
    // default): the local player copies input.jumping into it every tick and the server receives the
    // same bit through ServerboundPlayerInputPacket, so both sides read the handbrake from one input
    // that is already synchronized - no extra payload, and the client's prediction cannot lag it.
    // `jumping` is protected on LivingEntity; the mixin accessor is the read.
    private boolean isHandbrakeHeld(@Nullable Player driver) {
        return driver != null && ((LivingEntityJumpingAccessor) driver).hmIsJumping();
    }

    // The most tractive acceleration the tires can pass, m/s^2, on the slope the wheels are standing on.
    //
    // Newton along the normal: N = m*g*cos(theta), so the friction ceiling is mu*m*g*cos(theta) and the
    // acceleration it can produce is mu*g*cos(theta) - mass cancels, exactly as it does for the grade
    // resistance itself. On the flat that is the familiar mu*g (0.8 g for the offroad tire, matching
    // brakeAccel's own ceiling, which is why braking and traction agree about what the tires can do).
    //
    // Uses the RAW terrain pitch, the same value the grade resistance uses, so the two cannot disagree
    // about which slope they are talking about.
    private double tractionLimitAccel() {
        double gripScale = this.trackPhysics ? TRACK_LONGITUDINAL_GRIP_SCALE : LONGITUDINAL_GRIP_SCALE;
        if (!this.terrainPitchValid) {
            return this.gripLimit() * GRAVITY * gripScale; // no slope measured yet: assume flat
        }
        double clamped = Math.max(-GradePhysics.MAX_GRADE_DEG,
                Math.min(GradePhysics.MAX_GRADE_DEG, this.terrainPitch));
        double cos = Math.cos(Math.toRadians(clamped));
        return this.gripLimit() * GRAVITY * gripScale * cos;
    }

    // Whether the tires can pass what is being asked of them, and the drive force they actually deliver.
    //
    // `driveAccel` is what the drivetrain makes available; `gradeAccel` is gravity's pull ALONG the slope
    // (+ = uphill). Both are accelerations, and the contact patch has to supply BOTH: one to hold the
    // vehicle against the slope, one to actually push it.
    //
    // THAT SUM IS THE WHOLE POINT, and leaving the grade out was the bug. On a climb the drivetrain's own
    // demand can be small while the slope is enormous - a vehicle stuck on a 35 degree grade in 1st at
    // walking pace asks for only ~5 m/s^2 of thrust while the grade needs ~6.9 to be held at all. Compared
    // against the tires alone that reads "not slipping", which is exactly wrong: the tires are being asked
    // for ~12 m/s^2 and can pass 7.4, so they break loose and the vehicle does not move. Counting the grade
    // makes the reported symptom (stuck on a slope, wheels spinning) come out of the model instead of being
    // special-cased.
    //
    // The delivered force is capped at the slip ceiling and then the grade is subtracted by the caller
    // (applyGrade), so a break-loose on a steep enough slope yields a net of zero/negative and the vehicle
    // stays put - while `wheelSpin` is true, which is what drives the wheel rotation, the free-revving
    // engine and the smoke.
    //
    // Sets `wheelSpin`, which the wheel animation, the engine speed and the tire smoke all read.
    //
    // Called from the two places that apply drive thrust (forward and reverse). Both sides evaluate it on
    // the same tick from the same inputs - `terrainPitch`, `mass` and `maxLateralG` are derived identically
    // on the client and the server, so it cannot make the driver's prediction diverge.
    private double applyTractionLimit(double driveAccel, double gradeAccel) {
        if (driveAccel <= 0.0) {
            this.wheelSpin = false;
            return driveAccel;
        }
        double limit = this.tractionLimitAccel();
        if (limit <= 0.0) {
            this.wheelSpin = true;
            return 0.0;
        }
        // Friction must carry the thrust AND hold the vehicle on the slope. The grade term is signed:
        // downhill it is negative, i.e. the slope helps and costs the tires nothing.
        //
        // The thrust is scaled by the pedal. `driveAccel` is what the drivetrain can make; what the tires
        // are ASKED for is what the engine is actually delivering at the driver's throttle. Leaving the
        // pedal out judged a gentle part-throttle climb against the full-throttle demand and spun the wheels
        // on any slope at all. The grade is NOT scaled - the slope has to be held whatever the pedal does,
        // which is why easing off does not lose grip.
        double demanded = driveAccel * Mth.clamp(this.getThrottleLevel(), 0.0, 1.0)
                + Math.max(0.0, gradeAccel);
        if (demanded <= limit) {
            this.wheelSpin = false;
            return driveAccel;
        }
        this.wheelSpin = true;
        // A sliding tire grips less than a rolling one. Never hand back more than was asked for.
        return Math.min(driveAccel, limit * SLIP_GRIP_FRACTION);
    }

    // Reverse gear's top speed: the drivetrain's reverse ratio at redline when one is fitted, otherwise
    // the legacy 1/6 of top speed (docs/powertrain.md §2.6 - the ratio replaced that magic constant).
    private double reverseMaxSpeed() {
        return this.powertrain != null ? this.powertrain.reverseTopSpeedMs() : this.getMaxSpeed() / 6.0;
    }

    // --- Drivetrain helpers (docs/powertrain.md). All of them fall back to the legacy behaviour when
    // --- no drivetrain is fitted, so a vehicle built from old parts is untouched.

    // Automatic gear selection for this tick, plus the shift timer. Run once per grounded physics tick,
    // before the throttle branches, so the cut counts down whether or not W is held.
    //
    // The BASE gear is DERIVED from road speed rather than latched with hysteresis: it selects the drive
    // force, which is the dominant term in the model, so a client/server disagreement would feed back
    // into speed. As a pure function of |v| it cannot diverge once the two speeds agree (§2.3) - and the
    // load-aware override below only ever HOLDS a lower gear on a climb, using the same grade/mass the
    // physics already uses on both sides.
    // NOTE: it keeps selecting through a drift - a slide that bleeds speed will downshift mid-corner,
    // which is deliberate (the gear follows the wheels), but it does perturb the drift balance.
    private void updateGear() {
        if (this.powertrain == null) {
            return;
        }
        if (this.shiftTimer > 0) {
            this.shiftTimer--;
        }
        // Reverse has its own range (R1 creeper .. Rlast road reverse) and its own shift table. While
        // reversing the forward gear is irrelevant, so selecting it would just churn the shift timer.
        if (this.reversing) {
            if (this.reverseShiftCooldown > 0) {
                this.reverseShiftCooldown--;
            }
            int nextReverse = this.powertrain.reverseGearFor(this.speed);
            if (nextReverse != this.reverseGear && this.reverseShiftCooldown == 0) {
                this.reverseGear = nextReverse;
                this.shiftTimer = this.powertrain.shiftTimeTicks();
                this.reverseShiftCooldown = GEAR_SHIFT_COOLDOWN_TICKS;
            }
            return;
        }
        this.reverseGear = 1;
        this.reverseShiftCooldown = 0;
        if (this.gearCooldownTicks > 0) {
            this.gearCooldownTicks--;
            if (this.gearCooldownTicks == 0) {
                this.gearCooldownDir = 0; // served: both directions allowed again
            }
        }
        int next = this.powertrain.gearFor(this.speed);
        if (next == this.gear) {
            this.gearDownHoldTicks = 0; // the demand is gone, so any accumulated hold is void
            return;
        }
        int direction = Integer.signum(next - this.gear);
        boolean downshift = direction < 0;
        boolean pedalDown = this.getThrottleLevel() > 0.0;
        // LOAD-AWARE SCHEDULING (the climb fix). The speed-only table upshifts at the engine's power peak,
        // which on a slope can be a gear that cannot hold the grade - the vehicle then bogs and stops -
        // and the on-throttle hold below delays the recovery by another second. Use the actual grade as
        // the load signal:
        //   - refuse an UPSHIFT whose next gear's thrust cannot overcome the grade;
        //   - when the CURRENT gear cannot hold it either, let the needed downshift fire at once (skip
        //     both the 1 s on-throttle hold and the reverse-shift cooldown).
        // On the flat/downhill this is a no-op (nextAccel is far above the tiny rolling term).
        double grade = this.gradeResistance();
        // boost is deliberately NOT part of the decision: it is a per-tick state, and the gear must stay
        // identical on the driver's client and the server (both predict this tick). The no-boost thrust
        // is the conservative figure anyway - if the next gear cannot pull the slope without forced
        // induction, it cannot pull it reliably with it either.
        boolean currentHolds = this.reversing || grade <= 0.0
                || this.powertrain.driveAccel(this.speed, this.gear, this.mass, 0.0) >= grade;
        if (!downshift && !this.reversing && grade > 0.0) {
            double nextAccel = this.powertrain.driveAccel(this.speed, next, this.mass, 0.0);
            if (nextAccel < grade) {
                this.gearDownHoldTicks = 0;
                return; // hold the lower gear: the next one cannot pull this slope
            }
        }
        // The on-throttle hold counts the demand UP even while the cooldown is refusing the shift, so that
        // the moment the cooldown expires a demand that has already persisted long enough fires at once -
        // rather than the two rules stacking into a 1.5 s delay.
        if (downshift && pedalDown) {
            this.gearDownHoldTicks++;
        } else {
            this.gearDownHoldTicks = 0;
        }
        if (this.gearCooldownTicks > 0 && direction == this.gearCooldownDir && currentHolds) {
            return; // the last shift still forbids going back this way
        }
        // On throttle a downshift must have persisted for the full hold; off throttle it is immediate.
        // Skipped when the current gear is already losing the grade - waiting there means stopping.
        if (downshift && pedalDown && currentHolds && this.gearDownHoldTicks < GEAR_DOWNSHIFT_HOLD_TICKS) {
            return;
        }
        this.gear = Math.max(1, Math.min(this.powertrain.gearCount(), next));
        this.shiftTimer = this.powertrain.shiftTimeTicks();
        this.gearDownHoldTicks = 0;
        // Arm the cooldown against the OPPOSITE direction: an upshift blocks the next downshift and vice
        // versa. Computed from the direction BEFORE `gear` was overwritten.
        this.gearCooldownDir = -direction;
        this.gearCooldownTicks = GEAR_SHIFT_COOLDOWN_TICKS;
    }

    // Forward thrust (m/s^2) for this tick. With a drivetrain: geared torque through the current gear,
    // scaled by the shift cut, and NOT mass-scaled - the torque is authored in real N*m so the model is
    // the honest F/m (docs §6.2). Without one: the legacy curve at reference mass, exactly as before.
    private double forwardDriveAccel() {
        if (!this.isEngineRunning()) {
            return 0.0; // cranking: the starter motor turns the engine, it does not drive the wheels
        }
        if (this.drivetrainFrozen()) {
            return 0.0; // transmission / electronics failure: the engine may rev, nothing reaches the wheels
        }
        if (this.powertrain == null) {
            return massScaled(this.getAcceleration(this.speed)) * this.trackDriveEfficiency() * this.driveThrustFactor();
        }
        double cut = this.shiftTimer > 0 ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
        return this.powertrain.driveAccel(this.speed, this.gear, this.mass, this.boost)
                * cut * this.trackDriveEfficiency() * this.driveThrustFactor();
    }

    // Advance the engine's crank, and start it when a driver arrives. Run once per tick, on BOTH sides.
    //
    // The crank starts on the RISING edge of "a driver is aboard" and then runs to completion; leaving and
    // re-entering mid-crank keeps the remaining time (the engine is already turning over), but stepping into
    // a vehicle whose engine is OFF starts a fresh crank.
    private void updateEngineStart() {
        boolean hasDriver = this.hasDriver();
        if (!hasDriver) {
            // Nobody aboard: the engine is off, so the next mount cranks from the start. (This also stops a
            // half-cranked engine from finishing itself while the vehicle sits empty.)
            this.startupTicksLeft = 0;
        } else {
            // Count the crank DOWN FIRST, then arm a fresh one. Arming before counting spent a tick on the
            // mount tick itself, so a `startup time` of N held the engine back for only N-1 ticks.
            if (this.startupTicksLeft > 0) {
                this.startupTicksLeft--;
            }
            if (this.startupTicksLeft <= 0 && !this.hadDriverLastTick) {
                this.startupTicksLeft = this.startupTicksTotal;
            }
        }
        this.hadDriverLastTick = hasDriver;
    }

    // Whether the engine is RUNNING: a driver is aboard, the crank has finished and there is fuel in the tank.
    // Everything the engine produces is gated on this - torque, rpm, boost, and the loop audio (the `start`
    // one-shot is not, since it IS the cranking sound). A vehicle with no `startup time` is running the moment a
    // driver sits down.
    public boolean isEngineRunning() {
        // A knocked-out engine (see the armour model) produces nothing: the crank cannot complete.
        return this.hasDriver() && this.startupTicksLeft <= 0 && !this.isEngineDamaged() && this.hasFuel();
    }

    // Whether the engine is cranking right now (driver aboard, startup time still counting).
    public boolean isEngineCranking() {
        return this.hasDriver() && this.startupTicksLeft > 0;
    }

    // --- Fuel system ---------------------------------------------------------------------------------
    // The tank holds `fuelLevel` in the engine's unit: mB for diesel / gasoline, FE for `electric`. The capacity
    // is `tankSize` (base + attachments). A vehicle with no tank, no consumption or no fuel type simply has no
    // fuel system and runs forever - which is exactly what every pack authored before this existed gets.
    //
    // Consumption: the pack documents it as "linear from 0 at a standstill to `max fuel consumption` at top
    // speed", so the burn is `maxFuelConsumption * |speed| / maxSpeed` per tick. It is deliberately NOT
    // throttle-based: the number then depends only on how fast the vehicle is actually travelling, which is what
    // the data author writes down (and it keeps the tank honest while coasting).
    //
    // Refuelling is the studio's job: a gas station bolted to the same studio_base floor fills any vehicle
    // parked on it (see GasStationBlockEntity.serverTick). Creative drivers never burn fuel.

    // True when this vehicle actually burns fuel: a real tank, an engine that consumes, and a fuel type.
    public boolean usesFuel() {
        return this.tankSize > 0.0 && this.maxFuelConsumption > 0.0 && !this.fuel.isEmpty();
    }

    // The fuel type the engine wants ("gasoline" / "diesel" / "electric"), or "" when it declares none.
    public String fuelType() {
        return this.fuel;
    }

    public double getTankSize() {
        return Math.max(0.0, this.tankSize);
    }

    // Current fuel level. The SERVER owns the number; the CLIENT reads the synced copy inside WEAPON_SELECTION
    // (rounded UP, so both sides agree about exactly when the tank runs dry). Before the first sync the key is
    // absent and the client assumes "fuelled" - that is what lets the driver's prediction run from tick one.
    public double getFuelLevel() {
        if (!this.level().isClientSide) {
            return this.fuelLevel;
        }
        CompoundTag tag = this.entityData.get(WEAPON_SELECTION);
        return tag.contains("fuel") ? tag.getFloat("fuel") : Double.MAX_VALUE;
    }

    // How much more the tank can take right now.
    public double fuelSpace() {
        return this.usesFuel() ? Math.max(0.0, this.tankSize - this.fuelLevel) : 0.0;
    }

    // Server-only: pump `amount` into the tank, returning what actually went in (never more than the free space).
    public double addFuel(double amount) {
        if (this.level().isClientSide || amount <= 0.0 || !this.usesFuel()) {
            return 0.0;
        }
        double added = Math.min(amount, this.fuelSpace());
        if (added <= 0.0) {
            return 0.0;
        }
        this.fuelLevel += added;
        return added;
    }

    // Can this vehicle be filled from a station holding `kind` ("diesel" / "gasoline" / "electric")?
    public boolean acceptsFuel(@Nullable String kind) {
        return this.usesFuel() && kind != null && !kind.isEmpty() && kind.equals(this.fuel);
    }

    // No fuel means no combustion: the engine cuts (see isEngineRunning). A vehicle without a fuel system always
    // has fuel.
    public boolean hasFuel() {
        return !this.usesFuel() || this.getFuelLevel() > 0.0;
    }

    // A creative driver never burns fuel (the tank simply stays as it is).
    private boolean isCreativeDriver() {
        return this.getControllingPassenger() instanceof Player player && player.getAbilities().instabuild;
    }

    // Server-only, once per tick AFTER the physics: burn the fuel for the distance covered this tick.
    private void updateFuel() {
        if (!this.usesFuel() || this.isCreativeDriver() || !this.isEngineRunning()) {
            return;
        }
        double load = Math.min(1.0, Math.abs(this.speed) / Math.max(1.0, this.maxSpeed));
        if (load <= 0.0) {
            return; // standing still burns nothing (the authored model is speed-linear)
        }
        double before = this.fuelLevel;
        this.fuelLevel = Math.max(0.0, this.fuelLevel - this.maxFuelConsumption * load);
        if (before > 0.0 && this.fuelLevel <= 0.0) {
            // Ran dry: the engine cuts on the next tick. Tell the driver once, on the action bar.
            if (this.getControllingPassenger() instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("haloomnimotive.vehicle.out_of_fuel"), true);
            }
        }
    }

    // A fresh vehicle comes with a FULL tank; a saved one keeps whatever `readAdditionalSaveData` restored.
    private void ensureFuel() {
        if (this.fuelInitialised || this.level().isClientSide) {
            return;
        }
        if (this.getResolvedVehicle() == null) {
            return; // not resolved yet: try again next tick
        }
        this.fuelInitialised = true;
        this.fuelLevel = Math.max(0.0, this.tankSize);
    }

    // Reverse thrust (m/s^2, applied backwards by the caller): the same engine through the reverse
    // ratio. Only this branch goes through the drivetrain - S is "drive backwards", while W while
    // reversing stays a brake (it means "stop, then go forward", not engine torque).
    private double reverseDriveAccel() {
        if (!this.isEngineRunning()) {
            return 0.0; // cranking: no combustion, so no torque in either direction
        }
        if (this.drivetrainFrozen()) {
            return 0.0; // transmission / electronics failure: reverse is gone too, not just forward
        }
        if (this.powertrain == null) {
            return massScaled(REVERSE_ACCEL);
        }
        double cut = this.shiftTimer > 0 ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
        return this.powertrain.driveAccelReverse(this.speed, this.mass, this.boost, this.reverseGear)
                * cut * this.trackDriveEfficiency() * this.driveThrustFactor();
    }

    // Advance the engine speed the tacho and the turbo see, and step the boost towards its target.
    // Three cases, sharing one boost lag afterwards:
    //   handbrake - the clutch is out, so the crank is disconnected from the wheels and falls back to
    //               idle regardless of road speed or throttle. This is the only case besides the air
    //               where the engine is not a read of the gearing; docs/powertrain.md §1.3.
    //   grounded - the crank is locked to the wheels through the gearing, so this is a pure read of the
    //              speed the vehicle just reached. That holds THROUGH A SHIFT as well: a shift is a torque
    //              interruption (see forwardDriveAccel), not a free-rev, so the new gear's rpm appears
    //              immediately and only the easing below smooths the step. There is deliberately no
    //              "blip" between gears.
    //   airborne - the wheels are unloaded, so the crank is no longer tied to road speed and free-revs
    //              towards the throttle (docs §1.4).
    private void updateEngineSpeed(boolean grounded, double throttle, boolean handbrake) {
        if (this.powertrain == null) {
            return;
        }
        // Cranking: the engine is being turned over, not running. Its rpm belongs at 0 (a starter spins the
        // crank at a few hundred rpm, and the tacho does not read it), and there is no exhaust to spin a
        // turbo, so the boost target is 0 too. Gated here rather than at the callers because this is the one
        // place both consumers - the gauge and the sound mixer - read from.
        if (!this.isEngineRunning()) {
            this.displayRpm = 0.0;
            this.boost = 0.0;
            return;
        }
        double target;
        if (handbrake) {
            target = this.powertrain.idleRpm();
        } else if (grounded) {
            target = this.wheelSpin
                    // Tires slipping: the crank is no longer tied to road speed either, so it free-revs
                    // towards the throttle exactly as it does in the air. Without this the vehicle
                    // standing still on a slope pinned the tacho at idle (rpmAt(0, gear) == idle) while
                    // the driver held full throttle - the "the engine is not even turning" report.
                    ? this.powertrain.airborneRpm(throttle, this.displayRpm, DT)
                    : this.isReversing()
                            ? this.powertrain.rpmReverse(this.speed, this.reverseGear)
                            : this.powertrain.rpmAt(this.speed, this.gear);
        } else {
            target = this.powertrain.airborneRpm(throttle, this.displayRpm, DT);
        }
        // Ease towards the target HERE, at the single place both consumers read, rather than in the HUD and
        // the sound mixer separately. Two reasons:
        //   - the raw value steps by thousands of rpm in one tick on a shift, so neither the needle nor the
        //     mix may follow it directly (see Powertrain.displayEase);
        //   - a shift holds torque cut for the whole `shift time`, so the ease is tied to what is LEFT of
        //     that window, making the sweep land exactly as the gearbox re-engages. A fixed rate used to
        //     finish in ~4 ticks and leave the revs parked for the rest of a 10-tick shift.
        // Airborne is a continuous free-rev and is eased by its own time constant, so it passes through.
        // The handbrake is a step target like a shift's, so it uses the base display response instead.
        if (grounded || handbrake) {
            this.displayRpm += (target - this.displayRpm)
                    * Powertrain.displayEase(handbrake ? 0 : this.shiftTimer);
        } else {
            this.displayRpm = target;
        }
        this.displayRpm = this.revLimiter(this.displayRpm);
        this.boost = this.powertrain.stepBoost(this.boost, this.displayRpm, DT);
    }

    // The fuel-cut flicker, applied to the engine speed the tacho and the audio read (see LIMITER_*).
    //
    // Only bites once the engine is actually ON the limiter, i.e. the speed has reached the redline with
    // throttle still asking for more - free-revving, a shift blip surging up, or a low gear wound out. Below
    // that the value is passed through untouched, so ordinary driving is unaffected.
    //
    // Deliberately NOT a physics change: like the shift blip, this only shapes the readout. The thrust model
    // re-derives its own rpm from road speed, so the limiter cannot feed back into acceleration and the
    // client cannot diverge from the server.
    private double revLimiter(double rpm) {
        double redline = this.powertrain.redline();
        if (rpm < redline) {
            return rpm; // not on the limiter: nothing to cut
        }
        this.limiterPhase += LIMITER_HZ * DT;
        this.limiterPhase -= Math.floor(this.limiterPhase); // keep it in [0,1) so precision never drifts
        if (this.limiterPhase >= LIMITER_DUTY) {
            return redline; // fuel restored: the engine sits back on the limiter
        }
        // Fuel cut: the crank coasts down through the cut window (a real cut is a switch, so the speed falls
        // steadily rather than following a curve).
        return redline * (1.0 - LIMITER_DROP_RATIO * (1.0 - this.limiterPhase / LIMITER_DUTY));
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

    // True when the resolved chassis drives with the TRACK physics ("vehicle_track"). Read by the
    // renderer/model to switch the wheel animation to per-side track spin. Resolving here keeps it
    // correct even before the instance's first physics tick.
    public boolean isTrackPhysics() {
        this.resolveVehicle();
        return this.trackPhysics;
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

    // One manned weapon emplacement: the slot index the seat refers to (AttachmentDef.index), the part
    // that carries it, the EFFECTIVE muzzle rig (child weapon's, else the mount's), and the SELECTED
    // weapon spec. Mirrors the walk in updateWeapons, so "which part owns slot N" has exactly one
    // definition.
    public record WeaponSlot(int index, PartAppearance part, TurretView muzzle, WeaponDef weapon) {
    }

    // Every equipped weapon emplacement on this vehicle, in the same order updateWeapons fires them. The
    // client's weapon sound system walks this to find the part (and its `muzzle` rig) behind a shot; the
    // entity itself only needs the list, not the slot, so this is purely a lookup for the audio side.
    public List<WeaponSlot> getWeaponSlots() {
        ResolvedVehicle v = this.resolveVehicle();
        if (v == null) {
            return List.of();
        }
        List<WeaponSlot> out = new ArrayList<>();
        for (WeaponMount mount : v.weaponMounts()) {
            if (mount.weapons().isEmpty()) {
                continue;
            }
            int index = this.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
            WeaponEntry entry = mount.entry(index);
            out.add(new WeaponSlot(mount.slotIndex(), entry.part(), entry.muzzle(), entry.weapon()));
        }
        return out;
    }

    // Resolved weapon stations (chassis slot -> mount -> weapon). Public for the render layer (which
    // must aim the MOUNT part and nest the weapon under it) and for the client camera/crosshair.
    public List<WeaponMount> getWeaponMounts() {
        ResolvedVehicle v = this.resolveVehicle();
        return v == null ? List.of() : v.weaponMounts();
    }

    @Nullable
    public WeaponMount getWeaponMount(int slotIndex) {
        ResolvedVehicle v = this.resolveVehicle();
        return v == null ? null : v.weaponMountForSlot(slotIndex);
    }

    @Nullable
    public WeaponMount getWeaponMountForKey(String mountKey) {
        for (WeaponMount mount : this.getWeaponMounts()) {
            if (mount.isMountKey(mountKey)) {
                return mount;
            }
        }
        return null;
    }

    public Map<String, AttachmentBinding> getBindings() {
        ResolvedVehicle v = this.resolveVehicle();
        return v == null ? Map.of() : v.bindings();
    }

    // The wheel 6-slot bone mapping (from the wheel attachment's binding), for the steering animation.
    // Each slot is a list: a wheel part binds one bone, a tracked part binds its whole road-wheel set.
    public Map<String, List<String>> getWheelBones() {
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

    // `terrain adaptation` (blocks) of the equipped wheel slot: how far each wheel bone may float up/down
    // independently of the body. 0 = rigid wheels / no wheel slot.
    public double getWheelTerrainAdaptation() {
        ResolvedVehicle v = this.resolveVehicle();
        if (v == null) {
            return 0.0;
        }
        double adaptation = 0.0;
        for (AttachmentBinding b : v.bindings().values()) {
            if (b.wheelBones() != null) {
                adaptation = Math.max(adaptation, b.terrainAdaptation());
            }
        }
        return adaptation;
    }

    // Per wheel-slot vertical LIFT in MODEL UNITS for the current frame. Terrain and G-force are isolated:
    //   - terrain: best-fit-plane residual, NEGATED (the raw residual direction is opposite to the bone Y
    //     axis we drive);
    //   - G pitch (accel/brake): the visual-body pitch residual, NEGATED;
    //   - G roll (left/right): the visual-body roll residual, POSITIVE for every chassis. Normal vehicles
    //     and `motorcycle center of gravity` both use the same sign here; the motorcycle's body already
    //     banks the other way, which is exactly why this wheel term must follow it positively.
    // Each part is relative to its own four-wheel average, clamped to +/- `terrain adaptation` blocks and
    // smoothed per slot. Track physics keeps rigid road wheels.
    public Map<String, Float> getWheelTerrainLift() {
        ResolvedVehicle v = this.resolveVehicle();
        double adaptation = this.getWheelTerrainAdaptation();
        if (v == null || adaptation <= 0.0 || this.isTrackPhysics() || this.wheelLocators.size() < 4) {
            return Map.of();
        }
        double yawRad = Math.toRadians(this.getYRot());
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad);
        double rgtX = Math.cos(yawRad), rgtZ = Math.sin(yawRad);
        double[] h = new double[4];
        double[] gRollRaw = new double[4];
        double[] gPitchRaw = new double[4];
        double gRollSum = 0.0;
        double gPitchSum = 0.0;
        double gPitch = this.visualPitch - this.terrainPitch;
        double gRoll = this.visualRoll - this.terrainRoll;
        for (int i = 0; i < 4; i++) {
            Vec3 local = this.wheelLocators.get(i);
            h[i] = this.groundHeightAt(this.getX() + rgtX * local.x + fwdX * local.z,
                    this.getZ() + rgtZ * local.x + fwdZ * local.z);
            gRollRaw[i] = bodyPlaneY(local, 0.0, gRoll);
            gPitchRaw[i] = bodyPlaneY(local, gPitch, 0.0);
            gRollSum += gRollRaw[i];
            gPitchSum += gPitchRaw[i];
        }
        double gRollAvg = gRollSum * 0.25;
        double gPitchAvg = gPitchSum * 0.25;
        double fl = h[0], fr = h[1], rl = h[2], rr = h[3];
        double terrainFl = (fl - fr - rl + rr) * 0.25;
        double terrainFr = (fr - fl - rr + rl) * 0.25;
        double terrainRl = (rl - rr - fl + fr) * 0.25;
        double terrainRr = (rr - rl - fr + fl) * 0.25;
        double unitsPerBlock = 1.0 / Math.max(1.0e-6, v.base().modelScale());
        float maxUnits = (float) (adaptation * unitsPerBlock);
        Map<String, Float> lifts = new HashMap<>();
        this.putSmoothedLift(lifts, "left front steering wheel",
                (-terrainFl + (gRollRaw[0] - gRollAvg) - (gPitchRaw[0] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        this.putSmoothedLift(lifts, "right front steering wheel",
                (-terrainFr + (gRollRaw[1] - gRollAvg) - (gPitchRaw[1] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        this.putSmoothedLift(lifts, "left rear steering wheel",
                (-terrainRl + (gRollRaw[2] - gRollAvg) - (gPitchRaw[2] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        this.putSmoothedLift(lifts, "right rear steering wheel",
                (-terrainRr + (gRollRaw[3] - gRollAvg) - (gPitchRaw[3] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        // Non-steering slots are the rear axle on the m274; a chassis that binds only these gets the rear
        // corner lift, which is also the sensible fallback for a two-wheel-per-side layout.
        this.putSmoothedLift(lifts, "left wheel",
                (-terrainRl + (gRollRaw[2] - gRollAvg) - (gPitchRaw[2] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        this.putSmoothedLift(lifts, "right wheel",
                (-terrainRr + (gRollRaw[3] - gRollAvg) - (gPitchRaw[3] - gPitchAvg))
                        * unitsPerBlock, maxUnits);
        return lifts;
    }

    // Height of a local point on a plane pitched/rolled by the given degrees, using the same inverse-
    // mirrored transform as tiltVehicleLocal. Used to isolate the G pitch and G roll contributions.
    private static double bodyPlaneY(Vec3 local, double pitchDeg, double rollDeg) {
        Vec3 rolled = rotZ(new Vec3(local.x, 0.0, local.z), (float) -rollDeg);
        return rotX(rolled, (float) -pitchDeg).y;
    }

    // Exponential smoothing in MODEL units. Called once per rendered frame per wheel slot; the first
    // frame snaps to the target (no pop from rest), later frames ease toward it so a tyre stepping onto a
    // block does not teleport. The smoothed value is re-clamped in case the adaptation limit shrank.
    private void putSmoothedLift(Map<String, Float> out, String key, double targetUnits, float maxUnits) {
        float target = clampUnits(targetUnits, maxUnits);
        Float previous = this.terrainAdaptationSmooth.get(key);
        float smoothed = previous == null ? target : previous + (target - previous) * TERRAIN_ADAPT_SMOOTH;
        smoothed = clampUnits(smoothed, maxUnits);
        this.terrainAdaptationSmooth.put(key, smoothed);
        out.put(key, smoothed);
    }

    private static float clampUnits(double value, float limit) {
        return (float) Math.max(-limit, Math.min(limit, value));
    }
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
        // A WRECK (see onDestroyed) is sealed: nobody can board it.
        return this.hasPhysics() && passenger instanceof Player && this.hasFreeSeat() && !this.isWrecked();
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
        // A departed gunner stops firing (the firingPlayers set is server-only, but clear both sides).
        this.firingPlayers.remove(passenger.getUUID());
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

    // The weapon slot (chassis attachment `index`) a rider's seat is bound to, or -1 when the seat
    // operates no weapon. Deterministic on both sides (seats + equipped parts are synced), so the
    // client can gate the fire key on it and the server can pick the gunner per slot.
    public int turretIndexOf(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        return seat == null ? -1 : seat.turretIndex();
    }

    // The seat a rider is bound to (same as the private riderSeat used internally) - public so the
    // client camera helpers can read the seat's camera bone/offset (see entity/client/SeatCameraAnchor).
    public SeatDef seatDefOf(Entity rider) {
        return this.riderSeat(rider);
    }

    // Whether a rider must not use left/right interactions while seated: the driver (they drive with
    // WASD only) or a gunner whose seat has a turret index that is actually equipped (left click is
    // reserved for the turret fire key). See VehicleRiderInputEvents.
    public boolean blocksPassengerInteractions(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null) {
            return false;
        }
        if (seat.driver()) {
            return true;
        }
        if (seat.turretIndex() < 0) {
            return false;
        }
        return this.hasEquippedWeaponSlot(seat.turretIndex());
    }

    // Whether an equipped weapon part is bound to the chassis slot with the given index.
    private boolean hasEquippedWeaponSlot(int index) {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return false;
        }
        for (WeaponMount mount : v.weaponMounts()) {
            if (mount.slotIndex() == index && mount.armed()) {
                return true;
            }
        }
        return false;
    }

    // Trigger hold state from a gunner (client -> server VehicleFirePayload). Server-authoritative;
    // consulted only by updateWeapons(). Cleared in removePassenger when the gunner leaves.
    public void setFiring(Player gunner, boolean firing) {
        if (gunner == null) {
            return;
        }
        if (firing) {
            this.firingPlayers.add(gunner.getUUID());
        } else {
            this.firingPlayers.remove(gunner.getUUID());
        }
    }

    private boolean isFiring(Entity rider) {
        return rider != null && this.firingPlayers.contains(rider.getUUID());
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
                    CarKeyItem.bindVehicle(held, id, readPartsFromTag(this.entityData.get(PARTS)), this.health);
                    this.discard();
                }
                return InteractionResult.SUCCESS;
            }
            // bare placeholder (no configured chassis): fall through to the normal mount behaviour.
        }
        // Sneak + right-click opens the vehicle GUI (维修 / 存储 / 燃料 / 成员). Sneaking is also what stops
        // the vanilla mount below, so this can never steal a normal board - and it is checked AFTER the car
        // key, which keeps its own right-click.
        if (player.isShiftKeyDown() && !held.is(HaloOmniMotive.CAR_KEY.get()) && this.hasPhysics()
                && !this.isWrecked()) {
            if (player instanceof ServerPlayer serverPlayer) {
                this.openVehicleMenu(serverPlayer);
            }
            return InteractionResult.CONSUME;
        }
        // Mount a free seat (the empty vehicle's first rider becomes the driver at seat 0; further
        // riders take the next available passenger seat). A bare placeholder has no physics, so it is
        // never ridable. Sneaking is blocked (vanilla) - riders exit via the hold-J dismount instead.
        if (!this.level().isClientSide && this.hasPhysics() && !this.isWrecked()
                && this.hasFreeSeat() && !player.isShiftKeyDown()) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return super.interact(player, hand);
    }

    // A click resolved against the OBB hull (ProjectileUtilMixin) arrives as an interactAt with the
    // hull point - answer it exactly like a plain entity click. The CLIENT falls back from interactAt
    // to interact when this passes, but the SERVER's INTERACT_AT handler does not, so delegating here
    // is what makes a hull right-click (mount / car key) actually work end to end.
    @Override
    public InteractionResult interactAt(Player player, Vec3 location, InteractionHand hand) {
        return this.interact(player, hand);
    }

    // Every cargo hold this vehicle carries is dropped where it dies, so contents can never disappear with a
    // vehicle that is blown up or despawned by a car key. Vehicle chunks unloading are NOT a destruction.
    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!this.level().isClientSide && reason != null && reason.shouldDestroy()) {
            this.dropStorages();
        }
        super.remove(reason);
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
        // Body tilt: the seat is a point rigidly attached to the chassis, so a pitched/rolled vehicle
        // must carry the rider with it. The renderer draws the model as Y(180-yaw)·X(pitch)·Z(roll),
        // which in this vehicle-local frame (X/Z mirrored) is X(-pitch)·Z(-roll); applying it to the
        // seat offset is what keeps the rider ON the seat instead of floating at the flat-ride height.
        Vec3 local = this.tiltVehicleLocal(new Vec3(seat.x(), seat.y(), seat.z()), partialTick);
        return local.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
    }

    // Apply the chassis's VISUAL pitch/roll to a vehicle-local point (no yaw, no translation). This is
    // the inverse-mirrored version of VehicleWheelRenderer's Y(180-yaw)·X(pitch)·Z(roll): the model
    // frame is X/Z-mirrored into the seat frame, so M·X(p)·Z(r)·M = X(-p)·Z(-r). Used for riders,
    // first/third-person anchors and any client rig that must sit on the tilted body.
    public Vec3 tiltVehicleLocal(Vec3 local, float partialTick) {
        Vec3 rolled = rotZ(local, -this.getRoll(partialTick));
        return rotX(rolled, -this.getPitch(partialTick));
    }

    // Whether a rider's seat restricts their look to a yaw arc (SeatDef yaw min/max).
    public boolean seatRestrictsYaw(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        return seat != null && seat.hasYawRange();
    }

    // The world-space point a rider's first-person camera is bound to when their seat has "use advanced
    // first-person": the seat's "advanced first-person offset" (a vehicle-local point, relative to the
    // model's base bone pivot = the vehicle origin), tilted with the body's visual pitch/roll and then
    // rotated with the vehicle's yaw, same local frame as the seat offsets. Null when the seat does not
    // bind the first-person view.
    public Vec3 firstPersonCameraAnchor(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasAdvancedFirstPerson()) {
            return null;
        }
        Vec3 local = seat.cameraOffset();
        if (local == null) {
            return null;
        }
        // The cockpit anchor is rigidly attached to the chassis too: tilt it before yaw so a pitching /
        // rolling vehicle carries the camera eye with the body (otherwise the view slides through it).
        Vec3 tilted = this.tiltVehicleLocal(new Vec3(local.x, local.y, local.z), 1.0f);
        Vec3 rotated = tilted.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
        return new Vec3(this.getX() + rotated.x, this.getY() + rotated.y, this.getZ() + rotated.z);
    }

    // The world-space anchor of a rider's advanced third-person back camera (their seat's "advanced
    // third-person offset".anchor, tilted with the body's visual pitch/roll and rotated with the vehicle
    // yaw - the chase camera's rotation center), or null when the seat does not enable advanced
    // third-person. The vehicle's own position/yaw are interpolated by the render partial tick so the
    // anchor (and thus the camera) tracks the smoothed model instead of stepping once per tick (which
    // made the view jitter).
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
        Vec3 rotated = this.tiltVehicleLocal(new Vec3(local.x, local.y, local.z), partialTick)
                .yRot(-yaw * (float) (Math.PI / 180.0));
        return new Vec3(px + rotated.x, py + rotated.y, pz + rotated.z);
    }

    // The retreat distance (blocks) from the anchor for a rider's advanced third-person back camera,
    // or -1 when the seat does not enable it.
    public double thirdPersonCameraDistance(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        return (seat != null && seat.hasAdvancedThirdPerson()) ? seat.thirdPersonDistance() : -1.0;
    }

    // Clamp a rider's look yaw (degrees, world) into their seat's allowed arc. Seat arcs are authored
    // RELATIVE TO THE VEHICLE'S FORWARD, so the clamp rotates with the chassis: a rear-hitch seat with
    // 90..-90 keeps allowing the BACK half no matter which way the vehicle faces.
    public float clampRiderYaw(Entity rider, float yaw) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasYawRange()) {
            return yaw;
        }
        float vehicleYaw = this.getYRot();
        double relative = Mth.wrapDegrees(yaw - vehicleYaw);
        double clamped = seat.clampYaw(relative);
        return (float) Mth.wrapDegrees(vehicleYaw + clamped);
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
                passenger.setYRot(this.clampRiderYaw(passenger, passenger.getYRot()));
            }
        }
    }

    private static long turretStateKey(int slotIndex, int weaponIndex) {
        return ((long) slotIndex << 32) | (weaponIndex & 0xFFFFFFFFL);
    }

    // Synced ammo readout for the SELECTED weapon of one station: loaded rounds in the magazine (-1 for a
    // belt-fed gun), reserve rounds in the gunner's inventory, creative (infinite), and belt-fed.
    public record WeaponAmmo(int magazine, int reserve, boolean creative, boolean belt) {
    }

    @Nullable
    public WeaponAmmo weaponAmmo(int slotIndex) {
        CompoundTag all = this.entityData.get(WEAPON_AMMO);
        String key = Integer.toString(slotIndex);
        if (!all.contains(key)) {
            return null;
        }
        CompoundTag t = all.getCompound(key);
        return new WeaponAmmo(t.getInt("magazine"), t.getInt("reserve"),
                t.getBoolean("creative"), t.getBoolean("belt"));
    }

    // Server-only, every tick: mirror the selected weapon's magazine/reserve for each station. The tag is
    // only re-sent when a number actually changes (shot, reload, ammo pickup, switch).
    private void updateWeaponAmmoState() {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return;
        }
        CompoundTag all = new CompoundTag();
        for (WeaponMount mount : v.weaponMounts()) {
            if (mount.weapons().isEmpty()) {
                continue;
            }
            int weaponIndex = this.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
            WeaponDef weapon = mount.weapons().get(weaponIndex);
            Entity gunner = null;
            for (Entity p : this.getPassengers()) {
                SeatDef s = this.riderSeat(p);
                if (s != null && s.turretIndex() == mount.slotIndex()) {
                    gunner = p;
                    break;
                }
            }
            boolean creative = weapon.ammoRack(); // self-loading rack: reserve reads as INF
            int reserve = 0;
            if (gunner instanceof Player player) {
                creative |= player.getAbilities().instabuild;
                if (!creative) {
                    reserve = countAmmo(player, weapon.ammoItem());
                }
            }
            TurretState state = this.turretStates.get(turretStateKey(mount.slotIndex(), weaponIndex));
            int magazine = weapon.magazineFed() && state != null ? state.magazine : -1;
            CompoundTag entry = new CompoundTag();
            entry.putInt("magazine", magazine);
            entry.putInt("reserve", reserve);
            entry.putBoolean("creative", creative);
            entry.putBoolean("belt", !weapon.magazineFed());
            all.put(Integer.toString(mount.slotIndex()), entry);
        }
        if (!all.equals(this.entityData.get(WEAPON_AMMO))) {
            this.entityData.set(WEAPON_AMMO, all);
        }
    }

    private static int countAmmo(Player player, Item ammo) {
        if (ammo == Items.AIR) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ammo)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    // Selected weapon index in a station's `weapon` list (0 when unset / a part swap shrank the list).
    // Synced from the server so the gunner HUD and the actual firing gun always agree.
    public int selectedWeaponIndex(int slotIndex, int weaponCount) {
        if (weaponCount <= 0) {
            return 0;
        }
        int selected = this.entityData.get(WEAPON_SELECTION).getInt(Integer.toString(slotIndex));
        return Math.max(0, Math.min(weaponCount - 1, selected));
    }

    // Server-side (weapon-switch key): cycle the station this rider mans to its next weapon spec. No-op
    // for a seat without a turret, a station with fewer than two weapons, or a non-rider.
    public void cycleWeapon(Entity rider) {
        if (this.level().isClientSide) {
            return;
        }
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || seat.turretIndex() < 0) {
            return;
        }
        ResolvedVehicle v = this.getResolvedVehicle();
        WeaponMount mount = v == null ? null : v.weaponMountForSlot(seat.turretIndex());
        if (mount == null || mount.weapons().size() < 2) {
            return;
        }
        int current = this.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
        int next = (current + 1) % mount.weapons().size();
        WeaponDef oldWeapon = mount.weapons().get(current);
        WeaponDef newWeapon = mount.weapons().get(next);
        // `magazine index` groups weapons that share ONE magazine well. Switching inside a group must
        // empty the rack and start a reload with the new ammo type (instead of instantly using the other
        // weapon's already-loaded rounds). Different/absent indexes keep independent racks.
        boolean sharedMagazine = oldWeapon.magazineFed() && newWeapon.magazineFed()
                && oldWeapon.magazineIndex() >= 0
                && oldWeapon.magazineIndex() == newWeapon.magazineIndex();
        if (sharedMagazine) {
            long stateKey = turretStateKey(mount.slotIndex(), next);
            TurretState state = this.turretStates.get(stateKey);
            if (state == null || !state.weapon.equals(newWeapon)) {
                state = new TurretState(newWeapon);
                this.turretStates.put(stateKey, state);
            }
            state.magazine = 0;
            state.reloadTicks = newWeapon.reloadTimeTicks();
            state.burstLeft = 0;
        }
        CompoundTag tag = this.entityData.get(WEAPON_SELECTION).copy();
        tag.putInt(Integer.toString(mount.slotIndex()), next);
        this.entityData.set(WEAPON_SELECTION, tag);
    }

    // Server-only, each tick: advance + fire every equipped weapon station whose gunner holds the
    // trigger. A station is resolved by PackManager as chassis slot -> mount -> weapon (WeaponMount);
    // the deepest part that authored a `weapon` list drives the firing (rate/heat/ballistics, see
    // WeaponDef + docs/attachments). The gunner is the rider of the seat with the matching
    // `turret index` (SeatDef.turretIndex).
    private void updateWeapons() {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return;
        }
        // Reset the spin-up "actively firing" flag for every state; updateWeaponSlot sets it for the
        // selected gun. States nobody is firing (unselected weapons / unmanned slots) cool below.
        for (TurretState state : this.turretStates.values()) {
            state.firingThisTick = false;
        }
        // Ammo-rack magazines self-load silently: every such state ticks its reload even when another
        // weapon is selected or nobody is in the turret at all. They need no gunner/inventory.
        for (TurretState state : this.turretStates.values()) {
            if (state.weapon.ammoRack()) {
                this.updateReload(state, state.weapon, null);
            }
        }
        for (WeaponMount mount : v.weaponMounts()) {
            if (!mount.weapons().isEmpty()) {
                this.updateWeaponSlot(mount);
            }
        }
        for (TurretState state : this.turretStates.values()) {
            state.decaySpin();
        }
    }

    private void updateWeaponSlot(WeaponMount mount) {
        // A knocked-out gun (the mount or the weapon layer carries the damaged flag, see the armour
        // model) cannot fire: skip the station entirely, so a trigger held on it does nothing.
        if (this.isStationDamaged(mount)) {
            return;
        }
        int weaponIndex = this.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
        WeaponDef weapon = mount.weapons().get(weaponIndex);
        Entity gunner = null;
        for (Entity p : this.getPassengers()) {
            SeatDef seat = this.riderSeat(p);
            if (seat != null && seat.turretIndex() == mount.slotIndex()) {
                gunner = p;
                break;
            }
        }
        // Heat is a property of the GUN, not of its gunner, so the slot cools even while unmanned (a gun
        // left hot by a gunner who bailed is cold again by the time someone climbs back in). A part swap
        // replaces the gun, so its old heat/rack must not survive onto the new one.
        TurretState state = this.turretStates.get(turretStateKey(mount.slotIndex(), weaponIndex));
        if (state == null || !state.weapon.equals(weapon)) {
            state = new TurretState(weapon);
            this.turretStates.put(turretStateKey(mount.slotIndex(), weaponIndex), state);
        }
        if (state.shotCooldown > 0) {
            state.shotCooldown--;
        }

        // `cooldown` is the heat bled off PER TICK, and it bleeds on every tick - firing does not hold it
        // back. So a shot's net heat is (heat per shot - cooldown * ticks between shots); a gun whose
        // cooling outpaces its firing never reaches its `heat` cap at all. The overheat latch clears only
        // at heat 0, so the trigger cannot be tapped through it.
        boolean trigger = gunner instanceof Player && this.isFiring(gunner);
        // The RISING edge of the trigger (`pressed`) is recorded here but only CONSUMED once every readiness
        // gate below has passed. A press made while the gun cannot actually shoot - mid shot interval, cooling
        // out of an overheat, rack empty and reloading - is therefore spent and thrown away, and the trigger
        // must be released and pressed again for the next round. It is deliberately NOT latched, so a press
        // held through a reload never "catches up" with a shot the moment the rack fills.
        boolean pressed = trigger && !state.triggerHeld;
        state.triggerHeld = trigger;
        state.firingThisTick = trigger && !state.overheated;

        state.heat = Math.max(0, state.heat - weapon.coolingPerTick());
        if (state.heat <= 0) {
            state.overheated = false; // fully cooled: the gun is ready again
        }

        if (!(gunner instanceof Player gunnerPlayer)) {
            return; // slot empty: it cools above, but nothing can fire
        }
        // The magazine top-up runs ahead of every firing gate below, so it is never skipped by the heat
        // latch or the shot interval. Firing does not interact with it at all - see updateReload.
        // Ammo-rack guns were already serviced by the selection-independent pass in updateWeapons.
        if (!weapon.ammoRack()) {
            this.updateReload(state, weapon, gunnerPlayer);
        }

        // READINESS: "the weapon is ready to fire THIS tick". Heat and the shot interval are shared by every
        // fire mode; the ammo below is the last gate because spending it has side effects. A press made while
        // this is false is dropped rather than queued (see `pressed` above).
        boolean ready = !state.overheated && state.shotCooldown <= 0;
        boolean canPress = ready && (weapon.magazineFed() ? state.magazine > 0
                : gunnerPlayer.getAbilities().instabuild || weapon.ammoItem() != Items.AIR);

        // "rapid": a press commits the gun to a burst of `rapid number` rounds (see WeaponDef.rapid), so from
        // here on it fires while the BURST is alive rather than while the trigger is held. The burst starts
        // only on a press made while the gun is actually ready, so pressing during a reload cannot arm one. A
        // press during an already-running burst is ignored - re-tapping must not extend or restart it, which is
        // what keeps the burst length equal to what the pack asked for.
        if (weapon.rapid() && canPress && pressed && state.burstLeft <= 0) {
            state.burstLeft = weapon.rapidCount();
        }
        boolean burstActive = state.burstLeft > 0;
        if (burstActive) {
            state.firingThisTick = true; // a rapid burst keeps firing after the trigger is released
        }

        if (!ready) {
            return; // locked out by heat, or between rounds: nothing to fire, and no press to keep
        }
        if (weapon.rapid()) {
            if (!burstActive) {
                state.firingThisTick = false; // trigger held with no burst left: this firing session is over
                return; // no burst running: this trigger is already spent - wait for a fresh press
            }
        } else if (weapon.automatic()) {
            if (!trigger) {
                return; // the trigger is released
            }
        } else if (!pressed) {
            return; // single/semi: this trigger is already spent - wait for a fresh press
        }

        // Ammo: a magazine-fed gun spends one RACKED round in every mode - creative included, so the rack
        // behaves the same wherever it is tested (updateReload loads it from an infinite pool there).
        // A belt-fed gun (chain) is the free one in creative; in survival it feeds straight from the
        // backpack, one round per shot. Nothing to spend = the trigger is dry this tick.
        if (weapon.magazineFed()) {
            if (state.magazine <= 0) {
                state.burstLeft = 0; // dry rack: this trigger is spent, do not resume it after the reload
                state.firingThisTick = false; // passive stop: spin-up may cool now
                return;
            }
            state.magazine--;
        } else if (!gunnerPlayer.getAbilities().instabuild) {
            Item ammo = weapon.ammoItem();
            if (ammo == Items.AIR) {
                state.firingThisTick = false; // no valid round configured: passive stop
                return; // no valid round configured and not in creative
            }
            if (takeRounds(gunnerPlayer, ammo, 1) < 1) {
                state.burstLeft = 0; // belt empty: this trigger is spent, do not resume it after the reload
                state.firingThisTick = false; // passive stop: spin-up may cool now
                return;
            }
        }

        this.fireWeapon(mount, weapon, gunner);
        // Spend one round of the burst AFTER the shot that it paid for. The decrement is deliberately on the
        // success path and not at the top of the tick: the ammo and heat returns above end a burst that can
        // no longer shoot (rack empty, gun overheated), and spending the burst there would instead stall it
        // - the gun would sit "mid-burst" for as long as the rack stayed dry and then resume firing rounds
        // nobody asked for once the reload finished.
        if (burstActive) {
            state.burstLeft--;
        }
        state.heat += Math.max(1, weapon.heatPerShot());
        if (weapon.heat() > 0 && state.heat >= weapon.heat()) {
            state.heat = weapon.heat();
            state.overheated = true; // reached the cap: latch the overheat (cools from here next ticks)
        }
        if (weapon.spinUp()) {
            // Each shot spins the gun up by `rpm per shot`, capped at the weapon's `rpm`; the next
            // round's interval comes from that new rate.
            state.spinRpm = Math.min((float) weapon.rpm(), state.spinRpm + weapon.rpmPerShot());
            state.spinMaxed = state.spinRpm >= weapon.rpm();
            state.shotCooldown = weapon.intervalTicksAt(state.spinRpm);
        } else {
            state.shotCooldown = state.weapon.intervalTicks();
        }
    }

    // Auto-reload of a magazine-fed gun (the pack's `magazine size`). Ammo-rack guns are serviced for
    // every state/selection/unmanned by updateWeapons; other magazine types are serviced for the selected
    // gun here. The rack lives in TurretState, so like heat it survives a gunner bailing and climbing
    // back in - a fresh gun comes LOADED (TurretState's constructor).
    //
    // An `ammo rack` is self-loading: it needs no gunner and no inventory, and tops itself up silently.
    // A non-rack magazine draws from the gunner's inventory (an empty pack parks the cycle).
    private void updateReload(TurretState state, WeaponDef weapon, @Nullable Player gunner) {
        if (!weapon.magazineFed()) {
            return; // belt-fed: nothing to rack, the shot itself pulls from the backpack
        }
        state.magazine = Math.min(state.magazine, weapon.magazineSize()); // a part swap can shrink the rack
        if (state.magazine >= weapon.magazineSize()) {
            state.reloadTicks = weapon.reloadTimeTicks(); // full: park the cycle ready for the next load
            return;
        }
        boolean selfLoading = weapon.ammoRack();
        boolean creative = gunner != null && gunner.getAbilities().instabuild;
        Item ammo = weapon.ammoItem();
        if (!selfLoading && !creative
                && (gunner == null || ammo == Items.AIR
                        || !gunner.getInventory().hasAnyMatching(s -> s.is(ammo)))) {
            return; // nothing to load: hold the cycle instead of counting down a load that cannot happen
        }
        if (state.reloadTicks > 0) {
            state.reloadTicks--;
            return; // still loading the current round
        }
        int room = weapon.magazineSize() - state.magazine;
        int wanted = Math.min(weapon.reloadAmount(), room);
        if (selfLoading) {
            state.magazine += wanted; // internal rack: silent, no inventory consumed
        } else {
            state.magazine += creative ? wanted : takeRounds(gunner, ammo, wanted);
        }
        state.reloadTicks = weapon.reloadTimeTicks(); // cycle done: start the next one
    }

    // Pull up to `count` rounds out of the gunner's backpack and report how many were actually taken.
    // Uses the static ContainerHelper directly rather than Inventory's predicate/maxCount/Container
    // convenience: that one forwards its extra container straight into ContainerHelper, which dereferences
    // it without a null check, so the "no extra container" case has to be spelled out here instead.
    private static int takeRounds(Player gunner, Item ammo, int count) {
        if (count <= 0) {
            return 0;
        }
        return ContainerHelper.clearOrCountMatchingItems(gunner.getInventory(), s -> s.is(ammo), count, false);
    }

    // Latest client-synced aim for each gunner. `muzzle` is the TRUE barrel-tip spawn point (the chassis
    // mount bone pivot - the turret origin the muzzle data is authored against - plus the part's `muzzle`
    // rig), `target` is the point under the turret's ACTUAL aim the round is zeroed on, and `aim` is the
    // direction the gunner is REQUESTING (the centre-crosshair ray): the turret slews toward it at the
    // part's traverse speed and clamps to its arc/elevation limits (TurretTraverse). Keyed by UUID.
    private record GunnerAim(Vec3 muzzle, Vec3 target, Vec3 aim) {
    }
    private final Map<UUID, GunnerAim> gunnerAims = new HashMap<>();

    // Record the gunner's current muzzle spawn point, zeroed target and requested aim sent by the client.
    public void setGunnerAim(Entity gunner, Vec3 muzzle, Vec3 target, Vec3 aim) {
        if (muzzle != null && target != null) {
            this.gunnerAims.put(gunner.getUUID(), new GunnerAim(muzzle, target, aim));
        }
    }

    // Fire one round from `gunner`'s slot. Muzzle: when the turret part declares a `muzzle` rig (like
    // its `view` - a turret-local point transformed by the same pitch->yaw axial chain around the
    // turret origin), the round leaves that world point; otherwise fall back to the gunner seat point
    // + a nudge along the aim.
    //
    // The round follows the TURRET'S OWN AIM (`turretAimDir`), not the eye->target line: the client's
    // `target` is kept for the legacy/no-turret fallback and diagnostics, but re-aiming the muzzle at an
    // eye-cast point would bend the round away from the visible barrel by the eye/muzzle parallax. The
    // projected crosshair replays this exact ballistic shot (same muzzle, same turret aim, same inherited
    // platform velocity, gravity and range), so it marks the real impact instead of a separate zero line.
    private void fireWeapon(WeaponMount mount, WeaponDef weapon, Entity gunner) {
        SeatDef seat = this.riderSeat(gunner);
        if (seat == null) {
            return;
        }
        double spread = weapon.spread();
        Vec3 muzzle;
        Vec3 fire;
        // The finished round velocity (muzzle + the launcher's own motion). Filled by both aim branches below;
        // see the INERTIA note in the muzzle branch.
        Vec3 roundVel;
        // The deepest layer that authored a muzzle rig wins: a child weapon's `muzzle` is authored in the
        // mount frame (the same frame the camera uses), and legacy parts may still carry it themselves.
        int fireWeaponIndex = this.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
        WeaponEntry fireEntry = mount.entry(fireWeaponIndex);
        TurretView muzzleRig = fireEntry.muzzle();
        if (muzzleRig != null && muzzleRig.cameraOffset() != null) {
            // Muzzle data is authored in the TURRET's own frame (turret origin = the chassis mount bone
            // pivot). The client computes the true barrel tip from that origin every tick and sends it
            // (setGunnerAim); before the first packet arrives the gunner seat is used as a rough fallback.
            GunnerAim aim = this.gunnerAims.get(gunner.getUUID());
            // No aim packet yet: place the barrel at the turret's CURRENT (slewed) aim, falling back to
            // the gunner's look when the turret has no state for this slot yet.
            TurretAim ta = this.turretAims.get(seat.turretIndex());
            if (aim != null) {
                muzzle = aim.muzzle();
            } else {
                float yawRel = ta != null ? ta.yaw : Mth.wrapDegrees(gunner.getYRot() - this.getYRot());
                float pitchRel = ta != null ? ta.pitch : gunner.getXRot();
                Vec3 local = new Vec3(seat.x(), seat.y(), seat.z()).add(this.turretLocalPoint(muzzleRig, yawRel, pitchRel));
                Vec3 tilted = rotX(rotZ(local, -this.visualRoll), -this.visualPitch);
                muzzle = tilted.yRot(-this.getYRot() * (float) (Math.PI / 180.0))
                        .add(this.getX(), this.getY(), this.getZ());
            }
            // Fly along the TURRET'S OWN AIM - the same `turretAimDir(ta)` that drives the rendered barrel and
            // the gunner's reticle. There must be exactly one direction in play.
            //
            // ⚠️ Do NOT re-aim at the client's `aim.target()`. That point is cast from the gunner's EYE, while
            // the round leaves the MUZZLE, and the two are not the same point: taking `target - muzzle` bends
            // the round away from the barrel by the eye/muzzle parallax, so it visibly flies in a direction the
            // barrel does not point at - worse the closer the target is (about 5.7 deg at 8 blocks, 1.1 deg at
            // 64). The client's aim still zeroes the turret's traversal, which is what it is for.
            Vec3 centre = ta != null ? this.turretAimDir(ta) : gunner.getLookAngle();
            if (ta == null) {
                centre = this.zeroedFire(gunner, muzzle, centre, weapon);
            }
            fire = spread > 0.0 ? scatter(centre, spread, this.random) : centre;
            // INERTIA: the round inherits the launcher's own velocity, so a moving gun throws it ahead of the
            // barrel (and a retreating one throws it back) instead of the round always leaving at exactly the
            // muzzle velocity relative to the ground.
            //
            // `lastTickDisplacement` is this vehicle's metres-per-tick step, so *20 turns it into m/s - the same
            // unit `initial speed` is authored in. The velocities are summed and the total is used as-is, so the
            // round's speed over the ground really is muzzle + platform. Renormalising back to the muzzle speed
            // (which this used to do) made every round travel at exactly the speed the launcher could reach, so
            // driving forward could run into a shell still in the air and blow the shooter up.
            //
            // `fire` itself is kept as a UNIT direction: the projected reticle and the [gunfire] diagnostic
            // both read it as a direction. The reticle now also inherits the platform velocity and gravity
            // (see GunnerCrosshair.ballisticImpact), so it marks where this round will actually stop -
            // including the drop - instead of a straight line along the barrel.
            Vec3 muzzleVel = fire.scale(Math.max(0.0, weapon.initialSpeed()));
            Vec3 platformVel = this.lastTickDisplacement.scale(20.0);
            roundVel = platformVel.lengthSqr() > 1.0e-6 ? muzzleVel.add(platformVel) : muzzleVel;
        } else {
            // Legacy seat origin: aim straight along the (scattered) look, as before.
            Vec3 look = gunner.getLookAngle();
            if (spread > 0.0) {
                float yaw = gunner.getYRot() + (this.random.nextFloat() * 2.0f - 1.0f) * (float) spread;
                float pitch = gunner.getXRot() + (this.random.nextFloat() * 2.0f - 1.0f) * (float) spread;
                look = new Vec3(-Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch)),
                        -Math.sin(Math.toRadians(pitch)),
                        Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch)));
            }
            Vec3 local = new Vec3(seat.x(), seat.y() + 0.3, seat.z());
            Vec3 rotated = local.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
            muzzle = new Vec3(this.getX() + rotated.x, this.getY() + rotated.y, this.getZ() + rotated.z)
                    .add(look.scale(0.8));
            fire = look;
            // Same inertia as the muzzle-rig branch: this round inherits the launcher's own motion too.
            Vec3 muzzleVelLegacy = fire.scale(Math.max(0.0, weapon.initialSpeed()));
            Vec3 platformVelLegacy = this.lastTickDisplacement.scale(20.0);
            roundVel = platformVelLegacy.lengthSqr() > 1.0e-6 ? muzzleVelLegacy.add(platformVelLegacy)
                    : muzzleVelLegacy;
        }

        // Spawn with the COMPLETE velocity (muzzle + platform), not a direction plus speed: normalising inside
        // the spawn would throw the inherited part away again.
        LargeCaliberBulletEntity.shootVelocity(this.level(), gunner, muzzle, roundVel,
                (float) weapon.damage(),
                weapon.decayStart(), weapon.range(), weapon.lifeTicks(), weapon.explosion(),
                weapon.sound(), weapon.textureSpec(), weapon.smokeTrail());
        // A round has left the barrel: announce it. Placed after the spawn rather than at the top of the
        // method so a slot with no seat (the early return above) never counts a shot that did not happen -
        // the client plays one sound per count, and a phantom count would be an audible extra round.
        // TWO counters: the old vehicle-wide one (kept for compatibility) and a PER-STATION one, because a
        // vehicle can now have several turrets and each gun's audio must come from its own specs at its own
        // muzzle - a shared counter made the client play every aboard weapon on every shot.
        this.entityData.set(WEAPON_FIRED, this.entityData.get(WEAPON_FIRED) + 1L);
        int station = mount.slotIndex();
        CompoundTag fired = this.entityData.get(WEAPON_SELECTION).copy();
        fired.putLong("n" + station, fired.getLong("n" + station) + 1L);
        this.entityData.set(WEAPON_SELECTION, fired);
    }

    // Monotonic count of rounds fired by this vehicle's weapons. The client's weapon sound system remembers
    // the last value it saw and plays one shot's audio per unit of change; see WEAPON_FIRED.
    public long getWeaponFiredEvents() {
        return this.entityData.get(WEAPON_FIRED);
    }

    // Rounds fired by ONE station (its chassis-slot `index`), monotonic. The client diffs this per station
    // so each turret's shot is played with that turret's weapon sound and from that turret's muzzle.
    public long getStationFiredEvents(int stationIndex) {
        return this.entityData.get(WEAPON_SELECTION).getLong("n" + stationIndex);
    }

    // Fallback zeroing that converges the round (spawned at `muzzle`) onto the gunner's FIXED centre-
    // crosshair ray through the SEAT eye: aim at the nearest hittable surface (block or entity, same
    // rules as the projectile, excluding the firing vehicle) along the eye->`look` ray, or the far point
    // of the range cap when the ray meets nothing. Used only until the client's actual-eye aim arrives.
    private Vec3 zeroedFire(Entity gunner, Vec3 muzzle, Vec3 look, WeaponDef weapon) {
        double maxDist = weapon.range() > 0.0 ? weapon.range() : 256.0;
        Vec3 eye = gunner.getEyePosition();
        Vec3 far = eye.add(look.scale(maxDist));
        BlockHitResult blockHit = this.level().clip(new ClipContext(eye, far,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, gunner));
        Vec3 target = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : far;
        double bestDistSq = target.distanceToSqr(eye);
        AABB box = new AABB(eye, eye).inflate(0.1).expandTowards(look.scale(maxDist)).inflate(1.0);
        for (Entity e : this.level().getEntities(gunner, box,
                e -> e.canBeHitByProjectile() && !gunner.isPassengerOfSameVehicle(e))) {
            // Vehicles with authored OBBs are aimed at their hull, not their vanilla box (the same
            // surface the rounds actually hit - see LargeCaliberBulletEntity.sweptHit).
            Optional<Vec3> entry;
            if (e instanceof VehicleWheelEntity vehicle && vehicle.hasObbs()) {
                Vec3 hit = vehicle.obbRayClip(eye, far);
                entry = hit == null ? Optional.empty() : Optional.of(hit);
            } else {
                entry = e.getBoundingBox().inflate(0.3).clip(eye, far);
            }
            if (entry.isPresent()) {
                double d = entry.get().distanceToSqr(eye);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    target = entry.get();
                }
            }
        }
        Vec3 dir = target.subtract(muzzle);
        return dir.lengthSqr() < 1.0e-8 ? look : dir.normalize();
    }

    // Jitter `dir` inside a cone of the given half-angle (uniform per axis) - the weapon's per-shot
    // scatter, applied around the zeroed centre aim so the spread stays centred on where the round aims.
    private static Vec3 scatter(Vec3 dir, double spreadDeg, RandomSource random) {
        Vec3 n = dir.normalize();
        Vec3 right = n.cross(Math.abs(n.y) < 0.99 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0));
        right = right.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
        Vec3 up = right.cross(n).normalize();
        double rx = Math.tan(Math.toRadians((random.nextFloat() * 2.0 - 1.0) * spreadDeg));
        double ry = Math.tan(Math.toRadians((random.nextFloat() * 2.0 - 1.0) * spreadDeg));
        return n.add(right.scale(rx)).add(up.scale(ry)).normalize();
    }

    // Muzzle/camera sign constants - keep in sync with the client SeatCameraAnchor (signs were tuned
    // so the turret tracks the gunner; flip if a direction reverses in-game).
    private static final float MUZZLE_YAW_SIGN = -1.0f;
    private static final float MUZZLE_PITCH_SIGN = 1.0f;

    // A turret-local point (TurretView rig) transformed by the turret aim exactly like the client's
    // camera view: camera -> pitch -> yaw about the rig's pivots (turret origin). Returns a displacement
    // relative to the turret origin in vehicle-local orientation (before the vehicle yaw is applied).
    private Vec3 turretLocalPoint(TurretView rig, float yawDeg, float pitchDeg) {
        if (rig.axialRotation() && rig.axialYaw() != null && rig.axialPitch() != null) {
            Vec3 camRel = rig.cameraOffset().subtract(rig.axialPitch());
            Vec3 atPitch = rotX(camRel, MUZZLE_PITCH_SIGN * pitchDeg);
            Vec3 pitchRel = rig.axialPitch().subtract(rig.axialYaw());
            return rig.axialYaw().add(rotY(pitchRel.add(atPitch), MUZZLE_YAW_SIGN * yawDeg));
        }
        return rotY(rig.cameraOffset(), MUZZLE_YAW_SIGN * yawDeg);
    }

    private static Vec3 rotY(Vec3 v, float deg) {
        return v.yRot((float) Math.toRadians(deg));
    }

    private static Vec3 rotX(Vec3 v, float deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }

    private static Vec3 rotZ(Vec3 v, float deg) {
        double r = Math.toRadians(deg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
    }

    // The turret's current aim as a world direction (server side, mirrors the client's
    // SeatCameraAnchor.turretAimDirection): chassis yaw plus turret yaw/pitch, transformed through the
    // chassis's visual pitch/roll. The tilt matters: the turret lives on the hull, so a barrel that is
    // level in chassis space points up/down a slope in world space.
    private Vec3 turretAimDir(TurretAim ta) {
        double y = Math.toRadians(ta.yaw);
        double p = Math.toRadians(ta.pitch);
        Vec3 local = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        return chassisLocalToWorldDir(local);
    }

    // Vehicle-local (untilted) direction -> world, using the chassis's rendered pitch/roll and yaw.
    private Vec3 chassisLocalToWorldDir(Vec3 local) {
        Vec3 tilted = rotX(rotZ(local, -this.visualRoll), -this.visualPitch);
        return tilted.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
    }

    // World direction -> vehicle-local (untilted); the inverse of chassisLocalToWorldDir.
    private Vec3 worldToChassisLocalDir(Vec3 world) {
        Vec3 untilted = world.yRot(this.getYRot() * (float) (Math.PI / 180.0));
        untilted = rotX(untilted, this.visualPitch);
        return rotZ(untilted, this.visualRoll);
    }

    // The turret's own aim, slewed tick by tick (server side). `yaw` is in degrees relative to the chassis
    // - the same space as the synced TURRET_YAW - and `pitch` is MC's xRot (positive = below the horizon),
    // matching BARREL_PITCH. A part's TurretTraverse caps how fast each axis moves and how far it may go.
    private static final class TurretAim {
        float yaw;
        float pitch;
        // Stabilizer bookkeeping: the hull yaw of the previous tick. A stabilised sight normally cancels the
        // hull's rotation from the relative turret yaw; when the hull is rotating in the SAME direction the
        // turret still needs to traverse (the world target error has the same sign), the cancellation is
        // skipped so the hull's rotation helps the traverse instead of only holding the current aim.
        float lastVehicleYaw;
        boolean hasVehicleYaw;
        // Stabilizer pitch bookkeeping: like yaw, a stabilised sight holds its WORLD pitch while the hull
        // pitches on a slope or under braking. `state.pitch` is chassis-local, so cancel the hull's pitch
        // delta instantly instead of letting the gun trail at `pitchspeed`.
        float lastVehiclePitch;
        boolean hasVehiclePitch;
    }
    private final Map<Integer, TurretAim> turretAims = new HashMap<>();
    // The slot whose state drives the synced turret visual (the manned one, or the last one manned): kept
    // so a turret whose gunner stepped out still traverses back to neutral at its own speed instead of
    // snapping. -1 = no turret has been manned on this vehicle yet.
    private int lastTurretSlot = -1;

    // The vehicle's world displacement over its last physics tick, in metres (see runPhysicsAndMove). Used to
    // give a fired round the launcher's velocity: a gun moving at speed throws its round FORWARD of the barrel,
    // the way it does in reality.
    private Vec3 lastTickDisplacement = Vec3.ZERO;


    // --- Armour / part damage (see ArmorMath) -----------------------------------------------------
    // Per-part structural state, keyed by the part key in the parts map (a chassis slot name). Created
    // lazily from the part's `health` the first time the part is hit; `damaged` means the part already
    // went to zero once and now runs on 50% HP, 0 AV and NO functions - a second zero DESTROYS it, and
    // a destroyed part takes everything mounted under it with it.
    private final Map<String, PartDamage> partDamage = new HashMap<>();
    // Guard against a blast re-entering hurt() for the hull (see hurt / applyBlast).
    private boolean applyingBlast;

    private record PartDamage(float hp, boolean damaged) {
    }

    // --- Drive integrity (wheels lose grip/steering, tracks lose their side) ------------------------
    // Derived from the knocked-out ARMOUR UNITS every tick (see updateDriveIntegrity), so a vehicle that has
    // lost tires still drives - badly. 1.0 = everything intact.
    //   gripMultiplier    = 1 - lostWheels / totalWheels * 0.75      (all tires gone -> 25% grip)
    //   steerMultiplier   = 1 - lostSteering / totalSteering * 0.75  (all steering tires gone -> 25%)
    //   trackLeftFactor   = 1 - lostLeftTreads / totalLeftTreads     (0 = that side cannot drive at all)
    //   trackRightFactor  = same for the right side
    private double gripMultiplier = 1.0;
    private double steerMultiplier = 1.0;
    private double trackLeftFactor = 1.0;
    private double trackRightFactor = 1.0;

    // The grip the tires can actually put down: the authored `maximum lateral g` scaled by how many of them
    // are still turning. Everything that asks "can the contact patch hold this?" goes through here.
    private double gripLimit() {
        return this.maxLateralG * this.gripMultiplier;
    }

    // Fraction of the drive thrust that still reaches the ground. A tracked chassis splits it between
    // its two sides (a side with no treads makes none); a wheeled chassis loses the same share of its
    // acceleration as it loses of its grip - a car with two of four tires shot out cannot put the power
    // down either.
    private double driveThrustFactor() {
        return this.trackPhysics
                ? Math.max(0.0, (this.trackLeftFactor + this.trackRightFactor) * 0.5)
                : this.gripMultiplier;
    }

    // Recompute the four factors above from the armour units. Cheap (a handful of boxes), runs on both sides
    // each tick before the physics so the driver's client predicts exactly what the server simulates.
    private void updateDriveIntegrity() {
        int totalWheels = 0, lostWheels = 0, totalSteer = 0, lostSteer = 0;
        int totalLeft = 0, lostLeft = 0, totalRight = 0, lostRight = 0;
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v != null) {
            for (ResolvedObb obb : v.obbs()) {
                ObbUnit unit = obb.unit();
                if (unit == null) {
                    continue;
                }
                boolean down = this.isUnitDown(unit);
                if (unit.countsForGrip()) {
                    totalWheels++;
                    if (down) {
                        lostWheels++;
                    }
                }
                if (unit.countsForSteering()) {
                    totalSteer++;
                    if (down) {
                        lostSteer++;
                    }
                }
                if (unit.countsForTrackDrive()) {
                    if (unit.left()) {
                        totalLeft++;
                        if (down) {
                            lostLeft++;
                        }
                    } else {
                        totalRight++;
                        if (down) {
                            lostRight++;
                        }
                    }
                }
            }
        }
        this.gripMultiplier = totalWheels == 0 ? 1.0 : 1.0 - (lostWheels / (double) totalWheels) * 0.75;
        this.steerMultiplier = totalSteer == 0 ? 1.0 : 1.0 - (lostSteer / (double) totalSteer) * 0.75;
        this.trackLeftFactor = totalLeft == 0 ? 1.0 : 1.0 - lostLeft / (double) totalLeft;
        this.trackRightFactor = totalRight == 0 ? 1.0 : 1.0 - lostRight / (double) totalRight;
    }
    private static float partMaxHp(PartAppearance part) {
        return (float) Math.max(1.0, part.health());
    }

    // The part's structural state, created at full HP on first use.
    private PartDamage partDamageState(String key, PartAppearance part) {
        return this.partDamage.computeIfAbsent(key, k -> new PartDamage(partMaxHp(part), false));
    }

    // True when this part is fully knocked out. For a part made of ARMOUR UNITS (a wheel set, a track) that
    // means EVERY unit is down - a tank with two of four road wheels dead still "has" its wheels. The server
    // keeps the structural state locally; every other side reads the synced per-part unit states, so the
    // renderer can darken exactly the parts that are gone.
    public boolean isPartDamaged(@Nullable String key) {
        if (key == null) {
            return false;
        }
        List<ObbUnit> units = this.unitsOf(key);
        if (!units.isEmpty()) {
            for (ObbUnit unit : units) {
                if (!this.isUnitDown(unit)) {
                    return false;
                }
            }
            return true;
        }
        PartDamage state = this.partDamage.get(key);
        if (state != null) {
            return state.damaged();
        }
        return this.entityData.get(WEAPON_SELECTION).getCompound("dmg").getString(key).contains("1");
    }

    // The armour units of one part (empty when it is a plain single-pool part).
    private List<ObbUnit> unitsOf(String key) {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return List.of();
        }
        List<ObbUnit> out = new ArrayList<>();
        for (ResolvedObb obb : v.obbs()) {
            ObbUnit unit = obb.unit();
            if (unit != null && key.equals(obb.partKey())) {
                out.add(unit);
            }
        }
        return out;
    }

    // Is this single unit (a tire, a tread segment) knocked out? Server: the local structural state. Client:
    // the synced per-part string of unit states, whose character index is the unit's `#n` suffix.
    public boolean isUnitDown(@Nullable ObbUnit unit) {
        if (unit == null) {
            return false;
        }
        PartDamage local = this.partDamage.get(unit.key());
        if (local != null) {
            return local.damaged();
        }
        String states = this.entityData.get(WEAPON_SELECTION).getCompound("dmg")
                .getString(partKeyOfUnit(unit.key()));
        int index = unitIndexOf(unit.key());
        return index >= 0 && index < states.length() && states.charAt(index) == '1';
    }

    private static String partKeyOfUnit(String unitKey) {
        int hash = unitKey.lastIndexOf('#');
        return hash < 0 ? unitKey : unitKey.substring(0, hash);
    }

    private static int unitIndexOf(String unitKey) {
        int hash = unitKey.lastIndexOf('#');
        if (hash < 0 || hash + 1 >= unitKey.length()) {
            return -1;
        }
        try {
            return Integer.parseInt(unitKey.substring(hash + 1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // Is the ARMOUR UNIT nearest to this chassis bone knocked out? Wheels are drawn PER BONE, so the render
    // layer passes the bone's vehicle-local pivot and this answers "does the tire at this position still
    // exist". Matching by POSITION rather than by bone name makes it work for both shapes of unit data:
    //   - a tire per bone (one box anchored on each wheel bone) matches its own bone exactly;
    //   - a tracked chassis, whose segment boxes are spread along a side, gives every road wheel the
    //     segment it sits in, so one segment dying darkens that piece of track instead of the whole side.
    public boolean isUnitAtDown(@Nullable String partKey, Vec3 boneLocal) {
        if (partKey == null || boneLocal == null) {
            return false;
        }
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return false;
        }
        ObbUnit nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (ResolvedObb obb : v.obbs()) {
            ObbUnit unit = obb.unit();
            if (unit == null || !partKey.equals(obb.partKey())) {
                continue;
            }
            double d = obb.center().distanceToSqr(boneLocal);
            if (d < nearestDist) {
                nearestDist = d;
                nearest = unit;
            }
        }
        return nearest != null && this.isUnitDown(nearest);
    }

    // How many of a part's units are down (server: local state; client: the synced string).
    public int lostUnitCount(String key) {
        List<ObbUnit> units = this.unitsOf(key);
        if (units.isEmpty()) {
            return this.isPartDamaged(key) ? 1 : 0;
        }
        int lost = 0;
        for (ObbUnit unit : units) {
            if (this.isUnitDown(unit)) {
                lost++;
            }
        }
        return lost;
    }

    // Current HP of a part, for callers that want to show progress (0 when it has broken off).
    public float partHealth(@Nullable String key) {
        PartDamage state = key == null ? null : this.partDamage.get(key);
        if (state != null) {
            return state.hp();
        }
        PartAppearance part = key == null ? null : this.getEquippedParts().get(key);
        return part == null ? 0.0f : partMaxHp(part);
    }

    // --- Vehicle GUI: per-part cargo, repair, and the panel the screen draws -------------------------
    // The chassis is addressable as a "part" by the vehicle GUI - it owns a cargo hold (`storage` on the
    // chassis) and the hull's own HP. The key is deliberately not a valid attachment tag, so it can never
    // collide with a real part slot.
    public static final String CHASSIS_KEY = "$chassis";

    private static final int REPAIR_COOLDOWN_TICKS = 20 * 60; // 60 s, PER PART (see partRepairReadyAt)
    private static final float REPAIR_FRACTION = 0.2f;        // +20% of max HP per repair
    private static final float REPAIR_THRESHOLD = 0.5f;       // a worn part is repairable below 50% HP

    // part key -> absolute game time from which THAT part may be repaired again. Absolute rather than a
    // countdown, so the screen can interpolate the remaining seconds smoothly from the value the server sent.
    // Cooldowns are PER PART: fixing the engine never locks the turret.
    private final Map<String, Long> partRepairReadyAt = new HashMap<>();

    // part key -> cargo hold (see PartStorage). Holds are created lazily: a hold's SIZE comes from the pack
    // data, which may not be resolved yet right after a load, so saved contents wait in
    // `pendingStorageTag` until the hold is first touched.
    private final Map<String, PartStorage> partStorages = new HashMap<>();
    @Nullable
    private CompoundTag pendingStorageTag;

    // The `storage` value of one part ("" = none), read from the resolved pack data.
    public String storageKind(@Nullable String key) {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null || key == null) {
            return "";
        }
        if (CHASSIS_KEY.equals(key)) {
            return v.base().storage();
        }
        PartAppearance part = v.equippedParts().get(key);
        return part == null ? "" : part.storage();
    }

    // Slot count of one part's cargo hold (0 = it has none).
    public int storageSlots(@Nullable String key) {
        return PackManager.storageSlots(this.storageKind(key));
    }

    // Server-only: the cargo hold of one part (or of the chassis), created on first use.
    @Nullable
    public PartStorage storage(@Nullable String key) {
        if (key == null) {
            return null;
        }
        int slots = this.storageSlots(key);
        if (slots <= 0) {
            return null;
        }
        PartStorage existing = this.partStorages.get(key);
        if (existing != null && (existing.getContainerSize() == slots || !existing.isEmpty())) {
            // A hold that already carries something is never thrown away just because a pack edited the
            // part's `storage` size - the player's items win over the new number.
            return existing;
        }
        PartStorage created = new PartStorage(this, key, slots);
        if (this.pendingStorageTag != null && this.pendingStorageTag.contains(key, Tag.TAG_COMPOUND)) {
            created.load(this.pendingStorageTag.getCompound(key), this.registryAccess());
        }
        this.partStorages.put(key, created);
        return created;
    }

    // How many slots of one hold are occupied (the GUI shows it, so an empty hold is not a surprise).
    private int storageUsed(@Nullable String key) {
        PartStorage hold = this.storage(key);
        if (hold == null) {
            return 0;
        }
        int used = 0;
        for (int i = 0; i < hold.getContainerSize(); i++) {
            if (!hold.getItem(i).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    // Open one cargo hold of this vehicle as the matching VANILLA container: mini (9) uses the dispenser
    // screen, medium (27) the chest, large (54) the large chest. The hold itself lives on this entity, so
    // the vanilla menu only borrows it (see PartStorage.stillValid).
    public void openPartStorage(ServerPlayer player, @Nullable String key) {
        PartStorage hold = this.storage(key);
        if (hold == null) {
            return;
        }
        Component title = Component.translatableWithFallback(this.storageTitleKey(key), this.storageTitleFallback(key));
        int slots = hold.getContainerSize();
        if (slots <= 9) {
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DispenserMenu(id, inv, hold), title));
        } else if (slots <= 27) {
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, hold), title));
        } else {
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.sixRows(id, inv, hold), title));
        }
    }

    private String storageTitleKey(@Nullable String key) {
        if (CHASSIS_KEY.equals(key)) {
            ResolvedVehicle v = this.getResolvedVehicle();
            return "haloomnimotive.base." + (v == null ? "" : v.base().id());
        }
        return "haloomnimotive.tag." + key;
    }

    private String storageTitleFallback(@Nullable String key) {
        if (CHASSIS_KEY.equals(key)) {
            ResolvedVehicle v = this.getResolvedVehicle();
            return v == null ? CHASSIS_KEY : v.base().id();
        }
        return key == null ? "" : key;
    }

    // Open the vehicle GUI (see VehicleMenu / VehicleScreen) and push the first panel to it. The entity id
    // has to be written into the open-screen buffer: VehicleMenu's client-side factory reads it back.
    public void openVehicleMenu(ServerPlayer player) {
        SimpleMenuProvider provider = new SimpleMenuProvider(
                (id, inv, p) -> new VehicleMenu(id, inv, this.getId()),
                Component.translatable("haloomnimotive.vehicle.title"));
        player.openMenu(provider, buffer -> buffer.writeVarInt(this.getId()));
        this.ensureFaultCode(player);
        this.sendVehicleInfo(player);
    }

    public void sendVehicleInfo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, this.buildVehicleInfo());
    }

    // A panel refresh (on open and every two seconds): re-send the panel, and arm the fault-repair code if
    // something is broken and no code is running. This is what makes the arrows show up by default - without
    // a click - and what re-arms them for the NEXT fault after one is fixed.
    public void requestPanel(ServerPlayer player) {
        this.ensureFaultCode(player);
        this.sendVehicleInfo(player);
    }

    // Absolute game time from which `key` may be repaired again (0 = ready now).
    public long partRepairReadyAt(@Nullable String key) {
        return key == null ? 0L : this.partRepairReadyAt.getOrDefault(key, 0L);
    }

    public boolean partRepairReady(@Nullable String key) {
        return key != null && this.level().getGameTime() >= this.partRepairReadyAt(key);
    }

    private void startPartRepairCooldown(String key) {
        this.partRepairReadyAt.put(key, this.level().getGameTime() + REPAIR_COOLDOWN_TICKS);
    }

    // Whether this part is in a repairable state right now, IGNORING its cooldown: a knocked-out part and a
    // part with a downed armour unit are repairable whatever their HP says, while a plain part has to be
    // under 50% of its maximum.
    public boolean canRepair(@Nullable String key) {
        if (key == null || this.getResolvedVehicle() == null) {
            return false;
        }
        if (CHASSIS_KEY.equals(key)) {
            return this.health < this.maxHealth * REPAIR_THRESHOLD;
        }
        PartAppearance part = this.getEquippedParts().get(key);
        if (part == null) {
            return false;
        }
        List<ObbUnit> units = this.unitsOf(key);
        if (!units.isEmpty()) {
            // Armour units (tires / treads) have no shared HP pool: the part is repairable as soon as ONE of
            // them is down, and the repair puts them all back at once.
            for (ObbUnit unit : units) {
                if (this.isUnitDown(unit)) {
                    return true;
                }
            }
            return false;
        }
        PartDamage state = this.partDamage.get(key);
        return state != null && (state.damaged() || state.hp() < partMaxHp(part) * REPAIR_THRESHOLD);
    }

    // Server-only: one repair, on one part.
    //   - a part made of ARMOUR UNITS (tires / tread segments) has no shared HP pool, so a repair puts every
    //     knocked-out unit of that part back in service at once;
    //   - a KNOCKED-OUT part comes back to service at 20% HP (the 50% threshold does NOT apply to it - it is
    //     already dead steel);
    //   - a merely WORN part (below 50% HP) gains 20% of its max HP, capped;
    //   - the chassis hull follows the worn rule on the vehicle's own HP, paying off the PERMANENT damage
    //     before the banked collision damage (see repairChassis, which is what keeps the auto-heal alive).
    // A successful repair starts THAT PART's 60 s cooldown only. Returns true only on success.
    public boolean tryRepair(@Nullable String key) {
        if (this.level().isClientSide || key == null || !this.partRepairReady(key) || !this.canRepair(key)) {
            return false;
        }
        boolean repaired;
        if (CHASSIS_KEY.equals(key)) {
            this.repairChassis(this.maxHealth * REPAIR_FRACTION);
            repaired = true;
        } else {
            PartAppearance part = this.getEquippedParts().get(key);
            if (part == null) {
                return false;
            }
            List<ObbUnit> units = this.unitsOf(key);
            if (!units.isEmpty()) {
                repaired = false;
                for (ObbUnit unit : units) {
                    if (this.partDamage.remove(unit.key()) != null) {
                        repaired = true;
                    }
                }
            } else {
                PartDamage state = this.partDamageState(key, part);
                float max = partMaxHp(part);
                if (state.damaged()) {
                    this.partDamage.put(key, new PartDamage(Math.max(1.0f, max * REPAIR_FRACTION), false));
                    repaired = true;
                } else if (state.hp() < max * REPAIR_THRESHOLD) {
                    this.partDamage.put(key, new PartDamage(Math.min(max, state.hp() + max * REPAIR_FRACTION), false));
                    repaired = true;
                } else {
                    repaired = false;
                }
            }
        }
        if (!repaired) {
            return false;
        }
        this.startPartRepairCooldown(key);
        return true;
    }

    // --- Repair direction code ("stratagem") ---------------------------------------------------------
    // A repair is not a button press any more: clicking a repairable part starts a direction code of ONE
    // group (5..7 arrows) - the same code clears one malfunction from the vehicle GUI. A single wrong arrow
    // reshuffles it and sends the player back to the start. All of it is server-authoritative: the client only
    // reports each key press, so a modified client cannot skip the code and repair for free.
    private static final int REPAIR_CODE_GROUPS = 1;
    private static final int REPAIR_CODE_MIN = 5;
    private static final int REPAIR_CODE_MAX = 7;
    private static final String[] REPAIR_CODE_DIRECTIONS = {"up", "down", "left", "right"};

    @Nullable
    private String repairCodeKey;      // part being repaired; null = no code running
    @Nullable
    private UUID repairCodePlayer;     // who started it - only that player's input counts
    private List<List<String>> repairCodeGroups = List.of();
    private int repairCodeGroup;
    private int repairCodeStep;
    // Goes up on every roll / reshuffle, so the screen can tell "you made progress" from "you got one wrong,
    // everything was reshuffled, start over".
    private int repairCodeNonce;

    @Nullable
    public String repairCodeKey() {
        return this.repairCodeKey;
    }

    // Server-only: start (or restart) the code for one part.
    public void startRepairCode(ServerPlayer player, @Nullable String key) {
        if (this.level().isClientSide || key == null) {
            return;
        }
        if (FAULT_KEY.equals(key)) {
            // A fault code has no cooldown at all; it is only refused when nothing is broken (or one is
            // already running, which would throw away the player's progress).
            if (this.faultMask != 0 && !this.isWrecked() && this.repairCodeKey == null) {
                this.beginFaultCode(player);
            }
            this.sendVehicleInfo(player);
            return;
        }
        if (this.isWrecked() || !this.canRepair(key) || !this.partRepairReady(key)) {
            this.sendVehicleInfo(player);
            return;
        }
        this.repairCodeKey = key;
        this.repairCodePlayer = player.getUUID();
        this.repairCodeGroup = 0;
        this.repairCodeStep = 0;
        this.repairCodeNonce++;
        this.rollRepairCode();
        this.sendVehicleInfo(player);
    }

    // Server-only: one direction key. Wrong = reshuffle and start over; right = advance, and completing the
    // (single) group is what actually repairs the part (and starts ITS cooldown).
    public void stepRepairCode(ServerPlayer player, String direction) {
        if (this.level().isClientSide) {
            return;
        }
        if (this.repairCodeKey == null || this.repairCodePlayer == null
                || !this.repairCodePlayer.equals(player.getUUID())) {
            this.sendVehicleInfo(player);
            return;
        }
        String key = this.repairCodeKey;
        List<String> group = this.repairCodeGroup < this.repairCodeGroups.size()
                ? this.repairCodeGroups.get(this.repairCodeGroup) : List.of();
        boolean wrong = this.repairCodeStep >= group.size()
                || !group.get(this.repairCodeStep).equals(direction);
        if (wrong) {
            this.repairCodeGroup = 0;
            this.repairCodeStep = 0;
            this.repairCodeNonce++;
            this.rollRepairCode();
            this.sendVehicleInfo(player);
            return;
        }
        this.repairCodeStep++;
        if (this.repairCodeStep >= group.size()) {
            this.repairCodeGroup++;
            this.repairCodeStep = 0;
            if (this.repairCodeGroup >= this.repairCodeGroups.size()) {
                // Code complete: THIS is the repair.
                if (FAULT_KEY.equals(key)) {
                    this.completeFaultCode(player);
                } else {
                    this.tryRepair(key);
                    this.clearRepairCode();
                }
                this.sendVehicleInfo(player);
                return;
            }
        }
        this.sendVehicleInfo(player);
    }

    // Drop the running code (the GUI closed, the vehicle died, ...).
    public void cancelRepairCode() {
        if (this.repairCodeKey != null) {
            this.clearRepairCode();
        }
    }

    private void clearRepairCode() {
        this.repairCodeKey = null;
        this.repairCodePlayer = null;
        this.repairCodeGroups = List.of();
        this.repairCodeGroup = 0;
        this.repairCodeStep = 0;
    }

    private void rollRepairCode() {
        List<List<String>> groups = new ArrayList<>(REPAIR_CODE_GROUPS);
        for (int g = 0; g < REPAIR_CODE_GROUPS; g++) {
            int length = REPAIR_CODE_MIN + this.random.nextInt(REPAIR_CODE_MAX - REPAIR_CODE_MIN + 1);
            List<String> arrows = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                arrows.add(REPAIR_CODE_DIRECTIONS[this.random.nextInt(REPAIR_CODE_DIRECTIONS.length)]);
            }
            groups.add(List.copyOf(arrows));
        }
        this.repairCodeGroups = List.copyOf(groups);
    }

    // --- Random malfunctions ("faults") --------------------------------------------------------------
    // A hard enough hit on the CORE can break something. The threshold is `reliability` x the health the hull
    // had BEFORE that hit (not its maximum), so a more reliable vehicle needs a bigger hit and a hull that is
    // already half gone breaks twice as easily. The failure is drawn at random from the ones that are not
    // already present, and all four can be present at once. They never wear off on their own: only the vehicle
    // GUI's direction code repairs them, ONE per completed code, in the order below (fire first) - and that
    // code has no cooldown, unlike a part's.
    public enum Malfunction {
        // Burning: the crew takes 1 HP/s, the hull 1% of its maximum per second, and NOTHING puts it out
        // (see updateFaults / clearFire).
        FIRE("fire"),
        // Gasoline / diesel only: the tank drains fast and the next hit sets the vehicle alight. An electric
        // drivetrain has no fuel line, so it catches fire instead (see rollFault).
        FUEL_LEAK("fuel_leak"),
        // The traverse drive is dead: no turret can be aimed, and an ELECTRIC vehicle cannot move either.
        ELECTRONICS("electronics"),
        // No thrust at all: the vehicle can only coast (and brake).
        DRIVETRAIN("drivetrain");

        private final String id;

        Malfunction(String id) {
            this.id = id;
        }

        // Localization suffix and payload/GUI id: haloomnimotive.fault.<id>. The HUD and the repair page show
        // this as TEXT only (no icons).
        public String id() {
            return this.id;
        }

        public int bit() {
            return 1 << this.ordinal();
        }
    }

    // The mask rides in WEAPON_SELECTION (no new SynchedEntityData accessor may be defined) - one bit per
    // Malfunction.ordinal(), so both sides agree on the bits without a per-fault key.
    private static final String MALFUNCTION_KEY = "malf";
    // Repair-code key that means "repair one FAULT" instead of a part. Not a slot tag, so nothing in the parts
    // map can ever collide with it.
    public static final String FAULT_KEY = "$fault";
    private static final float FIRE_HULL_DAMAGE = 0.01f; // fraction of max HP lost per second
    private static final float FIRE_CREW_DAMAGE = 1.0f;  // HP per second, each rider
    private static final double LEAK_FRACTION = 0.01;    // fraction of the tank lost per second
    // Fire ticks re-applied every tick. Deliberately NOT a multiple of 20: the vanilla fire tick only applies
    // its own `onFire` damage when `remainingFireTicks % 20 == 0`, so holding the value at 101 shows the
    // flames without double-burning the hull on top of FIRE_HULL_DAMAGE.
    private static final int FIRE_TICKS_KEEP = 101;

    private int faultMask;
    private int faultBurnTicks;
    private int faultLeakTicks;

    // Server: the field. Client: the synced copy (absent = no faults).
    public int malfunctionMask() {
        if (this.level() != null && !this.level().isClientSide) {
            return this.faultMask;
        }
        return this.entityData.get(WEAPON_SELECTION).getInt(MALFUNCTION_KEY);
    }

    public boolean hasFault(Malfunction fault) {
        return fault != null && (this.malfunctionMask() & fault.bit()) != 0;
    }

    private static int allFaultBits() {
        int bits = 0;
        for (Malfunction fault : Malfunction.values()) {
            bits |= fault.bit();
        }
        return bits;
    }

    // The fault the next completed repair code fixes: the first one present, in declaration order.
    @Nullable
    public Malfunction highestFault() {
        for (Malfunction fault : Malfunction.values()) {
            if (this.hasFault(fault)) {
                return fault;
            }
        }
        return null;
    }

    // Server-only: add one failure (no-op when it is already there).
    public void addFault(Malfunction fault) {
        if (this.level().isClientSide || fault == null || this.hasFault(fault)) {
            return;
        }
        this.faultMask |= fault.bit();
        if (fault == Malfunction.FIRE) {
            this.setRemainingFireTicks(FIRE_TICKS_KEEP);
        }
        HaloOmniMotive.LOGGER.info("Vehicle '{}' ({}): malfunction '{}'",
                this.getId(), this.entityData.get(VEHICLE), fault.id());
    }

    private void clearFault(@Nullable Malfunction fault) {
        if (fault == null || (this.faultMask & fault.bit()) == 0) {
            return;
        }
        this.faultMask &= ~fault.bit();
        if (fault == Malfunction.FIRE) {
            this.faultBurnTicks = 0;
            this.setRemainingFireTicks(0);
        }
        if (fault == Malfunction.FUEL_LEAK) {
            this.faultLeakTicks = 0;
        }
        HaloOmniMotive.LOGGER.info("Vehicle '{}' ({}): malfunction '{}' repaired",
                this.getId(), this.entityData.get(VEHICLE), fault.id());
    }

    private void clearFaults() {
        this.faultMask = 0;
        this.faultBurnTicks = 0;
        this.faultLeakTicks = 0;
        this.setRemainingFireTicks(0);
    }

    // A burning hull cannot be extinguished. `Entity` douses fire from a dozen places (water, rain, powder
    // snow, a fluid that can extinguish, `clearFire`), and every one of them goes through this setter - so
    // this is the ONE place that has to refuse, rather than a per-cause chase. The value is pinned at
    // FIRE_TICKS_KEEP, which also means the burn never counts DOWN, so vanilla's own
    // `remainingFireTicks % 20 == 0` damage never fires on top of ours (see updateFaults).
    @Override
    public void setRemainingFireTicks(int ticks) {
        super.setRemainingFireTicks(this.hasFault(Malfunction.FIRE) ? FIRE_TICKS_KEEP : ticks);
    }

    // Damage in ONE hit that starts breaking things: `reliability` x the health the hull had BEFORE that hit
    // (not its maximum). A half-wrecked vehicle therefore breaks on half the hit, which is what makes a
    // drawn-out fight escalate instead of only the first big shell mattering. Reliability is clamped to [0, 1],
    // so an unreliable build cannot need a NEGATIVE hit (it fails on any damage instead).
    private double faultThreshold(float healthBefore) {
        return Math.max(0.0f, healthBefore) * Mth.clamp(this.reliability, 0.0, 1.0);
    }

    // Server-only: every hit on the CORE lands here - attacks (hurt -> hurtCore) as well as the crash and
    // fall damage that reaches HP without going through hurt() (damageRecoverably). `healthBefore` is the HP
    // from just before this hit was applied: both thresholds are fractions of THAT, not of maxHealth.
    private void onCoreDamage(float amount, float healthBefore) {
        if (this.level().isClientSide || amount <= 0.0f || this.isRemoved() || this.isWrecked()) {
            return;
        }
        double threshold = this.faultThreshold(healthBefore);
        if (this.hasFault(Malfunction.FUEL_LEAK) && amount >= threshold * 0.25) {
            // A leaking tank that takes another hit goes up. (An electric vehicle never has a leak: it
            // catches fire the moment this fault would have been drawn - see rollFault.)
            this.addFault(Malfunction.FIRE);
            return;
        }
        if (amount >= threshold) {
            this.rollFault();
        }
    }

    // Server-only: draw ONE failure at random from those that can still happen.
    private void rollFault() {
        List<Malfunction> pool = new ArrayList<>();
        for (Malfunction fault : Malfunction.values()) {
            if (!this.hasFault(fault)) {
                pool.add(fault);
            }
        }
        // No tank of liquid fuel = no fuel line to leak: an electric (or fuelless) vehicle simply cannot get
        // this fault. For an electric one FIRE is already in the pool, which IS the substitution.
        if (!this.usesFuel() || "electric".equals(this.fuel)) {
            pool.remove(Malfunction.FUEL_LEAK);
        }
        if (pool.isEmpty()) {
            return;
        }
        this.addFault(pool.get(this.random.nextInt(pool.size())));
    }

    // Server-only, once per tick: what the failures DO while they are there.
    private void updateFaults() {
        if (this.level().isClientSide) {
            return;
        }
        if (this.isWrecked()) {
            // A wreck has its own burn-down (updateWreckBurn); the fault list dies with the hull.
            if (this.faultMask != 0) {
                this.clearFaults();
            }
            return;
        }
        if (this.hasFault(Malfunction.FIRE)) {
            this.faultBurnTicks++;
            if ((this.faultBurnTicks & 1) == 0) {
                this.spawnFireParticles();
            }
            if (this.faultBurnTicks >= 20) {
                this.faultBurnTicks = 0;
                this.burnTick();
            }
        } else {
            this.faultBurnTicks = 0;
        }
        if (this.hasFault(Malfunction.FUEL_LEAK)) {
            if (++this.faultLeakTicks >= 20) {
                this.faultLeakTicks = 0;
                // The tank drains whether or not anyone is aboard: a hole does not wait for a driver.
                this.fuelLevel = Math.max(0.0, this.fuelLevel - this.tankSize * LEAK_FRACTION);
            }
        } else {
            this.faultLeakTicks = 0;
        }
    }

    // One second of burning: the crew first (so a hull that gives out this tick still burned them), then the
    // hull. Fire damage is PERMANENT (it does not enter repairPool), so a burnt vehicle stays burnt.
    private void burnTick() {
        List<LivingEntity> crew = new ArrayList<>();
        for (Entity rider : this.getPassengers()) {
            if (rider instanceof LivingEntity living && living.isAlive()) {
                crew.add(living);
            }
        }
        for (LivingEntity member : crew) {
            member.hurt(this.damageSources().onFire(), FIRE_CREW_DAMAGE);
        }
        if (this.isRemoved()) {
            return;
        }
        this.setHealth(this.health - this.maxHealth * FIRE_HULL_DAMAGE);
    }

    private void spawnFireParticles() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        double spread = Math.max(0.5, this.getBbWidth() * 0.45);
        double x = this.getX();
        double z = this.getZ();
        double y = this.getY(0.6) + 0.15;
        level.sendParticles(ParticleTypes.FLAME, x, y, z, 3, spread, 0.3, spread, 0.012);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.35, z, 1, spread * 0.8, 0.25, spread * 0.8, 0.008);
    }

    // No thrust: the transmission is broken, or the electronics are and this is an ELECTRIC vehicle (its motor
    // controller lives in the electronics). Both sides read the same synced mask, so the driver's client cuts
    // the drive on the same tick the server does.
    public boolean drivetrainFrozen() {
        return this.hasFault(Malfunction.DRIVETRAIN)
                || (this.hasFault(Malfunction.ELECTRONICS) && "electric".equals(this.fuel));
    }

    // Server-only: start the fault-repair code for `player` if a fault is waiting and no code runs yet.
    // Called when the GUI opens AND on every panel refresh, which is what makes the arrows appear by default.
    public void ensureFaultCode(ServerPlayer player) {
        if (this.level().isClientSide || this.repairCodeKey != null || this.faultMask == 0 || this.isWrecked()) {
            return;
        }
        this.beginFaultCode(player);
    }

    private void beginFaultCode(ServerPlayer player) {
        this.repairCodeKey = FAULT_KEY;
        this.repairCodePlayer = player.getUUID();
        this.repairCodeGroup = 0;
        this.repairCodeStep = 0;
        this.repairCodeNonce++;
        this.rollRepairCode();
    }

    // One completed fault code: repair the highest-priority fault, and either arm the next code straight away
    // (no cooldown, no GUI reopen) or drop the code when nothing is left.
    private void completeFaultCode(ServerPlayer player) {
        this.clearFault(this.highestFault());
        if (this.faultMask != 0) {
            // Same player, fresh groups. The NONCE is deliberately not bumped: the screen uses a nonce change
            // to flash "you got one wrong", and this is progress, not a mistake.
            this.repairCodeKey = FAULT_KEY;
            this.repairCodePlayer = player.getUUID();
            this.repairCodeGroup = 0;
            this.repairCodeStep = 0;
            this.rollRepairCode();
        } else {
            this.clearRepairCode();
        }
    }

    // Give the HULL `amount` HP back, the way a manual repair does it.
    //
    // The manual repair pays off the PERMANENT damage (bullets, blasts, melee) FIRST and only eats into the
    // banked COLLISION damage (repairPool) with whatever is left over. That ordering matters: collision damage
    // heals back on its own (updateRepair), so a repair that simply wiped the whole pool - which is what this
    // used to do - left the hull permanently stuck below max with nothing left to regenerate. That was the
    // "repaired vehicle never auto-heals again" bug.
    private void repairChassis(float amount) {
        float missing = Math.max(0.0f, this.maxHealth - this.health);
        if (missing <= 0.0f || amount <= 0.0f) {
            return;
        }
        float healed = Math.min(amount, missing);
        float permanent = Math.max(0.0f, missing - this.repairPool);
        float fromPool = Math.max(0.0f, healed - permanent);
        this.repairPool = Math.max(0.0f, this.repairPool - fromPool);
        this.setHealth(this.health + healed);
    }

    // It cooked off: the blast consumed the cargo. Clearing WITHOUT dropping is the whole point - a WRECK
    // spills its holds (see onDestroyed), an exploding vehicle takes them with it.
    private void discardStorages() {
        this.partStorages.clear();
        this.pendingStorageTag = null;
    }

    // Drop every cargo hold where the vehicle dies (see remove): a hold's contents must never vanish with it.
    private void dropStorages() {
        if (this.level().isClientSide) {
            return;
        }
        List<ItemStack> drops = new ArrayList<>();
        for (PartStorage hold : this.partStorages.values()) {
            drops.addAll(hold.removeAllItems());
        }
        // Holds that were never touched still have their saved contents in the pending tag: materialise them
        // just to empty them, so nothing is lost by a vehicle that is destroyed before its GUI is opened.
        if (this.pendingStorageTag != null) {
            for (String key : this.pendingStorageTag.getAllKeys()) {
                int slots = this.storageSlots(key);
                if (slots <= 0 || this.partStorages.containsKey(key)) {
                    continue;
                }
                SimpleContainer temp = new SimpleContainer(slots);
                temp.fromTag(this.pendingStorageTag.getCompound(key).getList("items", Tag.TAG_COMPOUND),
                        this.registryAccess());
                drops.addAll(temp.removeAllItems());
            }
            this.pendingStorageTag = null;
        }
        this.partStorages.clear();
        this.dropStacks(drops);
    }

    private void dropStacks(List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                Containers.dropItemStack(this.level(), this.getX(), this.getY(0.5), this.getZ(), stack);
            }
        }
    }

    // The panel the vehicle GUI draws. Server-only (it reads the unsynced per-part HP and the holds), and
    // deliberately spec-based: names travel as localization specs and are resolved on the client.
    public VehicleInfoPayload buildVehicleInfo() {
        ResolvedVehicle v = this.getResolvedVehicle();
        List<VehicleInfoPayload.Part> parts = new ArrayList<>();
        List<VehicleInfoPayload.StorageRow> storages = new ArrayList<>();
        if (v != null) {
            BaseVehicleData base = v.base();
            String chassisLabel = "chassis|" + base.id();
            String chassisIcon = base.icon() == null ? "" : base.icon().toString();
            parts.add(new VehicleInfoPayload.Part(CHASSIS_KEY, chassisLabel, chassisIcon,
                    this.health, this.maxHealth, false, 0, 0, this.partRepairReadyAt(CHASSIS_KEY)));
            int chassisSlots = PackManager.storageSlots(base.storage());
            if (chassisSlots > 0) {
                storages.add(new VehicleInfoPayload.StorageRow(CHASSIS_KEY, chassisLabel, chassisIcon,
                        base.storage(), chassisSlots, this.storageUsed(CHASSIS_KEY)));
            }
            for (Map.Entry<String, PartAppearance> e : v.equippedParts().entrySet()) {
                String key = e.getKey();
                PartAppearance part = e.getValue();
                String label = "part|" + key + "|" + part.id();
                String icon = part.icon() == null ? "" : part.icon().toString();
                float max = partMaxHp(part);
                List<ObbUnit> units = this.unitsOf(key);
                if (!units.isEmpty()) {
                    int alive = 0;
                    for (ObbUnit unit : units) {
                        if (!this.isUnitDown(unit)) {
                            alive++;
                        }
                    }
                    parts.add(new VehicleInfoPayload.Part(key, label, icon, max * alive / units.size(), max,
                            alive == 0, units.size(), alive, this.partRepairReadyAt(key)));
                } else {
                    PartDamage state = this.partDamage.get(key);
                    parts.add(new VehicleInfoPayload.Part(key, label, icon,
                            state == null ? max : state.hp(), max,
                            state != null && state.damaged(), 0, 0, this.partRepairReadyAt(key)));
                }
                int slots = PackManager.storageSlots(part.storage());
                if (slots > 0) {
                    storages.add(new VehicleInfoPayload.StorageRow(key, label, icon, part.storage(), slots,
                            this.storageUsed(key)));
                }
            }
        }
        List<VehicleInfoPayload.Crew> crew = new ArrayList<>();
        for (Entity rider : this.getPassengers()) {
            if (!(rider instanceof LivingEntity living)) {
                continue;
            }
            SeatDef seat = this.riderSeat(rider);
            String role = seat == null ? "passenger"
                    : (seat.driver() ? "driver" : (seat.turretIndex() >= 0 ? "gunner" : "passenger"));
            crew.add(new VehicleInfoPayload.Crew(living.getStringUUID(), living.getName().getString(),
                    living.getHealth(), living.getMaxHealth(), role));
        }
        // The running repair code, if any: the group's arrows (there is exactly one group now, but the payload
        // keeps the group index so the wire format did not have to change).
        VehicleInfoPayload.Code code = null;
        if (this.repairCodeKey != null) {
            List<String> arrows = this.repairCodeGroup < this.repairCodeGroups.size()
                    ? this.repairCodeGroups.get(this.repairCodeGroup)
                    : List.of();
            code = new VehicleInfoPayload.Code(true, this.repairCodeKey, this.repairCodeGroup,
                    REPAIR_CODE_GROUPS, this.repairCodeStep, arrows, this.repairCodeNonce);
        }
        return new VehicleInfoPayload(this.getId(), List.copyOf(parts),
                List.copyOf(storages),
                v == null ? "" : v.fuel(),
                (float) (v == null ? 0.0 : v.tankSize()),
                (float) this.fuelLevel,
                (float) (v == null ? 0.0 : v.maxFuelConsumption()),
                List.copyOf(crew),
                this.faultMask,
                code);
    }

    // Is the engine knocked out? A damaged engine produces nothing (see isEngineRunning).
    private boolean isEngineDamaged() {
        for (Map.Entry<String, PartAppearance> e : this.getEquippedParts().entrySet()) {
            if ("engine".equals(e.getValue().partType()) && this.isPartDamaged(e.getKey())) {
                return true;
            }
        }
        return false;
    }

    // Does any part of this weapon station's chain (the mount, or the layer that owns a weapon) carry
    // the damaged flag? A knocked-out gun cannot fire and cannot traverse.
    private boolean isStationDamaged(WeaponMount mount) {
        Map<String, PartAppearance> parts = this.getEquippedParts();
        for (Map.Entry<String, PartAppearance> e : parts.entrySet()) {
            if (e.getValue() == mount.mount() && this.isPartDamaged(e.getKey())) {
                return true;
            }
        }
        for (WeaponEntry entry : mount.entries()) {
            PartAppearance part = entry.part();
            if (part == null) {
                continue;
            }
            for (Map.Entry<String, PartAppearance> e : parts.entrySet()) {
                if (e.getValue() == part && this.isPartDamaged(e.getKey())) {
                    return true;
                }
            }
        }
        return false;
    }

    // Result of a projectile impact on one of this vehicle's OBBs (see hitObb).
    //   ricochet   - the round glanced off: it should keep flying, deal no damage and NOT detonate;
    //   damage     - the scaled damage this hit WOULD deal (after the ap/av and impact-angle multipliers);
    //   toPart     - how much of it the struck PART took (0 when the hull box was hit);
    //   toHull     - how much of it the vehicle BODY took (0 when a part box was hit);
    //   partKey    - the part whose box was hit (null = the bare hull);
    //   partDamaged / partDestroyed - the part state change this hit caused, for the caller's feedback.
    // `toPart + toHull` can be LESS than `damage`: a plate stops what it cannot pass, and that remainder
    // is not carried over to the body (see applyArmorDamage).
    public record ObbImpact(boolean ricochet, float damage, float toPart, float toHull, @Nullable String partKey,
            boolean partDamaged, boolean partDestroyed, double angleDeg, Vec3 normal) {
    }

    // Server-only: one PROJECTILE impact on OBB `obbIndex` (indices line up with the resolved list and
    // with worldObbs). Applies the whole armour model:
    //
    //   1. impact angle from the box face's outward normal -> ricochet at >= 80 degrees (nothing happens
    //      to the vehicle, the round bounces), else the banded angle multiplier;
    //   2. ap = damage / 10 against the struck FACE's av -> 200% (ap > av), 170% (equal), or the clamp
    //      5 - (av - ap) * 10 percent (ap < av, 0 = no penetration damage);
    //   3. the box takes at most av * 10 of that, and the remainder is STOPPED by the plate - it is not
    //      passed on to the vehicle body. An unarmoured box (av = 0) stops nothing, so it takes the whole
    //      hit (and, being unarmoured, usually breaks at once).
    public ObbImpact hitObb(int obbIndex, Vec3 point, Vec3 direction, float damage, DamageSource source) {
        ResolvedVehicle v = this.getResolvedVehicle();
        List<ResolvedObb> defs = v == null ? List.of() : v.obbs();
        if (obbIndex < 0 || obbIndex >= defs.size() || obbIndex >= this.worldObbs.size()) {
            return new ObbImpact(false, 0.0f, 0.0f, 0.0f, null, false, false, 0.0, Vec3.ZERO);
        }
        ResolvedObb def = defs.get(obbIndex);
        OrientedBox box = this.worldObbs.get(obbIndex);
        Vec3 normal = box.faceNormal(point);
        // WHICH plate was struck (front/rear/left/right/top/bottom): the hit box's own local face, so the
        // pack's per-face `armor` block is what decides this hit's ap-vs-av.
        ArmorSet.Face face = box.localFace(point);
        double angle = ArmorMath.impactAngle(normal, direction);
        if (ArmorMath.ricochet(angle)) {
            return new ObbImpact(true, 0.0f, 0.0f, 0.0f, def.partKey(), false, false, angle, normal);
        }
        double av = this.armorValue(def, face);
        double ap = ArmorMath.ap(damage);
        // ONE penetration curve for every box (part or hull): 100% when the round overmatches, 70% at
        // parity, and the "cannot penetrate" falloff below. Nothing ever exceeds 100% - a hit does its
        // damage, it never gets a penetration bonus.
        double penetration = ArmorMath.penetrationMultiplier(ap, av);
        float scaled = (float) (damage * penetration * ArmorMath.angleMultiplier(angle));
        return this.applyArmorDamage(obbIndex, scaled, av, source, angle, normal);
    }

    // Server-only: an EXPLOSION discharging into the vehicle. A blast is not a kinetic penetrator, so it
    // gets NO ap-vs-av bonus and NO impact-angle scaling (and never ricochets): it simply dumps its damage
    // into the nearest armour box, which still takes at most av * 10, with the remainder stopped by the
    // plate instead of being carried over to the body.
    public void applyBlast(Vec3 center, float amount, DamageSource source) {
        if (this.level().isClientSide || amount <= 0.0f) {
            return;
        }
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < this.worldObbs.size(); i++) {
            double d = this.worldObbs.get(i).enclosing().distanceToSqr(center);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (best < 0) {
            this.hurt(source, amount); // no authored hulls at all: the body takes the blast
            return;
        }
        ResolvedObb def = this.getResolvedVehicle() == null ? null : this.getResolvedVehicle().obbs().get(best);
        ArmorSet.Face face = this.worldObbs.get(best).localFace(center);
        double av = def == null ? 0.0 : this.armorValue(def, face);
        float scaled = av > 0.0 ? (float) Math.min(amount, av * 10.0) : amount;
        this.applyArmorDamage(best, scaled, av, source, 0.0, Vec3.ZERO);
    }

    // Armour VALUE of the struck face of `def`: 0 once the part is knocked out (it has lost its plating),
    // the chassis's own per-face `armor` for the bare hull. A box with its own `av` (a tread segment) uses
    // that instead of the part's block.
    private double armorValue(ResolvedObb def, ArmorSet.Face face) {
        ObbUnit unit = def.unit();
        if (unit != null && unit.hasOwnArmor()) {
            return this.isUnitDown(unit) ? 0.0 : Math.max(0.0, unit.av());
        }
        String key = def.partKey();
        ResolvedVehicle v = this.getResolvedVehicle();
        PartAppearance part = key == null || v == null ? null : v.equippedParts().get(key);
        ArmorSet armor = part != null
                ? (this.isPartDamaged(key) ? ArmorSet.NONE : part.armor())
                : (v == null ? ArmorSet.NONE : v.base().armor());
        return armor.av(face);
    }

    // The one place damage lands on a box. Three kinds of box:
    //   1. an ARMOUR UNIT (a tire, a tread segment): its own HP, knocked out at zero, and it NEVER breaks
    //      off - a tank does not shed its road wheels. A knocked-out unit is a hole, so later hits on it
    //      pass into the hull instead of being swallowed by dead steel;
    //   2. an ordinary PART box: the part's HP, knocked out at zero, gone at the second zero (with its
    //      children);
    //   3. the HULL box: the vehicle's own HP (the core).
    // Whatever a plate could not pass was already trimmed off by the caller - it is NOT carried over.
    private ObbImpact applyArmorDamage(int obbIndex, float damage, double faceAv, DamageSource source,
            double angleDeg, Vec3 normal) {
        ResolvedVehicle v = this.getResolvedVehicle();
        List<ResolvedObb> defs = v == null ? List.of() : v.obbs();
        if (obbIndex < 0 || obbIndex >= defs.size() || damage <= 0.0f) {
            return new ObbImpact(false, Math.max(0.0f, damage), 0.0f, 0.0f, null, false, false, angleDeg, normal);
        }
        ResolvedObb def = defs.get(obbIndex);
        String key = def.partKey();
        PartAppearance part = key == null || v == null ? null : v.equippedParts().get(key);
        ObbUnit unit = def.unit();
        boolean damagedNow = false;
        boolean destroyedNow = false;
        float toPart = 0.0f;
        float toHull = 0.0f;
        if (unit != null) {
            if (this.isUnitDown(unit)) {
                // Already dead, and a hit on it does NOTHING: damage never travels from a part into the
                // vehicle body - every part pays for its own hits only.
                return new ObbImpact(false, 0.0f, 0.0f, 0.0f, key, false, false, angleDeg, normal);
            }
            toPart = damage;
            PartDamage state = this.partDamage.computeIfAbsent(unit.key(),
                    k -> new PartDamage((float) unit.health(), false));
            float hp = state.hp() - toPart;
            if (hp > 0.0f) {
                this.partDamage.put(unit.key(), new PartDamage(hp, false));
            } else {
                this.partDamage.put(unit.key(), new PartDamage(0.0f, true));
                damagedNow = true;
                HaloOmniMotive.LOGGER.info("Vehicle '{}' ({}): unit '{}' of part '{}' knocked out",
                        this.getId(), this.entityData.get(VEHICLE), unit.key(), key);
            }
        } else if (part != null) {
            toPart = damage;
            PartDamage state = this.partDamageState(key, part);
            float hp = state.hp() - toPart;
            if (hp > 0.0f) {
                this.partDamage.put(key, new PartDamage(hp, state.damaged()));
            } else if (!state.damaged()) {
                // First zero: knocked out, not gone. 50% HP, 0 AV, no functions (see isPartDamaged).
                this.partDamage.put(key, new PartDamage(Math.max(1.0f, partMaxHp(part) * 0.5f), true));
                damagedNow = true;
                HaloOmniMotive.LOGGER.info("Vehicle '{}' ({}): part '{}' ({}) knocked out",
                        this.getId(), this.entityData.get(VEHICLE), key, part.id());
            } else {
                // Second zero: it breaks off, taking its children with it.
                destroyedNow = true;
                HaloOmniMotive.LOGGER.info("Vehicle '{}' ({}): part '{}' ({}) destroyed",
                        this.getId(), this.entityData.get(VEHICLE), key, part.id());
                this.destroyPart(key);
            }
        } else {
            // The bare hull box IS the core: what it takes goes on the vehicle's own HP, and only then does
            // the crew get hurt (see hurtCore / hurtCrew).
            toHull = damage;
            this.hurtCore(source, toHull, faceAv);
        }
        return new ObbImpact(false, damage, toPart, toHull, key, damagedNow, destroyedNow, angleDeg, normal);
    }

    // Remove a broken-off part AND every part mounted under it from the parts map. The normal resolve
    // path then rebuilds the vehicle without them (and `.setParts` syncs the change to the clients).
    private void destroyPart(String key) {
        Map<String, String> parts = new LinkedHashMap<>(readPartsFromTag(this.entityData.get(PARTS)));
        Set<String> removed = new LinkedHashSet<>();
        removed.add(key);
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v != null) {
            // Fixed point over the binding tree: any part whose ancestor is removed goes too. The
            // resolver would drop such orphans on its own, but they must not linger in the saved tag.
            for (boolean added = true; added; ) {
                added = false;
                for (Map.Entry<String, AttachmentBinding> e : v.bindings().entrySet()) {
                    String parent = e.getValue().parentKey();
                    if (parent != null && removed.contains(parent) && removed.add(e.getKey())) {
                        added = true;
                    }
                }
            }
        }
        for (String k : removed) {
            parts.remove(k);
            this.partDamage.remove(k);
            // A part that is blown off takes nothing with it: its cargo spills where the vehicle stands.
            PartStorage hold = this.partStorages.remove(k);
            if (hold != null) {
                this.dropStacks(hold.removeAllItems());
            }
            if (this.pendingStorageTag != null) {
                this.pendingStorageTag.remove(k);
            }
        }
        this.setParts(parts);
        // Removing parts lowers the aggregated max HP; keep the current HP inside it.
        this.health = Math.min(this.health, this.maxHealth);
    }

    // Server-only, each tick: advance + publish EVERY weapon station's aim, firing state and heat, so a
    // vehicle can drive several turrets at once - an m808 with the heavy gun and the mini-turret light
    // weapon is two stations, each with its own gunner and its own aim. Per station: when that gunner's
    // aim request carries the fixed-centre `target`, the barrel is ZEROED to it with
    // Ballistics.aimDirection (gravity + inherited platform velocity compensated) and slews there at the
    // part's `yawspeed` / `pitchspeed`, clamped to its `yawlimits` / `pitchlimits`; without a target the
    // requested aim is used. With no gunner the station traverses back to neutral at its own speed. A
    // part without a traverse spec snaps straight to the aim, as before.
    //
    // The result goes out in ONE existing CompoundTag (`WEAPON_SELECTION`, which also carries the
    // per-station weapon selection): `y<slot>` / `p<slot>` yaw+pitch, `f<slot>` firing, `h<slot>` signed
    // heat (negative = the overheat latch, as the single-value accessor used to encode it) and
    // `AIM_SLOT_KEY` = the "primary" station. No new SynchedEntityData accessor may be defined here.
    private void updateTurretState() {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return;
        }
        CompoundTag payload = this.entityData.get(WEAPON_SELECTION).copy();
        int primarySlot = -1;
        boolean primaryManned = false;
        float primaryYaw = 0.0f;
        float primaryPitch = 0.0f;
        float primaryHeat = 0.0f;
        boolean primaryFiring = false;
        for (WeaponMount mount : v.weaponMounts()) {
            int slot = mount.slotIndex();
            // The rider manning this station: the seat whose `turret index` equals this station's slot.
            Player player = null;
            for (Entity p : this.getPassengers()) {
                SeatDef seat = this.riderSeat(p);
                if (seat != null && seat.turretIndex() == slot && p instanceof Player candidate) {
                    player = candidate;
                    break;
                }
            }
            int selectedWeapon = this.selectedWeaponIndex(slot, mount.weapons().size());
            WeaponEntry selectedEntry = mount.entry(selectedWeapon);
            TurretTraverse traverse = selectedEntry.traverse();
            boolean stabilized = selectedEntry.view() != null && selectedEntry.view().stabilizer();
            // A knocked-out turret cannot traverse: treat it as unmanned (it sinks back to neutral at its
            // own speed and never follows the gunner's aim). See the armour model.
            boolean manned = player != null && !this.isStationDamaged(mount);
            float wantYaw = 0.0f;   // requested yaw, relative to the chassis (deg)
            float wantPitch = 0.0f; // requested pitch, MC xRot (deg)
            if (manned) {
                // The request is the client's aim DIRECTION (its centre-crosshair ray, which carries the
                // rider's view tilt - the bare entity look does not), converted to this turret's
                // chassis-relative yaw + world pitch. Falls back to the entity look until the first aim
                // packet arrives.
                GunnerAim aim = this.gunnerAims.get(player.getUUID());
                Vec3 dir = aim != null && aim.aim() != null ? aim.aim() : player.getLookAngle();
                if (dir.lengthSqr() < 1.0e-8) {
                    dir = new Vec3(1.0, 0.0, 0.0);
                }
                wantYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
                wantPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(dir.y, -1.0, 1.0)));
                // Zero the BARREL on the fixed centre-crosshair target: solve the launch direction from the
                // actual muzzle to the point under the sight, compensating gravity and the inherited
                // platform velocity. The barrel then points slightly above/off the target while the
                // player's view stays exactly on it, and the round lands on the centre crosshair.
                if (aim != null && aim.target() != null && aim.muzzle() != null
                        && selectedEntry.weapon() != null) {
                    WeaponDef weapon = selectedEntry.weapon();
                    double maxTime = Math.max(0.05, weapon.lifeTicks() * DT);
                    Vec3 zeroed = Ballistics.aimDirection(aim.muzzle(), aim.target(),
                            weapon.initialSpeed(), this.lastTickDisplacement.scale(20.0), maxTime);
                    if (zeroed != null && zeroed.lengthSqr() > 1.0e-8) {
                        wantYaw = (float) Math.toDegrees(Math.atan2(-zeroed.x, zeroed.z));
                        wantPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(zeroed.y, -1.0, 1.0)));
                    }
                }
            } else {
                // Unmanned: keep the idle station's own traverse spec so it returns to neutral smoothly.
                traverse = traverseForSlot(v, slot);
                stabilized = false;
            }

            TurretAim state = this.turretAims.computeIfAbsent(slot, k -> new TurretAim());
            // Electronics failure: the traverse drive is dead. The gun stays welded where it was (its yaw is
            // chassis-relative, so it still turns WITH the hull) instead of following the gunner - see the
            // restore right after the slew below.
            boolean jammed = this.hasFault(Malfunction.ELECTRONICS);
            float jammedYaw = state.yaw;
            float jammedPitch = state.pitch;
            // A stabilised sight holds its WORLD yaw while the hull turns. `state.yaw` is chassis-relative,
            // so cancel the hull's yaw delta FIRST (instantly, not at yawspeed). EXCEPTION: when the hull
            // rotates in the SAME direction as the remaining world target error, do NOT cancel - the hull's
            // rotation then contributes to the traverse, so turning the turret left while the hull also
            // turns left reaches the target in less time than turning the turret alone. When the hull
            // rotates the other way (or the turret is already on target), cancellation holds the world aim.
            float vehicleYaw = this.getYRot();
            float hullDelta = state.hasVehicleYaw
                    ? Mth.wrapDegrees(vehicleYaw - state.lastVehicleYaw) : 0.0f;
            float worldError = manned
                    ? Mth.wrapDegrees(wantYaw - Mth.wrapDegrees(vehicleYaw + state.yaw)) : 0.0f;
            boolean hullAssists = manned && stabilized && state.hasVehicleYaw
                    && Math.abs(hullDelta) > 1.0e-4f
                    && Math.abs(worldError) > 0.01f
                    && Math.signum(hullDelta) == Math.signum(worldError);
            if (state.hasVehicleYaw && stabilized && !hullAssists) {
                state.yaw = Mth.wrapDegrees(state.yaw - hullDelta);
            }
            state.lastVehicleYaw = vehicleYaw;
            state.hasVehicleYaw = true;
            // The gun sits on a hull that pitches/rolls. Convert the requested WORLD aim into the
            // chassis-local yaw/pitch the renderer applies, so the barrel actually points at the requested
            // direction on a slope (instead of being off by the hull pitch/roll).
            float targetYaw = 0.0f;
            float targetPitch = 0.0f;
            if (manned) {
                double yawWorld = Math.toRadians(wantYaw);
                double pitchWorld = Math.toRadians(wantPitch);
                Vec3 desiredWorld = new Vec3(
                        -Math.sin(yawWorld) * Math.cos(pitchWorld),
                        -Math.sin(pitchWorld),
                        Math.cos(yawWorld) * Math.cos(pitchWorld));
                Vec3 desiredLocal = this.worldToChassisLocalDir(desiredWorld);
                targetYaw = (float) Math.toDegrees(Math.atan2(-desiredLocal.x, desiredLocal.z));
                targetPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(desiredLocal.y, -1.0, 1.0)));
            }
            // Stabilised pitch: hold the WORLD pitch while the hull pitches, exactly like the yaw hold
            // above. `state.pitch` is chassis-local, so add the hull's pitch delta (positive = nose up).
            float vehiclePitch = this.visualPitch;
            if (state.hasVehiclePitch && manned && stabilized) {
                state.pitch += vehiclePitch - state.lastVehiclePitch;
            }
            state.lastVehiclePitch = vehiclePitch;
            state.hasVehiclePitch = true;
            if (traverse != null) {
                // Limits are authored as elevation (up positive) while the stored pitch is MC's xRot
                // (+ = below the horizon), hence the negation. Clamping the TARGET first (not just the
                // slewed value) keeps a request outside the arc from pulling the turret past its stop.
                targetYaw = Mth.clamp(targetYaw, (float) traverse.effectiveYawMin(), (float) traverse.effectiveYawMax());
                targetPitch = (float) -Mth.clamp(-targetPitch, traverse.effectiveElevMin(), traverse.effectiveElevMax());
            }
            float yawStep = traverse != null ? (float) (traverse.effectiveYawSpeed() * DT) : 0.0f;
            float pitchStep = traverse != null ? (float) (traverse.effectivePitchSpeed() * DT) : 0.0f;
            state.yaw = slewAngle(state.yaw, targetYaw, yawStep);
            state.pitch = slewAngle(state.pitch, targetPitch, pitchStep);
            if (traverse != null) {
                state.yaw = Mth.clamp(state.yaw, (float) traverse.effectiveYawMin(), (float) traverse.effectiveYawMax());
                state.pitch = (float) -Mth.clamp(-state.pitch, traverse.effectiveElevMin(), traverse.effectiveElevMax());
            }
            if (jammed) {
                // A jammed turret ignores the whole slew above: it stays exactly where it froze, rigid to the
                // chassis. Firing still works - the failure is the traverse drive, not the gun.
                state.yaw = jammedYaw;
                state.pitch = jammedPitch;
            }
            // Firing/heat are per station: the gun's state, not the gunner's.
            TurretState gun = this.turretStates.get(turretStateKey(slot, selectedWeapon));
            float heat = gun == null ? 0.0f : gun.heatFraction();
            boolean overheated = gun != null && gun.overheated;
            boolean firing = manned && this.isFiring(player) && !overheated;
            // Sign packs the overheat latch into the heat value, exactly like the single accessor did.
            payload.putFloat("y" + slot, state.yaw);
            payload.putFloat("p" + slot, state.pitch);
            payload.putFloat("h" + slot, overheated ? -Math.max(heat, 0.0001f) : heat);
            payload.putBoolean("f" + slot, firing);
            if (primarySlot < 0 || (manned && !primaryManned)) {
                primarySlot = slot;
                primaryManned = manned;
                primaryYaw = state.yaw;
                primaryPitch = state.pitch;
                primaryHeat = overheated ? -Math.max(heat, 0.0001f) : heat;
                primaryFiring = firing;
            }
        }
        payload.putInt(AIM_SLOT_KEY, primarySlot);
        // Which parts / ARMOUR UNITS are knocked out. The render layer draws a knocked-out part black and
        // the physics needs the unit losses on BOTH sides (the driver's client predicts the motion), so the
        // state rides in this same tag because no new SynchedEntityData accessor may be defined.
        //
        // One entry per damaged part, as a string of unit states in box order:
        //   "1010" = a four-tire wheel set with tires 0 and 2 dead;  "1" = a plain single-box part knocked
        //   out. The character index is the unit's `#n` suffix, so both sides agree without extra keys.
        // Rebuilt every tick from the server-side state, so the payload comparison below re-sends exactly
        // when something changes.
        CompoundTag damaged = new CompoundTag();
        ResolvedVehicle resolved = this.getResolvedVehicle();
        if (resolved != null) {
            Map<String, StringBuilder> states = new LinkedHashMap<>();
            for (ResolvedObb obb : resolved.obbs()) {
                String partKey = obb.partKey();
                ObbUnit unit = obb.unit();
                if (partKey == null) {
                    continue;
                }
                if (unit == null) {
                    PartDamage part = this.partDamage.get(partKey);
                    if (part != null && part.damaged()) {
                        states.computeIfAbsent(partKey, k -> new StringBuilder()).append('1');
                    }
                    continue;
                }
                StringBuilder row = states.computeIfAbsent(partKey, k -> new StringBuilder());
                while (row.length() <= unitIndexOf(unit.key())) {
                    row.append('0');
                }
                PartDamage state = this.partDamage.get(unit.key());
                if (state != null && state.damaged()) {
                    row.setCharAt(unitIndexOf(unit.key()), '1');
                }
            }
            for (Map.Entry<String, StringBuilder> e : states.entrySet()) {
                String row = e.getValue().toString();
                if (row.indexOf('1') >= 0) {
                    damaged.putString(e.getKey(), row);
                }
            }
        }
        payload.put("dmg", damaged);
        // A wreck stays a wreck across ticks: the payload is rebuilt from a copy, so the flag is re-asserted
        // here (the one-off write in onDestroyed only bridges the tick the hull gave out on).
        payload.putBoolean(WRECK_KEY, this.wrecked);
        // Fuel level for the CLIENT's prediction. Rounded UP on purpose: `hasFuel()` then flips exactly when the
        // tank is really empty, so the driver's client cuts the engine on the same tick the server does.
        payload.putFloat(FUEL_KEY, (float) Math.ceil(this.fuelLevel));
        // Which malfunctions are active (bit per Malfunction.ordinal()). The client needs it for the HUD icon
        // column, for the GUI's fault label and to predict the drive cut on an electric vehicle.
        payload.putInt(MALFUNCTION_KEY, this.faultMask);
        if (!payload.equals(this.entityData.get(WEAPON_SELECTION))) {
            this.entityData.set(WEAPON_SELECTION, payload);
        }
        // Legacy single-value accessors: the primary station (first manned, else the first station). The
        // camera/HUD read the per-station values above; these stay for anything that predates them.
        this.entityData.set(TURRET_YAW, primaryYaw);
        this.entityData.set(BARREL_PITCH, primaryPitch);
        this.entityData.set(TURRET_FIRING, primaryFiring);
        this.entityData.set(TURRET_HEAT, primaryHeat);
    }

    // The traverse spec of the equipped weapon part sitting in the given chassis attachment index, or null
    // (no such part / it declares no speeds). Used to keep an unmanned turret returning to neutral at the
    // speed it was built with.
    private TurretTraverse traverseForSlot(ResolvedVehicle v, int slotIndex) {
        if (v == null || slotIndex < 0) {
            return null;
        }
        for (WeaponMount mount : v.weaponMounts()) {
            if (mount.slotIndex() == slotIndex) {
                if (mount.weapons().isEmpty()) {
                    return mount.traverse();
                }
                int selected = this.selectedWeaponIndex(slotIndex, mount.weapons().size());
                return mount.entry(selected).traverse();
            }
        }
        return null;
    }

    // Step `current` toward `target` by at most `maxStep` degrees, taking the short way around the yaw
    // wrap. maxStep <= 0 means "no speed cap" (snap straight to the target).
    private static float slewAngle(float current, float target, float maxStep) {
        if (maxStep <= 0.0f) {
            return target;
        }
        float diff = Mth.wrapDegrees(target - current);
        if (Math.abs(diff) <= maxStep) {
            return Mth.wrapDegrees(target);
        }
        return Mth.wrapDegrees(current + Math.signum(diff) * maxStep);
    }

    // Synced heat of one STATION, as a 0..1 fraction of the weapon's `heat` cap (0 = cold, 1 = at the
    // cap). The sign carries the overheat latch; consumers see the magnitude. Per station, so each
    // gunner's HUD shows his own gun.
    public float turretHeatFraction(int stationIndex) {
        return Math.abs(this.entityData.get(WEAPON_SELECTION).getFloat("h" + stationIndex));
    }

    // True while that station is latched overheated and cooling (cleared at 0 heat). Encoded as a
    // negative heat value inside the sync tag, so no extra SynchedEntityData accessor is needed.
    public boolean turretOverheated(int stationIndex) {
        return this.entityData.get(WEAPON_SELECTION).getFloat("h" + stationIndex) < -0.00001f;
    }

    // The primary station's heat (first manned, else the first): kept for callers that predate the
    // per-station HUD.
    public float turretHeatFraction() {
        return Math.abs(this.entityData.get(TURRET_HEAT));
    }

    public boolean turretOverheated() {
        return this.entityData.get(TURRET_HEAT) < -0.00001f;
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

    // Airborne step-up search: returns the Y lift (0 = none) that lets the blocked horizontal move `h`
    // clear an obstacle within `overcomingHeights` while nothing is above the vehicle - the airborne
    // equivalent of vanilla's grounded step-up, so a vehicle in the air also "climbs" ledges it drives
    // into. Samples upward in CLIMB_STEP increments (a handful of cheap collision queries, and only on
    // ticks where the horizontal move is actually obstructed).
    private double airborneClimbLift(Vec3 h) {
        if (h.horizontalDistanceSqr() < 1.0e-6) {
            return 0.0;
        }
        AABB box = this.getBoundingBox();
        List<VoxelShape> hits = this.level().getEntityCollisions(this, box.expandTowards(h));
        Vec3 blocked = Entity.collideBoundingBox(this, h, box, this.level(), hits);
        if (blocked.horizontalDistanceSqr() >= h.horizontalDistanceSqr() - 1.0e-9) {
            return 0.0; // the move is not obstructed
        }
        double maxLift = this.maxUpStep();
        for (double lift = CLIMB_STEP; lift <= maxLift + 1.0e-4; lift += CLIMB_STEP) {
            AABB raised = box.move(0.0, lift, 0.0);
            if (!this.level().noCollision(this, raised)) {
                continue; // not enough room above the vehicle at this height
            }
            List<VoxelShape> raisedHits = this.level().getEntityCollisions(this, raised.expandTowards(h));
            Vec3 moved = Entity.collideBoundingBox(this, h, raised, this.level(), raisedHits);
            if (moved.horizontalDistanceSqr() > blocked.horizontalDistanceSqr() + 1.0e-7) {
                return lift; // this lift clears the obstacle
            }
        }
        return 0.0;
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

    // Collision box: the chassis's authored `hitbox` (see HitboxDef), NOT the EntityType's fixed size. Square
    // footprint, bottom at the entity position. (Previously a custom rectangular box snapped to the nearest
    // axis, which jumped orientation at 45-degree headings, then a single hardcoded 2.0 x 2.2 box.)
    //
    // WHY AN OVERRIDE IS ENOUGH: `Entity.getDimensions(pose)` is the one source of the entity's size - the
    // constructor, spawn, dimension refresh, pose change and everything else all funnel through it - so a
    // subclass that answers with its own box is, as far as vanilla is concerned, simply a differently sized
    // entity. No mixin, and nothing else in the movement code has to know.
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(this.boxWidth, this.boxHeight);
    }

    // The live collision box's dimensions, for the physics probes that have to sit relative to the box edge
    // (the wall-thickness check, the collision sparks) rather than at a fixed offset from the vehicle centre.
    public float getBoxWidth() {
        return this.boxWidth;
    }

    public float getBoxHeight() {
        return this.boxHeight;
    }

    // Rebuild the entity's live box after the resolved chassis changed it. Called once per affected tick from
    // tick(), never from the resolver - see below for both reasons.
    //
    // WHY refreshDimensions IS NOT ENOUGH ON ITS OWN: vanilla's refreshDimensions() is written for ordinary
    // mobs, whose POSITION is the centre of their box. It ends in reapplyPosition(), which re-derives the box
    // from that centre - for this entity that means a floor at `getY() - height / 2`, i.e. the vehicle buried
    // half a body deep in the ground - and on the SERVER it can additionally nudge a vehicle that GREW into
    // terrain (fudgePositionAfterSizeChange). So the position is fully restored afterwards and the box is
    // rebuilt from it, leaving exactly one thing changed: the size.
    //
    // WHY THE NUDGE IS DELIBERATELY DROPPED, even though it sounds useful: it is decided from server-only
    // state, so honouring it would move the server's vehicle to a spot the driver's client never predicted -
    // the client is the one running the physics here (see the control-flow note above), so that is a position
    // desync rather than a rescue. Both sides therefore apply a size change identically, and a vehicle whose
    // new box overlaps a block is resolved by the ordinary movement collision on the next tick, exactly as it
    // would be for any other overlap.
    private void refreshHitbox() {
        this.hitboxDirty = false;
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        this.refreshDimensions();
        // setPos (not moveTo): it rebuilds the box from the restored position without touching the
        // old-position/-rotation pair, so a remote viewer's interpolation over this tick is unaffected.
        this.setPos(x, y, z);
    }

    // --- Tick / physics ---
    @Override
    public void tick() {
        super.tick();
        // Crash damage heals back over time (falls / wall hits), 1 HP per 20 ticks: see updateRepair.
        this.updateRepair();
        // A wreck burns down on its own (and smokes while it does): see updateWreckBurn.
        if (!this.level().isClientSide && this.isWrecked()) {
            this.updateWreckBurn();
        }
        this.tickLerp();
        // Rebuild the collision box first, if the resolved chassis changed it: everything below - physics,
        // collision, sparks, the OBB layer - reads getBoundingBox(), and this tick is the first one where a
        // newly resolved (or newly re-parts'd) chassis is known. Runs before the client/server split so both
        // sides get the same box on the same tick, which matters because the driver's client predicts.
        if (this.hitboxDirty) {
            this.refreshHitbox();
        }
        // Advance the engine crank FIRST, on both sides and before any physics, so `isEngineRunning()` is
        // settled for this tick before anything reads it. This is the only place it runs: `updatePhysics` is
        // skipped while airborne, and the crank must keep counting whether or not the vehicle is on the
        // ground (it is an engine state, not a traction state).
        // Server: a fresh vehicle gets its full tank before the engine looks for fuel.
        this.ensureFuel();
        this.updateEngineStart();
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
                // Wheel spin / steering are visuals: computed on every client instance
                // (driver from its predicted speed, remote from the synced speed/steer). The terrain
                // tilt moved to updateObbState, which runs on both sides (the OBBs need it too).
                this.updateVisualState();
            }
            // World-space OBBs + the entity push-out, on every client instance as well (the driver's
            // prediction pushes what its vehicle rams; remote copies mirror the server's boxes).
            this.updateObbState();
            return;
        }
        // Server: reject a client position packet that jumped farther than the vehicle could have driven.
        this.validateServerMovement();
        // Server: keep the SEATS map aligned with the passenger list - bind any rider missing a seat
        // and drop stale entries. Heals riders whose binding was lost (e.g. the vehicle reloaded while
        // ridden), so the driver keeps a seat to drive and to X-switch away from. No-op when synced.
        this.reconcileSeatBindings();
        // Server: hold riders in yaw-constrained seats (rear hitch, etc.) to their seat's look arc.
        this.clampRiderYaws();
        // Server: MOVE THE HULL FIRST, then traverse/zero the turret against the resulting yaw. The synced
        // TURRET_YAW is chassis-relative; if the hull rotates after updateTurretState, the hull's delta is
        // added to the turret's WORLD aim every tick and a stabilised sight visibly rotates with the hull
        // (one tick of yaw behind the compensation). Doing the move first makes the compensation and the
        // target use the CURRENT hull yaw, so a stabilised turret holds its world aim while the chassis
        // turns, and an unstabilised one has the chassis yaw fully included in its world rotation.
        // Weapons fire afterwards, from this tick's final barrel.
        if (this.hasPhysics()) {
            this.runPhysicsAndMove();
        } else {
            this.placeholderTick();
        }
        // Fuel burn for this tick's speed, BEFORE the panel/turret state is published, so the synced level (and
        // the GUI) already reflect it.
        this.updateFuel();
        // What the broken parts DO: fire burns the crew/hull, a leaking tank drains, and a burning hull is
        // re-lit before the state is published (see updateFaults).
        this.updateFaults();
        this.updateTurretState();
        this.updateWeapons();
        this.updateWeaponAmmoState();
        // World-space OBBs from this tick's final position/orientation, then push overlapping entities
        // out of them (entity collision; damage detection reads the same boxes via obbRayClip).
        this.updateObbState();
        // Remote clients follow positions but do not run physics; send the motion state they cannot derive.
        this.syncMotionState();
        // Anchor for the next tick's client-position sanity check (after all server movement this tick).
        this.lastServerPosition = this.position();
    }

    // Reject an impossible per-tick jump from the client position packet. This is a safety net, not a
    // replacement for a fully server-authoritative movement model: it bounds the distance the vehicle can
    // travel between two server ticks, so a cheat cannot teleport through a wall and smash blocks in the
    // same tick. The allowance is deliberately generous (2x top speed + 0.5 block) to tolerate lag.
    private void validateServerMovement() {
        Vec3 now = this.position();
        if (this.lastServerPosition != null) {
            double dx = now.x - this.lastServerPosition.x;
            double dz = now.z - this.lastServerPosition.z;
            double maxStep = Math.max(0.75, this.maxSpeed * DT * 2.0 + 0.5);
            if (dx * dx + dz * dz > maxStep * maxStep) {
                this.setPos(this.lastServerPosition.x, this.lastServerPosition.y, this.lastServerPosition.z);
                if (this.tickCount - this.lastMovementWarnTick >= 40) {
                    this.lastMovementWarnTick = this.tickCount;
                    HaloOmniMotive.LOGGER.warn(
                            "Vehicle {} rejected an impossible movement jump ({} blocks in one tick); reset to the last server position",
                            this.getId(), String.format("%.2f", Math.sqrt(dx * dx + dz * dz)));
                }
            }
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

    // Server -> tracking clients: the brake-light state. Edge-triggered, plus a periodic re-send while
    // braking so a client that starts tracking mid-brake still receives it. A custom payload because this
    // class cannot add another SynchedEntityData field (see the warning at the accessor block).
    private void syncBrakingState() {
        if (this.braking != this.lastSentBraking || (this.braking && this.tickCount % 10 == 0)) {
            this.lastSentBraking = this.braking;
            PacketDistributor.sendToPlayersTrackingEntity(this,
                    new VehicleBrakeStatePayload(this.getId(), this.braking));
        }
    }

    // Server -> tracking clients: the state a remote client cannot derive without running the vehicle's
    // physics (drifting/slip/wall-slide, current gear and the shift timer). Edge-triggered, with a 10-tick
    // heartbeat while sliding so a client that starts tracking mid-drift picks it up.
    private void syncMotionState() {
        if (this.level().isClientSide) {
            return;
        }
        boolean sliding = this.drifting || this.wheelSpin || this.wallSliding;
        boolean changed = this.drifting != this.lastSentDrifting
                || this.wheelSpin != this.lastSentWheelSpin
                || this.wallSliding != this.lastSentWallSliding
                || this.gear != this.lastSentGear
                || this.shiftTimer != this.lastSentShiftTimer;
        if (!changed && !(sliding && this.tickCount % 10 == 0)) {
            return;
        }
        this.lastSentDrifting = this.drifting;
        this.lastSentWheelSpin = this.wheelSpin;
        this.lastSentWallSliding = this.wallSliding;
        this.lastSentGear = this.gear;
        this.lastSentShiftTimer = this.shiftTimer;
        PacketDistributor.sendToPlayersTrackingEntity(this, new VehicleMotionStatePayload(
                this.getId(), this.drifting, this.wheelSpin, this.wallSliding, this.gear, this.shiftTimer));
    }

    // Re-initialize the client's physics state from the synced (server-authoritative) values when
    // resuming local prediction after the vehicle was a remote/parked entity. Only the local
    // driver's client runs this.
    private void syncPhysicsFromServer() {
        this.speed = this.entityData.get(SPEED);
        this.velocityYaw = this.getYRot();
        this.yawRate = 0.0;
        this.drifting = false;
        this.handbrake = false; // a fresh prediction starts unbraked; the first tick re-reads the key
        this.braking = false;
        this.remoteBraking = false;
        this.lastSentBraking = false;
        this.steeringPivotDisplacement = Vec3.ZERO; // no stale pivot shift from the pre-resync state
        this.recovering = false;
        this.slip = 0.0;
        this.driftTimer = 0.0;
        this.wallSliding = false;
        this.wallSideX = 0;
        this.wallSideZ = 0;
        this.wasInCollision = false;
        this.fallSpeed = 0.0;
        this.health = this.entityData.get(HEALTH); // server-authoritative HP
        // Drivetrain state is derived from speed, but reset it anyway so a re-mount never briefly shows
        // the previous gear or a stale boost before the first physics tick recomputes them.
        this.gear = this.powertrain != null ? this.powertrain.gearFor(this.speed) : 1;
        this.reverseGear = this.powertrain != null ? this.powertrain.reverseGearFor(this.speed) : 1;
        this.shiftTimer = 0;
        this.boost = 0.0;
        this.displayRpm = this.powertrain != null
                ? (this.isReversing() ? this.powertrain.rpmReverse(this.speed, this.reverseGear)
                        : this.powertrain.rpmAt(this.speed, this.gear))
                : 0.0;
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
        // Grounded = the last tick's move contacted the ground below. While AIRBORNE the vehicle keeps the
        // take-off motion (speed + travel direction) and no ground-traction input applies - steering,
        // throttle, braking and drifting are skipped, so it flies ballistically instead of handling like
        // it still has wheel grip. (Position/falling are handled by the move below either way.)
        boolean grounded = this.onGround();
        if (grounded) {
            this.updatePhysics();
        } else {
            // Airborne: the travel direction (velocityYaw) and speed are frozen - the vehicle flies on
            // its take-off velocity - but the driver may still ROTATE the chassis in place. That only
            // turns the facing (setYRot), never the velocity direction. No traction -> no drift/smoke.
            this.drifting = false; // no tire contact: drop the drift state so it can't trail smoke mid-air
            this.wheelSpin = false; // ...and the same for wheel slip: nothing is touching the ground
            // The pedal still counts: revving in mid-air is exactly when the loaded/coasting character should
            // follow the driver's foot, since the engine is free-revving on throttle alone (docs §1.4).
            // The handbrake still cuts the pedal, and the engine falls to idle even with no wheels loaded.
            Player airDriver = this.getControllingPassenger() instanceof Player p ? p : null;
            boolean airHandbrake = this.isHandbrakeHeld(airDriver);
            this.handbrake = airHandbrake;
            // Brake lights still work in the air (the pedal/handbrake is a driver input, not a contact
            // state); same pedal definition as the grounded branch.
            boolean airW = airDriver != null && airDriver.zza > 0.0f;
            boolean airS = airDriver != null && airDriver.zza < 0.0f;
            this.braking = airHandbrake || (airS && !this.reversing) || (airW && this.reversing);
            this.throttleLevel = airDriver == null || airHandbrake ? 0.0 : Math.min(1.0, Math.abs(airDriver.zza));
            this.slip = 0.0;
            this.shiftTimer = 0; // no shift survives a jump: land in gear rather than mid-shift
            boolean a = airDriver != null && airDriver.xxa > 0.0f;
            boolean d = airDriver != null && airDriver.xxa < 0.0f;
            boolean steering = a != d;
            // A tracked hull steers relative to itself (A = left) in both directions; a wheeled one
            // mirrors the turn in reverse.
            int turn = this.trackPhysics ? (a ? -1 : 1) : (this.reversing ? (a ? 1 : -1) : (a ? -1 : 1));
            double omega;
            if (this.trackPhysics) {
                // No ground contact, so no track thrust reaches the hull - but the tracks can still be
                // counter-rotated against their own inertia, which yaws the hull slowly.
                omega = steering ? this.trackSteerOmega() * 0.5 : 0.0;
            } else {
                omega = steering
                        ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp())
                        : 0.0;
            }
            this.updateSteering(steering, turn, omega, 0.0, airDriver);
            // No wheel contact in the air: keep the ballistic origin. The chassis may still yaw (existing
            // in-air rotation), but it rotates around the origin rather than dragging the car around the
            // ground steering axis.
            this.steeringPivotDisplacement = Vec3.ZERO;
            // The wheels are unloaded, so the engine is no longer tied to road speed: it free-revs
            // towards the throttle (docs/powertrain.md §1.4). Purely the tacho and the turbo's boost -
            // the frozen flight physics below is untouched.
            this.updateEngineSpeed(false, airHandbrake || airDriver == null ? 0.0f : airDriver.zza, airHandbrake);
        }
        // Brake-light state is visual and needs no physics tick, but it must follow the PEDAL, including
        // the stationary handbrake/brake-hold case. Push it from the server (edge + periodic re-send) so
        // every observer sees the same brake light; the local driver reads its own field directly.
        if (!this.level().isClientSide) {
            this.syncBrakingState();
        }
        // Gravity supplies the downward speed; move() collision settles the vehicle on the terrain
        // and drops it off ledges. Obstacles up to 2 blocks are auto-stepped by vanilla maxUpStep
        // inside move() (see maxUpStep()).
        this.updateGravity();
        // The velocity step plus this tick's steering-axis pivot shift (set by updateSteering; zero when
        // the body did not yaw, or when the steering axis is the entity origin). Adding it HERE keeps the
        // rotation under normal collision handling instead of teleporting the hull sideways.
        Vec3 h = this.horizontalDisplacement().add(this.steeringPivotDisplacement);
        this.steeringPivotDisplacement = Vec3.ZERO;
        // Smash through whatever the ACTUAL HULL sweeps through this tick, BEFORE moving: the earlier the
        // path is cleared, the less the vehicle is stopped by a block it is about to destroy. The trigger
        // is the hull touching a block at a breakable speed - not the vanilla collision box being blocked
        // - so the bumper / turret / wheels damage exactly what they reach. The climb band (the block
        // layer just above the hull) is cleared in the same pass, so a step-up is not blocked by a roof
        // block (see smashBlocksWithObbs).
        if (h.x != 0.0 || h.z != 0.0) {
            this.smashBlocksWithObbs(h, true);
        }
        // Airborne climb: vanilla's maxUpStep only steps up when grounded (or the downward move is
        // blocked - see Entity.collide). A vehicle driving/jumping through the AIR into a ledge would
        // otherwise just bump the wall, so when it is airborne and its horizontal move is obstructed,
        // lift it by up to the tire's `overcomingHeights` if that clears the obstacle - the same limit
        // the grounded step uses.
        if (!this.verticalCollisionBelow && this.maxUpStep() > 0.0F) {
            double lift = this.airborneClimbLift(h);
            if (lift > 0.0) {
                this.setPos(this.getX(), this.getY() + lift, this.getZ());
                this.fallSpeed = 0.0; // treat the climbed ledge as ground so it doesn't slam back down
            }
        }
        Vec3 disp = new Vec3(h.x, -this.fallSpeed * DT, h.z);
        this.setDeltaMovement(disp);
        // World-space displacement this tick, in metres. Kept because a round fired from a MOVING vehicle
        // inherits the launcher's velocity (see fireWeapon), and `getDeltaMovement()` cannot be used for that:
        // it is this per-tick step, and it is rewritten every tick (including by gravity alone).
        this.lastTickDisplacement = disp;
        double oldX = this.getX();
        double oldZ = this.getZ();
        this.move(MoverType.SELF, this.getDeltaMovement());
        // Fall height for the landing gate (FALL_DAMAGE_MIN_BLOCKS): the drop from the highest point of this
        // airtime. Measured from where the entity ACTUALLY ended up, not from the intended displacement, and
        // before the collision handling below because vanilla sets verticalCollisionBelow during the move.
        this.trackFallDistance();
        // Wall collision. The OBB smash already ran before move() (see smashBlocksWithObbs), so a
        // collision here means the obstacle SURVIVED it - unbreakable, too hard at this speed, or simply
        // outside every hull. Response: work out which side(s) the vehicle was stopped on (the same probe
        // the wall slide uses), zero the velocity into them so it slides instead of stopping dead, and pop
        // sparks + collision damage on the rising edge. A hit from ABOVE (pushed up into a ceiling /
        // overhang) is only known now, so give the roof one smash attempt with the upward sweep;
        // verticalCollisionBelow is set only for a blocked downward move, so this is the upward case.
        boolean upCollision = this.verticalCollision && !this.verticalCollisionBelow;
        if (this.horizontalCollision || upCollision) {
            boolean blocked = this.computeWallSides(h, this.getX() - oldX, this.getZ() - oldZ);
            boolean smashed = upCollision
                    && this.smashBlocksWithObbs(new Vec3(h.x, CEILING_SMASH_SWEEP, h.z), false);
            if (!smashed) {
                if (blocked) {
                    this.wallSliding = true;
                    this.clampVelocityToWall();
                }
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
                    // Both sides see the rising edge, so the impact is exposed for the client's vehicle
                    // sound system (which cannot use the damage amount - that is server-only). `hurt` is the
                    // DECISION the damage would take, and it is evaluated on both sides for the same reason
                    // the fall gate is: the formula depends only on the impact, so both sides agree, and the
                    // client can gate the `crash` one-shot on it without being able to see HP.
                    this.lastImpactSpeed = impactSpeed;
                    this.lastImpactHurt = impactSpeed >= COLLISION_DAMAGE_THRESHOLD;
                    this.wasInCollision = true;
                    if (!this.level().isClientSide) {
                        PacketDistributor.sendToPlayersTrackingEntity(this, new VehicleImpactEventPayload(
                                this.getId(), false, this.lastImpactHurt, impactSpeed));
                    }
                }
            } else {
                this.wallSliding = false;
                this.wallSideX = 0;
                this.wallSideZ = 0;
                this.wasInCollision = false;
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
            // Landing, ONCE per landing. `verticalCollisionBelow` is set every tick the vehicle is standing on
            // the ground, not only on the tick it arrives: gravity re-accumulates fallSpeed from zero each
            // tick and move() is blocked downward again, so a parked vehicle reports a fresh 0.49 m/s impact
            // 20 times a second. Firing on that made the `fall` one-shot repeat continuously, which was the
            // "fall never stops playing" bug - it was invisible while a 4 m/s threshold sat in front of it,
            // because 0.49 never cleared it.
            //
            // The RISING edge is the landing: a fall was in progress (nothing below last tick), and now there
            // is. `fallSpeed` is still this tick's impact speed, so it is handed over before being cleared.
            if (!this.wasOnGroundBelow) {
                this.onLanded(this.fallSpeed);
            }
            this.fallSpeed = 0.0;
        }
        this.wasOnGroundBelow = this.verticalCollisionBelow;

        // Drift tire smoke: campfire-smoke particles at the 4 wheel locators so the driver and
        // nearby players see the rear kicking out. Spawned server-side only (the driver's client
        // predicts but does not spawn, so there is no double smoke).
        //
        // WHEEL SLIP uses the same particles: a tire spinning against the ground smokes for the same reason
        // a drifting one does, and on a slope too steep to climb that smoke IS the feedback that says "the
        // engine is working, the tires are not". Unlike a drift it is a constant, full-strength effect
        // rather than one scaled by a slide angle, so it passes its own count.
        if (!this.level().isClientSide && this.verticalCollisionBelow) {
            if (this.drifting) {
                this.spawnTireSmoke();
            } else if (this.wheelSpin) {
                this.spawnTireSmoke(SLIP_SMOKE_COUNT);
            }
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
        // Handbrake: the driver holding SPACE. Set before the pedal so the engine sees "off throttle"
        // in the same tick, and before updateLongitudinal so it cannot drive through the handbrake.
        boolean handbrake = this.isHandbrakeHeld(driver);
        this.handbrake = handbrake;
        boolean w = driver != null && driver.zza > 0.0f;
        boolean s = driver != null && driver.zza < 0.0f;
        boolean a = driver != null && driver.xxa > 0.0f;
        boolean d = driver != null && driver.xxa < 0.0f;
        // Brake-light state. This is the PEDAL / handbrake state, not a deceleration reading: S is the
        // brake while driving forward, W is the brake while reversing, and the handbrake counts in both
        // directions. A car held stationary on the brake has ~zero LONG_G, so deriving the light from
        // acceleration would turn it off exactly when the driver is standing on the pedal.
        this.braking = handbrake || (s && !this.reversing) || (w && this.reversing);
        double prevSpeed = this.speed; // for longitudinal G (accel/decel) this tick

        // The pedal, as the engine SOUND understands it: the component of the driver's input that asks the
        // engine to work. Forward while driving forward, backward while reversing (that is the accelerator in
        // reverse, not a brake), and nothing otherwise - so coasting, braking and the handbrake are "off
        // throttle".
        this.throttleLevel = driver == null || handbrake ? 0.0
                : Math.min(1.0, Math.abs(this.reversing ? driver.zza : Math.max(0.0f, driver.zza)));

        // A tracked chassis runs a different driving model: two track speeds instead of four steering
        // wheels, no drift state, neutral steer. It shares the drivetrain, grade, traction, lateral and
        // collision layers, so it is a branch here rather than a second entity class.
        if (this.trackPhysics) {
            this.updateTrackPhysics(driver, w, s, a, d, handbrake);
            return;
        }

        boolean steering = a != d;
        // A = left = decreasing yaw (sign verified in-game); mirrored while reversing.
        int turn = this.reversing ? (a ? 1 : -1) : (a ? -1 : 1);
        // Gripped target turn rate, speed-damped (steerSpeedDamp): a fast car reaches a smaller max lock.
        double omega = steering
                ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp()) * this.steerMultiplier
                : 0.0;
        // WHILE THE TIRES ARE SPINNING the vehicle can still pivot, and it must: a real car doing donuts
        // steers with the wheels turning far faster than the vehicle is travelling, using the lateral grip
        // the spinning tire still has. The kinematic rate above is `speed / turnRadius`, so at the ~zero
        // speed a wheelspin happens at it is ~zero - which made the vehicle unable to turn at all exactly
        // when a donut is what the driver is asking for. This floor is independent of road speed and is
        // reached through the same steering ramp, so the rotation spins up rather than snapping.
        if (steering && this.wheelSpin) {
            // The spin floor is steering AUTHORITY too, so it scales with the surviving steering tires.
            omega = Math.max(omega, SPIN_TURN_OMEGA * this.steerMultiplier);
        }
        // Drift target may exceed the kinematic rate; floored so a low-speed drift rotates instead of
        // pushing wide, ramped in with speed (full by drift-entry speed, phases out above speed/8 > 1.5).
        double floorRamp = Mth.clamp((this.speed - DRIFT_FLOOR_START) / (DRIFT_FLOOR_FULL - DRIFT_FLOOR_START), 0.0, 1.0);
        double driftOmega = steering
                ? Math.min(Math.max(this.speed / this.turnRadius, DRIFT_MIN_OMEGA * floorRamp), OMEGA_CAP * this.steerSpeedDamp()) * this.steerMultiplier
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
        // Engine speed + boost for this tick. Grounded, the crank is locked to the wheels through the
        // gearing, so this is a pure read of the speed the vehicle just reached (docs/powertrain.md §1.3) -
        // EXCEPT while a shift is in progress, when the clutch is out and the crank free-revs off the
        // throttle instead (§2.4). The throttle is passed for that blip: it was irrelevant to the grounded
        // case before, so this call used to pass a literal 0.
        this.updateEngineSpeed(true, driver != null ? driver.zza : 0.0f, handbrake);
        this.updateGForces(prevSpeed);
    }

    // --- Tracked-chassis physics (docs/new-physics.md §11) -------------------------------------------
    // A track vehicle steers by DRIVING the two tracks at different speeds. The body's speed is the
    // mean of the track speeds, its yaw rate their difference over the track gauge, and the steering
    // therefore costs longitudinal thrust (the engine feeds the steering unit too). One code path
    // covers both transmissions: a dual-flow unit keeps full authority down to a standstill (neutral
    // steer, tracks counter-rotating), while a clutch-and-brake unit needs speed and loses it while
    // turning.
    private void updateTrackPhysics(@Nullable Player driver, boolean w, boolean s, boolean a, boolean d,
            boolean handbrake) {
        double prevSpeed = this.speed;
        // Tracks resist sideways motion and a skid-steer turn is a DRIVEN manoeuvre, not a slide, so a
        // tracked chassis never enters the tyre drift model. Clearing the state also keeps the
        // wheel-only recovery / lateral branches out of the way.
        this.drifting = false;
        this.recovering = false;
        this.slip = 0.0;

        boolean steering = a != d;
        // Hull-relative: A always yaws the hull left, forward or reverse. (The wheel model mirrors the
        // turn while reversing because a car's front wheels point the other way relative to travel; a
        // differential has no such reversal.)
        int turn = a ? -1 : 1;
        double omega = steering ? this.trackSteerOmega() : 0.0;
        // The shared yaw integrator ramps the rate, writes the visual steer angle (forced to 0 for
        // tracks) and computes the steering-axis pivot shift - the centroid of the contact patches, so
        // the hull rotates about its middle.
        this.updateSteering(steering, turn, omega, 0.0, driver);
        // ASYMMETRIC DRIVE: a side whose treads are gone makes no thrust, so whatever the other side
        // still makes pivots the hull toward the dead side. With one side fully gone that reads as
        // "throttle spins the tank" - which is exactly what a broken final drive does.
        double asym = this.trackDriveAsymmetry();
        if (asym != 0.0) {
            this.yawRate += asym * DT;
        }

        double slideRad = Math.toRadians(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        double forward = this.speed * Math.cos(slideRad);
        double lateral = this.speed * Math.sin(slideRad);

        forward = this.updateLongitudinal(w, s, forward);
        forward = this.updateTurnDrag(forward);
        forward = this.updateTrackScrub(forward);
        lateral = this.updateLateral(lateral);

        this.rebuildVelocity(forward, lateral);
        this.updateRecovery();
        this.updateWallClamp();

        // Neutral steer: the tracks counter-rotate while the hull is (nearly) stopped. The engine is
        // under load rather than idling, so let the crank free-rev towards the pedal exactly like a
        // wheelspin - and let the tracks smoke, which is the only feedback that says "the engine is
        // working, the ground is not letting go".
        if (steering && Math.abs(forward) < TRACK_PIVOT_SPEED && this.isEngineRunning()
                && this.throttleLevel > 0.0) {
            this.wheelSpin = true;
        }

        this.updateEngineSpeed(true, driver != null ? driver.zza : 0.0f, handbrake);
        this.updateGForces(prevSpeed);
    }

    // Steering authority (rad/s) for this tick. Dual flow is a separate hydraulic circuit: it works at
    // a standstill, and its rate follows the engine's pedal (the steering pump is driven by the crank),
    // with a low idle floor so the hull can still be trimmed without revving. Clutch-and-brake has no
    // such circuit: the chassis's turning radius is the achievable one and it needs road speed, so a
    // stopped vehicle cannot pivot.
    private double trackSteerOmega() {
        if (!this.isEngineRunning() || this.handbrake) {
            return 0.0; // a dead engine cannot drive the steering unit; the handbrake locks both tracks
        }
        if (this.drivetrainFrozen()) {
            return 0.0; // no drive means no pivot either
        }
        if (this.dualFlowTransmission) {
            double pedal = Mth.clamp(this.throttleLevel, 0.0, 1.0);
            return TRACK_STEER_OMEGA * (TRACK_STEER_IDLE + (1.0 - TRACK_STEER_IDLE) * pedal);
        }
        return Math.min(Math.abs(this.speed) / Math.max(0.5, this.turnRadius),
                OMEGA_CAP * this.steerSpeedDamp());
    }

    // Extra yaw (rad/s) from a LEFT/RIGHT thrust imbalance, in the sign the hull integrator uses (positive
    // = turning left, see updateSteering): more thrust on the right side turns the hull left. Zero while the
    // engine is off or the handbrake is set (neither side drives), and for a wheeled chassis.
    private double trackDriveAsymmetry() {
        if (!this.trackPhysics || !this.isEngineRunning() || this.handbrake) {
            return 0.0;
        }
        if (this.drivetrainFrozen()) {
            return 0.0;
        }
        double throttle = Mth.clamp(this.throttleLevel, 0.0, 1.0);
        if (throttle <= 0.0) {
            return 0.0;
        }
        return (this.trackLeftFactor - this.trackRightFactor) * TRACK_ASYM_OMEGA * throttle;
    }
    // Speed the treads scrub off in a turn. A tracked vehicle drags its whole contact patch sideways to
    // rotate, so turning always costs speed; brake-steering adds the braked track's own drag on top.
    private double updateTrackScrub(double forward) {
        if (this.yawRate == 0.0) {
            return forward;
        }
        double scrub = TRACK_SCRUB * Math.abs(this.yawRate) * DT;
        if (!this.dualFlowTransmission) {
            scrub += TRACK_BRAKE_STEER_DECEL * DT;
        }
        if (forward > 0.0) {
            return Math.max(0.0, forward - scrub);
        }
        if (forward < 0.0) {
            return Math.min(0.0, forward + scrub);
        }
        return forward;
    }

    // Fraction of the engine's thrust that reaches the ground while steering: the dual-flow unit takes
    // its power from the same crank, so a hard turn is also a slower one. 1.0 for a wheeled chassis.
    private double trackDriveEfficiency() {
        if (!this.trackPhysics) {
            return 1.0;
        }
        double rel = Mth.clamp(Math.abs(this.yawRate) / TRACK_STEER_OMEGA, 0.0, 1.0);
        return 1.0 - TRACK_STEER_POWER_SPLIT * rel;
    }

    // Steering: the heading's yaw rate - gripped steering ramps linearly toward the target; during a
    // drift the small-angle gripped feel blends into the drift model (exponential approach to the
    // higher driftOmega with inertia, releases hold momentum). Also tracks the visual steerAngle.
    private void updateSteering(boolean steering, int turn, double omega, double driftOmega, Player driver) {
        this.prevSteerAngle = this.steerAngle;
        // Tracks have no steering wheels: their yaw comes from the track speed difference, so the
        // visual steer angle stays at neutral (otherwise a track binding that used the steering slots
        // would turn its wheels like a car's).
        // The VISUAL lock also shrinks with the steering tires: a car with two dead front tires cannot
        // turn its wheels as far either.
        float targetSteer = !this.trackPhysics && driver != null && driver.xxa != 0.0f
                ? (float) (-driver.xxa * this.steerMaxDeg() * this.steerMultiplier) : 0.0f;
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
        // Rotate the body around the STEERING AXIS (centroid of the steering-wheel locators), not around
        // the entity origin. If the pivot is at local P, keeping it fixed in the world while the yaw goes
        // old -> new needs the origin to move by R(old)*P - R(new)*P. That shift is added to this tick's
        // horizontal displacement in runPhysicsAndMove(), so it still goes through normal collision/move.
        float oldYaw = this.getYRot();
        float newYaw = oldYaw + (float) (this.yawRate * DT * 180.0 / Math.PI);
        Vec3 pivot = this.steeringAxisLocal;
        if (pivot.x != 0.0 || pivot.z != 0.0) {
            Vec3 before = pivot.yRot((float) Math.toRadians(-oldYaw));
            Vec3 after = pivot.yRot((float) Math.toRadians(-newYaw));
            this.steeringPivotDisplacement = before.subtract(after);
        } else {
            this.steeringPivotDisplacement = Vec3.ZERO;
        }
        this.setYRot(newYaw);
    }

    // Slip accumulation + drift state machine. Grip breaks when the accumulated INTENDED lateral G
    // exceeds the tire's grip limit (maxLateralG); recovery when the slide-G drops below maxLateralG*0.5.
    // The handbrake is a second entry path that skips the load build-up entirely (see handbrakeHolding).
    private void updateSlipAndDrift(boolean steering, double intendedLatG) {
        if (steering) {
            this.slip = Math.min(this.slip + intendedLatG * DT, SLIP_CAP);
        } else {
            this.slip = Math.max(0.0, this.slip - SLIP_DECAY_RATE * DT);
        }

        // Current slide (deg between travel direction and heading) expressed on the grip-G scale.
        float slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        double slideG = slide / DRIFT_SLIDE_FULL_G_DEG;

        // Holding the handbrake at speed keeps the rear locked and the tires in the slip state: enter
        // unconditionally (no accumulated slip needed) and refuse the normal "released and recovered"
        // exit while it is held. At walking pace there is no slide to hold, so it behaves as a brake.
        boolean handbrakeHolding = this.handbrake && !this.reversing && this.speed > STOP_DRIFT_SPEED;

        if (this.drifting) {
            this.driftTimer += DT;
            // Ends once released and the slide drops below the grip-recovery threshold, or when the
            // vehicle effectively stops. Gated on DRIFT_MIN_TIME so rapid taps don't kill a fresh drift.
            if (!handbrakeHolding
                    && ((this.driftTimer > DRIFT_MIN_TIME && !steering && slideG < this.gripLimit() * 0.5)
                            || this.speed < STOP_DRIFT_SPEED)) {
                this.drifting = false;
                this.recovering = true;
                this.driftTimer = 0.0;
                this.slip = 0.0; // grip re-engages: clear the spent load so a re-drift has to re-accumulate it
            }
        } else if (handbrakeHolding) {
            this.drifting = true;
            this.recovering = false;
            this.slip = 0.0;
            this.driftTimer = 0.0;
        } else if (!this.reversing) {
            // Steering-driven entry: sustained steering overloads the grip (needs built-up slip so a
            // casual tap doesn't re-slip). Slide-driven entry: a large EXISTING slide - e.g. the driver
            // rotated the chassis in mid-air and just landed - means the tires can't supply the cornering
            // force needed to follow the new heading, so lose grip and SLIDE OUT instead of snapping the
            // velocity to the heading. Entry is NOT blocked while recovering (rapid re-taps re-slip).
            boolean steeringSlip = intendedLatG > this.gripLimit() && this.slip > this.gripLimit();
            boolean slideSlip = this.speed > STOP_DRIFT_SPEED && slideG > this.gripLimit() * 1.5;
            if (steeringSlip || slideSlip) {
                this.drifting = true;
                this.recovering = false;
                this.slip = 0.0;
                this.driftTimer = 0.0; // start the minimum-duration window (slide needs time to kick out)
            }
        }
    }

    // Forward/brake/reverse: W accelerates via the engine curve (or the drivetrain's gearing), S brakes
    // then reverses once stopped. Uphill, the slope's own resistance is taken off the result (see below).
    private double updateLongitudinal(boolean w, boolean s, double forward) {
        this.updateGear();
        // Gravity's component along the slope, m/s^2, for the ground the wheels are standing on:
        // POSITIVE when that ground rises towards the front (it costs speed), NEGATIVE downhill (it
        // adds speed), zero on the flat. Signature, derivation and the traction limit: GradePhysics.
        double gradeAccel = this.gradeResistance();
        // Handbrake: the clutch is out, so the engine cannot drive either way (no W, no reverse). The
        // locked rear axle scrubs speed at handbrakeAccel(), and because the wheels are not being
        // driven, wheelSpin is cleared. No reverse is engaged while the handbrake is held; the slope
        // still acts afterwards, so gravity can beat the handbrake on a steep enough hill.
        if (this.handbrake) {
            double decel = this.handbrakeAccel() * DT;
            if (forward > 0.0) {
                forward = Math.max(0.0, forward - decel);
            } else if (forward < 0.0) {
                forward = Math.min(0.0, forward + decel);
            }
            if (forward == 0.0) {
                this.reversing = false;
            }
            forward = this.applyGrade(forward, gradeAccel);
            this.wheelSpin = false;
            return forward;
        }
        if (this.reversing) {
            if (s) {
                // Reverse drive: the same torque curve and turbo, geared through `reverse ratio`
                // (docs/powertrain.md §2.6). Without a drivetrain this keeps the old constant.
                forward -= this.applyTractionLimit(this.reverseDriveAccel(), gradeAccel) * DT;
                forward = this.applyGrade(forward, gradeAccel);
            } else if (w) {
                forward += this.brakingEfficiencyScaled(massScaled(REVERSE_BRAKE)) * DT;
                forward = this.applyGrade(forward, gradeAccel);
            } else {
                forward += this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * DT;
                forward = this.applyGrade(forward, gradeAccel);
            }
            forward = Math.max(forward, -this.reverseMaxSpeed()); // cap reverse at its own redline speed
            if (forward >= 0.0) {
                forward = 0.0;
                this.reversing = false; // braked/coasted to a stop: exit reverse
            }
        } else if (w) {
            // Driven: engine thrust first, then the slope. The order matters - the two are separate
            // forces and the grade must be able to cancel the thrust COMPLETELY on a hill the engine
            // cannot hold, which a clamp after each term would hide.
            //
            // The TRACTION LIMIT is applied to the thrust, not to the total: it is a ceiling on what the
            // contact patch can pass, so it belongs before gravity's slope pull is added. That ordering is
            // what makes a slope too steep for the tires read as "wheels spinning, vehicle not climbing"
            // instead of "vehicle climbing anyway" - see applyTractionLimit.
            forward += this.applyTractionLimit(this.forwardDriveAccel(), gradeAccel) * DT;
            forward = this.applyGrade(forward, gradeAccel);
        } else if (s) {
            forward -= this.brakeAccel() * DT;
            if (forward < 0.0) {
                forward = 0.0; // brake to a stop
            }
            forward = this.applyGrade(forward, gradeAccel);
            // Stopped (or nearly) while still holding S -> engage reverse (drift/recover cleared).
            if (this.speed < REVERSE_ENTER_SPEED) {
                this.reversing = true;
                this.drifting = false;
                this.recovering = false;
                this.slip = 0.0;
            }
        } else {
            forward -= this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * DT;
            if (forward < 0.0) {
                forward = 0.0;
            }
            forward = this.applyGrade(forward, gradeAccel);
        }
        // Nothing is driving the wheels this tick, so they cannot be spinning against a demand. Cleared
        // here rather than inside applyTractionLimit (which is only reached on the two drive branches) so
        // that lifting off the throttle always ends the effect immediately.
        if (!w && !(this.reversing && s)) {
            this.wheelSpin = false;
        }
        return forward;
    }

    // Slope resistance for the ground under the wheels, m/s^2. The sign is on the GRADE: positive
    // means the ground rises in the forward direction, i.e. gravity has a component towards the
    // vehicle's REAR. Zero until the first tilt measurement and on the flat - see GradePhysics.
    private double gradeResistance() {
        if (!this.terrainPitchValid) {
            return 0.0;
        }
        return GradePhysics.resistance(this.terrainPitch, this.gripLimit(), this.mass);
    }

    // Apply gravity's slope component to the forward component.
    //
    // `gradeAccel` is positive when the ground RISES towards the front, so gravity pulls the vehicle
    // backwards. That is a LOSS when moving forward and a GAIN when moving backwards (rolling down a
    // hill in reverse), so it is added with the sign of the slope and independently of `forward`.
    // Treating it as "always oppose the motion" would be wrong: on a downhill the slope is helping
    // and must be able to accelerate the vehicle, which is also why GradePhysics returns a SIGNED
    // value rather than a magnitude.
    //
    // The slope may cancel the forward component but never REVERSE it. `speed` is rebuilt as
    // sqrt(forward^2 + lateral^2), i.e. it is UNSIGNED, with the direction carried separately by
    // velocityYaw - so letting this go negative would give a vehicle pointed UP the hill a positive
    // speed and send it driving BACKWARDS down it. That is both wrong and a trap: the slope would
    // silently reverse the controls at the crest. Instead the result is held at a standstill.
    //
    // Consequence, deliberately accepted: a vehicle left unattended on a slope does not roll down it.
    // Modelling that properly needs the roll direction to become a first-class part of the motion
    // model - the heading would have to be allowed to flip, or a separate rolling state tracked -
    // which is a change to the whole longitudinal model rather than to this feature.
    private double applyGrade(double forward, double gradeAccel) {
        if (gradeAccel == 0.0 || forward == 0.0) {
            // Standing still: the slope alone may not start the vehicle moving. See the note above -
            // this is what keeps the "no rolling backwards" rule true even where the caller has just
            // clamped the forward component to zero (coasting to a stop, or braking to a stop).
            return forward;
        }
        double applied = forward - gradeAccel * DT;
        // Sign flip = gravity overwhelmed whatever was driving the vehicle. Hold it there.
        if (forward > 0.0 ? applied < 0.0 : applied > 0.0) {
            return 0.0;
        }
        return applied;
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
            // The handbrake keeps the rear sliding: it can only scrub a fraction of the lateral grip a
            // rolling tire would, so the slide is carried instead of being wiped out at braking rate.
            double latDecay = this.brakeAccel()
                    * (this.handbrake ? HANDBRAKE_LATERAL_GRIP : 1.0) * DT;
            if (Math.abs(lateral) <= latDecay) {
                lateral = 0.0;
            } else {
                lateral -= Math.copySign(latDecay, lateral);
            }
        } else if (!this.recovering && !this.wallSliding) {
            // Gripped, but the tires can still only supply `maxLateralG` of cornering force: bleed the
            // lateral velocity off at that limit instead of snapping it to zero. Without this, a vehicle
            // that rotated its chassis mid-air lands with a large slide and the velocity would SNAP to
            // the new facing in one tick - it must slide out (limited lateral G) instead.
            double maxDelta = Math.max(0.0, this.gripLimit() * GRAVITY * DT);
            if (Math.abs(lateral) <= maxDelta) {
                lateral = 0.0;
            } else {
                lateral -= Math.copySign(maxDelta, lateral);
            }
        }
        return lateral;
    }

    // Rebuild speed + velocity direction from the forward/lateral components.
    private void rebuildVelocity(double forward, double lateral) {
        this.speed = Math.sqrt(forward * forward + lateral * lateral);
        // The clamp is per DIRECTION. In reverse the cap must be the reverse gear's redline speed, not
        // the forward top speed - otherwise the ratio-derived reverse limit (30 km/h by default) would
        // be overridden by the forward one and the vehicle could reverse all the way to its top speed
        // (docs/powertrain.md §2.6).
        double cap = this.reversing ? Math.min(this.getMaxSpeed(), this.reverseMaxSpeed()) : this.getMaxSpeed();
        if (this.speed > cap) {
            this.speed = cap;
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
        this.entityData.set(RPM, (float) this.displayRpm);
        this.entityData.set(GEAR, this.gearForDisplay());
        this.entityData.set(BOOST, (float) this.boost);
        this.entityData.set(THROTTLE, (float) this.throttleLevel);
    }

    // The gear code the HUD/sync uses: -1 reverse, 0 neutral (stopped, not reversing), else 1..N.
    private int gearForDisplay() {
        if (this.powertrain == null) {
            return this.reversing ? -1 : 0; // no drivetrain: no gears to report (HUD keeps its R/D/N)
        }
        if (this.reversing) {
            return -1;
        }
        return this.speed < 0.5 ? 0 : this.gear;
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

    // Running drop height for the current airtime, from the highest point reached. Called right after move()
    // so it sees the real displacement, and before this tick's verticalCollisionBelow handling.
    //
    // The PEAK is tracked rather than the sum of downward movement so that a descent which clips a ledge on
    // the way down still reports the full drop instead of measuring only from the ledge.
    //
    // The drop is a MAXIMUM since the peak, NOT a sum of the per-tick falls, and that distinction is the
    // whole correctness of this method: the peak stays put for the entire descent, so once the vehicle is
    // 5 blocks below it, the drop measured from it is 5 - and summing that each tick counted the same 5
    // blocks over and over, growing quadratically in the number of ticks. Measured: a 3-block drop reported
    // 19.3 blocks, which would have made every landing "hurt". A running max cannot do that, and it is also
    // immune to a mid-air climb (the max is simply not exceeded) without needing to re-anchor.
    private void trackFallDistance() {
        double y = this.getY();
        if (this.verticalCollisionBelow) {
            // Landed THIS tick: onLanded (below in runPhysicsAndMove) reads fallDistance and clears it. The
            // height of the landing frame itself is included, because that is the drop actually travelled.
            if (!Double.isNaN(this.fallPeakY)) {
                this.fallDistance = Math.max(this.fallDistance, this.fallPeakY - y);
            }
            return;
        }
        if (Double.isNaN(this.fallPeakY) || y > this.fallPeakY) {
            // First frame of an airtime, or still climbing: this is the new high point, so nothing has been
            // dropped from it yet. Reset rather than max, because the previous peak is no longer the reference.
            this.fallPeakY = y;
            this.fallDistance = 0.0;
            return;
        }
        this.fallDistance = Math.max(this.fallDistance, this.fallPeakY - y);
    }

    // --- Wall collision (see docs/physics.md §6) ---
    // A wall is any obstacle taller than maxUpStep (= 2 blocks) that the vehicle cannot climb.
    // move() reports it via horizontalCollision. Response: zero the velocity component into the
    // wall (keep the parallel one) so the vehicle slides along the wall instead of stopping dead
    // or jittering into it.

    // Called after move() when horizontalCollision: work out which side(s) the vehicle was stopped on
    // (a side is blocked when less of the intended displacement was achieved than asked for) and store
    // wallSideX/Z (+1/-1). Returns whether anything blocked. Reused by the wall slide and the block
    // smashing probe. intended is the horizontal displacement that was attempted.
    private boolean computeWallSides(Vec3 intended, double movedX, double movedZ) {
        boolean blockX = intended.x != 0.0 && Math.abs(movedX) < Math.abs(intended.x) - 1.0e-4;
        boolean blockZ = intended.z != 0.0 && Math.abs(movedZ) < Math.abs(intended.z) - 1.0e-4;
        this.wallSideX = blockX ? (intended.x > 0.0 ? 1 : -1) : 0;
        this.wallSideZ = blockZ ? (intended.z > 0.0 ? 1 : -1) : 0;
        return blockX || blockZ;
    }

    // The hardest block breakable at the current speed (unchanged linear curve): 0 below 10 km/h, rising
    // to BREAK_HARDNESS_MAX at 14 km/h, capped there. (Logs are handled as a separate special case.)
    private double breakHardnessLimit() {
        double kmh = this.speed * 3.6;
        double t = Mth.clamp((kmh - BREAK_SPEED_MIN_KMH) / (BREAK_SPEED_FULL_KMH - BREAK_SPEED_MIN_KMH), 0.0, 1.0);
        return t * BREAK_HARDNESS_MAX;
    }

    // Smash the blocks the vehicle's ACTUAL HULL passes through (docs: obb layer, block damage). Every
    // resolved OBB is swept by `sweep` - this tick's intended displacement, plus a little extra upward
    // for a ceiling hit - and every solid block the hull overlaps on the way is destroyed. So the
    // vehicle damages what its bumper / turret / wheels really touch, not the vanilla 2x2.2 collision
    // box that still decides where it is stopped. Called BEFORE move() (so a cleared path lets the
    // vehicle drive on through instead of being halted by a block it is about to destroy), and again
    // after an upward hit, whose roof blocks are only known then.
    //
    // `climbBand` additionally clears the block layer just above the hull along the same path (the OBB
    // form of the old breakOverheadForClimb) - but only when that band really meets a solid block, so
    // the vehicle does not shave every ceiling it merely drives under. Both sweeps feed ONE target list,
    // and the regions overlap, so collecting into a single list is what stops the same block being
    // destroyed twice. Destroying costs no speed (see BREAK_SPEED_MIN_KMH's note).
    //
    // The swept-hull test is exact: sweeping the box forward by `sweep` equals sweeping the block
    // BACKWARD by it, so the box is SAT-tested against the block's AABB expanded along the sweep (both
    // are convex, so their union along a segment is the Minkowski sum). Blocks too hard for the current
    // speed and unbreakable ones are SKIPPED: they neither break nor disable the rest of the smash, so
    // a lone bedrock in the sweep no longer aborts the whole impact. Destroying is server-authoritative;
    // both sides pay the speed cost, so the driver's prediction agrees.
    private boolean smashBlocksWithObbs(Vec3 sweep, boolean climbBand) {
        List<OrientedBox> boxes = this.buildObbs(this.getYRot(), this.visualPitch, this.visualRoll);
        if (boxes.isEmpty()) {
            return false;
        }
        double limit = this.breakHardnessLimit(); // 0 below 10 km/h; leaves ignore it (see collectBreakable)
        Set<BlockPos> targets = new LinkedHashSet<>();
        // Climb band (the OBB form of the old breakOverheadForClimb): one block layer above the hull,
        // along the same path. Those are exactly the cells that stop a step-up, so clearing them lets
        // the vehicle climb what it drives into (a 3-high wall loses its top block, becomes climbable,
        // the vehicle rises, and the next tick repeats). Collected into its own list first so it can be
        // dropped wholesale unless the band really meets something solid - otherwise the vehicle would
        // shave every ceiling it merely drives under.
        if (climbBand) {
            Set<BlockPos> band = new LinkedHashSet<>();
            Vec3 bandSweep = new Vec3(sweep.x, ROOF_BAND_SWEEP, sweep.z);
            boolean bandSolid = false;
            for (OrientedBox box : boxes) {
                bandSolid |= this.collectSwept(box, bandSweep, limit, band);
            }
            if (bandSolid) {
                targets.addAll(band);
            }
        }
        for (OrientedBox box : boxes) {
            this.collectSwept(box, sweep, limit, targets);
        }
        if (targets.isEmpty()) {
            return false; // nothing breakable in the hull's path (or nothing solid was touched at all)
        }
        Player breaker = this.getControllingPassenger() instanceof Player p ? p : null;
        for (BlockPos pos : targets) {
            if (!this.level().isClientSide) {
                BlockState state = this.level().getBlockState(pos);
                if (breaker != null) {
                    // Respect spawn protection / claim mods that veto interaction or the break event. A
                    // vehicle is not a free pass to destroy protected blocks.
                    if (!this.level().mayInteract(breaker, pos)) {
                        continue;
                    }
                    BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(this.level(), pos, state, breaker);
                    if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                        continue;
                    }
                }
                this.level().destroyBlock(pos, false); // server-authoritative; plays the break particles
            }
        }
        return true;
    }

    // Broadphase box for the swept hull: the smallest AABB around the box's 8 corners, expanded by the
    // sweep. Built from the corners rather than OrientedBox.enclosing() so the candidate set is exact for
    // the tilted box (and does not depend on a separate helper staying in sync with the corner math).
    private static AABB sweptCandidate(OrientedBox box, Vec3 sweep) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            Vec3 c = box.corner(i);
            minX = Math.min(minX, c.x);
            minY = Math.min(minY, c.y);
            minZ = Math.min(minZ, c.z);
            maxX = Math.max(maxX, c.x);
            maxY = Math.max(maxY, c.y);
            maxZ = Math.max(maxZ, c.z);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ)
                .expandTowards(sweep.x, sweep.y, sweep.z).inflate(SWEEP_EPS);
    }

    // Sweep one hull box by `sweep`, adding every destroyable block it passes through to `targets`.
    // Returns true when the swept volume met ANY solid block at all - the caller uses that to decide
    // whether a climb band is real (see smashBlocksWithObbs).
    private boolean collectSwept(OrientedBox box, Vec3 sweep, double limit, Set<BlockPos> targets) {
        boolean solid = false;
        AABB area = sweptCandidate(box, sweep);
        for (int y = Mth.floor(area.minY); y <= Mth.floor(area.maxY); y++) {
            for (int x = Mth.floor(area.minX); x <= Mth.floor(area.maxX); x++) {
                for (int z = Mth.floor(area.minZ); z <= Mth.floor(area.maxZ); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    AABB block = new AABB(x, y, z, x + 1.0, y + 1.0, z + 1.0);
                    if (!area.intersects(block)) {
                        continue; // outside the swept hull's broadphase box
                    }
                    // The sweep expands the block; SWEEP_EPS also lets a hull resting exactly flush
                    // against a vertical face count as touching it.
                    if (box.pushOutAabb(block.expandTowards(sweep.x, sweep.y, sweep.z)
                            .inflate(SWEEP_EPS, 0.0, SWEEP_EPS)) == null) {
                        continue;
                    }
                    solid |= this.collectBreakable(pos, limit, targets);
                }
            }
        }
        return solid;
    }

    // Add `pos` to `out` if it holds a block the vehicle can destroy at the current speed, and return
    // whether the cell holds a solid block at all. Blocks that are too hard, or unbreakable (hardness
    // < 0, e.g. bedrock), are simply SKIPPED: they are left standing (so they still act as a wall for
    // the vanilla collision box) without cancelling the rest of the smash.
    private boolean collectBreakable(BlockPos pos, double limit, Set<BlockPos> out) {
        BlockState state = this.level().getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) {
            return false; // nothing blocking here
        }
        if (out.contains(pos)) {
            return true; // already queued (two hulls overlap); still solid
        }
        float hardness = state.getDestroySpeed(this.level(), pos);
        if (hardness < 0.0f) {
            return true; // unbreakable (bedrock etc.): still a solid block
        }
        // Special cases (the hardness curve itself stays the plain 10->14 km/h linear ramp):
        //  - leaves break at ANY speed (no threshold - the vehicle brushes through foliage);
        //  - logs break once the vehicle is at/above BREAK_LOG_SPEED_KMH.
        boolean leaves = state.is(BlockTags.LEAVES);
        boolean logAtSpeed = state.is(BlockTags.LOGS) && this.speed * 3.6 >= BREAK_LOG_SPEED_KMH;
        if (hardness > limit && !leaves && !logAtSpeed) {
            return true; // solid, just too hard at this speed
        }
        out.add(pos);
        return true;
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
        double y = this.getY() + 1.0; // mid-height of the box (see the collision-box block)
        if (this.wallSideX != 0) {
            double px = this.getX() + this.wallSideX * (this.boxWidth / 2.0 + 0.1);
            BlockState state = this.level().getBlockState(BlockPos.containing(px, y, this.getZ()));
            if (!state.isAir() && !state.canBeReplaced()) {
                return true;
            }
        }
        if (this.wallSideZ != 0) {
            double pz = this.getZ() + this.wallSideZ * (this.boxWidth / 2.0 + 0.1);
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
            this.kickProgress = 0.0;
            // A new kick restarts from zero on purpose (a fresh hit snaps the view out from neutral rather
            // than layering a second kick on the first), so the interpolation baseline must restart with it -
            // leaving the old progress here would sweep the offset BACKWARD through the peak on the next
            // frame before the new kick began.
            this.prevKickTicks = 0;
        }
        this.prevHealthClient = hp;
        if (this.kickTicks < KICK_TOTAL_TICKS) {
            this.prevKickTicks = this.kickTicks;
            this.kickTicks++;
            // The animation's own clock, tick-aligned with the interpolation pair above. It is a SEPARATE
            // field because it has to keep counting past KICK_TOTAL_TICKS - see kickCurve.
            this.kickProgress += 1.0;
        }

        // Wheel spin angle = distance travelled / wheel radius. Bounded to one revolution so the
        // accumulated float never loses precision.
        //
        // While the tires SLIP the wheels are not rolling the vehicle along, they are spinning against it -
        // and at a standstill that is the only thing there is to see, so the rate is driven by a fixed
        // visual multiple rather than by road speed (which is ~0 exactly when this matters). `prevWheelSpin`
        // is carried so the renderer can tell "the wheels are driven at all" and show a stationary vehicle
        // on a slope as straining rather than dead.
        this.prevWheelAngle = this.wheelAngle;
        this.prevWheelSpin = this.getWheelSpin();
        double animSpeed = this.isControlledByLocalInstance() ? this.speed : this.entityData.get(SPEED);
        double spinSign = this.isReversing() ? -1.0 : 1.0; // wheels roll backward in reverse
        if (this.trackPhysics) {
            // Differential drive: each side rolls at its own speed. The driver's client has the real
            // yaw rate; a REMOTE client reconstructs it from the synced lateral G (it never runs the
            // physics), which is enough for the tracks to differ while the hull turns.
            this.prevTrackAngleLeft = this.trackAngleLeft;
            this.prevTrackAngleRight = this.trackAngleRight;
            double signedSpeed = spinSign * Math.abs(animSpeed);
            double omega;
            if (this.isControlledByLocalInstance()) {
                omega = this.yawRate;
            } else {
                double v = Math.max(0.6, Math.abs(animSpeed));
                omega = this.entityData.get(LAT_G) * GRAVITY / v;
            }
            double half = this.trackGauge * 0.5;
            // The model's "left" bone group is mirrored in world space (the renderer turns the geo 180
            // degrees), so it is the OUTSIDE track on a left (A) turn and runs faster: omega < 0 there.
            this.trackAngleLeft = (float) (this.trackAngleLeft
                    + (signedSpeed - omega * half) * DT / this.visualWheelRadius);
            this.trackAngleRight = (float) (this.trackAngleRight
                    + (signedSpeed + omega * half) * DT / this.visualWheelRadius);
        } else if (this.getWheelSpin()) {
            // The wheel is turning at the rate the DRIVETRAIN is asking for, which is exactly the road speed
            // it would be rolling at if it had grip. That is physically what the tread is doing, and on a
            // slope it is the whole point: the wheel turns, the vehicle does not.
            this.wheelAngle = (float) (this.wheelAngle
                    + this.getWheelSpinRate() * SLIP_WHEEL_VISUAL_SCALE * DT / this.visualWheelRadius);
        } else if (animSpeed > 1.0e-3) {
            // No modulo: keep the accumulated angle unbounded so reverse is smooth; getWheelAngle
            // unwraps the per-frame interpolation.
            this.wheelAngle = (float) (this.wheelAngle + spinSign * animSpeed * DT / this.visualWheelRadius);
        }

        // Remote/parked vehicles never run the physics, so track the synced steer here (the local
        // driver's steerAngle is updated inside updatePhysics -> runPhysicsAndMove earlier in tick).
        if (!this.isControlledByLocalInstance()) {
            this.prevSteerAngle = this.steerAngle;
            this.steerAngle = this.entityData.get(STEER);
        }

        // Turret aim: copy the server-synced PER-STATION angles so the renderer can interpolate each
        // mount on its own (updateTurretState on the server; single-player reads them with no extra
        // latency). The payload rides in WEAPON_SELECTION - see updateTurretState - because this class
        // may not define another SynchedEntityData value.
        CompoundTag aimSync = this.entityData.get(WEAPON_SELECTION);
        for (WeaponMount mount : this.getWeaponMounts()) {
            int slot = mount.slotIndex();
            float yaw = aimSync.getFloat("y" + slot);
            float pitch = aimSync.getFloat("p" + slot);
            float[] cur = this.stationAimCur.get(slot);
            if (cur == null) {
                this.stationAimPrev.put(slot, new float[]{yaw, pitch}); // first sight: no lerp from 0
            } else {
                this.stationAimPrev.put(slot, cur);
            }
            this.stationAimCur.put(slot, new float[]{yaw, pitch});
        }
    }

    // World position of the i-th wheel locator, rotated by the current heading. Used by both the terrain
    // tilt and the drift tire smoke. Locators are data-driven per chassis (see BaseVehicleData).
    private Vec3 wheelLocatorPos(int i) {
        double yawRad = Math.toRadians(this.getYRot());
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad); // vehicle forward (+local z)
        double rgtX = Math.cos(yawRad),  rgtZ = Math.sin(yawRad); // vehicle right (+local x)
        Vec3 local = this.wheelLocators.get(Math.max(0, Math.min(this.wheelLocators.size() - 1, i)));
        return new Vec3(this.getX() + rgtX * local.x + fwdX * local.z, this.getY() + local.y,
                this.getZ() + rgtZ * local.x + fwdZ * local.z);
    }

    // Server-side only: emit vanilla campfire smoke particles at the 4 wheel locators while
    // drifting, so the driver and nearby players see the rear kicking out. Called from
    // runPhysicsAndMove when drifting. Particle count scales with the drift slide angle: no smoke
    // at ~0 slide, up to 4 per wheel at 45°+.
    private void spawnTireSmoke() {
        double slide = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
        int count = (int) Math.round(Mth.clamp(slide / 45.0 * 4.0, 0.0, 4.0));
        // A straight-line handbrake lock-up has ~0 slide angle but the rear tires are still scrubbing,
        // so it keeps a minimum plume instead of falling through the slide-scaled count.
        if (this.handbrake) {
            count = Math.max(count, HANDBRAKE_SMOKE_COUNT);
        }
        if (count <= 0) {
            return;
        }
        this.spawnTireSmoke(count);
    }

    // The same particles at a fixed count, for wheel slip (which has no slide angle to scale by).
    private void spawnTireSmoke(int count) {
        if (count <= 0 || this.tickCount % 2 != 0) {
            return; // halve the particle packet rate; the plume is still continuous at 10 Hz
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
        double px = this.getX() + this.wallSideX * (this.boxWidth / 2.0);
        double pz = this.getZ() + this.wallSideZ * (this.boxWidth / 2.0);
        ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA, px, this.getY() + 0.4, pz, count, 0.3, 0.3, 0.3, 0.12);
    }

    // --- Crash repair (falls + wall hits heal back, battle damage does not) ------------------------
    // `repairPool` is the part of the lost HP that came from FALLS and COLLISIONS and has not healed back
    // yet. Attack damage (bullets, explosions, melee) never enters it, so a shot-up vehicle stays shot up
    // while a tank that merely scraped a wall recovers on its own. Heals 1 HP per 20 ticks (0.05 HP/tick),
    // capped by the pool and by max HP, and only on the server (HP is synced from there).
    private static final float REPAIR_HP_PER_TICK = 0.05f; // 1 HP per 20 ticks (one second)
    private float repairPool;
    private float repairAccum;

    // Apply damage that will heal back: HP drops now, and the amount is banked for updateRepair.
    private void damageRecoverably(float amount) {
        if (amount <= 0.0f) {
            return;
        }
        // Same reason as hurt(): never bank damage against an unresolved hull (see hurt).
        this.getResolvedVehicle();
        float healthBefore = this.health;
        this.setHealth(this.health - amount);
        this.repairPool += amount;
        // A crash counts as CORE damage for the malfunction roll, exactly like a shell (see onCoreDamage).
        this.onCoreDamage(amount, healthBefore);
    }

    // Server-only, once per tick: give the banked crash damage back at REPAIR_HP_PER_TICK.
    private void updateRepair() {
        if (this.level().isClientSide || this.repairPool <= 0.0f || this.isWrecked()) {
            return; // ...and a burnt-out hulk does not heal itself back
        }
        float missing = this.maxHealth - this.health;
        if (missing <= 0.0f) {
            return; // already whole: nothing left to give back this tick
        }
        this.repairAccum += REPAIR_HP_PER_TICK;
        float heal = Math.min(this.repairAccum, Math.min(this.repairPool, missing));
        if (heal <= 0.0f) {
            return;
        }
        this.repairAccum -= heal;
        this.repairPool -= heal;
        this.setHealth(this.health + heal);
    }

    // Collision damage: HP lost scales with the impact speed (none below the threshold). The vehicle
    // has no damage resistance (full damage), and hurt() returning false blocks knockback.
    //
    // Crash damage is REPAIRABLE: it is banked in `repairPool` and healed back over time (see updateRepair),
    // unlike attack damage, which is permanent until the vehicle is repaired by hand.
    private void applyCollisionDamage(double impactSpeed) {
        if (impactSpeed < COLLISION_DAMAGE_THRESHOLD) {
            return;
        }
        double damage = (impactSpeed - COLLISION_DAMAGE_THRESHOLD) * COLLISION_DAMAGE_COEFF;
        this.damageRecoverably((float) damage);
    }

    // --- Landing (fall damage + the `fall` one-shot) ---

    // Fall damage below this impact speed is ignored, exactly like the wall-collision threshold above. It is
    // a fall of roughly a block and a half, so ordinary driving over hills never chips the hull.
    private static final double FALL_DAMAGE_THRESHOLD = 6.0; // m/s
    // Damage is quadratic in the impact speed because the ENERGY a landing has to absorb goes with v^2, not
    // v - which is what makes a gentle drop harmless and a long one genuinely expensive. Wall collisions use
    // a linear term instead (scraping a wall at speed is not a fall), so the two read differently.
    private static final double FALL_DAMAGE_COEFF = 0.12;
    // A drop has to be at least this tall before it can hurt at all. 3 blocks is vanilla's own fall-damage
    // threshold (Entity.causeFallDamage ignores anything up to and including 3.0), so this is the height at
    // which a landing starts to matter rather than a new tuning choice.
    //
    // WHY A HEIGHT AND NOT A SPEED: impact speed is only an INDIRECT measure of the drop, and a poor one -
    // the fall is capped at MAX_FALL_SPEED (15 m/s, reached after about 11 blocks) so speed saturates while
    // the drop keeps growing, and the 20 Hz integration makes the last tick's speed depend on where the
    // landing happened to fall between ticks. The distance fallen is what the fiction - and vanilla - use, so
    // that is what the gate is expressed in. `fallDistance` is accumulated from the same displacement the
    // entity actually moved, so it needs no second simulation.
    public static final double FALL_DAMAGE_MIN_BLOCKS = 3.0;

    // The most recent landing, as the sound system needs it: whether it actually COST the hull health, and
    // the impact speed (used only to pitch the one-shot).
    public record Landing(boolean hurt, double impactSpeed) {
    }

    private double lastLandingSpeed;
    private boolean lastLandingHurt;

    // Height of the highest point of the current airtime, and the greatest drop measured from it so far.
    private double fallPeakY = Double.NaN;
    private double fallDistance;

    // Whether the vehicle was already resting on ground below at the START of this tick. Used to fire the
    // landing ONCE per landing rather than once per tick spent standing - see runPhysicsAndMove.
    private boolean wasOnGroundBelow;

    private void onLanded(double impactSpeed) {
        this.lastLandingSpeed = impactSpeed;
        // Whether this landing costs HP. This is the ONLY gate: a drop that is too short or too slow does not
        // hurt, and therefore does not speak either (the `fall` one-shot reads this flag).
        boolean hurts = impactSpeed >= FALL_DAMAGE_THRESHOLD
                && this.fallDistance > FALL_DAMAGE_MIN_BLOCKS;
        this.lastLandingHurt = hurts;
        this.fallDistance = 0.0;
        this.fallPeakY = Double.NaN;
        if (!hurts) {
            return;
        }
        // Damage is server-authoritative and applied once, on landing. The flag above is computed on BOTH
        // sides (it depends only on the fall), which is what lets the client sound follow the damage without
        // being able to read it.
        if (!this.level().isClientSide) {
            double damage = FALL_DAMAGE_COEFF * (impactSpeed - FALL_DAMAGE_THRESHOLD)
                    * (impactSpeed - FALL_DAMAGE_THRESHOLD);
            // Landing damage is REPAIRABLE too (see updateRepair).
            this.damageRecoverably((float) damage);
            PacketDistributor.sendToPlayersTrackingEntity(this, new VehicleImpactEventPayload(
                    this.getId(), true, true, impactSpeed));
        }
    }

    // Consumes the landing event. The sound system is the only consumer, so a plain take-and-clear keeps it
    // one-shot. `hurt` is carried alongside the speed so the client knows whether this landing cost anything
    // - it must NOT read HEALTH for that, because collision damage moves the same number.
    public Landing consumeLanding() {
        Landing landing = new Landing(this.lastLandingHurt, this.lastLandingSpeed);
        this.lastLandingSpeed = 0.0;
        this.lastLandingHurt = false;
        return landing;
    }

    // The wall hit that started the current collision, as the sound system needs it: whether it actually
    // COST the hull health, and the impact speed (used only to pitch the one-shot).
    public record Impact(boolean hurt, double impactSpeed) {
    }

    private double lastImpactSpeed;
    private boolean lastImpactHurt;

    // Consumes the wall-impact event. Both flags are set together on the collision's rising edge, so the
    // sound can never see one without the other.
    public Impact consumeImpact() {
        Impact impact = new Impact(this.lastImpactHurt, this.lastImpactSpeed);
        this.lastImpactSpeed = 0.0;
        this.lastImpactHurt = false;
        return impact;
    }

    // Whether the tires have lost grip and are sliding. Read by the client's vehicle sound system for the
    // skid squeal; the flag is derived per tick on both sides (see updateSlipAndDrift).
    public boolean isDrifting() {
        return this.drifting;
    }

    // Whether the vehicle is scraping along a wall (the other case that squeals).
    public boolean isWallSliding() {
        return this.wallSliding;
    }

    // Server-side only: damaged-vehicle effects from the engine, scaled by HP - grey campfire smoke
    // below 50% HP, black smoke below 30%, lava bursts below 25%; each thicker as HP drops.
    private void spawnDamageEffects() {
        if (this.tickCount % 2 != 0) {
            return; // every other tick keeps the combined effect moderate
        }
        double hpRatio = this.maxHealth > 0.0f ? this.health / this.maxHealth : 0.0;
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
        if (this.speed < 3.0 || this.tickCount % 2 != 0) {
            return; // creeping/parked: no dust; also halve the per-tick particle packet rate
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
    // and derive the visual pitch/roll from the height differences, smoothed over time. Runs on BOTH
    // sides since the OBB layer joined: clients feed the rendered tilt (docs/m12-animation.md) and the
    // OBB orientation, the server feeds its authoritative copy of the same for its own OBBs - so the
    // boxes pitch and roll with the body exactly like the model on screen.
    private void updateVisualTilt() {
        double yawRad = Math.toRadians(this.getYRot());
        double fwdX = -Math.sin(yawRad), fwdZ = Math.cos(yawRad); // vehicle forward (+local z)
        double rgtX = Math.cos(yawRad),  rgtZ = Math.sin(yawRad); // vehicle right (+local x)

        // Data-driven locators: front wheels ahead of center (+z = forward), rear behind.
        double[] h = new double[4];
        for (int i = 0; i < 4; i++) {
            Vec3 local = this.wheelLocators.get(Math.min(i, this.wheelLocators.size() - 1));
            double wx = this.getX() + rgtX * local.x + fwdX * local.z;
            double wz = this.getZ() + rgtZ * local.x + fwdZ * local.z;
            h[i] = this.groundHeightAt(wx, wz);
        }
        double frontAvg = (h[0] + h[1]) * 0.5;
        double rearAvg = (h[2] + h[3]) * 0.5;
        double leftAvg = (h[0] + h[2]) * 0.5;
        double rightAvg = (h[1] + h[3]) * 0.5;

        double terrainPitch = Math.toDegrees(Math.atan2(frontAvg - rearAvg, this.wheelbase));
        double terrainRoll = Math.toDegrees(Math.atan2(leftAvg - rightAvg, this.track));

        // Hand the RAW slope to the physics before it is smoothed or mixed with body lean. The
        // physics consumes it on the NEXT tick (updateObbState runs after runPhysicsAndMove), which
        // is one tick of lag on a quantity that changes slowly - and being read on both sides from
        // the same call is what keeps prediction and authority identical.
        this.terrainPitch = terrainPitch;
        this.terrainRoll = terrainRoll;
        this.terrainPitchValid = true;

        // Add the 10°/g body lean from G-forces (cornering roll + accel/brake pitch). The local
        // driver uses its own predicted G values; remote/parked vehicles use the synced ones.
        double latG = this.isControlledByLocalInstance() ? this.signedLatG : this.entityData.get(LAT_G);
        double lonG = this.isControlledByLocalInstance() ? this.longG : this.entityData.get(LONG_G);
        double gDegPerG = this.tiltDegPerG();
        double gPitch = gDegPerG * lonG; // accel -> squat (nose up), brake -> dive (nose down)
        // High-CG motorcycle (`motorcycle center of gravity`): bank INTO the corner instead of the car's
        // outward body roll. Terrain roll stays as-is (the wheels still follow the ground).
        double gRoll = gDegPerG * latG * (this.motorcycleCenterOfGravity ? -1.0 : 1.0);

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

    // --- OBB layer (oriented bounding boxes; entity collision + damage detection only) ---

    // Rebuild the world-space OBBs from the resolved vehicle's authored defs and this tick's body
    // orientation, then push overlapping entities out. Runs at the END of tick() on both sides, after
    // this tick's movement (physics/placeholder) and after the client's visual update, so the boxes
    // track the final position, the yaw AND the terrain/G tilt (the same values the renderer uses, so
    // a pitched body has pitched boxes). A vehicle without obbs keeps this a no-op (empty list).
    private void updateObbState() {
        ResolvedVehicle v = this.resolveVehicle();
        boolean hasDefs = v != null && !v.obbs().isEmpty();
        // The tilt drives the rendered body and the rider cameras too, so every client physics vehicle
        // keeps updating it (obb or not); the server only needs the raycasts when there are obbs to
        // orient. A bare placeholder (no physics) skips them entirely.
        // A remote client has no physics to feed, so its four downward raycasts run at 10 Hz; the local
        // driver (prediction) and the server keep the full 20 Hz.
        boolean remoteClient = this.level().isClientSide && !this.isControlledByLocalInstance();
        boolean updateTilt = this.level().isClientSide
                ? (!remoteClient || this.tickCount % 2 == 0)
                : hasDefs;
        if (this.hasPhysics() && updateTilt) {
            this.updateVisualTilt();
        }
        if (!hasDefs) {
            this.worldObbs = List.of();
            return;
        }
        // Vehicle-vs-vehicle contact: resolve it FIRST, then build the boxes at the corrected pose (two
        // vehicles would otherwise drive straight through each other - they have no vanilla entity collision).
        this.worldObbs = List.copyOf(this.buildObbs(this.getYRot(), this.visualPitch, this.visualRoll));
        if (this.collideWithVehicles()) {
            this.worldObbs = List.copyOf(this.buildObbs(this.getYRot(), this.visualPitch, this.visualRoll));
        }
        this.collideEntitiesWithObbs();
    }

    // The resolved obbs as world boxes at the given body pose. Shared by the per-tick collider rebuild
    // (updateObbState, above) and the block-smash sweep (smashBlocksWithObbs), which runs mid-tick and
    // so needs the CURRENT yaw rather than the previous tick's stored worldObbs.
    private List<OrientedBox> buildObbs(float yaw, float pitch, float roll) {
        ResolvedVehicle v = this.resolveVehicle();
        List<ResolvedObb> defs = v == null ? List.of() : v.obbs();
        if (defs.isEmpty()) {
            return List.of();
        }
        Vec3 origin = this.position();
        // The joint angles come from the SYNCED data, not from curTurretYaw/curBarrelPitch: those are
        // only copied inside updateVisualState, which runs on the CLIENT only - reading them here would
        // leave the server's boxes unrotated while the client's wireframe turned. entityData holds this
        // tick's value on both sides (the server publishes it in updateTurretState, above).
        // Each jointed box follows ITS OWN station (ResolvedObb.stationIndex): the synced value only
        // describes the driven station, the other stations use their own per-station state.
        List<OrientedBox> boxes = new ArrayList<>(defs.size());
        for (ResolvedObb def : defs) {
            float turretYaw = 0.0f;
            float barrelPitch = 0.0f;
            if (def.stationIndex() >= 0) {
                float[] aim = this.stationAim(def.stationIndex());
                turretYaw = aim[0];
                barrelPitch = aim[1];
            }
            boxes.add(OrientedBox.of(def, origin, yaw, pitch, roll, turretYaw, barrelPitch));
        }
        return boxes;
    }

    // Aim of one station as the COLLIDERS need it (no partial-tick interpolation): the server keeps a
    // TurretAim per station; the client reads its per-station cache.
    private float[] stationAim(int stationIndex) {
        if (this.level().isClientSide) {
            return new float[]{this.getTurretYaw(stationIndex, 1.0f), this.getBarrelPitch(stationIndex, 1.0f)};
        }
        TurretAim aim = this.turretAims.get(stationIndex);
        return aim == null ? new float[]{0.0f, 0.0f} : new float[]{aim.yaw, aim.pitch};
    }

    // Whether this vehicle has any authored OBBs resolved (gates the OBB hit tests cheaply).
    public boolean hasObbs() {
        return !this.worldObbs.isEmpty();
    }

    // Nearest hit of the segment [from, to] against any of this vehicle's OBBs, or null. The returned
    // point lies ON the hull surface (or at `from` when the segment starts inside a box). Used by the
    // projectile hit tests (LargeCaliberBulletEntity.sweptHit) and the aim zeroing.
    public Vec3 obbRayClip(Vec3 from, Vec3 to) {
        Vec3 best = null;
        double bestT = Double.MAX_VALUE;
        for (OrientedBox box : this.worldObbs) {
            double t = box.clipRay(from, to);
            if (t >= 0.0 && t < bestT) {
                bestT = t;
                best = from.add(to.subtract(from).scale(t));
            }
        }
        return best;
    }

    // Impact of a ray/segment on THIS vehicle's OBBs, keeping WHICH box was hit: the world-box index lines
    // up with ResolvedVehicle.obbs(), so the caller can resolve the box's part and apply the armour model
    // (hitObb). Null when the segment misses every box.
    public record ObbClip(Vec3 point, int index, double t) {
    }

    @Nullable
    public ObbClip obbRayClipIndexed(Vec3 from, Vec3 to) {
        ObbClip best = null;
        for (int i = 0; i < this.worldObbs.size(); i++) {
            double t = this.worldObbs.get(i).clipRay(from, to);
            if (t >= 0.0 && (best == null || t < best.t())) {
                best = new ObbClip(from.add(to.subtract(from).scale(t)), i, t);
            }
        }
        return best;
    }

    // Entity collision: the OBB pass. Three behaviours, all shape-driven:
    //   1. STANDING - a living entity whose feet are at/just above an OBB's top surface is snapped
    //      onto it and flagged onGround, so it can walk across the hull and JUMP (vanilla's jump
    //      runs off the onGround flag; there is no rotated collision shape for the mover itself, so
    //      the vehicle plays ground itself, landing each tick and clearing fall damage).
    //   2. PUSH-OUT - anything overlapping a box is moved out along the minimal translation vector
    //      (SAT): players/mobs bump into the hull instead of walking through it, and a driving
    //      vehicle shoves what it hits aside.
    //   3. CRUSH - the same overlap also HURTS a living entity and LAUNCHES it with the vehicle's own
    //      velocity (see crushEntity / knockbackFromImpact). Both are server-side only, and neither
    //      applies to an entity merely STANDING on the hull: being carried on the roof is not being run
    //      over.
    // Runs on both sides: the server is authoritative for mobs (and its own view of players), each
    // client pushes/snap-stands what it simulates so the local player and the predicted vehicle agree
    // without waiting for a correction. Projectiles are excluded - they are hit-tested against the
    // same boxes in the damage path instead.
    private void collideEntitiesWithObbs() {
        if (this.worldObbs.isEmpty()) {
            return;
        }
        AABB broad = null;
        for (OrientedBox box : this.worldObbs) {
            broad = broad == null ? box.enclosing() : broad.minmax(box.enclosing());
        }
        broad = broad.inflate(0.5); // slack so fast movers are found before they are deep inside
        for (Entity e : this.level().getEntities(this, broad,
                e -> e.isAlive() && !e.isSpectator() && !(e instanceof Projectile) && !(e instanceof VehicleWheelEntity)
                        && e.getRootVehicle() != this)) { // riders sit where the seats put them
            if (e instanceof LivingEntity && this.standOnObbs(e)) {
                continue; // feet planted on the hull: the stand owns this entity this tick
            }
            if (this.pushEntityOutOfObbs(e)) {
                this.crushEntity(e);          // the hull really overlaps it (not just the broadphase slack)
                this.knockbackFromImpact(e);  // and it gets launched, at any speed
            }
        }
    }

    // --- Vehicle-vs-vehicle collision ----------------------------------------------------------------
    // Two vehicles do NOT collide through vanilla: `isPushable()` is false, and each one runs its own
    // integrator instead of Entity.move's entity collisions - so a pair used to drive straight through each
    // other. Each vehicle therefore resolves ITSELF against the other hulls: it is pushed out along the
    // shallowest horizontal axis (that hull's OBBs vs this hull's own vanilla collision box) and loses the
    // part of its velocity that drove it in, so it slides along the contact exactly like it slides along a
    // wall. Every vehicle does that in its own tick, which separates the pair symmetrically instead of each
    // side fighting the other's position - and the push is split by MASS, so a tank barely moves while a
    // jeep bounces off it.
    //
    // Crash damage is the WALL rule (applyCollisionDamage) driven by the RELATIVE impact speed, weighted by
    // the other hull's mass share, once per contact pair per VEHICLE_CONTACT_COOLDOWN ticks. Both vehicles
    // compute their own share, so a light vehicle ramming a heavy one is hurt far more than the reverse.
    // Server-authoritative for damage and the `crash` one-shot; the push itself also runs in the driver's
    // own prediction (remote copies follow the server, which would only fight the correction otherwise).
    private static final long VEHICLE_CONTACT_COOLDOWN = 4L; // ticks between two damage ticks of one pair
    private static final double MAX_CONTACT_PUSH = 0.6;     // blocks a single tick may separate a pair by
    private final Map<Integer, Long> lastVehicleContact = new HashMap<>();

    // Returns whether this hull was actually moved out of another one, so the caller can rebuild the boxes
    // at the corrected pose.
    private boolean collideWithVehicles() {
        if (this.getResolvedVehicle() == null) {
            return false; // nothing is authored: no hull to collide WITH and none of our own to collide
        }
        if (this.level().isClientSide && !this.isControlledByLocalInstance()) {
            return false; // a remote copy is moved by the server's stream; only the prediction resolves locally
        }
        AABB mine = this.getBoundingBox();
        // Broadphase SLACK: a hull reaches far beyond the vanilla collision box (an m12 is ~4.6 m long but its
        // AABB is 2.5 square), so a 1-block swell would miss two cars whose plating already overlaps. 4 blocks
        // covers the longest chassis in the pack; the exact test below is what decides contact.
        List<VehicleWheelEntity> others = this.level().getEntitiesOfClass(VehicleWheelEntity.class,
                mine.inflate(4.0),
                o -> o != this && o.isAlive() && !o.worldObbs.isEmpty());
        if (others.isEmpty()) {
            return false;
        }
        boolean moved = false;
        long now = this.level().getGameTime();
        for (VehicleWheelEntity other : others) {
            // Hull against HULL (not the coarse vanilla AABB): a long chassis then stops exactly at the
            // other one's plating instead of leaving a car-length gap between the bumpers.
            Vec3 push = null;
            for (OrientedBox myBox : this.worldObbs) {
                for (OrientedBox theirBox : other.worldObbs) {
                    Vec3 p = myBox.pushOutObb(theirBox);
                    if (p != null && (push == null || p.lengthSqr() > push.lengthSqr())) {
                        push = p; // deepest overlap wins; the next tick cleans up whatever remains
                    }
                }
            }
            if (push == null) {
                continue;
            }
            // Horizontal only: one hull never climbs another by pushing sideways, and a vertical push would
            // fight the ground contact. Overlap that is mostly vertical is left to the next tick.
            Vec3 flat = new Vec3(push.x, 0.0, push.z);
            if (flat.lengthSqr() < 1.0e-8) {
                continue;
            }
            double sumMass = Math.max(1.0e-3, this.mass + other.mass);
            Vec3 normal = flat.normalize(); // points from the other hull towards THIS one
            // Heavier hull moves less: this one takes exactly the other's mass share of the separation.
            Vec3 move = flat.scale(other.mass / sumMass);
            // One tick never corrects more than MAX_CONTACT_PUSH: a teleported/spawned overlap then separates
            // over a few ticks instead of snapping the hull across the screen.
            double length = Math.hypot(move.x, move.z);
            if (length > MAX_CONTACT_PUSH) {
                move = move.scale(MAX_CONTACT_PUSH / length);
            }
            this.setPos(this.getX() + move.x, this.getY(), this.getZ() + move.z);
            moved = true;
            this.absorbImpact(normal);
            // Impact feedback, on the rising edge of this PAIR (one bang, not one per tick while scraping).
            Long last = this.lastVehicleContact.get(other.getId());
            if (last != null && now - last < VEHICLE_CONTACT_COOLDOWN) {
                continue;
            }
            this.lastVehicleContact.put(other.getId(), now);
            double impact = this.relativeImpactSpeed(other, normal);
            if (impact < COLLISION_DAMAGE_THRESHOLD) {
                continue;
            }
            // Both hulls see this contact, so only the lower entity id speaks - otherwise every collision
            // would play the `crash` one-shot twice, out of phase.
            if (this.getId() < other.getId()) {
                this.lastImpactSpeed = impact;
                this.lastImpactHurt = true;
                PacketDistributor.sendToPlayersTrackingEntity(this, new VehicleImpactEventPayload(
                        this.getId(), false, true, impact));
            }
            if (!this.level().isClientSide) {
                this.spawnContactSparks(normal);
                // The other hull's mass share decides how hard THIS one was hit (a jeep vs a tank: ~2x).
                double effective = impact * (other.mass / sumMass) * 2.0;
                this.applyCollisionDamage(effective);
                // ...and the CREW takes that same hit through the ordinary core-damage pipeline, exactly like
                // a fall or a shell through the plate: struck face's armour first, then reliability, then a
                // split between everyone aboard (see hurtCrew / causeFallDamage).
                float coreDamage = (float) Math.max(0.0,
                        (effective - COLLISION_DAMAGE_THRESHOLD) * COLLISION_DAMAGE_COEFF);
                if (coreDamage > 0.0f) {
                    DamageSource crush = this.damageSources().source(HaloOmniMotive.VEHICLE_CRUSH_DAMAGE,
                            other, other.getControllingPassenger());
                    this.hurtCrew(crush, coreDamage, this.contactArmor(normal));
                }
            }
        }
        return moved;
    }

    // Armour VALUE of the plate this crash went through: the hull face pointing at the other vehicle. `normal`
    // points from that hull towards THIS one, so the struck face looks along -normal.
    private double contactArmor(Vec3 normal) {
        ResolvedVehicle v = this.getResolvedVehicle();
        if (v == null) {
            return 0.0;
        }
        double yaw = Math.toRadians(this.getYRot());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        // The pack's local frame is +x = right, +z = front (see OrientedBox), and this model's FORWARD is
        // (-sin, cos) in world space (the same convention travelVelocity uses).
        double dx = -normal.x;
        double dz = -normal.z;
        double front = dx * -sin + dz * cos;
        double right = dx * cos + dz * sin;
        ArmorSet.Face face;
        if (Math.abs(right) >= Math.abs(front)) {
            face = right >= 0.0 ? ArmorSet.Face.RIGHT : ArmorSet.Face.LEFT;
        } else {
            face = front >= 0.0 ? ArmorSet.Face.FRONT : ArmorSet.Face.REAR;
        }
        return v.base().armor().av(face);
    }

    // World velocity of this hull (m/s) along its travel direction.
    private Vec3 travelVelocity() {
        double yaw = Math.toRadians(this.velocityYaw);
        return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw)).scale(this.speed);
    }

    // Relative speed at which the two hulls are closing, in m/s (0 when they are already separating).
    private double relativeImpactSpeed(VehicleWheelEntity other, Vec3 normal) {
        Vec3 closing = this.travelVelocity().subtract(other.travelVelocity());
        return Math.max(0.0, -closing.dot(normal));
    }

    // Remove the velocity component that drives this hull INTO the other one, keeping the tangential part -
    // the same response the wall slide gives, expressed on the drivetrain's own (speed, velocityYaw) pair.
    private void absorbImpact(Vec3 normal) {
        Vec3 velocity = this.travelVelocity();
        double into = -velocity.dot(normal);
        if (into <= 0.0) {
            return;
        }
        Vec3 rest = velocity.add(normal.scale(into));
        double magnitude = Math.hypot(rest.x, rest.z);
        if (magnitude < 1.0e-3) {
            this.speed = 0.0; // dead-on hit: the hull stops on the other one
            return;
        }
        this.velocityYaw = (float) Math.toDegrees(Math.atan2(-rest.x, rest.z));
        this.speed = magnitude;
    }

    // Contact sparks where the two hulls meet: lava-burst particles, exactly like a wall slam.
    private void spawnContactSparks(Vec3 normal) {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        double half = Math.max(0.4, this.getBbWidth() * 0.5);
        level.sendParticles(ParticleTypes.LAVA, this.getX() - normal.x * half, this.getY(0.5),
                this.getZ() - normal.z * half, 6, 0.25, 0.25, 0.25, 0.1);
    }

    // Impact knockback: the hull hitting a living entity launches it along the direction the vehicle is
    // travelling (velocityYaw - NOT the facing, which differs while drifting). Plain vanilla knockback(),
    // with nothing about the target's own motion overridden: knockback resistance and NeoForge's
    // cancellable LivingKnockBackEvent apply, and the ground-only upward pop stays capped at 0.4
    // blocks/tick. The sign follows vanilla's own projectile convention - LivingEntity.hurt passes the
    // NEGATED travel direction (`d0 = -projectile.calculateHorizontalHurtKnockbackDirection(...)`) -
    // because knockback() pushes along -normalize(x, z).
    //
    // UNITS: this.speed is in m/s, but knockback()'s strength and setDeltaMovement are in BLOCKS PER
    // TICK, so the impulse is speed * DT (the same conversion horizontalDisplacement uses), scaled by
    // IMPACT_KNOCKBACK_SCALE so the target actually outruns the vehicle. Passing the m/s value straight
    // through would be a 20x too strong launch.
    //
    // Server-only: mobs are server-authoritative, and knockback() syncs the velocity itself by setting
    // hasImpulse (Entity.setDeltaMovement does NOT) - so a client-side guess would fly then snap back.
    private void knockbackFromImpact(Entity e) {
        if (this.level().isClientSide || !(e instanceof LivingEntity living)) {
            return;
        }
        if (this.speed < 0.01) {
            return; // parked: nothing worth transferring
        }
        // Direction only - knockback() normalizes it; the magnitude comes from `strength` below.
        double yawRad = Math.toRadians(this.velocityYaw);
        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);
        living.knockback(this.speed * DT * IMPACT_KNOCKBACK_SCALE, -dirX, -dirZ);
    }

    // Crush damage: running the hull into a living entity hurts it, scaled by the vehicle's speed along
    // the curve in the constants above. Server-authoritative (the client's copy of this pass only pushes
    // and stands). The vehicle is the direct entity and its driver - when it has one - the cause, so the
    // death message and kill credit point at the driver.
    private void crushEntity(Entity e) {
        if (this.level().isClientSide || !(e instanceof LivingEntity living)) {
            return;
        }
        double kmh = this.speed * 3.6;
        if (kmh < CRUSH_SPEED_MIN_KMH) {
            return; // too slow to hurt anyone, however hard it feels
        }
        float damage = (float) (CRUSH_DAMAGE_AT_MIN_KMH + (kmh - CRUSH_SPEED_MIN_KMH) * CRUSH_DAMAGE_PER_KMH);
        DamageSource source = this.damageSources().source(
                HaloOmniMotive.VEHICLE_CRUSH_DAMAGE, this, this.getControllingPassenger());
        living.hurt(source, damage);
    }

    // Shulker-style standing, per entity: probe straight down from just above the feet. The first
    // hull face the probe enters from above is the stand surface at this (x,z) - boxes the probe
    // STARTS inside are skipped (you cannot stand "inside" a hull), so an entity wedged deep into
    // the side is left to the push-out instead of being yanked to a top it is nowhere near.
    private boolean standOnObbs(Entity e) {
        Vec3 vel = e.getDeltaMovement();
        if (vel.y > 0.01) {
            return false; // jumping/rising: never glue a mover back down
        }
        double feet = e.getBoundingBox().minY;
        double fallStep = Math.max(0.0, -vel.y) * DT;
        double probeTop = feet + 0.6;              // probe origin: above the feet...
        double probeRange = 0.6 + fallStep + 0.15; // ...down past the surface + this tick's fall
        Vec3 from = new Vec3(e.getX(), probeTop, e.getZ());
        Vec3 to = new Vec3(e.getX(), probeTop - probeRange, e.getZ());
        Double surfaceY = null;
        double bestT = Double.MAX_VALUE;
        for (OrientedBox box : this.worldObbs) {
            double t = box.clipRay(from, to);
            if (t > 1.0e-4 && t < bestT) { // t ~ 0 = started inside that box: not a stand surface
                bestT = t;
                surfaceY = from.y - t * probeRange;
            }
        }
        if (surfaceY == null) {
            return false;
        }
        double gap = feet - surfaceY; // >0 above the surface, <0 slightly sunk into it
        // Land when the feet are within this tick's fall of the surface (plus contact slack), or
        // already resting on it; deep-sunk feet belong to the push-out, not the stand.
        double contact = Math.max(0.2, fallStep + 0.1);
        if (gap > contact || gap < -0.35) {
            return false;
        }
        // Never snap an entity INTO the terrain (a hull under a low overhang would otherwise grind
        // whoever stands on it into the ceiling): the stand only takes effect when the moved box
        // still fits the world.
        double dy = surfaceY - feet;
        if (!this.level().noCollision(e, e.getBoundingBox().move(0.0, dy, 0.0))) {
            return false;
        }
        e.setPos(e.getX(), surfaceY, e.getZ());
        if (vel.y < 0.0) {
            e.setDeltaMovement(vel.x, 0.0, vel.z); // landing: kill the fall, keep horizontal motion
        }
        e.setOnGround(true);   // vanilla jump/walk logic takes over from here
        e.fallDistance = 0.0f; // standing on the hull never accumulates a fall
        return true;
    }

    // Returns whether the hull actually OVERLAPS the entity - true even when the push itself is skipped,
    // so the caller can tell a real hit (crush damage) from an entity merely inside the broadphase slack.
    private boolean pushEntityOutOfObbs(Entity e) {
        AABB ebox = e.getBoundingBox();
        Vec3 push = null;
        for (OrientedBox box : this.worldObbs) {
            Vec3 p = box.pushOutAabb(ebox);
            if (p != null && (push == null || p.lengthSqr() > push.lengthSqr())) {
                push = p; // deepest overlap wins; the next tick cleans up whatever remains
            }
        }
        if (push == null) {
            return false; // no box overlaps it
        }
        if (push.y < 0.0 && e.onGround()) {
            push = new Vec3(push.x, 0.0, push.z); // never grind a grounded entity into the floor
        }
        if (push.lengthSqr() < 1.0e-10) {
            return true;
        }
        // Never shove an entity INTO the terrain (a hull flush against a wall would otherwise
        // grind whoever stands in between into suffocation): skip the push when the moved box
        // would clip a block - the overlap resolves itself once the vehicle moves on.
        if (!this.level().noCollision(e, ebox.move(push))) {
            return true;
        }
        e.setPos(e.getX() + push.x, e.getY() + push.y, e.getZ() + push.z);
        // Kill the velocity component driving the entity back into the box, so it does not fight
        // the push-out every tick (falling onto the hull keeps the fall, sideways walk-in stops).
        Vec3 vel = e.getDeltaMovement();
        Vec3 dir = push.normalize();
        double into = -vel.dot(dir);
        if (into > 0.0) {
            e.setDeltaMovement(vel.add(dir.scale(into)));
        }
        return true;
    }

    // Reverse gear state: the local driver / server use the physics flag, remote viewers use the
    // synced value (so their wheels spin the right way).
    public boolean isReversing() {
        if (this.level().isClientSide && !this.isControlledByLocalInstance()) {
            return this.entityData.get(REVERSING);
        }
        return this.reversing;
    }

    // Brake-light state for the `braking` light_bloom condition. The local driver uses its own pedal /
    // handbrake state; a remote client uses the value pushed by VehicleBrakeStatePayload (the server
    // cannot add another synched entity-data field - see the warning at the accessor block).
    public boolean isBraking() {
        return this.level().isClientSide && !this.isControlledByLocalInstance()
                ? this.remoteBraking : this.braking;
    }

    // Client-side receiver for VehicleBrakeStatePayload.
    public void setRemoteBraking(boolean braking) {
        this.remoteBraking = braking;
    }

    // Client-side receiver for VehicleMotionStatePayload. Ignored for the locally controlled vehicle: its
    // own prediction is authoritative for these fields and a server packet would fight it.
    public void applyRemoteMotionState(boolean drifting, boolean wheelSpin, boolean wallSliding,
            int gear, int shiftTimer) {
        if (!this.level().isClientSide || this.isControlledByLocalInstance()) {
            return;
        }
        this.drifting = drifting;
        this.wheelSpin = wheelSpin;
        this.wallSliding = wallSliding;
        this.gear = gear;
        this.shiftTimer = shiftTimer;
    }

    // Client-side receiver for VehicleImpactEventPayload. The local driver already sees its own prediction
    // set these events, so only remote copies take the server's one-shots.
    public void applyRemoteImpact(boolean landing, boolean hurt, double speed) {
        if (!this.level().isClientSide || this.isControlledByLocalInstance()) {
            return;
        }
        if (landing) {
            this.lastLandingSpeed = speed;
            this.lastLandingHurt = hurt;
        } else {
            this.lastImpactSpeed = speed;
            this.lastImpactHurt = hurt;
        }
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

    // Engine speed for the HUD tacho: the local driver (or the server) uses the live value, remote
    // viewers the synced RPM. Same pattern as getDisplaySpeed.
    public double getDisplayRpm() {
        return this.isControlledByLocalInstance() ? this.displayRpm : this.entityData.get(RPM);
    }

    // Throttle pedal 0..1 for the engine SOUND system's on-throttle / coasting blend. The local driver (or the
    // server) uses the live value, remote viewers the synced one - the same pattern as getDisplayRpm, so an
    // observer hears the pedal the driver is actually using.
    public double getThrottleLevel() {
        return this.isControlledByLocalInstance() ? this.throttleLevel : this.entityData.get(THROTTLE);
    }

    // Gear code for the HUD: -1 reverse, 0 neutral, 1..N forward (see gearForDisplay).
    public int getDisplayGear() {
        return this.isControlledByLocalInstance() ? this.gearForDisplay() : this.entityData.get(GEAR);
    }

    // Whether this vehicle runs the geared drivetrain at all - the HUD only draws a tacho and numeric
    // gears when it does, so legacy vehicles keep exactly the old R/D/N indicator. Resolves lazily, so it
    // is also valid for a client instance that has not ticked yet (the engine sound system asks early).
    public boolean hasDrivetrain() {
        this.resolveVehicle();
        return this.powertrain != null;
    }

    // Turbo boost level 0..1: the local driver (or the server) uses the live value, remote viewers the
    // synced BOOST. Same local-vs-synced pattern as getDisplayRpm.
    public double getDisplayBoost() {
        return this.isControlledByLocalInstance() ? this.boost : this.entityData.get(BOOST);
    }

    // Whether the vehicle has a forced-induction part (turbo / twin turbo / supercharger) at all - the
    // HUD only draws the boost gauge when it does.
    public boolean hasForcedInduction() {
        return this.powertrain != null && this.powertrain.hasTurbo();
    }

    // Redline (rpm) for the tacho's full-scale; 0 without a drivetrain. Also the TOP of the engine sound
    // system's rev scale (see EngineSoundManager.revFraction).
    public double getRedlineRpm() {
        return this.powertrain != null ? this.powertrain.redline() : 0.0;
    }

    // Idle (rpm): the floor the gearing is clamped to, and the BOTTOM of the rev scale the pack's engine
    // sound knots are authored on (idle = 0, redline = 1 - see EngineSoundManager.revFraction). 0 without a
    // drivetrain.
    public double getIdleRpm() {
        return this.powertrain != null ? this.powertrain.idleRpm() : 0.0;
    }

    // Whether a player is in the driving seat. The engine sound system reads this to decide whether the
    // engine is running at all: an unattended vehicle is silent (docs/engine-sound.md).
    //
    // getControllingPassenger is backed by synced entity data (the same field vanilla boats use), so every
    // client agrees on who - if anyone - is driving, with no extra packet.
    public boolean hasDriver() {
        return this.getControllingPassenger() instanceof Player;
    }

    // Ticks left in the power interruption of a shift in progress, or 0 when the gearbox is engaged. The
    // engine sound system watches this to fire the gear-change one-shot (docs/engine-sound.md): a value
    // that RISES means a shift just started. Purely derived from road speed, so every client agrees.
    public int getShiftTimer() {
        return this.shiftTimer;
    }

    // Current gear (1-based) for the same watcher: comparing it to the previous tick tells an upshift from a
    // downshift, which the one-shot pitches differently.
    public int getGear() {
        return this.gear;
    }

    // Velocity direction in degrees (MC yaw convention) - the driver's camera follows this.
    public double getVelocityYaw() {
        return this.velocityYaw;
    }

    // Client-side damage camera kick offsets (degrees) for the driver's camera: a sin curve
    // 0 -> peak -> 0 over KICK_TOTAL_TICKS, so the view smoothly kicks out then back.
    //
    // These are read PER FRAME by the camera event while kickTicks only advances once per TICK (20 Hz), so
    // they MUST be interpolated by the partial tick. Without that the camera is driven by a 20 Hz staircase
    // while the rest of the frame is smooth - which is exactly what made the damage offset look choppy. Same
    // contract as getPitch/getRoll/getWheelAngle.
    public double getKickOffsetYaw(double partialTick) {
        return kickCurve(this.kickTargetYaw, partialTick);
    }

    public double getKickOffsetPitch(double partialTick) {
        return kickCurve(this.kickTargetPitch, partialTick);
    }

    public double getKickOffsetRoll(double partialTick) {
        return kickCurve(this.kickTargetRoll, partialTick);
    }

    // The sin envelope at the interpolated animation position. Progress runs 0 -> KICK_TOTAL_TICKS, and
    // sin(pi*t) is 0 at both ends, so the kick leaves and returns to neutral without a step at either.
    //
    // The guard reads `kickProgress`, NOT the (kickTicks, prevKickTicks) pair, and that distinction is a bug
    // fix. `prevKickTicks` stops advancing the moment kickTicks reaches the cap (that is what the cap IS), so
    // a guard of the form "kickTicks >= TOTAL && prevKickTicks >= TOTAL" can NEVER become true: it left
    // prevKickTicks frozen at TOTAL-1 and kickTicks at TOTAL, so every frame kept evaluating
    // sin(pi * lerp(partialTick, TOTAL-1, TOTAL) / TOTAL) - a permanent, frame-varying offset of up to
    // sin(pi*15/16) = 19.5% of the peak. That is a view that jitters forever after being hit.
    //
    // `kickProgress` therefore keeps counting one per tick past the cap, so it actually reaches TOTAL and
    // stays there, while the interpolation pair is free to stop. Progress is clamped so a partial tick can
    // never push it past the end and flip the sine over.
    private double kickCurve(double target, double partialTick) {
        if (this.kickProgress >= KICK_TOTAL_TICKS) {
            return 0.0; // finished: sin(pi) is 0, and it stays 0 for the rest of the session
        }
        // Mth.lerp is a no-op at partialTick 0, so a non-interpolating caller still sees this tick's value.
        double progress = Mth.lerp(partialTick, (double) this.prevKickTicks, (double) this.kickTicks);
        if (progress < 0.0) {
            progress = 0.0;
        } else if (progress > KICK_TOTAL_TICKS) {
            progress = KICK_TOTAL_TICKS;
        }
        return target * Math.sin(Math.PI * progress / KICK_TOTAL_TICKS);
    }

    // NOTE: there is deliberately NO no-argument overload. These offsets are read once per FRAME while
    // kickTicks advances once per TICK, so a caller with no partial tick would silently get a 20 Hz staircase
    // - a name like getKickOffsetYaw() gives no hint that it is the stepped value, and having it available
    // is how the camera ended up using it and stuttering. Requiring the partial tick makes that mistake
    // impossible to make by accident.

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

    // Restore hull HP from a save/key. Called before the first resolve (car key) or from
    // readAdditionalSaveData; the value is applied after maxHealth is known and clamped there.
    public void setHealthFromSave(float health) {
        this.savedHealth = health;
        this.hasSavedHealth = true;
        if (this.resolvedVehicle != null) {
            this.health = Mth.clamp(health, 0.0f, this.maxHealth);
            this.hasSavedHealth = false;
            if (!this.level().isClientSide) {
                this.entityData.set(HEALTH, this.health);
            }
        }
    }

    public void setHealth(float health) {
        this.health = Mth.clamp(health, 0.0f, this.maxHealth);
        if (!this.level().isClientSide) {
            this.entityData.set(HEALTH, this.health); // sync HP changes (collision + attack) immediately
        }
        if (this.health <= 0.0f && !this.level().isClientSide) {
            this.onDestroyed();
        }
    }

    // --- Death: blow up, or become a burnt-out WRECK ----------------------------------------------
    // A knocked-out vehicle either cooks off or is left a hulk, and reliability decides which:
    //   - with probability (100% - reliability) it EXPLODES, the blast growing with its MASS (more fuel and
    //     ammunition to cook off) and with how unreliable it is - and that blast tears up the terrain;
    //   - otherwise it survives as a WRECK: black body, sealed (nobody can drive or board it), holding 25%
    //     of its HP. Killing the wreck sets off a small, block-safe bang (power 1) and removes it.
    private boolean wrecked;
    private boolean destructionHandled;

    public boolean isWrecked() {
        if (!this.level().isClientSide && this.wrecked) {
            return true;
        }
        return this.entityData.get(WEAPON_SELECTION).getBoolean(WRECK_KEY);
    }

    private void onDestroyed() {
        if (this.destructionHandled) {
            return; // the blast we are about to make must not re-enter here
        }
        this.destructionHandled = true;
        boolean wasWreck = this.wrecked;
        // Nobody hangs around inside a burning hull (ejecting first also keeps the wreck unoccupiable).
        this.forceDismount = true;
        this.ejectPassengers();
        if (wasWreck) {
            this.explodeVehicle(1.0, false);
            this.discard();
            return;
        }
        double chance = Mth.clamp(1.0 - this.reliability, 0.0, 1.0);
        if (this.random.nextDouble() < chance) {
            // It cooked off: the blast consumes the load. This is exactly what the "no cook-off" in the drop
            // rule is about - a wreck spills its holds (below), an exploding vehicle loses them.
            this.discardStorages();
            this.explodeVehicle(this.detonationPower(), true);
            this.discard();
            return;
        }
        // Survived as a wreck: 25% HP, black, sealed.
        // The hull is torn open, so every cargo hold spills where it stands RIGHT NOW: a sealed wreck can never
        // be opened again, and without this its load would only fall out when the burning hulk finally goes up
        // (or never, if it is left alone) - see dropStorages.
        this.dropStorages();
        this.wrecked = true;
        // A wreck is a dead hull: the malfunction list goes with it (its own burn-down takes over).
        this.clearFaults();
        this.health = Math.max(1.0f, this.maxHealth * 0.25f);
        this.entityData.set(HEALTH, this.health);
        this.entityData.set(WEAPON_SELECTION, this.publishWreck());
        this.destructionHandled = false; // the wreck can still be killed later
    }

    // --- Wreck burn-down ---------------------------------------------------------------------------
    // A wreck is on fire: it loses 1 HP every 20 ticks, so it eventually sets off its own small bang (see
    // onDestroyed), and it pours smoke and lava out of the hull the whole time. Server-side only; the
    // particles go to the players who can see it.
    private static final int WRECK_TICKS_PER_HP = 20;
    private int wreckBurnTicks;

    private void updateWreckBurn() {
        this.wreckBurnTicks++;
        this.spawnWreckParticles();
        if (this.wreckBurnTicks < WRECK_TICKS_PER_HP) {
            return;
        }
        this.wreckBurnTicks = 0;
        this.setHealth(this.health - 1.0f); // reaching 0 goes through onDestroyed: the final small bang
    }

    // Heavy smoke, lava spitting out of the hull, and the odd flame, spread over the wreck's footprint.
    private void spawnWreckParticles() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        double spread = Math.max(0.4, this.getBbWidth() * 0.5);
        double x = this.getX();
        double y = this.getY(0.55) + 0.3;
        double z = this.getZ();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 5, spread, 0.35, spread, 0.015);
        if ((this.wreckBurnTicks & 1) == 0) {
            level.sendParticles(ParticleTypes.LAVA, x, y + 0.2, z, 3, spread * 0.7, 0.3, spread * 0.7, 0.25);
        }
        if ((this.wreckBurnTicks & 3) == 0) {
            level.sendParticles(ParticleTypes.FLAME, x, y, z, 4, spread * 0.6, 0.25, spread * 0.6, 0.01);
        }
    }

    // Blast power of a dying vehicle: ~1 for a light, reliable machine, ~11 for a 60 t tank with 30%
    // unreliability. Grows with the square root of the mass (fuel/ammo scales with size, not with size
    // cubed) and with unreliability.
    private double detonationPower() {
        double massTerm = Math.sqrt(Math.max(1.0, this.mass) / 800.0);
        double unreliability = Mth.clamp(1.0 - this.reliability, 0.0, 1.0);
        return Mth.clamp(massTerm * (1.0 + 2.0 * unreliability), 1.0, 32.0);
    }

    private void explodeVehicle(double power, boolean breakBlocks) {
        if (this.level().isClientSide) {
            return;
        }
        DamageSource source = this.damageSources().explosion(this, this.getControllingPassenger());
        this.level().explode(this, source, null, this.getX(), this.getY(0.5) + 0.5, this.getZ(), (float) power,
                false, breakBlocks ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    // The sync payload with the wreck flag set (the tag is rebuilt from scratch each tick, so the flag has
    // to be written here the moment the hull gives out).
    private CompoundTag publishWreck() {
        CompoundTag tag = this.entityData.get(WEAPON_SELECTION).copy();
        tag.putBoolean(WRECK_KEY, true);
        return tag;
    }

    // Max HP for this vehicle: the CHASSIS's own `health` (parts no longer add to it - a part's `health`
    // is its own structural HP, see the armour model).
    public float getMaxHealth() {
        return this.maxHealth;
    }

    // Fraction of CORE damage that spills into the crew, on top of `1 - reliability` (see hurtCrew).
    private static final double CREW_DAMAGE_SHARE = 0.5;

    // Attacks damage the vehicle CORE at full value (reliability no longer reduces hull damage). It is
    // never knocked back (vanilla only applies knockback to LivingEntity targets). HP is also reduced
    // by collisions (applyCollisionDamage).
    //
    // Part of that damage is passed on to the CREW, but only a CORE hit does that:
    //     crew pool = max(0, coreDamage - faceAv * 5) * clamp(100% - reliability, 0, 1)
    //     and the pool is SPLIT EQUALLY between everyone aboard.
    // So a thick plate bleeds the crew too, reliability protects them, and a crowd spreads the hit.
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide || this.isRemoved()) {
            return false;
        }
        // The driver cannot damage their own vehicle (melee or indirect projectiles - getEntity()
        // is the owner/cause, e.g. the player who fired an arrow). The null guard matters: a source with NO
        // entity at all (magic, lava, fire, /damage, the void) used to compare null == null and be refused
        // as "the driver hitting his own ride", which made an unoccupied vehicle immune to all of them.
        Entity attacker = source.getEntity();
        if (attacker != null && attacker == this.getControllingPassenger()) {
            return false;
        }
        // Resolve the chassis BEFORE any HP changes. The FIRST resolve is what writes the real maxHealth /
        // reliability onto the instance (and sets a fresh hull to full HP), so a hit that landed before it
        // would be healed away by the resolve AND judged against reliability 0 - i.e. it would always break
        // something. Harmless when already resolved: this is just an identity check.
        this.getResolvedVehicle();
        // A blast that did not come from our own warheads (vanilla TNT, a creeper, ...) must not bypass the
        // armour either: route it through the same per-plate blast rule, which applies no penetration and
        // carries nothing over to the body. `applyingBlast` breaks the recursion for the case where the
        // blast ends up damaging the hull (applyBlast -> hurt for the core).
        if (!this.applyingBlast && source.is(DamageTypes.EXPLOSION)) {
            this.applyingBlast = true;
            try {
                this.applyBlast(this.position().add(0.0, 1.0, 0.0), amount, source);
            } finally {
                this.applyingBlast = false;
            }
            return true;
        }
        this.hurtCore(source, amount, 0.0);
        return true;
    }

    // Apply `amount` to the vehicle's own HP, then spill the crew share. `faceAv` is the armour value of the
    // plate the hit came through (0 when the source has no struck face, e.g. a melee swing).
    private void hurtCore(DamageSource source, float amount, double faceAv) {
        // Fire is a CAUSE of the burning fault, not just a source of damage: anything that sets the hull
        // alight (lava, a burning arrow, another vehicle's cook-off) leaves it burning for good. Our own
        // burnTick does not come through here, so this cannot feed itself.
        if (source.is(DamageTypeTags.IS_FIRE)) {
            this.addFault(Malfunction.FIRE);
        }
        float healthBefore = this.health;
        this.setHealth(this.health - amount);
        this.hurtCrew(source, amount, faceAv);
        // A hard enough hit breaks something (see onCoreDamage).
        this.onCoreDamage(amount, healthBefore);
        // Announce the hit for the `hurt` one-shot. This is the ONLY place that bumps it, which is what makes
        // "hurt" mean "was attacked" rather than "lost HP" - collision and fall damage reach HP through
        // setHealth without coming through here, while a projectile that lands on the hull box does.
        this.entityData.set(HURT_EVENTS, this.entityData.get(HURT_EVENTS) + 1L);
    }

    // A landing hands its damage to the CREW through the SAME pipeline as any other hit.
    //
    // Vanilla's base `Entity.causeFallDamage` - the implementation a non-living vehicle inherits - forwards
    // the fall to EVERY passenger at FULL value: no plate, no reliability, no split. That is why a hard
    // landing hurt the crew exactly as if they had fallen out and hit the ground themselves, while a shell
    // through the same hull was absorbed. Routing it through hurtCrew gives riders the ordinary reduction:
    // the BELLY plate's armour swallows `faceAv * 5`, reliability scales what is left, and the pool is split
    // between everyone aboard. The vehicle's own HP still takes its separate fall damage (see onLanded).
    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        if (!this.level().isClientSide && fallDistance > 3.0f) {
            ResolvedVehicle v = this.getResolvedVehicle();
            double bellyAv = v == null ? 0.0 : v.base().armor().av(ArmorSet.Face.BOTTOM);
            // Vanilla's own curve for a living entity: the first 3 blocks are free, the rest hurts.
            this.hurtCrew(source, (fallDistance - 3.0f) * multiplier, bellyAv);
        }
        return false;
    }

    // A CORE hit hurts the people inside: the pool is (damage - faceAv * 5) * (100% - reliability), split
    // EQUALLY between everyone aboard. Reliability is clamped to [0, 1], so a vehicle built from
    // negative-reliability parts cannot hurt its crew MORE than the hit itself, and a thick enough plate
    // (half an AV per point of damage) stops the crew damage entirely. Applied through the same
    // DamageSource, so credit/attribution stays right.
    private void hurtCrew(DamageSource source, float coreDamage, double faceAv) {
        if (coreDamage <= 0.0f) {
            return;
        }
        double pool = (coreDamage - Math.max(0.0, faceAv) * 5.0) * Mth.clamp(1.0 - this.reliability, 0.0, 1.0);
        if (pool <= 0.0) {
            return;
        }
        List<LivingEntity> crew = new ArrayList<>();
        for (Entity rider : this.getPassengers()) {
            if (rider instanceof LivingEntity living && living.isAlive()) {
                crew.add(living);
            }
        }
        if (crew.isEmpty()) {
            return;
        }
        float each = (float) (pool / crew.size());
        if (each <= 0.0f) {
            return;
        }
        for (LivingEntity member : crew) {
            member.hurt(source, each);
        }
    }

    // Monotonic count of attack/explosion hits this hull has taken. The client's sound system remembers the
    // last value it saw and plays `hurt` when it changes; see HURT_EVENTS for why this exists at all.
    public long getHurtEvents() {
        return this.entityData.get(HURT_EVENTS);
    }

    // --- Render accessors (partial-tick interpolated) ---
    // wheelAngle is in radians (converted to degrees in the model); the rest are degrees.
    public float getWheelAngle(float partialTick) {
        return interpAngle(this.prevWheelAngle, this.wheelAngle, partialTick);
    }

    // Per-side track spin (radians) for a tracked chassis. `leftSide` selects the binding's
    // "left wheel" bone group; on a differential the two sides do NOT share an angle (they can even
    // counter-rotate while the hull pivots), which is why the model reads one per side.
    public float getTrackWheelAngle(boolean leftSide, float partialTick) {
        return leftSide
                ? interpAngle(this.prevTrackAngleLeft, this.trackAngleLeft, partialTick)
                : interpAngle(this.prevTrackAngleRight, this.trackAngleRight, partialTick);
    }

    // Interpolate an accumulated spin angle, unwrapping the ±pi boundary so a wheel never sweeps a full
    // circle backward between frames (prev = 350 deg, current = 10 deg must interpolate forward).
    private static float interpAngle(float prev, float current, float partialTick) {
        float delta = current - prev;
        if (delta > Math.PI) {
            current -= (float) (Math.PI * 2);
        } else if (delta < -Math.PI) {
            current += (float) (Math.PI * 2);
        }
        return Mth.lerp(partialTick, prev, current);
    }

    public float getSteerAngle(float partialTick) {
        return Mth.lerp(partialTick, this.prevSteerAngle, this.steerAngle);
    }

    // --- Wheel slip (traction limit) ------------------------------------------------------------------
    // True while the drive tires are spinning against the ground rather than rolling the vehicle along:
    // the wheels turn, the engine free-revs and tire smoke comes off them, but the vehicle does not move.
    // Reached when the throttle asks the contact patch for more than mu*g*cos(theta) can pass - which on a
    // slope means the vehicle has run out of GRIP, not out of engine (see applyTractionLimit).
    //
    // LOCAL READOUT. The driver's client runs the physics and computes this itself, which is who the visual
    // is for. A REMOTE observer cannot derive it without the terrain pitch under someone else's vehicle,
    // and it CANNOT be synced: see the note at the end of the accessor block - this class's accessor ids
    // begin at 8 because `Entity` owns 8 synched values, so any additional accessor makes `Builder.build()`
    // throw and takes the vehicle (and every screen that touches it) down with it.
    //
    // The consequence for a bystander is only that the wheels do not turn on a slipping vehicle. The SMOKE
    // still appears for everyone, because that is spawned by the server, which does run the physics.
    public boolean isWheelSpin() {
        return this.wheelSpin;
    }

    // The slip flag without the public wrapper, for call sites already on the owning side (the physics tick
    // and the client-side animation update).
    private boolean getWheelSpin() {
        return this.wheelSpin;
    }

    // The road speed the drivetrain is spinning the wheel at while it slips, m/s. The engine speed is
    // already being free-revved towards the throttle (updateEngineSpeed), so the wheel is turned at the
    // road speed that crank speed would correspond to in the current gear - the wheel is doing what the
    // engine tells it, it just is not finding grip.
    private double getWheelSpinRate() {
        if (this.powertrain == null) {
            return 0.0;
        }
        double ratio = this.gearboxTotalRatio();
        if (!(ratio > 0.0)) {
            return 0.0;
        }
        return Math.max(0.0, this.displayRpm) / (ratio * 60.0) * (2.0 * Math.PI * this.visualWheelRadius);
    }

    // Total reduction of the gear currently engaged (magnitude; reverse uses its own ratio).
    private double gearboxTotalRatio() {
        if (this.powertrain == null) {
            return 0.0;
        }
        if (this.isReversing()) {
            return this.powertrain.gearbox().reverseTotalRatio(this.reverseGear);
        }
        int count = this.powertrain.gearCount();
        int g = Math.max(1, Math.min(count, this.gear));
        return this.powertrain.gearbox().totalRatio(g);
    }

    public float getPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualPitch, this.visualPitch);
    }

    public float getRoll(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualRoll, this.visualRoll);
    }

    // --- Turret aim/fire render accessors (server-synced per station, interpolated) ---
    // Yaw relative to the chassis (degrees), Mth.rotLerp so the ±180 wrap never swings around.
    // `stationIndex` is the station's chassis-slot `index`; every mount asks for its own, so two turrets
    // track independently (an m808 heavy gun + its mini-turret light weapon).
    public float getTurretYaw(int stationIndex, float partialTick) {
        float[] cur = this.stationAimCur.get(stationIndex);
        if (cur == null) {
            return 0.0f; // never synced (station without a gun / before the first packet)
        }
        float[] prev = this.stationAimPrev.getOrDefault(stationIndex, cur);
        return Mth.rotLerp(partialTick, prev[0], cur[0]);
    }

    public float getBarrelPitch(int stationIndex, float partialTick) {
        float[] cur = this.stationAimCur.get(stationIndex);
        if (cur == null) {
            return 0.0f;
        }
        float[] prev = this.stationAimPrev.getOrDefault(stationIndex, cur);
        return Mth.lerp(partialTick, prev[1], cur[1]);
    }

    // Firing animation per station: the recoil/flash clip must not play on the gun that is not shooting.
    public boolean isTurretFiring(int stationIndex) {
        return this.entityData.get(WEAPON_SELECTION).getBoolean("f" + stationIndex);
    }

    // The primary station: first manned, else the first station (-1 when the vehicle has none). Only a
    // convenience for callers that predate per-station lookups.
    public int activeAimStation() {
        return this.entityData.get(WEAPON_SELECTION).getInt(AIM_SLOT_KEY);
    }

    // Primary-station aim (see activeAimStation) - the per-station overloads are the real API now.
    public float getTurretYaw(float partialTick) {
        return this.getTurretYaw(this.activeAimStation(), partialTick);
    }

    public float getBarrelPitch(float partialTick) {
        return this.getBarrelPitch(this.activeAimStation(), partialTick);
    }

    public boolean isTurretFiring() {
        return this.isTurretFiring(this.activeAimStation());
    }

}
