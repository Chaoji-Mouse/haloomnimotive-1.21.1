package com.cmhh.haloomnimotive.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.VehicleMenu;
import com.cmhh.haloomnimotive.mixin.LivingEntityJumpingAccessor;
import com.cmhh.haloomnimotive.network.VehicleBrakeStatePayload;
import com.cmhh.haloomnimotive.network.VehicleHullStatePayload;
import com.cmhh.haloomnimotive.network.VehicleImpactEventPayload;
import com.cmhh.haloomnimotive.network.VehicleInfoPayload;
import com.cmhh.haloomnimotive.network.VehicleMotionStatePayload;
import com.cmhh.haloomnimotive.network.VehicleTunePayload;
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
import com.cmhh.haloomnimotive.pack.model.Gearbox;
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
import com.cmhh.haloomnimotive.pack.model.TurboSpec;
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
//     holding SPACE is the handbrake (clutch out, engine idles, ALL tires locked into sliding friction);
//     the FOOT BRAKE also locks the tires on a chassis without electronic devices (the same sliding
//     model); electronics keep the brake demand under the lock threshold instead - simulated ABS;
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
    // FOOT BRAKE TYRE LOCK / ABS (2026-12-29): without electronic devices the foot brake locks all
    // tyres into the handbrake's sliding model once its torque exceeds the patch grip (the same test
    // on which a real car's wheels lock) - steering is lost, the hull plows on its momentum, and the
    // drift flag drives the smoke / skid-squeal. Vehicles WITH electronic devices simulate ABS
    // instead: the brake demand is clamped below the lock threshold (tuning.absLimit() x capLon,
    // default notch 8 -> 0.90), so the tyres keep rolling and the car stays steerable. Both the ABS
    // rate and the electronics master switch are per-instance TUNABLE ("载具调教", VehicleTuning).
    private static final double TURN_RADIUS = 8.0;         // m at full lock (below cap)
    private static final double OMEGA_CAP = 2.0;           // rad/s
    private static final double STOP_DRIFT_SPEED = 0.5;    // m/s: below this the drift ends (vehicle effectively stopped)
    // Low-speed static stick (wheeled only): below these thresholds with no drive / foot-brake and a
    // slope the coast drag can hold, the body snaps to rest. Stops the 20 Hz yaw limit cycle that the
    // explicit per-patch Coulomb projection otherwise leaves after stopping (docs §14.6).
    private static final double STICK_SPEED = 0.35;         // m/s
    private static final double STICK_OMEGA = 0.45;         // rad/s
    // Wheeled friction ellipse: lateral demand is relaxed by this factor. 1.0 (an explicit one-tick
    // cancellation of each patch's own vLat) over-shoots because the four patches also share the yaw
    // inertia; ordinary 4-8 degree cornering produced a 20 Hz yaw/force limit cycle. 0.5 gives a calm
    // corner with the same steady radius (probe: 4 deg @8m/s R=33.2m vs geometry 33.1m, no saturation).
    private static final double LAT_SOLVE_RELAX = 0.5;
    // Four-wheel steering: rear angle is opposite, with tan(rear) = REAR_STEER_RATIO * tan(front).
    // The front full lock is divided by (1+ratio) so tan(front)+tan(rear) stays wheelbase/turningRadius
    // (m12 keeps 8 m: front 24.0 deg, rear 7.6 deg, instead of both axles at 16.1 deg).
    private static final double REAR_STEER_RATIO = 0.30;
    private static final double STEER_RAMP_RATE = 3.0;       // rad/s^2, linear steering-rate ramp (gripped, no instant lock)
    private static final double STEER_COUNTER_RAMP_RATE = 3.0; // rad/s^2, ramp when counter-steering (wheel not back to center yet; same as base for now, tunable separately)
    private static final double GRAVITY = 9.81;            // m/s^2

    // --- Look steering ("steer with view", e.g. halo_electronic_devices) ------------------------------
    // The driver's LOOK yaw (player yRot) becomes the target heading; the hull turns toward it within the
    // SAME speed/turn-radius/grip authority as keyboard steering, and A/D are ignored while driving.
    // On tyres the friction model turns toward the view by giving the steering wheels a target angle
    // proportional to the heading error; tracks steer with a P-D target yaw rate for their left/right
    // drive differential. In reverse the nose still tracks the view while S drives backwards.
    private static final double VIEW_STEER_GAIN = 2.5;          // 1/s: desired yaw rate per radian of heading error
    private static final double VIEW_STEER_DAMP = 0.40;         // damping on the current yaw rate (prevents overshoot)
    private static final float VIEW_STEER_FULL_DEG = 45.0f;     // heading error at which front wheels visually reach full lock
    private static final float VIEW_STEER_DEADBAND_DEG = 0.75f; // look-offset below this counts as aligned
    private double viewSteerRate;                               // rad/s, the view-steer target rate computed this tick

    // --- Handbrake (driver holds the jump key / SPACE) ---
    // The clutch is out, so the engine no longer drives the wheels and drops to idle (the third
    // engine-speed state in updateEngineSpeed). In the friction solver ALL contact patches (four wheeled
    // tyres, four track patches) become SLIDING friction patches: one force opposite the contact-point
    // slip velocity, capped by lockCap (wheeled friction-ellipse boundary along the slip / track capLon). The direction of that vector
    // is set by the contact velocity, NOT by the steering angle - a locked tyre cannot steer, so holding
    // the handbrake gives no normal directional control (the car skids on its momentum until it stops).
    private static final int HANDBRAKE_SMOKE_COUNT = 2;         // minimum smoke per wheel in a straight-line lock-up

    // --- Track physics ("vehicle_track", docs/new-physics.md §11) ---
    // Tracks are four contact patches on the same rigid-body friction solver as tyres, but they keep
    // SEPARATE longitudinal/lateral caps (the tyre friction ellipse is not used - see updateFrictionPhysics).
    // Steering is a left/right DRIVE DIFFERENTIAL (a torque request, clamped by each patch's longitudinal cap):
    // dual-flow transmissions can counter-rotate at a standstill, clutch-and-brake units need road
    // speed. The steering pump's thrust share (`trackDriveEfficiency`) still applies.
    private static final double TRACK_STEER_OMEGA = 1.1;       // rad/s at full dual-flow steering authority (~63 deg/s)
    private static final double TRACK_STEER_IDLE = 0.5;        // fraction of that authority at zero throttle (steering pump at idle)
    private static final double TRACK_PIVOT_SPEED = 1.0;       // m/s below which a steered track vehicle is pivoting, not turning
    private static final double TRACK_STEER_POWER_SPLIT = 0.35; // fraction of drive thrust the steering pumps take at full yaw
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
    // The old first-order "visual smoothing" rate. Since the attitude-inertia rewrite it is NOT used to
    // move the rendered angle; it only computes the legacy "wanted step" that the low-contact latch
    // detector watches for reversal.
    private static final double TILT_RATE = 4.0;
    // ATTITUDE INERTIA (2026-12-27): pitch/roll is a real angular state (angle + angular velocity), not a
    // first-order snap to the fitted angle. The terrain fit + G-force lean gives an EQUILIBRIUM angle; a
    // critically damped angular spring (same target frequency for every chassis) pulls the hull toward
    // it, using the chassis' own mass/roll-geometry moment of inertia. In the air there is no spring:
    // the angular velocity at takeoff is simply preserved. Winch / throttle righting are commanded
    // angular targets; the friction tumble drives the angular velocity toward its rolling constraint.
    private static final double ATTITUDE_SPRING_OMEGA = 8.0; // rad/s, critical spring target frequency
    private static final double ATTITUDE_DAMPING_RATIO = 1.0; // critical = no artificial rebound
    private static final float ATTITUDE_MAX_RATE = 360.0f; // deg/s safety cap on the ground-fit spring
    private static final double ROLL_TUMBLE_RATE_GRIP = 20.0; // 1/s, contact friction pulls omega to rolling w
    // ONLY a probe that found no block falls under uniform acceleration g=ROLL_PROBE_FALL_G blocks/s^2. This is
    // a vertical acceleration of the missing probe point, converted to angular acceleration with the fit
    // Jacobian; no spring/damping/rate cap is applied while it is falling. Terrain RISING stays on the
    // normal fast spring above (the previous global 8->6 / 360->120 tuning was reverted at user request).
    // Follow-ups (user): g 5 -> 3 -> 0.7 -> 10 blocks/s^2. The Jacobian lever is floored at
    // ROLL_PROBE_FALL_MIN_LEVER so alpha cannot blow up when the missing
    // probe's vertical Jacobian approaches zero (pitch/roll near 90 deg: jp/jr -> 0, old alpha=5/jp
    // reached thousands..500000 deg/s^2). alphaMax = 10 / 0.02 = 500 deg/s^2.
    private static final double ROLL_PROBE_FALL_G = 10.0; // blocks/s^2, falling-probe uniform fall
    private static final double ROLL_PROBE_FALL_MIN_LEVER = 0.02; // blocks/deg floor for the fit Jacobian
    // THROTTLE RIGHTING force (2026-12-27): linear in road speed - maximum at 0, zero at 16 km/h (HUD).
    // 2026-12-28 user: throttle righting time should be about 5 seconds. Calibrated against the 20Hz
    // spring+rollDetectionFace model at the logged sideways pose (-179deg pitch, 63deg roll): 0.0225
    // recovered in ~1.6s, 0.014 in 2.0s, now 0.0021 (effective wn=8*sqrt(scale)=0.367 rad/s, still
    // critical) takes ~4.95s. Speed fade to 0 at 16 km/h unchanged.
    private static final double ROLL_THROTTLE_RIGHT_SPEED = 16.0 / 3.6; // m/s = 16 km/h on the HUD
    private static final double ROLL_THROTTLE_RIGHT_STRENGTH = 0.0021; // torque scale at speed0 (wn_eff~.367)
    // LANDING SUSPENSION INERTIA (2026-12-28 user: after airborne landing, attitude change should have
    // inertia causing the suspension to rock). For a real landing (rising edge, impact >=1 m/s, NORMAL),
    // run the ground spring under-damped (zeta .35 vs critical) for 1.8 s: attitude/momentum overshoots
    // once or twice and decays (exp(-0.35*8*t): 6% left at 1 s, ~1% at 1.8 s). During the window the
    // NORMAL instant-raise snap is held off so this spring can actually rock; afterwards normal critical
    // spring / snap resumes. Rolled landings keep the rolled law.
    private static final double LANDING_SUSPENSION_DAMPING_RATIO = 0.35;
    private static final int LANDING_SUSPENSION_TICKS = 36; // 1.8 s at 20 Hz
    private static final double LANDING_SUSPENSION_MIN_IMPACT = 1.0; // m/s fall speed (~2 ticks of free fall)
    // VERTICAL SUSPENSION BOUNCE (2026-12-28 user: suspension should also move up and down). Purely
    // VISUAL offset added to the rendered body, first/third-person anchors and light origin; collision,
    // OBB and physics stay at getY(). At landing the body gets a downward velocity proportional to
    // impact (blocks/s), then a damped vertical oscillator: wn=10 rad/s, zeta=.28 (period ~.65s,
    // envelope 6% after 1s), integrated 4 sub-steps per tick. Same 1.8s landing window; zeroed at end.
    private static final double LANDING_BOUNCE_OMEGA = 10.0; // rad/s
    private static final double LANDING_BOUNCE_ZETA = 0.28;
    private static final double LANDING_BOUNCE_VEL_PER_IMPACT = 0.10; // (blocks/s) per (m/s impact)
    private static final double LANDING_BOUNCE_MIN_VEL = 0.15; // blocks/s
    // 2026-12-29 (user: "从高处摔落到底面时悬挂应该因惯性上下弹"): the old 1.00 cap flattened every
    // impact >=10 m/s into the same ~10 cm squat, so a big drop bounced exactly like a small hop.
    // At 2.50 the compression SCALS with the fall (0.10 x impact -> ~14-25 cm for 15-25 m/s drops,
    // i.e. falls from ~10-30 blocks) while small landings stay unchanged; zeta=.28 still rings 2-3
    // times inside the 1.8 s window.
    private static final double LANDING_BOUNCE_MAX_VEL = 2.50; // blocks/s
    // Degrees of body lean per g is DATA (`roll.angle per g`): it is the parameter an author actually tunes
    // per vehicle, so it lives in BaseVehicleData.rollAnglePerG (default 6.0) and is scaled by
    // REF_MASS/mass in tiltDegPerG(). It is a VISUAL quantity - see docs/new-physics.md §7.
    private static final double TILT_RAY_RANGE = 8.0;                 // blocks, downward raycast range below the locator

    // --- Hull tilt ---
    // The hull attitude (visualPitch / visualRoll) is the rollover solver's state: see the ROLL_* block
    // further down, which fits the hull prism's detection face to the ground and tips it over when a
    // probe hangs. `TILT_SUPPORT_DROP` is how far below a probe the ground may be and still count as
    // HOLDING it up (blocks). Deeper than this - and any missed ray - is "nothing under that corner", so
    // that corner of the hull drops toward it. Measuring support by "the ray hit something" was wrong: a
    // 1-block hole in a floor still has floor at its bottom, so the ray hit and the corner was held up.
    private static final double TILT_SUPPORT_DROP = 0.45;
    // Whether the LAST `groundHeightAt` raycast found a block (wheel terrain adaptation reads it).
    private boolean lastGroundRayHit;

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
    // Friction coefficients (docs/new-physics.md §14). WHEELED tyres: friction ELLIPSE with semi-axes
    // lateralFriction (lateral) and longitudinalFriction (longitudinal); data has lateral slightly larger
    // (the lateral cap is not the total anymore). TRACKS: both are independent caps (longitudinal >
    // lateral, so the left/right drive differential can pivot in place). Cap = coefficient * normal load.
    private double longitudinalFriction = 0.8;
    private double lateralFriction = 1.0;
    // Chassis `drive torque bias` (wheeled AWD): 0 = frontmost driven wheel, 1 = rearmost, 0.5 = balanced.
    private double driveTorqueBias = 0.5;
    private double overcomingHeights = 2.0;    // tire max climb -> maxUpStep
    private List<StabilityNode> electronicStability = List.of(); // drift slide-angle -> with-turn steering sensitivity (electronic stability; empty = off)
    // Halo-style look steering: an equipped part with "steer with view": true (halo_electronic_devices).
    // When on, the driver's steering target is their LOOK yaw instead of A/D, and A/D are ignored while
    // driving. W/S (zza) still drive throttle/brake/reverse unchanged. See docs/new-physics.md §13.
    private boolean steerWithView;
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
    // Chassis `air resistance` (default 1): MULTIPLIES the coast-down rate used while AIRBORNE. 1 = the same
    // rate the tyres would have given on the ground, 2 = twice as fast, 0.5 = half (see runPhysicsAndMove).
    private double airResistance = 1.0;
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
    private double springForceRate = 1.0; // `spring force rate`: divides the G-force body lean
    // `roll.angle per g` from the chassis file (degrees of body lean per g at REF_MASS). Resolved per
    // vehicle; the default keeps the historical 6 deg/g for packs that author no `roll` block.
    private double rollAnglePerG = BaseVehicleData.DEFAULT_ROLL_ANGLE_PER_G;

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
    // Consecutive ticks the vehicle has reported NO crew. The key is only turned off after
    // KEY_OFF_EMPTY_TICKS of them, so a one-tick gap (a passenger-list hiccup, a rollover rewriting the seat
    // state) cannot cost the driver a full re-crank - which is 2 s of dead throttle on an engine with
    // `startup time: 40`. See updateEngineStart.
    private static final int KEY_OFF_EMPTY_TICKS = 10;
    private int crewEmptyTicks;
    // The IGNITION: the vehicle's master state, OFF by default and latched per vehicle. A player sitting down in
    // the DRIVER seat turns the key and the engine cranks for `startup time`, then runs. It stays on while
    // anyone is aboard - switching seats does NOT shut the engine down - and it goes off the moment the vehicle
    // is empty (the next driver cranks it again).
    //
    // Derived on BOTH sides from the synced passenger list, with no extra synced field: both sides see the crew
    // arrive/leave on the same tick and derive the identical state. That matters because the engine's torque is
    // part of the physics the driver's client predicts - an ignition that disagreed between the two would be a
    // speed divergence. While it is OFF the vehicle also holds the handbrake (see handbrakeApplied).
    private boolean ignitionOn;
    // Whether a driver was aboard last tick (kept for the crank edge / diagnostics).
    private boolean hadDriverLastTick;
    // Turbo boost level in [0,1] - a first-order lag towards the rpm-dependent target, carried here
    // because it is stateful (docs §3.3). 0 whenever there is no turbo.
    private double boost;
    // The engine speed the tacho and the turbo see. Grounded it IS the derived `rpmAt(speed, gear)`;
    // airborne the wheels are unloaded, so it free-revs towards the throttle instead (docs §1.4), which
    // is also why it is a field rather than a pure function. Either way it NEVER feeds the thrust model
    // - driveAccel() derives its own rpm from road speed, so the gear/thrust path stays pure.
    private double displayRpm;
    // Compressor SHAFT speed of the turbo (0..1). Slow state: spools on the turbo's `lag` and coasts down on
    // its `coast` when there is no exhaust energy. The manifold pressure (`boost`, the value the gauge and the
    // torque read) is derived from it every tick - see TurboSpec for why the two are separate.
    private double turboShaft;
    // Last tick's HUD readings, snapshotted at the top of tick() so the gauge needles can be interpolated
    // with the frame's partial tick (see displayRpmAt / displayBoostAt / displaySpeedKmhAt). Without them the
    // needles only move on the 20 Hz tick and visibly step at higher frame rates.
    private double prevDisplayRpm;
    private double prevBoost;
    private double prevHudSpeed;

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
    // Below this accelerator demand the engine is "off the throttle" for the TURBO: the blow-off valve dumps
    // the intake and the boost collapses (see updateEngineSpeed). A keyboard pedal is 0 or 1, so this only
    // matters for a controller stick, where it keeps the very bottom of the travel from making boost.
    private static final float BOOST_LOAD_PEDAL_MIN = 0.05f;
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

    // Whether the steering locators include a front (z>0) / rear (z<0) axle.
    private boolean hasFrontSteeringWheels() {
        for (Vec3 t : this.turningWheelLocators) {
            if (t != null && t.z > 0.05) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRearSteeringWheels() {
        for (Vec3 t : this.turningWheelLocators) {
            if (t != null && t.z < -0.05) {
                return true;
            }
        }
        return false;
    }

    private boolean steersBothAxles() {
        return this.hasFrontSteeringWheels() && this.hasRearSteeringWheels();
    }

    // Full-lock FRONT visual steer angle, in degrees, from the chassis turning radius (bicycle model).
    // A four-wheel-steer chassis (m12: locators on both axles) counter-steers its rear by only
    // REAR_STEER_RATIO of the front tan: front tan = (wheelbase / turnRadius) / (1 + ratio), rear =
    // atan(ratio * front tan). Sum of the two tans is unchanged, so the authored radius is preserved
    // (m12 8 m: front 24.0 deg + rear 7.6 deg; previously both axles at 16.1 deg). Front-only chassis
    // (m274) are unchanged: atan(wheelbase / turnRadius).
    private float steerMaxDeg() {
        double tan = this.wheelbase / this.turnRadius;
        if (this.steersBothAxles()) {
            tan /= 1.0 + REAR_STEER_RATIO;
        }
        return (float) Math.toDegrees(Math.atan(tan));
    }

    // Renderer entry point: the visual rear steering angle (radians, signed like `getSteerAngle`) for a
    // given signed front angle. On a 4WS chassis tan(rear) = REAR_STEER_RATIO * tan(front); otherwise the
    // caller's legacy rear angle (the same magnitude, opposite visual sign) is returned unchanged.
    public float rearSteerRadFromFrontRad(float frontSteerRad) {
        if (!this.trackPhysics && this.steersBothAxles()) {
            return (float) Math.atan(Math.tan(frontSteerRad) * REAR_STEER_RATIO);
        }
        return frontSteerRad;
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
    // A hit only counts when a real share of the tick's movement was stopped. A hull riding up a slope has a
    // few percent of its movement shaved by the step-up, and `blocked / DT` turns that shave into a big
    // "impact" at speed (0.2 blocks in one tick = 4 m/s), which used to pop sparks and drain health for
    // climbing a hill.
    private static final double COLLISION_HARD_BLOCK = 0.5;
    private static final double MOVE_SUBSTEP = 0.5; // blocks per collision solve (see the substepped move)
    // --- Diagonal step assist (2026-11-24) -------------------------------------------------------------
    //
    // Vanilla's step-up DOES run when both horizontal axes are blocked (Entity.collide: `xBlocked ||
    // zBlocked`), but the way it searches - raise the whole AABB by up to maxUpStep and retry the combined
    // `dx, lift, dz` move - fails on a BLOCK CORNER: driving diagonally across the grid, the raised box is
    // still caught by the neighbouring column. The hull is then stopped short for that piece, which (a)
    // eats speed and (b) makes the collision test below read a big "blocked" share and pop sparks/damage
    // for a slope the tyres can climb. The fix is to retry the piece with a small upward offset OURSELVES,
    // and to keep that ONLY if it really buys the horizontal movement back: a wall or a tree gains nothing
    // from being raised, so the position is restored and the plain move is redone (see moveWithStepAssist).
    // Ascending, so the hull ends up as close to the surface as possible; a bigger lift is only tried when
    // the previous one was not enough.
    private static final double[] STEP_ASSIST_LIFTS = {0.08, 0.2, 0.45, 0.9, 1.6, 2.0}; // blocks
    private static final double STEP_ASSIST_TRIGGER = 0.90; // retry a piece that achieved less than this
    private static final double STEP_ASSIST_DONE = 0.97;    // a retry that achieves this much is kept
    // How far below the hull datum a probe's ground may be and still count as "riding a surface" for the
    // takeoff kick (see allProbesSupported). Deeper than this is an edge, not a launch ramp.
    private static final double ROLL_LAUNCH_DROP = 2.0;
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
        // Tick the last round left on, or a very old value (-1 sentinel = "never fired"). Drives the
        // ONE-SHOT fire clip on the client: the clip restarts per shot instead of looping under the
        // trigger (see TurretPartAnimation). Synced as an elapsed SECONDS value, not as a tick stamp, so
        // the two sides' tick origins never have to agree.
        int lastShotTick = -1;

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

        // Progress through the CURRENT loading cycle, 0..1 (1 = the rack is settled, nothing loading).
        // It is what clocks a `reload` clip on the client: a pack cannot know how long a clip should take
        // in ticks, but the rack already does. Belt-fed guns carry no cycle and report 1 (settled).
        float reloadProgress() {
            int total = this.weapon.reloadTimeTicks();
            if (!this.weapon.magazineFed() || total <= 0 || this.magazine >= this.weapon.magazineSize()) {
                return 1.0f; // no cycle on this gun, or the rack is full: nothing to animate
            }
            return Mth.clamp(1.0f - (float) this.reloadTicks / (float) total, 0.0f, 1.0f);
        }
    }

    // --- Physics state (server-side) ---
    private double speed;        // m/s along the velocity direction
    private float velocityYaw;   // horizontal direction of travel (degrees)
    private double yawRate;      // rad/s, heading angular velocity (steering inertia)
    private boolean drifting;    // grip lost, sliding
    private boolean handbrake;   // driver holds SPACE this tick: clutch out + ALL tyres locked (sliding)
    private boolean braking;     // driver is braking this tick: S forward, W in reverse, or handbrake
    private boolean brakeLockActive;  // foot brake exceeded the tyres' grip on a no-ABS chassis this tick: ALL tyres locked (sliding) + wheels visually frozen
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
    private double attitudeInertiaPitch = 1.0; // kg*m^2 about local X (pitch), mass + roll geometry
    private double attitudeInertiaRoll = 1.0;  // kg*m^2 about local Z (roll/lean)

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
        // A hull saved on its side/roof stays on its side/roof: the MODE and the attitude are restored, so a
        // reload cannot hand out a free righting (and the eject countdown keeps its progress).
        if (tag.contains("roll mode")) {
            this.rollMode = tag.getInt("roll mode");
            this.visualPitch = tag.getFloat("roll pitch");
            this.visualRoll = tag.getFloat("roll roll");
            this.prevVisualPitch = this.visualPitch;
            this.prevVisualRoll = this.visualRoll;
            }
        // Per-instance TUNE ("载具调教"): read before the first resolve so applyResolvedAttributes
        // folds the notches into the effective fields on the very first tick.
        if (tag.contains("tuning")) {
            this.tuning.load(tag.getCompound("tuning"));
            this.tuningPristine = false;
        }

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
        // Per-instance TUNE ("载具调教"): rides with the vehicle entity (see VehicleTuning).
        tag.put("tuning", this.tuning.save());
        if (this.faultMask != 0) {
            tag.putInt("faults", this.faultMask);
        }
        // Rollover condition of the hull (see readAdditionalSaveData): a vehicle saved on its side stays
        // on its side, with the same attitude and the same eject countdown.
        if (this.rollMode != ROLL_NORMAL) {
            tag.putInt("roll mode", this.rollMode);
            tag.putFloat("roll pitch", this.visualPitch);
            tag.putFloat("roll roll", this.visualRoll);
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
        this.baseMass = Math.max(0.1, v.mass());
        this.mass = this.baseMass;
        this.maxHealth = (float) Math.max(1.0, v.health());
        this.turnRadius = Math.max(0.5, v.base().turningRadius() * v.turnRadiusMultiplier());
        this.lockTriggerRatio = v.lockTriggerRatio();
        this.baseLockMaxRatio = v.lockMaxRatio();
        this.lockMaxRatio = this.baseLockMaxRatio;
        this.reliability = v.reliability();
        this.tankSize = v.tankSize();
        if (this.fuelLevel > this.tankSize) {
            this.fuelLevel = Math.max(0.0, this.tankSize); // the pack shrank the tank
        }
        this.longitudinalFriction = Math.max(0.01, v.longitudinalFriction());
        this.lateralFriction = Math.max(0.01, v.lateralFriction());
        this.baseDriveTorqueBias = Mth.clamp(v.base().driveTorqueBias(), 0.0, 1.0);
        this.driveTorqueBias = this.baseDriveTorqueBias;
        this.overcomingHeights = Math.max(0.1, v.overcomingHeights());
        this.startupTicksTotal = Math.max(0, v.startupTicks());
        this.electronicStability = v.electronicStability();
        this.baseSteerWithView = v.steerWithView();
        this.steerWithView = this.baseSteerWithView;
        this.accelerationPhases = v.accelerationPhases();
        this.fuel = v.fuel();
        this.maxFuelConsumption = v.maxFuelConsumption();
        this.maxSpeed = Math.max(1.0, v.maxSpeed());
        this.breakingEfficiency = Math.max(0.0, v.base().breakingEfficiency());
        this.airResistance = Math.max(0.0, v.base().airResistance());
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
        this.springForceRate = Math.max(0.05, v.base().springForceRate());
        // `roll.angle per g`: the chassis's body-lean sensitivity (already defaulted to 6.0 by the parser).
        this.rollAnglePerG = Math.max(0.0, v.base().rollAnglePerG());
        // The rollover box: the locator quad (above) raised by `roll.height`, with the mass centre that
        // picks the detection face. See the ROLL_* block further down.
        this.rollHeight = Math.max(BaseVehicleData.MIN_ROLL_EXTENT, v.base().rollHeight());
        this.baseRollMassCenter = v.base().rollMassCenter();
        this.rollMassCenter = this.baseRollMassCenter;

        if (this.trackPhysics) {
            if (!v.base().trackLocators().isEmpty()) {
                this.wheelLocators = v.base().trackLocators();
            }
            this.turningWheelLocators = this.wheelLocators;
            this.steeringAxisLocal = centroidXZ(this.wheelLocators);
            this.trackGauge = Math.max(0.3, trackGaugeOf(this.wheelLocators));
        }
        this.updateAttitudeInertia();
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
        if (!Objects.equals(v.powertrain(), this.basePowertrain)) {
            this.basePowertrain = v.powertrain();
            this.powertrain = v.powertrain();
            this.gear = 1;
            this.reverseGear = 1;
            this.reverseShiftCooldown = 0;
            this.shiftTimer = 0;
            this.boost = 0.0;
            this.turboShaft = 0.0;
            this.displayRpm = 0.0;
        }
        // Fold the per-instance TUNE ("载具调教") into the effective fields; every resolve re-bases
        // the notches on the freshly resolved pack values.
        this.applyTuning();

        // Server-side diagnostic: confirms the resolved stability curve. Empty [] = the electronics
        // part isn't loaded/equipped (a stale config/haloomnimotive/packs copy without the new file).
        if (!this.level().isClientSide && HaloOmniMotive.LOGGER.isDebugEnabled()) {
            HaloOmniMotive.LOGGER.debug("vehicle_wheel '{}' resolved: mass={}kg grip={}g topSpeed={}km/h electronicStability={}",
                    this.entityData.get(VEHICLE), (int) this.mass,
                    Math.max(this.lateralFriction, this.longitudinalFriction),
                    (int) this.getMaxSpeedKmh(), this.electronicStability);
        }
    }

    // Fold the current TUNE notches ("载具调教") into the EFFECTIVE fields the physics reads. Runs
    // after every resolve (the pack's resolved values are the BASE) and whenever a notch set arrives
    // (console apply on the server / VehicleTunePayload on the driver's client). Idempotent.
    private void applyTuning() {
        // A never-tuned vehicle keeps its authored high-speed lock, expressed on the slider's own
        // 0 = 不锁 .. 10 = 锁死 scale, instead of starting at 0 and silently changing the handling.
        if (this.tuningPristine) {
            this.tuning.steerLock = Math.round((float) ((1.0 - this.baseLockMaxRatio) / VehicleTuning.LOCK_STEP));
        }
        // High-speed steering lock.
        this.lockMaxRatio = this.tuning.lockMaxRatio();
        // Drive torque distribution (驱动重心): the front/rear share of the drive demand.
        this.driveTorqueBias = this.tuning.driveTorqueBias(this.baseDriveTorqueBias);
        // ONE electronics master switch (user: "电子设备全部合为一个"): traction control + ABS + the
        // drift stability curve + the halo view steering all follow it. A vehicle with no electronic
        // part cannot switch it on.
        boolean hasElectronics = !this.electronicStability.isEmpty() || this.baseSteerWithView;
        this.electronicsActive = this.tuning.electronicsOn && hasElectronics;
        this.steerWithView = this.baseSteerWithView && this.tuning.electronicsOn;
        this.tunedTcCut = this.tuning.tcMaxCut();
        this.tunedAbsLimit = this.tuning.absLimit();
        this.brakeBiasFront = this.tuning.brakeBiasFront();
        this.frontLatFactor = this.tuning.frontLatFactor();
        this.rearLatFactor = this.tuning.rearLatFactor();
        // Ballast: the blocks sit at the chassis ends, LOW (rollHeight x 0.25), so adding weight both
        // moves the mass centre out and drops it; the total mass drives the mass-scaled accel/brake/
        // coast and the rollover inertia. Same clamps as the pack parser (PackManager).
        double ballast = this.tuning.ballastKg();
        double total = Math.max(50.0, this.baseMass + ballast);
        this.mass = total;
        double halfX = 0.05;
        double halfZ = 0.05;
        for (int i = 0; i < this.wheelLocators.size(); i++) {
            Vec3 p = this.wheelLocators.get(i);
            if (p == null) {
                continue;
            }
            halfX = Math.max(halfX, Math.abs(p.x));
            halfZ = Math.max(halfZ, Math.abs(p.z));
        }
        double mountY = this.rollHeight * VehicleTuning.BALLAST_MOUNT_HEIGHT_RATIO;
        double frontM = this.tuning.ballastFront * (double) VehicleTuning.BALLAST_KG_PER_NOTCH;
        double rearM = this.tuning.ballastRear * (double) VehicleTuning.BALLAST_KG_PER_NOTCH;
        Vec3 base = this.baseRollMassCenter;
        double cgX = base.x * this.baseMass / total; // the ballast is on the centreline: no x shift
        double cgY = (base.y * this.baseMass + (frontM + rearM) * mountY) / total;
        double cgZ = (base.z * this.baseMass + (frontM - rearM) * halfZ) / total;
        this.rollMassCenter = new Vec3(
                Mth.clamp(cgX, -halfX * 0.98, halfX * 0.98),
                Mth.clamp(cgY, 0.05, Math.max(0.06, this.rollHeight - 0.05)),
                Mth.clamp(cgZ, -halfZ * 0.98, halfZ * 0.98));
        // Gear ratios x final drive x turbo spool points: rebuild the EFFECTIVE Powertrain from the
        // resolved base when any of them is tuned; otherwise it IS the base.
        if (this.basePowertrain != null) {
            Powertrain pt = this.basePowertrain;
            int gears = pt.gearCount();
            boolean gearsTuned = this.tuning.finalDrive != 0;
            for (int i = 0; i < Math.min(gears, VehicleTuning.MAX_GEARS); i++) {
                if (this.tuning.gear[i] != 0) {
                    gearsTuned = true;
                    break;
                }
            }
            TurboSpec turbo = pt.turbo();
            boolean turboTuned = turbo != null
                    && (this.tuning.turboFront != 0 || this.tuning.turboBack != 0);
            if (gearsTuned || turboTuned) {
                java.util.List<Double> ratios = new ArrayList<>(gears);
                for (int g = 1; g <= gears; g++) {
                    int notch = g - 1 < VehicleTuning.MAX_GEARS ? this.tuning.gear[g - 1] : 0;
                    ratios.add(Math.max(0.05, pt.gearbox().ratio(g) * (1.0 + notch * 0.05)));
                }
                double finalDrive = Math.max(0.05,
                        pt.gearbox().finalDrive() * (1.0 + this.tuning.finalDrive * 0.05));
                Gearbox box = new Gearbox(ratios, finalDrive, pt.gearbox().reverseRatio(),
                        pt.gearbox().shiftTimeTicks(), pt.gearbox().reverseRatios());
                if (turboTuned) {
                    // 前段 = where boost starts (spin up), 后段 = where it tops out (full boost);
                    // spin-up stays strictly below full boost no matter where the notches land.
                    double spinUp = Mth.clamp(turbo.spinUpRatio() + this.tuning.turboFront * 0.01, 0.0, 0.95);
                    double full = Mth.clamp(turbo.fullBoostRatio() + this.tuning.turboBack * 0.01,
                            spinUp + 0.05, 1.0);
                    turbo = new TurboSpec(turbo.boostGain(), spinUp, full, turbo.lagSeconds(),
                            turbo.dumpLagSeconds(), turbo.coastSeconds(), turbo.shiftDrop());
                }
                this.powertrain = new Powertrain(pt.engine(), box, pt.wheelRadius(), turbo, pt.efficiency());
            } else {
                this.powertrain = this.basePowertrain;
            }
        }
        this.updateAttitudeInertia();
    }

    // Gear for a road speed with the TUNED red/blue lines. Untuned it is exactly the pure speed table
    // (Powertrain.gearFor). With a red/blue gap the walk becomes hysteresis: up through the RED line,
    // down through the BLUE line, so the box cannot flutter on one boundary. updateGear's load-aware
    // scheduling operates on whatever this returns.
    private int tunedGearFor(double speedMs) {
        Powertrain pt = this.powertrain;
        if (pt == null) {
            return 1;
        }
        if (!this.tuning.shiftTuned()) {
            return pt.gearFor(speedMs);
        }
        double redRpm = pt.shiftUpRpm() + this.tuning.shiftRed * VehicleTuning.RED_BLUE_RPM_STEP;
        double blueRpm = redRpm + this.tuning.shiftBlue * VehicleTuning.RED_BLUE_RPM_STEP;
        int n = pt.gearCount();
        double v = Math.abs(speedMs);
        int g = Mth.clamp(this.gear, 1, n);
        while (g < n && v >= pt.speedAtRpm(g, redRpm)) {
            g++;
        }
        while (g > 1 && v < pt.speedAtRpm(g - 1, blueRpm)) {
            g--;
        }
        return g;
    }

    // --- TUNE accessors: the studio console (StudioCmdBlockEntity.tuneInfo / requestTune) and the
    // VehicleTunePayload handler read/adopt the notch set through these. ---
    public int[] tuningNotches() {
        return this.tuning.toArray(this.powertrain != null ? this.powertrain.gearCount() : 0);
    }

    public void applyTuningNotches(int[] notches) {
        this.tuning.fromArray(notches);
        this.tuningPristine = false;
        this.applyTuning();
    }

    public boolean hasElectronicsPart() {
        return !this.electronicStability.isEmpty() || this.baseSteerWithView;
    }

    public boolean hasTurboPart() {
        return this.powertrain != null && this.powertrain.hasTurbo();
    }

    public int tuneGearCount() {
        return this.powertrain == null ? 0 : Math.min(this.powertrain.gearCount(), VehicleTuning.MAX_GEARS);
    }

    public double tuneShiftUpRpm() {
        return this.powertrain == null ? 0.0 : this.powertrain.shiftUpRpm();
    }

    public double tuneRedlineRpm() {
        return this.powertrain == null ? 0.0 : this.powertrain.redline();
    }

    public double tuneBaseMass() {
        return this.baseMass;
    }

    // Display bases for the console's slider value texts (percentages so the payload stays compact).
    public int tuneLockMaxBasePct() {
        return (int) Math.round(this.baseLockMaxRatio * 100.0);
    }

    public int tuneTurboSpinPct() {
        TurboSpec turbo = this.basePowertrain == null ? null : this.basePowertrain.turbo();
        return turbo == null ? 0 : (int) Math.round(turbo.spinUpRatio() * 100.0);
    }

    public int tuneTurboFullPct() {
        TurboSpec turbo = this.basePowertrain == null ? null : this.basePowertrain.turbo();
        return turbo == null ? 0 : (int) Math.round(turbo.fullBoostRatio() * 100.0);
    }

    // The drive-bias slider only exists when the wheels actually span a front/rear axle - a tracked
    // hull or a single-axle layout has no "front drive vs rear drive" to shift (user: "如果驱动轮
    // 不存在前后说法的话就不显示这个").
    public boolean tuneDriveBiasCapable() {
        if (this.trackPhysics) {
            return false;
        }
        double minZ = 0.0;
        double maxZ = 0.0;
        for (int i = 0; i < this.wheelLocators.size(); i++) {
            Vec3 p = this.wheelLocators.get(i);
            if (p == null) {
                continue;
            }
            if (i == 0) {
                minZ = maxZ = p.z;
            } else {
                minZ = Math.min(minZ, p.z);
                maxZ = Math.max(maxZ, p.z);
            }
        }
        return maxZ - minZ > 0.1;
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

    // --- Tyre slip state (friction model, docs/new-physics.md §14) --------------------------------
    // `wheelSpin` = "driving and the friction budget is saturated" (wheeled friction ellipse; for tracks
    // also the low-speed throttle pivot). The flag feeds the tachometer free-rev (airborneRpm), the faster
    // wheel animation via getWheelSpinRate() (engine displayRpm -> gear ratio -> tyre radius) and tyre smoke.
    private static final double SLIP_WHEEL_VISUAL_SCALE = 3.0;
    private static final int SLIP_SMOKE_COUNT = 3;
    // LAUNCH SLIP VISUAL (2026-12-29 user: "轮胎空转的动画效果没做出来…只是没有动画"): on street
    // tyres the m12's launch demand (~0.53 g) can never reach the ~1 g grip ceiling, so a floored
    // launch showed FROZEN wheels (wheelSpin only fires at full saturation, e.g. drift tyres). A
    // real launch slips the clutch: the driven wheels blur toward the ENGINE's rate, scaled by how
    // CLOSE the demand is to the grip ceiling (launchSlipDemand) and fading out with road speed.
    // Purely visual - the friction, smoke and damage stay physical.
    private static final double LAUNCH_SLIP_FADE_SPEED = 6.0;  // m/s road speed where the visual slip is gone
    private static final double LAUNCH_SLIP_MIN_PEDAL = 0.5;   // throttle below this never shows slip
    private static final double LAUNCH_SLIP_MIN_DEMAND = 0.5;  // demand/ceiling below this is nowhere near slipping

    private boolean wheelSpin;    // tyres are slipping: they spin, the vehicle does not
    // The most-loaded driven patch's |fLonDemand|/capLon of the last friction solve (wheeled,
    // pre-scale): 1.0 = sitting on the grip ceiling. Feeds the LAUNCH SLIP VISUAL only.
    private double launchSlipDemand;
    // Traction control (2026-12-28): vehicles with an electronic-devices stability curve get a SMALL
    // drive-torque cut while the driven tyres slip (longitudinal tractionSlip) or the hull is drifting.
    // tractionSlip deliberately excludes the forced `wheelSpin` of a tracked pivot-in-place request.
    private boolean tractionSlip; // previous friction solve: anyDrive && anyLongSlip
    private double tractionControlCut; // 0..tunedTcCut, smoothed; drive output is multiplied by 1-cut
    private static final double TRACTION_CONTROL_ATTACK_RATE = 12.0; // 1/s exponential attack (~63% in 0.083s)
    private static final double TRACTION_CONTROL_RELEASE_RATE = 4.0; // 1/s exponential release (~63% in 0.25s)

    // --- Vehicle TUNE ("载具调教", the studio console's second page; 2026-12-29) -------------------
    // One notch set per vehicle instance, NBT-persisted ("tuning"); the console edits it, the driver's
    // client adopts it via VehicleTunePayload so its prediction matches. BASE = what the pack resolved;
    // applyTuning() folds the notches into the EFFECTIVE fields the physics already reads.
    private final VehicleTuning tuning = new VehicleTuning();
    // True until a tuning tag is loaded from NBT or an apply arrives: a pristine vehicle seeds its
    // lock notch from the authored lockMaxRatio instead of starting at 0 (= 不锁).
    private boolean tuningPristine = true;
    private boolean baseSteerWithView;            // part-provided view steering, before the electronics switch
    private double baseLockMaxRatio = 0.7;
    private double baseMass = REF_MASS;
    private Vec3 baseRollMassCenter = BaseVehicleData.DEFAULT_ROLL_MASS_CENTER;
    private Powertrain basePowertrain;            // resolved, UNTUNED (drivetrain-change detection compares this)
    private double baseDriveTorqueBias = 0.5;     // chassis driveTorqueBias, before the tune
    private boolean electronicsActive = true;     // the master switch actually in force
    private double tunedAbsLimit = 0.9;           // tuning.absLimit() (defaults = the shipped ABS 0.9)
    private double tunedTcCut = 0.15;              // tuning.tcMaxCut() (defaults = the shipped TC 15%)
    private double brakeBiasFront = 0.5;          // front share of the brake demand (rear gets the rest)
    private double frontLatFactor = 1.0;          // oversteer/understeer lateral split (front x rear == 1)
    private double rearLatFactor = 1.0;
    private UUID lastDriverId;                    // server: re-send the tune when the driver changes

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

    // Whether the driver is holding the handbrake. The key is the vanilla jump flag (SPACE by
    // default): the local player copies input.jumping into it every tick and the server receives the
    // same bit through ServerboundPlayerInputPacket, so both sides read the handbrake from one input
    // that is already synchronized - no extra payload, and the client's prediction cannot lag it.
    // `jumping` is protected on LivingEntity; the mixin accessor is the read.
    private boolean isHandbrakeHeld(@Nullable Player driver) {
        return driver != null && ((LivingEntityJumpingAccessor) driver).hmIsJumping();
    }

    // The handbrake as the PHYSICS sees it: the driver's key, OR forced on while the ignition is OFF. A vehicle
    // with nobody in it has no key, so it must not roll away - the master state parks it exactly like a held
    // handbrake (docs/new-physics.md §9 is the manual one; this is the same lever, applied by the ignition).
    // Cranking does NOT count as off: the key is already turned, and the engine catches right after.
    private boolean handbrakeApplied(@Nullable Player driver) {
        return !this.ignitionOn || this.isHandbrakeHeld(driver);
    }

    // The ACCELERATOR pedal as a normalised 0..1 demand, from the raw forward/back axis. This is the ONE
    // place the input axis becomes a pedal, so the engine speed, the tachometer, the engine audio's
    // loaded/coasting layers and the traction limit all agree about what the driver is asking for:
    //
    //   - not reversing: W (`zza > 0`) drives; S is the BRAKE and reads 0.
    //   - reversing:     S (`zza < 0`) drives (that is the accelerator in reverse); W is the brake, reads 0.
    //   - handbrake held, or nobody driving: 0 (the clutch is out / there is no foot).
    //
    // Reading `|zza|` instead - which both the reversing branch and the whole airborne branch used to do -
    // makes the BRAKE pedal look like full throttle. In mid-air that meant "step on the brake" revved the
    // engine to the redline instead of letting it fall to idle.
    private static float acceleratorPedal(@Nullable Player driver, boolean reversing, boolean handbrake) {
        if (driver == null || handbrake) {
            return 0.0f;
        }
        float pedal = reversing ? Math.max(0.0f, -driver.zza) : Math.max(0.0f, driver.zza);
        return Math.min(1.0f, pedal);
    }

    // --- Throttle hold: the Shift "press this pedal and keep it there" ---------------------------------
    //
    // Holding the sneak key (Shift) with NEITHER pedal pressed hands the accelerator over: the assist works
    // out the pedal that carries the vehicle at the speed it has RIGHT NOW, snaps the foot to that position
    // and then leaves it alone.
    //
    // "LEAVES IT ALONE" IS THE WHOLE POINT (2026-11-24). It is a THROTTLE hold, not a speed hold: a hill
    // costs speed, a descent gains it, a drift scrubs it - and the pedal does not move to take any of that
    // back. The driver asked for "keep this much throttle", which is what a foot does; correcting the speed
    // would be cruise control, which this is deliberately not (docs/new-physics.md §12).
    //
    //   pedal* = (drag + grade) / (thrust + drag)      // solved ONCE, at the moment of engage, then frozen
    //
    // `drag` is the same NATURAL_DECEL the friction solver applies, and it appears on BOTH sides because
    // the drive branch scales it by (1 - pedal) (see updateFrictionPhysics): a lifted pedal still winds the
    // drivetrain down, so holding a speed takes a small positive pedal rather than a knife edge at 0.
    //
    // Both sides run this from the same synced inputs (the driver's key + W/S axis + the vehicle's own
    // speed and grade), so the driver's prediction and the server agree on the pedal.
    private boolean cruiseActive;      // the assist is holding the pedal this tick
    private double cruisePedal;        // 0..1, the pedal it is holding - captured once, then frozen
    // The stabiliser KEY (sneak / Shift), as held by the driver.
    //
    // WHY THIS IS NOT `driver.isShiftKeyDown()`. Vanilla consumes the sneak flag while a player is riding:
    // `LocalPlayer.rideTick` clears `input.shiftKeyDown` whenever the player wants out (inside a vehicle
    // that is ALWAYS, since `Player.wantsToStopRiding()` is just `isShiftKeyDown()`), and the server's
    // `Player.rideTick` calls `setShiftKeyDown(false)` for the same reason. `LocalPlayer.isShiftKeyDown()`
    // returns exactly that cleared field, and the input packet carries the same cleared value - so both
    // sides read "not sneaking" a few ticks into every hold and the assist never ran at all.
    //
    // The client therefore sends the RAW key (`Options.keyShift.isDown()`, which the clearing does not
    // touch) whenever it changes, through VehicleActionPayload.CRUISE, and this field is what the physics
    // reads on both sides.
    private boolean cruiseKey;

    // The driver's stabiliser key, held (client: the raw key; server: the last CRUISE action received).
    // The HUD marks the speed readout with a dash on each side while this is true - on EVERY tick the key
    // is down, pedals or not, because it reports the key and not the assist.
    public boolean isCruiseKeyHeld() {
        return this.cruiseKey;
    }

    // Sets the held state; returns true when it actually changed (the client uses that to decide to send).
    public boolean setCruiseKey(boolean held) {
        boolean changed = this.cruiseKey != held;
        this.cruiseKey = held;
        return changed;
    }

    // The pedal THIS TICK, for the physics. The public getter exists for the HUD and the sound mixer and
    // reads the synced copy on a remote/authoritative instance; the physics must use what was computed
    // here, or the server would drive every tick with a previous tick's value.
    private double pedal() {
        return Mth.clamp(this.throttleLevel, 0.0, 1.0);
    }

    // Folds the driver's input into `cruiseActive` / `cruisePedal` for this tick.
    // Called BEFORE the pedal and the drive branches are chosen, from updatePhysics.
    private void updateCruiseAssist(@Nullable Player driver, boolean w, boolean s, boolean handbrake) {
        // Nobody driving: forget the key, so a stale "held" cannot greet the next driver.
        if (driver == null) {
            this.cruiseKey = false;
        }
        // The assist needs a driver, the key, a running engine... and NO pedal under the driver's foot.
        // Working a pedal always wins: the assist never fights the driver's foot.
        boolean held = driver != null && this.cruiseKey && this.isEngineRunning();
        if (!held || handbrake || w || s) {
            this.cruiseActive = false;
            this.cruisePedal = 0.0;
            return;
        }
        if (!this.cruiseActive) {
            // Engage: capture the pedal that carries the CURRENT speed, and SNAP the foot there. The snap
            // matters now that nothing corrects afterwards: easing from a lifted pedal spends a fraction of
            // a second under-thrust, and the speed lost in it is never taken back (measured: 45 -> 43.9 km/h
            // on the flat with a 0.25 s ease).
            this.cruiseActive = true;
            this.cruisePedal = this.holdPedal();
        }
        // ...and that is the whole tick: the pedal is captured once, then frozen. That is what makes a hill
        // cost speed and a descent gain it, instead of being corrected back.
    }

    // The pedal that carries the vehicle at exactly its CURRENT speed: the thrust has to pay for the
    // drivetrain drag (the (1 - pedal) term in updateFrictionPhysics) and the slope, and nothing else.
    // Solved once, when the hold engages; from then on it is frozen - that is what makes a hill cost speed
    // instead of being corrected.
    private double holdPedal() {
        double thrust = this.fullPedalThrust();
        double drag = this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL));
        if (thrust <= 0.0) {
            return 0.0;
        }
        // The friction solver's drag is `NATURAL_DECEL * (1 - pedal)` (see updateFrictionPhysics); it is
        // zero at a standstill because a contact patch that is not moving has no slip to dissipate. Hold
        // the pedal at zero there so engaging the assist from rest does not creep; the slope piece is the
        // same `g * tan(theta)` the solver applies (gradeResistance also carries the old rolling term).
        if (this.speed < 0.05) {
            return 0.0;
        }
        return Mth.clamp((drag + this.slopeAccel()) / (thrust + drag), 0.0, 1.0);
    }

    // The thrust ONE UNIT OF PEDAL is worth, WITHOUT the shift torque cut. The hold solves its pedal
    // against this because a driver keeps their foot where it is through a shift - the cut then removes the
    // thrust for those ticks exactly as it does for a keyboard pedal.
    private double fullPedalThrust() {
        if (!this.isEngineRunning() || this.drivetrainFrozen()) {
            return 0.0;
        }
        if (this.powertrain == null) {
            return massScaled(this.getAcceleration(this.speed))
                    * this.trackDriveEfficiency() * this.driveThrustFactor();
        }
        return (this.reversing
                ? this.powertrain.driveAccelReverseLaunching(this.speed, this.mass, this.boost, this.reverseGear)
                : this.powertrain.driveAccelLaunching(this.speed, this.gear, this.mass, this.boost))
                * this.trackDriveEfficiency() * this.driveThrustFactor();
    }

    // The assist is holding the pedal (the HUD does NOT use this - it marks the speed while the KEY is
    // held, pedals or not; see isCruiseKeyHeld).
    public boolean isCruiseActive() {
        return this.cruiseActive;
    }

    // The pedal the assist is holding, 0..1 (0 when inactive).
    public double getCruisePedal() {
        return this.cruiseActive ? this.cruisePedal : 0.0;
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
        int next = this.tunedGearFor(this.speed);
        if (next == this.gear) {
            this.gearDownHoldTicks = 0; // the demand is gone, so any accumulated hold is void
            return;
        }
        int direction = Integer.signum(next - this.gear);
        boolean downshift = direction < 0;
        boolean pedalDown = this.pedal() > 0.0;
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

    // The gearbox is FROZEN while the hull is over (updateGear only runs inside the grounded physics), so
    // after a rollover it is still in whatever gear the vehicle was in at the speed it went over at.
    // Recovering at a walking pace therefore left it in, say, 6th: the thrust at that gearing is ~0, and the
    // box needs a DOWNSHIFT, which the on-throttle hold then delays by a full second
    // (GEAR_DOWNSHIFT_HOLD_TICKS = 21) and the cooldown by another 0.55 s - during which the tacho sits at
    // idle because `rpmUnderLoad(0, 6)` is clamped to it. That is the "no power for a moment after it comes
    // right, until the revs bottom out": the drive was never cut, the box was simply in the wrong gear and
    // waiting. Selecting the gear for the CURRENT speed and clearing the hold / cooldown / shift cut makes
    // the drive available on the recovery tick.
    private void resyncDrivetrain() {
        if (this.powertrain == null) {
            return;
        }
        this.gear = Mth.clamp(this.powertrain.gearFor(this.speed), 1, this.powertrain.gearCount());
        this.reverseGear = this.powertrain.reverseGearFor(this.speed);
        this.shiftTimer = 0;
        this.gearDownHoldTicks = 0;
        this.gearCooldownTicks = 0;
        this.gearCooldownDir = 0;
        this.reverseShiftCooldown = 0;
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
            return massScaled(this.getAcceleration(this.speed)) * this.trackDriveEfficiency() * this.driveThrustFactor()
                    * (1.0 - this.tractionControlCut);
        }
        double cut = this.shiftTimer > 0 ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
        // driveAccelLaunching, not driveAccel: in 1st the clutch may still be slipping and holding the crank
        // at its torque peak, which is what lets a powerful vehicle break the tires loose from a standstill
        // (docs/grade.md §6.2). Above the slip speed the two are identical.
        return this.powertrain.driveAccelLaunching(this.speed, this.gear, this.mass, this.boost)
                * cut * this.trackDriveEfficiency() * this.driveThrustFactor() * (1.0 - this.tractionControlCut);
    }

    // Advance the IGNITION and the crank. Run once per tick, on BOTH sides.
    //
    //   - Nobody aboard                      -> key OFF: the crank loses whatever it had, the engine stops, the
    //                                           handbrake comes on (handbrakeApplied) and the next driver cranks
    //                                           from the start.
    //   - A player in the DRIVER seat, key off -> turn the key: arm the crank for `startup time`. A seat CHANGE
    //                                           never lands here, because the key is already on while the crew
    //                                           is aboard - that is what keeps the engine running through an
    //                                           X-switch to a passenger seat and back.
    //   - Key on                              -> count the crank down.
    private void updateEngineStart() {
        boolean hasDriver = this.hasDriver();
        if (!this.hasCrew()) {
            // KEY OFF, but only once the vehicle has really been empty for a moment. A ONE-TICK gap in the
            // crew list (a passenger sync hiccup - and a rollover is exactly when the seat/rider state is
            // being rewritten) used to turn the key off, and the next tick turned it back on WITH A FULL
            // RE-CRANK: the V8's `startup time: 40` then cost 2 s of dead throttle with the tacho pinned at
            // 0 - which is what "翻倒正回来之后动力被切断、转速归零、过一会儿才恢复" was. Nothing that brief
            // should stop an engine; a driver who really got out is still caught 0.5 s later.
            if (++this.crewEmptyTicks >= KEY_OFF_EMPTY_TICKS) {
                this.ignitionOn = false;
                this.startupTicksLeft = 0;
            }
        } else {
            this.crewEmptyTicks = 0;
            // Count the crank DOWN FIRST, then arm a fresh one. Arming before counting spent a tick on the
            // mount tick itself, so a `startup time` of N held the engine back for only N-1 ticks.
            if (this.startupTicksLeft > 0) {
                this.startupTicksLeft--;
            }
            if (!this.ignitionOn && hasDriver) {
                this.ignitionOn = true;
                this.startupTicksLeft = this.startupTicksTotal;
            }
        }
        this.hadDriverLastTick = hasDriver;
    }

    // Whether any PLAYER is aboard (driver or passenger). The ignition latches on this, not on the driver seat,
    // so a seat change cannot stop the engine - see updateEngineStart.
    private boolean hasCrew() {
        for (Entity passenger : this.getPassengers()) {
            if (passenger instanceof Player) {
                return true;
            }
        }
        return false;
    }

    // Whether the key is turned: cranking OR running. This is the master state the lights and the engine audio
    // follow, and it stays on while anyone is aboard.
    public boolean isIgnitionOn() {
        return this.ignitionOn;
    }

    // Whether the engine is RUNNING: the key is on, the crank has finished and there is fuel in the tank.
    // Everything the engine produces is gated on this - torque, rpm, boost, the light blooms and the loop audio
    // (the ignition one-shot is not, since it IS the cranking sound). A vehicle with no `startup time` is running
    // the moment a driver sits down.
    public boolean isEngineRunning() {
        // A knocked-out engine (see the armour model) produces nothing: the crank cannot complete.
        return this.ignitionOn && this.startupTicksLeft <= 0 && !this.isEngineDamaged() && this.hasFuel();
    }

    // Whether the engine is cranking right now (key on, startup time still counting).
    public boolean isEngineCranking() {
        return this.ignitionOn && this.startupTicksLeft > 0;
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
    // Refuelling is the studio's job: a gas station inside the same studio footprint fills any vehicle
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
            return massScaled(REVERSE_ACCEL) * (1.0 - this.tractionControlCut);
        }
        double cut = this.shiftTimer > 0 ? Powertrain.SHIFT_TORQUE_SCALE : 1.0;
        // Reverse launches through the clutch exactly like 1st does (see forwardDriveAccel).
        return this.powertrain.driveAccelReverseLaunching(this.speed, this.mass, this.boost, this.reverseGear)
                * cut * this.trackDriveEfficiency() * this.driveThrustFactor() * (1.0 - this.tractionControlCut);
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
    //              towards the accelerator (docs §1.4).
    //
    // `pedal` is a normalised 0..1 ACCELERATOR demand - NOT the raw `zza` input axis. Both callers pass the
    // already-normalised pedal (VehicleWheelEntity.throttleLevel / the airborne branch): while driving
    // forward S is the brake and must read 0, and while reversing W is the brake. Passing the raw axis here
    // (and taking its absolute value downstream) made the engine rev when the driver stepped on the BRAKE
    // in mid-air - i.e. exactly when they asked to slow down.
    private void updateEngineSpeed(boolean grounded, double pedal, boolean handbrake) {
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
            this.turboShaft = 0.0;
            return;
        }
        double target;
        if (handbrake && pedal <= 1.0e-9) {
            target = this.powertrain.idleRpm();
        } else if (handbrake) {
            // HANDBRAKE THROTTLE REV (2026-12-29): wheels locked, foot on the gas - the clutch
            // slips and the crank free-revs toward the throttle like a burnout line. The wheels
            // themselves stay FROZEN (locked tyres do not spin); this is the readout half of the
            // "hold the handbrake and floor it" animation. Off the throttle it still reads idle.
            target = this.powertrain.airborneRpm(pedal, this.displayRpm, DT);
        } else if (grounded) {
            target = this.wheelSpin
                    // Tires slipping: the crank is no longer tied to road speed either, so it free-revs
                    // towards the accelerator exactly as it does in the air. Without this the vehicle
                    // standing still on a slope pinned the tacho at idle (rpmAt(0, gear) == idle) while
                    // the driver held full throttle - the "the engine is not even turning" report.
                    ? this.powertrain.airborneRpm(pedal, this.displayRpm, DT)
                    // rpmUnderLoad, not rpmAt/rpmReverse: on a launch the clutch is still slipping, so the
                    // needle (and the engine mix, which reads this) flares to the launch speed the thrust
                    // model is using at that same moment. With the throttle released it is the plain geared
                    // value, so a parked car still idles.
                    : this.isReversing()
                            ? this.powertrain.rpmUnderLoadReverse(this.speed, this.reverseGear,
                                    pedal > 0.0)
                            : this.powertrain.rpmUnderLoad(this.speed, this.gear, pedal > 0.0);
        } else {
            target = this.powertrain.airborneRpm(pedal, this.displayRpm, DT);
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
        // The TURBO has two states (see TurboSpec):
        //   turboShaft - the compressor shaft. Spools on `lag`, and coasts down on `coast` while there is no
        //                exhaust energy (a lift, or the torque cut of a shift) - it does NOT stop with the
        //                throttle, which is why the boost comes straight back afterwards;
        //   boost      - the manifold pressure the gauge and driveAccel() use. It follows shaft x gate FAST:
        //                filling is tens of milliseconds, and shut throttle empties it through the blow-off.
        // `pedalDown` is the driver's foot (0..1 demand); `cutting` is the gearbox's torque cut. A keyboard
        // pedal gives 0 or 1, so the gate reads as an on/off BOV for them and as a smooth one on a stick.
        boolean pedalDown = pedal > BOOST_LOAD_PEDAL_MIN && !handbrake;
        boolean cutting = this.shiftTimer > 0;
        this.turboShaft = this.powertrain.stepTurboShaft(this.turboShaft, this.displayRpm, pedalDown, cutting, DT);
        this.boost = this.powertrain.stepManifold(this.boost, this.turboShaft, pedalDown, cutting, DT);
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

    // Body lean per G, weight-scaled: the chassis's `roll.angle per g` is tuned for REF_MASS; heavier
    // vehicles lean less per G (more planted), lighter ones lean more. A chassis that authors no `roll`
    // block resolves to 6 deg/g, so the m12 (2865 kg) stays close to the historical ~6.3 -
    // see docs/new-physics.md §7 and docs/m12datasample.md.
    private double tiltDegPerG() {
        // `spring force rate` divides the lean: 2 = half the G-force tilt, 0.5 = twice as much.
        return this.rollAnglePerG * (REF_MASS / this.mass) / this.springForceRate;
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
    // True when the driver's steering follows the LOOK direction instead of A/D ("steer with view",
    // halo_electronic_devices). Client camera follow and rider steering animations read this.
    public boolean isSteerWithView() {
        return this.steerWithView;
    }

    // Steering direction for the RIDER's animation: +1 = steering left, -1 = steering right, 0 = straight.
    // Keyboard: A (xxa > 0) is left. Look steering: the side the hull is turning toward the view - the
    // heading error (view yaw - hull yaw, wrapped) decides, falling back to the current yaw rate sign.
    public float riderSteerDirection(Player player) {
        if (this.steerWithView && player != null && player.getVehicle() == this) {
            float err = Mth.wrapDegrees(player.getYRot() - this.getYRot());
            if (Math.abs(err) > VIEW_STEER_DEADBAND_DEG) {
                return err > 0.0f ? -1.0f : 1.0f; // view to the right (larger yaw) = steering right
            }
            if (Math.abs(this.yawRate) > 0.02) {
                return this.yawRate > 0.0 ? -1.0f : 1.0f;
            }
            return 0.0f;
        }
        boolean left = player != null && player.xxa > 0.05f;
        boolean right = player != null && player.xxa < -0.05f;
        return left ? 1.0f : right ? -1.0f : 0.0f;
    }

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
        if (v == null || adaptation <= 0.0 || this.isTrackPhysics() || this.wheelLocators.size() < 4
                || this.isRolledOver()) {
            // A hull on its side/roof has no road wheels to adapt: the per-corner lift would be nonsense.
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
    // Server-only, single-mount guard: the available-seat index a forced swap is inserting into. While it is
    // >= 0 `canAddPassenger` lets the newcomer in even though every seat is taken (the outgoing rider is still
    // attached for the length of the animations). Reset immediately after the mount attempt.
    private int swapSeatPending = -1;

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
    // UUID no longer matches a current passenger counts as free (self-heals stale entries).
    //
    // Since the forced-seat-swap (2026-11-22) a value may hold MORE THAN ONE uuid, separated by ';':
    //
    //     "<owner>[;<transient>...]"
    //
    // The FIRST uuid OWNS the seat: they are its rider, they drive/aim it, and the red seat marker keys on the
    // seat simply having a value. The trailing uuids are TRANSIENT riders - someone being pulled out of that
    // seat by a swap. They are still bound to the seat (so seatIndexOf / getPassengerAttachmentPoint resolve
    // them to the same spot and they keep riding along with a moving vehicle) but they no longer control it,
    // and their own client drops the binding as soon as their get-out clip ends. ---

    private CompoundTag seatsMap() {
        return this.entityData.get(SEATS);
    }

    // The raw UUID list stored on a seat ("owner;transient..."), empty when the seat is free.
    private List<String> seatUuids(int seatIdx) {
        String raw = this.seatsMap().getString(Integer.toString(seatIdx));
        if (raw.isEmpty()) {
            return List.of();
        }
        return List.of(raw.split(";"));
    }

    // The passenger seated at the given available-seat index (null = free / stale binding). Only the OWNER
    // counts: a transient (being pulled out) rider no longer occupies the seat for occupancy/control purposes.
    private Entity passengerAt(int seatIdx) {
        String uuid = this.seatsMap().getString(Integer.toString(seatIdx));
        if (uuid.isEmpty()) {
            return null;
        }
        int end = uuid.indexOf(';');
        String owner = end < 0 ? uuid : uuid.substring(0, end);
        for (Entity p : this.getPassengers()) {
            if (owner.equals(p.getUUID().toString())) {
                return p;
            }
        }
        return null;
    }

    // The passenger bound to a seat in ANY position (owner or transient), or null.
    private Entity passengerBoundTo(int seatIdx) {
        for (String uuid : this.seatUuids(seatIdx)) {
            for (Entity p : this.getPassengers()) {
                if (uuid.equals(p.getUUID().toString())) {
                    return p;
                }
            }
        }
        return null;
    }

    // The available-seat index a passenger is bound to (-1 if not bound yet). Public so the client can
    // tell "still in the same seat" (the `vision` view switch watches it to re-apply on a seat change).
    public int seatIndexOf(Entity passenger) {
        String uuid = passenger.getUUID().toString();
        for (String k : this.seatsMap().getAllKeys()) {
            try {
                for (String bound : this.seatUuids(Integer.parseInt(k))) {
                    if (uuid.equals(bound)) {
                        return Integer.parseInt(k);
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return -1;
    }

    // Whether a rider is only ATTACHED to their seat while being pulled out of it: they are on the seat's
    // binding but not its owner, so a forced swap is already in progress. Their client plays the get-out clip
    // and drops the binding at its last frame (see RiderAnimations).
    public boolean isBeingEjected(Entity rider) {
        int seat = this.seatIndexOf(rider);
        if (seat < 0) {
            return false;
        }
        List<String> bound = this.seatUuids(seat);
        return bound.size() > 1 && !bound.get(0).equals(rider.getUUID().toString());
    }

    // Bind a rider to a seat as its OWNER. Any uuids already on that seat are kept BEHIND it - that is the
    // forced swap, where the rider being pulled out stays attached while their get-out clip plays.
    private void setSeatBinding(Entity passenger, int seatIdx) {
        CompoundTag tag = this.seatsMap().copy();
        String uuid = passenger.getUUID().toString();
        String key = Integer.toString(seatIdx);
        for (String k : List.copyOf(tag.getAllKeys())) { // drop the passenger's previous binding
            if (k.equals(key)) {
                continue;
            }
            List<String> others = new ArrayList<>(List.of(tag.getString(k).split(";")));
            if (others.remove(uuid)) {
                if (others.isEmpty()) {
                    tag.remove(k);
                } else {
                    tag.putString(k, String.join(";", others));
                }
            }
        }
        List<String> value = new ArrayList<>();
        value.add(uuid);
        for (String other : this.seatUuids(seatIdx)) {
            if (!other.equals(uuid)) {
                value.add(other);
            }
        }
        tag.putString(key, String.join(";", value));
        this.entityData.set(SEATS, tag);
    }

    private void clearSeatBinding(Entity passenger) {
        CompoundTag tag = this.seatsMap().copy();
        String uuid = passenger.getUUID().toString();
        boolean dirty = false;
        for (String key : List.copyOf(tag.getAllKeys())) {
            List<String> bound = new ArrayList<>(List.of(tag.getString(key).split(";")));
            if (bound.remove(uuid)) {
                dirty = true;
                if (bound.isEmpty()) {
                    tag.remove(key);
                } else {
                    tag.putString(key, String.join(";", bound));
                }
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

    // Number of riders attached to a seat only because they are being pulled out of it. They still count as
    // passengers, so the vehicle must accept that many EXTRA riders on top of its seat count (the swap places
    // the newcomer while the outgoing rider is still attached - they overlap for the length of the animations).
    private int transientRiders() {
        int n = 0;
        for (int i = 0; i < this.availableSeats().size(); i++) {
            n += Math.max(0, this.seatUuids(i).size() - 1);
        }
        return n;
    }

    private boolean hasFreeSeat() {
        return this.getPassengers().size() < this.availableSeats().size() + this.transientRiders();
    }

    // --- Seat picker (docs/m12-animation.md §4.4) -----------------------------------------------------
    //
    // The player chooses their seat by LOOKING at it: every available seat within arm's reach is marked on their
    // screen, the one nearest the crosshair is the one a right-click takes, and a seat that already has a rider
    // is taken by force (see interact / swapSeat).

    // How far a seat can be reached, from the player's EYE. Vanilla entity interaction reach (3 blocks).
    public static final double SEAT_REACH = 3.0;

    // A seat the player could board right now: which vehicle, and which available-seat index.
    public record SeatPick(VehicleWheelEntity vehicle, int seatIndex) {
    }

    // The seats riders may currently use (chassis seats minus those whose prerequisites are missing).
    public List<SeatDef> riderSeats() {
        return this.availableSeats();
    }

    // Whether an available seat already has its owner (red marker; a right-click there is a forced swap).
    public boolean isSeatOccupied(int seatIndex) {
        return this.passengerAt(seatIndex) != null;
    }

    // World position of a seat's anchor, interpolated for rendering - the seat markers are drawn there. Same
    // transform sequence as getPassengerAttachmentPoint (hull tilt, then -yaw), plus the interpolated position.
    public Vec3 seatAnchorWorld(SeatDef seat, float partialTick) {
        Vec3 local = this.tiltVehicleLocal(new Vec3(seat.x(), seat.y(), seat.z()), partialTick);
        double px = Mth.lerp(partialTick, this.xo, this.getX());
        double py = Mth.lerp(partialTick, this.yo, this.getY());
        double pz = Mth.lerp(partialTick, this.zo, this.getZ());
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        return local.yRot((float) Math.toRadians(-yaw)).add(px, py, pz);
    }

    // The seat nearest the player's CROSSHAIR among EVERY available seat of EVERY vehicle in reach, or null when
    // none is in reach. Shared by the client (which seat's marker is the "up" one) and the server (which seat a
    // right-click takes), so the two cannot disagree.
    //
    // "Nearest the crosshair" is the ANGLE between the view vector and the direction to the seat: on screen the
    // distance from the centre is proportional to tan(angle), so this is the same ordering a screen-space
    // distance would produce - and it is the only metric both sides can compute, because the server has no
    // camera.
    @Nullable
    public static SeatPick pickSeatNearCrosshair(Level level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0f);
        SeatPick best = null;
        double bestCos = -2.0;   // highest cosine = smallest angle
        double bestDist = Double.MAX_VALUE;
        AABB around = player.getBoundingBox().inflate(SEAT_REACH + 8.0);
        for (VehicleWheelEntity vehicle : level.getEntitiesOfClass(VehicleWheelEntity.class, around)) {
            if (vehicle.isRemoved() || !vehicle.hasPhysics() || vehicle.isWrecked() || vehicle.hullFlipped()) {
                continue;
            }
            List<SeatDef> seats = vehicle.riderSeats();
            for (int i = 0; i < seats.size(); i++) {
                Vec3 to = vehicle.seatAnchorWorld(seats.get(i), 1.0f).subtract(eye);
                double distSqr = to.lengthSqr();
                if (distSqr > SEAT_REACH * SEAT_REACH || distSqr < 1.0e-6) {
                    continue;
                }
                double cos = to.normalize().dot(view);
                double dist = Math.sqrt(distSqr);
                if (cos > bestCos + 1.0e-9 || (Math.abs(cos - bestCos) <= 1.0e-9 && dist < bestDist)) {
                    bestCos = cos;
                    bestDist = dist;
                    best = new SeatPick(vehicle, i);
                }
            }
        }
        return best;
    }

    // Put a player into a specific seat. `startRiding` alone would have addPassenger bind the lowest free seat,
    // so the binding is fixed up straight after the mount.
    private boolean seatPlayer(Player player, int seatIndex) {
        if (player.getVehicle() != this && !player.startRiding(this)) {
            return false;
        }
        this.setSeatBinding(player, seatIndex);
        return true;
    }

    // Forced seat swap: the clicker takes a seat that is already taken. The rider there takes ONE real melee hit
    // (weapon, enchantments, crit and knockback all apply - it is the same Player.attack a normal hit uses), the
    // seat changes hands, and the displaced rider stays ATTACHED as the seat's transient entry: both of them keep
    // riding along with the vehicle while the get-out and get-in clips play at the same time. Their own client
    // runs the get-out clip and drops the binding on its last frame (RiderAnimations), which frees the seat.
    private void swapSeat(Player clicker, int seatIndex, LivingEntity displaced) {
        clicker.attack(displaced);
        if (clicker.getVehicle() != this) {
            this.swapSeatPending = seatIndex;
            boolean mounted;
            try {
                mounted = clicker.startRiding(this);
            } finally {
                this.swapSeatPending = -1;
            }
            if (!mounted) {
                return;
            }
        }
        this.setSeatBinding(clicker, seatIndex);
    }

    // Server-only: let this rider leave even while sneaking. Used when the dismount packet arrives for a rider
    // whose seat was taken from under them, so a player holding Shift cannot stay stuck on a seat that already
    // has an owner.
    public void allowForcedDismount() {
        this.forceDismount = true;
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
        for (String key : List.copyOf(map.getAllKeys())) { // drop stale bindings, keep live ones (incl. transients)
            List<String> live = new ArrayList<>();
            for (String uuid : map.getString(key).split(";")) {
                for (Entity p : riders) {
                    if (uuid.equals(p.getUUID().toString())) {
                        live.add(uuid);
                        break;
                    }
                }
            }
            if (live.isEmpty()) {
                map.remove(key);
                dirty = true;
            } else if (live.size() != map.getString(key).split(";").length) {
                map.putString(key, String.join(";", live));
                dirty = true;
            }
        }
        int n = this.availableSeats().size();
        for (Entity p : riders) { // bind any rider missing a seat
            String uuid = p.getUUID().toString();
            boolean bound = false;
            for (String key : map.getAllKeys()) {
                for (String b : map.getString(key).split(";")) {
                    if (uuid.equals(b)) {
                        bound = true;
                        break;
                    }
                }
                if (bound) {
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
        // A WRECK (see onDestroyed) is sealed: nobody can board it. A hull lying on its side/roof is sealed
        // too - right-click winches it back over instead of mounting (see interact). Same live detection-face
        // test as interact, so a boarding attempt can never slip through on the tick the state lags behind.
        //
        // `swapSeatPending` is the one exception: a forced seat swap inserts the newcomer while the rider being
        // pulled out is STILL attached (both animate at once), so for that single mount the seat count is allowed
        // to be exceeded by one.
        return this.hasPhysics() && passenger instanceof Player && !this.isWrecked() && !this.hullFlipped()
                && (this.hasFreeSeat() || this.swapSeatPending >= 0);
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
        // Rolled over: right-click WINCHES THE HULL BACK OVER (1.5 s) instead of mounting it. Works for any
        // right-clicker, occupied or not, and it is the only way back onto the wheels without a tow.
        //
        // The test is the DETECTION FACE EVALUATED RIGHT NOW, not `rollMode`: the state comes from the
        // per-tick raycasts with a ROLL_MODE_HYST (3 tick) delay, and it is not updated at all while the hull
        // is airborne - so for those ticks a hull that was already past the balance angle still read NORMAL
        // and the click MOUNTED it ("在某些角度会直接上车"). `hullFlipped()` cannot lag: it recomputes which
        // face the vertical through the centre of mass leaves.
        if (this.hullFlipped() && this.hasPhysics() && !this.isWrecked()) {
            if (!this.level().isClientSide && this.rollMode != ROLL_RIGHTING && !this.airborne) {
                // No winch in mid-air: `startRighting` zeroes the speed, which would kill the flight.
                this.startRighting();
            }
            return InteractionResult.CONSUME;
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
        // SEAT PICKER: the seat lit up on the player's screen (the one nearest their crosshair within reach) is
        // the one a right-click takes. Empty -> the clicker boards it. Already occupied -> the clicker takes it
        // anyway: the rider there is pulled out (their client runs the get-out clip, still attached so they ride
        // along) while the clicker climbs in (get-in clip), and the displaced rider takes one melee hit from the
        // clicker's held item. No seat lit up on THIS vehicle = no boarding at all.
        if (player.isShiftKeyDown() || !this.hasPhysics() || this.isWrecked()) {
            return super.interact(player, hand);
        }
        SeatPick pick = pickSeatNearCrosshair(this.level(), player);
        if (pick == null || pick.vehicle() != this) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.CONSUME; // the server performs the mount / the swap
        }
        int seatIndex = pick.seatIndex();
        Entity owner = this.passengerAt(seatIndex);
        if (owner instanceof LivingEntity living && living != player) {
            this.swapSeat(player, seatIndex, living);
        } else if (owner == null) {
            this.seatPlayer(player, seatIndex);
        }
        return InteractionResult.CONSUME;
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
    // The seat definition the given rider is sitting in (null when they are not one of our passengers).
    // Public for the client-side rider animation layer.
    @Nullable
    public SeatDef seatOf(Entity rider) {
        return this.riderSeat(rider);
    }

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

    // Apply the chassis's HULL tilt to a vehicle-local point (no yaw, no translation). This is the
    // inverse-mirrored version of VehicleWheelRenderer's Y(180-yaw)·X(pitch)·Z(roll): the model frame is
    // X/Z-mirrored into the seat frame, so M·X(p)·Z(r)·M = X(-p)·Z(-r). Used for RIDERS: a passenger is
    // rigidly attached to the chassis, so a pitched/rolled vehicle must carry them with it.
    public Vec3 tiltVehicleLocal(Vec3 local, float partialTick) {
        Vec3 rolled = rotZ(local, -this.getRoll(partialTick));
        return rotX(rolled, -this.getPitch(partialTick));
    }

    // The same transform for the CAMERA rig. It used to be a stabilised copy so a tip-over would not swing
    // the view; with the tip-over gone it is simply the hull tilt (kept as its own name because the seat
    // cameras and the first-person anchor ask for it).
    public Vec3 tiltRigLocal(Vec3 local, float partialTick) {
        return this.tiltVehicleLocal(local, partialTick);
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
        Vec3 tilted = this.tiltRigLocal(new Vec3(local.x, local.y, local.z), 1.0f);
        Vec3 rotated = tilted.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
        return new Vec3(this.getX() + rotated.x, this.getY() + rotated.y + this.suspensionOffsetYAt(1.0f),
                this.getZ() + rotated.z);
    }

    // Same anchor with the render partial tick interpolated into the vehicle pose (see
    // thirdPersonCameraAnchor). Used by the `vision` camera transition, which blends this point against the
    // chase pose every FRAME - the un-interpolated version above would step at 20 Hz and the blend would
    // inherit that stepping.
    public Vec3 firstPersonCameraAnchor(Entity rider, float partialTick) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasAdvancedFirstPerson()) {
            return null;
        }
        Vec3 local = seat.cameraOffset();
        if (local == null) {
            return null;
        }
        double px = Mth.lerp(partialTick, this.xo, this.getX());
        double py = Mth.lerp(partialTick, this.yo, this.getY()) + this.suspensionOffsetYAt(partialTick);
        double pz = Mth.lerp(partialTick, this.zo, this.getZ());
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        Vec3 rotated = this.tiltRigLocal(new Vec3(local.x, local.y, local.z), partialTick)
                .yRot(-yaw * (float) (Math.PI / 180.0));
        return new Vec3(px + rotated.x, py + rotated.y, pz + rotated.z);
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
        double py = Mth.lerp(partialTick, this.yo, this.getY()) + this.suspensionOffsetYAt(partialTick);
        double pz = Mth.lerp(partialTick, this.zo, this.getZ());
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        Vec3 rotated = this.tiltRigLocal(new Vec3(local.x, local.y, local.z), partialTick)
                .yRot(-yaw * (float) (Math.PI / 180.0));
        Vec3 anchor = new Vec3(px + rotated.x, py + rotated.y, pz + rotated.z);
        // ROLLED OVER (2026-11-24): the orbit centre moves back to the VEHICLE ORIGIN, blended so the camera
        // travels there instead of jumping. The boom is lengthened by the same blend (see the distance).
        float blend = this.cameraRolledBlend(partialTick);
        return blend <= 0.0f ? anchor : anchor.lerp(new Vec3(px, py, pz), blend);
    }

    // The retreat distance (blocks) from the anchor for a rider's advanced third-person back camera,
    // or -1 when the seat does not enable it.
    public double thirdPersonCameraDistance(Entity rider) {
        SeatDef seat = this.riderSeat(rider);
        if (seat == null || !seat.hasAdvancedThirdPerson()) {
            return -1.0;
        }
        // Rolled over: a hull that is over is much longer than it is tall, so the chase camera needs the extra
        // boom to keep the whole wreck in frame. Blended like the anchor, so it returns on recovery.
        return seat.thirdPersonDistance() + CAMERA_ROLLED_EXTRA_DISTANCE * this.cameraRolledBlend(1.0f);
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

    // --- Animation clocks for a station (see TurretPartAnimation / `animation info`) -------------------
    // Both ride the synced WEAPON_AMMO tag as DERIVED numbers (`rp` / `sl`), so no new SynchedEntityData
    // accessor is introduced (that is forbidden on this class, see docs/design.md §3.1).

    // True while this station's SELECTED gun is loading a round into its rack. Feeds the `reload` clip.
    public boolean isReloading(int stationIndex) {
        return this.reloadProgress(stationIndex) < 0.999f;
    }

    // Progress through the current loading cycle, 0..1 (1 = settled / nothing loading). A `reload` clip
    // is scrubbed 0..length by this, so the clip and the rack always finish together.
    public float reloadProgress(int stationIndex) {
        CompoundTag all = this.entityData.get(WEAPON_AMMO);
        String key = Integer.toString(stationIndex);
        return all.contains(key) ? all.getCompound(key).getFloat("rp") : 1.0f;
    }

    // Seconds since this station's last shot (99 = has not fired yet). A one-shot `fire` clip restarts
    // from 0 on every shot instead of looping while the trigger is held.
    public double shotClock(int stationIndex) {
        CompoundTag all = this.entityData.get(WEAPON_AMMO);
        String key = Integer.toString(stationIndex);
        return all.contains(key) ? all.getCompound(key).getFloat("sl") : 99.0;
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
            // --- Animation state for this station (see TurretPartAnimation / `animation info`) ---
            // `rp`  = reload progress 0..1 (1 = settled/idle). The reload clip is clocked by it, which is
            //        the only way a client can show a load it does not simulate (the rack count alone
            //        cannot tell "still loading" from "empty and waiting for ammo").
            // `sl`  = seconds since this gun's last shot (99 = none / long ago): restarts a one-shot fire
            //        clip. CAPPED at 5 s and then parked at 99, so a gun that fired once does not keep
            //        changing this tag - and therefore re-sending it - for the rest of the session.
            // Both are DERIVED values, re-sent only while they change, so they ride the existing ammo tag
            // and no new SynchedEntityData accessor is needed.
            entry.putFloat("rp", state == null ? 1.0f : state.reloadProgress());
            float sinceShot = state == null || state.lastShotTick < 0 ? 99.0f
                    : (float) ((this.tickCount - state.lastShotTick) * DT);
            entry.putFloat("sl", sinceShot > 5.0f ? 99.0f : sinceShot);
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
        // Stamp the shot for the one-shot fire clip (synced by updateWeaponAmmoState, which already runs
        // every tick). A looping fire clip ignores it.
        state.lastShotTick = this.tickCount;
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

    // Grip reference (the larger friction semi-axis) scaled by remaining tyres; used for brake DEMAND
    // scaling only. For stock wheels lateralFriction is the larger (offroad .8/.65 etc), for tracks
    // longitudinalFriction is (track_std 1.0/.6), matching the old `maximum lateral g` value.
    // Actual contact caps are the friction ellipse capLat/capLon in updateFrictionPhysics.
    private double gripLimit() {
        return Math.max(this.lateralFriction, this.longitudinalFriction) * this.gripMultiplier;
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

        // Localization suffix and payload/GUI id: haloomnimotive.fault.<id>. The HUD draws an ICON per fault
        // (see HaloOmniMotiveClient.FAULT_ICONS); the name is what the vehicle GUI's repair page shows.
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
    //
    // A rolled-over hull has no wheels to climb with: it is a bare chassis scraping along the ground, so it
    // gets NO step-up at all (0). Otherwise a sliding wreck would crawl up kerbs and slopes on its own -
    // `move` would lift it over every block it slid into, and the friction tumble's contact-edge pin uses the
    // same move.
    @Override
    public float maxUpStep() {
        return this.rollMode != ROLL_NORMAL ? 0.0f : (float) this.overcomingHeights;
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
        // Snapshot last tick's HUD readings BEFORE anything moves them. The needles are drawn every frame but
        // these values are integrated once per tick, so the HUD interpolates between the two with the frame's
        // partial tick - otherwise the needle holds still for 2-3 frames and then jumps ("帧数有点低").
        this.prevDisplayRpm = this.displayRpm;
        this.prevBoost = this.boost;
        this.prevHudSpeed = this.getDisplaySpeed();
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
        // Damage-derived grip / steering / track-side factors for THIS tick, on both sides before the
        // client/server split. Without this call the four fields stay at their initial 1.0 forever and a
        // shot-out wheel or one dead track has no effect on the physics (docs/devlog.md 2026-10-28).
        this.updateDriveIntegrity();
        if (this.level().isClientSide) {
            // The driver's client predicts the vehicle (isControlledByLocalInstance is true when the
            // controlling passenger is the local player), so it renders smoothly with zero input lag;
            // server position packets are skipped for it, so prediction is the only mover. Remote and
            // parked vehicles are not locally controlled and just follow the server's synced stream.
            // A placeholder (no resolvable vehicle / base part) is never mounted and has no physics,
            // so it only draws - no prediction, no visual-tilt raycasts.
            boolean controlled = this.hasPhysics() && this.isControlledByLocalInstance();
            boolean wasControlled = this.wasLocallyControlled;
            this.debugHullState(); // TEMPORARY: see HULL_DEBUG (client side too, so the two can be compared)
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
            // The driver's client OWNS the hull pose - hand it to the server (see syncHullToServer).
            this.syncHullToServer(controlled, wasControlled);
            return;
        }
        // TEMPORARY DIAGNOSTIC (2026-11-24): one line a second while anything in the rollover/drive state is
        // off, so an in-game repro can be READ out of the log instead of guessed at. Delete once the rollover
        // work is signed off (search for HULL_DEBUG).
        this.debugHullState();
        // Server: a NEW driver's client must know this vehicle's TUNE before it predicts a single
        // tick (mass / gearing / assists can all differ from the pack defaults, and the prediction
        // runs on the client). Sent once per driver change; the console also broadcasts to every
        // tracking client on each apply.
        if (this.getControllingPassenger() instanceof ServerPlayer driver) {
            if (!driver.getUUID().equals(this.lastDriverId)) {
                this.lastDriverId = driver.getUUID();
                PacketDistributor.sendToPlayer(driver, VehicleTunePayload.of(this));
            }
        } else {
            this.lastDriverId = null;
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
        // Rollover bookkeeping (the state itself is decided by updateObbState's raycasts): the eject timer
        // after 3 s of ground contact, and the periodic re-publish of the synced state.
        this.updateRollTimers();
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
        this.brakeLockActive = false; // recomputed by the first grounded friction tick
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
        this.turboShaft = 0.0;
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

    // One substep of the move, with the DIAGONAL STEP ASSIST (see STEP_ASSIST_LIFTS).
    //
    // Vanilla's own step-up handles a step the hull springs at head-on, but when the move runs across a BLOCK
    // CORNER (the classic "diagonally up a block slope" case) the raised AABB retry is still caught by the
    // neighbouring column, the piece is stopped short and the hull loses speed (and the collision test reads
    // it as a wall). So a piece that came up short is retried with a small upward offset, smallest first, and
    // the result is KEPT ONLY IF it really gives the horizontal movement back. That is what makes it safe:
    // a wall (or a tree trunk) gains nothing from being lifted, so every attempt fails, the position is
    // restored and the plain move is redone - the hull can never climb something vanilla could not.
    private void moveWithStepAssist(Vec3 piece) {
        double want = Math.hypot(piece.x, piece.z);
        double startX = this.getX();
        double startZ = this.getZ();
        this.move(MoverType.SELF, piece);
        if (want < 1.0e-6) {
            return; // straight up/down: nothing to assist
        }
        double got = Math.hypot(this.getX() - startX, this.getZ() - startZ);
        if (got >= want * STEP_ASSIST_TRIGGER) {
            return;
        }
        // GROUNDED **OR AIRBORNE** (2026-11-24). Vanilla's own step-up needs `onGround() || downward move
        // blocked`, so a hull crossing a 1-deep pit is in neither state while it falls in - and its far lip
        // then reads as a wall (sparks, damage, dead stop) even though the tires can climb it. The assist is
        // safe to run in the air too, because it keeps a lift ONLY when that lift really buys the horizontal
        // movement back (a wall or a tree gains nothing), so both states go through this one path.
        double maxLift = this.maxUpStep();
        if (maxLift <= 0.0) {
            return;
        }
        double savedX = this.getX();
        double savedY = this.getY();
        double savedZ = this.getZ();
        // Whatever the plain move could not do is what the retry asks for.
        double remX = piece.x - (savedX - startX);
        double remZ = piece.z - (savedZ - startZ);
        for (double lift : STEP_ASSIST_LIFTS) {
            if (lift > maxLift) {
                break;
            }
            // NEVER lift the hull INTO something. A low ceiling / overhang over the hull is exactly the case
            // where a raise does not help anyway, and doing it would leave the hull overlapping the block -
            // which then also fools the ground probes above (a block ABOVE the hull read as "ground" and the
            // body was fitted onto its top face). Every bigger lift is worse, so stop here.
            if (!this.level().noCollision(this, this.getBoundingBox().move(0.0, lift, 0.0))) {
                break;
            }
            this.setPos(savedX, savedY + lift, savedZ);
            this.move(MoverType.SELF, new Vec3(remX, 0.0, remZ));
            if (Math.hypot(this.getX() - startX, this.getZ() - startZ) >= want * STEP_ASSIST_DONE) {
                // It climbed: keep where the lift actually got it, then SETTLE back down onto the surface it
                // just climbed onto (bounded by the lift itself, and vanilla resolves it against the ground,
                // so it cannot fall through). Without this the hull stays floating for the 2-3 ticks gravity
                // needs to bring it down, and `onGround()` reads false for all of them - which cuts the drive
                // (the airborne branch) on every single step of a slope.
                this.move(MoverType.SELF, new Vec3(0.0, -lift, 0.0));
                return;
            }
            this.setPos(savedX, savedY, savedZ);
        }
        // Nothing helped: a real wall. Put the hull back EXACTLY where the plain move left it and redo that
        // move, so the collision flags (horizontalCollision / verticalCollisionBelow / ...) describe the
        // position that is kept rather than the last failed raised attempt.
        this.setPos(savedX, savedY, savedZ);
        this.move(MoverType.SELF, piece);
    }

    // Gravity on a rolled hull: keeps a wreck rolling to the bottom of the hill instead of freezing halfway.
    //
    // The tumble is driven by speed (w = v / r), so the useful place to feed gravity in is the SPEED: the
    // surface under the detection face gives the downhill direction (updateRollSlope), the wreck's travel is
    // steered onto it (weakly, so a wreck already sliding fast keeps its line), and g*sin(slope) accelerates
    // it. The tumble then follows through the rolling constraint it already has - the two directions of that
    // coupling are one relation, not a second feedback loop.
    private void updateRollGravity() {
        if (!this.rollSlopeValid || this.rollSlopeDeg < ROLL_SLOPE_STOP_DEG) {
            if (this.speed < ROLL_SLIDE_STOP_SPEED) {
                this.speed = 0.0; // nearly flat: park it, do not creep for ever
            }
            return;
        }
        // A wall under the downhill side stops the pull (the wreck must not grind into it and spin on the spot).
        if (this.wallSliding
                && (this.rollDownhillX * this.wallSideX + this.rollDownhillZ * this.wallSideZ) > 0.0) {
            return;
        }
        float wantYaw = (float) Math.toDegrees(Math.atan2(-this.rollDownhillX, this.rollDownhillZ));
        float diff = Mth.wrapDegrees(wantYaw - this.velocityYaw);
        float k = (float) (1.0 - Math.exp(-DT / ROLL_DOWNHILL_TURN_SECONDS));
        this.velocityYaw = Mth.wrapDegrees(this.velocityYaw + diff * k);
        // 2026-12-29 (user: "载具翻车之后不应该能滚上坡"): the pull must follow the travel's SIGN,
        // not add unconditionally. The old += boosted a wreck that was still moving UPHILL too - on
        // a gentle slope it exactly cancelled the scrape friction (mu*g*cos ~ g*sin*0.6 at ~20 deg),
        // so a wreck that tumbled pointing up the hill climbed at full speed forever. Now gravity
        // acts along the SIGNED downhill component of the travel: uphill decelerates the wreck to a
        // stop, the downhill steer above then turns its yaw around (pause at the top of the run,
        // ~1-2 s), and only travel with a downhill component accelerates again.
        double along = Math.cos(Math.toRadians(diff));
        this.speed = Math.max(0.0, this.speed
                + GRAVITY * Math.sin(Math.toRadians(this.rollSlopeDeg)) * ROLL_ROLL_ACCEL_FACTOR * along * DT);
    }

    // TEMPORARY: see the call site. One line per second while the state machine / ground contact / engine is
    // not in its normal state. Remove with the HULL_DEBUG constant.
    private static final boolean HULL_DEBUG = true;

    private void debugHullState() {
        if (!HULL_DEBUG || this.tickCount % 20 != 0) {
            return;
        }
        if (this.rollMode == ROLL_NORMAL && this.onGround() && this.isEngineRunning()) {
            return; // nothing to see
        }
        HaloOmniMotive.LOGGER.info(
                "[hull] mode={} face={} air={} onGround={} hullGrounded={} fall={} speed={} "
                        + "slope={}({}) down=({},{}) pitch={} roll={} ign={} crank={} running={} hb={} gear={}",
                this.rollMode, this.rollFace, this.airborne, this.onGround(), this.hullGrounded,
                String.format("%.2f", this.fallSpeed), String.format("%.2f", this.speed),
                String.format("%.1f", this.rollSlopeDeg), this.rollSlopeValid,
                String.format("%.2f", this.rollDownhillX), String.format("%.2f", this.rollDownhillZ),
                String.format("%.1f", this.visualPitch), String.format("%.1f", this.visualRoll),
                this.ignitionOn, this.startupTicksLeft, this.isEngineRunning(), this.handbrake, this.gear);
    }

    // Server-side physics + movement (and client-side prediction for the local driver).
    private void runPhysicsAndMove() {
        // Grounded = the last tick's move contacted the ground below. While AIRBORNE the vehicle keeps the
        // take-off motion (speed + travel direction) and no ground-traction input applies - steering,
        // throttle, braking and drifting are skipped, so it flies ballistically instead of handling like
        // it still has wheel grip. (Position/falling are handled by the move below either way.)
        boolean grounded = this.onGround();
        if (this.rollMode != ROLL_NORMAL) {
            // ROLLED OVER: no traction, no steering, no power - the drive is cut exactly like the old
            // tip-over state. What the hull KEEPS is its momentum: on a non-wheel face it slides with
            // ROLL_OTHER_FACE_MU=0.2 until it stops (and can be shoved by a collision), rather than stopping
            // dead the instant it goes over; on its wheels/base face the quick ROLL_SLIDE_FRICTION applies.
            this.drifting = false;
            this.wheelSpin = false;
            this.tractionSlip = false;
            this.tractionControlCut = 0.0;
            this.slip = 0.0;
            this.braking = false;
            this.handbrake = false;
            this.brakeLockActive = false;
            // OTHER-FACE SLIDE (2026-12-27): a rolled hull resting on any non-wheel face (side/roof/front/
            // rear) now slides with Coulomb friction mu = 0.2: a = mu*g*cos(slope). On the flat that is
            // 1.962 m/s^2, so residual momentum keeps gliding ("溜车") instead of the old 6 m/s^2 scrape
            // stopping it almost dead. On a slope the same law applies together with updateRollGravity's
            // downhill pull (the 0.6 rolling factor is unchanged).
            //
            // A hull back ON ITS WHEELS is the exception (2026-11-24, "翻到一半停在半山腰并且抖动"): there it
            // is NOT rolling anywhere, the base quad is on the ground and gets the high scrape friction,
            // which brings it under ROLL_TUMBLE_MIN_SPEED in about a third of a second and lets the recovery
            // rule below hand the vehicle back. That pairing stops the state machine oscillating between
            // "rolling down the hill" and "recovered" on the slope.
            boolean onWheels = this.rollFace == FACE_BOTTOM;
            double slopeCos = this.rollSlopeValid ? Math.cos(Math.toRadians(this.rollSlopeDeg)) : 1.0;
            double friction = onWheels ? ROLL_SLIDE_FRICTION : ROLL_OTHER_FACE_MU * GRAVITY * slopeCos;
            this.speed = Math.max(0.0, this.speed - friction * DT);
            if (!onWheels && this.speed > 0.0) {
                // Extra rolling resistance only while this motion direction really rolls. A long edge
                // with strength 0 slides on the mu=.2 scrape friction alone, without this term.
                double rollStrength = this.tumbleRollingStrength();
                this.speed = Math.max(0.0, this.speed - ROLL_TUMBLE_ROLLING_RESISTANCE * rollStrength * DT);
            }
            // SCRAPE SPARKS (2026-12-29 user: "载具翻滚时如果不是轮胎面触地的话应该在地上磨出火花，
            // 和撞车一样"): a hull sliding on a NON-wheel face grinds lava sparks out of the contact,
            // like the collision burst but continuous while the scrape lasts. Server-only, every
            // other tick (10 Hz, the smoke packet rate); the count scales with the slide speed.
            if (!onWheels && !this.airborne && !this.level().isClientSide
                    && this.speed > ROLL_SCRAPE_SPARK_MIN_SPEED && this.tickCount % 2 == 0) {
                this.spawnScrapeSparks();
            }
            if (this.rollMode == ROLL_OVER && !this.airborne && this.rollFace != FACE_BOTTOM) {
                // Only a hull whose detection face is a SIDE/TOP face is a wreck on a hillside. One that is
                // back on its base quad has its wheels under it: the downhill pull must not keep it sliding
                // (and therefore keep `speed` above ROLL_TUMBLE_MIN_SPEED, which used to keep the drive cut).
                this.updateRollGravity();
            }
            // ...but the ENGINE is not the drive. With the hull on its roof the wheels cannot put anything
            // down, so the crank is free: the driver's foot still works the throttle and the engine revs
            // out exactly as it does in mid-air (`grounded = false` -> Powertrain.airborneRpm) - tacho,
            // exhaust note and turbo only, no force reaches the hull. It used to be forced to idle here, so
            // flooring it while lying on the roof sounded and read as a stalled engine.
            Player rolledDriver = this.getControllingPassenger() instanceof Player p ? p : null;
            boolean rolledHandbrake = this.handbrakeApplied(rolledDriver);
            // `reversing = false`: while the hull is on its roof the gear no longer means anything, so the
            // pedal is simply "W = accelerator" (S reads 0, like the brake).
            float rolledPedal = acceleratorPedal(rolledDriver, false, rolledHandbrake);
            this.throttleLevel = rolledPedal;
            this.updateEngineSpeed(false, rolledPedal, rolledHandbrake);
        } else if (grounded) {
            this.updatePhysics();
        } else {
            // Airborne: the travel DIRECTION (velocityYaw) is frozen - the vehicle flies on its take-off
            // heading - but the SPEED decays, at the old coast rate (NATURAL_DECEL, mass/brake-scaled as in
            // updateFrictionPhysics) MULTIPLIED BY THE CHASSIS'S `air resistance` field (2026-11-26: "应用 air
            // resistance 字段作为载具腾空时速度减少的乘率"). That field sat in every vehicle's data unread
            // until now; 1 = the plain natural coast rate, 2 = twice as fast, 0.5 = half, 0 = no loss at all.
            this.speed = Math.max(0.0, this.speed
                    - this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * this.airResistance * DT);
            // ...and the driver may still ROTATE the chassis in place. That only
            // turns the facing (setYRot), never the velocity direction. No traction -> no drift/smoke.
            this.drifting = false; // no tire contact: drop the drift state so it can't trail smoke mid-air
            this.wheelSpin = false; // ...and the same for wheel slip: nothing is touching the ground
            this.tractionSlip = false;
            this.tractionControlCut = 0.0;
            this.brakeLockActive = false; // no tyre contact: nothing to lock
            // The pedal still counts: revving in mid-air is exactly when the loaded/coasting character should
            // follow the driver's foot, since the engine is free-revving on throttle alone (docs §1.4).
            // The handbrake still cuts the pedal, and the engine falls to idle even with no wheels loaded.
            Player airDriver = this.getControllingPassenger() instanceof Player p ? p : null;
            boolean airHandbrake = this.handbrakeApplied(airDriver);
            this.handbrake = airHandbrake;
            // Brake lights still work in the air (the pedal/handbrake is a driver input, not a contact
            // state); same pedal definition as the grounded branch.
            boolean airW = airDriver != null && airDriver.zza > 0.0f;
            boolean airS = airDriver != null && airDriver.zza < 0.0f;
            this.braking = airHandbrake || (airS && !this.reversing) || (airW && this.reversing);
            // The ACCELERATOR pedal, normalised 0..1 - NOT |zza|. While driving forward S is the brake, so
            // it must feed 0: reading the raw axis (whose absolute value is also 1 when braking) made a
            // mid-air brake press free-rev the engine to the redline. Same rule as the grounded branch.
            float airPedal = acceleratorPedal(airDriver, this.reversing, airHandbrake);
            this.throttleLevel = airPedal;
            this.slip = 0.0;
            this.shiftTimer = 0; // no shift survives a jump: land in gear rather than mid-shift
            boolean viewSteer = this.steerWithView && airDriver != null;
            boolean a = !viewSteer && airDriver != null && airDriver.xxa > 0.0f;
            boolean d = !viewSteer && airDriver != null && airDriver.xxa < 0.0f;
            boolean steering = a != d;
            // A tracked hull steers relative to itself (A = left) in both directions; a wheeled one
            // mirrors the turn in reverse.
            int turn = this.trackPhysics ? (a ? -1 : 1) : (this.reversing ? (a ? 1 : -1) : (a ? -1 : 1));
            double omega;
            if (this.trackPhysics) {
                // No ground contact, so no track thrust reaches the hull - but the tracks can still be
                // counter-rotated against their own inertia, which yaws the hull slowly.
                omega = (steering || viewSteer) ? this.trackSteerOmega() * 0.5 : 0.0;
            } else {
                omega = (steering || viewSteer)
                        ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp())
                        : 0.0;
            }
            this.updateSteering(steering, turn, omega, airDriver);
            // No wheel contact in the air: keep the ballistic origin. The chassis may still yaw (existing
            // in-air rotation), but it rotates around the origin rather than dragging the car around the
            // ground steering axis.
            this.steeringPivotDisplacement = Vec3.ZERO;
            // The wheels are unloaded, so the engine is no longer tied to road speed: it free-revs
            // towards the ACCELERATOR (docs/powertrain.md §1.4). Purely the tacho and the turbo's boost -
            // the frozen flight physics below is untouched. The brake pedal does not rev the engine.
            this.updateEngineSpeed(false, airPedal, airHandbrake);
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
        // A hull LYING on the terrain does not fall: with gravity on, every tick dropped it ~2.5 cm and the
        // rest correction pushed it straight back - a 20 Hz vertical tremble of a hull that is standing
        // still. `hullGrounded` comes from the last rest pass (i.e. the hull has terrain under it).
        if (this.rollMode == ROLL_NORMAL || !this.hullGrounded) {
            this.updateGravity();
        } else {
            this.fallSpeed = 0.0;
        }
        // Gravity supplies the downward speed; no special case for the body tilt (it is purely visual).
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
        if (this.rollMode == ROLL_NORMAL && (h.x != 0.0 || h.z != 0.0)) {
            this.smashBlocksWithObbs(h, true);
        }
        // NOTE: there is no separate AIRBORNE climbing search any more. Vanilla's maxUpStep only steps up when
        // the hull is grounded (or its downward move is blocked), which is exactly what a hull crossing a
        // 1-deep pit is NOT while it falls in - so the far lip of the pit used to block it, read as a wall hit
        // and stop the vehicle dead. moveWithStepAssist below now runs in BOTH states under the same rules
        // (it keeps a lift only when that lift really buys the horizontal movement back), so one code path
        // covers "climb the slope", "climb out of the pit" and "do not climb a wall".
        Vec3 disp = new Vec3(h.x, -this.fallSpeed * DT, h.z);
        this.setDeltaMovement(disp);
        // World-space displacement this tick, in metres. Kept because a round fired from a MOVING vehicle
        // inherits the launcher's velocity (see fireWeapon), and `getDeltaMovement()` cannot be used for that:
        // it is this per-tick step, and it is rewritten every tick (including by gravity alone).
        this.lastTickDisplacement = disp;
        double oldX = this.getX();
        double oldZ = this.getZ();
        // SUBSTEPPED MOVE. A tick covers well over a block at speed (140 km/h = 1.95 blocks/tick). Vanilla's
        // step-up searches at most maxUpStep for ONE move, so a single 1.9-block move up a slope needs up to
        // 1.9 blocks of rise in one go: fine for a shallow slope, but a slope the tyres can climb at low speed
        // (where a tick only advances 0.3 blocks) fails at speed and reads as a WALL - sparks, damage, dead
        // stop. Cutting the move into MOVE_SUBSTEP pieces keeps every single step far inside maxUpStep, so
        // the climb becomes speed-independent, and it removes the high-speed tunnelling risk with it.
        double travel = Math.hypot(disp.x, disp.z);
        int pieces = Math.max(1, (int) Math.ceil(travel / MOVE_SUBSTEP));
        Vec3 piece = pieces == 1 ? disp : disp.scale(1.0 / pieces);
        for (int i = 0; i < pieces; i++) {
            this.moveWithStepAssist(piece);
        }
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
            boolean smashed = this.rollMode == ROLL_NORMAL && upCollision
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
                // A ceiling hit is always real; a horizontal one only counts when it really stopped the hull.
                // A slope the hull rode UP shaves a little of the horizontal move (the step-up trades it for
                // height), and `shave / DT` is a big number at speed - it must not read as a crash.
                double intendedH = Math.hypot(h.x, h.z);
                double achievedH = Math.hypot(this.getX() - oldX, this.getZ() - oldZ);
                boolean hardHit = upCollision || intendedH < 1.0e-6
                        || achievedH < intendedH * COLLISION_HARD_BLOCK;
                // Lava-burst sparks + collision damage only on the FIRST tick of a collision (rising
                // edge), so a wall slam pops/bleeds once instead of continuously while scraping.
                if (!this.wasInCollision && hardHit) {
                    if (!this.level().isClientSide) {
                        this.spawnCollisionSparks(impactSpeed);
                        // A hull that is already on its side does not take collision damage - it is not
                        // driving into anything, it is being scraped/pushed (same rule as the old tumble).
                        if (this.rollMode == ROLL_NORMAL) {
                            this.applyCollisionDamage(impactSpeed);
                        }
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
        } else {            this.wasInCollision = false;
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
        // Handbrake: the driver holding SPACE, or forced on while the ignition is off (see handbrakeApplied).
        // Set before the pedal so the engine sees "off throttle" in the same tick, and before the friction solve
        // so it cannot drive through the handbrake.
        boolean handbrake = this.handbrakeApplied(driver);
        this.handbrake = handbrake;
        boolean w = driver != null && driver.zza > 0.0f;
        boolean s = driver != null && driver.zza < 0.0f;
        // Halo-style look steering ("steer with view"): while equipped, A/D are dead - the heading follows
        // the driver's LOOK yaw instead. W/S (zza) keep driving throttle/brake/reverse unchanged.
        boolean viewSteer = this.steerWithView && driver != null;
        boolean a = !viewSteer && driver != null && driver.xxa > 0.0f;
        boolean d = !viewSteer && driver != null && driver.xxa < 0.0f;
        // The Shift stabiliser: decides whether it is driving the pedal this tick, and which pedal. Run
        // before the brake-light state and the branches below, so everything downstream - the light, the
        // engine load, the traction demand and the thrust - sees the same pedal in the same tick.
        this.updateCruiseAssist(driver, w, s, handbrake);
        // Brake-light state. This is the PEDAL / handbrake state, not a deceleration reading: S is the
        // brake while driving forward, W is the brake while reversing, and the handbrake counts in both
        // directions. A car held stationary on the brake has ~zero LONG_G, so deriving the light from
        // acceleration would turn it off exactly when the driver is standing on the pedal.
        // Read from the DRIVER's pedals only - the stabiliser is not a brake and must not light them.
        this.braking = handbrake || (s && !this.reversing) || (w && this.reversing);
        // The assist IS the accelerator: it takes over the driven branch (W when driving forward, S while
        // reversing) so the thrust path runs exactly as if the driver were holding that pedal. At pedal 0
        // there is nothing to deliver, so the coast branch is left alone and its own drag applies.
        if (this.cruiseActive && this.cruisePedal > 0.0) {
            if (this.reversing) {
                s = true;
            } else {
                w = true;
            }
        }
        double prevSpeed = this.speed; // for longitudinal G (accel/decel) this tick

        // The pedal, as the engine SOUND understands it: the component of the driver's input that asks the
        // engine to work. Forward while driving forward, backward while reversing (that is the accelerator in
        // reverse, not a brake), and nothing otherwise - so coasting, braking and the handbrake are "off
        // throttle". The stabiliser replaces the foot's value when it is active.
        this.throttleLevel = this.cruiseActive
                ? this.cruisePedal
                : acceleratorPedal(driver, this.reversing, handbrake);

        // §14 friction motion model: tyres and tracks share the same rigid-body / contact-patch solver
        // (see updateFrictionPhysics); wheeled tyres use a friction ellipse, tracks keep separate caps.
        // It replaces the old speed-state steering / lateral / turning / drift state machine entirely.
        this.updateFrictionPhysics(driver, w, s, a, d, handbrake, viewSteer, prevSpeed);
    }

    // --- §14 Friction motion model ------------------------------------------------------------------
    // A planar rigid body (velocity v at the entity origin + yaw rate) driven by the ground friction of
    // every contact patch. Each patch has its own heading - a steering wheel turns with the steering
    // angle (rear steering wheels counter-steer), a track patch always faces straight ahead. Turning is
    // NOT a yaw-rate command any more: it comes out of friction forces/moments (or track differential).
    //
    // WHEELED tyres: FRICTION ELLIPSE - (fLon/capLon)^2 + (fLat/capLat)^2 <= 1, where capLat =
    // lateralFriction*gripMultiplier*N and capLon = longitudinalFriction*gripMultiplier*N. The data has
    // capLat slightly larger than capLon (offroad .8/.65, street 1.0/.8, ...): lateral grip > forward
    // grip. Lateral demand (cancel vLat) and longitudinal demand (engine, brake, drivetrain drag) are
    // scaled together when the ellipse boundary is crossed; forward friction earned by spinning wheels
    // still consumes budget and shrinks what is left in other directions.
    // TRACKS: separate longitudinal/lateral caps (longitudinalFriction / lateralFriction * N) - their
    // lateral cap is deliberately lower so the drive differential can still pivot (§11); no ellipse.
    //
    // Both: handbrake-locked patches are ONE sliding vector; a locked WHEELED patch uses the same
    // anisotropic ellipse along the slip direction (pure forward slide -> capLon, pure side slide ->
    // capLat). Gravity is folded into v BEFORE the solve (semi-implicit) so static friction can hold a slope; wheeled-only low-speed static stick removes
    // the 20 Hz yaw limit cycle the explicit projection leaves after stopping. Wheel rotational speed is
    // engine-derived via getWheelSpinRate() (displayRpm -> gear ratio -> tyre radius), not a free state.
    private void updateFrictionPhysics(@Nullable Player driver, boolean w, boolean s, boolean a, boolean d,
            boolean handbrake, boolean viewSteer, double prevSpeed) {
        // ---- body frame ----
        double yawRad = Math.toRadians(this.getYRot());
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);           // heading forward, world (x,z)
        double lx = Math.cos(yawRad);
        double lz = Math.sin(yawRad);           // vehicle-local +x axis in world (x,z)
        double velYawRad = Math.toRadians(this.velocityYaw);
        double vx = -this.speed * Math.sin(velYawRad);
        double vz = this.speed * Math.cos(velYawRad);
        double omega = this.yawRate;
        boolean driftingLastTick = this.drifting; // electronic stability reads the previous tick's state
        this.steeringPivotDisplacement = Vec3.ZERO;
        this.drifting = false;
        this.wheelSpin = false;
        this.tractionSlip = false; // keep cut for this tick's drive read; recomputed at the friction solve
        this.slip = 0.0;
        this.recovering = false;
        this.driftTimer = 0.0;

        // ---- steering: visual steerAngle (deg, negative = left, the historical render sign) ----
        this.prevSteerAngle = this.steerAngle;
        double maxSteerDeg = this.steerMaxDeg() * this.steerMultiplier * this.steerSpeedDamp();
        float smooth = Mth.clamp((float) (STEER_SMOOTH_RATE * DT), 0.0f, 1.0f);
        float targetSteer;
        if (this.trackPhysics) {
            targetSteer = 0.0f;
        } else if (viewSteer && driver != null) {
            float errDeg = Mth.wrapDegrees(driver.getYRot() - this.getYRot());
            float lock = Mth.clamp(errDeg / VIEW_STEER_FULL_DEG, -1.0f, 1.0f);
            // Backing up, a given wheel angle yaws the nose the opposite way; invert the lock so the nose
            // still tracks the view while reversing (the historical look-steering behaviour).
            if (this.reversing) {
                lock = -lock;
            }
            targetSteer = (float) (lock * maxSteerDeg);
        } else {
            float input = (a ? 1.0f : 0.0f) - (d ? 1.0f : 0.0f);
            targetSteer = (float) (-input * maxSteerDeg);
        }
        // Electronic stability (docs/new-physics.md §8): while the hull is already sliding, a steering
        // target that turns FURTHER into the slide (same sign as the yaw rate) is scaled by the
        // stability curve. Counter-steer (opposite sign) and neutral steer are untouched. The old
        // speed-state model scaled the yaw-rate target; the friction model's equivalent target is the
        // physical wheel angle itself.
        if (!this.trackPhysics && this.electronicsActive && driftingLastTick && targetSteer * this.yawRate > 0.0) {
            double slideDeg = Math.abs(Mth.wrapDegrees(this.velocityYaw - this.getYRot()));
            targetSteer *= (float) this.stabilitySensitivity(slideDeg);
        }
        this.steerAngle += (targetSteer - this.steerAngle) * smooth;
        // Physics steer angle: positive = steering to the left (wheel forward turns toward local +x).
        double steerPhi = -Math.toRadians(this.steerAngle);

        // ---- gearbox, drive / brake demand ----
        this.updateGear();
        double pedal = this.pedal();
        boolean driving = false;
        double driveAccelSigned = 0.0;   // along heading: + forward, - reverse
        double brakeDecel = 0.0;
        if (!handbrake) {
            if (this.reversing) {
                if (s) {
                    driving = true;
                    driveAccelSigned = -this.reverseDriveAccel() * pedal;
                } else if (w) {
                    brakeDecel = this.brakingEfficiencyScaled(massScaled(REVERSE_BRAKE));
                }
            } else {
                if (w) {
                    driving = true;
                    driveAccelSigned = this.forwardDriveAccel() * pedal;
                } else if (s) {
                    brakeDecel = this.brakeAccel();
                }
            }
        }

        // ---- contacts, normal load, friction ceilings, inertia ----
        List<Vec3> locs = this.wheelLocators;
        int n = Math.max(1, locs.size());
        double minX = 0.0, maxX = 0.0, minZ = 0.0, maxZ = 0.0;
        for (int i = 0; i < locs.size(); i++) {
            Vec3 p = locs.get(i);
            if (p == null) {
                continue;
            }
            if (i == 0) { minX = maxX = p.x; minZ = maxZ = p.z; }
            else { minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x); minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z); }
        }
        double halfGauge = Math.max(0.1, (maxX - minX) * 0.5);
        double inertia = this.mass * ((maxX - minX) * (maxX - minX) + (maxZ - minZ) * (maxZ - minZ)) / 12.0;
        if (!(inertia > 0.01)) {
            inertia = this.mass;
        }
        double slopeDeg = this.terrainPitchValid
                ? Mth.clamp(this.terrainPitch, -GradePhysics.MAX_GRADE_DEG, GradePhysics.MAX_GRADE_DEG)
                : 0.0;
        double theta = Math.toRadians(slopeDeg);
        double normalTotal = this.mass * GRAVITY * Math.cos(theta);
        double nLoad = normalTotal / n;
        // WHEELED tyres use a friction ELLIPSE: capLat = lateralFriction*N is the lateral semi-axis,
        // capLon = longitudinalFriction*N the longitudinal semi-axis. Existing tyre data has lateral
        // slightly larger than longitudinal (offroad .8/.65, street 1.0/.8, ...). Forward friction
        // earned by wheel spin still consumes budget and shrinks what is left for other directions.
        // TRACKS keep the separate longitudinal / lateral ceilings: their lateral friction is
        // deliberately lower so the left/right differential can still pivot in place (§11).
        double capLat = this.lateralFriction * this.gripMultiplier * nLoad;
        double capLon = this.longitudinalFriction * this.gripMultiplier * nLoad;
        // FOOT BRAKE = TYRE LOCK (2026-12-29): on a WHEELED chassis without electronic devices, a
        // foot brake whose torque exceeds the patches' grip (mass*brakeDecel/n > capLon) switches
        // every patch to the handbrake's locked sliding model. The demand stays the tuned
        // brakeAccel(), so heavier / weaker-braked chassis whose demand remains under capLon never
        // lock - their brakes simply are not strong enough to (breaking efficiency keeps its
        // meaning). Electronic devices (ABS) never lock: the clamp in the wheeled branch below holds
        // the demand under the threshold instead.
        boolean absEquipped = this.electronicsActive && !this.electronicStability.isEmpty();
        boolean brakeLockActive = !this.trackPhysics && !absEquipped
                && brakeDecel > 0.0
                && this.mass * brakeDecel / n > capLon;
        this.brakeLockActive = brakeLockActive;
        // TUNE ("载具调教"): brake BIAS (front share of the demand - the total never changes) and the
        // oversteer/understeer LATERAL grip split. Both are wheeled-only; a "front" patch is one whose
        // locator z is above the contact band's centre.
        double centreZ = (minZ + maxZ) * 0.5;
        int frontCount = 0;
        for (int i = 0; i < locs.size(); i++) {
            Vec3 p = locs.get(i);
            if (p != null && p.z > centreZ) {
                frontCount++;
            }
        }
        int rearCount = Math.max(1, n - frontCount);
        if (frontCount == 0) {
            frontCount = 1;
        }
        double brakeWeightFront = this.trackPhysics ? 1.0 : n * this.brakeBiasFront / frontCount;
        double brakeWeightRear = this.trackPhysics ? 1.0 : n * (1.0 - this.brakeBiasFront) / rearCount;
        // Semi-implicit order: fold gravity's slope acceleration into the velocity BEFORE solving the
        // contact-patch friction, so the static-friction check can actually see the pull it has to hold.
        // With gravity added after the solve, a parked vehicle on a slope "zeroes then gets a gravity
        // step" every tick and creeps downhill at g*tan(theta)*DT (measured: 0.043 m/s on a 5 degree
        // slope under the handbrake, 0.131 m/s at 15 degrees). Included here, the locked patches cancel
        // that increment within their cap and a held handbrake is genuinely stationary.
        double gAccel = Math.abs(theta) > 1.0e-4 ? -GRAVITY * Math.tan(theta) : 0.0;
        vx += gAccel * fx * DT;
        vz += gAccel * fz * DT;
        // Drivetrain drag: the historical NATURAL_DECEL (mass- and breaking-efficiency-scaled). It is
        // applied per contact patch as a longitudinal friction demand opposing the rolling direction and
        // fades out as the pedal opens (full throttle = none), exactly like the old drive branch's
        // `NATURAL_DECEL * (1 - pedal)`. Keeping this term is what makes coasting slow the car as before
        // and keeps `holdPedal()` (Shift throttle hold) solvable against the same physics.
        double dragAccel = this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL));

        // ---- tracks: left/right drive differential from the steering target ----
        double diffForce = 0.0;
        if (this.trackPhysics && !handbrake) {
            double auth = this.trackSteerOmega();
            double omegaTarget = 0.0;
            if (viewSteer && driver != null) {
                float errDeg = Mth.wrapDegrees(driver.getYRot() - this.getYRot());
                if (Math.abs(errDeg) > VIEW_STEER_DEADBAND_DEG) {
                    double errRad = Math.toRadians(errDeg);
                    omegaTarget = Mth.clamp(VIEW_STEER_GAIN * errRad - VIEW_STEER_DAMP * omega, -auth, auth);
                }
            } else if (a != d) {
                int turn = a ? -1 : 1;
                omegaTarget = turn * auth;
            }
            double torqueReq = inertia * (omegaTarget - omega) * 8.0;
            diffForce = torqueReq / Math.max(0.05, halfGauge * n);
        }

        // ---- per-patch friction forces + moments ----
        double totalFx = 0.0, totalFz = 0.0, totalTorque = 0.0;
        boolean anyLongSlip = false;
        boolean anyLatSlip = false;
        boolean anyDrive = false;
        double maxLaunchDemand = 0.0;
        double share = this.mass / n;
        // AWD torque distribution along the driven wheel positions (wheeled only; docs §14):
        // t=0 at the frontmost driven wheel, 1 at the rearmost; weight = 1-|t-bias|, normalized.
        // With two axles this is front=1-bias, rear=bias (bias 0.5 -> equal; 0.7 -> 30/70).
        double driveBias = Mth.clamp(this.driveTorqueBias, 0.0, 1.0);
        double zSpan = maxZ - minZ;
        double[] driveWeights = new double[n];
        double driveWeightSum = 0.0;
        for (int i = 0; i < n; i++) {
            Vec3 p = locs.get(i);
            double pz = p == null ? 0.0 : p.z;
            double t = zSpan > 1.0e-9 ? (maxZ - pz) / zSpan : 0.5;
            double weight = Math.max(0.0, 1.0 - Math.abs(t - driveBias));
            driveWeights[i] = weight;
            driveWeightSum += weight;
        }
        if (driveWeightSum <= 1.0e-12) {
            java.util.Arrays.fill(driveWeights, 1.0);
            driveWeightSum = n;
        }
        for (int i = 0; i < n; i++) {
            Vec3 p = locs.get(i);
            double px = p == null ? 0.0 : p.x;
            double pz = p == null ? 0.0 : p.z;
            double phi = 0.0;
            if (!this.trackPhysics && this.isSteeringLocator(px, pz)) {
                if (pz > 0.0) {
                    phi = steerPhi;
                } else if (this.steersBothAxles()) {
                    // Rear steering wheels counter-steer at 30% of the front tan angle (m12 full lock:
                    // front 24.0 deg, rear 7.6 deg). Same signed helper the renderer uses.
                    phi = this.rearSteerRadFromFrontRad((float) Math.toRadians(this.steerAngle));
                } else {
                    phi = -steerPhi;
                }
            }
            double c = Math.cos(phi), sd = Math.sin(phi);
            // contact-point velocity: p = px*L + pz*f, v_p = v + omega*(px*f - pz*L)
            double vpx = vx + omega * (px * fx - pz * lx);
            double vpz = vz + omega * (px * fz - pz * lz);
            double wfx = c * fx + sd * lx, wfz = c * fz + sd * lz;   // wheel forward
            double wlx = c * lx - sd * fx, wlz = c * lz - sd * fz;   // wheel lateral (to its left)
            double vLon = vpx * wfx + vpz * wfz;
            double vLat = vpx * wlx + vpz * wlz;
            double fLon = 0.0;
            double fLat = 0.0;
            // TUNE: per-patch lateral ceiling (oversteer/understeer split) and brake weight (bias).
            boolean frontPatch = !this.trackPhysics && pz > centreZ;
            double capLatPatch = this.trackPhysics ? capLat
                    : capLat * (frontPatch ? this.frontLatFactor : this.rearLatFactor);
            double brakeWeight = this.trackPhysics ? 1.0
                    : (frontPatch ? brakeWeightFront : brakeWeightRear);
            // Handbrake = ALL tyres locked - and the no-ABS foot brake locks them the same way (see
            // brakeLockActive above). A locked contact's friction is a single vector opposite its
            // contact-point velocity (rotation/translation), independent of the wheel's steering angle:
            // locked tyres cannot generate the rolling lateral force a steering input relies on.
            boolean locked = handbrake || brakeLockActive;
            if (locked) {
                // A locked wheel/track is a SLIDING friction patch: one force, opposite the contact
                // point's whole slip velocity, capped by lockCap. In the wheel frame fLon/fLat are
                // components of that same vector, so rotating them back to world gives -v_contact/|v|
                // * |F| regardless of the steering angle. That is why a locked car cannot be steered
                // normally; front+rear sliding together also removes the old front-rolling grip.
                double slip = Math.hypot(vLon, vLat);
                double lockCap;
                if (this.trackPhysics) {
                    lockCap = capLon; // tracks keep their independent longitudinal sliding ceiling
                } else {
                    // Wheeled locked tyre: anisotropic sliding on the same ellipse, along the direction
                    // opposite the slip. eNorm=|v/cap|; slip/eNorm is the ellipse boundary force. Pure
                    // forward slide -> capLon, pure side slide -> capLat, diagonal lies on the ellipse.
                    double eNorm = Math.hypot(vLon / capLon, vLat / capLatPatch);
                    lockCap = eNorm > 1.0e-12 ? slip / eNorm : 0.0;
                }
                double fmag = slip > 1.0e-9 ? Math.min(lockCap, share * slip / DT) : 0.0;
                if (slip > 1.0e-9) {
                    fLon = -vLon / slip * fmag;
                    fLat = -vLat / slip * fmag;
                }
                if (Math.abs(vLat) > 0.35 && slip > 1.0e-9 && share * slip / DT > lockCap) {
                    anyLatSlip = true;
                }
            } else if (this.trackPhysics) {
                // TRACKS: independent longitudinal/lateral ceilings (kept from the pre-circle model so
                // the differential torque can still pivot against the lower lateral resistance).
                double fLatMag = Math.min(capLat, share * Math.abs(vLat) / DT);
                fLat = vLat > 0.0 ? -fLatMag : (vLat < 0.0 ? fLatMag : 0.0);
                if (Math.abs(vLat) > 0.35 && share * Math.abs(vLat) / DT > capLat) {
                    anyLatSlip = true;
                }
                double fd = 0.0;
                if (driving) {
                    double engineForce = this.mass * driveAccelSigned / n;
                    // A damaged side puts down less thrust: split the (already average-scaled) engine
                    // force back out to the two sides by their remaining drive factors. Full health is
                    // a no-op; a dead track leaves only the other side pushing, which yaws the hull
                    // toward the dead side (the old `trackDriveAsymmetry` behaviour).
                    double average = Math.max(0.0, (this.trackLeftFactor + this.trackRightFactor) * 0.5);
                    if (average > 0.0) {
                        double side = px >= 0.0 ? this.trackLeftFactor : this.trackRightFactor;
                        engineForce *= side / average;
                    } else {
                        engineForce = 0.0;
                    }
                    fd += engineForce;
                    anyDrive = true;
                }
                fd += px >= 0.0 ? diffForce : -diffForce;
                if (fd != 0.0) {
                    if (Math.abs(fd) > capLon) {
                        fLon += Math.signum(fd) * capLon;
                        anyLongSlip = true;
                    } else {
                        fLon += fd;
                    }
                } else if (brakeDecel > 0.0) {
                    double brakeForce = this.mass * brakeDecel / n;
                    double stop = share * Math.abs(vLon) / DT;
                    double mag = Math.min(brakeForce, Math.min(capLon, stop));
                    fLon += vLon > 0.0 ? -mag : (vLon < 0.0 ? mag : 0.0);
                    if (brakeForce > capLon && Math.abs(vLon) > 0.35) {
                        anyLongSlip = true;
                    }
                }
                // Drivetrain drag (see dragAccel above): NOT applied while braking - the brake branch
                // already owns the longitudinal demand there.
                if (brakeDecel <= 0.0) {
                    double frr = this.mass * dragAccel * (1.0 - pedal) / n;
                    frr = Math.min(frr, share * Math.abs(vLon) / DT);
                    fLon += vLon > 0.0 ? -frr : (vLon < 0.0 ? frr : 0.0);
                }
                if (Math.abs(fLon) > capLon) {
                    fLon = Math.signum(fLon) * capLon;
                }
            } else {
                // WHEELED: FRICTION ELLIPSE (§14): (fLon/capLon)^2 + (fLat/capLat)^2 <= 1, with
                // capLat=lateralFriction*N and capLon=longitudinalFriction*N (data: lateral slightly
                // larger). Lateral = demand that cancels this patch's sideways slip; longitudinal =
                // engine drive, brake, or drivetrain drag. If the normalized resultant exceeds 1,
                // BOTH demands are scaled by 1/eNorm - forward friction from wheel spin therefore
                // shrinks the maximum still usable in other directions. At zero demand each axis has
                // its own full semi-axis (lateral a little bigger than longitudinal).
                double fLatDemand = -vLat * share / DT * LAT_SOLVE_RELAX;
                double fd = 0.0;
                if (driving) {
                    fd = this.mass * driveAccelSigned * driveWeights[i] / driveWeightSum;
                    anyDrive = true;
                    double ratio = Math.abs(fd) / capLon;
                    if (ratio > maxLaunchDemand) {
                        maxLaunchDemand = ratio;
                    }
                }
                double fLonDemand = 0.0;
                if (fd != 0.0) {
                    fLonDemand = fd;
                } else if (brakeDecel > 0.0) {
                    // TUNE bias: the per-patch brake demand (the total across patches is unchanged).
                    double brakeForce = this.mass * brakeDecel / n * brakeWeight;
                    double stop = share * Math.abs(vLon) / DT;
                    double mag = Math.min(brakeForce, stop);
                    if (absEquipped) {
                        // Simulated ABS (electronic devices): keep the demand under the lock
                        // threshold (tuning.absLimit() x capLon) so the tyres never leave rolling
                        // friction - the car remains steerable under braking and leaves no skid.
                        mag = Math.min(mag, this.tunedAbsLimit * capLon);
                    }
                    fLonDemand = vLon > 0.0 ? -mag : (vLon < 0.0 ? mag : 0.0);
                }
                if (brakeDecel <= 0.0) {
                    double frr = this.mass * dragAccel * (1.0 - pedal) / n;
                    frr = Math.min(frr, share * Math.abs(vLon) / DT);
                    fLonDemand += vLon > 0.0 ? -frr : (vLon < 0.0 ? frr : 0.0);
                }
                double eNorm = Math.hypot(fLonDemand / capLon, fLatDemand / capLatPatch);
                if (eNorm > 1.0 && eNorm > 1.0e-12) {
                    double scale = 1.0 / eNorm;
                    fLon = fLonDemand * scale;
                    fLat = fLatDemand * scale;
                    // The circle is saturated. If the contact was sliding sideways -> drifting; if the
                    // driver is on the throttle -> the driven tyre is slipping too -> wheelSpin, which
                    // makes updateEngineSpeed free-rev the crank (displayRpm) and updateVisualState spin
                    // the wheel from that engine RPM (getWheelSpinRate()).
                    if (Math.abs(vLat) > 0.35) {
                        anyLatSlip = true;
                    }
                    if (driving && Math.abs(fd) > 1.0e-9) {
                        anyLongSlip = true;
                    }
                } else {
                    fLon = fLonDemand;
                    fLat = fLatDemand;
                }
            }
            // force in heading frame (Ff along f, FL along local +x) and world
            double fF = fLon * c - fLat * sd;
            double fL = fLon * sd + fLat * c;
            totalFx += fF * fx + fL * lx;
            totalFz += fF * fz + fL * lz;
            totalTorque += px * fF - pz * fL;
        }

        // ---- integrate the friction forces / yaw moment (gravity was folded in before the solve) ----
        vx += (totalFx / this.mass) * DT;
        vz += (totalFz / this.mass) * DT;
        omega += (totalTorque / inertia) * DT;

        double vmag = Math.hypot(vx, vz);
        double cap = this.reversing ? Math.min(this.getMaxSpeed(), this.reverseMaxSpeed()) : this.getMaxSpeed();
        if (vmag > cap) {
            vx *= cap / vmag;
            vz *= cap / vmag;
            vmag = cap;
        }
        // LOW-SPEED STATIC STICK (wheeled): explicit Coulomb projection over the four patches overshoots
        // at very low speed and left a 20 Hz limit cycle after stopping (measured in tools/FrictionProbe
        // before this: v~0.17 m/s with omega flipping +-0.23 rad/s every tick; handbrake+steer: v~0.06,
        // omega +-0.18). No drive / no foot brake / a slope the coast drag can hold / both v and omega
        // below the stick thresholds -> rest for this tick. The yaw is applied AFTER this check, so a
        // stuck tick does not rotate. Steep slopes (g*tan(theta) > dragAccel) are NOT stuck and still
        // roll; handbrake/steer are allowed (drive and foot brake are what must stay responsive).
        if (!this.trackPhysics && !driving && brakeDecel <= 0.0
                && Math.abs(gAccel) <= dragAccel + 1.0e-9
                && vmag < STICK_SPEED && Math.abs(omega) < STICK_OMEGA) {
            vx = 0.0;
            vz = 0.0;
            omega = 0.0;
            vmag = 0.0;
            anyLatSlip = false;
        }
        // Integrate the heading: the yaw rate the friction moments produced this tick IS the turn.
        this.setYRot(this.getYRot() + (float) Math.toDegrees(omega * DT));
        double vForward = vx * fx + vz * fz;

        this.yawRate = omega;
        if (vmag < 1.0e-3) {
            this.speed = 0.0;
            this.velocityYaw = this.getYRot();
        } else {
            this.speed = vmag;
            this.velocityYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
        }
        this.wheelSpin = anyDrive && anyLongSlip;
        this.launchSlipDemand = driving ? maxLaunchDemand : 0.0;
        this.tractionSlip = this.wheelSpin; // true driven-wheel longitudinal slip only; excludes track pivot below
        // A held handbrake at speed is a slide request in its own right (docs/new-physics.md §9): all
        // tyres have lost their rolling grip, so keep the drift flag on even before a
        // measurable slip angle has built up - that is what drives the tyre smoke / skid-squeal feedback.
        // Tracked chassis never entered the tyre drift state.
        // Tracked chassis never enter the tyre drift state (and its skid-squeal/smoke bound): they only
        // report wheelSpin below. Their lateral friction still saturates physically via anyLatSlip.
        this.drifting = !this.trackPhysics && (anyLatSlip
                || (handbrake && !this.reversing && vmag > STOP_DRIFT_SPEED)
                // A foot-brake lock-up slides in BOTH directions (S forward / W braking the reverse).
                || (brakeLockActive && vmag > STOP_DRIFT_SPEED));

        // ---- reverse-gear state machine (same rules as before) ----
        if (this.reversing) {
            if (vForward >= -1.0e-4) {
                this.reversing = false;
            }
        } else if (!handbrake && s && !w) {
            if (vmag < REVERSE_ENTER_SPEED && vForward <= 0.3) {
                this.reversing = true;
            }
        }
        // Tracked neutral steer under throttle while (nearly) stopped is the engine working against the
        // tracks, not a free roll: let the crank free-rev and the tracks smoke as the old model did.
        if (this.trackPhysics && !handbrake && this.isEngineRunning() && this.throttleLevel > 0.0
                && (a || d || viewSteer) && vmag < TRACK_PIVOT_SPEED) {
            this.wheelSpin = true;
        }

        // TRACTION CONTROL (2026-12-28, electronic devices): a small, smoothed drive-output cut when
        // the driven tyres actually slip (tractionSlip) or the hull is sliding sideways (drifting).
        // Gate = an installed electronic-devices stability curve (all four shipped devices have one;
        // empty = no electronics -> target 0). Track pivot wheelSpin is excluded by tractionSlip.
        boolean tractionControlSlip = this.electronicsActive && !this.electronicStability.isEmpty()
                && (this.tractionSlip || this.drifting);
        double tcTarget = tractionControlSlip ? this.tunedTcCut : 0.0;
        double tcRate = tcTarget > this.tractionControlCut
                ? TRACTION_CONTROL_ATTACK_RATE : TRACTION_CONTROL_RELEASE_RATE;
        this.tractionControlCut += (tcTarget - this.tractionControlCut) * (1.0 - Math.exp(-tcRate * DT));

        this.updateWallClamp();
        this.updateEngineSpeed(true, this.throttleLevel, handbrake);
        this.updateGForces(prevSpeed);
    }

    // Whether a contact locator is one of the steering wheels ("turning wheel locators").
    private boolean isSteeringLocator(double x, double z) {
        for (Vec3 t : this.turningWheelLocators) {
            if (t != null && Math.abs(t.x - x) < 0.05 && Math.abs(t.z - z) < 0.05) {
                return true;
            }
        }
        return false;
    }

    // --- Tracked-chassis steering helpers (docs/new-physics.md §11, §14) ------------------------------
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

    // Fraction of the engine's thrust that reaches the ground while steering: the dual-flow unit takes
    // its power from the same crank, so a hard turn is also a slower one. 1.0 for a wheeled chassis.
    private double trackDriveEfficiency() {
        if (!this.trackPhysics) {
            return 1.0;
        }
        double rel = Mth.clamp(Math.abs(this.yawRate) / TRACK_STEER_OMEGA, 0.0, 1.0);
        return 1.0 - TRACK_STEER_POWER_SPLIT * rel;
    }

    // AIRBORNE steering only: the grounded path is updateFrictionPhysics, where the yaw comes from tyre
    // friction. With no contact the old yaw-rate controller still turns the chassis in mid-air: look
    // steering drives a P-D target rate, keyboard steering ramps yawRate towards +/-omega. Also tracks
    // the visual steerAngle. (No ground drift branch here - that state machine was replaced by §14.)
    private void updateSteering(boolean steering, int turn, double omega, Player driver) {
        this.prevSteerAngle = this.steerAngle;
        // --- Halo-style LOOK STEERING ("steer with view") -------------------------------------------
        // The heading target is the driver's LOOK yaw (player yRot, synced to the server while riding):
        // the P-D controller asks for a yaw rate that closes the heading error (yaw increasing = turning
        // right = toward a larger view yaw; the same sign convention as keyboard steering where `turn` is
        // -1 for left / +1 for right). The request is clamped to the speed-limited authority `omega`, so
        // at a standstill nothing turns, and in reverse the nose still tracks the view (S drives the hull
        // backwards via velocityYaw 180 degrees off the nose). Ramping reuses the normal steer ramp.
        if (this.steerWithView && driver != null) {
            float viewYaw = driver.getYRot();
            float errDeg = Mth.wrapDegrees(viewYaw - this.getYRot());
            double maxRate = Math.abs(omega);
            double desired = 0.0;
            if (Math.abs(errDeg) > VIEW_STEER_DEADBAND_DEG) {
                double errRad = Math.toRadians(errDeg);
                desired = Mth.clamp(VIEW_STEER_GAIN * errRad - VIEW_STEER_DAMP * this.yawRate,
                        -maxRate, maxRate);
            }
            this.viewSteerRate = desired;
            if (!this.trackPhysics) {
                // Front wheels visually lock in proportion to the heading error (full lock at 45 deg).
                float lock = Mth.clamp(errDeg / VIEW_STEER_FULL_DEG, -1.0f, 1.0f);
                float targetSteer = (float) (lock * this.steerMaxDeg() * this.steerMultiplier);
                this.steerAngle += (targetSteer - this.steerAngle) * Mth.clamp(STEER_SMOOTH_RATE * DT, 0.0f, 1.0f);
            } else {
                this.steerAngle += (0.0f - this.steerAngle) * Mth.clamp(STEER_SMOOTH_RATE * DT, 0.0f, 1.0f);
            }
            double rampRate = Math.abs(desired) < 1.0e-4 && Math.abs(this.yawRate) < 1.0e-4
                    ? STEER_RAMP_RATE
                    : this.speedScaledSteerRamp(desired * this.yawRate < 0.0 ? STEER_COUNTER_RAMP_RATE : STEER_RAMP_RATE);
            if (this.yawRate < desired) {
                this.yawRate = Math.min(desired, this.yawRate + rampRate * DT);
            } else if (this.yawRate > desired) {
                this.yawRate = Math.max(desired, this.yawRate - rampRate * DT);
            }
            this.applyYawRotation();
            return;
        }
        this.viewSteerRate = this.yawRate;
        // Tracks have no steering wheels: their yaw comes from the track speed difference, so the
        // visual steer angle stays at neutral (otherwise a track binding that used the steering slots
        // would turn its wheels like a car's).
        // The VISUAL lock also shrinks with the steering tires: a car with two dead front tires cannot
        // turn its wheels as far either.
        float targetSteer = !this.trackPhysics && driver != null && driver.xxa != 0.0f
                ? (float) (-driver.xxa * this.steerMaxDeg() * this.steerMultiplier) : 0.0f;
        this.steerAngle += (targetSteer - this.steerAngle) * Mth.clamp(STEER_SMOOTH_RATE * DT, 0.0f, 1.0f);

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
        this.applyYawRotation();
    }

    // Rotate the body around the STEERING AXIS (centroid of the steering-wheel locators), not around
    // the entity origin. If the pivot is at local P, keeping it fixed in the world while the yaw goes
    // old -> new needs the origin to move by R(old)*P - R(new)*P. That shift is added to this tick's
    // horizontal displacement in runPhysicsAndMove(), so it still goes through normal collision/move.
    private void applyYawRotation() {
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

    // Slope resistance for the ground under the wheels, m/s^2. The sign is on the GRADE: positive
    // means the ground rises in the forward direction, i.e. gravity has a component towards the
    // vehicle's REAR. Zero until the first tilt measurement and on the flat - see GradePhysics.
    private double gradeResistance() {
        if (!this.terrainPitchValid) {
            return 0.0;
        }
        // A straight climb is limited by the longitudinal tyre cap (0.8x lateral by default), not by the
        // old lateral reference; use the same friction coefficient the solver uses for forward grip.
        return GradePhysics.resistance(this.terrainPitch, this.longitudinalFriction * this.gripMultiplier, this.mass);
    }

    // Gravity's along-slope component used by the friction model (m/s^2): positive when the ground
    // rises toward the chassis front (it costs forward speed), negative downhill. `GradePhysics`
    // expresses resistance per unit of HORIZONTAL travel as g*tan(theta); the friction solver keeps
    // that convention and adds its own per-patch normal load (m*g*cos(theta)), so this is the pure
    // slope piece with no rolling-resistance term.
    private double slopeAccel() {
        if (!this.terrainPitchValid) {
            return 0.0;
        }
        double clamped = Math.max(-GradePhysics.MAX_GRADE_DEG,
                Math.min(GradePhysics.MAX_GRADE_DEG, this.terrainPitch));
        return GRAVITY * Math.tan(Math.toRadians(clamped));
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
        } else if (this.isEngineRunning() && !this.handbrake && !this.brakeLockActive
                && this.throttleLevel > LAUNCH_SLIP_MIN_PEDAL
                && animSpeed < LAUNCH_SLIP_FADE_SPEED
                && this.launchSlipDemand > LAUNCH_SLIP_MIN_DEMAND) {
            // LAUNCH SLIP VISUAL: a hard launch from low speed. The wheels keep their rolling rate
            // and gain a fraction of the ENGINE's rate (getWheelSpinRate, from the launch-flare
            // displayRpm) - the closer the demand sits to the grip ceiling, the more they blur.
            // Fades to pure rolling by LAUNCH_SLIP_FADE_SPEED. Local readout only, like wheelSpin.
            double fade = 1.0 - animSpeed / LAUNCH_SLIP_FADE_SPEED;
            double slip = Math.min(this.launchSlipDemand, 1.0) * fade
                    * Mth.clamp((this.throttleLevel - LAUNCH_SLIP_MIN_PEDAL) / (1.0 - LAUNCH_SLIP_MIN_PEDAL), 0.0, 1.0);
            this.wheelAngle = (float) (this.wheelAngle + (spinSign
                    * (animSpeed / this.visualWheelRadius
                    + slip * this.getWheelSpinRate() / this.visualWheelRadius) * DT));
        } else if (this.handbrake || this.brakeLockActive) {
            // ALL tyres are LOCKED (the handbrake, or the foot brake on a no-ABS chassis): the wheel
            // is skidding, not rolling - hold the accumulated angle while the hull slides on. Local
            // readout only (same limitation as wheelSpin): a remote observer's wheels keep rolling;
            // the server-spawned smoke and the synced drifting flag are what carry the lock-up out.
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
        // A straight-line lock-up (handbrake, or the no-ABS foot brake) has ~0 slide angle but all
        // tires are still scrubbing, so it keeps a minimum plume instead of falling through the
        // slide-scaled count.
        if (this.handbrake || this.brakeLockActive) {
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
        // DENSE AT THE CONTACT (2026-12-29 user: "撞击…的火花应该在接触位置密集产生，而不是在实体
        // 位置产生"): the burst belongs at the hull corners furthest along the wall normal - the
        // leading face's vertical edge pair, whose top and bottom corners span where the hull
        // actually hit - not at the entity centre offset by half a box.
        Vec3[] w = this.hullCornersWorld();
        double best = Double.NEGATIVE_INFINITY;
        for (Vec3 c : w) {
            best = Math.max(best, this.wallSideX * c.x + this.wallSideZ * c.z);
        }
        List<Vec3> contact = new ArrayList<>();
        for (Vec3 c : w) {
            if (this.wallSideX * c.x + this.wallSideZ * c.z >= best - 0.15) {
                contact.add(c);
            }
        }
        if (contact.isEmpty()) {
            return;
        }
        int per = Math.max(1, count / contact.size());
        int rest = count - per * contact.size();
        for (Vec3 c : contact) {
            int n = per + (rest-- > 0 ? 1 : 0);
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, n, 0.12, 0.15, 0.12, 0.12);
        }
    }

    // Server-side only: the rolled-over hull's CONTINUOUS scrape sparks (the twin of the collision
    // burst above - same lava particles). Emitted at the hull's leading edge along its slide
    // direction, near the ground, while a non-wheel face slides at speed.
    private void spawnScrapeSparks() {
        int count = (int) Mth.clamp(1 + this.speed * 0.4, 1.0, 4.0);
        // DENSE AT THE CONTACT: the grinding happens where the CURRENT detection face meets the
        // ground, freshest along its LEADING edge - so the sparks go to the face ring's lowest
        // corners biased to the slide direction, not to the entity centre.
        Vec3[] w = this.hullCornersWorld();
        int[] ring = ROLL_FACES[Math.max(0, Math.min(ROLL_FACES.length - 1, this.rollFace))];
        double vRad = Math.toRadians(this.velocityYaw);
        double dirX = -Math.sin(vRad);
        double dirZ = Math.cos(vRad);
        double minY = Double.MAX_VALUE;
        for (int idx : ring) {
            minY = Math.min(minY, w[idx].y);
        }
        List<Vec3> contact = new ArrayList<>();
        for (int idx : ring) {
            if (w[idx].y <= minY + 0.25) {
                contact.add(w[idx]);
            }
        }
        if (contact.isEmpty()) {
            return;
        }
        // The leading edge pair: the two contact corners furthest along the slide.
        Vec3 leadA = null;
        Vec3 leadB = null;
        for (Vec3 c : contact) {
            if (leadA == null || dirX * c.x + dirZ * c.z > dirX * leadA.x + dirZ * leadA.z) {
                leadB = leadA;
                leadA = c;
            } else if (leadB == null || dirX * c.x + dirZ * c.z > dirX * leadB.x + dirZ * leadB.z) {
                leadB = c;
            }
        }
        Vec3 b = leadB != null ? leadB : leadA;
        int per = Math.max(1, count / 2);
        int rest = count - per * 2;
        for (Vec3 c : new Vec3[]{leadA, b}) {
            int n = per + (rest-- > 0 ? 1 : 0);
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.1, c.z, n, 0.15, 0.1, 0.15, 0.10);
        }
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
        // Landing suspension inertia (2026-12-28): only the real airborne->ground rising edge from
        // runPhysicsAndMove calls this. Small bumps (impact <1 m/s) leave the car's attitude untouched.
        if (this.rollMode == ROLL_NORMAL && impactSpeed >= LANDING_SUSPENSION_MIN_IMPACT) {
            this.landingSuspensionTicks = Math.max(this.landingSuspensionTicks, LANDING_SUSPENSION_TICKS);
            // compress the suspension downwards first (negative visual Y); the spring rebounds up and rings.
            double kick = Mth.clamp(impactSpeed * LANDING_BOUNCE_VEL_PER_IMPACT,
                    LANDING_BOUNCE_MIN_VEL, LANDING_BOUNCE_MAX_VEL);
            this.suspensionOffsetY = 0.0;
            this.suspensionVelY = -kick;
        }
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
            // LANDING SPARKS (2026-12-29 user: "载具受到摔落伤害也应该在落地点生成火花"): a fall that
            // costs HP throws the same lava burst a wall hit does - at the landing point, count
            // scaling with the impact speed exactly like spawnCollisionSparks.
            this.spawnLandingSparks(impactSpeed);
            double damage = FALL_DAMAGE_COEFF * (impactSpeed - FALL_DAMAGE_THRESHOLD)
                    * (impactSpeed - FALL_DAMAGE_THRESHOLD);
            // Landing damage is REPAIRABLE too (see updateRepair).
            this.damageRecoverably((float) damage);
            PacketDistributor.sendToPlayersTrackingEntity(this, new VehicleImpactEventPayload(
                    this.getId(), true, true, impactSpeed));
        }
    }

    // Server-side only: lava-burst sparks at the landing point of a HP-costing fall (the twin of
    // spawnCollisionSparks - same particles, same count curve, but centred on the hull's landing
    // spot instead of a wall edge).
    private void spawnLandingSparks(double impactSpeed) {
        int count = (int) Math.min(2 + impactSpeed * 0.5, 10);
        // DENSE AT THE CONTACT (2026-12-29 user: "落地产生的火花应该在接触位置密集产生"): the whole
        // underside lands together, so the burst is split across every corner in the lowest
        // contact band - the spots that actually slapped the ground - not the entity centre.
        Vec3[] w = this.hullCornersWorld();
        double minY = Double.MAX_VALUE;
        for (Vec3 c : w) {
            minY = Math.min(minY, c.y);
        }
        List<Vec3> contact = new ArrayList<>();
        for (Vec3 c : w) {
            if (c.y <= minY + 0.25) {
                contact.add(c);
            }
        }
        if (contact.isEmpty()) {
            return;
        }
        int per = Math.max(1, count / contact.size());
        int rest = count - per * contact.size();
        for (Vec3 c : contact) {
            int n = per + (rest-- > 0 ? 1 : 0);
            ((ServerLevel) this.level()).sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.1, c.z, n, 0.15, 0.1, 0.15, 0.12);
        }
    }

    // The hull prism's 8 corners in world space (roll locators + roll.height, the same geometry the
    // F3+B overlay draws) - the contact-point positions the three spark spawns above split their
    // bursts across.
    private Vec3[] hullCornersWorld() {
        Vec3[] local = this.rollCornersLocal();
        Vec3[] w = new Vec3[local.length];
        for (int i = 0; i < local.length; i++) {
            w[i] = this.bodyToWorld(local[i], this.getYRot(), this.visualPitch, this.visualRoll);
        }
        return w;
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
    // skid squeal; the flag is derived per tick on both sides in updateFrictionPhysics (§14).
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

    // --- Rollover: the hull as a rigid prism --------------------------------------------------------
    // The hull is the prism whose BASE QUAD is the four rollover locators (the ground-contact points) and
    // whose height is `roll.height`; its EIGHT corners are the tumble probes.
    //
    // Every tick the world-vertical line through the centre of mass (`roll.mass center`) leaves that prism
    // through exactly one face - the DETECTION FACE - and that face's four corners are the ACTIVE probes.
    // They get the same treatment the four tyre rays always had: a probe with ground under it is lifted to
    // it, a probe hanging over a drop makes the hull rotate toward it. Two differences: the angle is NOT
    // limited (a hung probe tips the hull right over), and the hull is PINNED to the corner it is standing
    // on, so the rotation also MOVES it - a box rolling over its edge rather than spinning in place, and it
    // can never sink into the terrain it is lying on.
    //
    // While the detection face is the base quad the hull is upright. The moment it is any OTHER face, the
    // centre of mass is outside the base quad: the hull is on its side or its roof - ROLLED OVER. That is
    // when the drive is cut and the rider's view stops tilting. A right-click winches the hull back over in
    // ROLL_RIGHT_TICKS.
    private static final int ROLL_NORMAL = 0;           // upright: normal driving
    private static final int ROLL_OVER = 1;             // on its side/roof: controls cut, timer running
    private static final int ROLL_RIGHTING = 2;         // right-click winch pulling it back over
    // Friction tumble: a hull that is over and still sliding rolls in the direction it is travelling - the
    // contact edge catches and the box topples that way, like a barrel skidding on its side. Rolling without
    // slipping is w = v / r, with r the distance from the contact edge to the centre of mass.
    private static final double ROLL_TUMBLE_MIN_SPEED = 1.0;  // m/s, blend reference (see integrate rolled dynamics)
    // 2026-11-14: halved on request (rate x0.5, cap 120 -> 60) - the wreck tumbled too fast.
    private static final double ROLL_TUMBLE_GAIN = 0.5;       // fraction of the geometric w = v / r
    private static final double ROLL_TUMBLE_MAX_RATE = 60.0;  // deg/s cap
    // 2026-12-28 user: one law for moving and stopped hulls, with rolling resistance and an edge-length
    // cutoff. Wreck rolling always has the contact viscous damping (rest damping 5/s, rising continuously to
    // the existing 20/s tumble grip by speed=1 m/s) and the fit spring fades out as the tumble becomes
    // driven: speed>=1 -> old pure rolling servos (spring weight 0); speed=0 -> old wn8 fitting spring +
    // 5/s viscous damping (no g-fall in ROLL_OVER). No discontinuity at speed=1.
    private static final double ROLL_TUMBLE_REST_DAMPING = 5.0; // 1/s, angular velocity damping at rest
    private static final double ROLL_TUMBLE_ROLLING_RESISTANCE = 1.2; // m/s^2 extra while actually rolling
    // Scrape sparks (2026-12-29): minimum slide speed (m/s) before a non-wheel-face grind throws
    // sparks - below this the hull is settling, not grinding.
    private static final double ROLL_SCRAPE_SPARK_MIN_SPEED = 1.0;
    // BOX TUMBLE (2026-12-29 user: "滚起来像个球，而不是一个长方体"): the old unified law drives omega
    // toward the pure-rolling rate v/r - wheel/ball physics. A real BOX differs in two ways, both
    // added here as incrementally-tunable terms on top of the tuned law:
    //   1. PIVOT GRAVITY TORQUE: while a face holds, gravity's moment about the pivot edge is
    //      RESTORING (m g lever, lever = CG-to-pivot-edge horizontal distance): the roll sags as it
    //      climbs its own CG toward the apex, the lever shrinking to 0 as the plumb line nears the
    //      edge - the per-face "tip, hesitate" cadence. Weight 0 = off.
    //   2. FACE-SLAP LOSS: each face landing costs a chunk of angular + translational momentum -
    //      the "chunk, chunk" a ball never has.
    private static final double ROLL_PIVOT_TORQUE = 1.0;           // weight of the pivot-edge gravity moment
    private static final double ROLL_PIVOT_TORQUE_MIN_ARM = 0.25;  // CG-to-pivot distance floor (m), keeps alpha finite
    private static final double ROLL_FACE_SLAP_KEEP = 0.60;        // angular rate kept when a face lands
    private static final double ROLL_FACE_SLAP_SPEED_KEEP = 0.85;  // translational speed kept (the slap scrubs)
    private static final double ROLL_FACE_SLAP_MIN_RATE = 15.0;   // deg/s: below this the face change is settling, not a slap
    // Tumble strength is no longer an arbitrary aspect power. For the face currently on the ground:
    //   hCG   = perpendicular distance from rollMassCenter to that face (CG height above contact)
    //   lever = horizontal distance from CG's projection to the nearest pivot edge of that face
    //   friction overturning torque = mu * N * hCG (N~mg); gravity restoring torque = mg * lever
    // strength = clamp(mu*hCG/lever, 0, 1) with mu=ROLL_OTHER_FACE_MU. Only axes that actually roll to
    // a neighbouring face are enabled for the current face (a side face spins about its normal, not roll).
    private static final int ROLL_RIGHT_TICKS = 30;     // 1.5 s to swing it back upright
    // (2026-12-23) The autonomous righting torque was removed. (2026-12-27) Throttle righting returns as
    // a driver-commanded angular TARGET: holding the accelerator while rolled onto a SIDE face (2..5; not
    // the roof) makes the same critically damped attitude spring command 0 deg. It is integrated through
    // the inertia state, not a direct step; releasing the throttle removes the command immediately.
    private static final int ROLL_MODE_HYST = 3;        // ticks a face must persist before the state flips
    private static final double ROLL_SLIDE_FRICTION = 6.0; // m/s^2, wheels/base face resting: quick recovery stop
    private static final double ROLL_OTHER_FACE_MU = 0.2;  // Coulomb mu for side/roof/other faces on the ground
    // Friction coefficient used only in the TUMBLE torque balance (2026-12-28 user: rolling over faces was
    // still a bit too hard; set the friction used to COMPUTE face tipping to 0.8). Sliding/deceleration
    // still uses ROLL_OTHER_FACE_MU=0.2; this is the ground-contact friction moment mu*N*hCG in
    // tumbleStrengths only.
    private static final double ROLL_TUMBLE_TIP_MU = 0.8;
    // A WRECK ON A HILL KEEPS GOING (2026-11-24). The tumble is driven by speed (w = v / r), so a hull that
    // lost its speed on a slope froze halfway down. The surface the DETECTION FACE rests on is now fitted
    // every tick (updateRollSlope) and gravity pulls the wreck along it: the wreck accelerates downhill, the
    // acceleration feeds the speed, and the speed is what drives the tumble - so the two are one coupled pair
    // (v <-> w through the rolling constraint), not two separate feedback loops.
    private static final double ROLL_SLOPE_STOP_DEG = 6.0;      // below this a wreck does not roll on its own
    private static final double ROLL_ROLL_ACCEL_FACTOR = 0.6;    // share of g*sin(slope) a rolling box gets
    private static final double ROLL_DOWNHILL_TURN_SECONDS = 1.2; // how fast its travel turns downhill
    private static final double ROLL_SLIDE_STOP_SPEED = 0.25;    // m/s, below this a wreck on the flat parks
    private static final float ROLL_HANG_PUSH_DEG = 3.5f;        // extra press on a side with no ground under it
    private static final float ROLL_MAX_STEP = 6.0f;    // deg/tick cap on one tick of the probe fit
    private static final float ROLL_HANG_STEP = 2.0f;   // deg/tick cap while a probe hangs over a drop
    private static final double ROLL_DEEP_DROP = 24.0;  // blocks an unsupported probe hangs down
    private static final double ROLL_RAY_UP = 2.5;      // blocks above a probe the ground ray starts at
    private static final double ROLL_REST_EPS = 0.6;    // how far above its ground a hull may be and still rest
    private static final double ROLL_REST_DEADBAND = 0.005; // corrections smaller than this are not applied
    private static final float ROLL_ADOPT_SNAP = 8.0f;  // deg a remote copy tolerates before snapping to the wire
    private static final float ROLL_PUBLISH_STEP = 4.0f; // deg a mirrored pose may drift before the tag is re-sent
    private static final double ROLL_PIN_BAND = 0.06;   // blocks: corners this close to the lowest are all "contact"
    // THREE-POINT SUPPORT (2026-12-23). A rolled hull that has lost its momentum (speed below ROLL_TUMBLE_MIN_SPEED)
    // can come to rest on uneven ground with THREE of the detection face's four probes touching the terrain and
    // the fourth hanging over a dip / edge. The normal hang rule ("a probe with nothing under it is pulled down
    // to ROLL_DEEP_DROP") then makes that corner chase the void every tick, rocking the hull about the three
    // contact corners - a visible 20 Hz jitter. Once at least three probes TOUCH (their corner is within
    // ROLL_CONTACT_GAP of its ground), the hanging fourth is no longer pulled down: its `want` is frozen at its
    // CURRENT height (zero residual -> it contributes nothing to the fit) and the hanging-side push is skipped
    // for it. The hold is re-evaluated every tick: the moment a second probe lifts, or the fourth touches, the
    // normal hang logic resumes.
    private static final double ROLL_CONTACT_GAP = 0.06; // blocks: corner at most this far above its ground = touching
    // LOW-CONTACT REST LATCH (2026-12-27). The three-point hold above needs >=3 touching corners. A hull
    // that stops leaning on a block edge / one corner can instead have only 1-2 touching corners: the
    // least-squares fit then alternates between two support solutions every tick (pitch/roll flip by
    // ~4 deg and restHullOnGround lifts it ~0.5 blocks each way) - the same visible 20 Hz shake. A single
    // hanging corner must still be allowed to tip the hull over a ledge, so we do NOT simply freeze from
    // the first contact. Only when the applied fit step reverses direction at low contact and low speed
    // do we latch the current face + contact mask and hold the attitude; the latch releases after the
    // face/contact mask has been different for ROLL_LOW_CONTACT_RELEASE_TICKS consecutive ticks (a real
    // change of support, not the every-other-tick oscillation).
    private static final int ROLL_LOW_CONTACT_LIMIT = 2;
    private static final int ROLL_LOW_CONTACT_RELEASE_TICKS = 3;
    private static final float ROLL_REST_REVERSE_STEP = 0.25f; // deg: smaller steps are fit noise
    // With no throttle (or on the roof face 1) the hull still rotates only by its friction tumble / ground
    // spring and stays where it stopped; right-click winch (ROLL_RIGHTING, 1.5 s, same spring to 0) remains
    // the manual recovery for every face including upside down.
    private boolean airborne;                           // the last tilt update was in the air
    // All four ACTIVE probes had ground within reach on the last grounded tick. Read by the tilt follow: a
    // hull hanging part of itself over a drop tips toward the void SLOWLY (see ROLL_HANG_STEP).
    private boolean allProbesSupported;
    private static final int FACE_BOTTOM = 0;           // the base quad = the four "tyre" probes
    // Corner rings of the six faces. 0..3 are the base quad (front-left, front-right, rear-left,
    // rear-right) and 4..7 the same points raised by `roll.height`. A face whose ring contains a raised
    // corner is not the base quad, i.e. the hull is over.
    private static final int[][] ROLL_FACES = {
            {0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {1, 3, 7, 5}, {3, 2, 6, 7}, {2, 0, 4, 6}};
    private int rollMode = ROLL_NORMAL;
    private int rollRightTicks;        // progress of the winch-back animation
    private float pitchRate;           // deg/s angular velocity - preserved in mid-air (no torque there)
    private float rollRate;
    private int landingSuspensionTicks; // >0: NORMAL landing spring is under-damped, instant snap held off
    private double suspensionOffsetY;   // blocks, visual vertical suspension displacement (+up)
    private double prevSuspensionOffsetY;
    private double suspensionVelY;      // blocks/s, vertical oscillator velocity
    private boolean hullGrounded;      // the hull prism has terrain under it (not falling)
    // The surface the CURRENT detection face rests on (any face, not just the base): downhill direction in
    // world space and the angle, fitted from the probes that have ground under them. Consumed by the
    // rolled-over physics so a wreck keeps rolling to the bottom of a hill (see rollSlope*).
    private double rollSlopeDeg;
    private double rollDownhillX;
    private double rollDownhillZ;
    private boolean rollSlopeValid;
    private int rollFace = FACE_BOTTOM; // detection face last tick (state flip + debugging)
    // The detection face the last FACE-SLAP saw (2026-12-29): the flip edge is where a tumbling box
    // lands its next face and loses a chunk of momentum. Tracked on both simulating sides.
    private int lastSlapFace = FACE_BOTTOM;
    private int rollFaceTicks;         // consecutive ticks on the far side of the flip (hysteresis)
    // Low-contact rest latch (see the constants above). -1 = not latched; otherwise the detection-face
    // probe mask (bits 0..3) and face it was latched on. The previous applied fit step detects reversal.
    private int lowContactLatchMask = -1;
    private int lowContactLatchFace = -1;
    private int lowContactLatchReleaseTicks;
    private float restPrevStepP;
    private float restPrevStepR;
    // Server side: ticks left of "the driving client owns the hull pose" (see acceptDriverHullState). While it
    // is positive the ground fit does not run here at all - the pose is whatever the client last reported.
    private int hullMirrorTicks;
    // Attitude the synced tag last carried, so a mirrored pose can be re-published as soon as it has moved far
    // enough for a watching copy to notice (ROLL_ADOPT_SNAP is what those copies snap at).
    private float publishedPitch;
    private float publishedRoll;
    private double rollHeight = BaseVehicleData.DEFAULT_ROLL_HEIGHT;
    private Vec3 rollMassCenter = BaseVehicleData.DEFAULT_ROLL_MASS_CENTER;
    // Camera rollover blend (see getCameraPitch / cameraRolledBlend): eased 0..1 the other way round from the
    // detection face, so cancelling the view tilt and moving the third-person orbit to the vehicle origin are
    // transitions instead of snaps. 1.0 s (2026-11-24, asked for) - it is the same knob the rollover screen
    // overlay fades on, so the view, the boom and the dark border all move together.
    private static final double CAMERA_ROLL_BLEND_SECONDS = 1.0;
    private static final double CAMERA_ROLLED_EXTRA_DISTANCE = 2.0; // blocks added to the chase boom
    private float cameraRolledBlend;
    private float prevCameraRolledBlend;

    // The eight corners of the hull prism in the vehicle-local (data) frame.
    private Vec3[] rollCornersLocal() {
        List<Vec3> src = this.wheelLocators.size() >= 4
                ? this.wheelLocators : BaseVehicleData.DEFAULT_WHEEL_LOCATORS;
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 4; i++) {
            Vec3 p = src.get(i);
            c[i] = p;
            c[i + 4] = p.add(0.0, this.rollHeight, 0.0);
        }
        return c;
    }

    // Moment of inertia for the two attitude axes from the roll prism's extents (wheel/track locators raised
    // by roll.height) and the resolved mass. A box: I_pitch = m/12 (height^2 + length^2), I_roll =
    // m/12 (width^2 + height^2). The spring/damper coefficients below are derived from this I, so a
    // heavier/longer chassis stores more angular momentum at the same rate.
    private void updateAttitudeInertia() {
        Vec3[] c = this.rollCornersLocal();
        double halfX = 0.05, halfZ = 0.05, minY = 0.0, maxY = 0.0;
        for (Vec3 p : c) {
            halfX = Math.max(halfX, Math.abs(p.x));
            halfZ = Math.max(halfZ, Math.abs(p.z));
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
        }
        double width = 2.0 * halfX;
        double length = 2.0 * halfZ;
        double height = Math.max(0.05, maxY - minY);
        double mass = Math.max(0.1, this.mass);
        this.attitudeInertiaPitch = Math.max(1.0e-3, mass * (height * height + length * length) / 12.0);
        this.attitudeInertiaRoll = Math.max(1.0e-3, mass * (width * width + height * height) / 12.0);
    }

    // Critically damped angular spring toward the equilibrium pitch/roll. The torque is
    //   K*(target-angle) - C*omega + I*extraAlpha,  K = I*omegaN^2, C = 2*zeta*I*omegaN
    // then alpha = torque/I is integrated semi-implicitly and the angle uses the NEW omega. Using the
    // inertia means any torque impulse (e.g. a future collision or an asymmetric righting command) gives
    // a heavy chassis a smaller angular acceleration. `extraAlpha` is an angular acceleration in deg/s^2.
    private void integrateAttitudeSpring(float targetPitch, float targetRoll,
                                         double extraAlphaPitch, double extraAlphaRoll) {
        this.integrateAttitudeSpring(targetPitch, targetRoll, extraAlphaPitch, extraAlphaRoll, 1.0);
    }

    private void integrateAttitudeSpring(float targetPitch, float targetRoll,
                                         double extraAlphaPitch, double extraAlphaRoll,
                                         double springScale) {
        double rad2deg = 180.0 / Math.PI;
        double wn = ATTITUDE_SPRING_OMEGA;
        double kP = this.attitudeInertiaPitch * wn * wn;
        double zeta = this.rollMode == ROLL_NORMAL && this.landingSuspensionTicks > 0
                ? LANDING_SUSPENSION_DAMPING_RATIO : ATTITUDE_DAMPING_RATIO;
        double cP = 2.0 * zeta * this.attitudeInertiaPitch * wn;
        double scale = Mth.clamp(springScale, 0.0, 4.0);
        double torqueP = scale * (kP * Math.toRadians(targetPitch - this.visualPitch)
                - cP * Math.toRadians(this.pitchRate))
                + this.attitudeInertiaPitch * Math.toRadians(extraAlphaPitch);
        double kR = this.attitudeInertiaRoll * wn * wn;
        double cR = 2.0 * zeta * this.attitudeInertiaRoll * wn;
        double torqueR = scale * (kR * Math.toRadians(targetRoll - this.visualRoll)
                - cR * Math.toRadians(this.rollRate))
                + this.attitudeInertiaRoll * Math.toRadians(extraAlphaRoll);
        this.pitchRate = this.clampAttitudeRate(this.pitchRate
                + (float) (torqueP / this.attitudeInertiaPitch * rad2deg * DT));
        this.rollRate = this.clampAttitudeRate(this.rollRate
                + (float) (torqueR / this.attitudeInertiaRoll * rad2deg * DT));
        this.visualPitch += this.pitchRate * (float) DT;
        this.visualRoll += this.rollRate * (float) DT;
    }

    private float clampAttitudeRate(float rate) {
        return Mth.clamp(rate, -ATTITUDE_MAX_RATE, ATTITUDE_MAX_RATE);
    }

    // Falling-probe free fall (2026-12-27; extended 2026-12-28 to low ground): every active probe that
    // is NOT touching (ground=NaN, or its current corner is more than TILT_SUPPORT_DROP above its own
    // ground) accelerates downward uniformly at g=ROLL_PROBE_FALL_G blocks/s^2. Its Jacobian:
    //   jp = dy/dpitch, jr = dy/droll (blocks per degree) averaged over the falling probes,
    //   direction u = -normalize(avgJp, avgJr) (steepest descent of those points),
    //   coeff = |(avgJp,avgJr)|, alphaDeg = g / max(coeff, ROLL_PROBE_FALL_MIN_LEVER).
    // Then omega += alpha*DT and angle += omega*DT with NO spring, damping or rate cap (uniform
    // acceleration). Non-NaN `want` stays up-only; this is gravity, not the terrain spring pulling down.
    // The angular acceleration (deg/s^2) of the falling-probe gravity, as {pitch, roll}; null if no
    // probe is falling or the lever degenerates. Shared by the NORMAL g-fall and the unified ROLL_OVER
    // branch (which now also keeps the probes' normal falling/raising physics).
    private double[] probeFallAcceleration(float pitch0, float roll0, float yaw, Vec3[] local, int[] active,
                                           double[] ground) {
        double sumJp = 0.0;
        double sumJr = 0.0;
        int n = 0;
        for (int k = 0; k < 4; k++) {
            int ci = active[k];
            Vec3 b = local[ci];
            double h = this.bodyToWorld(b, yaw, pitch0, roll0).y;
            double gg = ground[ci];
            if (!Double.isNaN(gg) && h - gg <= TILT_SUPPORT_DROP) {
                continue; // not falling / touching for this branch
            }
            double hp = this.bodyToWorld(b, yaw, pitch0 + 0.05f, roll0).y;
            double hr = this.bodyToWorld(b, yaw, pitch0, roll0 + 0.05f).y;
            sumJp += (hp - h) / 0.05;
            sumJr += (hr - h) / 0.05;
            n++;
        }
        if (n == 0) {
            return null;
        }
        double avgJp = sumJp / n;
        double avgJr = sumJr / n;
        double len = Math.hypot(avgJp, avgJr);
        if (len <= 1.0e-9) {
            return null;
        }
        double uP = -avgJp / len;
        double uR = -avgJr / len;
        // Singularity guard: the vertical part of the Jacobian goes to zero at a vertical pitch/roll;
        // floor the effective lever -> alpha capped at g/0.02 = 500 deg/s^2 (g=10).
        double coeffEff = Math.max(len, ROLL_PROBE_FALL_MIN_LEVER);
        double alphaDeg = ROLL_PROBE_FALL_G / coeffEff; // degrees/s^2
        return new double[]{uP * alphaDeg, uR * alphaDeg};
    }

    private void integrateProbeFall(float pitch0, float roll0, float yaw, Vec3[] local, int[] active,
                                    double[] ground) {
        double[] alpha = this.probeFallAcceleration(pitch0, roll0, yaw, local, active, ground);
        if (alpha == null) {
            return;
        }
        this.pitchRate += (float) (alpha[0] * DT);
        this.rollRate += (float) (alpha[1] * DT);
        this.visualPitch += this.pitchRate * (float) DT;
        this.visualRoll += this.rollRate * (float) DT;
    }

    // Vehicle-local (data frame) point -> world, for a body tilted by (pitch, roll). Same composition as
    // tiltVehicleLocal / the renderer (yaw * X(-pitch) * Z(-roll)), so the probes sit exactly where the
    // drawn hull is - which is what makes the detection face and the drawn body agree.
    private Vec3 bodyToWorld(Vec3 local, float yaw, float pitch, float roll) {
        Vec3 p = rotX(rotZ(local, -roll), -pitch);
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new Vec3(this.getX() + p.x * cos - p.z * sin, this.getY() + p.y,
                this.getZ() + p.x * sin + p.z * cos);
    }

    // --- Debug overlay accessors (F3+B, HaloOmniMotiveClient.onRenderLevelStage, 2026-12-29) ---
    // The rollover solver's OWN geometry, interpolated to the pose the model is drawn with, so the
    // overlay tracks the hull instead of ticking at 20 Hz: the 8 probe corners, the mass centre, the
    // detection face the CG's plumb line currently leaves through, and that face's corner ring.
    public Vec3[] debugRollCornersWorld(float partialTick) {
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        float pitch = this.getPitch(partialTick);
        float roll = this.getRoll(partialTick);
        double ox = Mth.lerp(partialTick, this.xOld, this.getX());
        double oy = Mth.lerp(partialTick, this.yOld, this.getY());
        double oz = Mth.lerp(partialTick, this.zOld, this.getZ());
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        Vec3[] local = this.rollCornersLocal();
        Vec3[] out = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            Vec3 p = rotX(rotZ(local[i], -roll), -pitch);
            out[i] = new Vec3(ox + p.x * cos - p.z * sin, oy + p.y, oz + p.x * sin + p.z * cos);
        }
        return out;
    }

    public Vec3 debugRollMassCenterWorld(float partialTick) {
        float yaw = Mth.rotLerp(partialTick, this.yRotO, this.getYRot());
        float pitch = this.getPitch(partialTick);
        float roll = this.getRoll(partialTick);
        double ox = Mth.lerp(partialTick, this.xOld, this.getX());
        double oy = Mth.lerp(partialTick, this.yOld, this.getY());
        double oz = Mth.lerp(partialTick, this.zOld, this.getZ());
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        Vec3 p = rotX(rotZ(this.rollMassCenter, -roll), -pitch);
        return new Vec3(ox + p.x * cos - p.z * sin, oy + p.y, oz + p.x * sin + p.z * cos);
    }

    public int debugRollFace() {
        return this.rollFace;
    }

    public static int[] debugRollFaceRing(int face) {
        return ROLL_FACES[Math.max(0, Math.min(ROLL_FACES.length - 1, face))];
    }

    // Outward unit normal of one face of the (world-space) prism.
    private static Vec3 rollFaceNormal(Vec3[] w, int face, Vec3 centre) {
        int[] ring = ROLL_FACES[face];
        Vec3 a = w[ring[0]];
        Vec3 b = w[ring[1]];
        Vec3 c = w[ring[2]];
        Vec3 n = b.subtract(a).cross(c.subtract(a));
        n = n.lengthSqr() < 1.0e-12 ? new Vec3(0.0, -1.0, 0.0) : n.normalize();
        Vec3 mid = a.add(b).add(c).add(w[ring[3]]).scale(0.25);
        return n.dot(mid.subtract(centre)) < 0.0 ? n.scale(-1.0) : n;
    }

    // Which face the world-vertical line through the centre of mass leaves the prism through. For a point
    // strictly inside a convex body this is just the smallest positive crossing of the six face planes, so
    // no quad containment test is needed - and it makes the mass centre actually matter (a centre nearer
    // one edge lowers the balance angle on that side).
    private int rollDetectionFace(Vec3[] w, Vec3 centre, float pitch, float roll) {
        Vec3 cg = this.bodyToWorld(this.rollMassCenter, this.getYRot(), pitch, roll);
        double best = Double.MAX_VALUE;
        int bestFace = FACE_BOTTOM;
        for (int f = 0; f < ROLL_FACES.length; f++) {
            Vec3 n = rollFaceNormal(w, f, centre);
            if (n.y >= -1.0e-6) {
                continue; // this face does not point down: the line cannot leave through it
            }
            double t = n.dot(cg.subtract(w[ROLL_FACES[f][0]])) / n.y;
            if (t >= 0.0 && t < best) {
                best = t;
                bestFace = f;
            }
        }
        return bestFace;
    }

    // Ground (block top) straight below a world point, or NaN when nothing is within reach. The ray starts
    // a little ABOVE the point as well as running far below it: a hull riding against a slope has corners
    // whose ground is above them, and a purely downward ray would report "nothing there" and tip the hull
    // INTO the hill.
    private double groundHeightUnder(Vec3 p) {
        Vec3 from = new Vec3(p.x, p.y + ROLL_RAY_UP, p.z);
        Vec3 to = new Vec3(p.x, p.y - TILT_RAY_RANGE, p.z);
        BlockHitResult hit = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().y : Double.NaN;
    }

    // Whether this copy owns the hull attitude (the server, or the driver's predicting client). Remote and
    // parked copies read the state off the synced tag instead of simulating it.
    private boolean hullAuthoritative() {
        return !this.level().isClientSide || this.isControlledByLocalInstance();
    }

    // Publish the rollover state (and attitude) in the existing synced tag - this class may not add
    // another SynchedEntityData accessor (see the warning at the accessor block).
    private static final String ROLL_MODE_KEY = "hull mode";
    private static final String ROLL_PITCH_KEY = "hull pitch";
    private static final String ROLL_ROLL_KEY = "hull roll";

    private void publishRollState() {
        if (this.level().isClientSide) {
            return;
        }
        CompoundTag tag = this.entityData.get(WEAPON_SELECTION).copy();
        tag.putInt(ROLL_MODE_KEY, this.rollMode);
        tag.putFloat(ROLL_PITCH_KEY, this.visualPitch);
        tag.putFloat(ROLL_ROLL_KEY, this.visualRoll);
        this.entityData.set(WEAPON_SELECTION, tag);
        this.publishedPitch = this.visualPitch;
        this.publishedRoll = this.visualRoll;
    }

    // Take the server-owned rollover state from the synced tag. Two things matter here:
    //
    //   1. The RIGHTING is a right-click, i.e. a server action the local side cannot predict. EVERY copy
    //      snapshots the pose it is in when it first sees the wire flip to ROLL_RIGHTING, and then runs the
    //      same 1.5 s winch locally. Without that snapshot a copy animates 0 -> 0 and the hull pops upright
    //      in a single tick while the server is still winding it up (the reported "instant righting").
    //   2. A copy that does not own the hull (not the server, not the driver's prediction) mirrors the
    //      wire's MODE, and only snaps its pose when the two have drifted apart - the local ground fit
    //      keeps it moving smoothly between tag updates.
    private void syncRollState() {
        CompoundTag tag = this.entityData.get(WEAPON_SELECTION);
        if (!tag.contains(ROLL_MODE_KEY)) {
            return;
        }
        int wire = tag.getInt(ROLL_MODE_KEY);
        // `!= RIGHTING` rather than `== OVER`: the winch can now also be started for a hull the STATE still
        // calls normal (right-click tests the live detection face - see hullFlipped), and a copy that is one
        // hysteresis behind must still snapshot its pose instead of animating 0 -> 0.
        if (wire == ROLL_RIGHTING && this.rollMode != ROLL_RIGHTING) {
            this.rollRightTicks = 0;
            this.rollMode = ROLL_RIGHTING;
            this.pitchRate = 0.0f; // the winch stops the hull before pulling; both sides start the same spring
            this.rollRate = 0.0f;
            this.lowContactLatchMask = -1;
            this.lowContactLatchReleaseTicks = 0;
            this.restPrevStepP = 0.0f;
            this.restPrevStepR = 0.0f;
            this.speed = 0.0; // the winch rights the hull where it lies (matches the server)
            return;
        }
        if (this.hullAuthoritative() || this.rollMode == ROLL_RIGHTING) {
            return; // the server / the driver's prediction owns the rest; a winch finishes on its own
        }
        this.rollMode = wire;
        if (wire == ROLL_NORMAL) {
            return;
        }
        float wp = tag.getFloat(ROLL_PITCH_KEY);
        float wr = tag.getFloat(ROLL_ROLL_KEY);
        if (Math.abs(wp - this.visualPitch) > ROLL_ADOPT_SNAP || Math.abs(wr - this.visualRoll) > ROLL_ADOPT_SNAP) {
            this.visualPitch = wp;
            this.visualRoll = wr;
            this.pitchRate = 0.0f;
            this.rollRate = 0.0f;
        }
    }

    // Whether a probe (by CORNER index) really has ground under it: a ray that found nothing, or only ground
    // well below the datum, is "no contact" - the same criterion `allProbesSupported` (liveProbes) uses.
    private boolean probeHasGround(int index, double[] ground) {
        double g = ground[index];
        return !Double.isNaN(g) && g >= this.getY() - ROLL_LAUNCH_DROP;
    }

    // Fit a plane through the ground under the FOUR WHEEL LOCATORS and store the downhill direction + angle
    // (fields rollSlope*). Deliberately NOT the detection face's ring: those probes change with the pose (a
    // hull lying on its side has its face partly vertical, where a ray often finds nothing, which silently
    // disabled the whole downhill pull). The four locators are the same four physical points whatever the
    // hull is doing, so the slope is always available. Needs at least 3 of them with ground under it.
    private void updateRollSlope(Vec3[] world, double[] ground) {
        this.rollSlopeValid = false;
        int live = 0;
        for (int i = 0; i < 4; i++) {
            if (this.probeHasGround(i, ground)) {
                live++;
            }
        }
        if (live < 3) {
            return;
        }
        Vec3 fl = world[0];
        Vec3 fr = world[1];
        Vec3 rr = world[2];
        Vec3 rl = world[3];
        double yfl = ground[0];
        double yfr = ground[1];
        double yrr = ground[2];
        double yrl = ground[3];
        if (Double.isNaN(yfl) || Double.isNaN(yfr) || Double.isNaN(yrr) || Double.isNaN(yrl)) {
            return;
        }
        double fx = (fl.x + fr.x) * 0.5 - (rl.x + rr.x) * 0.5;
        double fz = (fl.z + fr.z) * 0.5 - (rl.z + rr.z) * 0.5;
        double fy = (yfl + yfr) * 0.5 - (yrl + yrr) * 0.5;
        double rx = (fr.x + rr.x) * 0.5 - (fl.x + rl.x) * 0.5;
        double rz = (fr.z + rr.z) * 0.5 - (fl.z + rl.z) * 0.5;
        double ry = (yfr + yrr) * 0.5 - (yfl + yrl) * 0.5;
        double fLen = Math.hypot(fx, fz);
        double rLen = Math.hypot(rx, rz);
        if (fLen < 0.1 || rLen < 0.1) {
            return;
        }
        // Height change per horizontal block along each of the face's own directions, combined into a
        // world-space gradient; downhill is minus the gradient.
        double gx = (fy / fLen) * (fx / fLen) + (ry / rLen) * (rx / rLen);
        double gz = (fy / fLen) * (fz / fLen) + (ry / rLen) * (rz / rLen);
        double mag = Math.hypot(gx, gz);
        if (mag < 1.0e-4) {
            this.rollSlopeDeg = 0.0;   // flat: valid, and no pull
            this.rollSlopeValid = true;
            return;
        }
        this.rollSlopeDeg = Math.toDegrees(Math.atan(mag));
        this.rollDownhillX = -gx / mag;
        this.rollDownhillZ = -gz / mag;
        this.rollSlopeValid = true;
    }

    // Per-tick hull attitude. Same idea as the four-tyre terrain tilt it replaces (fit the hull to the
    // ground under the probes), but the probes are the four corners of the DETECTION FACE of the prism,
    // the fit is a real least squares over the two angles, the angle is unlimited, and the hull is pinned
    // to the corner it stands on so it rolls instead of spinning.
    // 2026-12-28 (latest): general torque-based rolling strength for the face on the ground.
    // Returns {pitchPos, pitchNeg, rollPos, rollNeg}, where + means increasing visualPitch/Roll rate.
    //   hCG   = vertical height of rollMassCenter above this face plane (ground is y~0)
    //   for each Euler rotation axis a (world): omega(+rate) = -a; n = up x a_horizontal.
    //   lever(+rate) = max_{support corners}(n.r) - n.cg   (that side is driven down => pivot edge)
    //   lever(-rate) = n.cg - min_{support corners}(n.r)
    //   strength = clamp(mu*hCG/lever, 0, 1), mu=ROLL_TUMBLE_TIP_MU(0.8) for face tipping.
    // The axis geometry uses the actual yaw/pitch/roll, so it is correct for hulls lying on any face:
    // e.g. on the right side (+x down), increasing pitch rotates about the horizontal yawed X axis and
    // tips over the front/rear edge (lever ~ halfLength), while roll tips toward roof or wheels.
    // If a rotation axis is (nearly) vertical, that DOF is a spin, not a tip -> strength 0.
    private double[] tumbleStrengths(int face) {
        double[] geo = this.tumblingLevers(face);
        if (geo == null) {
            return new double[]{0.0, 0.0, 0.0, 0.0}; // face not pointing down
        }
        double mu = ROLL_TUMBLE_TIP_MU;
        double hCG = geo[4];
        return new double[]{
                Mth.clamp(mu * hCG / Math.max(1.0e-3, geo[0]), 0.0, 1.0),
                Mth.clamp(mu * hCG / Math.max(1.0e-3, geo[1]), 0.0, 1.0),
                Mth.clamp(mu * hCG / Math.max(1.0e-3, geo[2]), 0.0, 1.0),
                Mth.clamp(mu * hCG / Math.max(1.0e-3, geo[3]), 0.0, 1.0)};
    }

    // Raw pivot-edge geometry for the current face, UNCLAMPED (tumbleStrengths clamps its ratio;
    // the BOX PIVOT GRAVITY TORQUE needs the raw lever): {leverPitch(+), leverPitch(-),
    // leverRoll(+), leverRoll(-), hCG}, or null when the face is not pointing down.
    private double[] tumblingLevers(int face) {
        float pitch = this.visualPitch;
        float roll = this.visualRoll;
        float yaw = this.getYRot();
        Vec3[] local = this.rollCornersLocal();
        Vec3[] w = new Vec3[8];
        Vec3 sum = Vec3.ZERO;
        for (int i = 0; i < 8; i++) {
            w[i] = this.bodyToWorld(local[i], yaw, pitch, roll);
            sum = sum.add(w[i]);
        }
        Vec3 centre = sum.scale(0.125);
        Vec3 nFace = rollFaceNormal(w, face, centre);
        if (nFace.y >= -1.0e-4) {
            return null;
        }
        Vec3 cg = this.bodyToWorld(this.rollMassCenter, yaw, pitch, roll);
        double hCG = Math.max(0.0, nFace.dot(cg.subtract(w[ROLL_FACES[face][0]])) / nFace.y);
        double py = Math.toRadians(yaw);
        double pp = Math.toRadians(pitch);
        double sy = Math.sin(py), cy = Math.cos(py), sp = Math.sin(pp), cp = Math.cos(pp);
        // pitch axis (world): d/d(+pitch) of Ry(yaw) Rx(-pitch) ... is rotation by -1 about Ry(yaw) e_x
        double axP = cy, azP = sy;
        // roll axis (world): Ry(yaw) Rx(-pitch) e_z = (-sy*cp, sp, cy*cp)
        double axR = -sy * cp, ayR = sp, azR = cy * cp;
        double[] levP = this.tippingLevers(w, face, cg, axP, 0.0, azP);
        double[] levR = this.tippingLevers(w, face, cg, axR, ayR, azR);
        return new double[]{
                levP == null ? 0.0 : levP[0], levP == null ? 0.0 : levP[1],
                levR == null ? 0.0 : levR[0], levR == null ? 0.0 : levR[1],
                hCG};
    }

    // For a rotation axis a about the body origin (omega = -rate*a), returns the gravity lever from
    // the CG to the pivot edge for +rate and -rate. Geometry is the projected support face polygon.
    // n = up x a_horizontal. For +rate, points with larger n.r move down -> pivot edge at max n.r.
    private double[] tippingLevers(Vec3[] w, int face, Vec3 cg, double ax, double ay, double az) {
        double hy = Math.hypot(ax, az);
        if (hy < 0.15) {
            return null; // vertical axis: spinning on the face, no tipping pivot
        }
        double ux = ax / hy, uz = az / hy;
        double nx = uz, nz = -ux; // up x a_horizontal
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int idx : ROLL_FACES[face]) {
            double d = nx * w[idx].x + nz * w[idx].z;
            min = Math.min(min, d);
            max = Math.max(max, d);
        }
        double cd = nx * cg.x + nz * cg.z;
        return new double[]{max - cd, cd - min};
    }

    // Direction of pure rolling for velocity v: omega = up x v / r (horizontal axis perpendicular to
    // travel). The state convention is R = Ry(yaw) Rx(-pitch) Rz(-roll), so +pitchRate rotates about
    // aP=Ry(yaw)e_x and +rollRate about aR=Ry(yaw)Rx(-pitch)e_z; omega(+rate) = -axis*rate.
    // Returns { -dot(omegaDirXZ, aP), -dot(omegaDirXZ, aR) } = desired rate signs.
    private double[] tumbleRateProjection(float pitch, float roll, float yaw) {
        double vRad = Math.toRadians(this.velocityYaw);
        double vx = -Math.sin(vRad);
        double vz = Math.cos(vRad);
        double ox = vz;  // up x v = (vz, 0, -vx)
        double oz = -vx;
        double py = Math.toRadians(yaw);
        double pp = Math.toRadians(pitch);
        double sy = Math.sin(py), cy = Math.cos(py);
        double cp = Math.cos(pp);
        double axP = cy, azP = sy;                       // Ry(yaw) e_x
        double axR = -sy * cp, azR = cy * cp;           // Rx(-pitch) e_z horizontal part
        double projPitch = -(ox * axP + oz * azP);
        double projRoll = -(ox * axR + oz * azR);
        return new double[]{projPitch, projRoll};
    }

    // How much of this hull's motion is in a rolling direction for the current face/sign (0 = sliding
    // or spinning on the face, 1 = friction torque is enough to tip it). Used for the extra rolling
    // resistance on the speed and for the spring/contact blend weight.
    private double tumbleRollingStrength() {
        double[] s = this.tumbleStrengths(this.rollFace);
        double[] proj = this.tumbleRateProjection(this.visualPitch, this.visualRoll, this.getYRot());
        double projPitch = proj[0];
        double projRoll = proj[1];
        double sPitch = projPitch > 0.0 ? s[0] : s[1];
        double sRoll = projRoll > 0.0 ? s[2] : s[3];
        return Math.min(1.0, Math.hypot(projPitch * sPitch, projRoll * sRoll));
    }

    private void updateVisualTilt() {
        this.prevVisualPitch = this.visualPitch;
        this.prevVisualRoll = this.visualRoll;
        this.prevSuspensionOffsetY = this.suspensionOffsetY;
        this.stepCameraRolledBlend();
        this.syncRollState();
        if (this.rollMode == ROLL_RIGHTING) {
            this.stepRighting();
            return;
        }
        if (this.hullMirrorTicks > 0) {
            // The driving client owns the pose (acceptDriverHullState just wrote it). Do NOT run the fit: it
            // would immediately drag the hull toward this side's own solution and the two copies would be
            // back to disagreeing - which is what made the vehicle change pose the moment the rider got out.
            // All that is left for this side is the hull's PLACEMENT on the terrain, and the state machine is
            // skipped too: the client reports the state along with the pose, so the two cannot fold apart.
            this.hullMirrorTicks--;
            Vec3[] mirrored = new Vec3[8];
            double[] mirroredGround = new double[8];
            this.hullCorners(this.visualPitch, this.visualRoll, mirrored, mirroredGround);
            this.restHullOnGround(mirrored, mirroredGround);
            return;
        }
        float pitch0 = this.visualPitch;
        float roll0 = this.visualRoll;
        float yaw = this.getYRot();
        Vec3[] local = this.rollCornersLocal();
        Vec3[] world = new Vec3[8];
        double[] ground = new double[8];
        int low = this.hullCorners(pitch0, roll0, world, ground);
        // Put the hull back ON the terrain FIRST, while it is still rolled over: last tick's attitude may
        // have swung its corners into the ground (rotating about the entity origin does that), and fitting
        // the next attitude against a buried datum would rotate it the wrong way.
        if (this.rollMode != ROLL_NORMAL) {
            this.restHullOnGround(world, ground);
        }
        // "Grounded" for a HULL is not onGround(): lying on its side the prism reaches below the entity
        // origin, so the entity (and the vanilla box) is lifted and vanilla reports no ground contact. A
        // corner resting on its terrain within a block counts as standing on it.
        boolean supported = false;
        for (int i = 0; i < 8; i++) {
            if (!Double.isNaN(ground[i]) && ground[i] >= world[i].y - 1.0) {
                supported = true;
                break;
            }
        }
        if (!this.onGround() && !supported) {
            // AIRBORNE: no ground spring. The angular velocity built up while the hull was following the
            // terrain / G lean is preserved (true angular inertia); there is no "rotate by takeoff angle"
            // kick any more. Landing will feed this same omega into the ground spring.
            if (!this.airborne) {
                this.airborne = true;
                this.landingSuspensionTicks = 0;
                this.suspensionOffsetY = 0.0;
                this.suspensionVelY = 0.0;
            }
            this.visualPitch += this.pitchRate * (float) DT;
            this.visualRoll += this.rollRate * (float) DT;
            return;
        }
        this.airborne = false;
        if (this.rollMode == ROLL_NORMAL) {
            if (this.landingSuspensionTicks > 0) {
                // vertical suspension oscillator (visual, semi-implicit with 4 substeps for stability)
                double k = LANDING_BOUNCE_OMEGA * LANDING_BOUNCE_OMEGA;
                double c = 2.0 * LANDING_BOUNCE_ZETA * LANDING_BOUNCE_OMEGA;
                double h = DT / 4.0;
                for (int sub = 0; sub < 4; sub++) {
                    double acc = -k * this.suspensionOffsetY - c * this.suspensionVelY;
                    this.suspensionVelY += acc * h;
                    this.suspensionOffsetY += this.suspensionVelY * h;
                }
                if (--this.landingSuspensionTicks <= 0) {
                    this.suspensionOffsetY = 0.0;
                    this.suspensionVelY = 0.0;
                }
            } else if (this.suspensionOffsetY != 0.0 || this.suspensionVelY != 0.0) {
                this.suspensionOffsetY = 0.0;
                this.suspensionVelY = 0.0;
            }
        } else {
            this.landingSuspensionTicks = 0;
            this.suspensionOffsetY = 0.0;
            this.suspensionVelY = 0.0;
        }
        Vec3 sum = Vec3.ZERO;
        for (Vec3 w : world) {
            sum = sum.add(w);
        }
        int face = this.rollDetectionFace(world, sum.scale(0.125), pitch0, roll0);
        if (this.hullAuthoritative()) {
            // Only the server (and the driver's prediction) decides the state; a remote copy mirrors the
            // wire instead (see syncRollState), so its fit cannot fight the server's state.
            this.updateRollMode(face);
        }
        int[] active = ROLL_FACES[face];

        // Probe the four active corners and work out where each of them should sit. `base` is the vehicle's
        // own datum (the entity origin, i.e. the ground the hull was placed on), NOT the corner's current
        // height - measuring "how far below" from the corner itself would make every lifted hull a fixed
        // point of its own fit and freeze it mid-tilt.
        //   - nothing under it      -> it hangs, pulling that side of the hull down (tips it over)
        //   - ground well below it   -> it dips toward that ground (a slope, a ledge)
        //   - ground at/just below   -> it rests on it (never pulled into a dip the hull is spanning)
        //   - ground above it        -> it is lifted onto it ONLY while the VANILLA collision box is on the
        //                               ground (onGround). If the box is airborne a probe ray can still see
        //                               ground within one block; that must not lift the hull (raise gate
        //                               below), it may only follow ground DOWN (see 2026-12-27 user rule).
        //
        // "Ground above it" only makes sense up to what the TYRES could ride up (`maxUpStep`). The probe ray
        // starts ROLL_RAY_UP (2.5) above the probe, so anything the hull is driving UNDER - a low ceiling, an
        // overhang, a tree canopy - is hit on its TOP face and comes back as ground several blocks above the
        // datum. Fitting to that lifted the whole hull onto the ceiling (the reported "车头顶有方块 → 车壳像
        // 是躺着/立起来" and the weird handling that came with it). Anything above the climbable band is not
        // ground the hull can be standing on, so it is ignored and the probe simply rests at the datum.
        double base = this.getY();
        double highestGround = base + Math.max(0.0, this.maxUpStep()) + 0.1;
        boolean allowProbeRaise = this.onGround(); // vanilla collision box touches the ground this tick
        double[] want = new double[4];
        double[] raw = new double[4];
        int liveProbes = 0;
        boolean anyRaiseTarget = false; // any probe wants to lift the hull this tick (instant-raise snap)
        for (int k = 0; k < 4; k++) {
            Vec3 w = world[active[k]];
            double g = ground[active[k]];
            if (Double.isNaN(g)) {
                // 2026-12-29 (user: "现在我有g-fall了还需要 NaN 拟合需求 −24 格吗，不需要就删了"):
                // in NORMAL driving, a probe with nothing under it (an ice hole open to the water)
                // no longer demands a 24-block dive in the FIT - that poisoned target was exactly
                // what the instant-raise branch could apply in ONE tick (the "sudden weird
                // rotation"). The probe now FREEZES at its current height in the fit - the same
                // zero-residual rule as the three-point hold - so the fitted target stays sane and
                // the unsupported corner dives physically through g-fall alone. ROLL_OVER KEEPS the
                // deep demand: a wreck's fit-spring uses it to tip over cliff edges, a tuned
                // behaviour (see the cliff rounds); the instant branch is NORMAL-only anyway.
                want[k] = this.rollMode == ROLL_NORMAL ? w.y : w.y - ROLL_DEEP_DROP;
                raw[k] = base - TILT_RAY_RANGE;
                continue;
            }
            if (g > highestGround) {
                g = base; // a ceiling / overhang, not ground: rest on the datum instead of climbing onto it
            }
            double wantK = g < base - TILT_SUPPORT_DROP ? g : Math.max(g, base);
            // NO ACTIVE DOWNWARD PULL (2026-12-27 user): terrain-adaptation probes only LIFT. A lower
            // ground (well below, or a shallow dip) must not set a target below the corner's current
            // height - that was the terrain spring sucking the probe/car nose downward when the front
            // wheels left a cliff while their rays still saw lower ground. Clamp every non-NaN target
            // up to CURRENT corner height; with onGround false the raise gate below then pins it to
            // exactly w.y. Missing/NaN probes are NOT clamped here: they still fall under g=10 via
            // integrateProbeFall.
            wantK = Math.max(wantK, w.y);
            if (!allowProbeRaise) {
                // RAISE GATE (2026-12-27 user): terrain-adaptation probe targets may lift a corner only
                // when the vanilla collision box is on the ground. While the box is airborne (onGround
                // false), clamp every non-NaN target to the corner's CURRENT height: the fit cannot
                // raise the hull onto a ledge (nor pull it down, see above). G lean (added to
                // targetPitch/Roll after the fit), missing-probe g=ROLL_PROBE_FALL_G, threePointHold and
                // the low-contact latch are separate and unchanged.
                wantK = Math.min(wantK, w.y);
            } else if (wantK > w.y + 1.0e-3) {
                // Terrain adaptation raising (uphill/kerb) must stay on the fast terrain spring. Do NOT
                // let a different hanging probe's slow g-fall branch pre-empt it (2026-12-28 user bug:
                // terrain raise had become as slow as g=0.7 because g-fall took over whenever ANY probe
                // had a gap). g-fall is used only when no probe is asking to raise.
                anyRaiseTarget = true;
            }
            want[k] = wantK;
            raw[k] = g;
            if (g >= base - ROLL_LAUNCH_DROP) {
                liveProbes++;
            }
        }
        // THREE-POINT SUPPORT (2026-12-23): when at least three probes are TOUCHING the ground (corner within
        // ROLL_CONTACT_GAP of its ground surface), the remaining probe - hanging over a drop, or hovering over
        // lower ground - must not be pulled down any more; it is held where it is until the situation changes.
        // Checked against the raw ground height: a probe whose ray found no ground is never touching.
        int touching = 0;
        int contactMask = 0;
        boolean anyFallingProbe = false;
        for (int k = 0; k < 4; k++) {
            int ci = active[k];
            double g = ground[ci];
            if (!Double.isNaN(g) && world[ci].y - g <= ROLL_CONTACT_GAP) {
                touching++;
                contactMask |= 1 << k;
            } else if (Double.isNaN(g) || world[ci].y - g > TILT_SUPPORT_DROP) {
                // 2026-12-28 user: low ground also free-falls under g=10, not only NaN. Use the real
                // drop threshold TILT_SUPPORT_DROP=0.45 (NOT ROLL_CONTACT_GAP=0.06): ordinary driving
                // gaps of a few cm must not trigger g-fall / pre-empt the terrain spring.
                anyFallingProbe = true;
            }
        }
        boolean threePointHold = touching >= 3;
        if (threePointHold) {
            for (int k = 0; k < 4; k++) {
                int ci = active[k];
                double g = ground[ci];
                boolean contact = !Double.isNaN(g) && world[ci].y - g <= ROLL_CONTACT_GAP;
                if (!contact) {
                    want[k] = world[ci].y; // freeze the hanging probe at its current height: zero residual
                }
            }
        }
        // Remembered for the upright hang-follow rate: all four probes had a surface under them, i.e. the hull
        // is riding over something (a ramp, a crest, a kerb) rather than dropping off an EDGE.
        this.allProbesSupported = liveProbes == 4;
        // RAW slope for the PHYSICS (grade resistance). The probe ring is front-left, front-right,
        // rear-right, rear-left, so the front/rear/left/right pairs are 01 / 23 / 03 / 12.
        if (face == FACE_BOTTOM) {
            this.terrainPitch = Math.toDegrees(Math.atan2((raw[0] + raw[1]) * 0.5 - (raw[2] + raw[3]) * 0.5, this.wheelbase));
            this.terrainRoll = Math.toDegrees(Math.atan2((raw[0] + raw[3]) * 0.5 - (raw[1] + raw[2]) * 0.5, this.track));
            this.terrainPitchValid = true;
        }
        // THE SURFACE THE CURRENT DETECTION FACE RESTS ON (2026-11-24). `terrainPitch/Roll` above only exist
        // for the BASE face, i.e. while the hull is upright - a rolled-over hull had no slope information at
        // all, which is why a wreck on a hillside froze instead of rolling to the bottom. This fits a plane
        // through the probes that ACTUALLY have ground under them (whatever face is down) and stores the
        // downhill direction in world space plus the angle.
        this.updateRollSlope(world, ground);
        // HANGING SIDE (2026-11-24): two probes of one side with no ground under them means that side is
        // over an edge, and it should be pressed DOWN - the fit on its own only reaches a least-squares
        // balance there and the hull sits "held up" instead of tipping over. `hangPitch/hangRoll` are extra
        // degrees on top of the fit's own step, in the same direction the fit wants (never a position snap).
        boolean frontHang = !this.probeHasGround(active[0], ground) && !this.probeHasGround(active[1], ground);
        boolean rearHang = !this.probeHasGround(active[2], ground) && !this.probeHasGround(active[3], ground);
        boolean leftHang = !this.probeHasGround(active[3], ground) && !this.probeHasGround(active[0], ground);
        boolean rightHang = !this.probeHasGround(active[1], ground) && !this.probeHasGround(active[2], ground);
        // Only while the hull is not being winched back: that path owns the attitude for its 1.5 s. And not
        // while three-point support holds the hull: there the hanging probe is deliberately NOT pressed down
        // (it is resting on three corners; pushing the fourth down is exactly what made it rock).
        boolean hangRelevant = this.rollMode != ROLL_RIGHTING && !threePointHold;
        boolean hangFront = hangRelevant && frontHang != rearHang;
        boolean hangLeft = hangRelevant && leftHang != rightHang;
        float targetPitch = pitch0;
        float targetRoll = roll0;
        double cost = this.fitCost(local, active, want, yaw, targetPitch, targetRoll);
        for (int it = 0; it < 8; it++) {
            double jpp = 0.0;
            double jpr = 0.0;
            double jrr = 0.0;
            double ep = 0.0;
            double er = 0.0;
            for (int k = 0; k < 4; k++) {
                Vec3 b = local[active[k]];
                double h = this.bodyToWorld(b, yaw, targetPitch, targetRoll).y;
                double hp = this.bodyToWorld(b, yaw, targetPitch + 0.05f, targetRoll).y;
                double hr = this.bodyToWorld(b, yaw, targetPitch, targetRoll + 0.05f).y;
                double jp = (hp - h) / 0.05;
                double jr = (hr - h) / 0.05;
                double err = want[k] - h;
                jpp += jp * jp;
                jpr += jp * jr;
                jrr += jr * jr;
                ep += jp * err;
                er += jr * err;
            }
            double det = jpp * jrr - jpr * jpr;
            if (Math.abs(det) < 1.0e-9) {
                break;
            }
            double stepP = Mth.clamp((jrr * ep - jpr * er) / det, -60.0, 60.0);
            double stepR = Mth.clamp((jpp * er - jpr * ep) / det, -60.0, 60.0);
            // Line search: the fit is a rotation, so a plain Gauss-Newton step can overshoot a steep slope
            // badly enough to oscillate and leave the hull stuck mid-tilt. Half the step until it improves
            // (a real box tipped onto its side needs no such luck - it just keeps going over).
            boolean improved = false;
            for (int ls = 0; ls < 7; ls++) {
                double c = this.fitCost(local, active, want, yaw,
                        (float) (targetPitch + stepP), (float) (targetRoll + stepR));
                if (c < cost - 1.0e-9) {
                    targetPitch += (float) stepP;
                    targetRoll += (float) stepR;
                    cost = c;
                    improved = true;
                    break;
                }
                stepP *= 0.5;
                stepR *= 0.5;
            }
            if (!improved) {
                break;
            }
        }
        // `roll.angle per g`: a VISUAL lean on top of the ground fit, and only while the hull is upright
        // (a rolled-over hull has no driver input left to lean with).
        if (this.rollMode == ROLL_NORMAL) {
            double latG = this.isControlledByLocalInstance() ? this.signedLatG : this.entityData.get(LAT_G);
            double lonG = this.isControlledByLocalInstance() ? this.longG : this.entityData.get(LONG_G);
            double gDegPerG = this.tiltDegPerG();
            targetPitch += (float) (gDegPerG * lonG);
            targetRoll += (float) (gDegPerG * latG * (this.motorcycleCenterOfGravity ? -1.0 : 1.0));
        }
        // GROUND ATTITUDE SPRING (2026-12-27): the fit + G lean above is the EQUILIBRIUM angle, not a direct
        // pose command. The hull has angular inertia; a critically damped spring pulls toward it. The
        // old first-order `stepP/stepR` is computed only as the "wanted step" the low-contact latch
        // detector watches; the ACTUAL motion is integrated with the angular velocity below.
        float maxStep = this.rollMode == ROLL_NORMAL && !this.allProbesSupported ? ROLL_HANG_STEP : ROLL_MAX_STEP;
        float stepP = (float) Mth.clamp((targetPitch - pitch0) * TILT_RATE * DT, -(double) maxStep, maxStep);
        float stepR = (float) Mth.clamp((targetRoll - roll0) * TILT_RATE * DT, -(double) maxStep, maxStep);

        // FRICTION TUMBLE (2026-12-28 unified): a wreck's rolling drive exists at EVERY speed (0 at rest,
        // continuously rising). It is blended with the fit spring by speed below - no threshold branch.
        // Strength now comes from the contact-face torque model (tumbleStrengths(face)): friction moment
        // mu*N*hCG versus gravity restoring moment mg*lever; depends on which face is down and the CG.
        // The direction is now physical for ANY face: pure rolling omega = up x v, projected onto the
        // body's local X/Z axes (a spin about the current face normal has no X/Z projection -> slides).
        double rateP = 0.0;
        double rateR = 0.0;
        if (this.rollMode == ROLL_OVER) {
            double[] torqueStrength = this.tumbleStrengths(face);
            double[] proj = this.tumbleRateProjection(pitch0, roll0, yaw);
            double projPitch = proj[0];
            double projRoll = proj[1];
            double strengthPitch = projPitch > 0.0 ? torqueStrength[0] : torqueStrength[1];
            double strengthRoll = projRoll > 0.0 ? torqueStrength[2] : torqueStrength[3];
            if (this.speed > 0.0) {
                double halfX = 0.0;
                double halfZ = 0.0;
                for (int i = 0; i < 4; i++) {
                    Vec3 c = local[i];
                    halfX = Math.max(halfX, Math.abs(c.x));
                    halfZ = Math.max(halfZ, Math.abs(c.z));
                }
                double vRad = Math.toRadians(this.velocityYaw);
                double yawRad = Math.toRadians(yaw);
                double vX = -Math.sin(vRad);
                double vZ = Math.cos(vRad);
                double along = vX * -Math.sin(yawRad) + vZ * Math.cos(yawRad);
                double side = vX * Math.cos(yawRad) + vZ * Math.sin(yawRad);
                double radius = Math.hypot(Math.abs(along) * halfZ + Math.abs(side) * halfX,
                        Math.max(0.1, this.rollMassCenter.y));
                double rate = Math.min(ROLL_TUMBLE_MAX_RATE,
                        Math.toDegrees(this.speed / Math.max(0.2, radius)) * ROLL_TUMBLE_GAIN);
                rateP = rate * projPitch * strengthPitch;
                rateR = rate * projRoll * strengthRoll;
            }
        }
        double tumbleRateP = rateP;
        double tumbleRateR = rateR;
        // HANGING SIDE: the old step accumulator is kept for the latch detector; the dynamic term is an
        // angular acceleration (delta-degrees / DT^2), so the first tick gives the old 3.5 deg nudge and
        // the inertia/damper then turns it into real angular momentum instead of a per-tick teleport.
        double extraAlphaP = 0.0;
        double extraAlphaR = 0.0;
        if (hangFront) {
            float dir = Math.abs(targetPitch - pitch0) > 0.5f
                    ? Math.signum(targetPitch - pitch0) : (frontHang ? -1.0f : 1.0f);
            stepP += dir * ROLL_HANG_PUSH_DEG;
            // 2026-12-27 feedback: the old "+3.5 deg/tick" hang push became a huge 1400 deg/s^2 extra
            // acceleration after the inertia rewrite and made a missing probe drop far too fast. The fit
            // target (ROLL_DEEP_DROP) + the 120 deg/s cap already tip the hull; keep stepP only for the
            // low-contact latch detector, and leave the dynamic extra acceleration at zero.
        }
        if (hangLeft) {
            float dir = Math.abs(targetRoll - roll0) > 0.5f
                    ? Math.signum(targetRoll - roll0) : (leftHang ? -1.0f : 1.0f);
            stepR += dir * ROLL_HANG_PUSH_DEG;
        }
        // LOW-CONTACT REST LATCH: see the constant block. It still watches the old target-step reversal;
        // when it latches, the inertial state is frozen (omega = 0), which is stronger than zeroing a
        // direct step. pin/rest below keeps the latched pose on the terrain.
        double throttleSpeedFactor = Mth.clamp(1.0 - this.speed / ROLL_THROTTLE_RIGHT_SPEED, 0.0, 1.0);
        double throttleSpringScale = ROLL_THROTTLE_RIGHT_STRENGTH * throttleSpeedFactor;
        boolean throttleRight = throttleSpringScale > 0.0
                && this.rollMode == ROLL_OVER && this.hullAuthoritative()
                && isSideRollFace(this.rollFace) && !this.airborne
                && this.isEngineRunning() && this.throttleLevel > 0.0f;
        boolean restLatched = false;
        if (this.rollMode == ROLL_OVER && !this.airborne && this.speed < ROLL_TUMBLE_MIN_SPEED
                && touching <= ROLL_LOW_CONTACT_LIMIT && !throttleRight) {
            if (this.lowContactLatchMask >= 0) {
                if (face == this.lowContactLatchFace && contactMask == this.lowContactLatchMask) {
                    this.lowContactLatchReleaseTicks = 0;
                } else {
                    this.lowContactLatchReleaseTicks++;
                }
                if (this.lowContactLatchReleaseTicks >= ROLL_LOW_CONTACT_RELEASE_TICKS) {
                    this.lowContactLatchMask = -1; // the support really changed: let the fit move again
                    this.lowContactLatchReleaseTicks = 0;
                } else {
                    stepP = 0.0f;
                    stepR = 0.0f;
                    restLatched = true;
                }
            } else if ((Math.abs(stepP) > ROLL_REST_REVERSE_STEP
                    && Math.abs(this.restPrevStepP) > ROLL_REST_REVERSE_STEP
                    && stepP * this.restPrevStepP < 0.0f)
                    || (Math.abs(stepR) > ROLL_REST_REVERSE_STEP
                    && Math.abs(this.restPrevStepR) > ROLL_REST_REVERSE_STEP
                    && stepR * this.restPrevStepR < 0.0f)) {
                this.lowContactLatchMask = contactMask;
                this.lowContactLatchFace = face;
                this.lowContactLatchReleaseTicks = 0;
                stepP = 0.0f;
                stepR = 0.0f;
                restLatched = true;
            }
            this.restPrevStepP = restLatched ? 0.0f : stepP;
            this.restPrevStepR = restLatched ? 0.0f : stepR;
        } else {
            this.lowContactLatchMask = -1;
            this.lowContactLatchReleaseTicks = 0;
            this.restPrevStepP = 0.0f;
            this.restPrevStepR = 0.0f;
        }
        // REST-PARKED ATTITUDE (2026-12-28 jitter fix): a car that is switched off, speed<1 and
        // handbrake-applied must NOT keep running the probe g-fall. On a steep snow slope the
        // falling-probe gravity pumped the attitude, the raise spring pulled it back and the cycle
        // repeated for ~11 seconds after the driver got out (server hull log 09:05:19-30). While
        // parked, leave the fit targets (which are up-only/zero) to the normally damped wn8 spring.
        Player tiltDriver = this.getControllingPassenger() instanceof Player p ? p : null;
        boolean restingParked = this.rollMode == ROLL_NORMAL
                && this.speed < ROLL_TUMBLE_MIN_SPEED
                && (this.handbrakeApplied(tiltDriver) || !this.isEngineRunning());
        // Integrate the attitude state. Priority: low-contact freeze, throttle righting target (external
        // command to upright), friction tumble rate constraint, otherwise the ground+G equilibrium spring.
        // THROTTLE RIGHTING (2026-12-27): a driver command with the engine running while lying on one of
        // the four SIDE faces. It now commands the same angular spring to 0 (an angular force), instead
        // of teleporting the angle by a capped step; right-click winch uses the same spring below.
        if (restLatched) {
            this.pitchRate = 0.0f;
            this.rollRate = 0.0f;
        } else if (throttleRight) {
            this.integrateAttitudeSpring(0.0f, 0.0f, 0.0, 0.0, throttleSpringScale);
        } else if (this.rollMode == ROLL_OVER) {
            // FACE-SLAP ENERGY LOSS (2026-12-29 user: "滚起来像个球，而不是一个长方体"): the moment the
            // detection face flips is the moment the hull LANDS its next face - a real box pays a
            // chunk of angular + translational momentum to that slap. Gated to genuine rotation
            // (slow settling / winch face changes pay nothing) and to grounded hulls.
            if (this.rollFace != this.lastSlapFace) {
                if (!this.airborne && (Math.abs(this.pitchRate) + Math.abs(this.rollRate) > ROLL_FACE_SLAP_MIN_RATE
                        || this.speed >= ROLL_TUMBLE_MIN_SPEED)) {
                    this.pitchRate *= (float) ROLL_FACE_SLAP_KEEP;
                    this.rollRate *= (float) ROLL_FACE_SLAP_KEEP;
                    this.speed *= ROLL_FACE_SLAP_SPEED_KEEP;
                }
                this.lastSlapFace = this.rollFace;
            }
            // UNIFIED ROLLED ATTITUDE (2026-12-28). Same continuum at every speed:
            //   speed>=1: spring/fall weight 0, contact servo rate = old 20/s -> old pure rolling drive.
            //   speed=0 : full probe physics (g-fall when falling, else wn8 critical fit spring) + 5/s
            //             viscous damping toward omega=0 -> probes keep raising/falling, but the old
            //             roly-poly bounce is damped away.
            //   between : fade continuously with mix = speed / ROLL_TUMBLE_MIN_SPEED.
            double mix = Mth.clamp(this.speed / ROLL_TUMBLE_MIN_SPEED, 0.0, 1.0);
            // FACE-ALIGNED SLIDE (2026-12-28): blend by the ACTUAL rolling strength of
            // this motion direction. Long edge (strength .114) while moving keeps spring weight ~.89:
            // the fit spring lays the detected face flat on the ground and it slides that way, instead of
            // freezing at whatever angle the tumble stopped at. A short-edge roll (strength 1) mixes
            // fully to the rolling servo. The fit target/face switch is CG-driven, so the force needed to
            // tip over a face varies with angle and rollMassCenter.
            double driveStrength = this.tumbleRollingStrength();
            double contactMix = mix * driveStrength;
            double springWeight = 1.0 - contactMix;
            double wn = ATTITUDE_SPRING_OMEGA;
            double alphaP;
            double alphaR;
            boolean falling = anyFallingProbe && !threePointHold && !anyRaiseTarget;
            double[] fallAlpha = falling
                    ? this.probeFallAcceleration(pitch0, roll0, yaw, local, active, ground) : null;
            if (fallAlpha != null) {
                // Keep the probes' normal falling physics in rollover too (user: do not block it).
                // It fades out continuously as speed rises (springWeight = 1-mix); at speed0 full g=10 fall.
                alphaP = fallAlpha[0] * springWeight;
                alphaR = fallAlpha[1] * springWeight;
            } else {
                alphaP = springWeight * (wn * wn * (targetPitch - this.visualPitch)
                        - 2.0 * ATTITUDE_DAMPING_RATIO * wn * this.pitchRate);
                alphaR = springWeight * (wn * wn * (targetRoll - this.visualRoll)
                        - 2.0 * ATTITUDE_DAMPING_RATIO * wn * this.rollRate);
            }
            // BOX PIVOT GRAVITY TORQUE (2026-12-29): while a face holds, the hull pivots about its
            // leading edge and gravity's moment about that edge is RESTORING while the CG is inside
            // the support: m g lever with lever = the CG's horizontal distance to the pivot edge.
            // Point-mass inertia about the pivot, I = m d^2 with d = hypot(hCG, lever): the roll
            // sags toward each apex (the lever shrinks to 0 as the plumb line approaches the edge),
            // which is the "tip, hesitate, drop" a ball never has. Applied against the CURRENT
            // rotation direction; skipped at rest (rate 0) where the fit spring already settles.
            // 2026-12-29 (user: "驾驶一段时间之后会出现闪烁情况，下车后车子会翻过来"): the torque
            // must NOT fight the driver's throttle righting. At ~280 deg/s^2 it dwarfs the
            // righting spring (wn_eff ~0.37 rad/s -> ~10 deg/s^2), so a flipped driver holding W
            // could no longer push the hull past the balance edge: the wreck rocked +/-25 deg
            // around upside-down forever (the visible "flicker") and stayed flipped on dismount.
            // The righting is a driver command and owns the attitude; the box torque only shapes
            // passive tumbles and the rest settle.
            if (ROLL_PIVOT_TORQUE > 0.0 && !this.airborne && !throttleRight) {
                double[] lev = this.tumblingLevers(face);
                if (lev != null) {
                    double hCG = lev[4];
                    double sP = this.pitchRate > 0.0f ? 1.0 : (this.pitchRate < 0.0f ? -1.0 : 0.0);
                    if (sP != 0.0) {
                        double leverP = sP > 0.0 ? lev[0] : lev[1];
                        double dP = Math.max(ROLL_PIVOT_TORQUE_MIN_ARM, Math.hypot(hCG, leverP));
                        alphaP -= sP * GRAVITY * leverP / (dP * dP) * (180.0 / Math.PI) * ROLL_PIVOT_TORQUE;
                    }
                    double sR = this.rollRate > 0.0f ? 1.0 : (this.rollRate < 0.0f ? -1.0 : 0.0);
                    if (sR != 0.0) {
                        double leverR = sR > 0.0 ? lev[2] : lev[3];
                        double dR = Math.max(ROLL_PIVOT_TORQUE_MIN_ARM, Math.hypot(hCG, leverR));
                        alphaR -= sR * GRAVITY * leverR / (dR * dR) * (180.0 / Math.PI) * ROLL_PIVOT_TORQUE;
                    }
                }
            }
            alphaP += extraAlphaP;
            alphaR += extraAlphaR;
            this.pitchRate = this.clampAttitudeRate((float) (this.pitchRate + alphaP * DT));
            this.rollRate = this.clampAttitudeRate((float) (this.rollRate + alphaR * DT));
            double grip = ROLL_TUMBLE_REST_DAMPING
                    + (ROLL_TUMBLE_RATE_GRIP - ROLL_TUMBLE_REST_DAMPING) * contactMix;
            double blend = 1.0 - Math.exp(-grip * DT);
            this.pitchRate = this.clampAttitudeRate((float) (this.pitchRate
                    + (tumbleRateP - this.pitchRate) * blend));
            this.rollRate = this.clampAttitudeRate((float) (this.rollRate
                    + (tumbleRateR - this.rollRate) * blend));
            this.visualPitch = pitch0 + this.pitchRate * (float) DT;
            this.visualRoll = roll0 + this.rollRate * (float) DT;
        } else if (anyRaiseTarget && this.landingSuspensionTicks <= 0) {
            // INSTANT TERRAIN RAISE (2026-12-28 user: "上抬应该几乎瞬间发生…穿模明显"). While the
            // vanilla box is on the ground and any probe asks to lift its corner, apply the fitted
            // terrain target immediately for this tick instead of waiting for the wn12 spring; zero the
            // angular velocity during the snap so it does not overshoot next tick. Lowering/return and
            // every non-raising case still use the critically damped spring below (asymmetric as asked).
            this.visualPitch = targetPitch;
            this.visualRoll = targetRoll;
            this.pitchRate = 0.0f;
            this.rollRate = 0.0f;
        } else if (anyFallingProbe && !threePointHold && !anyRaiseTarget && !restingParked) {
            // user: probes without contact (no block OR low ground more than TILT_SUPPORT_DROP below)
            // fall with UNIFORM acceleration ROLL_PROBE_FALL_G, not a spring pull. See integrateProbeFall.
            // Three-point support still holds the fourth probe; low-contact latch wins above;
            // throttle/tumble priority is unchanged. A switched-off parked car is excluded (restingParked)
            // so the probe fall cannot pump the hull attitude at rest.
            this.integrateProbeFall(pitch0, roll0, yaw, local, active, ground);
        } else {
            // All raising is handled by the instant snap branch above; this (no-raise) path stays at the
            // base wn8 critical spring, including lowering / G-lean release / ordinary settling.
            this.integrateAttitudeSpring(targetPitch, targetRoll, extraAlphaP, extraAlphaR);
        }
        if (this.rollMode != ROLL_NORMAL) {
            // Keep the contact patch where it was, then sit the hull on the ground for the attitude it has
            // JUST been given. The lift at the top of this method was measured at the PREVIOUS attitude, so
            // without this second pass the hull digs further into the terrain on every tick of a tumble
            // (6 degrees x 1.3 block radius = ~0.14 blocks per tick) and then pops back out - a hard,
            // regular shudder for the whole roll.
            this.pinHullCorner(local, world, world[low].y, yaw);
            Vec3[] stepped = new Vec3[8];
            double[] steppedGround = new double[8];
            this.hullCorners(this.visualPitch, this.visualRoll, stepped, steppedGround);
            this.restHullOnGround(stepped, steppedGround);
        } else {
            this.normaliseAttitude();
        }
    }

    // A hull that rolled a full revolution and landed back on its wheels carries ~360 degrees of roll in its
    // state. Everything geometric is periodic in that angle (the model, the seats, the OBBs), but the CAMERA
    // tilt is not: it scales the angle by 0.5 (first person) / 0.25 (third person), so 360 became 180 degrees
    // of view roll - the "upside-down view after a full roll". The wheel-lift residual (visual - terrain) has
    // the same problem. So once the hull is upright again, fold the angle back into (-180, 180].
    //
    // `prev` is folded too, and with the same modulus: the two always differ by one tick's step, so folding
    // both keeps the render interpolation short instead of letting it sweep a whole revolution in one frame.
    private void normaliseAttitude() {
        if (Math.abs(this.visualPitch) > 180.0f || Math.abs(this.visualRoll) > 180.0f) {
            this.visualPitch = Mth.wrapDegrees(this.visualPitch);
            this.visualRoll = Mth.wrapDegrees(this.visualRoll);
            this.prevVisualPitch = Mth.wrapDegrees(this.prevVisualPitch);
            this.prevVisualRoll = Mth.wrapDegrees(this.prevVisualRoll);
        }
        // SECOND problem, and the one wrapping alone can never fix: (pitch 180, roll 180) is X(180)Z(180),
        // which is a 180 degree rotation about the VERTICAL axis. The bottom face is still down, so the
        // detection face says "recovered" and the state goes NORMAL - but the whole hull now faces BACKWARDS
        // and the camera tilt is 180, so the view looks behind itself ("前后颠倒"). That pose is not an
        // alternative spelling of (0,0), it is a real orientation, so the angles have to be folded by 180 into
        // the forward-facing representative. The hull's TILT survives the fold (its up vector is unchanged);
        // only the facing is corrected. Only while upright - with the hull on its side or roof the same angles
        // mean something else entirely (they are an upside-down or side-lying pose, mode != NORMAL).
        if (Math.abs(this.visualPitch) > 90.0f && Math.abs(this.visualRoll) > 90.0f) {
            float shiftPitch = this.visualPitch > 0.0f ? -180.0f : 180.0f;
            float shiftRoll = this.visualRoll > 0.0f ? -180.0f : 180.0f;
            this.visualPitch += shiftPitch;
            this.visualRoll += shiftRoll;
            // `prev` shifts by the same amount so the one-frame correction reads as a 180 turn, not as a
            this.prevVisualPitch += shiftPitch;
            this.prevVisualRoll += shiftRoll;
            // ... and turn the hull's HEADING with it. The fold above leaves the model's on-screen orientation
            // EXACTLY as it was (Y(180 - yaw) . X(p-180)Z(r-180) == Y(-yaw), the same as the unfolded pose), so
            // without this the nose stayed pointing backwards relative to the vehicle's own yaw and snapped round
            // a moment later - "the nose gets turned to the opposite direction" on landing. Rotating the heading
            // (and the momentum with it) makes the yaw agree with what the hull already shows, with no visible
            // change at all.
            this.turnHullAround();
        }
    }

    // Turn the hull's heading and its momentum by 180 degrees WITHOUT changing anything on screen. The momentum
    // vector is preserved: `velocityYaw` flips and `speed` reverses (a positive speed means "along velocityYaw"),
    // so the vehicle keeps travelling the same way while its nose now agrees with its yaw.
    private void turnHullAround() {
        this.setYRot(Mth.wrapDegrees(this.getYRot() + 180.0f));
        this.yRotO = Mth.wrapDegrees(this.yRotO + 180.0f);
        this.velocityYaw = Mth.wrapDegrees(this.velocityYaw + 180.0f);
        this.speed = -this.speed;
        if (!Double.isNaN(this.followYaw)) {
            this.followYaw = Mth.wrapDegrees((float) this.followYaw + 180.0f);
        }
    }

    // The eight corners in world space at the given attitude, WITHOUT ground sampling (used by hullFlipped's
    // live detection, which only needs the prism's orientation).
    // The eight corners in world space at the given attitude, WITHOUT ground sampling (used by the takeoff
    // metric, which only needs the prism's orientation).
    private void hullCornersAt(float pitch, float roll, Vec3[] world) {
        float yaw = this.getYRot();
        Vec3[] local = this.rollCornersLocal();
        for (int i = 0; i < 8; i++) {
            world[i] = this.bodyToWorld(local[i], yaw, pitch, roll);
        }
    }

    // Sum of squared height errors of the four active corners against their wanted heights - the cost the
    // fit above minimises.
    private double fitCost(Vec3[] local, int[] active, double[] want, float yaw, float pitch, float roll) {
        double cost = 0.0;
        for (int k = 0; k < 4; k++) {
            double d = want[k] - this.bodyToWorld(local[active[k]], yaw, pitch, roll).y;
            cost += d * d;
        }
        return cost;
    }

    // This tick's eight corner positions (world) plus the ground under each (NaN = nothing within reach).
    // Returns the index of the LOWEST corner (the one the hull stands on, which the roll pins).
    private int hullCorners(float pitch, float roll, Vec3[] world, double[] ground) {
        float yaw = this.getYRot();
        Vec3[] local = this.rollCornersLocal();
        int low = 0;
        double lowY = Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            world[i] = this.bodyToWorld(local[i], yaw, pitch, roll);
            ground[i] = this.groundHeightUnder(world[i]);
            if (world[i].y < lowY) {
                lowY = world[i].y;
                low = i;
            }
        }
        return low;
    }

    // The hull is a box lying on the ground, so after it turns it is translated until the contact patch is
    // back where it was. That is the "displacement caused by the roll": the hull travels as it goes over
    // instead of pivoting through the terrain, exactly like a barrel rolling on its edge.
    //
    // It pins the CENTROID of every corner that is on the ground (within ROLL_PIN_BAND of the lowest), not
    // the single lowest one: a roll is symmetric front/back, so two corners are equally low and float
    // rounding picks between them every tick - which moved the hull by a few centimetres back and forth,
    // i.e. a visible twitch for the whole of a tumble.
    private void pinHullCorner(Vec3[] local, Vec3[] before, double lowY, float yaw) {
        if (!this.hullAuthoritative()) {
            return; // a remote copy follows the server's position; it must not move itself
        }
        double bx = 0.0;
        double bz = 0.0;
        double ax = 0.0;
        double az = 0.0;
        int n = 0;
        for (int i = 0; i < 8; i++) {
            if (before[i].y > lowY + ROLL_PIN_BAND) {
                continue;
            }
            Vec3 after = this.bodyToWorld(local[i], yaw, this.visualPitch, this.visualRoll);
            bx += before[i].x;
            bz += before[i].z;
            ax += after.x;
            az += after.z;
            n++;
        }
        if (n == 0) {
            return;
        }
        double dx = (bx - ax) / n;
        double dz = (bz - az) / n;
        if (dx * dx + dz * dz < 1.0e-8) {
            return;
        }
        this.move(MoverType.SELF, new Vec3(dx, 0.0, dz));
    }

    // Sit the hull on the terrain: translate it up (or, by a little, down) until its deepest corner rests
    // on its ground. On its side/roof the prism reaches BELOW the entity origin, so the entity (and the
    // vanilla box that goes with it) has to be lifted for the hull to lie on the ground at all; a hull that
    // is clearly in mid-air is left to gravity instead of being snapped down. The given corner table is
    // shifted with it, so the caller keeps working in the corrected frame.
    private void restHullOnGround(Vec3[] world, double[] ground) {
        if (!this.hullAuthoritative() || this.rollMode == ROLL_NORMAL) {
            return;
        }
        double worst = Double.NaN;
        for (int i = 0; i < 8; i++) {
            if (Double.isNaN(ground[i])) {
                continue;
            }
            double dy = ground[i] - world[i].y;
            if (Double.isNaN(worst) || dy > worst) {
                worst = dy;
            }
        }
        // "The hull has ground under it" - true even when nothing has to be corrected. runPhysicsAndMove
        // reads it to switch gravity OFF: with gravity on, every tick dropped the hull 2.5 cm and the rest
        // pushed it back, i.e. a 20 Hz vertical tremble of a hull that is lying perfectly still.
        this.hullGrounded = !Double.isNaN(worst) && worst >= -ROLL_REST_EPS;
        if (!this.hullGrounded || Math.abs(worst) < ROLL_REST_DEADBAND) {
            return; // airborne (gravity owns the vertical), or already resting to within a millimetre
        }
        this.setPos(this.getX(), this.getY() + worst, this.getZ());
        this.fallSpeed = 0.0;
        for (int i = 0; i < 8; i++) {
            world[i] = world[i].add(0.0, worst, 0.0);
        }
    }

    // Enter/leave the rolled-over state from this tick's detection face, with a HYSTERESIS so the balance
    // angle itself cannot make the state chatter.
    private void updateRollMode(int face) {
        this.rollFace = face;
        boolean over = face != FACE_BOTTOM;
        if (this.rollMode == ROLL_NORMAL) {
            this.rollFaceTicks = over ? this.rollFaceTicks + 1 : 0;
            if (this.rollFaceTicks >= ROLL_MODE_HYST) {
                this.rollMode = ROLL_OVER;
                        this.rollFaceTicks = 0;
                this.flashHullState();
            }
        } else if (this.rollMode == ROLL_OVER) {
            // Recovering needs BOTH "the base quad is the detection face" AND "it is not still tumbling"
            // (2026-11-24). The face alone was tried and it re-introduced the same misbehaviour from the
            // other side: the bottom-down window is WIDE (roll up to 69.6 deg, pitch up to 77.8 on the m12),
            // so a wreck rolling down a hillside is bottom-down for most of every revolution - recovering on
            // the face alone cut the tumble a few ticks into the roll, i.e. "翻到一半停在半山腰并且抖动".
            //
            // With the pairing below it cannot oscillate any more:
            //   - on a SLOPE, a hull whose face is not the base quad rolls (low rolling friction + the
            //     downhill pull) and keeps `speed` up, so the recovery is refused - it rolls to the bottom;
            //   - the moment it lands ON ITS WHEELS the rolled branch switches to the scrape friction, which
            //     takes it under ROLL_TUMBLE_MIN_SPEED within ~0.3 s, and the recovery fires - no drive cut
            //     for seconds, no flicker.
            boolean stillRolling = this.speed >= ROLL_TUMBLE_MIN_SPEED;
            this.rollFaceTicks = (over || stillRolling) ? 0 : this.rollFaceTicks + 1;
            if (this.rollFaceTicks >= ROLL_MODE_HYST) {
                this.rollMode = ROLL_NORMAL;
                        this.rollFaceTicks = 0;
                // Back on its wheels: establish GROUND CONTACT and re-select the GEAR in the same tick. A hull
                // that was rolled was being PLACED on the terrain (restHullOnGround -> setPos), which never
                // touches vanilla's `onGround` flag, so a 5 cm downward probe re-establishes it. The gearbox
                // was frozen the whole time the hull was over (see resyncDrivetrain) - putting it in the gear
                // for the CURRENT speed is what removes the "no power for a second after it came right".
                this.move(MoverType.SELF, new Vec3(0.0, -0.05, 0.0));
                this.resyncDrivetrain();
                this.flashHullState();
            }
        }
    }

    // The winch-back: a commanded critically damped angular spring to level, integrated with the same
    // inertia state as every other attitude (no more direct smoothstep teleport). ROLL_RIGHT_TICKS (1.5 s)
    // is the window after which the residual angle/omega are snapped to exactly upright.
    //
    // It deliberately does NOT pin the contact edge the way a tumble does. A tumble rolls a box over its
    // edge, so it has to travel; a winch pulls the hull upright WHERE IT LIES, so pinning would slide the
    // vehicle sideways by up to a block while it comes up. The hull therefore turns about the entity
    // origin and only the VERTICAL settle is applied, so it drops onto its wheels instead of sinking.
    private void stepRighting() {
        this.rollRightTicks++;
        this.integrateAttitudeSpring(0.0f, 0.0f, 0.0, 0.0);
        Vec3[] corners = new Vec3[8];
        double[] ground = new double[8];
        this.hullCorners(this.visualPitch, this.visualRoll, corners, ground);
        this.restHullOnGround(corners, ground);
        if (this.rollRightTicks < ROLL_RIGHT_TICKS) {
            return;
        }
        this.rollMode = ROLL_NORMAL;
        this.rollFaceTicks = 0;
        this.visualPitch = 0.0f;
        this.visualRoll = 0.0f;
        this.pitchRate = 0.0f;
        this.rollRate = 0.0f;
        // The box was frozen while the hull was over, and the winch stops the vehicle dead: re-select the gear
        // for the current (zero) speed so the drive is there the moment the animation ends.
        this.resyncDrivetrain();
        this.flashHullState();
    }

    // Server: keep the synced copy of the hull state fresh for remote viewers (the eject on a slow rollover was
    // removed on request - the crew stays in the wreck until it is righted or destroyed).
    private void updateRollTimers() {
        if (this.level().isClientSide || this.rollMode == ROLL_NORMAL) {
            return;
        }
        // Re-publish often while the hull is actually moving: a remote copy reads the attitude from this
        // tag, so a 5-tick interval makes a tumbling hull step 5 times a second (a visible stutter) even
        // though it is a smooth roll on the server.
        boolean moving = Math.abs(this.pitchRate) + Math.abs(this.rollRate) > 20.0f;
        if (moving ? (this.tickCount % 2 == 0) : (this.tickCount % 5 == 0)) {
            this.publishRollState();
        }
    }

    // Client: tell the server what the hull looks like (see VehicleHullStatePayload). Two reasons to send:
    //   - the hull is NOT upright: that is the only time the fit is chaotic enough for the two sides to end up
    //     with different poses (an upright hull is one deterministic fit either way);
    //   - control just ENDED (dismount): the server has to keep the pose the player was looking at, whatever
    //     it is, or the hull jumps the moment this copy stops owning it.
    private void syncHullToServer(boolean controlled, boolean wasControlled) {
        if (!this.level().isClientSide || !this.hasPhysics()) {
            return;
        }
        boolean over = controlled && this.rollMode != ROLL_NORMAL;
        boolean handover = wasControlled && !controlled;
        if (!over && !handover) {
            return;
        }
        PacketDistributor.sendToServer(new VehicleHullStatePayload(
                this.getId(), this.visualPitch, this.visualRoll, this.pitchRate, this.rollRate,
                (float) this.speed, this.velocityYaw, this.rollMode));
    }

    // Server: adopt the pose the driving client is drawing. Only that vehicle's own controlling passenger may
    // speak for it, and never during a winch - righting is a server action and its pose is not negotiable.
    // The pose itself is trusted exactly like the client's position already is (it predicts the whole vehicle
    // while it drives); this only makes the two copies agree, it grants nothing new.
    public void acceptDriverHullState(Player sender, float pitch, float roll,
                                      float pitchRate, float rollRate, float driverSpeed, float driverVelocityYaw,
                                      int mode) {
        if (this.level().isClientSide || this.rollMode == ROLL_RIGHTING) {
            return;
        }
        if (sender == null || this.getControllingPassenger() != sender) {
            return;
        }
        if (!Float.isFinite(pitch) || !Float.isFinite(roll)
                || !Float.isFinite(pitchRate) || !Float.isFinite(rollRate)
                || !Float.isFinite(driverSpeed) || !Float.isFinite(driverVelocityYaw)) {
            return;
        }
        this.visualPitch = pitch;
        this.visualRoll = roll;
        this.pitchRate = this.clampAttitudeRate(pitchRate);
        this.rollRate = this.clampAttitudeRate(rollRate);
        // SPEED AUTHORITY DURING ROLLOVER (2026-12-28): the client owns the posed hull during a tumble,
        // and its speed/velocity direction are part of that prediction (otherwise server and driver
        // diverged: server mode1 speed 0 vs client 18). Adopt the driver's value exactly as its pose.
        this.speed = Math.max(0.0, driverSpeed);
        this.velocityYaw = Mth.wrapDegrees(driverVelocityYaw);
        // Keep the server's detection face in step with the pose it just adopted. While the driver's client
        // owns the hull, updateVisualTilt returns early (hullMirrorTicks) and never runs updateRollMode(face),
        // so without this the logged / state-machine face stayed on the pre-mirror value (face2 while the
        // pose was actually lying on face5). No wire change: the face follows from the same m12 roll geometry.
        Vec3[] local = this.rollCornersLocal();
        Vec3[] hull = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            hull[i] = this.bodyToWorld(local[i], this.getYRot(), pitch, roll);
        }
        Vec3 centre = Vec3.ZERO;
        for (Vec3 corner : hull) {
            centre = centre.add(corner);
        }
        this.rollFace = this.rollDetectionFace(hull, centre.scale(0.125), pitch, roll);
        // A few ticks of slack: the client sends every tick while over, and a dropped packet must not let this
        // side's own fit grab the hull back for a tick (which would be exactly the jump this fixes).
        this.hullMirrorTicks = 3;
        int wire = mode == ROLL_OVER ? ROLL_OVER : ROLL_NORMAL;
        if (wire != this.rollMode) {
            this.rollMode = wire;
            this.rollFaceTicks = 0;
            this.flashHullState();
        } else if (Math.abs(pitch - this.publishedPitch) > ROLL_PUBLISH_STEP
                || Math.abs(roll - this.publishedRoll) > ROLL_PUBLISH_STEP) {
            // Keep the synced tag within ROLL_PUBLISH_STEP of the pose the driver sees: a watching copy snaps
            // when the tag is more than ROLL_ADOPT_SNAP away, and a rolled hull turns fast enough to get there
            // well inside updateRollTimers' 5-tick idle cadence.
            this.flashHullState();
        }
    }

    // Publish a state CHANGE immediately (the periodic publish in updateRollTimers covers the rest).
    private void flashHullState() {
        this.publishRollState();
    }

    // Start the ROLL_RIGHT_TICKS winch-back (right-click on a rolled-over hull). Server-authoritative.
    // The hull stops dead first: the winch is a "right it where it lies" action, so neither the residual
    // momentum nor the contact-edge pin below may slide the vehicle while it comes up.
    private void startRighting() {
        this.rollMode = ROLL_RIGHTING;
        this.rollRightTicks = 0;
        this.pitchRate = 0.0f;
        this.rollRate = 0.0f;
        this.rollFaceTicks = 0;
        this.lowContactLatchMask = -1;
        this.lowContactLatchReleaseTicks = 0;
        this.restPrevStepP = 0.0f;
        this.restPrevStepR = 0.0f;
        this.speed = 0.0;
        this.flashHullState();
    }

    // Whether the hull is on its side or roof (drivers are locked out, the view is levelled, the crew gets
    // thrown out after a while). Public so the client HUD/camera code can ask without duplicating the test.
    public boolean isRolledOver() {
        return this.rollMode != ROLL_NORMAL;
    }

    // ROLL_FACES: 0 = base quad (upright), 1 = roof (upside down), 2/3/4/5 = front/right/rear/left.
    // Only these four SIDES accept the throttle righting; the roof does not.
    private static boolean isSideRollFace(int face) {
        return face >= 2 && face <= 5;
    }

    // "The detection face is not the bottom face" - the definition of a rolled-over hull, evaluated AT THIS
    // MOMENT instead of read off the state machine. Three reasons the state cannot be used for a decision
    // that happens on an arbitrary tick (a right-click):
    //   - entering ROLL_OVER needs ROLL_MODE_HYST (3) consecutive ticks on another face, so a hull that has
    //     just gone past the balance angle still reads NORMAL for those ticks;
    //   - the state is not touched at all while the hull is airborne (updateVisualTilt returns before
    //     updateRollMode), so a flipped hull in flight reads whatever it was when it left the ground;
    //   - a remote copy takes the state from the synced tag, i.e. one round trip behind.
    // The geometry has no such lag: the same eight corners + centre of mass the raycasts use, this tick's
    // attitude. Cost is one 8-corner transform, and it only runs on a right-click / a boarding attempt.
    public boolean hullFlipped() {
        if (this.rollMode != ROLL_NORMAL) {
            return true;
        }
        Vec3[] world = new Vec3[8];
        this.hullCornersAt(this.visualPitch, this.visualRoll, world);
        Vec3 centre = Vec3.ZERO;
        for (Vec3 w : world) {
            centre = centre.add(w);
        }
        return this.rollDetectionFace(world, centre.scale(0.125), this.visualPitch, this.visualRoll) != FACE_BOTTOM;
    }

    // Hull attitude interpolated for rendering (degrees). Positive pitch = nose up, positive roll = lean right,
    // i.e. the exact values the hull model itself rotates by (see VehicleWheelRenderer). Public so the crew's
    // PlayerAnimator tilt layer can reproduce that rotation on the rider.
    public float visualPitchAt(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualPitch, this.visualPitch);
    }

    public float visualRollAt(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualRoll, this.visualRoll);
    }

    // Visual vertical suspension displacement (blocks, +up) for rendering/camera/light only. Physics and
    // OBBs keep using getY().
    public float suspensionOffsetYAt(float partialTick) {
        return (float) Mth.lerp(partialTick, this.prevSuspensionOffsetY, this.suspensionOffsetY);
    }

    // Terrain height (block top) straight below a point, raycast down from just above the vehicle.
    private double groundHeightAt(double wx, double wz) {
        Vec3 from = new Vec3(wx, this.getY() + 2.0, wz);
        Vec3 to = new Vec3(wx, this.getY() - TILT_RAY_RANGE, wz);
        BlockHitResult hit = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        this.lastGroundRayHit = hit.getType() == HitResult.Type.BLOCK;
        if (this.lastGroundRayHit) {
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
        // keeps updating it (obb or not). The SERVER always runs it as well now: the rollover state (and
        // the hull being pinned to the ground while it lies on its side) is decided by those raycasts, not
        // by the presence of obbs. A bare placeholder (no physics) skips them entirely.
        // A remote client has no physics to feed, so its raycasts run at 10 Hz; the local driver
        // (prediction) and the server keep the full 20 Hz. A rolled-over hull is exempt: its state machine
        // and the righting animation advance per CALL, so at 10 Hz a remote viewer would watch the winch
        // take twice as long as it does on the server. So is an AIRBORNE hull: the takeoff tumble integrates
        // the angular velocity per call, and half the calls would mean half the rotation.
        boolean remoteClient = this.level().isClientSide && !this.isControlledByLocalInstance();
        boolean updateTilt = this.level().isClientSide
                ? (!remoteClient || this.tickCount % 2 == 0 || this.rollMode != ROLL_NORMAL || this.airborne)
                : true;
        if (this.hasPhysics() && updateTilt) {
            this.updateVisualTilt();
        }
        if (!hasDefs) {
            this.worldObbs = List.of();
            return;
        }
        // Vehicle-vs-vehicle contact: resolve it FIRST, then build the boxes at the corrected pose (two
        // vehicles would otherwise drive straight through each other - they have no vanilla entity collision).
        // getPitch/getRoll (not the raw fields) so the landing recoil is carried by the boxes too.
        this.worldObbs = List.copyOf(this.buildObbs(this.getYRot(), this.getPitch(1.0f), this.getRoll(1.0f)));
        if (this.collideWithVehicles()) {
            this.worldObbs = List.copyOf(this.buildObbs(this.getYRot(), this.getPitch(1.0f), this.getRoll(1.0f)));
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

    // --- HUD readings interpolated by the frame's partial tick ---------------------------------------
    // The gauge needles are drawn EVERY FRAME while every reading below is integrated once per TICK (20 Hz),
    // so reading them raw made the needles hold still for 2-3 frames and then jump - the "指针帧数有点低"
    // report. Each pair is snapped at the top of tick(), so lerping between last tick's reading and this
    // tick's reading is a straight line through the real samples (no extra easing: the values are already
    // eased at the source - see Powertrain.displayEase and airborneRpm).
    public double displayRpmAt(float partialTick) {
        return Mth.lerp(partialTick, this.prevDisplayRpm, this.getDisplayRpm());
    }

    public double displayBoostAt(float partialTick) {
        return Mth.lerp(partialTick, this.prevBoost, this.getDisplayBoost());
    }

    // Road speed in km/h, interpolated the same way (the needle's legacy, no-drivetrain mapping reads it).
    public double displaySpeedKmhAt(float partialTick) {
        return Mth.lerp(partialTick, this.prevHudSpeed, this.getDisplaySpeed()) * 3.6;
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

    // Engine speed at which the automatic box upshifts - the engine's POWER PEAK, not an authored constant
    // (see Powertrain.shiftUpRpm). 0 without a drivetrain. The HUD's red/white warning blink is measured
    // down from here.
    //
    // NOTE this stays non-zero in TOP gear (the blink must survive there). The HUD's `+` shift mark is the
    // thing that has to disappear in top gear, because there is nothing above to shift to - see
    // getGearCount() and HaloOmniMotiveClient.shiftMark.
    public double getShiftUpRpm() {
        return this.powertrain != null ? this.powertrain.shiftUpRpm() : 0.0;
    }

    // Number of forward gears (0 without a drivetrain). The HUD compares the displayed gear against this so
    // the `+` shift mark is suppressed in top gear.
    public int getGearCount() {
        return this.powertrain != null ? this.powertrain.gearCount() : 0;
    }

    // Engine speed at which the box WOULD drop one gear, expressed through the ratio of the gear it is in
    // NOW: `gearFor` downshifts when the road speed falls under the lower gear's upshift speed, and that
    // same road speed read through the current gear's longer ratio is
    //
    //     downshiftRpm = shiftUpRpm * ratio(gear) / ratio(gear - 1)
    //
    // which is well below `shiftUpRpm` (the step between two gears, not the redline). 0 in first gear (there
    // is nothing below) and without a drivetrain. The HUD's '-' shift mark is drawn just above this speed.
    public double getShiftDownRpm() {
        if (this.powertrain == null || this.gear <= 1) {
            return 0.0;
        }
        double here = this.powertrain.gearbox().totalRatio(this.gear);
        double below = this.powertrain.gearbox().totalRatio(this.gear - 1);
        if (!(here > 0.0) || !(below > 0.0) || !(this.powertrain.shiftUpRpm() > 0.0)) {
            return 0.0;
        }
        return this.powertrain.shiftUpRpm() * here / below;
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
    // Reached when the driving demand saturates the contact's friction budget (wheeled friction ellipse /
    // track longitudinal cap) - on a slope the vehicle has run out of GRIP, not out of engine (see §14).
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

    // The rendered attitude = the inertial pitch/roll state, interpolated over the partial tick. Riders, the
    // camera rig and the OBBs all read these (the landing recoil is now the spring's own physical overshoot).
    public float getPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualPitch, this.visualPitch);
    }

    public float getRoll(float partialTick) {
        return Mth.lerp(partialTick, this.prevVisualRoll, this.visualRoll);
    }

    // The CAMERA rig's tilt - what the view is rolled/pitched by. It is the body tilt while the hull is
    // upright, and LEVEL once the hull is on its side or roof: a rolled-over vehicle cuts the controls AND
    // stops dragging the horizon round with it (the camera POSITION still rides with the body, see
    // tiltRigLocal - only the view's tilt is dropped).
    //
    // WRAPPED into (-180, 180]: unlike the model rotation, the camera tilt is NOT periodic - it scales the
    // angle by a fraction, so a hull that rolled a full revolution (360) would otherwise hand the view 180
    // degrees of roll and sit upside down after "recovering".
    //
    // SMOOTHED (2026-11-24): the cancellation used to be a hard branch on `rollMode`, so the moment the state
    // machine flipped the horizon snapped level and snapped back on recovery. It is now scaled by an eased
    // blend (`cameraRolledBlend`), so the tilt fades out as the hull goes over and fades back in as it comes
    // up. Both the first-person and the third-person view read these two methods, so one blend covers both.
    public float getCameraPitch(float partialTick) {
        return Mth.wrapDegrees(this.getPitch(partialTick)) * (1.0f - this.cameraRolledBlend(partialTick));
    }

    public float getCameraRoll(float partialTick) {
        return Mth.wrapDegrees(this.getRoll(partialTick)) * (1.0f - this.cameraRolledBlend(partialTick));
    }

    // 0 = the hull is standing on its base quad with ground under it (normal tilt), 1 = it is not: either the
    // detection face is no longer the base quad (rolled over) OR the hull is AIRBORNE - both get the same
    // treatment (tilt cancelled, third-person boom moved to the vehicle origin and made
    // CAMERA_ROLLED_EXTRA_DISTANCE longer). Eased over CAMERA_ROLL_BLEND_SECONDS so every change is a
    // transition instead of a snap, which also means a one-tick hop barely moves the blend at all.
    public float cameraRolledBlend(float partialTick) {
        return Mth.lerp(partialTick, this.prevCameraRolledBlend, this.cameraRolledBlend);
    }

    // One tick of the blend. Called from updateVisualTilt (every tick, both sides - it is only ever READ by
    // the renderer, so the server keeping it up to date costs nothing and keeps the two sides identical).
    //
    // `airborne` is the HULL's flag from the tilt pass (no ground under any corner), not `onGround()`: a hull
    // climbing kerbs / crossing a pit loses vanilla ground contact for a tick at a time and must not flick the
    // view around - and the ease would swallow those anyway.
    private void stepCameraRolledBlend() {
        this.prevCameraRolledBlend = this.cameraRolledBlend;
        float target = this.rollMode != ROLL_NORMAL || this.airborne ? 1.0f : 0.0f;
        float k = (float) (1.0 - Math.exp(-DT / CAMERA_ROLL_BLEND_SECONDS));
        this.cameraRolledBlend += (target - this.cameraRolledBlend) * k;
        if (Math.abs(target - this.cameraRolledBlend) < 1.0e-3f) {
            this.cameraRolledBlend = target;
        }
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
