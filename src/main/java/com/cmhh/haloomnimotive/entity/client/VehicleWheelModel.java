package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        applyDefaultAppearance(animatable);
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

    // Hide the base model's bones that are not listed in the chassis's "default appearance"
    // (docs/m12datasample.md): those bones are hidden until an equipped part binds to them (wheels
    // appear once a wheel part is picked, the bumpers once a bumper part is picked, ...). Chassis
    // without a "default appearance" field keep the old behaviour (all bones show).
    private void applyDefaultAppearance(VehicleWheelEntity animatable) {
        try {
            ResolvedVehicle v = animatable.getResolvedVehicle();
            List<String> defaultAppearance = v == null ? null : v.base().defaultAppearance();
            if (defaultAppearance == null) {
                return;
            }
            Set<String> boundBones = new HashSet<>();
            for (AttachmentBinding b : v.bindings().values()) {
                if (b.bones() != null) {
                    boundBones.addAll(b.bones());
                }
                if (b.appearanceCover() != null && !b.appearanceCover().isEmpty()) {
                    boundBones.add(b.appearanceCover());
                }
            }
            ResourceLocation modelLoc = animatable.getModelLocation();
            // Read the baked model from the cache directly - GeoModel.getBakedModel would call
            // setActiveModel on the animation processor, which mid-render resets the bone state and
            // makes the vehicle fail to render.
            BakedGeoModel baked = GeckoLibCache.getBakedModels().get(modelLoc);
            if (baked == null) {
                return;
            }
            // Recurse the whole bone tree (the bones are nested via `parent`, with `root` as the only
            // top-level bone). Each bone decides its own cubes independently; a container bone must not
            // hide its children, or setHidden's childrenHidden side-effect would blank the whole model.
            for (GeoBone bone : baked.topLevelBones()) {
                applyAppearanceToBone(bone, defaultAppearance, boundBones, false);
            }
        } catch (Exception e) {
            // Never let the appearance pass break rendering - fall back to showing all bones.
            HaloOmniMotive.LOGGER.warn("applyDefaultAppearance failed: {}", e.toString());
        }
    }

    // A bone is shown if it is in the default appearance / bound by an equipped part, OR its parent is
    // shown (e.g. the extra_gas mount's children bone/bone11/bone12 are the tank geometry and must show
    // with it). Descendants of a shown bone therefore show too.
    private void applyAppearanceToBone(GeoBone bone, List<String> defaultAppearance, Set<String> boundBones,
                                       boolean parentShown) {
        boolean selfShown = parentShown || defaultAppearance.contains(bone.getName()) || boundBones.contains(bone.getName());
        bone.setHidden(!selfShown);
        bone.setChildrenHidden(false); // children decide on their own (via parentShown recursion)
        for (GeoBone child : bone.getChildBones()) {
            applyAppearanceToBone(child, defaultAppearance, boundBones, selfShown);
        }
    }

    // Public entry for the design desk preview (which renders via defaultRender and so doesn't get
    // setCustomAnimations) - apply the chassis's default-appearance bone hiding there too.
    public void applyAppearance(VehicleWheelEntity animatable) {
        applyDefaultAppearance(animatable);
    }
}
