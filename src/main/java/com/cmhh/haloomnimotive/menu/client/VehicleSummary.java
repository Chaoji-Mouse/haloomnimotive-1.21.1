package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.GradePhysics;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

// The vehicle-details tooltip shared by the design desk's "generate" card and the lathe's
// "confirm vehicle" card. Kept pure (base + resolved -> lines) so both screens show the same
// numbers: top speed, 0-100, weight, reliability, health, climb height and max grade.
public final class VehicleSummary {
    private VehicleSummary() {
    }

    public static List<Component> build(BaseVehicleData base, @Nullable ResolvedVehicle resolved) {
        List<Component> lines = new ArrayList<>();
        if (base == null) {
            return lines;
        }
        // Find the actual engine by its data (a part carrying an `engine` curve), not by a hardcoded
        // "car engine" tag: third-party chassis are free to name the slot whatever they want.
        PartAppearance enginePart = null;
        if (resolved != null) {
            for (PartAppearance part : resolved.equippedParts().values()) {
                if (part.engine() != null) {
                    enginePart = part;
                    break;
                }
            }
        }
        String engineSel = enginePart == null ? "" : enginePart.id();
        String engineTag = enginePart == null ? "" : enginePart.tag();
        Component engineName = enginePart == null
                ? Component.translatable("haloomnimotive.part.none")
                : enginePart.displayName();

        // 底盘: "M12 疣猪号 底盘"
        lines.add(Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id())
                .copy().append(" ")
                .append(Component.translatable("haloomnimotive.design.chassis_suffix")));

        // 引擎: "{engine} {fuel} 引擎" (just "无" when no engine picked)
        if (engineSel.isEmpty()) {
            lines.add(engineName);
        } else {
            String fuel = resolved == null ? "" : resolved.fuel();
            Component fuelName = fuel.isEmpty() ? Component.literal("")
                    : Component.translatableWithFallback("haloomnimotive.fuel." + fuel, fuel).copy().append(" ");
            lines.add(engineName.copy().append(" ").append(fuelName)
                    .append(Component.translatableWithFallback("haloomnimotive.tag." + engineTag, engineTag)));
        }
        String kmh = Component.translatable("haloomnimotive.unit.kmh").getString();
        String seconds = Component.translatable("haloomnimotive.unit.seconds").getString();
        String kg = Component.translatable("haloomnimotive.unit.kg").getString();

        // 极速: "极速 120km/h" (机密 when the engine doesn't cap the speed).
        // With a geared drivetrain the top speed is ALWAYS defined (top gear at redline), so the "机密"
        // rule - which exists to hide a curve that never reaches zero acceleration - only applies to the
        // legacy acceleration-phase path (docs/powertrain.md §7.3).
        Powertrain powertrain = resolved == null ? null : resolved.powertrain();
        boolean engineCapsSpeed = resolved != null && !resolved.accelerationPhases().isEmpty()
                && resolved.accelerationPhases().get(resolved.accelerationPhases().size() - 1).acceleration() == 0.0;
        String speed;
        if (enginePart == null || resolved == null || (powertrain == null && !engineCapsSpeed)) {
            speed = Component.translatable("haloomnimotive.design.speed_secret").getString();
        } else {
            speed = (int) Math.round(resolved.maxSpeed() * 3.6) + kmh;
        }
        lines.add(Component.translatable("haloomnimotive.design.speed").copy().append(" ").append(Component.literal(speed)));

        // 0-100 加速: "0-100km/h 5s" (— when unreachable).
        // Drivetrain: replay the real model (gear shifts, boost lag, F/m) through the shared Powertrain,
        // so this number matches what the vehicle actually does. Legacy: the old curve integrator.
        String accel;
        if (enginePart == null || resolved == null) {
            accel = Component.translatable("haloomnimotive.design.speed_secret").getString();
        } else {
            double t = powertrain != null
                    ? powertrain.timeToSpeed(100.0 / 3.6, resolved.mass())
                    : timeToSpeedKmh(resolved.accelerationPhases(), 100.0);
            accel = t < 0.0 ? "-" : (int) Math.round(t) + seconds;
        }
        lines.add(Component.translatable("haloomnimotive.design.accel").copy().append(" ").append(Component.literal(accel)));

        // 重量: "重量 2345kg"
        lines.add(Component.translatable("haloomnimotive.design.weight").copy().append(" ")
                .append(Component.literal((resolved == null ? 0 : (int) Math.round(resolved.mass())) + kg)));

