package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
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
        float partialTick = animationState.getPartialTick();
        // CHASSIS bones that aim with a weapon station (a slot's `animation info` said `roll yaw`). The
        // m808's "extra seats" seat rack has no model of its own, yet the mini-turret ring it bolts onto
        // (`turret2` / `turret2_base` in the BASE model) must turn with the light weapon's station.
        // Resolved in PackManager (ResolvedVehicle.stationBones) so the renderer never guesses.
        this.applyStationBones(animatable, partialTick);
        if (!animatable.hasPhysics()) {
            return;
        }
        float spinRad = animatable.getWheelAngle(partialTick);                       // radians
        float steerRad = (float) Math.toRadians(animatable.getSteerAngle(partialTick)); // degrees -> radians
        // 4WS rear angle: opposite sign, tan(rear) = 0.30 * tan(front) on a chassis with both axles
        // steering (m12). Front-only / legacy chassis keep the old same-magnitude opposite visual.
        float rearSteerRad = animatable.rearSteerRadFromFrontRad(steerRad);
        // A tracked chassis has a differential: the two sides roll at different speeds, so each side's
        // "left wheel"/"right wheel" bone group gets its own angle. A wheeled chassis keeps one angle.
        boolean track = animatable.isTrackPhysics();
        float spinLeft = track ? animatable.getTrackWheelAngle(true, animationState.getPartialTick()) : spinRad;
        float spinRight = track ? animatable.getTrackWheelAngle(false, animationState.getPartialTick()) : spinRad;
        Map<String, List<String>> wheelBones = animatable.getWheelBones();
        Map<String, Float> wheelLifts = animatable.getWheelTerrainLift();
        if (wheelBones != null) {
            // Signs: spin and steer were observed reversed in-game, so spin is negated; the front
            // steer sign matches the in-game-verified direction, rear steering goes the opposite way
            // at the reduced four-wheel-steer angle (rearSteerRad, same sign as steerRad).
            // The fourth argument is the per-slot vertical terrain-adaptation lift in model units.
            this.setWheelRotations(wheelBones.get("left front steering wheel"), -spinLeft, -steerRad,
                    wheelLifts.getOrDefault("left front steering wheel", 0.0f));
            this.setWheelRotations(wheelBones.get("right front steering wheel"), -spinRight, -steerRad,
                    wheelLifts.getOrDefault("right front steering wheel", 0.0f));
            this.setWheelRotations(wheelBones.get("left rear steering wheel"), -spinLeft, rearSteerRad,
                    wheelLifts.getOrDefault("left rear steering wheel", 0.0f));
            this.setWheelRotations(wheelBones.get("right rear steering wheel"), -spinRight, rearSteerRad,
                    wheelLifts.getOrDefault("right rear steering wheel", 0.0f));
            this.setWheelRotations(wheelBones.get("left wheel"), -spinLeft, 0.0f,
                    wheelLifts.getOrDefault("left wheel", 0.0f));
            this.setWheelRotations(wheelBones.get("right wheel"), -spinRight, 0.0f,
                    wheelLifts.getOrDefault("right wheel", 0.0f));
        } else {
            // Fallback (no wheel binding on the chassis): the four m12 wheel bones, front pair steers.
            this.setWheelRotation("wheelR0Turn", -spinRad, -steerRad, 0.0f);
            this.setWheelRotation("wheelL0Turn", -spinRad, -steerRad, 0.0f);
            this.setWheelRotation("wheelR1", -spinRad, rearSteerRad, 0.0f);
            this.setWheelRotation("wheelL1", -spinRad, rearSteerRad, 0.0f);
        }
    }

    // Turn every BASE-model bone a station claims with `roll yaw` (ResolvedVehicle.stationBones). These
    // are chassis bones, not part bones: the m808's `turret2` ring carries its own cubes and its child
    // `turret2_base` carries the mini-turret shell, so neither belongs to any attachment model - only the
    // pack data can say they should aim.
    //
    // Baked models are GLOBAL (one per geo file, shared by every instance), so a bone this pass rotated
    // must be reset on the frames where nothing claims it - otherwise a vehicle whose "extra seats" slot is
    // empty inherits the angle left behind by one that has it filled. `EVER_AIMED` remembers every bone name
    // this renderer has ever driven, and those get their baked rotation back when not claimed this frame.
    private static final Set<String> EVER_AIMED = new HashSet<>();

    private void applyStationBones(VehicleWheelEntity animatable, float partialTick) {
        ResolvedVehicle v = animatable.getResolvedVehicle();
        Map<String, Integer> stationBones = v == null ? Map.of() : v.stationBones();
        for (String name : EVER_AIMED) {
            if (stationBones.containsKey(name)) {
                continue;
            }
            this.getBone(name).ifPresent(bone -> this.resetBoneRotation(bone));
        }
        for (Map.Entry<String, Integer> e : stationBones.entrySet()) {
            this.getBone(e.getKey()).ifPresent(bone -> {
                BoneSnapshot rest = bone.getInitialSnapshot();
                float restYaw = rest != null ? rest.getRotY() : 0.0f;
                float yaw = animatable.getTurretYaw(e.getValue(), partialTick);
                // Same sign convention as TurretPartAnimation.applyAim (YAW_SIGN = -1): the model is drawn
                // with a 180-degree yaw relative to the seat/aim frame.
                bone.setRotY(restYaw - (float) Math.toRadians(yaw));
                EVER_AIMED.add(e.getKey());
            });
        }
    }

    private void resetBoneRotation(GeoBone bone) {
        BoneSnapshot rest = bone.getInitialSnapshot();
        bone.setRotX(rest != null ? rest.getRotX() : 0.0f);
        bone.setRotY(rest != null ? rest.getRotY() : 0.0f);
        bone.setRotZ(rest != null ? rest.getRotZ() : 0.0f);
    }

    // Apply one spin/steer pair + terrain lift to every bone bound in a wheel slot. A tyre binds exactly
    // one bone; a TRACK binds its whole road-wheel set per side (the m808 names 11 bones per track).
    private void setWheelRotations(List<String> boneNames, float spinRad, float steerRad, float liftUnits) {
        if (boneNames == null) {
            return;
        }
        for (String boneName : boneNames) {
            this.setWheelRotation(boneName, spinRad, steerRad, liftUnits);
        }
    }

    // Rotate one wheel bone: spin around X (axle) + steering around Y, then offset it vertically for
    // terrain adaptation. Radians/model units (GeckoLib convention); `liftUnits` is model units, already
    // converted from the pack's blocks by VehicleWheelEntity.
    private void setWheelRotation(String boneName, float spinRad, float steerRad, float liftUnits) {
        if (boneName == null || boneName.isEmpty()) {
            return;
        }
        this.getBone(boneName).ifPresent(bone -> {
            bone.setRotX(spinRad);
            bone.setRotY(steerRad);
            BoneSnapshot rest = bone.getInitialSnapshot();
            float restY = rest != null ? rest.getOffsetY() : bone.getPosY();
            bone.setPosY(restY + liftUnits);
        });
    }

    // Hide the base model's bones that are not listed in the chassis's "default appearance"
    // (docs/m12datasample.md): those bones are hidden until an equipped part binds to them (wheels
    // appear once a wheel part is picked, the bumpers once a bumper part is picked, ...). Chassis
    // without a "default appearance" field keep the old behaviour (all bones show).
    //
    // The exceptions are the two per-slot base-bone lists ("appearance cover" and "appearance hide"):
    // a slot that is OCCUPIED shows its cover bones and hides its hide bones. `hide` wins over `cover`
    // and over `default appearance` alike, which is what makes it useful for a bone the chassis shows by
    // default - the m274's windshield `glass` is part of its normal look and is dropped once the mini
    // turret takes that spot.
    private void applyDefaultAppearance(VehicleWheelEntity animatable) {
        try {
            ResolvedVehicle v = animatable.getResolvedVehicle();
            List<String> defaultAppearance = v == null ? null : v.base().defaultAppearance();
            List<String> hiddenBones = v == null ? List.of() : v.hiddenBones();
            if (defaultAppearance == null && hiddenBones.isEmpty()) {
                return;
            }
            Set<String> boundBones = new HashSet<>();
            for (AttachmentBinding b : v.bindings().values()) {
                if (b.bones() != null) {
                    boundBones.addAll(b.bones());
                }
                boundBones.addAll(b.appearanceCover());
            }
            ResourceLocation modelLoc = animatable.getModelLocation();
            // Read the baked model from the cache directly - GeoModel.getBakedModel would call
            // setActiveModel on the animation processor, which mid-render resets the bone state and
            // makes the vehicle fail to render.
            BakedGeoModel baked = GeckoLibCache.getBakedModels().get(modelLoc);
            if (baked == null) {
                return;
            }
            // Walk the whole bone tree top-down (the bones are nested via `parent`, with a single `root` on
            // top); see applyAppearanceToBone for how explicit names and visible ancestors combine.
            for (GeoBone bone : baked.topLevelBones()) {
                applyAppearanceToBone(bone, defaultAppearance, boundBones, hiddenBones, false);
            }
        } catch (Exception e) {
            // Never let the appearance pass break rendering - fall back to showing all bones.
            HaloOmniMotive.LOGGER.warn("applyDefaultAppearance failed: {}", e.toString());
        }
    }

    // Walk the bone tree TOP-DOWN and decide, per bone, whether it is drawn.
    //
    // A bone is visible when it is explicitly named (chassis `default appearance`, a part's binding bone
    // or `appearance cover`) OR when it is a descendant of a visible bone. That second half is what lets a
    // named mount bone (`wheel`, `turret`, `base`) show the unnamed geometry bones below it.
    //
    // The previous implementation resolved children FIRST and treated "has cubes" as a reason to show a
    // bone. On m274 this made every cube-bearing bone permanently visible: the tire bones under `wheel`
    // and the `turret` / `lancher_base` geometry could never be hidden when their slot was empty, because
    // their cubes overrode the "not named" verdict. Traversal is now top-down, so only explicitly named
    // roots (or subtrees of named roots) render.
    //
    // GeckoLib's `setHidden` also sets `childrenHidden`, so the two flags are written explicitly:
    //   - `hide` (`appearance hide`) closes the whole subtree;
    //   - otherwise children stay traversable; each child makes its own visibility decision.
    // This keeps the unnamed `root` bone (no cubes, not named) traversable while hiding its own geometry.
    private void applyAppearanceToBone(GeoBone bone, List<String> defaultAppearance, Set<String> boundBones,
                                       List<String> hiddenBones, boolean parentVisible) {
        boolean hide = hiddenBones.contains(bone.getName());
        boolean named = defaultAppearance == null
                || defaultAppearance.contains(bone.getName()) || boundBones.contains(bone.getName());
        boolean visible = !hide && (parentVisible || named);
        bone.setHidden(!visible);
        if (hide) {
            bone.setChildrenHidden(true);
            return; // descendants of an explicit hide are hidden with it
        }
        bone.setChildrenHidden(false);
        for (GeoBone child : bone.getChildBones()) {
            applyAppearanceToBone(child, defaultAppearance, boundBones, hiddenBones, visible);
        }
    }

    // Public entry for the design desk preview (which renders via defaultRender and so doesn't get
    // setCustomAnimations) - apply the chassis's default-appearance bone hiding there too.
    public void applyAppearance(VehicleWheelEntity animatable) {
        applyDefaultAppearance(animatable);
    }
}
