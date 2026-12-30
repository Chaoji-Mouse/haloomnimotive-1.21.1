package com.cmhh.haloomnimotive.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

// Per-instance TUNE state ("载具调教", the studio console's second page, 2026-12-29). One tuning set
// rides WITH the vehicle entity (NBT-persisted, synced to the driver), so two cars built from the same
// chassis can carry different setups. The GUI works in COARSE INTEGER NOTCHES ("+1/+2, -1/-2"), not
// the pack data's raw rates; the effective values below are what the physics reads.
//
// Notch slots (fixed order, used for the int[] network + NBT serialisation):
 //   0  steerLock     0..10    high-speed steering lock AMOUNT (user: "不锁应该是0"): 0 = 不锁
 //                              (lockMaxRatio 1.00), 10 = 锁死 (0.15); a never-tuned vehicle starts
 //                              at the notch its authored lockMaxRatio maps to (m12 0.7 -> 3)
 //   1  brakeBias     -8..+8   brake BIAS, 左抓右甩: front share = 0.5 - n*0.03 - negative brakes
 //                              the FRONT harder (stable/grippy), positive the rear (loose/slidy);
 //                              the TOTAL brake demand is untouched, only its split moves)
//   2  steerBalance  -8..+8   + = OVERSTEER (rear lateral grip x1/(1+n*.03), front x(1+n*.03);
//                              product-preserving: the total grip budget does not change, only its
//                              front/rear allocation). - = understeer (push).
 //   3  absRate       0..10    ABS demand clamp, value = the named rate: 0.5 + n*0.05 of capLon -
 //                              0 = barely intervenes, 10 = the strongest (8 -> 0.90 default)
 //   4  tcCut         0..10    traction-control max drive cut, value = the named rate: n*0.05 -
 //                              0 = never cuts, 10 = the strongest cut (3 -> 15% default)
//   5  turboFront    -8..+8   turbo spin-up point += n*0.01 of the redline (前段: where boost starts)
//   6  turboBack     -8..+8   turbo full-boost point += n*0.01 of the redline (后段: where it tops out)
//   7  ballastFront  -8..+8   +-50 kg per notch, mounted at the front overhang, LOW (rollHeight*0.25)
//   8  ballastRear   -8..+8   same at the rear; both shift the mass centre forward/back and (being
//                              mounted low) drop it as weight is added - total mass changes too
//   9  electronics   bool     ONE master switch for the whole electronics suite (halo view steering +
//                              traction control + ABS + the drift stability curve); off = the plain
//                              mechanical car. Vehicles with no electronic part cannot switch it on.
//  10  shiftRed      -8..+8   upshift rpm = the engine's power peak + n*250 (the "red line")
//  11  shiftBlue     -16..0   downshift rpm = red + n*250 (the "blue line"; 0 = same as red, which is
//                              exactly the old pure speed table - opening the gap adds hysteresis)
 //  12  finalDrive    -6..+6   final drive x(1 + n*0.05)
 //  13  driveBias     -8..+8   drive torque distribution: driveTorqueBias + n*0.03 (higher = 靠后,
 //                              more rear drive; m12's base 0.7 = 30/70 front/rear)
 //  14. gear[i]       -6..+6   per-gear ratio x(1 + n*0.05), one slot per forward gear
//
// The electronics master switch deliberately gates the WHOLE suite together (user: "电子设备全部合为一个"):
// TC, ABS, the stability curve and the halo view steering all appear or vanish with one toggle.
public final class VehicleTuning {

    public static final int RANGE8 = 8;      // -RANGE8..+RANGE8
    public static final int RANGE6 = 6;     // -RANGE6..+RANGE6 (gear %, final drive)
    public static final int RANGE10 = 10;    // 0..RANGE10 (ABS / TC)
    public static final int RANGE_BLUE = 16; // -RANGE_BLUE..0 (blue line below red)
    public static final int MAX_GEARS = 16; // slider tail cap; more gears than this keep stock ratios

