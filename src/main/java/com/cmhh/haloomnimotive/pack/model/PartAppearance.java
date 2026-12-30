package com.cmhh.haloomnimotive.pack.model;

import com.cmhh.haloomnimotive.pack.PackManager;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

// An attachment part from <pack>/data/attachments/<partType>/<id>.json (see docs/attachmentsdatasample.md).
// The part model renders on the chassis's base bones (see AttachmentDef / AttachmentBinding); `tag`
// links it to the chassis attachment catalog. mass/health/reliability/tankSize contribute to the
// vehicle's final values (base + sum of equipped attachments). The remaining fields carry that
        // part's PHYSICS attributes: wheels (longitudinalFriction / lateralFriction / overcomingHeights / wheelRadius), engines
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
// when present - no vanilla fallback, so a bad path shows the missing-texture tile), while
// `crosshairCenterDot` is the texture of the FIXED dot at the centre of the screen (what the gunner is
// actually aiming along, as opposed to where the round would land). Both are nullable and independent: a
// part may declare either, neither or both. Weapon parts may also
// declare how fast and how far their turret can traverse (`yawspeed` / `pitchspeed` / `yawlimits` /
// `pitchlimits`, see TurretTraverse) - absent means the turret snaps straight to the gunner's aim.
// model/texture are nullable - parts with visibility=false (e.g. an engine with no bone) need none.
// `sound` is likewise nullable: an ENGINE's audio block (loop folder + volume + rev knots), parsed into
// an EngineSoundSpec and resolved client-side by the engine sound system (docs/engine-sound.md).
public record PartAppearance(
        String partType,
        String id,
        @Nullable ResourceLocation model,
        @Nullable ResourceLocation texture,
        @Nullable ResourceLocation animation,
        // The part's optional `animation info` block: which clips stand for idle/fire/reload and which
        // aim axes this model follows. Never null - a part that authors no block gets
        // AnimationInfo.EMPTY (the historical hardcoded behaviour: clips "idle"/"fire"/"reload", both
        // axes granted). See AnimationInfo and docs/attachmentsdatasample.md.
        AnimationInfo animationInfo,
        // Optional design-desk icon: shown on this part's card and, when selected, in the desk's
        // top-right "selected modifications" strip. 118x66 transparent images work best for cards;
        // the strip scales whatever it gets to 18px high. Null = no icon.
        @Nullable ResourceLocation icon,
        List<String> bones,
        List<String> mirrorBones,
        @Nullable String tag,
        double mass,
        double health,
        double reliability,
        // `storage`: this part's own cargo hold, "" (none) / "mini" (9 slots) / "medium" (27, a chest) /
        // "large" (54, a large chest). Its contents live on the vehicle entity, not in the part data; the
        // GUI's 存储 page opens the vanilla container for the matching size.
        String storage,
        // `armor`: this part's protection PER FACE, in AV (1 AV = 50 mm, see ArmorSet / ArmorMath). It
        // sets both the damage multiplier for hits on the matching face of this part's OBBs (ap vs av)
        // and the maximum a single hit may take out of the part (`av * 10`); the overflow goes to the
        // hull. A missing block (or all-zero faces) = unarmoured: the part absorbs nothing, so hits on it
        // go straight to the hull. Never null.
        ArmorSet armor,
        // The `sound` block: this engine's audio (loop folder + master gain + per-layer rev knots). Null
        // when the part authors no audio - then it simply makes no engine noise. See EngineSoundSpec and
        // docs/engine-sound.md.
        @Nullable EngineSoundSpec sound,
        // A NON-engine part's `sound` block (one-shot folders + gain) - e.g. a WHEEL's tire audio, the
        // natural home for skid / brake / blowout noise. Null when the part authors none. See PartSoundSpec.
        @Nullable PartSoundSpec partSound,
        // Friction coefficients (docs/new-physics.md §14). WHEELED tyres: friction ELLIPSE with
        // `lateralFriction` (lateral semi-axis, typically slightly larger) and `longitudinalFriction`
        // (longitudinal semi-axis, default 0.8*lateral); cap = mu*N per axis. TRACKS: both are independent caps (longitudinal > lateral, so the
        // left/right drive differential can pivot in place). 0 = not authored -> PackManager defaults
        // lateral = 1.0, longitudinal = 0.8*lateral (tyres) / 1.6*lateral (tracks).
        double longitudinalFriction,
        double lateralFriction,
        double overcomingHeights,
        double wheelRadius,
        List<AccelPhase> accelerationPhases,
        @Nullable EngineCurve engine,
        @Nullable Gearbox gearbox,
        @Nullable TurboSpec turbo,
        String fuel,
        double maxFuelConsumption,
        // Cranking time in TICKS before this part's engine will run (`startup time`; 0 = instant). Only an
        // engine authors one. Aggregated as the MAXIMUM across equipped parts, so a second engine cannot
        // shorten a slow one's crank.
        int startupTicks,
        double turnRadiusMultiplier,
        @Nullable Double lockTriggerRatio,
        @Nullable Double lockMaxRatio,
        double tankSize,
        List<StabilityNode> electronicStability,
        // "steer with view": true makes this equipped part switch the DRIVER's steering from WASD (A/D yaw)
        // to the driver's LOOK direction (Halo-style: the hull turns toward where the camera points; A/D are
        // ignored, W = throttle, S = brake/reverse with the nose still facing the view). Only electronic
        // devices author it. Absent/false = the classic keyboard steering. See docs/new-physics.md §13.
        boolean steerWithView,
        List<String> recipe,
        List<WeaponDef> weapons,
        @Nullable TurretView view,
        @Nullable TurretView muzzle,
        @Nullable ResourceLocation crosshair,
        // The FIXED centre reticle's texture (`crosshair center dot`), drawn at screen centre for the gunner
        // in both POVs. Null = fall back to the mod's own generic dot (see HaloOmniMotiveClient), so a part
        // that does not care keeps the old look. Drawn verbatim at its own size.
        @Nullable ResourceLocation crosshairCenterDot,
        // The reticle as a SPREADING ring around the screen centre (`crosshair` authored as an object). Null when
        // the part uses the legacy single-texture form or has no reticle at all.
        CrosshairDef crosshairDef,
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
        // The CHILD attachment catalog this part offers while mounted: tag -> slot definition (e.g. a
        // turret mount's "medium weapon" slot, bound to a bone in this part's own model). Never null;
        // empty = this part is a leaf. PackManager.resolve walks this tree child-first, so a weapon
        // mounted here contributes its own data (weapons/view/muzzle/traverse) and inherits whatever
        // it leaves unset from the mount/chassis layers (see WeaponMount).
        Map<String, AttachmentDef> attachments,
        // This PART's own OBBs (entity collision + damage detection, see ObbDef). HIGHEST priority:
        // when non-empty they replace the slot-level OBBs the chassis catalog declared for this tag
        // (e.g. a turret's own hull beats the chassis's generic turret box). Empty = fall back to the
        // slot's obbs, or to nothing.
        List<ObbDef> obbs,
        // Raw `view` object, kept so a child part can inherit the parent's view FIELD BY FIELD (position
        // from the mount, zoom/cover from the child, ...). Null = this part authored no view.
        @Nullable JsonObject viewJson) {

    // Localized display name: resolved from the pack's per-part localization file
    // (<pack>/assets/<ns>/lang/part/<id>.json, {langCode: name}) for the current game language.
    // Falls back to en_us, then the raw id.
    public Component displayName() {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        String name = PackManager.partLocalizedName(this.id, lang);
        return name != null ? Component.literal(name) : Component.literal(this.id);
    }
}
