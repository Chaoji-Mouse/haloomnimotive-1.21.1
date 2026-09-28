package com.cmhh.haloomnimotive.pack.model;

import com.cmhh.haloomnimotive.pack.PackManager;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

// An attachment part from <pack>/data/attachments/<partType>/<id>.json (see docs/attachmentsdatasample.md).
// The part model renders on the chassis's base bones (see AttachmentDef / AttachmentBinding); `tag`
// links it to the chassis attachment catalog. mass/health/reliability/tankSize contribute to the
// vehicle's final values (base + sum of equipped attachments). The remaining fields carry that
// part's PHYSICS attributes: wheels (maxLateralG / overcomingHeights / wheelRadius), engines
// (accelerationPhases / fuel / maxFuelConsumption), suspension (turnRadiusMultiplier / high-speed
// steering lock) and electronic devices (electronicStability - the drift slide-angle -> with-turn
// steering sensitivity curve).
// The modern drivetrain splits across three parts (see docs/powertrain.md): an engine carries `engine`
// (a torque curve), a transmission carries `gearbox` (ratios + shift points) and a turbocharger carries
// `turbo` (forced induction). Any of them absent means the vehicle keeps the legacy acceleration-phase
// behaviour; PackManager.resolve only builds a Powertrain when an engine AND a gearbox are both present.
// Turret/weapon parts additionally carry their `weapon` list (ammo + ballistic + heat spec, see
// WeaponDef), which drives the firing system (see VehicleWheelEntity.updateWeapons), and a `view` rig
// (see TurretView) that anchors a gunner's first/third-person camera to the turret. `crosshair` is the
// top-level `crosshair` texture RL drawn at the gunner's predicted impact point on the HUD (drawn verbatim
// when present - no vanilla fallback, so a bad path shows the missing-texture tile). Weapon parts may also
// declare how fast and how far their turret can traverse (`yawspeed` / `pitchspeed` / `yawlimits` /
// `pitchlimits`, see TurretTraverse) - absent means the turret snaps straight to the gunner's aim.
// model/texture are nullable - parts with visibility=false (e.g. an engine with no bone) need none.
public record PartAppearance(
        String partType,
        String id,
        @Nullable ResourceLocation model,
        @Nullable ResourceLocation texture,
        @Nullable ResourceLocation animation,
        List<String> bones,
        List<String> mirrorBones,
        @Nullable String tag,
        double mass,
        double health,
        double reliability,
        double maxLateralG,
        double overcomingHeights,
        double wheelRadius,
        List<AccelPhase> accelerationPhases,
        @Nullable EngineCurve engine,
        @Nullable Gearbox gearbox,
        @Nullable TurboSpec turbo,
        String fuel,
        double maxFuelConsumption,
        double turnRadiusMultiplier,
        @Nullable Double lockTriggerRatio,
        @Nullable Double lockMaxRatio,
        double tankSize,
        List<StabilityNode> electronicStability,
        List<String> recipe,
        List<WeaponDef> weapons,
        @Nullable TurretView view,
        @Nullable TurretView muzzle,
        @Nullable ResourceLocation crosshair,
        @Nullable TurretTraverse traverse,
        // MUTUAL pairing rule (see PartRequirement): `requirement` is the counterpart this part needs
        // in another slot, `condition` is what this part offers to such a requirement. A part with
        // neither pairs freely; a part with one only pairs with a part carrying the matching other.
        @Nullable PartRequirement requirement,
        String condition,
        // This PART's own `incompatible` list: tags it refuses to coexist with (e.g. an electric motor
        // against any forced-induction part). Distinct from the CHASSIS catalog's `incompatible`, which
        // is a rule about a SLOT rather than about a part. Empty = declares nothing.
        List<String> incompatible,
        // This PART's own OBBs (entity collision + damage detection, see ObbDef). HIGHEST priority:
        // when non-empty they replace the slot-level OBBs the chassis catalog declared for this tag
        // (e.g. a turret's own hull beats the chassis's generic turret box). Empty = fall back to the
        // slot's obbs, or to nothing.
        List<ObbDef> obbs) {

    // Localized display name: resolved from the pack's per-part localization file
    // (<pack>/assets/<ns>/lang/part/<id>.json, {langCode: name}) for the current game language.
    // Falls back to en_us, then the raw id.
    public Component displayName() {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        String name = PackManager.partLocalizedName(this.id, lang);
        return name != null ? Component.literal(name) : Component.literal(this.id);
    }
}
