package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.menu.StudioCmdMenu;
import com.cmhh.haloomnimotive.network.StudioInfoPayload;
import com.cmhh.haloomnimotive.network.StudioRefreshPayload;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Studio console GUI: the LATHE's screen with its own title art. Same 720x405 canvas, same pieces:
//   (0,123)    720x16  white_line_bg.png
//   (58,89)    364x26  cmd_text.png             (the lathe's lathe_text.png slot, own art)
//   (58,127)   tab row: page 1 "载具详细"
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

    // 0 = 载具详细, 1..n = 加油站1..n (one per linked gas station).
    private int currentPage;
    private final List<TabArea> tabs = new ArrayList<>();
    private final List<HoverArea> hovers = new ArrayList<>();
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
        if (this.currentPage > stations.size()) {
            this.currentPage = 0; // a station vanished: fall back to the vehicle page
        }
        int cards = this.currentPage == 0 ? rows.size() : 2; // station page: the station card + its capacity card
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

        enableCardScissor(gg, scale, left, top);
        pose.pushPose();
        pose.translate(-this.cardScroll, 0.0f, 0.0f);
        if (this.currentPage == 0) {
            for (int i = 0; i < rows.size(); i++) {
                drawRowCard(gg, rows.get(i), GRID_X + i * (CARD_W + CARD_GAP), GRID_Y);
            }
        } else {
            StudioInfoPayload.Station station = stations.get(this.currentPage - 1);
            drawStationCard(gg, station, this.currentPage, GRID_X, GRID_Y);
            drawCapacityCard(gg, station, GRID_X + CARD_W + CARD_GAP, GRID_Y);
        }
        pose.popPose();
        gg.disableScissor();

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

    // The tab row: 载具详细, then one tab per linked gas station, numbered 加油站1, 加油站2, ...
    private void drawTabs(GuiGraphics gg, List<StudioInfoPayload.Station> stations) {
        this.tabs.clear();
        int x = TAB_X;
        for (int page = 0; page <= stations.size(); page++) {
            Component name = page == 0
                    ? Component.translatable("haloomnimotive.studio.page.detail")
                    : Component.translatable("haloomnimotive.studio.page.station", page);
            int w = this.font.width(name);
            gg.drawString(this.font, name, x, TAB_Y, page == this.currentPage ? 0xFFFFFFFF : 0xFF9A9A9A, false);
            this.tabs.add(new TabArea(x, TAB_Y, w, this.font.lineHeight, page));
            x += w + 14;
        }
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
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int cards = this.rows().size();
        float max = maxCardScroll(cards);
        this.cardScrollTarget = Math.max(0.0f,
                Math.min(max, this.cardScrollTarget - (float) Math.signum(scrollY) * (CARD_W + CARD_GAP)));
        return true;
    }
}