    public static final int DEFAULT_ABS_NOTCH = 8; // 0.5 + 8*0.05 = 0.90 (the shipped ABS limit)
    public static final int DEFAULT_TC_NOTCH = 3;  // 3*0.05 = 15% (the shipped TC cut)
    public static final int BALLAST_KG_PER_NOTCH = 50;
    public static final double BALLAST_MOUNT_HEIGHT_RATIO = 0.25; // of rollHeight -> adding weight drops the CG
    public static final double RED_BLUE_RPM_STEP = 250.0;
    public static final double LOCK_STEP = 0.1;   // lockMaxRatio per lock notch: 0 -> 1.00, 10 -> clamped 0.15

    // Fixed int[] slot order (gear notches follow as slot FIXED_SLOTS + i).
    public static final int SLOT_LOCK = 0, SLOT_BIAS = 1, SLOT_BALANCE = 2, SLOT_ABS = 3, SLOT_TC = 4,
            SLOT_TURBO_FRONT = 5, SLOT_TURBO_BACK = 6, SLOT_BALLAST_FRONT = 7, SLOT_BALLAST_REAR = 8,
            SLOT_ELECTRONICS = 9, SLOT_SHIFT_RED = 10, SLOT_SHIFT_BLUE = 11, SLOT_FINAL = 12,
            SLOT_DRIVE = 13;
    public static final int FIXED_SLOTS = 14;

    public int steerLock;
    public int brakeBias;
    public int steerBalance;
    public int absRate = DEFAULT_ABS_NOTCH;
    public int tcCut = DEFAULT_TC_NOTCH;
    public int turboFront;
    public int turboBack;
    public int ballastFront;
    public int ballastRear;
    public boolean electronicsOn = true;
    public int shiftRed;
    public int shiftBlue;
    public int finalDrive;
    public int driveBias;
    public final int[] gear = new int[MAX_GEARS];

    // --- Effective values (what the physics reads) ---

    // Steering retained at max speed. The notch IS the lock amount: 0 = 不锁 (full steering even at
    // top speed), 10 = locked hard. Absolute, not base-relative - the entity seeds a pristine
    // vehicle's notch from its authored lockMaxRatio so stock handling does not silently change.
    public double lockMaxRatio() {
        return Mth.clamp(1.0 - this.steerLock * LOCK_STEP, 0.15, 1.0);
    }

    // Front share of the brake demand (rear = 1 - this). 左抓右甩 (user: "所有值都按照左抓右甩"):
    // a NEGATIVE notch brakes the front harder (the stable, grippy end); a positive notch brakes
    // the rear (the loose, slidy end). The total demand never changes.
    public double brakeBiasFront() {
        return Mth.clamp(0.5 - this.brakeBias * 0.03, 0.25, 0.75);
    }

    // Drive torque distribution (the chassis's driveTorqueBias): higher = more REAR drive (靠后).
    // Only shown for wheeled hulls whose wheels span a front/rear axle (StudioTuneInfoPayload).
    public double driveTorqueBias(double base) {
        return Mth.clamp(base + this.driveBias * 0.03, 0.1, 0.9);
    }

    // Front/rear LATERAL grip factors, product-preserving: front * rear == 1.
    public double frontLatFactor() {
        return Mth.clamp(1.0 + this.steerBalance * 0.03, 0.5, 2.0);
    }

    public double rearLatFactor() {
        return 1.0 / this.frontLatFactor();
    }

    // ABS demand clamp as a fraction of the patch's longitudinal friction ceiling. Value = the
    // named rate: 0 = barely intervenes (locks early), 10 = the strongest (maximum retention).
    public double absLimit() {
        return Mth.clamp(0.5 + this.absRate * 0.05, 0.5, 1.0);
    }

    // Traction-control maximum drive-output cut. Value = the named rate: 0 = never cuts, 10 = the
    // strongest cut (50%).
    public double tcMaxCut() {
        return Mth.clamp(this.tcCut * 0.05, 0.0, 0.5);
    }

    // Total ballast mass in kg (negative = removed weight).
    public double ballastKg() {
        return (this.ballastFront + this.ballastRear) * (double) BALLAST_KG_PER_NOTCH;
    }

