package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.menu.VehicleMenu;
import com.cmhh.haloomnimotive.network.VehicleActionPayload;
import com.cmhh.haloomnimotive.network.VehicleInfoPayload;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// Vehicle GUI: the LATHE's screen, four pages. Same 720x405 canvas, same pieces:
//   (0,123)    720x16  white_line_bg.png
//   (58,89)    364x26  vehicle_text.png (the vehicle title band; it carries its own art, so no chassis name is
//                      drawn over it any more)
//   (58,127)   tab row: 维修 / 存储 / 燃料 / 成员
//   (58,147)   card row: 118x152 cards, 4px apart, horizontally scrollable (the lathe's card grid)
//   top right  the vehicle's own icons, exactly where the lathe puts its selected-modification icons
//   (120,305)  480x64 fixing_title.png - the repair DIRECTION CODE bar (only while one is being entered)
//
// PAGE 1 维修: one card per repairable part (chassis first, then every equipped part). The part's icon, its
//   name in the bottom band, and its health. Clicking a repairable part does NOT repair it: it starts a
//   Helldivers-style direction code (ONE group of 5..7 arrows). Arrows still to be entered are drawn grey
//   (50% brightness), the ones already entered at full colour; a wrong key turns the ARROWS red for half a
//   second, then the group is re-rolled and the player starts again.
//   Finishing the code is what repairs the part, and it starts THAT part's 60 s cooldown - during which the
//   card switches from latheh5_btn.png to latheh5_btn_r.png and its top-right number shows the seconds left.
//   The code is entered with W/A/S/D only (no arrow keys, no on-screen text).
// PAGE 2 存储: one card per part that authors `storage`; clicking opens that hold as the vanilla container of
//   the matching size (mini = dispenser, medium = chest, large = large chest).
// PAGE 3 燃料: the engine's fuel type (bucket icon + name), the tank capacity and the max consumption.
// PAGE 4 成员: one card per rider - head, name, health.
//
// Everything drawn here comes from VehicleInfoPayload (server state + localization specs); the screen only
// resolves the specs, so part names and HP are always the server's truth.
public class VehicleScreen extends AbstractContainerScreen<VehicleMenu> {
    private static final int DESIGN_W = 720;
    private static final int DESIGN_H = 405;

    private static final int LINE_X = 0, LINE_Y = 123, LINE_W = 720, LINE_H = 16;
    private static final int TITLE_X = 58, TITLE_Y = 89, TITLE_W = 364, TITLE_H = 26;
    private static final int TAB_X = 58, TAB_Y = 127, TAB_GAP = 14;

    private static final int CARD_W = 118, CARD_H = 152, CARD_GAP = 4;
    private static final int GRID_X = 58, GRID_Y = 147;
    private static final int CARD_VIEWPORT_W = DESIGN_W - GRID_X;
    private static final int CARD_VIEWPORT_H = CARD_H;

    private static final int ICON_RIGHT = 662;
    private static final int ICON_TOP = 38;
    private static final int ICON_HEIGHT = 18;
    private static final int ICON_GAP = 4;

    private static final int PAGE_REPAIR = 0;
    private static final int PAGE_STORAGE = 1;
    private static final int PAGE_FUEL = 2;
    private static final int PAGE_CREW = 3;
    private static final int PAGE_COUNT = 4;

    private static final ResourceLocation BG_TEXTURE = guiTexture("smooth_dark_bg.png");
    private static final ResourceLocation LINE_TEXTURE = guiTexture("white_line_bg.png");
    private static final ResourceLocation TITLE_TEXTURE = guiTexture("vehicle_text.png");
    // The lathe's three card states: normal / green (unused here, kept for the repair-ready look) / red.
    // The repair page uses the plain card normally and the RED one for the whole cooldown, as specified.
    private static final ResourceLocation CARD_TEXTURE = guiTexture("latheh5_btn.png");
    private static final ResourceLocation CARD_RED_TEXTURE = guiTexture("latheh5_btn_r.png");

    // Colours for text drawn ON a card. The card art is a pale plate, so everything on it is white; the ONE
    // exception is the bottom name band (an opaque light strip), which keeps its dark text - see nameBand().
    private static final int TEXT_ON_CARD = 0xFFFFFFFF;
    private static final int TEXT_ON_BAND = 0xFF1A1A1A;

    // The repair direction code ("stratagem"): a 480x64 bar under the card row carrying the 5..7 arrows of ONE
    // group. The arrows are 64x64 art drawn at CODE_ARROW, so they fit even the longest sequence.
    private static final ResourceLocation CODE_TEXTURE = guiTexture("fixing_title.png");
    private static final Map<String, ResourceLocation> ARROW_TEXTURES = Map.of(
            "up", guiTexture("arrow_up.png"),
            "down", guiTexture("arrow_down.png"),
            "left", guiTexture("arrow_left.png"),
            "right", guiTexture("arrow_right.png"));
    private static final int CODE_W = 480;
    private static final int CODE_H = 64;
    private static final int CODE_X = (DESIGN_W - CODE_W) / 2;
    private static final int CODE_Y = 305; // the card row ends at 299
    private static final int CODE_ARROW = 32;
    private static final int CODE_ARROW_GAP = 8;

