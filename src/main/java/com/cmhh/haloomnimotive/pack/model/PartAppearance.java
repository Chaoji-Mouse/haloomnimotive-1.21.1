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
// part's PHYSICS attributes: wheels (maxLateralG / overcomingHeights), engines (accelerationPhases /
// fuel / maxFuelConsumption), suspension (turnRadiusMultiplier / high-speed steering lock) and
// electronic devices (electronicStability - the drift slide-angle -> with-turn steering sensitivity curve).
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
        List<AccelPhase> accelerationPhases,
        String fuel,
        double maxFuelConsumption,
        double turnRadiusMultiplier,
        @Nullable Double lockTriggerRatio,
        @Nullable Double lockMaxRatio,
        double tankSize,
        List<StabilityNode> electronicStability,
        List<String> recipe) {

    // Localized display name: resolved from the pack's per-part localization file
    // (<pack>/assets/<ns>/lang/part/<id>.json, {langCode: name}) for the current game language.
    // Falls back to en_us, then the raw id.
    public Component displayName() {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        String name = PackManager.partLocalizedName(this.id, lang);
        return name != null ? Component.literal(name) : Component.literal(this.id);
    }
}
