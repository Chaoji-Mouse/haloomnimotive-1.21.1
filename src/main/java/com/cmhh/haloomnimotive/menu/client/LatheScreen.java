package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.menu.LatheMenu;
import com.cmhh.haloomnimotive.network.CreateVehiclePayload;
import com.cmhh.haloomnimotive.network.LatheRequestPayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.PackManager.Material;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Lathe GUI, laid out on the same fixed 720x405 canvas as the design desk:
//   (0,123)   720x16 white_line_bg.png
//   (58,89)   364x26 lathe_text.png
//   (58,127)  tab row: chassis + each equipped part + car key + (when ready) "confirm vehicle"
//   (58,147)  118x152 material cards, 4px apart; the row scrolls horizontally with the mouse wheel
//
// The lathe reads the WRITTEN blueprint the player is holding. Each part tab shows that part's
// recipe as one card per material; the car-key tab shows the key recipe (1 repeater + 1 iron ingot).
// A card is green (latheh5_btn_c) when the whole design has enough of that item - counting the
// player's inventory AND adjacent storage blocks - and red (latheh5_btn_r) otherwise. When every
// material is available, the trailing "confirm vehicle" tab appears; clicking its card creates a
// bound car key (CreateVehiclePayload), so the player no longer needs to bring a blank key.
//
// Mouse wheel: the tab row scrolls horizontally, the card row scrolls horizontally; both use a
// smoothly eased offset (the design desk uses the same scheme, but its card grid scrolls vertically).
public class LatheScreen extends AbstractContainerScreen<LatheMenu> {
    private static final int DESIGN_W = 720;
    private static final int DESIGN_H = 405;

    private static final int LINE_X = 0, LINE_Y = 123, LINE_W = 720, LINE_H = 16;
    private static final int TITLE_X = 58, TITLE_Y = 89, TITLE_W = 364, TITLE_H = 26;

    private static final int TAB_X = 58, TAB_Y = 127, TAB_GAP = 18, TAB_TEXT_H = 9;

    private static final int CARD_W = 118, CARD_H = 152, CARD_GAP = 4;
    private static final int GRID_X = 58, GRID_Y = 147;
    // The row viewport runs to the right edge of the canvas. Five 118px cards (606px) fit normally;
    // a sixth card peeks in from the right, which is the cue that the row scrolls horizontally.
    private static final int CARD_VIEWPORT_W = DESIGN_W - GRID_X;
    private static final int CARD_VIEWPORT_H = CARD_H;

    private static final int SELECTED_ICON_RIGHT = 662;
    private static final int SELECTED_ICON_TOP = 38;
    private static final int SELECTED_ICON_HEIGHT = 18;
    private static final int SELECTED_ICON_GAP = 4;

    private static final int TAB_INACTIVE_COLOR = 0xFFBFBFBF;
    private static final int TAB_ACTIVE_COLOR = 0xFFFFFFFF;
    private static final int TAB_RED_COLOR = 0xFFFF5555;

    private static final float TAB_SCROLL_STEP = 60.0f;
    private static final float CARD_SCROLL_STEP = CARD_W + CARD_GAP;
    private static final float SCROLL_EASE = 0.35f;

    private static final ResourceLocation BG_TEXTURE = guiTexture("smooth_dark_bg.png");
    private static final ResourceLocation LINE_TEXTURE = guiTexture("white_line_bg.png");
    private static final ResourceLocation TITLE_TEXTURE = guiTexture("lathe_text.png");
    // Only these two material-card states are used, per the design.
    private static final ResourceLocation CARD_READY_TEXTURE = guiTexture("latheh5_btn_c.png");
    private static final ResourceLocation CARD_MISSING_TEXTURE = guiTexture("latheh5_btn_r.png");
    // Badge-only crops of the two card textures: the same green check / red warning, but with the
    // translucent card fill removed. Drawing the full card crop over the item icon a second time made
    // that 30x28 rectangle twice as opaque (the "white block" around the count).
    private static final ResourceLocation BADGE_READY_TEXTURE = guiTexture("latheh5_badge_c.png");
    private static final ResourceLocation BADGE_MISSING_TEXTURE = guiTexture("latheh5_badge_r.png");