    private static ResourceLocation guiTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/" + name);
    }

    // The last payload the server sent. A single static slot: the screen is the only consumer.
    @Nullable
    private static VehicleInfoPayload latest;

    public static void accept(VehicleInfoPayload payload) {
        latest = payload;
    }

    private record Clickable(int x, int y, int w, int h, List<Component> tooltip, Runnable action) {
    }

    // `scrolled` = the area moves with the card row, so its hit test must add the scroll offset.
    private record HoverArea(int x, int y, int w, int h, List<Component> tooltip, boolean scrolled) {
    }

    private record TabArea(int x, int y, int w, int h, int page) {
    }

    private int currentPage;
    private final List<TabArea> tabs = new ArrayList<>();
    private final List<Clickable> buttons = new ArrayList<>();
    private final List<HoverArea> hovers = new ArrayList<>();
    private final Map<ResourceLocation, int[]> iconSizes = new HashMap<>();
    private float cardScroll;
    private float cardScrollTarget;
    private int refreshCooldown;
    // Direction keys currently held down, so an auto-repeat is not mistaken for another code step.
    private final Set<Integer> heldDirections = new HashSet<>();
    // Repair-code presentation state (see trackCodeNonce): the nonce last seen, the arrows currently on screen,
    // the ones held during the 0.5 s "wrong" flash, and until when that flash lasts.
    private int lastCodeNonce = -1;
    private List<String> shownArrows = List.of();
    private int shownEntered;
    private List<String> flashArrows = List.of();
    private int flashEntered;
    private long wrongFlashUntil;
    private static final int WRONG_FLASH_TICKS = 10; // 0.5 s

    public VehicleScreen(VehicleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void init() {
        // Fill the whole GUI area so AbstractContainerScreen centres the canvas at (0,0); the design canvas
        // itself is placed by uiScale()/uiLeft()/uiTop() (the lathe does exactly this).
        this.imageWidth = this.width;
        this.imageHeight = this.height;
        super.init();
        this.refresh();
    }

    // --- Server state ---

    private void refresh() {
        if (this.menu.entityId() < 0) {
            return;
        }
        try {
            send(VehicleActionPayload.REFRESH, "");
        } catch (RuntimeException e) {
            HaloOmniMotive.LOGGER.warn("Vehicle GUI refresh failed: {}", e.toString());
        }
    }

    private void send(String action, String key) {
        PacketDistributor.sendToServer(new VehicleActionPayload(this.menu.entityId(), action, key));
    }

    @Nullable
    private VehicleInfoPayload info() {
        if (latest == null || latest.entityId() != this.menu.entityId()) {
            return null;
        }
        return latest;
    }

    private List<VehicleInfoPayload.Part> parts() {
        VehicleInfoPayload info = info();
        return info == null ? List.of() : info.parts();
    }

    private List<VehicleInfoPayload.StorageRow> storages() {
        VehicleInfoPayload info = info();
        return info == null ? List.of() : info.storages();
    }

    private List<VehicleInfoPayload.Crew> crew() {
        VehicleInfoPayload info = info();
        return info == null ? List.of() : info.crew();
    }

    // Remaining cooldown of ONE part in ticks (cooldowns are per part, not per vehicle). Absolute game time
    // comes from the server, so the countdown stays smooth between the two-second panel refreshes.
    private long cooldownTicks(VehicleInfoPayload.Part part) {
        if (Minecraft.getInstance().level == null) {
            return 0L;
        }
        return Math.max(0L, part.readyAt() - Minecraft.getInstance().level.getGameTime());
    }

    private boolean cooling(VehicleInfoPayload.Part part) {
        return cooldownTicks(part) > 0L;
    }

    // The running repair direction code, if the player is entering one right now.
    @Nullable
    private VehicleInfoPayload.Code code() {
        VehicleInfoPayload info = info();
        return info == null || info.code() == null || !info.code().active() ? null : info.code();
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

    private double designX(double mouseX) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseX - uiLeft(scale)) / scale;
    }

    private double designY(double mouseY) {
        float scale = uiScale();
        return scale <= 0.0f ? -1.0 : (mouseY - uiTop(scale)) / scale;
    }

    private int cardCount() {
        return switch (this.currentPage) {
            case PAGE_REPAIR -> parts().size();
            case PAGE_STORAGE -> storages().size();
            case PAGE_FUEL -> 2; // fuel type + tank capacity
            default -> crew().size();
        };
    }

    private int maxCardScroll() {
        int n = cardCount();
        int content = n * CARD_W + Math.max(0, n - 1) * CARD_GAP;
        return Math.max(0, content - CARD_VIEWPORT_W);
    }

    // --- Rendering ---

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        this.buttons.clear();
        this.hovers.clear();
        this.tabs.clear();
        float scale = uiScale();
        if (scale <= 0.0f) {
            return;
        }
        this.autoRefresh();
        this.cardScrollTarget = clamp(this.cardScrollTarget, 0.0f, maxCardScroll());
        this.cardScroll = this.cardScroll + (this.cardScrollTarget - this.cardScroll) * 0.35f;
        if (Math.abs(this.cardScrollTarget - this.cardScroll) < 0.01f) {
            this.cardScroll = this.cardScrollTarget;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Only the gradient stretches: it fills the whole window, not just the 16:9 canvas.
        gg.blit(BG_TEXTURE, 0, 0, this.width, this.height, 0, 0, DESIGN_W, DESIGN_H, DESIGN_W, DESIGN_H);

        float left = uiLeft(scale);
        float top = uiTop(scale);
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(left, top, 0.0f);
        pose.scale(scale, scale, 1.0f);

        gg.blit(LINE_TEXTURE, LINE_X, LINE_Y, 0, 0, LINE_W, LINE_H, LINE_W, LINE_H);
        gg.blit(TITLE_TEXTURE, TITLE_X, TITLE_Y, 0, 0, TITLE_W, TITLE_H, TITLE_W, TITLE_H);
        this.drawTabs(gg);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gg.enableScissor((int) Math.floor(left + GRID_X * scale), (int) Math.floor(top + GRID_Y * scale),
                (int) Math.ceil(left + (GRID_X + CARD_VIEWPORT_W) * scale),
                (int) Math.ceil(top + (GRID_Y + CARD_VIEWPORT_H) * scale));
        pose.pushPose();
        pose.translate(-this.cardScroll, 0.0f, 0.0f);
        switch (this.currentPage) {
            case PAGE_REPAIR -> this.drawRepairCards(gg);
            case PAGE_STORAGE -> this.drawStorageCards(gg);
            case PAGE_FUEL -> this.drawFuelCards(gg);
            default -> this.drawCrewCards(gg);
        }
        pose.popPose();
        gg.disableScissor();

        // The repair direction code bar: an overlay in the empty band under the card row. It is shown on EVERY
        // page while a code runs, so switching pages can never hide a code that is still listening for keys.
        this.drawRepairCode(gg);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        this.drawTopIcons(gg);
        pose.popPose();
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // Everything is drawn in renderBg so it stays inside the scaled canvas.
    }

    // --- Tabs ---

    private void drawTabs(GuiGraphics gg) {
        for (int page = 0; page < PAGE_COUNT; page++) {
            Component label = Component.translatable(pageKey(page));
            int w = this.font.width(label);
            int colour = page == this.currentPage ? 0xFFFFFFFF : 0xFF9A9A9A;
            gg.drawString(this.font, label, TAB_X + tabOffset(page), TAB_Y, colour, page == this.currentPage);
            this.tabs.add(new TabArea(TAB_X + tabOffset(page), TAB_Y, w, this.font.lineHeight, page));
        }
    }

    private static String pageKey(int page) {
        return switch (page) {
            case PAGE_REPAIR -> "haloomnimotive.vehicle.page.repair";
            case PAGE_STORAGE -> "haloomnimotive.vehicle.page.storage";
            case PAGE_FUEL -> "haloomnimotive.vehicle.page.fuel";
            default -> "haloomnimotive.vehicle.page.crew";
        };
    }

    // Tabs are laid out by measuring the translated labels, so the row stays tight in every language.
    private int tabOffset(int page) {
        int x = 0;
        for (int i = 0; i < page; i++) {
            x += this.font.width(Component.translatable(pageKey(i))) + TAB_GAP;
        }
        return x;
    }

    // --- Page 1: repair ---

    private void drawRepairCards(GuiGraphics gg) {
        List<VehicleInfoPayload.Part> parts = parts();
        if (parts.isEmpty()) {
            this.emptyHint(gg, "haloomnimotive.vehicle.empty.parts");
            return;
        }
        // While a direction code is being entered the cards are read-only: the click that started it is not
        // repeated, and a new code cannot be started on top of the running one.
        boolean busy = code() != null;
        for (int i = 0; i < parts.size(); i++) {
            VehicleInfoPayload.Part part = parts.get(i);
            boolean cooling = cooling(part);
            long seconds = (cooldownTicks(part) + 19L) / 20L;
            drawRepairCard(gg, part, GRID_X + i * (CARD_W + CARD_GAP), GRID_Y, cooling, seconds, busy);
        }
    }

    private void drawRepairCard(GuiGraphics gg, VehicleInfoPayload.Part part, int x, int y,
                                boolean cooling, long seconds, boolean busy) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(cooling ? CARD_RED_TEXTURE : CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        Component name = SpecText.translate(part.label());
        ResourceLocation icon = iconOf(part.icon());
        if (icon != null) {
            drawIcon(gg, icon, x, y);
        } else {
            this.centreText(gg, name, x + CARD_W / 2.0f, y + 50.0f, 1.2f, TEXT_ON_CARD);
        }

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // The card's top-right number area (89,3)-(111,25): the cooldown seconds while cooling, else the
        // part's health as a percentage.
        if (cooling) {
            this.topRightText(gg, Component.literal(seconds + "s"), x, y);
        } else {
            this.topRightText(gg, Component.literal(Math.round(fraction(part) * 100.0f) + "%"), x, y);
        }

        // Health line above the name band. Unit parts (tires / treads) have no shared HP pool, so they show
        // how many of their units are still in service instead.
        Component health = part.units() > 0
                ? Component.translatable("haloomnimotive.vehicle.units", part.unitsAlive(), part.units())
                : Component.translatable("haloomnimotive.vehicle.hp",
                        Math.round(part.hp()), Math.round(part.maxHp()));
        this.centreText(gg, health, x + CARD_W / 2.0f, y + 110.0f, 1.2f, TEXT_ON_CARD);
        this.nameBand(gg, name, x, y);

        List<Component> tooltip = new ArrayList<>();
        tooltip.add(name);
        tooltip.add(part.units() > 0
                ? Component.translatable("haloomnimotive.vehicle.units", part.unitsAlive(), part.units())
                : Component.translatable("haloomnimotive.vehicle.hp",
                        Math.round(part.hp()), Math.round(part.maxHp())));
        if (part.knockedOut()) {
            tooltip.add(Component.translatable("haloomnimotive.vehicle.knocked_out"));
        }
        if (cooling) {
            tooltip.add(Component.translatable("haloomnimotive.vehicle.cooling", seconds));
        } else if (repairReady(part)) {
            tooltip.add(Component.translatable("haloomnimotive.vehicle.repair_hint"));
        } else {
            tooltip.add(Component.translatable("haloomnimotive.vehicle.repair_healthy"));
        }
        String key = part.key();
        this.addHover(x, y, CARD_W, CARD_H, tooltip, true);
        if (!busy && !cooling && repairReady(part)) {
            // A repair click no longer repairs anything: it starts the direction code (see drawRepairCode).
            this.addButton(x, y, CARD_W, CARD_H, tooltip,
                    () -> send(VehicleActionPayload.REPAIR_START, key));
        }
    }

    // Can this part be repaired right now (ignoring the cooldown)? Knocked-out parts always can - the 50%
    // threshold is about parts that are merely worn, not about a part that is already dead.
    private static boolean repairReady(VehicleInfoPayload.Part part) {
        if (part.units() > 0) {
            return part.unitsAlive() < part.units();
        }
        if (part.knockedOut()) {
            return true;
        }
        return part.hp() < part.maxHp() * 0.5f;
    }

    private static float fraction(VehicleInfoPayload.Part part) {
        if (part.maxHp() <= 0.0f) {
            return 0.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, part.hp() / part.maxHp()));
    }

    // --- Page 1: the repair direction code ("stratagem") ---

    // Draws the pop-up code bar: the sequence's arrows on `fixing_title.png`. No text at all - the bar is
    // purely the arrow sequence. Arrows not yet entered are drawn at 50% brightness (grey), the ones already
    // entered keep their full colour, so progress reads at a glance without covering anything up.
    // A wrong key turns the ARROWS red for 0.5 s (the still-old sequence stays up), then the reshuffled one
    // appears - the server has already re-rolled by then, which is why input is swallowed during that half
    // second.
    private void drawRepairCode(GuiGraphics gg) {
        VehicleInfoPayload.Code code = code();
        if (code == null) {
            this.lastCodeNonce = -1;
            this.shownArrows = List.of();
            this.shownEntered = 0;
            return;
        }
        this.trackCodeNonce(code);
        boolean flashing = this.wrongFlash();
        List<String> arrows = flashing ? this.flashArrows : code.arrows();
        int entered = flashing ? this.flashEntered : code.entered();
        if (!flashing) {
            this.shownArrows = arrows;
            this.shownEntered = entered;
        }
        if (arrows.isEmpty()) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CODE_TEXTURE, CODE_X, CODE_Y, 0, 0, CODE_W, CODE_H, CODE_W, CODE_H);

        int total = arrows.size() * CODE_ARROW + Math.max(0, arrows.size() - 1) * CODE_ARROW_GAP;
        int x = CODE_X + (CODE_W - total) / 2;
        int y = CODE_Y + (CODE_H - CODE_ARROW) / 2;
        for (int i = 0; i < arrows.size(); i++) {
            ResourceLocation arrow = ARROW_TEXTURES.get(arrows.get(i));
            if (arrow != null) {
                if (flashing) {
                    // Wrong: the whole sequence flashes RED. The arrows are white art, so a red shader colour
                    // tints them red and nothing else on the bar changes.
                    RenderSystem.setShaderColor(1.0f, 0.15f, 0.15f, 1.0f);
                } else {
                    float tint = i < entered ? 1.0f : 0.5f; // grey = still to press, full colour = done
                    RenderSystem.setShaderColor(tint, tint, tint, 1.0f);
                }
                // 11-arg blit: destination width/height FIRST, then the source size - the 9-arg form would use
                // the destination size as the source size too, which is what cropped the arrows before.
                gg.blit(arrow, x, y, CODE_ARROW, CODE_ARROW, 0.0f, 0.0f, 64, 64, 64, 64);
            }
            x += CODE_ARROW + CODE_ARROW_GAP;
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        // A fault code names WHAT it is fixing, in the empty strip left of the bar (the bar itself stays pure
        // arrows - no text on it).
        if (VehicleWheelEntity.FAULT_KEY.equals(code.partKey())) {
            this.drawCodeFault(gg);
        }
    }

    // Left of the code bar: which malfunction the running code repairs, as TEXT (the bar itself stays pure
    // arrows - no text on it). The server repairs the highest-priority fault on completion, so that is the
    // one named here.
    private static final float FAULT_TEXT_X = 10.0f;     // left edge of the empty strip
    private static final float FAULT_TEXT_W = 104.0f;    // usable width of that strip
    private static final float FAULT_TEXT_CENTRE_Y = 337.0f; // the bar spans 305..369
    private static final float FAULT_TEXT_SCALE = 1.35f;

    @Nullable
    private VehicleWheelEntity.Malfunction faultBeingRepaired() {
        VehicleInfoPayload info = info();
        if (info == null) {
            return null;
        }
        for (VehicleWheelEntity.Malfunction fault : VehicleWheelEntity.Malfunction.values()) {
            if ((info.faultMask() & fault.bit()) != 0) {
                return fault;
            }
        }
        return null;
    }

    private void drawCodeFault(GuiGraphics gg) {
        VehicleWheelEntity.Malfunction fault = this.faultBeingRepaired();
        if (fault == null) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        Component name = Component.translatable("haloomnimotive.fault." + fault.id());
        // Shrink to fit the strip instead of clipping a long name.
        float scale = Math.min(FAULT_TEXT_SCALE, FAULT_TEXT_W / Math.max(1, this.font.width(name)));
        float width = this.font.width(name) * scale;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(FAULT_TEXT_X + (FAULT_TEXT_W - width) / 2.0f,
                FAULT_TEXT_CENTRE_Y - this.font.lineHeight * scale / 2.0f, 200.0f);
        pose.scale(scale, scale, 1.0f);
        gg.drawString(this.font, name, 0, 0, 0xFFFFFFFF, true);
        pose.popPose();
    }

    // The code's `nonce` only changes when the server re-rolls it. The FIRST sighting of a code is a normal
    // start; any later change means a wrong arrow re-rolled everything, so the screen holds the PREVIOUS arrows
    // up (and every card red) for half a second before showing the new ones.
    private void trackCodeNonce(VehicleInfoPayload.Code code) {
        if (this.lastCodeNonce == -1) {
            this.lastCodeNonce = code.nonce();
            return;
        }
        if (code.nonce() != this.lastCodeNonce) {
            this.lastCodeNonce = code.nonce();
            this.flashArrows = this.shownArrows;
            this.flashEntered = this.shownEntered;
            if (Minecraft.getInstance().level != null) {
                this.wrongFlashUntil = Minecraft.getInstance().level.getGameTime() + WRONG_FLASH_TICKS;
            }
        }
    }

    private boolean wrongFlash() {
        return Minecraft.getInstance().level != null
                && Minecraft.getInstance().level.getGameTime() < this.wrongFlashUntil;
    }

    // W/A/S/D only (the arrow keys are deliberately NOT accepted).
    @Nullable
    private static String directionOf(int keyCode) {
        return switch (keyCode) {
            case GLFW.GLFW_KEY_W -> "up";
            case GLFW.GLFW_KEY_S -> "down";
            case GLFW.GLFW_KEY_A -> "left";
            case GLFW.GLFW_KEY_D -> "right";
            default -> null;
        };
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Direction keys are only consumed while a code is on screen; everything else (E to close, ESC, ...)
        // keeps its normal behaviour.
        if (code() != null) {
            String direction = directionOf(keyCode);
            if (direction != null) {
                // Swallow input during the red "wrong" flash: the server has already re-rolled, so any press now
                // would be judged against arrows the player cannot see yet.
                if (!wrongFlash() && this.heldDirections.add(keyCode)) {
                    // One step per PHYSICAL press: a held key auto-repeats, and each repeat would otherwise be
                    // sent as another step (instantly getting the next arrow "wrong").
                    send(VehicleActionPayload.REPAIR_STEP, direction);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        this.heldDirections.remove(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    // --- Page 2: storage ---

    private void drawStorageCards(GuiGraphics gg) {
        List<VehicleInfoPayload.StorageRow> rows = storages();
        if (rows.isEmpty()) {
            this.emptyHint(gg, "haloomnimotive.vehicle.empty.storage");
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            drawStorageCard(gg, rows.get(i), GRID_X + i * (CARD_W + CARD_GAP), GRID_Y);
        }
    }

    private void drawStorageCard(GuiGraphics gg, VehicleInfoPayload.StorageRow row, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        Component name = SpecText.translate(row.label());
        ResourceLocation icon = iconOf(row.icon());
        if (icon != null) {
            drawIcon(gg, icon, x, y);
        } else {
            this.centreText(gg, name, x + CARD_W / 2.0f, y + 50.0f, 1.2f, TEXT_ON_CARD);
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        this.topRightText(gg, Component.literal(row.slots() + ""), x, y);
        this.centreText(gg, Component.translatable("haloomnimotive.vehicle.storage_size", row.slots()),
                x + CARD_W / 2.0f, y + 104.0f, 1.2f, TEXT_ON_CARD);
        this.centreText(gg, Component.translatable("haloomnimotive.vehicle.storage_used", row.used(), row.slots()),
                x + CARD_W / 2.0f, y + 118.0f, 1.1f, TEXT_ON_CARD);
        this.nameBand(gg, name, x, y);

        List<Component> tooltip = List.of(name,
                Component.translatable("haloomnimotive.vehicle.storage_size", row.slots()),
                Component.translatable("haloomnimotive.vehicle.storage_used", row.used(), row.slots()),
                Component.translatable("haloomnimotive.vehicle.storage_hint"));
        String key = row.key();
        this.addHover(x, y, CARD_W, CARD_H, tooltip, true);
        this.addButton(x, y, CARD_W, CARD_H, tooltip, () -> send(VehicleActionPayload.STORAGE, key));
    }

    // --- Page 3: fuel ---

    // What the engine burns, how much the tank holds and how much is in it right now. The level comes from the
    // server with every panel refresh, so it tracks the vehicle while it burns fuel and while a studio's gas
    // station tops it up. `electric` engines are measured in FE, everything else in mB.
    private void drawFuelCards(GuiGraphics gg) {
        VehicleInfoPayload info = info();
        String fuelType = info == null ? "" : info.fuelType();
        int x0 = GRID_X;
        int x1 = GRID_X + CARD_W + CARD_GAP;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x0, GRID_Y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);
        gg.blit(CARD_TEXTURE, x1, GRID_Y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        Component typeName = fuelName(fuelType);
        ItemStack bucket = fuelBucket(fuelType);
        if (!bucket.isEmpty()) {
            PoseStack pose = gg.pose();
            pose.pushPose();
            pose.translate(x0 + CARD_W / 2.0f, GRID_Y + 52.0f, 100.0f);
            pose.scale(6.0f, 6.0f, 1.0f);
            gg.renderItem(bucket, -8, -8);
            pose.popPose();
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (fuelType.isEmpty()) {
            // No engine (or an engine that burns nothing): say so in the card's icon area instead of leaving
            // an empty card.
            this.centreText(gg, Component.translatable("haloomnimotive.vehicle.fuel_none"),
                    x0 + CARD_W / 2.0f, GRID_Y + 52.0f, 1.3f, TEXT_ON_CARD);
        } else {
            // A fuel with a bucket art gets the icon in the upper area and its name underneath; a fuel
            // without art (electricity, a pack-defined liquid) just names itself in the icon area.
            this.centreText(gg, typeName, x0 + CARD_W / 2.0f,
                    bucket.isEmpty() ? GRID_Y + 52.0f : GRID_Y + 112.0f, 1.2f, TEXT_ON_CARD);
        }
        this.nameBand(gg, Component.translatable("haloomnimotive.vehicle.fuel_type"), x0, GRID_Y);

        float tank = info == null ? 0.0f : info.tankSize();
        float amount = info == null ? 0.0f : info.fuelAmount();
        float consumption = info == null ? 0.0f : info.fuelConsumption();
        String unit = "electric".equals(fuelType) ? "FE" : "mB";
        this.centreText(gg, Component.literal(Math.round(amount) + " / " + Math.round(tank)),
                x1 + CARD_W / 2.0f, GRID_Y + 48.0f, 1.45f, TEXT_ON_CARD);
        this.centreText(gg, Component.literal(unit),
                x1 + CARD_W / 2.0f, GRID_Y + 70.0f, 1.2f, TEXT_ON_CARD);
        this.centreText(gg, Component.translatable("haloomnimotive.vehicle.fuel_consumption", consumption, unit),
                x1 + CARD_W / 2.0f, GRID_Y + 96.0f, 1.0f, TEXT_ON_CARD);
        this.nameBand(gg, Component.translatable("haloomnimotive.vehicle.fuel_capacity"), x1, GRID_Y);

        this.addHover(x0, GRID_Y, CARD_W, CARD_H, List.of(
                Component.translatable("haloomnimotive.vehicle.fuel_type"), typeName), true);
        this.addHover(x1, GRID_Y, CARD_W, CARD_H, List.of(
                Component.translatable("haloomnimotive.vehicle.fuel_capacity"),
                Component.literal(Math.round(amount) + " / " + Math.round(tank) + " " + unit),
                Component.translatable("haloomnimotive.vehicle.fuel_consumption", consumption, unit)), true);
    }

    private static Component fuelName(String fuelType) {
        if (fuelType == null || fuelType.isEmpty()) {
            return Component.translatable("haloomnimotive.vehicle.fuel_none");
        }
        return Component.translatableWithFallback("haloomnimotive.fuel." + fuelType, fuelType);
    }

    private static ItemStack fuelBucket(String fuelType) {
        if ("diesel".equals(fuelType)) {
            return new ItemStack(HaloOmniMotive.DIESEL_BUCKET.get());
        }
        if ("gasoline".equals(fuelType)) {
            return new ItemStack(HaloOmniMotive.GASOLINE_BUCKET.get());
        }
        return ItemStack.EMPTY;
    }

    // --- Page 4: crew ---

    private void drawCrewCards(GuiGraphics gg) {
        List<VehicleInfoPayload.Crew> members = crew();
        if (members.isEmpty()) {
            this.emptyHint(gg, "haloomnimotive.vehicle.empty.crew");
            return;
        }
        for (int i = 0; i < members.size(); i++) {
            drawCrewCard(gg, members.get(i), GRID_X + i * (CARD_W + CARD_GAP), GRID_Y);
        }
    }

    private void drawCrewCard(GuiGraphics gg, VehicleInfoPayload.Crew member, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        gg.blit(CARD_TEXTURE, x, y, 0, 0, CARD_W, CARD_H, CARD_W, CARD_H);

        int head = 32;
        int headX = x + (CARD_W - head) / 2;
        int headY = y + 22;
        ResourceLocation skin = skinOf(member.uuid());
        if (skin != null) {
            PlayerFaceRenderer.draw(gg, skin, headX, headY, head);
        } else {
            gg.fill(headX, headY, headX + head, headY + head, 0xFF2A2A2A);
        }

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Component name = Component.literal(member.name());
        this.centreText(gg, name, x + CARD_W / 2.0f, y + 68.0f, 1.15f, TEXT_ON_CARD);
        this.centreText(gg, Component.translatable("haloomnimotive.vehicle.role." + member.role()),
                x + CARD_W / 2.0f, y + 86.0f, 1.1f, TEXT_ON_CARD);
        this.centreText(gg, Component.translatable("haloomnimotive.vehicle.hp",
                        Math.round(member.health()), Math.round(member.maxHealth())),
                x + CARD_W / 2.0f, y + 108.0f, 1.2f, TEXT_ON_CARD);
        this.nameBand(gg, name, x, y);

        this.addHover(x, y, CARD_W, CARD_H, List.of(name,
                Component.translatable("haloomnimotive.vehicle.role." + member.role()),
                Component.translatable("haloomnimotive.vehicle.hp",
                        Math.round(member.health()), Math.round(member.maxHealth()))), true);
    }

    // A rider's face texture, resolved from the client's own player list (the payload only carries the uuid).
    @Nullable
    private static ResourceLocation skinOf(String uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || uuid == null || uuid.isEmpty()) {
            return null;
        }
        try {
            Player player = mc.level.getPlayerByUUID(UUID.fromString(uuid));
            if (player instanceof AbstractClientPlayer clientPlayer) {
                return clientPlayer.getSkin().texture();
            }
        } catch (IllegalArgumentException ignored) {
            // not a uuid: no head to draw
        }
        return null;
    }

    // --- Card pieces ---

    private void emptyHint(GuiGraphics gg, String langKey) {
        gg.drawString(this.font, Component.translatable(langKey), GRID_X, GRID_Y + 54, 0xFFBFBFBF, false);
    }

    // The card's BOTTOM NAME BAND - the one place text stays dark, because that band is an opaque light
    // strip baked into the card art (white text on it would be unreadable).
    private void nameBand(GuiGraphics gg, Component name, int x, int y) {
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

    // The card's top-right number area (89,3)-(111,25): auto-shrunk to fit, like the lathe's quantity.
    private void topRightText(GuiGraphics gg, Component text, int x, int y) {
        float scale = Math.min(1.0f, 18.0f / (float) Math.max(1, this.font.width(text)));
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

    private void centreText(GuiGraphics gg, Component text, float centreX, float centreY, float scale, int colour) {
        float fit = Math.min(scale, (CARD_W - 6) / (float) Math.max(1, this.font.width(text)));
        float width = this.font.width(text) * fit;
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(centreX - width / 2.0f, centreY - this.font.lineHeight * fit / 2.0f, 200.0f);
        pose.scale(fit, fit, 1.0f);
        // Always with the drop shadow: the card art is a pale plate, so white text needs the shadow to read.
        gg.drawString(this.font, text, 0, 0, colour, true);
        pose.popPose();
    }

    // Fit the icon into the card's upper area (the lathe's rule: never upscale past 6x, keep the aspect).
    private void drawIcon(GuiGraphics gg, ResourceLocation icon, int x, int y) {
        int[] size = this.iconSize(icon);
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            return;
        }
        int areaW = CARD_W - 16;
        int areaH = 94;
        float scale = Math.min(areaW / (float) size[0], areaH / (float) size[1]);
        scale = Math.min(scale, 6.0f);
        float drawW = size[0] * scale;
        float drawH = size[1] * scale;
        float drawX = x + (CARD_W - drawW) / 2.0f;
        float drawY = y + 54.0f - drawH / 2.0f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(drawX, drawY, 100.0f);
        pose.scale(scale, scale, 1.0f);
        gg.blit(icon, 0, 0, 0, 0, size[0], size[1], size[0], size[1]);
        pose.popPose();
    }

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

    @Nullable
    private static ResourceLocation iconOf(String spec) {
        return spec == null || spec.isEmpty() ? null : ResourceLocation.tryParse(spec);
    }

    // The vehicle's own icons, top right - exactly the lathe's selected-modification strip.
    private void drawTopIcons(GuiGraphics gg) {
        List<VehicleInfoPayload.Part> parts = parts();
        List<ResourceLocation> icons = new ArrayList<>();
        List<int[]> sizes = new ArrayList<>();
        List<Component> names = new ArrayList<>();
        int total = 0;
        for (VehicleInfoPayload.Part part : parts) {
            ResourceLocation icon = iconOf(part.icon());
            if (icon == null) {
                continue;
            }
            int[] size = this.iconSize(icon);
            if (size == null || size[0] <= 0 || size[1] <= 0) {
                continue;
            }
            icons.add(icon);
            sizes.add(size);
            names.add(SpecText.translate(part.label()));
            total += Math.max(1, Math.round(ICON_HEIGHT * size[0] / (float) size[1]));
        }
        if (icons.isEmpty()) {
            return;
        }
        int x = ICON_RIGHT - total - ICON_GAP * (icons.size() - 1);
        for (int i = 0; i < icons.size(); i++) {
            int[] size = sizes.get(i);
            int w = Math.max(1, Math.round(ICON_HEIGHT * size[0] / (float) size[1]));
            gg.blit(icons.get(i), x, ICON_TOP, w, ICON_HEIGHT, 0.0f, 0.0f, size[0], size[1], size[0], size[1]);
            this.hovers.add(new HoverArea(x, ICON_TOP, w, ICON_HEIGHT, List.of(names.get(i)), false));
            x += w + ICON_GAP;
        }
    }

    // --- Hit testing / input ---

    private void addButton(int x, int y, int w, int h, List<Component> tooltip, Runnable action) {
        int x0 = Math.max(x, GRID_X);
        int y0 = Math.max(y, GRID_Y);
        int x1 = Math.min(x + w, GRID_X + CARD_VIEWPORT_W);
        int y1 = Math.min(y + h, GRID_Y + CARD_VIEWPORT_H);
        if (x1 > x0 && y1 > y0) {
            this.buttons.add(new Clickable(x0, y0, x1 - x0, y1 - y0, tooltip, action));
        }
    }

    private void addHover(int x, int y, int w, int h, List<Component> tooltip, boolean scrolled) {
        this.hovers.add(new HoverArea(x, y, w, h, tooltip, scrolled));
    }

    private boolean isHovered(int x, int y, int w, int h, double mouseX, double mouseY) {
        double dx = designX(mouseX);
        double dy = designY(mouseY);
        if (dx < 0.0 || dx >= DESIGN_W || dy < 0.0 || dy >= DESIGN_H) {
            return false;
        }
        return dx >= x && dx < x + w && dy >= y && dy < y + h;
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        float scale = uiScale();
        if (scale <= 0.0f) {
            return;
        }
        double rawX = (mouseX - uiLeft(scale)) / scale;
        double dx = rawX + this.cardScroll;
        double dy = (mouseY - uiTop(scale)) / scale;
        // Buttons live in the scrolled row, so their hit test adds the card scroll (same as mouseClicked).
        for (Clickable button : this.buttons) {
            if (!button.tooltip().isEmpty()
                    && dx >= button.x() && dx < button.x() + button.w()
                    && dy >= button.y() && dy < button.y() + button.h()) {
                gg.renderTooltip(this.font, button.tooltip(), Optional.empty(), mouseX, mouseY);
                return;
            }
        }
        for (HoverArea area : this.hovers) {
            double hitX = area.scrolled() ? dx : rawX;
            if (hitX >= area.x() && hitX < area.x() + area.w() && dy >= area.y() && dy < area.y() + area.h()
                    && !area.tooltip().isEmpty()) {
                gg.renderComponentTooltip(this.font, area.tooltip(), mouseX, mouseY);
                return;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Tabs first: they sit above the cards and do not scroll with them.
            for (TabArea tab : this.tabs) {
                if (isHovered(tab.x(), tab.y(), tab.w(), tab.h(), mouseX, mouseY)) {
                    selectPage(tab.page());
                    return true;
                }
            }
            double dx = designX(mouseX) + this.cardScroll;
            double dy = designY(mouseY);
            if (dx >= 0.0 && dy >= 0.0) {
                for (Clickable clickable : this.buttons) {
                    if (dx >= clickable.x() && dx < clickable.x() + clickable.w()
                            && dy >= clickable.y() && dy < clickable.y() + clickable.h()) {
                        clickable.action().run();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void selectPage(int page) {
        if (page == this.currentPage) {
            return;
        }
        this.currentPage = Math.max(0, Math.min(PAGE_COUNT - 1, page));
        this.cardScroll = 0.0f;
        this.cardScrollTarget = 0.0f;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double dy = designY(mouseY);
        if (dy < GRID_Y || dy > GRID_Y + CARD_VIEWPORT_H) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        double amount = scrollY != 0.0 ? -scrollY : scrollX;
        if (amount == 0.0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        float max = maxCardScroll();
        if (max <= 0.0f) {
            return false;
        }
        float step = (CARD_W + CARD_GAP) * (float) Math.signum(amount);
        this.cardScrollTarget = clamp(this.cardScrollTarget + step, 0.0f, max);
        return true;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    // AbstractContainerScreen#tick is final, so the auto-refresh rides in renderBg (once per frame).
    private void autoRefresh() {
        if (++this.refreshCooldown >= 40) {
            this.refreshCooldown = 0;
            this.refresh();
        }
    }
}
