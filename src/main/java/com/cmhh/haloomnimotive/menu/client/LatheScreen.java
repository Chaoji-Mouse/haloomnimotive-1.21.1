package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.LatheMenu;
import com.cmhh.haloomnimotive.network.CreateVehiclePayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.PackManager.Material;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Lathe GUI (176x166, vanilla container layout). A written blueprint in the top-right slot shows its
// chassis / modifications / materials in the info area; the "创造载具" button consumes the materials
// and binds the blank car key to the blueprint's design. The button is disabled (with a tooltip)
// until a written blueprint + blank key are in place and the player has all materials.
public class LatheScreen extends AbstractContainerScreen<LatheMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/lathe_background.png");
    private static final int BG_W = 176, BG_H = 166;

    // Info text area + create button (texture pixels, 1:1 screen pixels - no scale).
    private static final int INFO_X0 = 6, INFO_Y0 = 6, INFO_X1 = 131, INFO_Y1 = 79;
    private static final int BTN_X0 = 135, BTN_Y0 = 66, BTN_X1 = 166, BTN_Y1 = 80;

    // The blueprint is the only input that changes the info panel/materials. Rebuilding it every frame
    // used to run PackManager.resolve() (including the Powertrain power-peak scan) at 60+ FPS, which was
    // both a frame-time problem and a log flood (resolve() used to log at INFO).
    private ItemStack cachedBlueprint = ItemStack.EMPTY;
    private List<Component> cachedInfoLines = List.of();
    private List<Material> cachedMaterials = List.of();
    private int cachedMatsStart;

    public LatheScreen(LatheMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = BG_W;
        this.imageHeight = BG_H;
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        refreshDesignCache();
        gg.blit(BACKGROUND, this.leftPos, this.topPos, 0, 0, BG_W, BG_H, BG_W, BG_H);
        drawInfo(gg);
        drawButton(gg);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // No block-name title / "Inventory" label - the background carries the layout.
    }

    // --- Info area: the blueprint's design (auto-wrapped) ---

    private void refreshDesignCache() {
        ItemStack blueprint = this.menu.getBlueprintStack();
        if (ItemStack.matches(blueprint, this.cachedBlueprint)) {
            return;
        }
        this.cachedBlueprint = blueprint.copy();
        this.cachedInfoLines = List.of();
        this.cachedMaterials = List.of();
        this.cachedMatsStart = 0;
        if (!BlueprintItem.isWritten(blueprint)) {
            return;
        }
        int maxWidth = INFO_X1 - INFO_X0 - 4;
        List<Component> lines = new ArrayList<>();

        BaseVehicleData base = PackManager.getBase(BlueprintItem.getVehicleId(blueprint));
        Component chassis = base != null
                ? Component.translatableWithFallback("haloomnimotive.base." + base.id(), base.id())
                : Component.literal(BlueprintItem.getVehicleId(blueprint));
        lines.addAll(wrap(Component.translatable("haloomnimotive.lathe.chassis").getString() + " " + chassis.getString(), maxWidth));

        String separator = Component.translatable("haloomnimotive.list_separator").getString();
        StringBuilder mods = new StringBuilder(Component.translatable("haloomnimotive.lathe.mods").getString()).append(" ");
        boolean first = true;
        for (Map.Entry<String, String> e : BlueprintItem.getParts(blueprint).entrySet()) {
            if (!first) {
                mods.append(separator);
            }
            first = false;
            mods.append(partName(e.getKey(), e.getValue()).getString());
        }
        lines.addAll(wrap(mods.toString(), maxWidth));

        this.cachedMaterials = PackManager.designMaterials(BlueprintItem.getVehicleId(blueprint),
                BlueprintItem.getParts(blueprint));
        StringBuilder mats = new StringBuilder(Component.translatable("haloomnimotive.lathe.materials").getString())
                .append(Component.translatable("haloomnimotive.colon").getString());
        first = true;
        for (Material m : this.cachedMaterials) {
            if (!first) {
                mats.append(separator);
            }
            first = false;
            mats.append(new ItemStack(m.item()).getHoverName().getString()).append("×").append(m.count());
        }
        lines.addAll(wrap(mats.toString(), maxWidth));
        // Materials section starts at the first line that begins with the materials label.
        String matsLabel = Component.translatable("haloomnimotive.lathe.materials").getString();
        this.cachedMatsStart = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getString().startsWith(matsLabel)) {
                this.cachedMatsStart = i;
                break;
            }
        }
        this.cachedInfoLines = List.copyOf(lines);
    }

    private void drawInfo(GuiGraphics gg) {
        if (this.cachedInfoLines.isEmpty()) {
            return;
        }
        // Draw the wrapped lines, clipped to the info area. Materials lines are yellow.
        gg.enableScissor(this.leftPos + INFO_X0, this.topPos + INFO_Y0, this.leftPos + INFO_X1, this.topPos + INFO_Y1);
        int y = this.topPos + INFO_Y0 + 2;
        for (int i = 0; i < this.cachedInfoLines.size(); i++) {
            int color = i >= this.cachedMatsStart ? 0xFFFFFF55 : 0xFFFFFFFF;
            gg.drawString(this.font, this.cachedInfoLines.get(i), this.leftPos + INFO_X0 + 2, y, color);
            y += 9;
        }
        gg.disableScissor();
    }

    private Component partName(String partType, String id) {
        PartAppearance app = PackManager.getAttachment(partType, id);
        return app != null ? app.displayName() : Component.literal(id);
    }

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

    // --- Create button ---

    // Why the create button is unavailable, or null when it can be pressed. This distinguishes the three
    // real reasons instead of always saying "insufficient materials".
    private Component createHint() {
        refreshDesignCache();
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return Component.translatable("haloomnimotive.lathe.need_player");
        }
        ItemStack blueprint = this.menu.getBlueprintStack();
        ItemStack key = this.menu.getCarkeyStack();
        if (!BlueprintItem.isWritten(blueprint)) {
            return Component.translatable("haloomnimotive.lathe.need_blueprint");
        }
        if (!key.is(HaloOmniMotive.CAR_KEY.get()) || CarKeyItem.isBound(key)) {
            return Component.translatable("haloomnimotive.lathe.need_key");
        }
        if (player.getAbilities().instabuild) {
            return null; // creative mode: materials are not required/consumed
        }
        for (Material m : this.cachedMaterials) {
            int have = 0;
            // Count the whole inventory (main + offhand + armour), exactly like the server-side
            // CreateVehiclePayload check; counting only main-inventory slots made the client reject a
            // design whose materials were in the offhand.
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(m.item())) {
                    have += s.getCount();
                }
            }
            if (have < m.count()) {
                return Component.translatable("haloomnimotive.lathe.need_materials");
            }
        }
        return null;
    }

    private boolean createEnabled() {
        return createHint() == null;
    }

    private void drawButton(GuiGraphics gg) {
        int x0 = this.leftPos + BTN_X0, y0 = this.topPos + BTN_Y0;
        int x1 = this.leftPos + BTN_X1, y1 = this.topPos + BTN_Y1;
        boolean enabled = createEnabled();

        gg.fill(x0, y0, x1, y1, enabled ? 0xFF5A5A5A : 0xFF3A3A3A);
        gg.fill(x0, y0, x1, y0 + 1, 0xFF9A9A9A);
        gg.fill(x0, y1 - 1, x1, y1, 0xFF202020);
        gg.fill(x0, y0, x0 + 1, y1, 0xFF9A9A9A);
        gg.fill(x1 - 1, y0, x1, y1, 0xFF202020);

        Component label = Component.translatable("haloomnimotive.lathe.create");
        int textW = this.font.width(label);
        float scale = Math.min(1.0f, (x1 - x0 - 4) / (float) textW);
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate((x0 + x1) / 2.0f, (y0 + y1) / 2.0f, 0.0f);
        pose.scale(scale, scale, 1.0f);
        gg.drawString(this.font, label, -textW / 2, -4, enabled ? 0xFFFFFFFF : 0xFFAAAAAA);
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        // Tooltip when hovering the disabled create button (missing a valid blueprint/key or materials).
        boolean hovering = mouseX >= this.leftPos + BTN_X0 && mouseX < this.leftPos + BTN_X1
                && mouseY >= this.topPos + BTN_Y0 && mouseY < this.topPos + BTN_Y1;
        if (hovering) {
            Component hint = createHint();
            if (hint != null) {
                gg.renderTooltip(this.font, hint, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean inButton = mouseX >= this.leftPos + BTN_X0 && mouseX < this.leftPos + BTN_X1
                && mouseY >= this.topPos + BTN_Y0 && mouseY < this.topPos + BTN_Y1;
        if (inButton && createEnabled()) {
            PacketDistributor.sendToServer(new CreateVehiclePayload());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