    private static ResourceLocation guiTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/" + name);
    }

    private record Clickable(int x, int y, int w, int h, List<Component> tooltip, Runnable action) {
    }

    private record TabEntry(Component label, boolean active, boolean red, Runnable action) {
    }

    private record SelectedIcon(ResourceLocation icon, Component name) {
    }

    private record HoverArea(int x, int y, int w, int h, List<Component> tooltip) {
    }

    // One tab's material breakdown. The "confirm" page is the index one past the end of this list.
    private record LatheTab(Component label, List<Material> materials) {
    }

    // --- Blueprint / design state ---
    private boolean designLoaded;
    private ItemStack cachedBlueprint = ItemStack.EMPTY;
    private BaseVehicleData base;
    private ResolvedVehicle resolved;
    private final List<LatheTab> tabs = new ArrayList<>();
    private int currentTab;

    // Aggregate requirement for the whole design (chassis + parts + car key), keyed per item.
    private List<Material> totalMaterials = List.of();
    private final Map<Item, Integer> totalNeeds = new HashMap<>();
    private List<Component> summary = List.of();

    // Server-synced available counts (inventory + adjacent storage), keyed by item registry id.
    private Map<String, Integer> counts = Map.of();
    private int countRefresh;

    // Smooth scroll state.
    private float tabScroll;
    private float tabScrollTarget;
    private float cardScroll;
    private float cardScrollTarget;
    private int lastCardTab = -1;

    private final List<Clickable> buttons = new ArrayList<>();
    private final List<HoverArea> hoverAreas = new ArrayList<>();
    private final Map<ResourceLocation, int[]> iconSizes = new HashMap<>();

    public LatheScreen(LatheMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    public void init() {
        // Fill the whole GUI area so AbstractContainerScreen centres the canvas at (0,0); the design
        // canvas itself is placed by uiScale()/uiLeft()/uiTop().
        this.imageWidth = this.width;
        this.imageHeight = this.height;
        super.init();
        if (!this.designLoaded) {
            refreshDesign();
        }
        sendCountsRequest();
        this.countRefresh = 20;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (--this.countRefresh <= 0) {
            this.countRefresh = 20;
            sendCountsRequest();
        }
    }

    // Called by LatheCountsPayload on the client thread.
    public void acceptCounts(Map<String, Integer> counts) {
        this.counts = Map.copyOf(counts);
    }

    private void sendCountsRequest() {
        if (Minecraft.getInstance().player != null) {
            PacketDistributor.sendToServer(new LatheRequestPayload());
        }
    }

    // --- Design loading ---

    private ItemStack findWrittenBlueprint() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = player.getMainHandItem();
        if (main.is(HaloOmniMotive.BLUE_PRINT.get()) && BlueprintItem.isWritten(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.is(HaloOmniMotive.BLUE_PRINT.get()) && BlueprintItem.isWritten(off)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    // Rebuilds the tab/material state when the held blueprint changes. The lathe opens only with a
    // written blueprint, but the player can swap hands or use a command while the screen is open.
    private void refreshDesign() {
        ItemStack held = findWrittenBlueprint();
        if (this.designLoaded && ItemStack.matches(held, this.cachedBlueprint)) {
            return;
        }
        this.designLoaded = true;
        this.cachedBlueprint = held.copy();
        this.base = null;
        this.resolved = null;
        this.tabs.clear();
        this.currentTab = 0;
        this.totalMaterials = List.of();
        this.totalNeeds.clear();
        this.summary = List.of();
        this.counts = Map.of();
        this.countRefresh = 0;
        this.tabScroll = 0;
        this.tabScrollTarget = 0;
        this.cardScroll = 0;
        this.cardScrollTarget = 0;
        this.lastCardTab = -1;
        if (!BlueprintItem.isWritten(held)) {
            return;
        }
        String vehicleId = BlueprintItem.getVehicleId(held);
        Map<String, String> parts = BlueprintItem.getParts(held);
        this.base = PackManager.getBase(vehicleId);
        if (this.base == null) {
            return;
        }
        this.resolved = PackManager.resolve(vehicleId, parts);
        buildTabs();
        this.totalMaterials = PackManager.latheMaterials(vehicleId, parts);
        for (Material m : this.totalMaterials) {
            this.totalNeeds.merge(m.item(), m.count(), Integer::sum);
        }
        if (this.resolved != null) {
            this.summary = VehicleSummary.build(this.base, this.resolved);
        }
    }

    private void buildTabs() {
        if (this.base == null) {
            return;
        }
        this.tabs.add(new LatheTab(Component.translatable("haloomnimotive.lathe.chassis"),
                PackManager.recipeMaterials(this.base.recipe(), 1)));
        if (this.resolved != null) {
            // Duplicate part names (e.g. two identical light weapons) get a " 2"/" 3" suffix so the
            // tabs stay distinguishable. Only added when there actually is a duplicate.
            Map<String, Integer> nameCounts = new HashMap<>();
            for (PartAppearance part : this.resolved.equippedParts().values()) {
                nameCounts.merge(part.displayName().getString(), 1, Integer::sum);
            }
            Map<String, Integer> seen = new HashMap<>();
            for (PartAppearance part : this.resolved.equippedParts().values()) {
                String name = part.displayName().getString();
                int n = seen.merge(name, 1, Integer::sum);
                Component label = nameCounts.getOrDefault(name, 1) > 1
                        ? Component.literal(name + " " + n)
                        : part.displayName();
                this.tabs.add(new LatheTab(label, PackManager.partMaterials(this.base, part)));
            }
        }
        this.tabs.add(new LatheTab(Component.translatable("haloomnimotive.lathe.key"),
                PackManager.keyMaterials()));
    }

    // --- Material state ---

    private boolean isCreative() {
        Player player = Minecraft.getInstance().player;
        return player != null && player.getAbilities().instabuild;
    }

    private int available(Item item) {
        return this.counts.getOrDefault(LatheMenu.itemKey(item), 0);
    }

    private int totalNeed(Item item) {
        return this.totalNeeds.getOrDefault(item, 0);
    }

    private boolean materialSatisfied(Item item) {
        return isCreative() || available(item) >= totalNeed(item);
    }

    private boolean tabRed(LatheTab tab) {
        for (Material m : tab.materials()) {
            if (!materialSatisfied(m.item())) {
                return true;
            }
        }
        return false;
    }

    private LatheTab currentTabData() {
        return this.currentTab >= 0 && this.currentTab < this.tabs.size()
                ? this.tabs.get(this.currentTab)
                : null;
    }

    private boolean currentTabIsConfirm() {
        return this.currentTab == this.tabs.size() && canConfirm();
    }

    private boolean canConfirm() {
        if (this.base == null || this.resolved == null || this.totalMaterials.isEmpty()) {
            return false;
        }
        if (isCreative()) {
            return true;
        }
        for (Material m : this.totalMaterials) {
            if (!materialSatisfied(m.item())) {
                return false;
            }
        }
        return true;
    }

    private void validateTabs() {
        if (this.tabs.isEmpty()) {
            this.currentTab = 0;
            return;
        }
        if (this.currentTab > this.tabs.size()
                || (this.currentTab == this.tabs.size() && !canConfirm())) {
            this.currentTab = 0;
        }
    }

    private void selectTab(int index) {
        if (index < 0) {
            return;
        }
        if (index < this.tabs.size() || (index == this.tabs.size() && canConfirm())) {
            this.currentTab = index;
        }
    }

    private void craftKey() {
        if (!canConfirm()) {
            return;
        }
        // The server validates again, consumes the materials, creates the key and closes the menu.
        PacketDistributor.sendToServer(new CreateVehiclePayload());
    }

    // --- Rendering ---

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        this.buttons.clear();
        this.hoverAreas.clear();
        refreshDesign();
        validateTabs();

        float scale = uiScale();
        if (scale <= 0.0f) {
            return;
        }

        List<TabEntry> tabEntries = buildTabEntries();
        updateScroll(maxTabScroll(tabEntries), maxCardScroll());

        // The content of a different tab starts at its left edge.
        if (this.currentTab != this.lastCardTab) {
            this.cardScroll = 0;
            this.cardScrollTarget = 0;
            this.lastCardTab = this.currentTab;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Only the gradient stretches: it fills the whole window, not just the 16:9 canvas.
        gg.blit(BG_TEXTURE, 0, 0, this.width, this.height, 0, 0, DESIGN_W, DESIGN_H, DESIGN_W, DESIGN_H);

        float left = uiLeft(scale);
        float top = uiTop(scale);
        enableCanvasScissor(gg, scale, left, top);

        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(left, top, 0.0f);
        pose.scale(scale, scale, 1.0f);

        gg.blit(LINE_TEXTURE, LINE_X, LINE_Y, 0, 0, LINE_W, LINE_H, LINE_W, LINE_H);
        gg.blit(TITLE_TEXTURE, TITLE_X, TITLE_Y, 0, 0, TITLE_W, TITLE_H, TITLE_W, TITLE_H);

        enableTabScissor(gg, scale, left, top);
        drawTabs(gg, tabEntries);
        gg.disableScissor();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        enableCardScissor(gg, scale, left, top);
        if (currentTabIsConfirm()) {
            drawConfirmCard(gg);
        } else {
            // Smooth horizontal scroll of the material row. The scissor stays fixed in screen space.
            pose.pushPose();
            pose.translate(-this.cardScroll, 0.0f, 0.0f);
            drawMaterialCards(gg);
            pose.popPose();
        }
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
        // Everything is drawn in renderBg so it stays inside the scaled canvas.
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

    // --- Tabs ---

    private List<TabEntry> buildTabEntries() {
        List<TabEntry> entries = new ArrayList<>();
        for (int i = 0; i < this.tabs.size(); i++) {
            LatheTab tab = this.tabs.get(i);
            int index = i;
            entries.add(new TabEntry(tab.label(), this.currentTab == i, tabRed(tab),
                    () -> selectTab(index)));
        }
        if (canConfirm()) {
            entries.add(new TabEntry(Component.translatable("haloomnimotive.lathe.confirm"),
                    this.currentTab == this.tabs.size(), false, () -> selectTab(this.tabs.size())));
        }
        return entries;
    }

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

        addClippedButton(Math.round(drawX), TAB_Y, width, TAB_TEXT_H,
                TAB_X, TAB_Y, DESIGN_W, TAB_Y + TAB_TEXT_H,
                List.of(entry.label()), entry.action());
    }

    // --- Material cards ---

    private void drawMaterialCards(GuiGraphics gg) {
        LatheTab tab = currentTabData();
        if (tab == null) {
            return;
        }
        List<Material> materials = tab.materials();
        for (int i = 0; i < materials.size(); i++) {
            int x = GRID_X + i * (CARD_W + CARD_GAP);
            int hoverX = Math.round(x - this.cardScroll);
            if (hoverX + CARD_W < GRID_X || hoverX > GRID_X + CARD_VIEWPORT_W) {
                continue; // outside the card viewport
            }
            drawMaterialCard(gg, materials.get(i), x, GRID_Y, hoverX);
        }
    }

    private void drawMaterialCard(GuiGraphics gg, Material material, int x, int y, int hoverX) {
        boolean ok = materialSatisfied(material.item());
        ResourceLocation texture = ok ? CARD_READY_TEXTURE : CARD_MISSING_TEXTURE;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(texture, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        ItemStack stack = new ItemStack(material.item());
        drawItemIcon(gg, stack, x, y);
        // The 96px item icon overlaps the baked-in top-right state badge; redraw a badge-only crop
        // (no translucent card fill) over the icon so the green check / red warning stays visible
        // without a second, whiter 30x28 fill rectangle. The count is drawn on top below.
        drawStateOverlay(gg, ok ? BADGE_READY_TEXTURE : BADGE_MISSING_TEXTURE, x, y);

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawNameBand(gg, stack.getHoverName(), x, y);
        drawQuantity(gg, material.count(), x, y);

        List<Component> tooltip = new ArrayList<>();
        tooltip.add(stack.getHoverName());
        if (isCreative()) {
            tooltip.add(Component.translatable("haloomnimotive.lathe.creative"));
        } else {
            tooltip.add(Component.translatable("haloomnimotive.lathe.material_status",
                    available(material.item()), totalNeed(material.item())));
        }
        addClippedHover(hoverX, y, CARD_W, CARD_H,
                GRID_X, GRID_Y, GRID_X + CARD_VIEWPORT_W, GRID_Y + CARD_VIEWPORT_H, tooltip);
    }

    // The 16x16 item icon is drawn at 6x (96x96), centred in the 118x131 upper area with margins.
    private void drawItemIcon(GuiGraphics gg, ItemStack stack, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(x + CARD_W / 2.0f, y + 66.0f, 100.0f);
        pose.scale(6.0f, 6.0f, 1.0f);
        gg.renderItem(stack, -8, -8);
        pose.popPose();
        RenderSystem.disableDepthTest();
    }

    // Badge-only 30x28 overlay (transparent background): the green check / red warning stays visible
    // over the 96px item icon, while the card fill is not painted a second time.
    private void drawStateOverlay(GuiGraphics gg, ResourceLocation badge, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(badge, x + 88, y, 0, 0, 30, 28, 30, 28);
    }

    // The material name sits in the card's opaque 20px bottom band, with 4px left/right padding.
    private void drawNameBand(GuiGraphics gg, Component name, int x, int y) {
        float scale = Math.min(1.0f, (CARD_W - 8) / (float) Math.max(1, this.font.width(name)));
        float width = this.font.width(name) * scale;
        float textX = x + (CARD_W - width) / 2.0f;
        float textY = y + 132.0f + (20.0f - this.font.lineHeight * scale) / 2.0f;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(textX, textY, 200.0f);
        pose.scale(scale, scale, 1.0f);
        gg.drawString(this.font, name, 0, 0, 0xFF1A1A1A, false);
        pose.popPose();
    }

    // Required count in (89,3)-(111,25): one centred number, with padding and auto-shrink for 3+ digits.
    private void drawQuantity(GuiGraphics gg, int count, int x, int y) {
        String text = Integer.toString(count);
        float scale = Math.min(1.0f, 16.0f / (float) Math.max(1, this.font.width(text)));
        float width = this.font.width(text) * scale;
        float textX = x + 100.0f - width / 2.0f;
        float textY = y + 3.0f + (22.0f - this.font.lineHeight * scale) / 2.0f;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(textX, textY, 200.0f);
        pose.scale(scale, scale, 1.0f);
        gg.drawString(this.font, text, 0, 0, 0xFFFFFFFF, true);
        pose.popPose();
    }

    private void drawConfirmCard(GuiGraphics gg) {
        if (this.base == null) {
            return;
        }
        int x = GRID_X;
        int y = GRID_Y;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_READY_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);
        drawChassisIcon(gg, this.base.icon(), x, y);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawNameBand(gg, baseName(), x, y);
        addClippedButton(x, y, CARD_W, CARD_H,
                GRID_X, GRID_Y, GRID_X + CARD_VIEWPORT_W, GRID_Y + CARD_VIEWPORT_H,
                this.summary, this::craftKey);
    }

    private Component baseName() {
        return this.base == null
                ? Component.empty()
                : Component.translatableWithFallback("haloomnimotive.base." + this.base.id(), this.base.id());
    }

    // The chassis icon on the confirm card is fitted (never upscaled) into the 118x131 icon area.
    private void drawChassisIcon(GuiGraphics gg, ResourceLocation icon, int x, int y) {
        if (icon == null) {
            return;
        }
        int[] size = iconSize(icon);
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            return;
        }
        int areaW = CARD_W - 16;
        int areaH = 131 - 16;
        float fit = Math.min(1.0f, Math.min(areaW / (float) size[0], areaH / (float) size[1]));
        int w = Math.max(1, Math.round(size[0] * fit));
        int h = Math.max(1, Math.round(size[1] * fit));
        // 11-arg blit: the 9-arg overload would treat the destination size as the UV span.
        gg.blit(icon, x + (CARD_W - w) / 2, y + (131 - h) / 2,
                w, h, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
    }

    // --- Top-right selected-modification strip ---

    private List<SelectedIcon> selectedIcons() {
        List<SelectedIcon> icons = new ArrayList<>();
        if (this.base != null && this.base.icon() != null) {
            icons.add(new SelectedIcon(this.base.icon(), baseName()));
        }
        if (this.resolved != null) {
            for (PartAppearance part : this.resolved.equippedParts().values()) {
                if (part.icon() != null) {
                    icons.add(new SelectedIcon(part.icon(), part.displayName()));
                }
            }
        }
        return icons;
    }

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
            gg.blit(icon.icon(), x, SELECTED_ICON_TOP,
                    w, SELECTED_ICON_HEIGHT, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
            this.hoverAreas.add(new HoverArea(x, SELECTED_ICON_TOP, w, SELECTED_ICON_HEIGHT,
                    List.of(icon.name())));
            x += w + SELECTED_ICON_GAP;
        }
    }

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

    // --- Scaling / hit testing ---

    private float uiScale() {
        return Math.min(this.width / (float) DESIGN_W, this.height / (float) DESIGN_H);
    }

    private float uiLeft(float scale) {
        return (this.width - DESIGN_W * scale) / 2.0f;
    }

    private float uiTop(float scale) {
        return (this.height - DESIGN_H * scale) / 2.0f;
    }

    private double designX(double mouseX) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseX - uiLeft(scale)) / scale;
    }

    private double designY(double mouseY) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseY - uiTop(scale)) / scale;
    }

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

    private void addClippedHover(int x, int y, int w, int h,
                                 int clipX0, int clipY0, int clipX1, int clipY1,
                                 List<Component> tooltip) {
        int x0 = Math.max(x, clipX0);
        int y0 = Math.max(y, clipY0);
        int x1 = Math.min(x + w, clipX1);
        int y1 = Math.min(y + h, clipY1);
        if (x1 > x0 && y1 > y0) {
            this.hoverAreas.add(new HoverArea(x0, y0, x1 - x0, y1 - y0, tooltip));
        }
    }

    private boolean isHovered(Clickable button, double mouseX, double mouseY) {
        return isHovered(button.x(), button.y(), button.w(), button.h(), mouseX, mouseY);
    }

    private boolean isHovered(int x, int y, int w, int h, double mouseX, double mouseY) {
        double dx = designX(mouseX);
        double dy = designY(mouseY);
        if (dx < 0.0 || dx >= DESIGN_W || dy < 0.0 || dy >= DESIGN_H) {
            return false;
        }
        return dx >= x && dx < x + w && dy >= y && dy < y + h;
    }

    // --- Scrolling ---

    private int maxCardScroll() {
        if (currentTabIsConfirm()) {
            return 0;
        }
        LatheTab tab = currentTabData();
        if (tab == null) {
            return 0;
        }
        int n = tab.materials().size();
        int content = n * CARD_W + Math.max(0, n - 1) * CARD_GAP;
        return Math.max(0, content - CARD_VIEWPORT_W);
    }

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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double dx = designX(mouseX);
        double dy = designY(mouseY);
        if (dx < 0.0 || dx >= DESIGN_W || dy < 0.0 || dy >= DESIGN_H) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        double amount = scrollY != 0.0 ? -scrollY : scrollX;
        if (amount == 0.0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        // The tab band is the clickable text row; allow a little extra above/below it.
        if (dy >= TAB_Y - 4 && dy <= TAB_Y + TAB_TEXT_H + 4 && dx >= TAB_X) {
            float max = maxTabScroll(buildTabEntries());
            if (max <= 0.0f) {
                return false;
            }
            this.tabScrollTarget = clamp(this.tabScrollTarget + (float) amount * TAB_SCROLL_STEP, 0.0f, max);
            return true;
        }
        // Material cards: one 122px step per notch, smoothly eased.
        if (dy >= GRID_Y && dy <= GRID_Y + CARD_VIEWPORT_H
                && dx >= GRID_X && dx <= GRID_X + CARD_VIEWPORT_W) {
            float max = maxCardScroll();
            if (max <= 0.0f) {
                return false;
            }
            this.cardScrollTarget = clamp(this.cardScrollTarget + (float) amount * CARD_SCROLL_STEP, 0.0f, max);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // --- Mouse / hover ---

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
            for (HoverArea area : this.hoverAreas) {
                if (isHovered(area.x(), area.y(), area.w(), area.h(), mouseX, mouseY)) {
                    gg.renderTooltip(this.font, area.tooltip(), Optional.empty(), mouseX, mouseY);
                    break;
                }
            }
        }
    }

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
}
