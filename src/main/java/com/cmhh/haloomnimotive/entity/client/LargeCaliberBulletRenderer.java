package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Set;

// Renders the large-caliber round in flight as a small camera-facing quad using the entity texture
// (haloomnimotive:textures/entity/bullet.png) - a visible placeholder for the round. The turret pass
// can swap this for an oriented 3D tracer model without touching the entity's server-side behaviour.
public class LargeCaliberBulletRenderer extends EntityRenderer<LargeCaliberBulletEntity> {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/entity/bullet.png");

    // Half-width of the drawn quad in blocks when the weapon names no `texture_size`.
    private static final float SIZE = 0.25f;

    // Floor on the glow's size, in multiples of the round's half-size. A round is a few pixels on screen, so a
    // glow at the round's own scale is not visible at all; this keeps the flash readable however small
    // `flash_size` is authored. Raise the pack's `flash_size` for a bigger bloom.
    private static final float FLASH_MIN_SCALE = 3.0f;

    public LargeCaliberBulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(LargeCaliberBulletEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        // The round's own look, from the firing weapon's `texture` block (synced entity data). A weapon that
        // names no texture - or names one the pack does not ship - keeps the built-in round (see
        // WeaponTextureSpec), so a typo can never show the missing-texture tile.
        ResourceLocation texture = entity.getLookTexture();
        if (texture == null || !textureAvailable(texture)) {
            texture = TEXTURE;
        }
        float size = entity.getLookSize();
        poseStack.pushPose();
        // Face the camera like a vanilla thrown item; the texture's up stays screen-up.
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        Matrix4f matrix = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();
        // The round itself is drawn EMISSIVE: a tracer round is its own light source, so it must not be shaded
        // by the time of day, fog or the block light where it happens to be. Its alpha is NOT used as a cutout
        // (the artwork is a glow, so treating it as solid geometry is what makes it read as a lit tracer).
        //
        // The round's `flash_texture` is NOT drawn here: that is a screen-space bloom, handled by
        // BulletGlowLayer, so it is neither dimmed by world light nor hidden by anything the round passes.
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(texture));
        this.addVertex(consumer, matrix, pose, -size, -size, 0.0f, 1.0f);
        this.addVertex(consumer, matrix, pose, size, -size, 1.0f, 1.0f);
        this.addVertex(consumer, matrix, pose, size, size, 1.0f, 0.0f);
        this.addVertex(consumer, matrix, pose, -size, -size, 0.0f, 1.0f);
        this.addVertex(consumer, matrix, pose, size, size, 1.0f, 0.0f);
        this.addVertex(consumer, matrix, pose, -size, size, 0.0f, 0.0f);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    // A round vertex: full-bright (the round is its own light) andwhite, so the artwork's own colours show.
    private void addVertex(VertexConsumer consumer, Matrix4f matrix, PoseStack.Pose pose,
            float x, float y, float u, float v) {
        consumer.addVertex(matrix, x, y, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);
    }

    // Client-side existence check: a pack typo must fall back to the built-in round instead of drawing the
    // purple/black missing-texture tile. The server intentionally never performs this check (it has no client
    // resource manager, and referencing Minecraft from common code breaks dedicated servers).
    private static final Set<ResourceLocation> MISSING_LOGGED = new HashSet<>();

    private static boolean textureAvailable(ResourceLocation texture) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null) {
            return true; // very early render / shutdown: let the texture manager handle it
        }
        if (mc.getResourceManager().getResource(texture).isPresent()) {
            return true;
        }
        if (MISSING_LOGGED.add(texture)) {
            HaloOmniMotive.LOGGER.warn("Weapon round texture {} is not in the resource pack - using the built-in round",
                    texture);
        }
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(LargeCaliberBulletEntity entity) {
        return TEXTURE;
    }
}


