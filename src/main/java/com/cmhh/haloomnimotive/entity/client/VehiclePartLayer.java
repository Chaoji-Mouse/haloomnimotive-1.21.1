package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.HashMap;
import java.util.Map;

// Renders the vehicle's EQUIPPED attachment appearances (wheel, turret, ...) at the base model's
// binding bones (from the chassis attachment catalog, see AttachmentBinding). Parts live in separate
// geo files so the modification system can swap them without touching the base body model. The base
// model's bones already carry the procedural spin/steer (VehicleWheelModel.setCustomAnimations), and
// this layer renders inside each bone's transform, so the part inherits them automatically. Parts
// with visibility=false (e.g. appearance covers) are not drawn - the base model's own bone geometry
// shows instead.
public class VehiclePartLayer extends GeoRenderLayer<VehicleWheelEntity> {
    private final Map<PartAppearance, GeoModel<VehicleWheelEntity>> modelCache = new HashMap<>();

    public VehiclePartLayer(GeoRenderer<VehicleWheelEntity> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, VehicleWheelEntity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (buffer == null) {
            return;
        }
        String boneName = bone.getName();
        for (Map.Entry<String, PartAppearance> e : animatable.getEquippedParts().entrySet()) {
            AttachmentBinding binding = animatable.getBindings().get(e.getKey());
            if (binding == null || !binding.visibility()) {
                continue; // hidden part (appearance cover / no visible model)
            }
            boolean mirror = binding.mirrorBones().contains(boneName);
            if (!mirror && !binding.bones().contains(boneName)) {
                continue;
            }
            this.renderPart(poseStack, animatable, bone, e.getValue(), mirror, bufferSource, partialTick, packedLight, packedOverlay);
        }
    }

    private void renderPart(PoseStack poseStack, VehicleWheelEntity animatable, GeoBone bone, PartAppearance part,
                            boolean mirror, MultiBufferSource bufferSource, float partialTick,
                            int packedLight, int packedOverlay) {
        // Skip parts with no model (appearance-cover-only parts) or whose model isn't baked.
        if (part.model() == null || !GeckoLibCache.getBakedModels().containsKey(part.model())) {
            return;
        }
        GeoModel<VehicleWheelEntity> partModel = this.modelCache.computeIfAbsent(part, PartGeoModel::new);
        BakedGeoModel baked = partModel.getBakedModel(part.model());
        if (baked.topLevelBones().isEmpty()) {
            return;
        }

        // The pose stack is already at the base bone's pivot (axle/mount) with any procedural rotation
        // applied. Align the part's OWN top-level-bone pivot onto the base bone's pivot: a pose-local
        // point q lands at model point P + R(q-P) (P = base bone's baked pivot, R = spin/steer), so
        // to land the part pivot on P its pose-local position (T + partPivot) must equal P, giving
        // T = P - partPivot. (Derivation carried over from the original M12WheelLayer.)
        GeoBone partRoot = baked.topLevelBones().get(0);
        // Weapon turrets: drive the part's own idle/fire clips (data-driven mini player, see
        // TurretPartAnimation) and the gunner's aim - yaw on the top-level bone, pitch on its "barrel"
        // child. Turrets are never mirrored (the mirror flag only applies to wheels/parts).
        if (!part.weapons().isEmpty()) {
            float yaw = animatable.getTurretYaw(partialTick);
            float pitch = animatable.getBarrelPitch(partialTick);
            TurretPartAnimation anim = part.animation() == null ? null : TurretPartAnimation.of(part.animation());
            if (anim != null) {
                anim.apply(animatable, partRoot, partialTick, animatable.isTurretFiring(), yaw, pitch);
            } else {
                TurretPartAnimation.applyAim(partRoot, yaw, pitch);
            }
        } else {
            // Mirror: rotate the PART model's own root bone 180° about its pivot (left wheels: hub faces
            // inboard, tread outboard). The baked model is shared/global, so the rotation is reset on
            // every matching render.
            partRoot.setRotY(mirror ? (float) Math.PI : 0.0f);
        }

        poseStack.pushPose();
        poseStack.translate((bone.getPivotX() - partRoot.getPivotX()) / 16f,
                (bone.getPivotY() - partRoot.getPivotY()) / 16f,
                (bone.getPivotZ() - partRoot.getPivotZ()) / 16f);

        RenderType partRenderType = getRenderer().getRenderType(animatable, part.texture(), bufferSource, partialTick);
        if (partRenderType != null) {
            // Render the part's top-level bones directly with renderRecursively instead of reRender:
            // reRender runs the full entity pipeline again (re-applying the vehicle's yaw/pitch/roll)
            // and skips drawing entirely when handed a null buffer.
            VertexConsumer partBuffer = bufferSource.getBuffer(partRenderType);
            for (GeoBone group : baked.topLevelBones()) {
                getRenderer().renderRecursively(poseStack, animatable, group, partRenderType, bufferSource,
                        partBuffer, true, partialTick, packedLight, packedOverlay, 0xFFFFFFFF);
            }
        }

        poseStack.popPose();
    }

    // Standalone geo model for a single part appearance; no animation file (parts are animated
    // procedurally by the base model's bones, whose transform this layer renders inside of).
    private static final class PartGeoModel extends GeoModel<VehicleWheelEntity> {
        private final PartAppearance appearance;

        PartGeoModel(PartAppearance appearance) {
            this.appearance = appearance;
        }

        @Override
        public ResourceLocation getModelResource(VehicleWheelEntity animatable) {
            return this.appearance.model();
        }

        @Override
        public ResourceLocation getTextureResource(VehicleWheelEntity animatable) {
            return this.appearance.texture();
        }

        @Override
        public ResourceLocation getAnimationResource(VehicleWheelEntity animatable) {
            return null;
        }
    }
}
