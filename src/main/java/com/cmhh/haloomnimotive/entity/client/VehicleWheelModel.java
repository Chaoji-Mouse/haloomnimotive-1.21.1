package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

// GeckoLib model definition for the generic vehicle_wheel. The base model / texture / animation come
// from the entity's resolved content-pack chassis (VehicleWheelEntity.getModelLocation & co.);
// without a chassis the placeholder model (geo/vehicle_wheel.json) is used.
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
    // (GeoModel.handleAnimations -> setCustomAnimations). Wheels roll around X (axle); the steering
    // wheels rotate around Y per the resolved wheel 6-slot binding: front steering wheels turn with
    // the input, rear steering wheels the opposite way, plain wheels spin only. Left wheels are
    // mirrored by VehiclePartLayer (the part model is flipped, not the bone). Gated on hasPhysics()
    // and each bone lookup no-ops, so the placeholder is safe.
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
        Map<String, String> wheelBones = animatable.getWheelBones();
        if (wheelBones != null) {
            // Signs: spin and steer were observed reversed in-game, so spin is negated; the front
            // steer sign matches the in-game-verified direction, rear steering goes the opposite way.
            this.setWheelRotation(wheelBones.get("left front steering wheel"), -spinRad, -steerRad);
            this.setWheelRotation(wheelBones.get("right front steering wheel"), -spinRad, -steerRad);
            this.setWheelRotation(wheelBones.get("left rear steering wheel"), -spinRad, steerRad);
            this.setWheelRotation(wheelBones.get("right rear steering wheel"), -spinRad, steerRad);
            this.setWheelRotation(wheelBones.get("left wheel"), -spinRad, 0.0f);
            this.setWheelRotation(wheelBones.get("right wheel"), -spinRad, 0.0f);
        } else {
            // Fallback (no wheel binding on the chassis): the four m12 wheel bones, front pair steers.
            this.setWheelRotation("wheelR0Turn", -spinRad, -steerRad);
            this.setWheelRotation("wheelL0Turn", -spinRad, -steerRad);
            this.setWheelRotation("wheelR1", -spinRad, steerRad);
            this.setWheelRotation("wheelL1", -spinRad, steerRad);
        }
    }

    // Rotate one wheel bone: spin around X (axle) + steering around Y. Radians (GeckoLib convention).
    private void setWheelRotation(String boneName, float spinRad, float steerRad) {
        if (boneName == null || boneName.isEmpty()) {
            return;
        }
        this.getBone(boneName).ifPresent(bone -> {
            bone.setRotX(spinRad);
            bone.setRotY(steerRad);
        });
    }
}