        // 可靠性: "可靠性 50%"
        lines.add(Component.translatable("haloomnimotive.design.reliability").copy().append(" ")
                .append(Component.literal((resolved == null ? 0 : (int) Math.round(resolved.reliability() * 100)) + "%")));

        // 生命值: "生命值 100"
        lines.add(Component.translatable("haloomnimotive.design.health").copy().append(" ")
                .append(Component.literal((resolved == null ? 0 : (int) Math.round(resolved.health())) + "")));

        // 跨越高度: "跨越高度 2格" (机密 when no equipped part defines a climb height, e.g. no tire)
        boolean hasClimb = resolved != null && resolved.equippedParts().values().stream()
                .anyMatch(app -> app.overcomingHeights() > 0);
        if (resolved == null || !hasClimb) {
            lines.add(Component.translatable("haloomnimotive.design.climb").copy().append(" ")
                    .append(Component.translatable("haloomnimotive.design.speed_secret")));
        } else {
            lines.add(Component.translatable("haloomnimotive.design.climb").copy().append(" ")
                    .append(Component.literal((int) Math.round(resolved.overcomingHeights()) + ""))
                    .append(Component.translatable("haloomnimotive.design.unit_block")));
        }

        // 爬坡极限: "爬坡极限 39°" - the steepest grade the vehicle can ACTUALLY climb. It is the lower
        // of two ceilings (see GradePhysics.maxClimbGradeDeg):
        //   - what the fitted tire/track can hold: tan(theta) = mu. A straight climb is limited by the
        //     tyre's longitudinal semi-axis (`longitudinal friction`) of the wheeled friction ellipse
        //     (lateral is slightly larger); tracks use their independent longitudinal cap too.
        //   - what the engine can push: the best 1st-gear wheel thrust (peak torque, gearing, mass and
        //     the chassis `engine efficiency`) against the slope's gravity component.
        // So a weak or low-efficiency drivetrain lowers the number even on a high-grip tire, and a
        // strong one is simply grip-limited. ("机密" until a tire and an engine are both selected.)
        boolean hasGrip = resolved != null && resolved.equippedParts().values().stream()
                .anyMatch(app -> app.lateralFriction() > 0 || app.longitudinalFriction() > 0);
        if (resolved == null || !hasGrip || enginePart == null) {
            lines.add(Component.translatable("haloomnimotive.design.grade").copy().append(" ")
                    .append(Component.translatable("haloomnimotive.design.speed_secret")));
        } else {
            double driveAccel;
            if (powertrain != null) {
                driveAccel = powertrain.maxDriveAccel(resolved.mass());
            } else if (!resolved.accelerationPhases().isEmpty()) {
                // Legacy (no gearbox): the entity mass-scales the curve's reference acceleration.
                driveAccel = resolved.accelerationPhases().get(0).acceleration()
                        * Math.pow(GradePhysics.REF_MASS / Math.max(1.0, resolved.mass()), 1.5);
            } else {
                driveAccel = 0.0;
            }
            double tractionMu = resolved.longitudinalFriction();
            double maxGrade = GradePhysics.maxClimbGradeDeg(tractionMu, driveAccel, resolved.mass());
            lines.add(Component.translatable("haloomnimotive.design.grade").copy().append(" ")
                    .append(Component.literal((int) Math.round(maxGrade) + "°")));
        }
        return lines;
    }

    // Time (seconds) to accelerate from 0 to targetKmh through the engine's piecewise acceleration
    // curve (speeds in km/h, accelerations in m/s^2). Returns -1 if the target is never reached.
    private static double timeToSpeedKmh(List<AccelPhase> phases, double targetKmh) {
        if (phases == null || phases.isEmpty()) {
            return -1.0;
        }
        double time = 0.0;
        for (int i = 1; i < phases.size(); i++) {
            AccelPhase prev = phases.get(i - 1);
            AccelPhase cur = phases.get(i);
            double a = (prev.acceleration() + cur.acceleration()) / 2.0; // m/s^2, segment average
            double dv = cur.speedKmh() - prev.speedKmh();
            if (cur.speedKmh() >= targetKmh) {
                double toTarget = targetKmh - prev.speedKmh();
                if (a <= 0.0 || toTarget <= 0.0) {
                    return -1.0;
                }
                return time + toTarget / (a * 3.6); // km/h -> m/s
            }
            if (a <= 0.0) {
                return -1.0; // no acceleration past this point
            }
            time += dv / (a * 3.6);
        }
        return -1.0; // never reaches the target
    }
}
