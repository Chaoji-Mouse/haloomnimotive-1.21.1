package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.menu.DesignDeskMenu;
import com.cmhh.haloomnimotive.network.GenerateBlueprintPayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// Design desk GUI, laid out on a fixed 720x405 design canvas (the user's reference resolution).
// The canvas is uniformly scaled and centred into the real GUI area; ONLY smooth_dark_bg.png is
// stretched, filling the whole window. Nothing else is stretched.
//
// Layout (design px, origin top-left):
//   (0,123)   720x16 white_line_bg.png - the light band the tab labels sit on
//   (58,89)   364x26 design_station_text.png
//   (58,127)  tab row: backgroundless text buttons, 9px line height, 18px gap between buttons
//   (58,147)  5x3 card grid: 118x66 designh5_btn.png, 4px gap in both directions
//
// Pages: "chassis" lists every loaded chassis; one page per attachment tag lists that slot's
// parts; when generation is possible a trailing "generate" tab is appended whose page holds a
// single card. Clicking a selected part card again clears the slot (there is no explicit "none"
// card). Hovering any button shows its name at the cursor.
//
// The 3D preview and the stat summary from the previous design are intentionally gone: this
// version is a pure menu. All design state is client-side; only the final blueprint generation
// is sent to the server (GenerateBlueprintPayload).
public class DesignDeskScreen extends AbstractContainerScreen<DesignDeskMenu> {
    // --- Reference canvas (all layout constants below are in these design pixels) ---
    private static final int DESIGN_W = 720;
    private static final int DESIGN_H = 405;

    private static final int LINE_X = 0, LINE_Y = 123, LINE_W = 720, LINE_H = 16;
    private static final int TITLE_X = 58, TITLE_Y = 89, TITLE_W = 364, TITLE_H = 26;

    private static final int TAB_X = 58, TAB_Y = 127, TAB_GAP = 18, TAB_TEXT_H = 9;

    private static final int CARD_W = 118, CARD_H = 66, CARD_GAP = 4;
    private static final int GRID_X = 58, GRID_Y = 147;
    private static final int GRID_COLS = 5;
    // The card viewport is the whole area below the tab band: five columns wide and tall enough for
    // three rows (206px) plus a peek at the next row, which signals that the grid can be scrolled.
    private static final int CARD_VIEWPORT_W = GRID_COLS * CARD_W + (GRID_COLS - 1) * CARD_GAP;
    private static final int CARD_VIEWPORT_H = DESIGN_H - GRID_Y;

    // Top-right strip of the icons of everything selected so far: 18px tall, 4px apart, the whole
    // row right-aligned at x=662 and growing leftwards from y=38.
    private static final int SELECTED_ICON_RIGHT = 662;
    private static final int SELECTED_ICON_TOP = 38;
    private static final int SELECTED_ICON_HEIGHT = 18;
    private static final int SELECTED_ICON_GAP = 4;

    private static final int TAB_INACTIVE_COLOR = 0xFFBFBFBF; // light grey
    private static final int TAB_ACTIVE_COLOR = 0xFFFFFFFF;   // current page: white + shadow
    private static final int TAB_RED_COLOR = 0xFFFF5555;      // missing required part / conflict

    // Mouse-wheel scrolling. The tab row always scrolls horizontally; the 5-column card grid scrolls
    // vertically (only the design desk - the lathe's material row scrolls horizontally).
    private static final float TAB_SCROLL_STEP = 60.0f;
    private static final float CARD_SCROLL_STEP = CARD_H + CARD_GAP;
    private static final float SCROLL_EASE = 0.35f;

    private static final ResourceLocation BG_TEXTURE = guiTexture("smooth_dark_bg.png");
    private static final ResourceLocation LINE_TEXTURE = guiTexture("white_line_bg.png");
    private static final ResourceLocation TITLE_TEXTURE = guiTexture("design_station_text.png");
    private static final ResourceLocation CARD_TEXTURE = guiTexture("designh5_btn.png");
    private static final ResourceLocation CARD_SELECTED_TEXTURE = guiTexture("designh5_btnsec.png");

