package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

// GeckoLib entity renderer for the generic vehicle_wheel. The base model is selected per-entity by
// the resolved content-pack base appearance (VehicleWheelModel); layered parts (wheel, engine, ...)
// render on the base's bones via VehiclePartLayer.
public class VehicleWheelRenderer extends GeoEntityRenderer<VehicleWheelEntity> {
    public VehicleWheelRenderer(EntityRendererProvider.Context context) {
        super(context, new VehicleWheelModel());
        // Render the vehicle's resolved layered part appearances (content-pack driven). Swappable so
        // the modification system can change the equipped parts per vehicle.
        addRenderLayer(new VehiclePartLayer(this));
    }

    // A WRECK (see VehicleWheelEntity.onDestroyed) is a burnt-out hulk: the chassis renders PURE BLACK.
    // GeckoLib multiplies this colour into every vertex of the base model (GeoRenderer.render), so it
    // survives batching exactly like the per-part tint does.
    private static final Color WRECK_COLOUR = new Color(0xFF000000);

    @Override
    public Color getRenderColor(VehicleWheelEntity animatable, float partialTick, int packedLight) {
        return animatable.isWrecked() ? WRECK_COLOUR : Color.WHITE;
    }

    @Override
    protected void applyRotations(VehicleWheelEntity animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick, float nativeScale) {
        // GeckoLib's default derives the render yaw from the entity's body rotation (yBodyRot),
        // which is 0 for a plain Entity - so the model would never turn. Rotate by the vehicle's
        // actual yaw instead so the model follows the steering. The visual terrain tilt (pitch/roll,
        // see docs/m12-animation.md) is applied after yaw; sign of pitch verified in-game (front
        // higher = nose up = positive X rotation).
        // Vertical suspension bounce (visual only), BEFORE yaw/pitch/roll so +Y is world up and the
        // whole model + attached layers move together. Collision boxes stay at the entity's getY().
        poseStack.translate(0.0, animatable.suspensionOffsetYAt(partialTick), 0.0);
        if (!animatable.hasPose(Pose.SLEEPING)) {
            float yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
            float pitch = animatable.getPitch(partialTick);
            float roll = animatable.getRoll(partialTick);
            poseStack.mulPose(Axis.YP.rotationDegrees(180f - yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        }
    }
}
