package com.cmhh.haloomnimotive.pack.model;

// Grade (slope) resistance: why a vehicle slows down going uphill, and the physical
// reason a heavy one on hard tires slows down more than a light one on soft ones.
//
// THE MODEL
//
// On a slope of angle theta the vehicle has to lift its own weight, so gravity takes
// g*sin(theta) back off the drivetrain. That term is famously INDEPENDENT of mass: a
// heavy and a light vehicle lose the same speed on the same hill from it alone.
// What does depend on mass and on the tires is rolling resistance - the energy eaten
// by deforming the tires and the ground - which is N*Crr = m*g*cos(theta)*Crr.
//
// So the full resistance along the slope is
//
//     a_slope = g * [ sin(theta) + Crr * cos(theta) ]                       (1)
//
// and only the second term carries mass. Crr is DERIVED from the tire data rather
// than being another hand-typed constant: a tire with a higher grip limit (the pack's
// `maximum lateral g`) is a softer, stickier tire, so it deforms more and rolls
// harder, and its resistance is carried by the whole vehicle mass:
//
//     Crr(mass, mu) = RR_COEFF * mu * (REF_MASS / mass)                     (2)
//
// The last step is a projection. The entity integrates a HORIZONTAL speed, but a
// vehicle on a slope covers only cos(theta) of horizontal ground per unit travelled,
// so a force that decelerates it ALONG the slope of a_slope costs it a_slope/cos(theta)
// of horizontal speed. Both terms divide by cos(theta), which turns the gravity term
// into g*tan(theta) - the familiar "each unit of horizontal travel costs you
// tan(theta) of height":
//
//     a_grade = g * [ tan(theta) + Crr / cos(theta) ]                       (3)
//
// (3) is what resistance() returns. It is deliberately a function of the GRADE ANGLE
// only, plus the mass/tire terms - not of road speed - because that is what the
// physics is, and it keeps the "climb costs you speed, flat ground costs you nothing"
// behaviour monotone and easy to reason about.
//
// THE TRACTION LIMIT COMES OUT FOR FREE
//
// The tires can only push the vehicle up a slope while their friction can hold it:
// the force needed is m*g*sin(theta) and the maximum the tires can supply is
// mu*m*g*cos(theta), so a slope is climbable only while
//
//     tan(theta) <= mu                                                      (4)
//
// At mu = 0.8 (the shipped offroad tire) that is 38.7 degrees; at mu = 1.2 (race) it
// is 50.2 degrees. No constant is needed for this - it is a consequence of using the
// tire's own grip limit, and it is why the tire part genuinely matters to climbing
// rather than only to drifting.
public final class GradePhysics {

    // Gravitational acceleration, m/s^2. Kept local so this class stays pure math with no
    // dependency on the entity (the entity's own GRAVITY is the same value; the two must agree,
    // so both are documented as 9.81).
    private static final double G = 9.81;

    // Reference mass the pack's accelerations are tuned at, kg. Must match
    // VehicleWheelEntity.REF_MASS: the rolling-resistance term is expressed relative to it, so a
    // vehicle AT the reference mass gets exactly RR_COEFF of rolling resistance.
    public static final double REF_MASS = 3000.0;

    // Rolling resistance of the reference tire (grip 1.0) at the reference mass, as a fraction of
    // the load on it. 0.02 is a realistic pneumatic-tire figure (asphalt is ~0.01-0.015, loose
    // dirt and sand run several times that), and it is deliberately small: rolling resistance is
    // NOT what dominates an uphill - gravity's sin term is - and inflating it would make flat
    // ground bleed speed for no reason, since the same term applies there (theta = 0 leaves only
    // the cos term, so this coefficient is also the flat-ground rolling drag).
    public static final double RR_COEFF = 0.02;

    // Hard clamp on the slope angle the model will accept, degrees. The tilt raycast can report a
    // near-vertical face (front wheels against a cliff or dangling off a ledge), and tan() diverges
    // towards 90 degrees. The steepest grade any tire in the pack can hold is mu = 1.2 -> 50.2
    // degrees, so this cannot change what is climbable; it only bounds a raycast artefact.
    public static final double MAX_GRADE_DEG = 60.0;

    private GradePhysics() {
    }

