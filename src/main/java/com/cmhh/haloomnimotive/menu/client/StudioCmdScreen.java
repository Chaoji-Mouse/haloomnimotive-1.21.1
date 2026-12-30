package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleTuning;
import com.cmhh.haloomnimotive.menu.StudioCmdMenu;
import com.cmhh.haloomnimotive.network.StudioEditPayload;
import com.cmhh.haloomnimotive.network.StudioInfoPayload;
import com.cmhh.haloomnimotive.network.StudioRefreshPayload;
import com.cmhh.haloomnimotive.network.StudioTuneInfoPayload;
import com.cmhh.haloomnimotive.network.StudioTunePayload;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Studio console GUI: the LATHE's screen with its own title art. Same 720x405 canvas, same pieces:
//   (0,123)    720x16  white_line_bg.png
//   (58,89)    364x26  cmd_text.png             (the lathe's lathe_text.png slot, own art)
//   (58,127)   tab row: page 1 "载具详细", page 2 "载具调教" (the parked vehicle's tune sliders),
//               then one tab per linked gas station, and the LAST tab is 编辑工作室.
//   (58,147)   CARD ROW, exactly the lathe's material cards: 118x152, 4px apart, horizontally scrollable.
//              Card 0 is the lathe-style big button (latheh5_btn.png) that re-scans the studio; the rest are
//              one card per row - the chassis, then every equipped part - drawn with the lathe's ready card
//              (latheh5_btn_c.png), or its warning card (latheh5_btn_r.png) for a damaged part / a problem
//              row. Icon fitted into the 118x131 area, label in the 20px bottom band, hover = detail lines.
//   top right  the parked vehicle's part icons, the slot the lathe uses for its selected icons.
//
// The rows come from the server (StudioInfoPayload): the client cannot resolve a vehicle it is not tracking,
// so the console scans on the server and streams label + tooltip pairs. The big button asks for a fresh scan.
public class StudioCmdScreen extends AbstractContainerScreen<StudioCmdMenu> {
    private static final int DESIGN_W = 720;
    private static final int DESIGN_H = 405;

    private static final int LINE_X = 0, LINE_Y = 123, LINE_W = 720, LINE_H = 16;
    private static final int TITLE_X = 58, TITLE_Y = 89, TITLE_W = 364, TITLE_H = 26;
    private static final int TAB_X = 58, TAB_Y = 127;

    // Identical to LatheScreen's card grid.
    private static final int CARD_W = 118, CARD_H = 152, CARD_GAP = 4;
    private static final int GRID_X = 58, GRID_Y = 147;
    private static final int CARD_VIEWPORT_W = DESIGN_W - GRID_X;
    private static final int CARD_VIEWPORT_H = CARD_H;

    private static final int ICON_RIGHT = 662;
    private static final int ICON_TOP = 38;
    private static final int ICON_HEIGHT = 18; // the lathe's selected-icon height
    private static final int ICON_GAP = 4;

    private static final ResourceLocation BG_TEXTURE = guiTexture("smooth_dark_bg.png");
    private static final ResourceLocation LINE_TEXTURE = guiTexture("white_line_bg.png");
    private static final ResourceLocation TITLE_TEXTURE = guiTexture("cmd_text.png");
    // The lathe's plain card texture, used for every row card (the user asked for this exact art).
    private static final ResourceLocation CARD_TEXTURE = guiTexture("latheh5_btn.png");

    // Text drawn ON a card is white (the card art is a pale plate); the ONE exception is the bottom name band,
    // an opaque light strip, which keeps its dark text - see drawNameBand.
    private static final int TEXT_ON_CARD = 0xFFFFFFFF;
    private static final int TEXT_ON_BAND = 0xFF1A1A1A;

