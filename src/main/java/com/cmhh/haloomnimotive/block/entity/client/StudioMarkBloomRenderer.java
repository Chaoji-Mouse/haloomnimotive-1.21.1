package com.cmhh.haloomnimotive.block.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The studio corner marks' blue beacon (2026-12-29, user: "4个柱子分别像车灯一样蓝色辉光...
// 顺时针依次闪烁"). Exactly the chassis `light_bloom` treatment (see VehicleLightBloomRenderer): a
// SCREEN-SPACE additive blit on top of the world, so the glow is unaffected by fog or world light,
// never z-fights the pillar model, and stays crisp at any distance. Every LIT corner (the clockwise
// chase lives in StudioMarkBlockEntity.blinkLit) draws the shipped pack's blue_bloom.png with the
// user's gate numbers: visible out to `distance` 32 blocks, `size` 1.
public final class StudioMarkBloomRenderer {
    private StudioMarkBloomRenderer() {
    }

    // The shipped pack's blooms (packs/default_vehicle/assets/default_vehicle/...): BLUE while the
    // studio is EMPTY, RED while a vehicle is parked on it (user, corrected 2026-12-29: "没车的
    // 时候蓝光，有车红光") - the corner chase doubles as an occupancy light. Pack textures like the
    // vehicle lamps' - the packs are mounted as resource packs, so the vanilla resource manager
    // serves them under the pack's own namespace.
    private static final ResourceLocation BLOOM_BLUE =
            ResourceLocation.fromNamespaceAndPath("default_vehicle", "textures/bloom/blue_bloom.png");
    private static final ResourceLocation BLOOM_RED =
            ResourceLocation.fromNamespaceAndPath("default_vehicle", "textures/bloom/red_bloom.png");
    private static final double DISTANCE = 64.0;
    // 2026-12-29 三改: "辉光大小改为1.5".
    private static final double SIZE = 1.5;
    // The same screen sizing as the vehicle blooms (VehicleLightBloomRenderer.SCREEN_SCALE).
    private static final double SCREEN_SCALE = 2.0;
    private static final int MAX_PIXELS = 512;
    // The glow centre rides half a block higher than before (二改: "辉光位置向上半格").
    private static final double GLOW_HEIGHT = 1.6;
    // The line-of-sight clip stops this far short of the mark, so the block the mark sits against
    // does not occlude its own glow.
    private static final double OCCLUSION_EPS = 0.15;

    // PNG dimensions, cached (see VehicleLightBloomRenderer.textureSize).
    private static final Map<ResourceLocation, int[]> TEXTURE_SIZES = new HashMap<>();

    public static void render(GuiGraphics gui, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        List<StudioMarkBlockEntity> marks = StudioMarkBlockEntity.loadedNear(camera.getPosition(), DISTANCE);
        if (marks.isEmpty()) {
            return;
        }
        Vec3 camPos = camera.getPosition();
        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        // The frame's REAL world projection captured at AFTER_WEATHER (HaloOmniMotiveClient).
        Matrix4f projection = HaloOmniMotiveClient.worldProjection;

        RenderSystem.enableBlend();
        // Additive: a beacon brightens what is behind it, exactly like the vehicle lamp blooms.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        boolean any = false;
        for (StudioMarkBlockEntity mark : marks) {
            ResourceLocation bloom = mark.blinkOccupied() ? BLOOM_RED : BLOOM_BLUE;
            int[] texture = textureSize(mc, bloom);
            // The blink is a SIZE PULSE (小 -> 大 -> 最小): the factor scales the glow inside the
            // corner's own 1 s slot, and the next corner takes over the instant it ends.
            double factor = mark.blinkSizeFactor(partialTick);
            if (factor <= 0.002) {
                continue; // at the pulse's minimum, or not this corner's turn
            }
            Vec3 light = new Vec3(mark.getBlockPos().getX() + 0.5,
                    mark.getBlockPos().getY() + GLOW_HEIGHT, mark.getBlockPos().getZ() + 0.5);
            double distance = camPos.distanceTo(light);
            if (distance > DISTANCE || distance < 1.0e-4) {
                continue;
            }
            double distanceFactor = Mth.clamp(1.0 - distance / DISTANCE, 0.0, 1.0);
            if (distanceFactor <= 0.0) {
                continue;
            }
            int height = (int) Math.round(texture[1] * SIZE * SCREEN_SCALE * distanceFactor * factor);
            if (height < 1) {
                continue;
            }
            int width = (int) Math.round((double) height * texture[0] / texture[1]);
            if (width < 1) {
                continue;
            }
            if (width > MAX_PIXELS || height > MAX_PIXELS) {
                double downscale = MAX_PIXELS / (double) Math.max(width, height);
                width = Math.max(1, (int) Math.round(width * downscale));
                height = Math.max(1, (int) Math.round(height * downscale));
            }
            Vector4f rel = new Vector4f((float) (light.x - camPos.x),
                    (float) (light.y - camPos.y), (float) (light.z - camPos.z), 1.0f);
            rel.rotate(invRot);
            if (rel.z() >= 0.0f) {
                continue; // behind the camera
            }
            projection.transform(rel);
            if (rel.w() == 0.0f) {
                continue;
            }
            double sx = ((rel.x() / rel.w()) * 0.5 + 0.5) * screenW;
            double sy = (1.0 - ((rel.y() / rel.w()) * 0.5 + 0.5)) * screenH;
            if (!Double.isFinite(sx) || !Double.isFinite(sy)) {
                continue;
            }
            if (sx < -width || sy < -height || sx > screenW + width || sy > screenH + height) {
                continue;
            }
            // The HUD pass is on top of the world, so without a line-of-sight test the glow would shine
            // through walls. Only blocks are tested - the mark's own pillar is a non-colliding block
            // that does not register as an occluder here.
            if (isOccluded(mc, camPos, light)) {
                continue;
            }
            int x = (int) Math.round(sx) - width / 2;
            int y = (int) Math.round(sy) - height / 2;
            // 11-arg blit: the full native source region stretched to the destination (no tiling).
            gui.blit(bloom, x, y, width, height, 0.0f, 0.0f,
                    texture[0], texture[1], texture[0], texture[1]);
            any = true;
        }
        if (any) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // Whether a solid block sits between the camera and the mark (see VehicleLightBloomRenderer).
    private static boolean isOccluded(Minecraft mc, Vec3 camPos, Vec3 light) {
        double len = camPos.distanceTo(light);
        if (len < 1.0e-3) {
            return false;
        }
        Vec3 dir = light.subtract(camPos).scale(1.0 / len);
        Vec3 end = camPos.add(dir.scale(Math.max(0.0, len - OCCLUSION_EPS)));
        BlockHitResult hit = mc.level.clip(new ClipContext(camPos, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() != HitResult.Type.MISS;
    }

    // PNG dimensions of the bloom texture, cached; the resource read is only for the native size
    // (see VehicleLightBloomRenderer.textureSize).
    private static int[] textureSize(Minecraft mc, ResourceLocation texture) {
        int[] cached = TEXTURE_SIZES.get(texture);
        if (cached != null) {
            return cached;
        }
        int width = 32;
        int height = 16;
        mc.getTextureManager().getTexture(texture);
        var resource = mc.getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                width = Math.max(1, image.getWidth());
                height = Math.max(1, image.getHeight());
            } catch (IOException e) {
                HaloOmniMotive.LOGGER.warn("Cannot read mark bloom texture {}: {}", texture, e.getMessage());
            }
        }
        int[] size = {width, height};
        TEXTURE_SIZES.put(texture, size);
        return size;
    }
}
