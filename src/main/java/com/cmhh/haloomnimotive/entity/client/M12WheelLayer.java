package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.M12Vehicle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

// Renders the swappable wheel model (assets/haloomnimotive/geo/appearance/wheel_offroad.json) at the
// M12's four reserved wheel bones. The wheels live in a separate geo file so the S1-3 modification
// system can swap the equipped wheel per vehicle without touching the body model. The body model's
// wheel bones already carry the procedural spin/steer (M12Model.setCustomAnimations), and this layer
// renders inside each bone's transform, so the wheel inherits both automatically.
public class M12WheelLayer extends GeoRenderLayer<M12Vehicle> {
    // Reserved wheel positions in m12.geo.json (children of the now cube-less "wheel" bone).
    private static final String[] WHEEL_BONES = {"wheelR0Turn", "wheelL0Turn", "wheelR1", "wheelL1"};

    private static final ResourceLocation WHEEL_MODEL =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/appearance/wheel_offroad.json");
    private static final ResourceLocation WHEEL_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/appearance/wheel_offroad.png");

    // Standalone geo model for a single wheel; no animation file (the wheel is animated procedurally
    // by the body model's wheel bones, whose transform this layer renders inside of).
    private final GeoModel<M12Vehicle> wheelModel = new GeoModel<>() {
        @Override
        public ResourceLocation getModelResource(M12Vehicle animatable) {
            return WHEEL_MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(M12Vehicle animatable) {
            return WHEEL_TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(M12Vehicle animatable) {
            return null;
        }
    };

    public M12WheelLayer(GeoRenderer<M12Vehicle> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, M12Vehicle animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (buffer == null || !isWheelBone(bone.getName()))
            return;

        // The pose stack is already at the wheel bone's pivot (the axle) with spin/steer applied.
        BakedGeoModel baked = this.wheelModel.getBakedModel(this.wheelModel.getModelResource(animatable));
        if (baked.topLevelBones().isEmpty())
            return;

        // Align the wheel model's OWN axle pivot (its top-level bone's pivot, e.g. "wheel_offroad")
        // onto the reserved wheel bone's pivot (the `bone` this layer was invoked for). The pose here
        // is the bone's pivot-rotation transform: a pose-local point q lands at model point P + R(q-P)
        // (P = bone's baked pivot, R = spin/steer), so the pose origin sits at P - R(P) - i.e. the
        // model origin whenever the bone has no rotation. To land the wheel axle on P, its pose-local
        // position (T + axlePivot after our translate T) must equal P, giving T = P - axlePivot.
        GeoBone axle = baked.topLevelBones().get(0);

        // The left-side wheels (wheelR0Turn / wheelR1) mount the same non-mirrored wheel model as the
        // right side, so the hub faces OUTboard and the tread rides INboard. Rotate the WHEEL MODEL
        // (its own root bone - NOT the vehicle's reserved bones) 180° about its axle point to mirror
        // it onto the left side: the hub then faces inboard and the tread outboard. The rotation is
        // about the axle pivot, so the wheel stays centered on the reserved bone.
        boolean mirrorLeft = bone.getName().equals("wheelL0Turn") || bone.getName().equals("wheelL1");
        axle.setRotY(mirrorLeft ? (float) Math.PI : 0.0f);

        poseStack.pushPose();
        poseStack.translate((bone.getPivotX() - axle.getPivotX()) / 16f,
                (bone.getPivotY() - axle.getPivotY()) / 16f,
                (bone.getPivotZ() - axle.getPivotZ()) / 16f);

        RenderType wheelRenderType = getRenderer().getRenderType(animatable, WHEEL_TEXTURE, bufferSource, partialTick);
        if (wheelRenderType != null) {
            // Render the wheel's top-level bones directly with renderRecursively instead of reRender:
            // reRender runs the full entity pipeline again (re-applying the vehicle's yaw/pitch/roll)
            // and skips drawing entirely when handed a null buffer (GeoEntityRenderer.actuallyRender
            // guards with `if (buffer != null)`).
            VertexConsumer wheelBuffer = bufferSource.getBuffer(wheelRenderType);
            for (GeoBone group : baked.topLevelBones()) {
                getRenderer().renderRecursively(poseStack, animatable, group, wheelRenderType, bufferSource,
                        wheelBuffer, true, partialTick, packedLight, packedOverlay, 0xFFFFFFFF);
            }
        }

        poseStack.popPose();
    }

    private static boolean isWheelBone(String name) {
        for (String boneName : WHEEL_BONES) {
            if (boneName.equals(name))
                return true;
        }
        return false;
    }
}
