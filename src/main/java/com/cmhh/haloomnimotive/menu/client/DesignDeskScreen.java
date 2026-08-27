package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.menu.DesignDeskMenu;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

// Design desk GUI - draws the design_background texture at 2x scale. The actual modification UI
// (slots, buttons, part selection) is a later step; for now the background is shown so the block
// interaction is visible. No title label - the background carries the layout.
public class DesignDeskScreen extends AbstractContainerScreen<DesignDeskMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/gui/design_background.png");
    private static final int BG_WIDTH = 170;  // texture pixels
    private static final int BG_HEIGHT = 128;
    private static final int SCALE = 2;

    public DesignDeskScreen(DesignDeskMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = BG_WIDTH * SCALE;
        this.imageHeight = BG_HEIGHT * SCALE;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(this.leftPos, this.topPos, 0.0f);
        pose.scale(SCALE, SCALE, 1.0f);
        guiGraphics.blit(BACKGROUND, 0, 0, 0, 0, BG_WIDTH, BG_HEIGHT, BG_WIDTH, BG_HEIGHT);
        pose.popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // No labels - the background carries the layout.
    }
}
