package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.menu.DesignDeskMenu;
import com.cmhh.haloomnimotive.network.GenerateBlueprintPayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.AccelPhase;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.GradePhysics;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.Powertrain;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Design desk GUI: a full design flow. Pick a chassis type and chassis (right column, ↑/↓ vertical
// controls) -> cycle the tags (row 1 "《 标签 》") -> pick a part per tag (row 2 "《 配件 》") -> the
// 3D vehicle model fills the whole GUI as the bottom-layer background and follows the design ->
// "生成设计" writes a blueprint. The whole design state is client-side; only the final blueprint
// generation is sent to the server (GenerateBlueprintPayload). Flat text UI: no button textures, no
// panel backdrops - the model shows through everywhere.
public class DesignDeskScreen extends AbstractContainerScreen<DesignDeskMenu> {
    private static final int SCALE = 2;
    private static final int BG_W = 170, BG_H = 128; // logical canvas (x 0..169, y 0..127)

    // Panel regions (logical px, right/bottom exclusive).
    private static final int INFO_X0 = 0,   INFO_X1 = 50,  INFO_Y0 = 0,  INFO_Y1 = 97;   // text info column
    private static final int MODEL_X0 = 50, MODEL_X1 = 143, MODEL_Y0 = 0, MODEL_Y1 = 97; // model interaction region
    private static final int CHASSIS_X0 = 143, CHASSIS_X1 = 170, CHASSIS_Y0 = 0, CHASSIS_Y1 = 97; // chassis column
    private static final int PARTS_X0 = 0,  PARTS_X1 = 170, PARTS_Y0 = 97, PARTS_Y1 = 128; // parts bar

    // Button geometry (logical px).
    private static final int SHORT_W = 10, SHORT_H = 9;
    private static final int GAP = 2; // gap between a button and its adjacent text (logical px)

    // Parts bar: two rows, one tag at a time.
    private static final int PARTS_CENTER_X = (PARTS_X0 + PARTS_X1) / 2;
    private static final int PARTS_ROW1_Y = 100; // tag row
    private static final int PARTS_ROW2_Y = 113; // part row

    // Chassis column: two side-by-side vertical controls [↑ text ↓] - chassis type on the left,
    // chassis on the right.
    private static final int TYPE_X0 = CHASSIS_X0, TYPE_X1 = (CHASSIS_X0 + CHASSIS_X1) / 2;
    private static final int NAME_X0 = TYPE_X1, NAME_X1 = CHASSIS_X1;
    private static final int CHASSIS_UP_Y = 0;

    // "Generate design" button: centered just above the parts bar.
    private static final int GEN_Y = 88;

    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_RED = 0xFFFF5555;
    private static final int TEXT_YELLOW = 0xFFFFFF55;
    private static final int BUTTON_FILL = 0x80101010; // flat plate so the glyphs read over the model

    private static final Component ARROW_LEFT = Component.literal("←");
    private static final Component ARROW_RIGHT = Component.literal("→");
    private static final Component ARROW_UP = Component.literal("↑");
    private static final Component ARROW_DOWN = Component.literal("↓");

    private enum BtnAction { CYCLE_TYPE, CYCLE_CHASSIS, CYCLE_TAG, CYCLE_PART, GENERATE }

    // Typed button; x/y/w/h are absolute screen pixels so hit-testing needs no scale conversion.
    private record DesignButton(BtnAction action, int delta, int x, int y, int w, int h) {
    }

    private final ModelViewport deskViewport = new ModelViewport();        // workbench preview (no chassis available)
    private final VehicleViewport vehicleViewport = new VehicleViewport(); // vehicle preview (design follows)

    // Design state (client-side).
    private List<BaseVehicleData> bases = new ArrayList<>();
    private final List<String> physicsTypes = new ArrayList<>(); // distinct chassis physics, in first-seen order
    private int currentTypeIndex;
    private List<BaseVehicleData> typeBases = new ArrayList<>(); // bases of the currently picked type
    private String selectedChassis; // null = no chassis available
    private int currentChassisIndex; // index into `typeBases`
    private int currentTagIndex;     // index of the currently edited tag in `tags`
    private final List<String> tags = new ArrayList<>();
    private final Map<String, String> selection = new LinkedHashMap<>(); // tag -> selected part id ("" = none)
    // Tags whose selected part fails the mutual requirement/condition rule (PackManager). Cached with
    // the other design caches; see unsatisfiedTags().
    private Set<String> cachedUnsatisfiedTags;
    // Tags whose selected part declares the part-level `incompatible` against another selected part.
    private Set<String> cachedIncompatibleTags;

    // Button rects for the current frame (rebuilt in renderBg, used by mouse hit-testing).
    private final List<DesignButton> buttons = new ArrayList<>();
    // Screen-pixel bounds of the part-name label drawn this frame (w == 0 = not drawn), for the hover
    // tooltip that explains a part-level incompatibility.
    private int partNameX, partNameY, partNameW, partNameH;

    // The held blueprint's design is loaded on first open only (not on resize).
    private boolean blueprintLoaded;

    // Data caches, cleared whenever the design state changes.
    private List<PartAppearance> cachedTagParts;
    private List<String> cachedTagOpts;
    private Map<String, String> cachedDesignParts;
    private ResolvedVehicle cachedResolved;
    private List<Component> cachedSummary;

    public DesignDeskScreen(DesignDeskMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = BG_W * SCALE;
        this.imageHeight = BG_H * SCALE;
        this.bases = new ArrayList<>(PackManager.allBases());
    }

    @Override
    public void init() {
        super.init();
        if (this.bases.isEmpty()) {
            this.bases = new ArrayList<>(PackManager.allBases());
        }
        rebuildTypeState();
        if (this.selectedChassis == null && !this.typeBases.isEmpty()) {
            selectChassis(0);
        }
        if (!this.blueprintLoaded) {
            this.blueprintLoaded = true;
            loadBlueprintDesign();
        }
    }

    // The desk only opens with a blueprint in hand - if it is a written blueprint, load its design
    // (chassis + parts) into the design state so the player can review/modify it.
    private void loadBlueprintDesign() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.is(HaloOmniMotive.BLUE_PRINT.get())) {
            held = player.getOffhandItem();
            if (!held.is(HaloOmniMotive.BLUE_PRINT.get())) {
                return;
            }
        }
        if (!BlueprintItem.isWritten(held)) {
            return; // blank blueprint - start a fresh design
        }
        String vehicleId = BlueprintItem.getVehicleId(held);
        BaseVehicleData target = PackManager.getBase(vehicleId);
        if (target == null) {
            return;
        }
        // Switch to the blueprint's physics type (if needed), then its chassis.
        int typeIndex = this.physicsTypes.indexOf(target.physics());
        if (typeIndex >= 0 && typeIndex != this.currentTypeIndex) {
            this.currentTypeIndex = typeIndex;
            rebuildTypeState();
        }
        int chassisIndex = -1;
        for (int i = 0; i < this.typeBases.size(); i++) {
            if (this.typeBases.get(i).id().equals(vehicleId)) {
                chassisIndex = i;
                break;
            }
        }
        if (chassisIndex < 0) {
            return;
        }
        selectChassis(chassisIndex);
        // Apply the blueprint's equipped parts ({partType: partId}) onto the matching tags.
        Map<String, String> parts = BlueprintItem.getParts(held);
        for (Map.Entry<String, String> e : parts.entrySet()) {
            String partType = e.getKey();
            String partId = e.getValue();
            for (String tag : this.tags) {
                for (PartAppearance app : PackManager.partsForTag(tag)) {
                    if (app.partType().equals(partType) && app.id().equals(partId)) {
                        this.selection.put(tag, partId);
                        break;
                    }
                }
            }
        }
        markDataDirty();
        this.vehicleViewport.updateParts(designParts());
    }

    // --- Design helpers ---

    // Rebuild the distinct physics types and the chassis list of the currently picked type.
    private void rebuildTypeState() {
        this.physicsTypes.clear();
        for (BaseVehicleData b : this.bases) {
            if (!this.physicsTypes.contains(b.physics())) {
                this.physicsTypes.add(b.physics());
            }
        }
        if (this.currentTypeIndex >= this.physicsTypes.size()) {
            this.currentTypeIndex = 0;
        }
        this.typeBases.clear();
        if (!this.physicsTypes.isEmpty()) {
            String type = this.physicsTypes.get(this.currentTypeIndex);
            for (BaseVehicleData b : this.bases) {
                if (b.physics().equals(type)) {
                    this.typeBases.add(b);
                }
            }
        }
    }

    private String currentPhysicsType() {
        return this.physicsTypes.isEmpty() ? null : this.physicsTypes.get(this.currentTypeIndex);
    }

    private BaseVehicleData selectedBase() {
        return selectedChassis == null ? null : PackManager.getBase(selectedChassis);
    }

    private String currentTag() {
        if (this.tags.isEmpty()) {
            return null;
        }
        int idx = this.currentTagIndex % this.tags.size();
        if (idx < 0) {
            idx += this.tags.size();
        }
        return this.tags.get(idx);
    }

    // The parts offered by the currently edited tag (PartAppearance list, cached).
    private List<PartAppearance> currentTagParts() {
        if (this.cachedTagParts == null) {
            String tag = currentTag();
            this.cachedTagParts = tag == null ? List.of() : PackManager.partsForTag(tag);
        }
        return this.cachedTagParts;
    }

    // A tag's selectable options: ["none", part0, part1, ...] (cached).
    private List<String> currentTagOptions() {
        if (this.cachedTagOpts == null) {
            List<String> opts = new ArrayList<>();
            opts.add("");
            for (PartAppearance app : currentTagParts()) {
                opts.add(app.id());
            }
            this.cachedTagOpts = opts;
        }
        return this.cachedTagOpts;
    }

    // Display name of the currently selected part for the edited tag, or "空" if none.
    private Component currentPartName() {
        String tag = currentTag();
        if (tag == null) {
            return Component.literal("");
        }
        String sel = this.selection.getOrDefault(tag, "");
        if (sel.isEmpty()) {
            return Component.translatable("haloomnimotive.design.empty");
        }
        for (PartAppearance app : currentTagParts()) {
            if (app.id().equals(sel)) {
                return app.displayName();
            }
        }
        return Component.literal(sel);
    }

    // The design's parts map {partType: appearanceId} for all non-"none" selections (cached).
    private Map<String, String> designParts() {
        if (this.cachedDesignParts == null) {
            Map<String, String> parts = new LinkedHashMap<>();
            if (this.selectedChassis != null) {
                for (Map.Entry<String, String> e : this.selection.entrySet()) {
                    String id = e.getValue();
                    if (id == null || id.isEmpty()) {
                        continue;
                    }
                    for (PartAppearance app : PackManager.partsForTag(e.getKey())) {
                        if (app.id().equals(id)) {
                            parts.put(app.partType(), app.id());
                            break;
                        }
                    }
                }
            }
            this.cachedDesignParts = parts;
        }
        return this.cachedDesignParts;
    }

    // The resolved final vehicle for the current design (cached).
    private ResolvedVehicle resolveCurrent() {
        if (this.cachedResolved == null && this.selectedChassis != null) {
            this.cachedResolved = PackManager.resolve(this.selectedChassis, designParts());
        }
        return this.cachedResolved;
    }

    // The selected part's display name (localized via the part's pack localization file).
    private Component partDisplayName(String tag, String sel) {
        for (PartAppearance app : PackManager.partsForTag(tag)) {
            if (app.id().equals(sel)) {
                return app.displayName();
            }
        }
        return Component.literal(sel);
    }

    // Red: a required tag still on "none", a selected part conflicting with another selected tag, or a
    // selected part whose requirement/condition is not answered by the rest of the design (see
    // PackManager.requirementSatisfied - e.g. an electric motor that has no matching transmission).
    private boolean isTagRed(String tag) {
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return false;
        }
        String sel = this.selection.getOrDefault(tag, "");
        AttachmentDef def = base.attachments().get(tag);
        if (def != null && !def.nonessential() && sel.isEmpty()) {
            return true;
        }
        if (!sel.isEmpty()) {
            for (Map.Entry<String, String> e : this.selection.entrySet()) {
                if (e.getKey().equals(tag) || e.getValue().isEmpty()) {
                    continue;
                }
                if (PackManager.tagsConflict(base, tag, e.getKey())) {
                    return true;
                }
            }
            if (unsatisfiedTags().contains(tag)) {
                return true; // requirement/condition pairing not answered by the current design
            }
            if (incompatibleTags().contains(tag)) {
                return true; // this part declares another selected part incompatible
            }
        }
        return false;
    }

    private boolean noRed() {
        for (String tag : this.tags) {
            if (isTagRed(tag)) {
                return false;
            }
        }
        return true;
    }

    private boolean hasBlankBlueprint() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        return player.getInventory().hasAnyMatching(s -> s.is(HaloOmniMotive.BLUE_PRINT.get()) && !BlueprintItem.isWritten(s));
    }

    private boolean isCreative() {
        Player player = Minecraft.getInstance().player;
        return player != null && player.getAbilities().instabuild;
    }

    // The generate button works without a blank blueprint in creative mode.
    private boolean generateEnabled() {
        return noRed() && (isCreative() || hasBlankBlueprint());
    }

    // --- State changes ---

    private void markDataDirty() {
        this.cachedTagParts = null;
        this.cachedTagOpts = null;
        this.cachedDesignParts = null;
        this.cachedResolved = null;
        this.cachedSummary = null;
        this.cachedUnsatisfiedTags = null;
        this.cachedIncompatibleTags = null;
    }

    // Tags whose SELECTED part refuses another SELECTED part by tag (PartAppearance.incompatible, e.g.
    // the electric motor against any forced-induction part). The part-level counterpart of
    // PackManager.tagsConflict, which is the chassis catalog's per-slot rule.
    private Set<String> incompatibleTags() {
        if (this.cachedIncompatibleTags == null) {
            this.cachedIncompatibleTags = PackManager.incompatiblePartTags(this.selection);
        }
        return this.cachedIncompatibleTags;
    }

    // Tags whose SELECTED part has an unanswered requirement/condition - the desk paints those rows red
    // and blocks generation, the same way it treats a missing required part or an `incompatible` clash.
    private Set<String> unsatisfiedTags() {
        if (this.cachedUnsatisfiedTags == null) {
            this.cachedUnsatisfiedTags = PackManager.unsatisfiedRequirementTags(this.selection);
        }
        return this.cachedUnsatisfiedTags;
    }

    private void selectChassis(int index) {
        this.currentChassisIndex = index;
        this.selectedChassis = this.typeBases.get(index).id();
        this.selection.clear();
        this.tags.clear();
        this.currentTagIndex = 0;
        BaseVehicleData base = PackManager.getBase(this.selectedChassis);
        if (base != null) {
            this.tags.addAll(base.attachments().keySet());
            for (String tag : this.tags) {
                this.selection.put(tag, "");
            }
        }
        this.vehicleViewport.setVehicle(this.selectedChassis, Map.of());
        markDataDirty();
    }

    // Switch the chassis physics type (↑/↓); resets to the first chassis of the new type.
    private void cycleType(int delta) {
        if (this.physicsTypes.isEmpty()) {
            return;
        }
        this.currentTypeIndex = (this.currentTypeIndex + delta + this.physicsTypes.size()) % this.physicsTypes.size();
        rebuildTypeState();
        if (!this.typeBases.isEmpty()) {
            selectChassis(0);
        } else {
            this.selectedChassis = null;
            this.currentChassisIndex = 0;
            this.tags.clear();
            this.selection.clear();
            this.currentTagIndex = 0;
            markDataDirty();
        }
    }

    private void cycleChassis(int delta) {
        if (this.typeBases.isEmpty()) {
            return;
        }
        selectChassis((this.currentChassisIndex + delta + this.typeBases.size()) % this.typeBases.size());
    }

    private void cycleTagLabel(int delta) {
        if (this.tags.isEmpty()) {
            return;
        }
        this.currentTagIndex = (this.currentTagIndex + delta + this.tags.size()) % this.tags.size();
        this.cachedTagParts = null;
        this.cachedTagOpts = null;
        // Move the camera to the selected attachment's bones (camera - bone - rotation center).
        this.vehicleViewport.focusTag(selectedBase(), currentTag());
    }

    private void cyclePart(int delta) {
        String tag = currentTag();
        if (tag == null) {
            return;
        }
        List<String> options = currentTagOptions();
        if (options.size() <= 1) {
            return;
        }
        String current = this.selection.getOrDefault(tag, "");
        int index = options.indexOf(current);
        if (index < 0) {
            index = 0;
        }
        index = (index + delta + options.size()) % options.size();
        this.selection.put(tag, options.get(index));
        this.cachedDesignParts = null;
        this.cachedResolved = null;
        this.cachedSummary = null;
        this.cachedUnsatisfiedTags = null;
        this.cachedIncompatibleTags = null;
        this.vehicleViewport.updateParts(designParts());
    }

    private void generateBlueprint() {
        if (this.selectedChassis == null || !generateEnabled()) {
            return;
        }
        PacketDistributor.sendToServer(new GenerateBlueprintPayload(this.selectedChassis, designParts()));
    }

    private void handleButton(DesignButton b) {
        switch (b.action()) {
            case CYCLE_TYPE -> cycleType(b.delta());
            case CYCLE_CHASSIS -> cycleChassis(b.delta());
            case CYCLE_TAG -> cycleTagLabel(b.delta());
            case CYCLE_PART -> cyclePart(b.delta());
            case GENERATE -> generateBlueprint();
        }
    }

    // --- Rendering ---

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        this.buttons.clear();
        this.partNameW = 0;

        // The 3D model (workbench, or the live vehicle when a chassis is picked) is the bottom layer
        // / background; the panels are flat text over it, no backdrop fills.
        GuiViewport viewport = selectedChassis == null ? this.deskViewport : this.vehicleViewport;
        viewport.render(gg, px(0), py(0), px(BG_W), py(BG_H), partialTick);

        drawInfoArea(gg);
        drawChassisArea(gg);
        drawPartsArea(gg);
        drawGenerateButton(gg);
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // All text is drawn inside renderBg (it needs the button rects and the scissor state).
    }

    // Left info column: the design summary, wrapped to the column width.
    private void drawInfoArea(GuiGraphics gg) {
        int x0 = px(INFO_X0), y0 = py(INFO_Y0);
        int x1 = px(INFO_X1), y1 = py(INFO_Y1);
        gg.enableScissor(x0, y0, x1, y1);
        if (selectedChassis == null) {
            Component prompt = Component.translatable("haloomnimotive.design.choose_chassis");
            gg.drawString(this.font, prompt, x0 + (x1 - x0 - this.font.width(prompt)) / 2, y0 + 8, TEXT_WHITE);
        } else {
            // The column is wide enough that each summary line fits unwrapped (clipped if not).
            int cursorY = y0 + 4;
            for (Component line : summaryLines()) {
                if (cursorY + this.font.lineHeight > y1) {
                    break;
                }
                gg.drawString(this.font, line, x0 + 2, cursorY, TEXT_WHITE);
                cursorY += this.font.lineHeight;
            }
            // Last line(s) (yellow): required tags that are still empty, e.g. "缺失必要配件：引擎",
            // auto-wrapped to the column width.
            Component missing = missingRequiredText();
            if (missing != null) {
                for (Component piece : wrap(missing.getString(), x1 - x0 - 4)) {
                    if (cursorY + this.font.lineHeight > y1) {
                        break;
                    }
                    gg.drawString(this.font, piece, x0 + 2, cursorY, TEXT_YELLOW);
                    cursorY += this.font.lineHeight;
                }
            }
        }
        gg.disableScissor();
    }

    // "缺失必要配件：引擎、悬挂" - null when every required tag has a selection.
    private Component missingRequiredText() {
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return null;
        }
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> e : this.selection.entrySet()) {
            String sel = e.getValue();
            AttachmentDef def = base.attachments().get(e.getKey());
            if (def != null && !def.nonessential() && (sel == null || sel.isEmpty())) {
                missing.add(Component.translatableWithFallback("haloomnimotive.tag." + e.getKey(), e.getKey()).getString());
            }
        }
        if (missing.isEmpty()) {
            return null;
        }
        return Component.translatable("haloomnimotive.design.missing")
                .copy().append(Component.literal(String.join("、", missing)));
    }

    // The five summary lines, copied from the old design (chassis / engine / speed / weight / reliability).
    private List<Component> summaryLines() {
        if (this.cachedSummary == null) {
            this.cachedSummary = buildSummaryLines();
        }
        return this.cachedSummary;
    }

    private List<Component> buildSummaryLines() {
        List<Component> lines = new ArrayList<>();
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return lines;
        }
        var resolved = resolveCurrent();
        String engineSel = this.selection.getOrDefault("car engine", "");
        Component engineName = engineSel.isEmpty()
                ? Component.translatable("haloomnimotive.part.none")
                : partDisplayName("car engine", engineSel);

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
                    .append(Component.translatable("haloomnimotive.tag.car engine")));
        }

        // 极速: "极速 120km/h" (机密 when the engine doesn't cap the speed).
        // With a geared drivetrain the top speed is ALWAYS defined (top gear at redline), so the "机密"
        // rule - which exists to hide a curve that never reaches zero acceleration - only applies to the
        // legacy acceleration-phase path (docs/powertrain.md §7.3).
        Powertrain powertrain = resolved == null ? null : resolved.powertrain();
        boolean engineCapsSpeed = resolved != null && !resolved.accelerationPhases().isEmpty()
                && resolved.accelerationPhases().get(resolved.accelerationPhases().size() - 1).acceleration() == 0.0;
        String speed;
        if (engineSel.isEmpty() || resolved == null || (powertrain == null && !engineCapsSpeed)) {
            speed = Component.translatable("haloomnimotive.design.speed_secret").getString();
        } else {
            speed = (int) Math.round(resolved.maxSpeed() * 3.6) + "km/h";
        }
        lines.add(Component.translatable("haloomnimotive.design.speed").copy().append(" ").append(Component.literal(speed)));

        // 0-100 加速: "0-100km/h 5s" (— when unreachable).
        // Drivetrain: replay the real model (gear shifts, boost lag, F/m) through the shared Powertrain,
        // so this number matches what the vehicle actually does. Legacy: the old curve integrator.
        String accel;
        if (engineSel.isEmpty() || resolved == null) {
            accel = Component.translatable("haloomnimotive.design.speed_secret").getString();
        } else {
            double t = powertrain != null
                    ? powertrain.timeToSpeed(100.0 / 3.6, resolved.mass())
                    : timeToSpeedKmh(resolved.accelerationPhases(), 100.0);
            accel = t < 0.0 ? "-" : (int) Math.round(t) + "s";
        }
        lines.add(Component.translatable("haloomnimotive.design.accel").copy().append(" ").append(Component.literal(accel)));

        // 重量: "重量 2345kg"
        lines.add(Component.translatable("haloomnimotive.design.weight").copy().append(" ")
                .append(Component.literal((resolved == null ? 0 : (int) Math.round(resolved.mass())) + "kg")));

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

        // 爬坡极限: "爬坡极限 39°" - the steepest grade the tires can hold at all. This is tan(theta) = mu
        // with mu the tire's `maximum lateral g`, so it is a property of the fitted tire and NOT a
        // separately authored number (see GradePhysics). Classified when no tire defines grip, which is
        // the same condition as the climb height above.
        boolean hasGrip = resolved != null && resolved.equippedParts().values().stream()
                .anyMatch(app -> app.maxLateralG() > 0);
        if (resolved == null || !hasGrip) {
            lines.add(Component.translatable("haloomnimotive.design.grade").copy().append(" ")
                    .append(Component.translatable("haloomnimotive.design.speed_secret")));
        } else {
            lines.add(Component.translatable("haloomnimotive.design.grade").copy().append(" ")
                    .append(Component.literal(
                            (int) Math.round(GradePhysics.climbableGradeDeg(resolved.maxLateralG())) + "°")));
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

    // Right chassis column: two side-by-side vertical controls [↑ text ↓] - the chassis type (left)
    // and the chassis (right), each clipping its text to its own half of the column.
    private void drawChassisArea(GuiGraphics gg) {
        if (selectedChassis == null) {
            return;
        }
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return;
        }
        int btnW = SHORT_W * SCALE, btnH = SHORT_H * SCALE, gap = GAP * SCALE;
        int startY = py(CHASSIS_UP_Y);

        // Type control (left half): switches the chassis physics type, e.g. "轮式".
        String type = currentPhysicsType();
        Component typeLabel = type == null
                ? Component.literal("?")
                : Component.translatableWithFallback("haloomnimotive.physics." + type, type);
        drawVerticalControl(gg, BtnAction.CYCLE_TYPE, typeLabel, TYPE_X0, TYPE_X1, btnW, btnH, gap, startY);

        // Chassis control (right half): switches the chassis, e.g. "M12 疣猪号".
        Component nameLabel = Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id());
        drawVerticalControl(gg, BtnAction.CYCLE_CHASSIS, nameLabel, NAME_X0, NAME_X1, btnW, btnH, gap, startY);
    }

    // Draws one vertical control [↑ text ↓] inside the column half [x0,x1), starting at startY.
    private void drawVerticalControl(GuiGraphics gg, BtnAction action, Component label,
                                     int x0, int x1, int btnW, int btnH, int gap, int startY) {
        int colCenter = px((x0 + x1) / 2);
        int btnX = colCenter - btnW / 2;

        DesignButton up = new DesignButton(action, -1, btnX, startY, btnW, btnH);
        this.buttons.add(up);
        drawFlatButton(gg, up);
        drawCentered(gg, ARROW_UP, up.x(), up.y(), up.w(), up.h(), TEXT_WHITE);

        // Label below the ↑ button, drawn vertically (one character per line) in the half's width.
        int textX = px(x0) + 1;
        int textW = px(x1) - textX - 1;
        gg.enableScissor(px(x0), py(CHASSIS_Y0), px(x1), py(CHASSIS_Y1));
        int cursorY = startY + btnH + gap;
        for (char c : label.getString().toCharArray()) {
            String ch = String.valueOf(c);
            gg.drawString(this.font, ch, textX + (textW - this.font.width(ch)) / 2, cursorY, TEXT_WHITE);
            cursorY += this.font.lineHeight;
        }
        gg.disableScissor();

        // ↓ below the label (dynamic), clamped into the column.
        int downY = Math.min(cursorY + gap, py(CHASSIS_Y1) - btnH);
        DesignButton down = new DesignButton(action, +1, btnX, downY, btnW, btnH);
        this.buttons.add(down);
        drawFlatButton(gg, down);
        drawCentered(gg, ARROW_DOWN, down.x(), down.y(), down.w(), down.h(), TEXT_WHITE);
    }

    // Bottom parts bar: one 2-row block for the edited tag - row1 [《 tag 》], row2 [《 part 》].
    // Text centered, the 《》 buttons hug the text and move with its width.
    private void drawPartsArea(GuiGraphics gg) {
        String tag = currentTag();
        if (tag == null) {
            return;
        }
        int color = isTagRed(tag) ? TEXT_RED : TEXT_WHITE;
        drawPartsRow(gg, BtnAction.CYCLE_TAG,
                Component.translatableWithFallback("haloomnimotive.tag." + tag, tag), PARTS_ROW1_Y, color);
        drawPartsRow(gg, BtnAction.CYCLE_PART, currentPartName(), PARTS_ROW2_Y, color);
    }

    private void drawPartsRow(GuiGraphics gg, BtnAction action, Component label, int rowY, int color) {
        int btnW = SHORT_W * SCALE, btnH = SHORT_H * SCALE, gap = GAP * SCALE;
        int textW = this.font.width(label);
        int groupW = btnW * 2 + textW + gap * 2; // [《][text][》]
        int areaL = px(PARTS_X0), areaR = px(PARTS_X1);
        int center = px(PARTS_CENTER_X);
        int groupL = Math.max(areaL, Math.min(center - groupW / 2, areaR - groupW)); // clamp into the bar
        int y = py(rowY);

        DesignButton left = new DesignButton(action, -1, groupL, y, btnW, btnH);
        DesignButton right = new DesignButton(action, +1, groupL + btnW + gap + textW + gap, y, btnW, btnH);
        this.buttons.add(left);
        this.buttons.add(right);

        drawFlatButton(gg, left);
        drawFlatButton(gg, right);
        drawCentered(gg, ARROW_LEFT, left.x(), left.y(), left.w(), left.h(), TEXT_WHITE);
        drawCentered(gg, ARROW_RIGHT, right.x(), right.y(), right.w(), right.h(), TEXT_WHITE);
        gg.drawString(this.font, label, groupL + btnW + gap, y + (btnH - this.font.lineHeight) / 2, color);
        if (action == BtnAction.CYCLE_PART) {
            // Remember where the part name sits so render() can offer a hover tooltip on it.
            this.partNameX = groupL + btnW + gap;
            this.partNameY = y;
            this.partNameW = textW;
            this.partNameH = btnH;
        }
    }

    // Generate button, centered just above the parts bar - hidden until the design can actually be
    // generated (no missing/conflicting parts and a blank blueprint, or creative mode).
    private void drawGenerateButton(GuiGraphics gg) {
        if (selectedChassis == null || !generateEnabled()) {
            return;
        }
        Component label = Component.translatable("haloomnimotive.design.generate");
        int btnH = SHORT_H * SCALE, gap = GAP * SCALE;
        int genW = this.font.width(label) + gap * 2;
        int genX = px(PARTS_CENTER_X) - genW / 2;
        int genY = py(GEN_Y);

        DesignButton gen = new DesignButton(BtnAction.GENERATE, 0, genX, genY, genW, btnH);
        this.buttons.add(gen);
        drawFlatButton(gg, gen);
        drawCentered(gg, label, gen.x(), gen.y(), gen.w(), gen.h(), TEXT_WHITE);
    }

    // A flat plate (no texture) so the button glyph/label reads over the model.
    private void drawFlatButton(GuiGraphics gg, DesignButton b) {
        gg.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), BUTTON_FILL);
    }

    private void drawCentered(GuiGraphics gg, Component text, int x, int y, int w, int h, int color) {
        gg.drawString(this.font, text, x + (w - this.font.width(text)) / 2, y + (h - this.font.lineHeight) / 2, color);
    }

    // Wraps a string to the given max width (pixels), breaking at any character - the same approach
    // as LatheScreen. Works for both Latin and CJK; returns plain Components for drawing.
    private List<Component> wrap(String text, int maxWidth) {
        List<Component> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (char c : text.toCharArray()) {
            String candidate = cur.toString() + c;
            if (this.font.width(candidate) > maxWidth && !cur.isEmpty()) {
                lines.add(Component.literal(cur.toString()));
                cur = new StringBuilder().append(c);
            } else {
                cur.append(c);
            }
        }
        if (!cur.isEmpty()) {
            lines.add(Component.literal(cur.toString()));
        }
        return lines;
    }

    // --- Tooltips ---

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);

        // The chassis name may be clipped in the narrow column - show it on hover when that happens.
        if (chassisNameClipped() && inChassisColumn(mouseX, mouseY)) {
            BaseVehicleData base = selectedBase();
            if (base != null) {
                gg.renderTooltip(this.font,
                        Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id()), mouseX, mouseY);
            }
        }

        // Hovering the selected part's NAME spells out what it clashes with - the row is red either way,
        // this says why. Only SELECTED parts count: an `incompatible` tag nothing is equipped under is
        // not a conflict (and does not turn the row red either).
        if (this.partNameW > 0 && mouseX >= this.partNameX && mouseX < this.partNameX + this.partNameW
                && mouseY >= this.partNameY && mouseY < this.partNameY + this.partNameH) {
            Set<String> clashes = conflictingTags(currentTag());
            if (!clashes.isEmpty()) {
                gg.renderTooltip(this.font,
                        Component.translatable("haloomnimotive.design.incompatible", String.join("、", clashes)),
                        mouseX, mouseY);
            }
        }
    }

    // Tags of the parts SELECTED in this design that clash with the part selected under `tag` - either
    // direction of the part-level `incompatible`, or the chassis catalog's per-slot rule. Only SELECTED
    // parts count: an `incompatible` tag nothing is equipped under is not a conflict, and does not turn
    // the row red either (isTagRed uses the same conditions). Reported as TAGS, matching the values the
    // data itself declares.
    private Set<String> conflictingTags(String tag) {
        BaseVehicleData base = selectedBase();
        if (base == null || tag == null) {
            return Set.of();
        }
        Map<String, PartAppearance> parts = PackManager.selectedParts(this.selection);
        PartAppearance mine = parts.get(tag);
        if (mine == null) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, PartAppearance> e : parts.entrySet()) {
            if (e.getKey().equals(tag)) {
                continue;
            }
            PartAppearance other = e.getValue();
            if (other.tag() == null) {
                continue;
            }
            boolean partRule = (mine.incompatible() != null && mine.incompatible().contains(other.tag()))
                    || (other.incompatible() != null
                            && other.incompatible().contains(mine.tag()));
            if (partRule || PackManager.tagsConflict(base, tag, e.getKey())) {
                out.add(other.tag());
            }
        }
        return out;
    }

    private boolean chassisNameClipped() {
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return false;
        }
        Component name = Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id());
        return this.font.width(name) > (NAME_X1 - NAME_X0) * SCALE - 2;
    }

    private boolean inChassisColumn(double x, double y) {
        return x >= px(CHASSIS_X0) && x < px(CHASSIS_X1) && y >= py(CHASSIS_Y0) && y < py(CHASSIS_Y1);
    }

    // --- Mouse ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (DesignButton b : this.buttons) {
            if (mouseX >= b.x() && mouseX < b.x() + b.w() && mouseY >= b.y() && mouseY < b.y() + b.h()) {
                handleButton(b);
                return true;
            }
        }
        GuiViewport viewport = selectedChassis == null ? this.deskViewport : this.vehicleViewport;
        if (viewport.mouseClicked(px(MODEL_X0), py(MODEL_Y0), px(MODEL_X1), py(MODEL_Y1), mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        GuiViewport viewport = selectedChassis == null ? this.deskViewport : this.vehicleViewport;
        if (viewport.mouseDragged(px(MODEL_X0), py(MODEL_Y0), px(MODEL_X1), py(MODEL_Y1), button, dragX, dragY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.deskViewport.mouseReleased();
        this.vehicleViewport.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        GuiViewport viewport = selectedChassis == null ? this.deskViewport : this.vehicleViewport;
        if (viewport.mouseScrolled(px(MODEL_X0), py(MODEL_Y0), px(MODEL_X1), py(MODEL_Y1), mouseX, mouseY, verticalAmount)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // Logical -> screen pixel helpers.
    private int px(int logicalX) {
        return this.leftPos + logicalX * SCALE;
    }

    private int py(int logicalY) {
        return this.topPos + logicalY * SCALE;
    }
}