    public boolean shiftTuned() {
        return this.shiftRed != 0 || this.shiftBlue != 0;
    }

    // --- (int[] serialisation: fixed slots + one per gear) ---

    public int[] toArray(int gearCount) {
        int n = Math.max(0, Math.min(MAX_GEARS, gearCount));
        int[] out = new int[FIXED_SLOTS + n];
        out[SLOT_LOCK] = this.steerLock;
        out[SLOT_BIAS] = this.brakeBias;
        out[SLOT_BALANCE] = this.steerBalance;
        out[SLOT_ABS] = this.absRate;
        out[SLOT_TC] = this.tcCut;
        out[SLOT_TURBO_FRONT] = this.turboFront;
        out[SLOT_TURBO_BACK] = this.turboBack;
        out[SLOT_BALLAST_FRONT] = this.ballastFront;
        out[SLOT_BALLAST_REAR] = this.ballastRear;
        out[SLOT_ELECTRONICS] = this.electronicsOn ? 1 : 0;
        out[SLOT_SHIFT_RED] = this.shiftRed;
        out[SLOT_SHIFT_BLUE] = this.shiftBlue;
        out[SLOT_FINAL] = this.finalDrive;
        out[SLOT_DRIVE] = this.driveBias;
        for (int i = 0; i < n; i++) {
            out[FIXED_SLOTS + i] = this.gear[i];
        }
        return out;
    }

    // Adopt a notch array of ANY length (a re-parted vehicle may have fewer/more gears than the array
    // was built for): fixed slots always copy, the gear tail copies what fits, unseen slots keep their
    // current value. Values are range-clamped per slot so a hostile packet cannot push physics values
    // out of bounds.
    public void fromArray(int[] a) {
        if (a == null || a.length < FIXED_SLOTS) {
            return;
        }
        this.steerLock = clamp(a[SLOT_LOCK], 0, RANGE10);
        this.brakeBias = clamp(a[SLOT_BIAS], -RANGE8, RANGE8);
        this.steerBalance = clamp(a[SLOT_BALANCE], -RANGE8, RANGE8);
        this.absRate = clamp(a[SLOT_ABS], 0, RANGE10);
        this.tcCut = clamp(a[SLOT_TC], 0, RANGE10);
        this.turboFront = clamp(a[SLOT_TURBO_FRONT], -RANGE8, RANGE8);
        this.turboBack = clamp(a[SLOT_TURBO_BACK], -RANGE8, RANGE8);
        this.ballastFront = clamp(a[SLOT_BALLAST_FRONT], -RANGE8, RANGE8);
        this.ballastRear = clamp(a[SLOT_BALLAST_REAR], -RANGE8, RANGE8);
        this.electronicsOn = a[SLOT_ELECTRONICS] != 0;
        this.shiftRed = clamp(a[SLOT_SHIFT_RED], -RANGE8, RANGE8);
        this.shiftBlue = clamp(a[SLOT_SHIFT_BLUE], -RANGE_BLUE, 0);
        this.finalDrive = clamp(a[SLOT_FINAL], -RANGE6, RANGE6);
        this.driveBias = clamp(a[SLOT_DRIVE], -RANGE8, RANGE8);
        for (int i = 0; i < MAX_GEARS; i++) {
            int slot = FIXED_SLOTS + i;
            if (slot < a.length) {
                this.gear[i] = clamp(a[slot], -RANGE6, RANGE6);
            }
        }
    }

    public boolean arrayEquals(int[] other) {
        return java.util.Arrays.equals(this.toArray(MAX_GEARS), padTail(other));
    }

    private static int[] padTail(int[] other) {
        int[] full = new int[FIXED_SLOTS + MAX_GEARS];
        if (other != null) {
            for (int i = 0; i < Math.min(full.length, other.length); i++) {
                full[i] = other[i];
            }
        }
        return full;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    // --- NBT ---

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("notches", this.toArray(MAX_GEARS));
        return tag;
    }

    public void load(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        this.fromArray(tag.getIntArray("notches"));
    }
}