    // Gravity's component along the slope, m/s^2, as a SIGNED value: positive when the ground rises
    // in the forward direction (gravity pulls the vehicle backwards, so it costs speed) and NEGATIVE
    // downhill (gravity pushes it forwards, so it GAINS speed). Zero exactly on the flat.
    //
    // Signed rather than clamped at zero on purpose. The caller adds this to the forward component,
    // so a downhill must be able to add speed; a magnitude-only version would make every descent cost
    // the vehicle speed, which is backwards.
    //
    // The caller applies the DIRECTION by the sign of this value and by whether the drivetrain is
    // engaged - see VehicleWheelEntity.applyGrade.
    //
    //   gradeDeg  slope angle in degrees, signed (positive = climbing forwards)
    //   mu        tire grip limit (the pack's `maximum lateral g`); lower = less traction uphill
    //   mass      vehicle mass in kg (chassis + attachments)
    public static double resistance(double gradeDeg, double mu, double mass) {
        if (!Double.isFinite(gradeDeg)) {
            return 0.0;
        }
        // NOTE: there is deliberately no `gradeDeg == 0.0` early return any more. There used to be one, and
        // it made this function DISCONTINUOUS at the flat: exactly 0 degrees returned 0 while 0.001 degrees
        // returned the full rolling term (0.176 m/s^2 on the shipped m12 + offroad), so a vehicle parked on
        // a perfectly level surface paid no rolling drag and one on a hair of slope paid all of it. It also
        // contradicted this class's own note that theta = 0 "leaves only the cos term": it left nothing.
        // Falling through handles the flat correctly by itself - tan(0) = 0 leaves the gravity term at zero
        // and the cos term at exactly G*Crr, which IS the flat-ground rolling drag.
        // Clamp the angle: the tilt raycast can report a near-vertical face when the front wheels are
        // against a cliff or dangling off a ledge (frontAvg - rearAvg is bounded only by the ray
        // range), and tan() runs away to infinity towards 90 degrees. 60 degrees is well past what
        // any tire in the pack can hold (the steepest is mu = 1.2 -> 50.2 degrees), so clamping there
        // cannot change whether a slope is climbable - it only stops a raycast artefact from
        // producing an absurd deceleration for a tick.
        double clamped = Math.max(-MAX_GRADE_DEG, Math.min(MAX_GRADE_DEG, gradeDeg));
        double theta = Math.toRadians(clamped);
        double tan = Math.tan(theta);
        double cos = Math.cos(theta);
        double grip = (mu > 0.0 && Double.isFinite(mu)) ? mu : 1.0;
        // Load ratio for the rolling term. Lower-bounded because a vehicle lighter than the reference
        // gets proportionally MORE rolling resistance per unit mass, and the chassis resolver only
        // guarantees mass >= 0.1 kg - at that weight this factor alone would be 30,000 and the rolling
        // term would be ~6,000 m/s^2. 0.1 covers a 30 t vehicle, which is far past anything the pack
        // builds; it is a guard against absurd input, not a tuning knob.
        double load = (mass > 0.0 && Double.isFinite(mass)) ? Math.max(0.1, REF_MASS / mass) : 1.0;

        // Gravity's component, rescaled onto HORIZONTAL speed: g*sin along the slope becomes g*tan,
        // because the vehicle climbs tan(theta) of height per unit of horizontal travel.
        double gravityTerm = G * tan;
        // Rolling resistance, which also acts along the slope - see (2).
        double crr = RR_COEFF * grip * load;
        double rollingTerm = G * crr / cos;
        return gravityTerm + rollingTerm;
    }

    // The steepest grade, in degrees, that this tire can hold at all - equation (4). Pure
    // information: used by tooling/tests and documented, never needed by the mixer.
    public static double climbableGradeDeg(double mu) {
        double grip = (mu > 0.0 && Double.isFinite(mu)) ? mu : 1.0;
        return Math.toDegrees(Math.atan(grip));
    }

    // The steepest grade the vehicle can ACTUALLY climb, in degrees. Two independent ceilings:
    //
    //   1. TRACTION (what the tires/tracks can hold): tan(theta) <= mu. This is the old
    //      climbableGradeDeg() number, kept unchanged so a strong vehicle still reports exactly the
    //      grip figure the pack docs talk about.
    //   2. DRIVE (what the engine can push): the best low-speed wheel thrust has to beat gravity along
    //      the slope, tan(theta) <= a_drive / g - Crr. `driveAccel` is that thrust in m/s^2 and already
    //      contains the engine's torque curve, gearing, mass AND the chassis `engine efficiency`, so a
    //      weak or low-efficiency drivetrain lowers the climb limit even on a high-grip tire.
    //
    // The lower of the two wins. Rolling resistance (Crr) is derived exactly as in resistance(): the
    // same RR_COEFF, grip and REF_MASS/mass load ratio, so the two functions cannot disagree about the
    // tire. Returns 0 when the vehicle cannot even overcome rolling resistance on the flat.
    public static double maxClimbGradeDeg(double mu, double driveAccel, double mass) {
        double grip = (mu > 0.0 && Double.isFinite(mu)) ? mu : 1.0;
        double load = (mass > 0.0 && Double.isFinite(mass)) ? Math.max(0.1, REF_MASS / mass) : 1.0;
        double crr = RR_COEFF * grip * load;
        double tanDrive = (driveAccel > 0.0 && Double.isFinite(driveAccel) ? driveAccel : 0.0) / G - crr;
        double tan = Math.min(grip, tanDrive);
        if (!(tan > 0.0)) {
            return 0.0;
        }
        return Math.min(MAX_GRADE_DEG, Math.toDegrees(Math.atan(tan)));
    }
}
