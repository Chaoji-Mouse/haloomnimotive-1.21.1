package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotiveClient;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.platform.GlStateManager;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// The rounds' glow, drawn on SCREEN.
//
// Why screen space rather than a world quad: the glow is a light bloom the player reads as brightness, so it
// must not be dimmed by world lighting, fog, or depth - and a world quad the size of the round is only a few
// pixels. Here each in-flight round's position is projected through the frame's own camera and its
// `flash_texture` is blitted at that pixel with a additive-ish blend, so the bloom is crisp, always full
// brightness, and reads exactly like the pack's flash artwork.
//
// This runs from the HUD render pass, i.e. AFTER the world, so nothing in the world can occlude the glow. That
// is intentional: the glow is light, and a shell's light is visible even when the shell itself is behind cover.
public final class BulletGlowLayer {
    private BulletGlowLayer() {
    }

    public static void render(GuiGraphics gui, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        AABB around = mc.player.getBoundingBox().inflate(GLOW_RANGE);
        List<LargeCaliberBulletEntity> rounds =
                mc.level.getEntitiesOfClass(LargeCaliberBulletEntity.class, around);
        if (rounds.isEmpty()) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Quaternionf invRot = new Quaternionf(camera.rotation()).conjugate();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        RenderSystem.enableBlend();
        // Additive: a glow BRIGHTENS what is behind it. Plain alpha blending over a bright sky reads as
        // nothing at all, which is why the world-space version was invisible.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

        boolean any = false;
        for (LargeCaliberBulletEntity round : rounds) {
            ResourceLocation flash = round.getLookFlashTexture();
            if (flash == null || !textureAvailable(flash)) {
                continue;
            }
            // Interpolated position, so the bloom tracks the round smoothly between ticks.
            double x = Mth.lerp(partialTick, round.xo, round.getX());
            double y = Mth.lerp(partialTick, round.yo, round.getY());
            double z = Mth.lerp(partialTick, round.zo, round.getZ());

            Vector4f rel = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1.0f);
            rel.rotate(invRot);
            if (rel.z() >= 0.0f) {
                continue; // behind the camera
            }
            // OCCLUSION: the bloom is drawn on top of the world, so without this test it would shine through
            // walls - a light the player can see with no line of sight to it. Trace the camera -> round segment
            // against block collision shapes and skip the glow when anything solid is in the way. Entities are
            // deliberately not tested: a round passing behind a mob is still visible to the shooter.
            if (isOccluded(mc, camPos, x, y, z)) {
                continue;
            }
            Matrix4f proj = mc.gameRenderer.getProjectionMatrix(HaloOmniMotiveClient.currentFrameFov);
            proj.transform(rel);
            if (rel.w() == 0.0f) {
                continue;
            }
            double sx = ((rel.x() / rel.w()) * 0.5 + 0.5) * w;
            double sy = (1.0 - ((rel.y() / rel.w()) * 0.5 + 0.5)) * h;

            // FIXED pixel size: the bloom does not shrink with distance. It is a screen-space marker of where
            // the round is, so it stays equally readable across the whole engagement range rather than fading
            // to nothing at range. `flash_size` only nudges it, centred on GLOW_PIXELS.
            int size = (int) Math.max(MIN_PIXELS, Math.min(MAX_PIXELS,
                    GLOW_PIXELS * Math.max(0.25f, round.getLookFlashScale())));
            if (sx < -size || sy < -size || sx > w + size || sy > h + size) {
                continue; // off screen
            }
            int half = size / 2;
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            gui.blit(flash, (int) sx - half, (int) sy - half, 0, 0.0f, 0.0f, size, size, size, size);
            any = true;
        }
        if (any) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // Whether a solid block sits between the camera and the round, i.e. whether the player can actually see it.
    // Uses the same clip vanilla uses for line of sight (block COLLIDER shapes, no fluids): the segment is
    // shortened by a small epsilon so the round's own neighbouring block never occludes it by rounding.
    private static boolean isOccluded(Minecraft mc, Vec3 camPos, double x, double y, double z) {
        Vec3 from = camPos;
        Vec3 to = new Vec3(x, y, z);
        double len = from.distanceTo(to);
        if (len < 1.0e-3) {
            return false; // on top of the camera: nothing can be between them
        }
        Vec3 dir = to.subtract(from).scale(1.0 / len);
        // Stop just short of the round so the block it is about to hit does not count as occluding it.
        Vec3 end = from.add(dir.scale(Math.max(0.0, len - OCCLUSION_EPS)));
        BlockHitResult hit = mc.level.clip(new ClipContext(from, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() != HitResult.Type.MISS;
    }

    // Client-side fallback for a pack typo: no glow rather than the missing-texture tile. The server never
    // performs this check (see LargeCaliberBulletEntity.spawn).
    private static final Set<ResourceLocation> MISSING_LOGGED = new HashSet<>();

    private static boolean textureAvailable(ResourceLocation texture) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getResourceManager() == null) {
            return true;
        }
        if (mc.getResourceManager().getResource(texture).isPresent()) {
            return true;
        }
        if (MISSING_LOGGED.add(texture)) {
            com.cmhh.haloomnimotive.HaloOmniMotive.LOGGER.warn(
                    "Weapon flash texture {} is not in the resource pack - no round glow", texture);
        }
        return false;
    }

    // Only rounds near the player are considered; the list is rebuilt each frame anyway.
    private static final double GLOW_RANGE = 192.0;
    // The line-of-sight clip stops this far short of the round, so the block it is sitting against does not
    // register as an occluder.
    private static final double OCCLUSION_EPS = 0.15;
    // The bloom's size on screen, in GUI pixels, INDEPENDENT of distance (see render()). A screen-space glow is
    // a marker of where the round is, so it must stay equally readable near and far. The pack's `flash_size`
    // scales it around this value.
    private static final double GLOW_PIXELS = 32.0;
    private static final int MIN_PIXELS = 4;
    private static final int MAX_PIXELS = 256;
}


