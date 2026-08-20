package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.M12Vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;

import software.bernie.geckolib.renderer.GeoEntityRenderer;

// GeckoLib entity renderer for the M12 warthog vehicle.
public class M12Renderer extends GeoEntityRenderer<M12Vehicle> {
    public M12Renderer(EntityRendererProvider.Context context) {
        super(context, new M12Model());
    }

    @Override
    protected void applyRotations(M12Vehicle animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick, float nativeScale) {
        // GeckoLib's default derives the render yaw from the entity's body rotation (yBodyRot),
        // which is 0 for a plain Entity - so the model would never turn. Rotate by the vehicle's
        // actual yaw instead so the model follows the steering.
        if (!animatable.hasPose(Pose.SLEEPING)) {
            float yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        }
    }
}