    private static ResourceLocation guiTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/" + name);
    }

    // The last payload the server sent. A single static slot: the screen is the only consumer.
    @Nullable
    private static StudioInfoPayload latest;

    public static void accept(StudioInfoPayload payload) {
        latest = payload;
    }

    // The tune page's data (StudioTuneInfoPayload): the same single-slot pattern as `latest`.
    @Nullable
    private static StudioTuneInfoPayload tuneInfo;

    public static void acceptTuneInfo(StudioTuneInfoPayload payload) {
        tuneInfo = payload;
    }

    @Nullable
    private StudioTuneInfoPayload tuneInfoForThis() {
        if (tuneInfo == null) {
            return null;
        }
        BlockPos pos = this.menu.pos();
        if (!pos.equals(BlockPos.ZERO) && !pos.equals(tuneInfo.pos())) {
            return null;
        }
        return tuneInfo;
    }

    // 0 = 载具详细, 1 = 载具调教, 2..n+1 = 加油站1..n (one per linked gas station), n+2 = 编辑工作室 (always last).
    private int currentPage;
    private final List<TabArea> tabs = new ArrayList<>();
    private final List<HoverArea> hovers = new ArrayList<>();
    private final List<EditButton> editButtons = new ArrayList<>();
    // Pending width/depth shown on the edit page. Only replaced when the server dimensions change, so an
    // auto-refresh cannot wipe out edits the player has not applied yet.
    private int pendingWidth = -1;
    private int pendingDepth = -1;
    private int lastWidth = -1;
    private int lastDepth = -1;
    private static final int EDIT_APPLY = 4, EDIT_RESET = 5;
    private record EditButton(int x, int y, int w, int h, int action) {
    }
    // One draggable slider of the 载具调教 page: its hit band, the track it maps onto, and its notch
    // slot in the pending array (0..12 fixed, 13+i = gear i).
    private record TuneSlider(int hitX, int hitY, int hitW, int hitH, int trackX, int slot, int min, int max) {
    }
    // Draggable discrete sliders (3..16). 0 = none, 1 = width, 2 = depth.
    private static final int SLIDER_X = 190, SLIDER_W = 260, SLIDER_H = 10;
    private static final int SLIDER_W_Y = 166, SLIDER_D_Y = 220;
    private static final int SLIDER_MIN = 3, SLIDER_MAX = 16;
    private int draggingSlider = 0;
    // --- 载具调教 (the second page) ---
    private static final int TUNE_APPLY = 6, TUNE_RESET = 7, TUNE_ELEC = 8;
    // ONE slider per row (user: "一排只放一个"); the list scrolls when it outgrows the viewport.
    // Each row is a three-line block (user: "滑条上方显示名称，下方显示数值，左右显示影响"):
    // name above, [low-effect] track [high-effect] in the middle, notch value below.
    private static final int TUNE_TX = 150;
    private static final int TTRACK_W = 260, TSLIDER_H = 10;
    // Row pitch 48: the three lines take 36px, leaving a clear 12px gap between rows - at 38 the
    // blocks visually bled into each other and the labels misled (user: "每一排距离拉大点").
    private static final int TROW0_Y = 150, TROW_STEP = 48;
    private static final int TUNE_VIEW_BOTTOM = 366;
    private final List<TuneSlider> tuneSliders = new ArrayList<>();
    private final List<EditButton> tuneButtons = new ArrayList<>();
    private final List<EditButton> tuneFixedButtons = new ArrayList<>();
    private int[] pendingTune;
    private int[] lastTune;
    private int draggingTuneSlot = -1;
    private float tuneScroll;
    private float tuneScrollTarget;
    private float tuneMaxScroll;
    private final Map<ResourceLocation, int[]> iconSizes = new HashMap<>();
    private float cardScroll;
    private float cardScrollTarget;
    // The refresh button is gone, so the screen re-asks the server every two seconds while it is open.
    private int refreshCooldown;

    // `scrolled` = the area moves with the card row (so the hit test adds cardScroll); the top-right icons
    // are fixed, so their areas must NOT be offset by it.
    private record HoverArea(int x, int y, int w, int h, List<Component> tooltip, boolean scrolled) {
    }

    // A page tab in the tab row.
    private record TabArea(int x, int y, int w, int h, int page) {
    }

    public StudioCmdScreen(StudioCmdMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = DESIGN_W;
        this.imageHeight = DESIGN_H;
    }

    @Override
    protected void init() {
        super.init();
        this.refresh();
    }

    private void refresh() {
        try {
            PacketDistributor.sendToServer(new StudioRefreshPayload(this.menu.pos()));
        } catch (RuntimeException e) {
            HaloOmniMotive.LOGGER.warn("Studio console refresh failed: {}", e.toString());
        }
    }

    // Rows for THIS console only; a payload for another console is ignored.
    private List<StudioInfoPayload.Row> rows() {
        if (latest == null) {
            return List.of();
        }
        BlockPos pos = this.menu.pos();
        if (!pos.equals(BlockPos.ZERO) && !pos.equals(latest.pos())) {
            return List.of();
        }
        return latest.rows();
    }

    // --- Layout helpers (the lathe's scaling scheme) ---

    private float uiScale() {
        return Math.min(this.width / (float) DESIGN_W, this.height / (float) DESIGN_H);
    }

    private float uiLeft(float scale) {
        return (this.width - DESIGN_W * scale) / 2.0f;
    }

    private float uiTop(float scale) {
        return (this.height - DESIGN_H * scale) / 2.0f;
    }

    private static float maxCardScroll(int cards) {
        return Math.max(0.0f, cards * (CARD_W + CARD_GAP) - CARD_GAP - CARD_VIEWPORT_W);
    }

    // --- Rendering ---

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        this.hovers.clear();
        float scale = uiScale();
        if (scale <= 0.0f) {
            return;
        }
        this.autoRefresh();
        List<StudioInfoPayload.Row> rows = this.rows();
        List<StudioInfoPayload.Station> stations = this.stations();
        int editPage = stations.size() + 2;
        if (this.currentPage < 0 || this.currentPage > editPage) {
            this.currentPage = 0; // a station vanished: fall back to the vehicle page
        }
        this.syncPendingFromServer();
        int cards = this.currentPage == 0 ? rows.size()
                : (this.currentPage == editPage || this.currentPage == 1 ? 0 : 2); // station page: the station card + its capacity card
        this.cardScroll = Math.max(0.0f,
                Math.min(maxCardScroll(cards), this.cardScroll + (this.cardScrollTarget - this.cardScroll) * 0.35f));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.blit(BG_TEXTURE, 0, 0, this.width, this.height, 0, 0, DESIGN_W, DESIGN_H, DESIGN_W, DESIGN_H);

        float left = uiLeft(scale);
        float top = uiTop(scale);
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(left, top, 0.0f);
        pose.scale(scale, scale, 1.0f);

        gg.blit(LINE_TEXTURE, LINE_X, LINE_Y, 0, 0, LINE_W, LINE_H, LINE_W, LINE_H);
        gg.blit(TITLE_TEXTURE, TITLE_X, TITLE_Y, 0, 0, TITLE_W, TITLE_H, TITLE_W, TITLE_H);
        drawTabs(gg, stations);

        if (this.currentPage == editPage) {
            this.drawEditPage(gg);
        } else if (this.currentPage == 1) {
            this.drawTunePage(gg, scale, left, top);
        } else {
            enableCardScissor(gg, scale, left, top);
            pose.pushPose();
            pose.translate(-this.cardScroll, 0.0f, 0.0f);
            if (this.currentPage == 0) {
                for (int i = 0; i < rows.size(); i++) {
                    drawRowCard(gg, rows.get(i), GRID_X + i * (CARD_W + CARD_GAP), GRID_Y);
                }
            } else {
                StudioInfoPayload.Station station = stations.get(this.currentPage - 2);
                drawStationCard(gg, station, this.currentPage - 1, GRID_X, GRID_Y);
                drawCapacityCard(gg, station, GRID_X + CARD_W + CARD_GAP, GRID_Y);
            }
            pose.popPose();
            gg.disableScissor();
        }

        drawTopIcons(gg, rows);
        pose.popPose();
    }

    private void drawRowCard(GuiGraphics gg, StudioInfoPayload.Row row, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        Component label = translate(row.label());
        ResourceLocation icon = iconOf(row);
        if (icon != null) {
            drawFittedIcon(gg, icon, x, y);
        } else {
            // No authored icon: the label goes in the icon area instead of leaving the card empty.
            poseScaledText(gg, label, x + CARD_W / 2.0f, y + 60.0f, 1.3f, TEXT_ON_CARD);
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawNameBand(gg, label, x, y);

        List<Component> tooltip = new ArrayList<>();
        for (String line : row.tooltip()) {
            if (!line.isEmpty() && !line.startsWith("icon:")) {
                tooltip.add(translate(line));
            }
        }
        this.hovers.add(new HoverArea(x, y, CARD_W, CARD_H, tooltip, true));
    }

    // Parts keep their localized name in the CONTENT PACK (data/attachments/.../<file>.json "name"), not in the
    // mod lang file, so it is looked up through PackManager exactly like PartAppearance.displayName does.
    private static Component partName(String partId) {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        String name = com.cmhh.haloomnimotive.pack.PackManager.partLocalizedName(partId, lang);
        return Component.literal(name == null ? partId : name);
    }
    // A row's label / tooltip line is resolved ON THE CLIENT, from this client's own language and pack data:
    //   chassis|<baseId>        -> the chassis name (haloomnimotive.base.<id>, falling back to the id)
    //   part|<slotTag>|<partId> -> "<slot name> - <part name>", with BOTH translated: the slot from
    //                              haloomnimotive.tag.<slot>, the part from haloomnimotive.part.<partId>
    //   k:<langKey>|<args...>   -> a plain translation key with its arguments
    //   <anything else>         -> verbatim text
    private static Component translate(String line) {
        if (line == null || line.isEmpty()) {
            return Component.empty();
        }
        if (line.startsWith("chassis|")) {
            String id = line.substring("chassis|".length());
            return Component.translatableWithFallback("haloomnimotive.base." + id, id);
        }
        if (line.startsWith("part|")) {
            String[] parts = line.split("\\|", 3);
            String slotKey = parts.length > 1 ? parts[1] : "";
            String partId = parts.length > 2 ? parts[2] : "";
            Component slot = Component.translatableWithFallback("haloomnimotive.tag." + slotKey, slotKey);
            Component part = partName(partId);
            return Component.translatable("haloomnimotive.studio.row.part", slot, part);
        }
        String body = line.startsWith("k:") ? line.substring(2) : line;
        String[] parts = body.split("\\|");
        if (parts.length == 1) {
            return Component.translatableWithFallback(parts[0], body);
        }
        Object[] args = new Object[parts.length - 1];
        System.arraycopy(parts, 1, args, 0, args.length);
        return Component.translatable(parts[0], args);
    }

    // The row's icon, carried as an "icon:<texture>" tooltip line (see StudioCmdBlockEntity.vehicleRows).
    @Nullable
    private static ResourceLocation iconOf(StudioInfoPayload.Row row) {
        for (String line : row.tooltip()) {
            if (line.startsWith("icon:")) {
                return ResourceLocation.tryParse(line.substring(5));
            }
        }
        return null;
    }

    // Fit the icon into the 118x131 icon area, centred - the lathe does the same for its chassis icon.
    private void drawFittedIcon(GuiGraphics gg, ResourceLocation icon, int x, int y) {
        int[] size = iconSize(icon);
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            return;
        }
        int areaW = CARD_W - 16;
        int areaH = 131 - 16;
        float scale = Math.min(areaW / (float) size[0], areaH / (float) size[1]);
        scale = Math.min(scale, 6.0f);
        float drawW = size[0] * scale;
        float drawH = size[1] * scale;
        float drawX = x + (CARD_W - drawW) / 2.0f;
        float drawY = y + 66.0f - drawH / 2.0f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(drawX, drawY, 100.0f);
        pose.scale(scale, scale, 1.0f);
        gg.blit(icon, 0, 0, 0, 0, size[0], size[1], size[0], size[1]);
        pose.popPose();
    }

    // Same as the lathe: the icon's real pixel size decides how it is fitted.
    @Nullable
    private int[] iconSize(ResourceLocation icon) {
        if (this.iconSizes.containsKey(icon)) {
            return this.iconSizes.get(icon);
        }
        int[] size;
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(icon);
            if (resource.isPresent()) {
                try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                    size = new int[]{image.getWidth(), image.getHeight()};
                }
            } else {
                size = null;
            }
        } catch (Exception e) {
            size = null;
        }
        this.iconSizes.put(icon, size);
        return size;
    }

    // The card's opaque 20px bottom band, text auto-shrunk to fit 4px padding (the lathe's rule). This is the
    // ONE piece of card text that stays dark - the band is a light strip, so white would disappear on it.
    private void drawNameBand(GuiGraphics gg, Component name, int x, int y) {
        float scale = Math.min(1.0f, (CARD_W - 8) / (float) Math.max(1, this.font.width(name)));
        float width = this.font.width(name) * scale;
        float textX = x + (CARD_W - width) / 2.0f;
        float textY = y + 132.0f + (20.0f - this.font.lineHeight * scale) / 2.0f;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(textX, textY, 200.0f);
        pose.scale(scale, scale, 1.0f);
        gg.drawString(this.font, name, 0, 0, TEXT_ON_BAND, false);
        pose.popPose();
    }

    private void poseScaledText(GuiGraphics gg, Component text, float centreX, float centreY, float scale, int colour) {
        float width = this.font.width(text) * scale;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(centreX - width / 2.0f, centreY - this.font.lineHeight * scale / 2.0f, 200.0f);
        pose.scale(scale, scale, 1.0f);
        // Always with the drop shadow: the card art is a pale plate, so white text needs the shadow to read.
        gg.drawString(this.font, text, 0, 0, colour, true);
        pose.popPose();
    }

    private void enableCardScissor(GuiGraphics gg, float scale, float left, float top) {
        int x0 = (int) Math.floor(left + GRID_X * scale);
        int y0 = (int) Math.floor(top + GRID_Y * scale);
        int x1 = (int) Math.ceil(left + (GRID_X + CARD_VIEWPORT_W) * scale);
        int y1 = (int) Math.ceil(top + (GRID_Y + CARD_VIEWPORT_H) * scale);
        gg.enableScissor(x0, y0, x1, y1);
    }

    // --- Pages ---

    private List<StudioInfoPayload.Station> stations() {
        if (latest == null) {
            return List.of();
        }
        BlockPos pos = this.menu.pos();
        if (!pos.equals(BlockPos.ZERO) && !pos.equals(latest.pos())) {
            return List.of();
        }
        return latest.stations();
    }

    // The tab row: 载具详细, 载具调教, one tab per linked gas station, and the LAST tab is 编辑工作室.
    private void drawTabs(GuiGraphics gg, List<StudioInfoPayload.Station> stations) {
        this.tabs.clear();
        int x = TAB_X;
        for (int page = 0; page <= stations.size() + 1; page++) {
            Component name = page == 0
                    ? Component.translatable("haloomnimotive.studio.page.detail")
                    : page == 1
                    ? Component.translatable("haloomnimotive.studio.page.tune")
                    : Component.translatable("haloomnimotive.studio.page.station", page - 1);
            int w = this.font.width(name);
            gg.drawString(this.font, name, x, TAB_Y, page == this.currentPage ? 0xFFFFFFFF : 0xFF9A9A9A, false);
            this.tabs.add(new TabArea(x, TAB_Y, w, this.font.lineHeight, page));
            x += w + 14;
        }
        int editPage = stations.size() + 2;
        Component editName = Component.translatable("haloomnimotive.studio.page.edit");
        int w = this.font.width(editName);
        gg.drawString(this.font, editName, x, TAB_Y, editPage == this.currentPage ? 0xFFFFFFFF : 0xFF9A9A9A, false);
        this.tabs.add(new TabArea(x, TAB_Y, w, this.font.lineHeight, editPage));
    }

    // --- Edit-studio page -------------------------------------------------------------------------

    private StudioInfoPayload latestForThis() {
        if (latest == null) {
            return null;
        }
        BlockPos pos = this.menu.pos();
        if (!pos.equals(BlockPos.ZERO) && !pos.equals(latest.pos())) {
            return null;
        }
        return latest;
    }

    // Take width/depth from the server only when they actually changed (or on first payload).
    private void syncPendingFromServer() {
        StudioInfoPayload info = this.latestForThis();
        if (info == null) {
            return;
        }
        if (this.lastWidth < 0 || this.lastDepth < 0
                || info.width() != this.lastWidth || info.depth() != this.lastDepth) {
            this.lastWidth = info.width();
            this.lastDepth = info.depth();
            this.pendingWidth = info.width();
            this.pendingDepth = info.depth();
        } else if (this.pendingWidth < 0 || this.pendingDepth < 0) {
            this.pendingWidth = this.lastWidth;
            this.pendingDepth = this.lastDepth;
        }
    }

    private void sendEdit() {
        int w = Math.max(3, Math.min(16, this.pendingWidth));
        int d = Math.max(3, Math.min(16, this.pendingDepth));
        try {
            PacketDistributor.sendToServer(new StudioEditPayload(this.menu.pos(), w, d));
        } catch (RuntimeException e) {
            HaloOmniMotive.LOGGER.warn("Studio edit failed: {}", e.toString());
        }
    }

    private void drawEditButton(GuiGraphics gg, Component label, int x, int y, int w, int h) {
        gg.fill(x, y, x + w, y + h, 0xFF5A6E82);
        gg.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF1E3347);
        int tw = this.font.width(label);
        gg.drawString(this.font, label, x + (w - tw) / 2, y + (h - this.font.lineHeight) / 2, 0xFFFFFFFF, false);
    }

    private void drawEditPage(GuiGraphics gg) {
        this.editButtons.clear();
        this.syncPendingFromServer();
        StudioInfoPayload info = this.latestForThis();
        if (info == null || this.pendingWidth < 0) {
            gg.drawString(this.font, Component.translatable("haloomnimotive.studio.waiting"), GRID_X, GRID_Y + 30,
                    0xFFDFDFDF, false);
            return;
        }
        int white = 0xFFFFFFFF;
        gg.drawString(this.font, Component.translatable("haloomnimotive.studio.edit.width"), GRID_X + 20, 166, white, false);
        this.drawSlider(gg, SLIDER_W_Y, this.pendingWidth);
        gg.drawString(this.font, Component.translatable("haloomnimotive.studio.edit.length"), GRID_X + 20, 220, white, false);
        this.drawSlider(gg, SLIDER_D_Y, this.pendingDepth);

        Component apply = Component.translatable("haloomnimotive.studio.edit.apply");
        this.drawEditButton(gg, apply, 190, 274, 110, 28);
        this.editButtons.add(new EditButton(190, 274, 110, 28, EDIT_APPLY));
        Component reset = Component.translatable("haloomnimotive.studio.edit.reset");
        this.drawEditButton(gg, reset, 316, 274, 86, 28);
        this.editButtons.add(new EditButton(316, 274, 86, 28, EDIT_RESET));

        gg.drawString(this.font, Component.translatable("haloomnimotive.studio.edit.hint"), GRID_X + 20, 320,
                0xFFBDBDBD, false);
        // Current size line
        gg.drawString(this.font, Component.translatable("haloomnimotive.studio.tip.floorSize",
                info.width(), info.depth()), GRID_X + 20, 142, 0xFFD0D0D0, false);
        String notice = info.notice();
        if (notice != null && !notice.isEmpty()) {
            boolean error = !notice.equals("haloomnimotive.studio.edit.updated");
            int color = error ? 0xFFFF7070 : 0xFF7FE08A;
            gg.drawString(this.font, Component.translatable(notice), GRID_X + 20, 346, color, false);
        }
    }

    // --- 载具调教 page (the parked vehicle's TUNE) -------------------------------------------------
    // ONE slider per row (user: "一排只放一个"), the page scrolls vertically when the rows outgrow
    // the viewport, and every value shows ONLY its notch ("+1/+2/-1/-2") - the computed rates stay
    // internal (user: "每一个值只给玩家看+1+2-1-2"). Row order = how often a driver touches them
    // and how self-explanatory they are: handling feel first, then the electronics master switch,
    // the turbo pair, the shift lines, the ballast pair, the final drive, the per-gear tail.
    private void drawTunePage(GuiGraphics gg, float scale, float left, float top) {
        this.tuneSliders.clear();
        this.tuneButtons.clear();
        this.tuneFixedButtons.clear();
        StudioTuneInfoPayload info = this.tuneInfoForThis();
        if (info == null) {
            gg.drawString(this.font, Component.translatable("haloomnimotive.studio.waiting"), GRID_X, GRID_Y + 30,
                    0xFFDFDFDF, false);
            return;
        }
        if (!info.hasVehicle()) {
            gg.drawString(this.font, Component.translatable("haloomnimotive.studio.tune.noVehicle"), GRID_X,
                    GRID_Y + 30, 0xFFDFDFDF, false);
            return;
        }
        this.syncPendingTuneFromServer(info);
        int[] p = this.pendingTune;
        if (p == null) {
            gg.drawString(this.font, Component.translatable("haloomnimotive.studio.waiting"), GRID_X, GRID_Y + 30,
                    0xFFDFDFDF, false);
            return;
        }
        int ballast = (p[7] + p[8]) * 50;
        gg.drawString(this.font, Component.translatable("haloomnimotive.studio.tune.massLine",
                Math.round(info.baseMass()), Math.max(50, Math.round(info.baseMass()) + ballast)),
                GRID_X + 20, 142, 0xFFD0D0D0, false);

        // The rows are laid out in CONTENT coordinates and drawn at `y - tuneScroll` inside a
        // scissor; the hit bands registered this frame match exactly what is on screen.
        boolean driveBias = info.driveBiasCapable() && p.length > 13;
        int rows = 12 + (driveBias ? 1 : 0) + Math.min(info.gearCount(), VehicleTuning.MAX_GEARS);
        int contentBottom = TROW0_Y + (rows - 1) * TROW_STEP + TSLIDER_H + 6;
        this.tuneMaxScroll = Math.max(0.0f, contentBottom - TUNE_VIEW_BOTTOM);
        this.tuneScrollTarget = Math.max(0.0f, Math.min(this.tuneMaxScroll, this.tuneScrollTarget));
        this.tuneScroll += (this.tuneScrollTarget - this.tuneScroll) * 0.35f;
        if (this.tuneMaxScroll <= 0.0f) {
            this.tuneScroll = 0.0f;
        }
        int scroll = Math.round(this.tuneScroll);
        int y = TROW0_Y - scroll;

        int x0 = (int) Math.floor(left + GRID_X * scale);
        int y0 = (int) Math.floor(top + GRID_Y * scale);
        int x1 = (int) Math.ceil(left + 714 * scale);
        int y1 = (int) Math.ceil(top + TUNE_VIEW_BOTTOM * scale);
        gg.enableScissor(x0, y0, x1, y1);
        y = this.drawTuneRow(gg, y, 0, 0, 10, p[0], "haloomnimotive.studio.tune.lock",
                "haloomnimotive.studio.tune.side.lock.low", "haloomnimotive.studio.tune.side.lock.high");
        y = this.drawTuneRow(gg, y, 1, -8, 8, p[1], "haloomnimotive.studio.tune.bias",
                "haloomnimotive.studio.tune.side.bias.low", "haloomnimotive.studio.tune.side.bias.high");
        // 驱动重心 (drive torque distribution, the chassis driveTorqueBias - m12's 0.7 = 30/70
        // front/rear). Only drawn when the wheels span a front/rear axle; a tracked hull or a
        // single-axle layout has no front/rear drive to shift, so the row is simply absent.
        if (driveBias) {
            y = this.drawTuneRow(gg, y, 13, -8, 8, p[13], "haloomnimotive.studio.tune.driveBias",
                    "haloomnimotive.studio.tune.side.drive.low", "haloomnimotive.studio.tune.side.drive.high");
        }
        // VALUE = THE NAMED THING (user: "不锁应该是0", "abs介入强反而是负的"): amount sliders read
        // 0 = none of the effect and bigger = more of it (lock 0..10, ABS / TC 0..10). Balance
        // sliders stay centred: 0 = stock/neutral, NEGATIVE = the stable grippy end, POSITIVE =
        // the slidy end - that is where 左抓右甩 still applies (this row: 不足 = negative, 过度 =
        // positive). The rate rows' mappings were reverted to match their names.
        y = this.drawTuneRow(gg, y, 2, -8, 8, p[2], "haloomnimotive.studio.tune.balance",
                "haloomnimotive.studio.tune.side.balance.low", "haloomnimotive.studio.tune.side.balance.high");
        y = this.drawTuneRow(gg, y, 3, 0, 10, p[3], "haloomnimotive.studio.tune.abs",
                "haloomnimotive.studio.tune.side.abs.low", "haloomnimotive.studio.tune.side.abs.high");
        y = this.drawTuneRow(gg, y, 4, 0, 10, p[4], "haloomnimotive.studio.tune.tc",
                "haloomnimotive.studio.tune.side.tc.low", "haloomnimotive.studio.tune.side.tc.high");
        // The ONE master switch, named 方向视角操控 (the halo view steering; user: "电子设备全部合为
        // 一个" - one switch carries the whole electronics suite: TC, ABS and the drift stability
        // curve all follow it). Greyed out when the vehicle has no electronic part at all.
        Component elecName = Component.translatable("haloomnimotive.studio.tune.electronics");
        gg.drawString(this.font, elecName, TUNE_TX + (TTRACK_W - this.font.width(elecName)) / 2, y,
                info.electronicsCapable() ? 0xFFFFFFFF : 0xFF8A97A3, false);
        if (info.electronicsCapable()) {
            Component state = Component.translatable(p[9] != 0
                    ? "haloomnimotive.studio.tune.on" : "haloomnimotive.studio.tune.off");
            int btnX = TUNE_TX + (TTRACK_W - 84) / 2;
            this.drawEditButton(gg, state, btnX, y + 10, 84, 18);
            if (y + 28 >= GRID_Y && y + 10 <= TUNE_VIEW_BOTTOM) {
                this.tuneButtons.add(new EditButton(btnX, y + 10, 84, 18, TUNE_ELEC));
            }
        } else {
            Component none = Component.translatable("haloomnimotive.studio.tune.none");
            gg.drawString(this.font, none, TUNE_TX + (TTRACK_W - this.font.width(none)) / 2, y + 15,
                    0xFF8A97A3, false);
        }
        y += TROW_STEP;
        // The turbo is ONE slider (user: "涡轮前后端应该只用一根滑条"): the whole boost window
        // (spin-up + full-boost) slides along the rev range together - left = 前段 (early, low-rpm
        // boost), right = 后段 (late, high-rpm surge). The drag mirrors the notch into both slots.
        boolean turbo = info.hasTurbo();
        y = this.drawTuneRow(gg, y, 5, -8, 8, p[5], "haloomnimotive.studio.tune.turboShift",
                "haloomnimotive.studio.tune.side.turbo.low", "haloomnimotive.studio.tune.side.turbo.high",
                turbo);
        y = this.drawTuneRow(gg, y, 10, -8, 8, p[10], "haloomnimotive.studio.tune.red",
                "haloomnimotive.studio.tune.side.red.low", "haloomnimotive.studio.tune.side.red.high");
        y = this.drawTuneRow(gg, y, 11, -16, 0, p[11], "haloomnimotive.studio.tune.blue",
                "haloomnimotive.studio.tune.side.blue.low", "haloomnimotive.studio.tune.side.blue.high");
        y = this.drawTuneRow(gg, y, 7, -8, 8, p[7], "haloomnimotive.studio.tune.ballastFront",
                "haloomnimotive.studio.tune.side.ballast.low", "haloomnimotive.studio.tune.side.ballast.high");
        y = this.drawTuneRow(gg, y, 8, -8, 8, p[8], "haloomnimotive.studio.tune.ballastRear",
                "haloomnimotive.studio.tune.side.ballast.low", "haloomnimotive.studio.tune.side.ballast.high");
        y = this.drawTuneRow(gg, y, 12, -6, 6, p[12], "haloomnimotive.studio.tune.finalDrive",
                "haloomnimotive.studio.tune.side.final.low", "haloomnimotive.studio.tune.side.final.high");
        int gears = Math.min(info.gearCount(), VehicleTuning.MAX_GEARS);
        for (int i = 0; i < gears; i++) {
            int slot = 14 + i;
            if (slot >= p.length) {
                break;
            }
            y = this.drawTuneRow(gg, y, slot, -6, 6, p[slot],
                    Component.translatable("haloomnimotive.studio.tune.gear", i + 1),
                    "haloomnimotive.studio.tune.side.gear.low", "haloomnimotive.studio.tune.side.gear.high", true);
        }
        gg.disableScissor();

        // Fixed bottom band: apply / reset + the console's notice, and a scrollbar when the rows
        // overflow. These never move with the content.
        this.drawEditButton(gg, Component.translatable("haloomnimotive.studio.edit.apply"), TUNE_TX, 372, 100, 20);
        this.tuneFixedButtons.add(new EditButton(TUNE_TX, 372, 100, 20, TUNE_APPLY));
        this.drawEditButton(gg, Component.translatable("haloomnimotive.studio.edit.reset"), 262, 372, 70, 20);
        this.tuneFixedButtons.add(new EditButton(262, 372, 70, 20, TUNE_RESET));

        StudioInfoPayload rowInfo = this.latestForThis();
        String notice = rowInfo == null ? "" : rowInfo.notice();
        if (notice != null && !notice.isEmpty()) {
            boolean error = !(notice.equals("haloomnimotive.studio.tune.updated")
                    || notice.equals("haloomnimotive.studio.edit.updated"));
            int color = error ? 0xFFFF7070 : 0xFF7FE08A;
            gg.drawString(this.font, Component.translatable(notice), 384, 376, color, false);
        }
        if (this.tuneMaxScroll > 0.0f) {
            int barX = 704;
            gg.fill(barX, GRID_Y, barX + 4, TUNE_VIEW_BOTTOM, 0xFF22303C);
            float viewH = TUNE_VIEW_BOTTOM - GRID_Y;
            float knobH = Math.max(24.0f, viewH * viewH / (viewH + this.tuneMaxScroll));
            float knobY = GRID_Y + (viewH - knobH) * (this.tuneScroll / this.tuneMaxScroll);
            gg.fill(barX, (int) knobY, barX + 4, (int) (knobY + knobH), 0xFF7CC6E2);
        }
    }

    // One slider block, three lines (user: "改为滑条上方显示名称，下方显示数值，左右显示影响"):
    // the NAME centred above the track, [低影响] track [高影响] in the middle, the notch VALUE
    // (+1/+2/-1/-2) centred below. The hit band is only registered while the row is inside the
    // viewport (the scissor clips the drawing; an invisible row must not swallow clicks).
    private int drawTuneRow(GuiGraphics gg, int y, int slot, int min, int max, int value,
                            String nameKey, String lowKey, String highKey) {
        return this.drawTuneRow(gg, y, slot, min, max, value, Component.translatable(nameKey),
                lowKey, highKey, true);
    }

    private int drawTuneRow(GuiGraphics gg, int y, int slot, int min, int max, int value,
                            String nameKey, String lowKey, String highKey, boolean enabled) {
        return this.drawTuneRow(gg, y, slot, min, max, value, Component.translatable(nameKey),
                lowKey, highKey, enabled);
    }

    private int drawTuneRow(GuiGraphics gg, int y, int slot, int min, int max, int value,
                            Component name, String lowKey, String highKey, boolean enabled) {
        int nameColour = enabled ? 0xFFFFFFFF : 0xFF8A97A3;
        int sideColour = enabled ? 0xFFB9C6D2 : 0xFF6E7A86;
        // Name, centred above the track.
        gg.drawString(this.font, name, TUNE_TX + (TTRACK_W - this.font.width(name)) / 2, y, nameColour, false);
        int trackY = y + 13;
        // The two end effects, left / right of the track (e.g. 转向不足 <- [track] -> 转向过度).
        Component low = Component.translatable(lowKey);
        Component high = Component.translatable(highKey);
        gg.drawString(this.font, low, TUNE_TX - 10 - this.font.width(low), trackY + 1, sideColour, false);
        gg.drawString(this.font, high, TUNE_TX + TTRACK_W + 10, trackY + 1, sideColour, false);
        int clamped = Math.max(min, Math.min(max, value));
        float frac = max > min ? (clamped - min) / (float) (max - min) : 0.0f;
        int knobCx = TUNE_TX + Math.round(frac * TTRACK_W);
        gg.fill(TUNE_TX - 2, trackY - 2, TUNE_TX + TTRACK_W + 2, trackY + TSLIDER_H + 2, 0xFF0B141C);
        gg.fill(TUNE_TX, trackY, TUNE_TX + TTRACK_W, trackY + TSLIDER_H, enabled ? 0xFF344B5E : 0xFF2A3947);
        gg.fill(TUNE_TX, trackY, knobCx, trackY + TSLIDER_H, enabled ? 0xFF4EA3C4 : 0xFF39566B);
        gg.fill(knobCx - 5, trackY - 4, knobCx + 5, trackY + TSLIDER_H + 4, enabled ? 0xFFE8F6FF : 0xFF9FB4C2);
        gg.fill(knobCx - 4, trackY - 3, knobCx + 4, trackY + TSLIDER_H + 3, enabled ? 0xFF7CC6E2 : 0xFF6F8493);
        // The notch value, centred below the track.
        Component notch = Component.literal(notchText(clamped));
        gg.drawString(this.font, notch, TUNE_TX + (TTRACK_W - this.font.width(notch)) / 2,
                trackY + TSLIDER_H + 4, nameColour, false);
        if (enabled && trackY + TSLIDER_H >= GRID_Y && trackY <= TUNE_VIEW_BOTTOM) {
            this.tuneSliders.add(new TuneSlider(TUNE_TX - 12, trackY - 10, TTRACK_W + 24, TSLIDER_H + 20,
                    TUNE_TX, slot, min, max));
        }
        return y + TROW_STEP;
    }

    // The value the player sees: ONLY the notch. Positive gets a "+", the rest print as-is.
    private static String notchText(int notch) {
        return notch > 0 ? "+" + notch : String.valueOf(notch);
    }

    // Adopt the server's notch set only when it actually changed, so an auto-refresh cannot wipe out
    // slider edits the player has not applied yet (the same rule as the width/depth pair).
    private void syncPendingTuneFromServer(StudioTuneInfoPayload info) {
        int[] server = info.notches();
        if (this.lastTune == null || this.lastTune.length != server.length
                || !Arrays.equals(this.lastTune, server)) {
            this.lastTune = server.clone();
            this.pendingTune = server.clone();
        } else if (this.pendingTune == null || this.pendingTune.length != server.length) {
            this.pendingTune = server.clone();
        }
    }

    private void sendTune() {
        if (this.pendingTune == null || this.pendingTune.length == 0) {
            return;
        }
        try {
            PacketDistributor.sendToServer(new StudioTunePayload(this.menu.pos(), this.pendingTune.clone()));
        } catch (RuntimeException e) {
            HaloOmniMotive.LOGGER.warn("Studio tune apply failed: {}", e.toString());
        }
    }

    private void applyTuneDrag(TuneSlider slider, double designX) {
        if (this.pendingTune == null || slider.slot() >= this.pendingTune.length) {
            return;
        }
        double frac = (designX - slider.trackX()) / (double) TTRACK_W;
        frac = Math.max(0.0, Math.min(1.0, frac));
        int v = slider.min() + (int) Math.round(frac * (slider.max() - slider.min()));
        this.pendingTune[slider.slot()] = v;
        // The turbo band is ONE slider (前段 vs 后段): slot 5 = spin-up shift, slot 6 = full-boost
        // shift; dragging it mirrors the notch into both, so the boost window slides along the
        // rev range as a whole instead of stretching.
        if (slider.slot() == 5 && 6 < this.pendingTune.length) {
            this.pendingTune[6] = v;
        }
    }

    // Draw one discrete slider (3..16). The handle snaps to the integer steps while dragging.
    private void drawSlider(GuiGraphics gg, int trackY, int value) {
        int clamped = Math.max(SLIDER_MIN, Math.min(SLIDER_MAX, value));
        float frac = (clamped - SLIDER_MIN) / (float) (SLIDER_MAX - SLIDER_MIN);
        int knobCx = SLIDER_X + Math.round(frac * SLIDER_W);
        gg.fill(SLIDER_X - 2, trackY - 2, SLIDER_X + SLIDER_W + 2, trackY + SLIDER_H + 2, 0xFF0B141C);
        gg.fill(SLIDER_X, trackY, SLIDER_X + SLIDER_W, trackY + SLIDER_H, 0xFF344B5E);
        gg.fill(SLIDER_X, trackY, knobCx, trackY + SLIDER_H, 0xFF4EA3C4);
        gg.fill(knobCx - 5, trackY - 4, knobCx + 5, trackY + SLIDER_H + 4, 0xFFE8F6FF);
        gg.fill(knobCx - 4, trackY - 3, knobCx + 4, trackY + SLIDER_H + 3, 0xFF7CC6E2);
        gg.drawString(this.font, Component.literal(Integer.toString(clamped)), SLIDER_X + SLIDER_W + 16, trackY - 1,
                0xFFFFFFFF, false);
    }

    private int sliderValueAt(double designX) {
        double frac = (designX - SLIDER_X) / (double) SLIDER_W;
        frac = Math.max(0.0, Math.min(1.0, frac));
        return SLIDER_MIN + (int) Math.round(frac * (SLIDER_MAX - SLIDER_MIN));
    }

    // Returns true when (dx,dy) hits one of the two slider hit bands.
    private boolean clickSlider(double dx, double dy) {
        if (dx < SLIDER_X - 12 || dx > SLIDER_X + SLIDER_W + 12) {
            return false;
        }
        if (dy >= SLIDER_W_Y - 10 && dy <= SLIDER_W_Y + SLIDER_H + 14) {
            this.draggingSlider = 1;
            this.pendingWidth = this.sliderValueAt(dx);
            return true;
        }
        if (dy >= SLIDER_D_Y - 10 && dy <= SLIDER_D_Y + SLIDER_H + 14) {
            this.draggingSlider = 2;
            this.pendingDepth = this.sliderValueAt(dx);
            return true;
        }
        return false;
    }

    // One gas station: what it holds (its bucket icon for a fuel, text for electricity) and its name band.
    private void drawStationCard(GuiGraphics gg, StudioInfoPayload.Station station, int number, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        Component label = Component.translatable("haloomnimotive.studio.page.station", number);
        if ("diesel".equals(station.kind()) || "gasoline".equals(station.kind())) {
            net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(
                    "diesel".equals(station.kind())
                            ? HaloOmniMotive.DIESEL_BUCKET.get()
                            : HaloOmniMotive.GASOLINE_BUCKET.get());
            PoseStack pose = gg.pose();
            pose.pushPose();
            pose.translate(x + CARD_W / 2.0f, y + 66.0f, 100.0f);
            pose.scale(6.0f, 6.0f, 1.0f);
            gg.renderItem(stack, -8, -8);
            pose.popPose();
        } else if ("energy".equals(station.kind())) {
            poseScaledText(gg, Component.translatable("haloomnimotive.studio.station.energy"),
                    x + CARD_W / 2.0f, y + 60.0f, 2.0f, TEXT_ON_CARD);
        } else {
            poseScaledText(gg, Component.translatable("haloomnimotive.studio.station.empty"),
                    x + CARD_W / 2.0f, y + 60.0f, 1.6f, TEXT_ON_CARD);
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawNameBand(gg, label, x, y);
        this.hovers.add(new HoverArea(x, y, CARD_W, CARD_H, List.of(
                label,
                Component.translatable("haloomnimotive.studio.station.amount",
                        station.amount(), station.capacity(),
                        "energy".equals(station.kind()) ? "FE" : "mB")), true));
    }

    // The big button under the station: what it currently holds, as "amount / capacity" plus the unit.
    private void drawCapacityCard(GuiGraphics gg, StudioInfoPayload.Station station, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);
        String unit = "energy".equals(station.kind()) ? "FE" : "mB";
        poseScaledText(gg, Component.literal(station.amount() + " / " + station.capacity()),
                x + CARD_W / 2.0f, y + 60.0f, 1.6f, TEXT_ON_CARD);
        poseScaledText(gg, Component.literal(unit), x + CARD_W / 2.0f, y + 86.0f, 1.4f, TEXT_ON_CARD);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawNameBand(gg, Component.translatable("haloomnimotive.studio.station.capacity"), x, y);
        this.hovers.add(new HoverArea(x, y, CARD_W, CARD_H, List.of(
                Component.translatable("haloomnimotive.studio.station.capacity"),
                Component.translatable("haloomnimotive.studio.station.amount", station.amount(),
                        station.capacity(), unit)), true));
    }
    // The parked vehicle's icons, top right - EXACTLY how LatheScreen.drawSelectedIcons lays out its selected
    // icons: the HEIGHT is always SELECTED_ICON_HEIGHT and the width follows the icon's own aspect ratio, so a
    // wide chassis icon draws wide instead of collapsing into an 18x18 tile. The row is right-aligned.
    private void drawTopIcons(GuiGraphics gg, List<StudioInfoPayload.Row> rows) {
        List<ResourceLocation> icons = new ArrayList<>();
        List<int[]> sizes = new ArrayList<>();
        List<Component> names = new ArrayList<>();
        int total = 0;
        for (StudioInfoPayload.Row row : rows) {
            ResourceLocation icon = iconOf(row);
            if (icon == null) {
                continue;
            }
            int[] size = iconSize(icon);
            if (size == null || size[0] <= 0 || size[1] <= 0) {
                continue;
            }
            icons.add(icon);
            sizes.add(size);
            names.add(translate(row.label()));
            total += Math.max(1, Math.round(ICON_HEIGHT * size[0] / (float) size[1]));
        }
        if (icons.isEmpty()) {
            return;
        }
        int x = ICON_RIGHT - total - ICON_GAP * (icons.size() - 1);
        for (int i = 0; i < icons.size(); i++) {
            ResourceLocation icon = icons.get(i);
            int[] size = sizes.get(i);
            int w = Math.max(1, Math.round(ICON_HEIGHT * size[0] / (float) size[1]));
            RenderSystem.enableBlend();
            gg.blit(icon, x, ICON_TOP, w, ICON_HEIGHT, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
            // Hovering an icon names it, exactly like the lathe names its selected icons.
            this.hovers.add(new HoverArea(x, ICON_TOP, w, ICON_HEIGHT, List.of(names.get(i)), false));
            x += w + ICON_GAP;
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // super.render draws the background, the widgets and the labels; the hover tooltips are ours.
        super.render(gg, mouseX, mouseY, partialTick);
        float scale = uiScale();
        if (scale > 0.0f) {
            float left = uiLeft(scale);
            float top = uiTop(scale);
            double rawX = (mouseX - left) / scale;
            double dx = rawX + this.cardScroll;
            double dy = (mouseY - top) / scale;
            for (HoverArea area : this.hovers) {
                double hitX = area.scrolled() ? dx : rawX;
                if (hitX >= area.x() && hitX < area.x() + area.w() && dy >= area.y() && dy < area.y() + area.h()
                        && !area.tooltip().isEmpty()) {
                    gg.renderComponentTooltip(this.font, area.tooltip(), mouseX, mouseY);
                    break;
                }
            }
        }
        this.renderTooltip(gg, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
    }

    // AbstractContainerScreen#tick is final, so the auto-refresh rides in renderBg (called once per frame).
    private void autoRefresh() {
        if (++this.refreshCooldown >= 40) {
            this.refreshCooldown = 0;
            this.refresh();
        }
    }



    // Wheel scrolls the card row horizontally, exactly like the lathe's material row.
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float scale = uiScale();
        if (scale > 0.0f && button == 0) {
            double dx = (mouseX - uiLeft(scale)) / scale;
            double dy = (mouseY - uiTop(scale)) / scale;
            for (TabArea tab : this.tabs) {
                if (dx >= tab.x() && dx < tab.x() + tab.w() && dy >= tab.y() && dy < tab.y() + tab.h()) {
                    this.currentPage = tab.page();
                    this.cardScroll = 0.0f;
                    this.cardScrollTarget = 0.0f;
                    this.draggingSlider = 0;
                    this.draggingTuneSlot = -1;
                    return true;
                }
            }
            if (this.currentPage == 1) {
                for (TuneSlider slider : this.tuneSliders) {
                    if (dx >= slider.hitX() && dx < slider.hitX() + slider.hitW()
                            && dy >= slider.hitY() && dy < slider.hitY() + slider.hitH()) {
                        this.draggingTuneSlot = slider.slot();
                        this.applyTuneDrag(slider, dx);
                        return true;
                    }
                }
                for (EditButton b : this.tuneButtons) {
                    if (dx >= b.x() && dx < b.x() + b.w() && dy >= b.y() && dy < b.y() + b.h()) {
                        // The content list only holds the electronics toggle (it scrolls with the
                        // rows); apply/reset live in the fixed bottom band below.
                        if (b.action() == TUNE_ELEC && this.pendingTune != null && this.pendingTune.length > 9) {
                            this.pendingTune[9] = this.pendingTune[9] != 0 ? 0 : 1;
                        }
                        return true;
                    }
                }
                for (EditButton b : this.tuneFixedButtons) {
                    if (dx >= b.x() && dx < b.x() + b.w() && dy >= b.y() && dy < b.y() + b.h()) {
                        if (b.action() == TUNE_APPLY) {
                            this.sendTune();
                        } else if (b.action() == TUNE_RESET && this.lastTune != null) {
                            this.pendingTune = this.lastTune.clone();
                        }
                        return true;
                    }
                }
            }
            if (this.currentPage == this.stations().size() + 2) {
                if (this.clickSlider(dx, dy)) {
                    return true;
                }
                for (EditButton b : this.editButtons) {
                    if (dx >= b.x() && dx < b.x() + b.w() && dy >= b.y() && dy < b.y() + b.h()) {
                        switch (b.action()) {
                            case EDIT_APPLY -> this.sendEdit();
                            case EDIT_RESET -> {
                                this.pendingWidth = this.lastWidth > 0 ? this.lastWidth : SLIDER_MIN;
                                this.pendingDepth = this.lastDepth > 0 ? this.lastDepth : SLIDER_MIN;
                            }
                            default -> { }
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.draggingTuneSlot >= 0 && button == 0) {
            float scale = uiScale();
            if (scale > 0.0f) {
                double dx = (mouseX - uiLeft(scale)) / scale;
                for (TuneSlider slider : this.tuneSliders) {
                    if (slider.slot() == this.draggingTuneSlot) {
                        this.applyTuneDrag(slider, dx);
                        break;
                    }
                }
            }
            return true;
        }
        if (this.draggingSlider != 0 && button == 0) {
            float scale = uiScale();
            if (scale > 0.0f) {
                double dx = (mouseX - uiLeft(scale)) / scale;
                int value = this.sliderValueAt(dx);
                if (this.draggingSlider == 1) {
                    this.pendingWidth = value;
                } else {
                    this.pendingDepth = value;
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.draggingSlider = 0;
        this.draggingTuneSlot = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.currentPage == this.stations().size() + 2) {
            return false;
        }
        if (this.currentPage == 1) {
            // The tune page scrolls its single-column list; two rows per wheel notch.
            if (this.tuneMaxScroll > 0.0f) {
                this.tuneScrollTarget = Math.max(0.0f, Math.min(this.tuneMaxScroll,
                        this.tuneScrollTarget - (float) Math.signum(scrollY) * (TROW_STEP * 2.0f)));
            }
            return true;
        }
        int cards = this.currentPage == 0 ? this.rows().size() : 2;
        float max = maxCardScroll(cards);
        this.cardScrollTarget = Math.max(0.0f,
                Math.min(max, this.cardScrollTarget - (float) Math.signum(scrollY) * (CARD_W + CARD_GAP)));
        return true;
    }
}
