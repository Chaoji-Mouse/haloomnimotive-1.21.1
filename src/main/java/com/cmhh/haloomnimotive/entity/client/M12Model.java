package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.M12Vehicle;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the M12 warthog vehicle.
public class M12Model extends GeoModel<M12Vehicle> {
    @Override
    public ResourceLocation getModelResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/m12.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/entity/m12.png");
    }

    @Override
    public ResourceLocation getAnimationResource(M12Vehicle animatable) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/m12.animation.json");
    }

    // Procedural wheel animation (see docs/m12-animation.md). Called every render frame by GeckoLib
    // (GeoModel.handleAnimations -> setCustomAnimations). All 4 hub bones roll around X (axle); the
    // two front "Turn" bones additionally steer around Y (both turn the same way = parallel).
    //
    // IMPORTANT: GeoBone.setRotX/Y expects RADIANS (GeckoLib renders via Axis.rotation(), which is
    // radians; the animation loader converts degrees->radians with Math.toRadians). Passing degrees
    // here amplifies every rotation by ~57.3x - the cause of the spin-too-fast and steering-circles
    // bugs.
    @Override
    public void setCustomAnimations(M12Vehicle animatable, long instanceId, AnimationState<M12Vehicle> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        float spinRad = animatable.getWheelAngle(animationState.getPartialTick());                       // radians
        float steerRad = (float) Math.toRadians(animatable.getSteerAngle(animationState.getPartialTick())); // degrees -> radians
        // Signs: spin and steer were observed reversed in-game (wheels rolled backward, front wheels
        // steered the opposite way), so both are negated here. Verify after the change.
        this.setWheelRotation("wheelR0Turn", -spinRad, -steerRad);
        this.setWheelRotation("wheelL0Turn", -spinRad, -steerRad);
        this.setWheelRotation("wheelR1", -spinRad, steerRad);
        this.setWheelRotation("wheelL1", -spinRad, steerRad);
    }

    // Rotate one wheel bone: spin around X (axle) + optional steering around Y (front wheels only).
    // Both values are in RADIANS (GeckoLib's convention for GeoBone rotations).
    private void setWheelRotation(String boneName, float spinRad, float steerRad) {
        this.getBone(boneName).ifPresent(bone -> {
            bone.setRotX(spinRad);
            bone.setRotY(steerRad);
        });
    }
}
