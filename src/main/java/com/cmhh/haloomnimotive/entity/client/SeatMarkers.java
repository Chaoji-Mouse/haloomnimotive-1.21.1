package com.cmhh.haloomnimotive.entity.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

// Screen-space SEAT MARKERS for the seat picker (docs/m12-animation.md §4.4): every available seat within the
// player's reach is marked at its world position, and the seat nearest the crosshair - the one a right-click
// takes - gets the "up" mark instead of the "down" one. A seat that already has a rider is tinted RED, because
// that click is a forced swap rather than a plain boarding.
//
// The seat that counts as "nearest the crosshair" must agree with the one the SERVER picks in interact(), so it
// comes from VehicleWheelEntity.pickSeatNearCrosshair - computed with the player's own eye/view here and with the
// synced ones there. Nothing is sent over the network for the marks: they are a pure function of synced state.
public final class SeatMarkers {
    private static final ResourceLocation MARK_DOWN = hud("mark_down");
    private static final ResourceLocation MARK_UP = hud("mark_up");

    // GUI pixels per marker. The textures are 16x16, so this is drawn slightly larger than 1:1 to stay readable.
    private static final int MARK_SIZE = 18;
    // Occupied-seat tint (red) and the normal white.
    private static final float RED_R = 1.0f;
    private static final float RED_G = 0.22f;
    private static final float RED_B = 0.22f;
    private static final float ALPHA = 0.9f;

    // PNG dimensions, so the blit always samples the whole texture whatever resolution a pack ships.
    private static final Map<ResourceLocation, int[]> TEXTURE_SIZES = new HashMap<>();

    private SeatMarkers() {
    }

    private static ResourceLocation hud(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + name + ".png");
    }

    public static void render(GuiGraphics gui, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        // Only on foot: a rider is choosing nothing with the crosshair, and a sneaking player gets the GUI.
        if (mc.player.getVehicle() != null || mc.player.isShiftKeyDown()) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        Matrix4f projection = HaloOmniMotiveClient.worldProjection;

        Vec3 eye = mc.player.getEyePosition(partialTick);
        AABB around = new AABB(eye, eye).inflate(VehicleWheelEntity.SEAT_REACH + 8.0);
        List<VehicleWheelEntity> vehicles = mc.level.getEntitiesOfClass(VehicleWheelEntity.class, around);
        if (vehicles.isEmpty()) {
            return;
        }
        // The seat the server would take on a right-click: same shared picker, same answer.
        VehicleWheelEntity.SeatPick up = VehicleWheelEntity.pickSeatNearCrosshair(mc.level, mc.player);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        boolean any = false;
        for (VehicleWheelEntity vehicle : vehicles) {
            if (!vehicle.hasPhysics() || vehicle.isWrecked() || vehicle.hullFlipped()) {
                continue; // a wreck or a hull on its roof takes no riders (right-click winches it)
            }
            List<SeatDef> seats = vehicle.riderSeats();
            for (int i = 0; i < seats.size(); i++) {
                Vec3 anchor = vehicle.seatAnchorWorld(seats.get(i), partialTick);
                if (eye.distanceToSqr(anchor) > VehicleWheelEntity.SEAT_REACH * VehicleWheelEntity.SEAT_REACH) {
                    continue; // out of arm's reach: the server would not accept it either
                }
                Vector4f rel = new Vector4f((float) (anchor.x - camPos.x),
                        (float) (anchor.y - camPos.y), (float) (anchor.z - camPos.z), 1.0f);
                rel.rotate(invRot);
                if (rel.z() >= 0.0f) {
                    continue; // behind the camera
                }
                projection.transform(rel);
                if (rel.w() == 0.0f) {
                    continue;
                }
                int x = (int) Math.round(((rel.x() / rel.w()) * 0.5 + 0.5) * screenW);
                int y = (int) Math.round((0.5 - (rel.y() / rel.w()) * 0.5) * screenH);
                if (x < -MARK_SIZE || y < -MARK_SIZE || x > screenW + MARK_SIZE || y > screenH + MARK_SIZE) {
                    continue;
                }
                boolean occupied = vehicle.isSeatOccupied(i);
                boolean isUp = up != null && up.vehicle() == vehicle && up.seatIndex() == i;
                ResourceLocation texture = isUp ? MARK_UP : MARK_DOWN;
                int[] size = textureSize(mc, texture);
                if (size[0] <= 0 || size[1] <= 0) {
                    continue;
                }
                // Occupied = red on BOTH marks: the down mark says "someone is there", the up mark says "the
                // click would pull them out".
                if (occupied) {
                    RenderSystem.setShaderColor(RED_R, RED_G, RED_B, isUp ? 1.0f : 0.75f);
                } else {
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, isUp ? ALPHA : 0.6f);
                }
                gui.blit(texture, x - MARK_SIZE / 2, y - MARK_SIZE / 2, MARK_SIZE, MARK_SIZE,
                        0.0f, 0.0f, size[0], size[1], size[0], size[1]);
                any = true;
            }
        }
        if (any) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        RenderSystem.disableBlend();
    }

    private static int[] textureSize(Minecraft mc, ResourceLocation texture) {
        int[] cached = TEXTURE_SIZES.get(texture);
        if (cached != null) {
            return cached;
        }
        int width = 16;
        int height = 16;
        mc.getTextureManager().getTexture(texture);
        var resource = mc.getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (java.io.InputStream in = resource.get().open();
                 com.mojang.blaze3d.platform.NativeImage image =
                         com.mojang.blaze3d.platform.NativeImage.read(in)) {
                width = Math.max(1, image.getWidth());
                height = Math.max(1, image.getHeight());
            } catch (java.io.IOException e) {
                HaloOmniMotive.LOGGER.warn("Cannot read seat marker texture {}: {}", texture, e.getMessage());
            }
        }
        int[] size = new int[]{width, height};
        TEXTURE_SIZES.put(texture, size);
        return size;
    }
}
