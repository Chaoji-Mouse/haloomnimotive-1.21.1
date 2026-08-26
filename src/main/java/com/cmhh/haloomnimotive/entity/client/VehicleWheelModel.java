package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;

// GeckoLib model definition for the generic vehicle_wheel. The base model / texture / animation come
// from the entity's resolved content-pack base appearance (VehicleWheelEntity.getModelLocation & co.);
// without a base part the placeholder model (geo/vehicle_wheel.json) is used.
public class VehicleWheelModel extends GeoModel<VehicleWheelEntity> {
    @Override
    public ResourceLocation getModelResource(VehicleWheelEntity animatable) {
        ResourceLocation rl = animatable.getModelLocation();
        // getBakedModel throws for a location that isn't baked; degrade to the always-baked placeholder
        // (e.g. a client without a pack the server uses).
        return GeckoLibCache.getBakedModels().containsKey(rl) ? rl : VehicleWheelEntity.PLACEHOLDER_MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(VehicleWheelEntity animatable) {
        return animatable.getTextureLocation();
    }

    @Override
    public ResourceLocation getAnimationResource(VehicleWheelEntity animatable) {
        return animatable.getAnimationLocation();
    }

    // Procedural wheel animation (see docs/m12-animation.md). Called every render frame by GeckoLib
    // (GeoModel.handleAnimations -> setCustomAnimations). All 4 hub bones roll around X (axle); the
    // two front "Turn" bones additionally steer around Y (both turn the same way = parallel).
    // Gated on hasPhysics() and each bone lookup no-ops via ifPresent, so the placeholder (which has
    // no wheel bones) is safe.
    //
    // IMPORTANT: GeoBone.setRotX/Y expects RADIANS (GeckoLib renders via Axis.rotation(), which is
    // radians; the animation loader converts degrees->radians with Math.toRadians). Passing degrees
    // here amplifies every rotation by ~57.3x.
    @Override
    public void setCustomAnimations(VehicleWheelEntity animatable, long instanceId, AnimationState<VehicleWheelEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        if (!animatable.hasPhysics()) {
            return;
        }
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
