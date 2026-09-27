package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;

// Renders the large-caliber round in flight as a small camera-facing quad using the entity texture
// (haloomnimotive:textures/entity/bullet.png) - a visible placeholder for the round. The turret pass
// can swap this for an oriented 3D tracer model without touching the entity's server-side behaviour.
public class LargeCaliberBulletRenderer extends EntityRenderer<LargeCaliberBulletEntity> {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/entity/bullet.png");

    // Half-width of the drawn quad in blocks (the round's on-screen size).
    private static final float SIZE = 0.25f;

    public LargeCaliberBulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(LargeCaliberBulletEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        // Face the camera like a vanilla thrown item; the texture's up stays screen-up.
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        Matrix4f matrix = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.addVertex(consumer, matrix, pose, -SIZE, -SIZE, 0.0f, 1.0f, packedLight);
        this.addVertex(consumer, matrix, pose, SIZE, -SIZE, 1.0f, 1.0f, packedLight);
        this.addVertex(consumer, matrix, pose, SIZE, SIZE, 1.0f, 0.0f, packedLight);
        this.addVertex(consumer, matrix, pose, -SIZE, -SIZE, 0.0f, 1.0f, packedLight);
        this.addVertex(consumer, matrix, pose, SIZE, SIZE, 1.0f, 0.0f, packedLight);
        this.addVertex(consumer, matrix, pose, -SIZE, SIZE, 0.0f, 0.0f, packedLight);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private void addVertex(VertexConsumer consumer, Matrix4f matrix, PoseStack.Pose pose,
            float x, float y, float u, float v, int packedLight) {
        consumer.addVertex(matrix, x, y, 0.0f)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, 0.0f, 0.0f, 1.0f);
    }

    @Override
    public ResourceLocation getTextureLocation(LargeCaliberBulletEntity entity) {
        return TEXTURE;
    }
}