    private static ResourceLocation guiTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/" + name);
    }

    private enum Page { CHASSIS, PARTS, GENERATE }

    // A clickable built anew every frame. Coordinates are design px; the mouse is converted back
    // into design px for hit-testing, so the layout scale never has to be baked into the rects.
    private record Clickable(int x, int y, int w, int h, List<Component> tooltip, Runnable action) {
    }

    private record TabEntry(Component label, boolean active, boolean red, Runnable action) {
    }

    // One icon in the top-right selected strip, with the name its hover tooltip shows.
    private record SelectedIcon(ResourceLocation icon, Component name) {
    }

    // A non-clickable hover target (the selected-strip icons).
    private record HoverArea(int x, int y, int w, int h, Component tooltip) {
    }

    // --- Design state (client-side) ---
    private List<BaseVehicleData> bases = new ArrayList<>();
    private String selectedChassis; // null = none (the desk always picks one on open)
    private final List<String> tags = new ArrayList<>(); // chassis slots + child slots, depth-first
    private int currentTagIndex;     // index into `tags` for the PARTS page
    private final Map<String, String> selection = new LinkedHashMap<>(); // tag -> selected part id ("" = empty)
    private Page page = Page.CHASSIS;

    // The held blueprint's design is loaded on first open only (not on resize).
    private boolean blueprintLoaded;

    // Data caches, cleared whenever the design state changes.
    private List<PartAppearance> cachedTagParts;
    private Map<String, String> cachedDesignParts;
    private ResolvedVehicle cachedResolved;
    private List<Component> cachedSummary;
    private Set<String> cachedUnsatisfiedTags;
    private Set<String> cachedIncompatibleTags;

    // Smooth scroll offsets. Targets are set by the mouse wheel; the current value eases towards it.
    private float tabScroll;
    private float tabScrollTarget;
    private float cardScroll;
    private float cardScrollTarget;
    // Used to reset the card scroll when the page or the edited tag changes.
    private Page lastCardPage;
    private int lastCardTag = -1;

    // Button rects for the current frame (rebuilt in renderBg, used by mouse hit-testing).
    private final List<Clickable> buttons = new ArrayList<>();
    // Hover targets for the top-right selected-strip icons (rebuilt every frame).
    private final List<HoverArea> hoverAreas = new ArrayList<>();

    // Source dimensions of `icon` textures, read once from the resource manager. A null value means
    // the icon is absent/unreadable; containsKey() distinguishes that from "not looked up yet".
    private final Map<ResourceLocation, int[]> iconSizes = new HashMap<>();

    public DesignDeskScreen(DesignDeskMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.bases = new ArrayList<>(PackManager.allBases());
    }

    @Override
    public void init() {
        // Fill the whole GUI area with the image so AbstractContainerScreen's centring puts the
        // canvas origin at (0,0); the design canvas is placed by uiScale()/uiLeft()/uiTop().
        this.imageWidth = this.width;
        this.imageHeight = this.height;
        super.init();

        if (this.bases.isEmpty()) {
            this.bases = new ArrayList<>(PackManager.allBases());
        }
        if (this.selectedChassis == null || PackManager.getBase(this.selectedChassis) == null) {
            if (!this.bases.isEmpty()) {
                selectChassis(0);
            }
        }
        rebuildTags();
        if (!this.blueprintLoaded) {
            this.blueprintLoaded = true;
            loadBlueprintDesign();
        }
        validatePage();
    }

    // The desk only opens with a blueprint in hand - if it is a written blueprint, load its design
    // (chassis + parts) so the player can review/modify it.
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
        int chassisIndex = -1;
        for (int i = 0; i < this.bases.size(); i++) {
            if (this.bases.get(i).id().equals(vehicleId)) {
                chassisIndex = i;
                break;
            }
        }
        if (chassisIndex < 0) {
            return;
        }
        selectChassis(chassisIndex);
        // Apply the blueprint's equipped parts. Keys may be a partType (old blueprints) or a tag
        // (new blueprints); match by part ID so several weapons of the same partType no longer
        // overwrite one another. Run in passes: selecting a turret mount reveals its child
        // "medium weapon" slot, which the next pass can then fill.
        Map<String, String> parts = BlueprintItem.getParts(held);
        for (int pass = 0; pass < 4; pass++) {
            boolean changed = false;
            for (Map.Entry<String, String> e : parts.entrySet()) {
                String partId = e.getValue();
                for (String tag : new ArrayList<>(this.tags)) {
                    if (partId.equals(this.selection.get(tag))) {
                        continue;
                    }
                    for (PartAppearance app : PackManager.partsForTag(acceptedTag(tag))) {
                        if (app.id().equals(partId)) {
                            this.selection.put(tag, partId);
                            changed = true;
                            break;
                        }
                    }
                }
            }
            rebuildTags();
            if (!changed) {
                break;
            }
        }
        markDataDirty();
        this.page = Page.CHASSIS;
    }

    // --- Design helpers ---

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

    private BaseVehicleData selectedBase() {
        return this.selectedChassis == null ? null : PackManager.getBase(this.selectedChassis);
    }

    // The parts offered by the currently edited tag (PartAppearance list, cached).
    private List<PartAppearance> currentTagParts() {
        if (this.cachedTagParts == null) {
            String tag = currentTag();
            this.cachedTagParts = tag == null ? List.of() : PackManager.partsForTag(acceptedTag(tag));
        }
        return this.cachedTagParts;
    }

    // The design's parts map {slot tag: appearanceId} for all non-empty selections (cached).
    // Key by TAG, not partType: a heavy weapon and its child light weapon are both partType
    // "weapon", and keying by partType used to overwrite the heavy weapon when the light one was
    // selected, which then orphaned BOTH (resolve saw only xm250, whose "light weapon" tag had no
    // parent). resolve() accepts arbitrary keys and falls back to looking the part up by ID.
    private Map<String, String> designParts() {
        if (this.cachedDesignParts == null) {
            Map<String, String> parts = new LinkedHashMap<>();
            if (this.selectedChassis != null) {
                for (Map.Entry<String, String> e : this.selection.entrySet()) {
                    String id = e.getValue();
                    if (id == null || id.isEmpty()) {
                        continue;
                    }
                    for (PartAppearance app : PackManager.partsForTag(acceptedTag(e.getKey()))) {
                        if (app.id().equals(id)) {
                            parts.put(e.getKey(), app.id());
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

    // The vehicle-details tooltip shown when hovering the generate card. Cached with the design; the
    // lines themselves are shared with the lathe's confirm card (see VehicleSummary).
    private List<Component> summaryLines() {
        if (this.cachedSummary == null) {
            this.cachedSummary = buildSummaryLines();
        }
        return this.cachedSummary;
    }

    private List<Component> buildSummaryLines() {
        BaseVehicleData base = selectedBase();
        return base == null ? List.of() : VehicleSummary.build(base, resolveCurrent());
    }


    // Red: a required tag still empty, a selected part conflicting with another selected tag, or a
    // selected part whose requirement/condition is not answered by the rest of the design (see
    // PackManager.requirementSatisfied - e.g. an electric motor that has no matching transmission).
    private boolean isTagRed(String tag) {
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return false;
        }
        String sel = this.selection.getOrDefault(tag, "");
        AttachmentDef def = attachmentDef(tag);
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

    // The generate tab/card only exists when the design can actually be generated.
    private boolean generateEnabled() {
        return this.selectedChassis != null && noRed() && (isCreative() || hasBlankBlueprint());
    }

    // --- State changes ---

    private void markDataDirty() {
        this.cachedTagParts = null;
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

    // Tags whose SELECTED part has an unanswered requirement/condition - the desk paints those tabs
    // red and blocks generation, the same way it treats a missing required part or an `incompatible`
    // clash.
    private Set<String> unsatisfiedTags() {
        if (this.cachedUnsatisfiedTags == null) {
            this.cachedUnsatisfiedTags = PackManager.unsatisfiedRequirementTags(this.selection);
        }
        return this.cachedUnsatisfiedTags;
    }

    private void selectChassis(int index) {
        if (index < 0 || index >= this.bases.size()) {
            return;
        }
        BaseVehicleData base = this.bases.get(index);
        if (base.id().equals(this.selectedChassis)) {
            return; // already selected - do not wipe the parts by re-clicking the same card
        }
        this.selectedChassis = base.id();
        this.selection.clear();
        this.tags.clear();
        this.currentTagIndex = 0;
        for (String tag : base.attachments().keySet()) {
            this.selection.put(tag, "");
        }
        rebuildTags();
        markDataDirty();
        this.page = Page.CHASSIS;
    }

    // Select a part in `tag`; clicking the already selected card again clears the slot (there is no
    // explicit "none" card, per the design).
    private void selectPart(String tag, String partId) {
        if (this.selectedChassis == null || tag == null || partId == null) {
            return;
        }
        String current = this.selection.getOrDefault(tag, "");
        this.selection.put(tag, partId.equals(current) ? "" : partId);
        // A selected part may bring CHILD slots (a turret mount's "medium weapon"), so the tab
        // strip follows the selection.
        rebuildTags();
        markDataDirty();
        validatePage();
    }

    private void openTagPage(int index) {
        if (index < 0 || index >= this.tags.size()) {
            return;
        }
        this.currentTagIndex = index;
        this.page = Page.PARTS;
        this.cachedTagParts = null;
    }

    private void openGeneratePage() {
        if (generateEnabled()) {
            this.page = Page.GENERATE;
        }
    }

    // Keeps the page valid after the chassis / tag tree changes: a page whose tag vanished or a
    // generate page that is no longer allowed falls back to the chassis page.
    private void validatePage() {
        if (this.selectedChassis == null || PackManager.getBase(this.selectedChassis) == null) {
            this.page = Page.CHASSIS;
            return;
        }
        if (this.page == Page.PARTS && (this.tags.isEmpty() || currentTag() == null)) {
            this.page = Page.CHASSIS;
        }
        if (this.page == Page.PARTS && this.currentTagIndex >= this.tags.size()) {
            this.currentTagIndex = 0;
        }
        if (this.page == Page.GENERATE && !generateEnabled()) {
            this.page = Page.CHASSIS;
        }
    }

    // Chassis tags + the CHILD tags offered by the selected parts, depth-first. A turret mount's
    // "medium weapon" tab therefore only appears while that turret is equipped, directly after it.
    // Selection keys are plain TAGS (leaf names); the render/resolve layer matches a child to its
    // parent by the parent part's own catalog, so no qualified path is needed for the shipped packs.
    private void rebuildTags() {
        String keep = currentTag();
        List<String> next = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        BaseVehicleData base = selectedBase();
        if (base != null) {
            for (String tag : base.attachments().keySet()) {
                // A chassis slot that an occupied slot's `cover.attachments` SHADOWS is listed under
                // that slot instead (m808: "light weapon" moves under "extra seats"), matching what
                // resolve() actually mounts.
                if (shadowedBy(tag)) {
                    continue;
                }
                appendTagWithChildren(tag, next, seen);
            }
        }
        this.tags.clear();
        this.tags.addAll(next);
        // Drop selections that belonged to a child slot whose parent/part changed away; seed blanks
        // for the newly visible child rows.
        this.selection.keySet().retainAll(new LinkedHashSet<>(next));
        for (String tag : next) {
            this.selection.putIfAbsent(tag, "");
        }
        int keepIndex = keep == null ? -1 : next.indexOf(keep);
        if (keepIndex >= 0) {
            this.currentTagIndex = keepIndex;
        } else {
            // The edited tag disappeared (e.g. its parent part was cleared). Fall back to the first
            // tab; a PARTS page must not silently jump to whatever tag now occupies the old index.
            this.currentTagIndex = 0;
            if (this.page == Page.PARTS) {
                this.page = Page.CHASSIS;
            }
        }
        if (this.currentTagIndex >= this.tags.size()) {
            this.currentTagIndex = 0;
        }
    }

    // True when a SELECTED slot's `cover.attachments` names `tag` (see PackManager.resolve: that slot
    // shadows the chassis slot of the same tag while it is occupied, so the row belongs under it).
    private boolean shadowedBy(String tag) {
        BaseVehicleData base = selectedBase();
        if (base == null) {
            return false;
        }
        for (String slotTag : this.selection.keySet()) {
            PartAppearance part = selectedPart(slotTag);
            AttachmentDef slot = part == null || part.tag() == null ? null : base.attachments().get(part.tag());
            if (slot != null && slot.coverAttachments().containsKey(tag)) {
                return true;
            }
        }
        return false;
    }

    private void appendTagWithChildren(String tag, List<String> out, Set<String> seen) {
        if (!seen.add(tag)) {
            return;
        }
        out.add(tag);
        PartAppearance selected = selectedPart(tag);
        if (selected != null) {
            // The EFFECTIVE catalog: a chassis slot's `cover.attachments` can hand the mounted part a
            // slot it does not author itself (m808 "extra seats" -> a `light weapon` on `turret2_weapon`).
            for (String child : PackManager.childCatalog(selected, selectedBase()).keySet()) {
                appendTagWithChildren(child, out, seen);
            }
        }
    }

    // The part selected in the row named `tag`. Looked up by ID only (not by tag) because a row's name
    // and the tag of the parts it takes can differ: a slot may carry `use tag` (the m808's "light
    // weapon1" row takes parts tagged `light weapon`). Looking up by id also keeps this free of any
    // dependency on acceptedTag/attachmentDef, which themselves need the selection.
    private PartAppearance selectedPart(String tag) {
        String id = this.selection.getOrDefault(tag, "");
        if (id == null || id.isEmpty()) {
            return null;
        }
        return PackManager.findAttachmentById(id);
    }

    // The PART tag a row takes: the slot's `use tag` when it declares one, else the row's own name.
    private String acceptedTag(String rowTag) {
        AttachmentDef def = attachmentDef(rowTag);
        return def == null || def.useTag().isEmpty() ? rowTag : def.useTag();
    }

    // The catalog entry that owns `tag`: a chassis slot, or a CHILD slot of a selected part (a turret's
    // "medium weapon"). Child rows are not in the chassis catalog, so every rule that needs the slot
    // definition (required/optional, red row) has to come through here.
    private AttachmentDef attachmentDef(String tag) {
        BaseVehicleData base = selectedBase();
        if (base == null || tag == null) {
            return null;
        }
        AttachmentDef direct = base.attachments().get(tag);
        if (direct != null) {
            return direct;
        }
        for (String parentTag : this.selection.keySet()) {
            PartAppearance parent = selectedPart(parentTag);
            if (parent == null) {
                continue;
            }
            AttachmentDef child = PackManager.childCatalog(parent, base).get(tag);
            if (child != null) {
                return child;
            }
        }
        return null;
    }

    private void generateBlueprint() {
        if (this.selectedChassis == null || !generateEnabled()) {
            return;
        }
        PacketDistributor.sendToServer(new GenerateBlueprintPayload(this.selectedChassis, designParts()));
        // The server applies the design to the held blueprint; the player is done with the desk, so
        // close it immediately (the item update arrives after the screen is gone).
        this.onClose();
    }

    // --- Rendering ---

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        this.buttons.clear();
        this.hoverAreas.clear();
        validatePage();

        float scale = uiScale();
        if (scale <= 0.0f) {
            return;
        }

        List<TabEntry> tabEntries = buildTabEntries();
        updateScroll(maxTabScroll(tabEntries), maxCardScroll());

        // A different page or edited tag starts the card grid at the top again.
        if (this.page != this.lastCardPage || this.currentTagIndex != this.lastCardTag) {
            this.cardScroll = 0.0f;
            this.cardScrollTarget = 0.0f;
            this.lastCardPage = this.page;
            this.lastCardTag = this.currentTagIndex;
        }

        // GuiGraphics.blit uses the raw position_tex shader and relies on the caller enabling blend
        // (the same thing vanilla's renderMenuBackgroundTexture does). All header/card textures are
        // translucent, so this is required - otherwise the gradient would paint as opaque black.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // The only element allowed to stretch: the dark gradient fills the entire window, not just
        // the 16:9 design canvas (a non-16:9 window gets bars of the same gradient around the UI).
        gg.blit(BG_TEXTURE, 0, 0, this.width, this.height, 0, 0, DESIGN_W, DESIGN_H, DESIGN_W, DESIGN_H);

        float left = uiLeft(scale);
        float top = uiTop(scale);

        // Clip everything to the design canvas: on a non-16:9 window the canvas is letterboxed and
        // an over-long tab row must not spill into the gradient bars.
        enableCanvasScissor(gg, scale, left, top);

        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(left, top, 0.0f);
        pose.scale(scale, scale, 1.0f);

        // Header: the translucent light band (the tab labels sit on it) and the title.
        gg.blit(LINE_TEXTURE, LINE_X, LINE_Y, 0, 0, LINE_W, LINE_H, LINE_W, LINE_H);
        gg.blit(TITLE_TEXTURE, TITLE_X, TITLE_Y, 0, 0, TITLE_W, TITLE_H, TITLE_W, TITLE_H);

        enableTabScissor(gg, scale, left, top);
        drawTabs(gg, tabEntries);
        gg.disableScissor();

        // Text drawing manages its own RenderType state and may turn blending off; the card/icon
        // blits still need it. The tab/card scissors are nested inside the canvas scissor, so each
        // disableScissor() returns to the canvas and the final one below leaves the stack empty.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        enableCardScissor(gg, scale, left, top);
        pose.pushPose();
        pose.translate(0.0f, -this.cardScroll, 0.0f);
        drawCards(gg);
        pose.popPose();
        gg.disableScissor();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        drawSelectedIcons(gg);

        pose.popPose();
        gg.disableScissor();
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // Everything is drawn in renderBg so tab/card text stays inside the scaled design canvas.
    }

    // Uniform "fit" scale: the 720x405 canvas is scaled by the same factor on both axes and centred.
    private float uiScale() {
        return Math.min(this.width / (float) DESIGN_W, this.height / (float) DESIGN_H);
    }

    private float uiLeft(float scale) {
        return (this.width - DESIGN_W * scale) / 2.0f;
    }

    private float uiTop(float scale) {
        return (this.height - DESIGN_H * scale) / 2.0f;
    }

    // The tab label for a slot. Slot names that are not part tags (the m808's "light weapon1" is a
    // child slot accepting parts tagged "light weapon") have no lang key of their own; show the
    // accepted part tag's label instead, which is the name the player recognises.
    private Component tagLabel(String tag) {
        String key = "haloomnimotive.tag." + tag;
        if (Language.getInstance().has(key)) {
            return Component.translatable(key);
        }
        String accepted = acceptedTag(tag);
        String acceptedKey = "haloomnimotive.tag." + accepted;
        if (!accepted.equals(tag) && Language.getInstance().has(acceptedKey)) {
            return Component.translatable(acceptedKey);
        }
        return Component.literal(tag);
    }

    // Top tab row: chassis, one tab per attachment tag (child tags follow their parent), then the
    // generate tab only while generation is possible. Starts at (58,127), 9px text, 18px gaps.
    private List<TabEntry> buildTabEntries() {
        List<TabEntry> entries = new ArrayList<>();
        entries.add(new TabEntry(Component.translatable("haloomnimotive.lathe.chassis"),
                this.page == Page.CHASSIS, false, () -> this.page = Page.CHASSIS));
        for (int i = 0; i < this.tags.size(); i++) {
            String tag = this.tags.get(i);
            Component label = tagLabel(tag);
            boolean active = this.page == Page.PARTS && i == this.currentTagIndex;
            int index = i;
            entries.add(new TabEntry(label, active, isTagRed(tag), () -> openTagPage(index)));
        }
        if (generateEnabled()) {
            entries.add(new TabEntry(Component.translatable("haloomnimotive.design.generate"),
                    this.page == Page.GENERATE, false, this::openGeneratePage));
        }
        return entries;
    }

    // The tab row keeps its 9px text and 18px gaps. If it is wider than the canvas it scrolls
    // horizontally (mouse wheel), so longer localizations / extra child tabs stay reachable.
    private float maxTabScroll(List<TabEntry> entries) {
        if (entries.isEmpty()) {
            return 0.0f;
        }
        float textScale = TAB_TEXT_H / (float) this.font.lineHeight;
        float total = 0.0f;
        for (TabEntry entry : entries) {
            total += Math.max(1, Math.round(this.font.width(entry.label()) * textScale));
        }
        total += TAB_GAP * (entries.size() - 1);
        return Math.max(0.0f, total - (DESIGN_W - TAB_X));
    }

    private void drawTabs(GuiGraphics gg, List<TabEntry> entries) {
        float textScale = TAB_TEXT_H / (float) this.font.lineHeight;
        float x = TAB_X;
        for (TabEntry entry : entries) {
            int width = Math.max(1, Math.round(this.font.width(entry.label()) * textScale));
            drawTab(gg, x - this.tabScroll, width, textScale, entry);
            x += width + TAB_GAP;
        }
    }

    // A backgroundless text button fitted to a 9px line box. Colours: light grey normally, white +
    // shadow on the current page, red when the slot has an error.
    private void drawTab(GuiGraphics gg, float drawX, int width, float textScale, TabEntry entry) {
        if (drawX + width < TAB_X || drawX > DESIGN_W) {
            return;
        }
        int color = entry.red() ? TAB_RED_COLOR
                : (entry.active() ? TAB_ACTIVE_COLOR : TAB_INACTIVE_COLOR);
        boolean shadow = entry.active() || entry.red();

        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(drawX, TAB_Y, 0.0f);
        pose.scale(textScale, textScale, 1.0f);
        gg.drawString(this.font, entry.label(), 0, 0, color, shadow);
        pose.popPose();

        // The clickable area is the visible part of the 9px text row.
        addClippedButton(Math.round(drawX), TAB_Y, width, TAB_TEXT_H,
                TAB_X, TAB_Y, DESIGN_W, TAB_Y + TAB_TEXT_H,
                List.of(entry.label()), entry.action());
    }

    // Card grid below the band: five columns, 118x66 cards, 4px gaps. The viewport is the area below
    // the tab band; the wheel scrolls the grid vertically (one row per notch, smoothly eased).
    private void drawCards(GuiGraphics gg) {
        switch (this.page) {
            case CHASSIS -> drawChassisCards(gg);
            case PARTS -> drawPartCards(gg);
            case GENERATE -> drawGenerateCard(gg);
        }
    }

    private int currentCardCount() {
        return switch (this.page) {
            case CHASSIS -> this.bases.size();
            case PARTS -> currentTagParts().size();
            case GENERATE -> 1;
        };
    }

    private int maxCardScroll() {
        int count = currentCardCount();
        int rows = (count + GRID_COLS - 1) / GRID_COLS;
        int content = rows * CARD_H + Math.max(0, rows - 1) * CARD_GAP;
        return Math.max(0, content - CARD_VIEWPORT_H);
    }

    // Is this card (absolute content y) at least partly inside the vertically scrolled viewport?
    private boolean cardVisible(int y) {
        return y + CARD_H >= GRID_Y + this.cardScroll
                && y <= GRID_Y + this.cardScroll + CARD_VIEWPORT_H;
    }

    private void drawChassisCards(GuiGraphics gg) {
        for (int i = 0; i < this.bases.size(); i++) {
            int x = cardX(i);
            int y = cardY(i);
            if (!cardVisible(y)) {
                continue;
            }
            BaseVehicleData base = this.bases.get(i);
            drawCard(gg, x, y, base.id().equals(this.selectedChassis));
            drawCardIcon(gg, base.icon(), x, y);
            Component name = Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id());
            int index = i;
            addClippedButton(x, Math.round(y - this.cardScroll), CARD_W, CARD_H,
                    GRID_X, GRID_Y, GRID_X + CARD_VIEWPORT_W, GRID_Y + CARD_VIEWPORT_H,
                    List.of(name), () -> selectChassis(index));
        }
    }

    private void drawPartCards(GuiGraphics gg) {
        String tag = currentTag();
        if (tag == null) {
            return;
        }
        List<PartAppearance> parts = currentTagParts();
        String selected = this.selection.getOrDefault(tag, "");
        for (int i = 0; i < parts.size(); i++) {
            int x = cardX(i);
            int y = cardY(i);
            if (!cardVisible(y)) {
                continue;
            }
            PartAppearance part = parts.get(i);
            drawCard(gg, x, y, part.id().equals(selected));
            drawCardIcon(gg, part.icon(), x, y);
            addClippedButton(x, Math.round(y - this.cardScroll), CARD_W, CARD_H,
                    GRID_X, GRID_Y, GRID_X + CARD_VIEWPORT_W, GRID_Y + CARD_VIEWPORT_H,
                    List.of(part.displayName()), () -> selectPart(tag, part.id()));
        }
    }

    // Generate page: a single card. It is not a "selected mod", so it keeps the normal card texture;
    // pressing it writes the design into the held blueprint.
    private void drawGenerateCard(GuiGraphics gg) {
        int x = cardX(0);
        int y = cardY(0);
        drawCard(gg, x, y, false);
        // Show the current chassis's icon on the generate/detail card too (the card is not a
        // "selected mod", so it keeps the normal card background; the icon is just its artwork).
        BaseVehicleData base = selectedBase();
        if (base != null) {
            drawCardIcon(gg, base.icon(), x, y);
        }
        addClippedButton(x, Math.round(y - this.cardScroll), CARD_W, CARD_H,
                GRID_X, GRID_Y, GRID_X + CARD_VIEWPORT_W, GRID_Y + CARD_VIEWPORT_H,
                summaryLines(), this::generateBlueprint);
    }

    private static void drawCard(GuiGraphics gg, int x, int y, boolean selected) {
        ResourceLocation texture = selected ? CARD_SELECTED_TEXTURE : CARD_TEXTURE;
        gg.blit(texture, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);
    }

    // A card's optional `icon`, drawn over the card background. 118x66 icons are 1:1; other sizes
    // are fitted (never stretched, never upscaled) and centred. Missing/unreadable icon = plain
    // card. The selected-state corner/border stays visible through the icon's transparent pixels.
    private void drawCardIcon(GuiGraphics gg, ResourceLocation icon, int x, int y) {
        if (icon == null) {
            return;
        }
        int[] size = iconSize(icon);
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            return;
        }
        float fit = Math.min(1.0f, Math.min(CARD_W / (float) size[0], CARD_H / (float) size[1]));
        int w = Math.max(1, Math.round(size[0] * fit));
        int h = Math.max(1, Math.round(size[1] * fit));
        // Use the 11-arg blit: the 9-arg overload takes the drawn width/height as the UV span, so
        // drawing a 118x66 icon at 32x18 would sample only its top-left 32x18 corner.
        gg.blit(icon, x + (CARD_W - w) / 2, y + (CARD_H - h) / 2,
                w, h, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
    }

    // Source size of an icon texture, read once from the resource manager and cached for this
    // screen instance. Returns null when the texture is absent/unreadable (then no icon is drawn).
    private int[] iconSize(ResourceLocation icon) {
        if (this.iconSizes.containsKey(icon)) {
            return this.iconSizes.get(icon);
        }
        int[] size = null;
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(icon);
            if (resource.isPresent()) {
                try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                    size = new int[]{image.getWidth(), image.getHeight()};
                }
            }
        } catch (Exception e) {
            size = null; // broken/missing icon: skip it rather than showing the missing-texture tile
        }
        this.iconSizes.put(icon, size);
        return size;
    }

    // Icons of everything currently selected: the chassis (if it has one), then every selected part
    // in slot order. The row is right-aligned at (662,38) and grows leftwards.
    private List<SelectedIcon> selectedIcons() {
        List<SelectedIcon> icons = new ArrayList<>();
        BaseVehicleData base = selectedBase();
        if (base != null && base.icon() != null) {
            icons.add(new SelectedIcon(base.icon(),
                    Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id())));
        }
        for (String tag : this.tags) {
            PartAppearance part = selectedPart(tag);
            if (part != null && part.icon() != null) {
                icons.add(new SelectedIcon(part.icon(), part.displayName()));
            }
        }
        return icons;
    }

    // Draw the selected-modification icons at 18px high, 4px apart, right edge at x=662, top at
    // y=38. Icons keep their aspect ratio and are never stretched; unreadable icons are skipped.
    // Each drawn icon registers a HoverArea so the cursor can show its name.
    private void drawSelectedIcons(GuiGraphics gg) {
        List<SelectedIcon> icons = selectedIcons();
        List<SelectedIcon> drawable = new ArrayList<>();
        List<int[]> sizes = new ArrayList<>();
        int total = 0;
        for (SelectedIcon icon : icons) {
            int[] size = iconSize(icon.icon());
            if (size == null || size[0] <= 0 || size[1] <= 0) {
                continue;
            }
            drawable.add(icon);
            sizes.add(size);
            total += Math.max(1, Math.round(SELECTED_ICON_HEIGHT * size[0] / (float) size[1]));
        }
        if (drawable.isEmpty()) {
            return;
        }
        int x = SELECTED_ICON_RIGHT - total - SELECTED_ICON_GAP * (drawable.size() - 1);
        for (int i = 0; i < drawable.size(); i++) {
            SelectedIcon icon = drawable.get(i);
            int[] size = sizes.get(i);
            int w = Math.max(1, Math.round(SELECTED_ICON_HEIGHT * size[0] / (float) size[1]));
            // Full source texture -> 18px-tall destination (the 9-arg blit would crop it instead).
            gg.blit(icon.icon(), x, SELECTED_ICON_TOP,
                    w, SELECTED_ICON_HEIGHT, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
            this.hoverAreas.add(new HoverArea(x, SELECTED_ICON_TOP, w, SELECTED_ICON_HEIGHT, icon.name()));
            x += w + SELECTED_ICON_GAP;
        }
    }

    private static int cardX(int index) {
        return GRID_X + (index % GRID_COLS) * (CARD_W + CARD_GAP);
    }

    private static int cardY(int index) {
        return GRID_Y + (index / GRID_COLS) * (CARD_H + CARD_GAP);
    }

    // --- Scrolling helpers ---

    private void updateScroll(float maxTab, float maxCard) {
        this.tabScrollTarget = clamp(this.tabScrollTarget, 0.0f, maxTab);
        this.cardScrollTarget = clamp(this.cardScrollTarget, 0.0f, maxCard);
        this.tabScroll = approach(this.tabScroll, this.tabScrollTarget);
        this.cardScroll = approach(this.cardScroll, this.cardScrollTarget);
        if (this.tabScrollTarget == 0.0f && this.tabScroll < 0.01f) {
            this.tabScroll = 0.0f;
        }
        if (this.cardScrollTarget == 0.0f && this.cardScroll < 0.01f) {
            this.cardScroll = 0.0f;
        }
    }

    private static float approach(float current, float target) {
        float next = current + (target - current) * SCROLL_EASE;
        return Math.abs(target - next) < 0.01f ? target : next;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    // Screen pixels -> design pixels, shared by hover/click/wheel handling.
    private double designX(double mouseX) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseX - uiLeft(scale)) / scale;
    }

    private double designY(double mouseY) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseY - uiTop(scale)) / scale;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double dx = designX(mouseX);
        double dy = designY(mouseY);
        if (dx < 0.0 || dx >= DESIGN_W || dy < 0.0 || dy >= DESIGN_H) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        // Wheel up = back/left, wheel down = forward/right; horizontal wheel events work too.
        double amount = scrollY != 0.0 ? -scrollY : scrollX;
        if (amount == 0.0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        // The tab band (a little extra above/below the 9px row) scrolls the tabs horizontally.
        if (dy >= TAB_Y - 4 && dy <= TAB_Y + TAB_TEXT_H + 4 && dx >= TAB_X) {
            float max = maxTabScroll(buildTabEntries());
            if (max <= 0.0f) {
                return false;
            }
            this.tabScrollTarget = clamp(this.tabScrollTarget + (float) amount * TAB_SCROLL_STEP, 0.0f, max);
            return true;
        }
        // The card grid below the band scrolls vertically.
        if (dy >= GRID_Y && dx >= GRID_X && dx <= GRID_X + CARD_VIEWPORT_W) {
            float max = maxCardScroll();
            if (max <= 0.0f) {
                return false;
            }
            this.cardScrollTarget = clamp(this.cardScrollTarget + (float) amount * CARD_SCROLL_STEP, 0.0f, max);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // --- Scissors ---

    private void enableCanvasScissor(GuiGraphics gg, float scale, float left, float top) {
        gg.enableScissor((int) Math.floor(left), (int) Math.floor(top),
                (int) Math.ceil(left + DESIGN_W * scale), (int) Math.ceil(top + DESIGN_H * scale));
    }

    private void enableTabScissor(GuiGraphics gg, float scale, float left, float top) {
        gg.enableScissor((int) Math.floor(left + TAB_X * scale), (int) Math.floor(top + TAB_Y * scale),
                (int) Math.ceil(left + DESIGN_W * scale),
                (int) Math.ceil(top + (TAB_Y + TAB_TEXT_H) * scale));
    }

    private void enableCardScissor(GuiGraphics gg, float scale, float left, float top) {
        gg.enableScissor((int) Math.floor(left + GRID_X * scale), (int) Math.floor(top + GRID_Y * scale),
                (int) Math.ceil(left + (GRID_X + CARD_VIEWPORT_W) * scale),
                (int) Math.ceil(top + (GRID_Y + CARD_VIEWPORT_H) * scale));
    }

    // Adds a button rect clipped to a viewport. This keeps partially visible cards/tabs clickable
    // while making invisible, scrolled-out content non-interactive.
    private void addClippedButton(int x, int y, int w, int h,
                                  int clipX0, int clipY0, int clipX1, int clipY1,
                                  List<Component> tooltip, Runnable action) {
        int x0 = Math.max(x, clipX0);
        int y0 = Math.max(y, clipY0);
        int x1 = Math.min(x + w, clipX1);
        int y1 = Math.min(y + h, clipY1);
        if (x1 > x0 && y1 > y0) {
            this.buttons.add(new Clickable(x0, y0, x1 - x0, y1 - y0, tooltip, action));
        }
    }

    // Hover: the name at the cursor (standard tooltip).
    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        boolean shown = false;
        for (Clickable button : this.buttons) {
            if (button.tooltip().isEmpty() || !isHovered(button, mouseX, mouseY)) {
                continue;
            }
            gg.renderTooltip(this.font, button.tooltip(), Optional.empty(), mouseX, mouseY);
            shown = true;
            break;
        }
        if (!shown) {
            for (HoverArea icon : this.hoverAreas) {
                if (isHovered(icon.x(), icon.y(), icon.w(), icon.h(), mouseX, mouseY)) {
                    gg.renderTooltip(this.font, icon.tooltip(), mouseX, mouseY);
                    break;
                }
            }
        }
    }

    // --- Mouse ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Clickable clickable : this.buttons) {
                if (isHovered(clickable, mouseX, mouseY)) {
                    clickable.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isHovered(Clickable button, double mouseX, double mouseY) {
        return isHovered(button.x(), button.y(), button.w(), button.h(), mouseX, mouseY);
    }

    // Screen pixels -> design pixels, using the same scale/origin as renderBg.
    private boolean isHovered(int x, int y, int w, int h, double mouseX, double mouseY) {
        double dx = designX(mouseX);
        double dy = designY(mouseY);
        if (dx < 0.0 || dx >= DESIGN_W || dy < 0.0 || dy >= DESIGN_H) {
            return false; // outside the letterboxed canvas (invisible clipped content)
        }
        return dx >= x && dx < x + w && dy >= y && dy < y + h;
    }
}
