package com.cmhh.haloomnimotive.entity.client;

import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.pack.model.AnimationInfo;
import com.cmhh.haloomnimotive.pack.model.AttachmentBinding;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Renders the vehicle's EQUIPPED attachment appearances (wheel, turret, weapon, ...) at their catalog
// binding bones. Parts live in separate geo files so the modification system can swap them without
// touching the base body model.
//
// The attachment tree is now chassis -> mount -> weapon:
//   - a top-level part renders on a BASE-MODEL bone (the catalog's `bone`);
//   - a CHILD part (AttachmentBinding.parentKey != null) renders on a bone in its PARENT PART's model
//     (a turret's "barrel"), inheriting the parent's yaw and then adding the barrel pitch.
// The mount part is what gets the aim animation; the weapon child is nested under it and never aims
// on its own (otherwise yaw/pitch would be applied twice).
public class VehiclePartLayer extends GeoRenderLayer<VehicleWheelEntity> {
    private final Map<PartAppearance, GeoModel<VehicleWheelEntity>> modelCache = new HashMap<>();

    // base bone name -> parts rendered on that bone, and parent part key -> nested parts. Rebuilt once
    // per render pass in preRender.
    private Map<String, List<PartBinding>> boneParts = Map.of();
    private Map<String, List<PartBinding>> childParts = Map.of();

    // A part queued for drawing on a bone. `animation` is the resolved `animation info` of that binding
    // (slot -> mount -> weapon -> cover merge), carried here so the per-bone render path does not have to
    // re-resolve it every frame. `visible` is the slot's `visibility` flag: an INVISIBLE part is still
    // registered, because its child weapons must keep rendering (the m808's seat rack and the m274's mini
    // turret have no visible model of their own, yet the gun bolted to them does).
    private record PartBinding(String key, PartAppearance part, boolean mirror, AnimationInfo animation,
                               boolean visible) {
    }

    public VehiclePartLayer(GeoRenderer<VehicleWheelEntity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, VehicleWheelEntity animatable, BakedGeoModel bakedModel,
                          RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                          float partialTick, int packedLight, int packedOverlay) {
        Map<String, List<PartBinding>> baseMap = new HashMap<>();
        Map<String, List<PartBinding>> children = new HashMap<>();
        for (Map.Entry<String, PartAppearance> e : animatable.getEquippedParts().entrySet()) {
            AttachmentBinding binding = animatable.getBindings().get(e.getKey());
            if (binding == null) {
                continue;
            }
            AnimationInfo animation = binding.animationInfo() == null
                    ? AnimationInfo.EMPTY : binding.animationInfo();
            if (binding.parentKey() != null) {
                List<PartBinding> list = children.computeIfAbsent(binding.parentKey(), k -> new ArrayList<>());
                list.add(new PartBinding(e.getKey(), e.getValue(), false, animation, binding.visibility()));
                continue;
            }
            // An INVISIBLE part still registers on its bone: its own model is skipped in renderPart, but
            // its child weapons must keep drawing (the m808 seat rack / m274 mini turret have no visible
            // model, and the gun bolted to them would otherwise never be rendered at all).
            for (String bone : binding.bones()) {
                addBonePart(baseMap, e.getKey(), bone, e.getValue(), false, animation, binding.visibility());
            }
            for (String bone : binding.mirrorBones()) {
                addBonePart(baseMap, e.getKey(), bone, e.getValue(), true, animation, binding.visibility());
            }
        }
        this.boneParts = baseMap;
        this.childParts = children;
    }

    private static void addBonePart(Map<String, List<PartBinding>> map, String key, String bone,
                                    PartAppearance part, boolean mirror, AnimationInfo animation, boolean visible) {
        List<PartBinding> parts = map.computeIfAbsent(bone, k -> new ArrayList<>());
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).part().equals(part)) {
                if (mirror) {
                    // a mirrored binding wins over the plain one
                    parts.set(i, new PartBinding(key, part, true, animation, visible));
                }
                return;
            }
        }
        parts.add(new PartBinding(key, part, mirror, animation, visible));
    }

    @Override
    public void renderForBone(PoseStack poseStack, VehicleWheelEntity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (buffer == null) {
            return;
        }
        for (PartBinding binding : this.boneParts.getOrDefault(bone.getName(), List.of())) {
            this.renderPart(poseStack, animatable, bone, binding, bufferSource, partialTick, packedLight, packedOverlay);
        }
    }

    private void renderPart(PoseStack poseStack, VehicleWheelEntity animatable, GeoBone bone, PartBinding binding,
                            MultiBufferSource bufferSource, float partialTick, int packedLight, int packedOverlay) {
        PartAppearance part = binding.part();
        // A mount (a part with a resolved weapon station) owns the aim animation: yaw on its top-level
        // bone, pitch on its "barrel" child. A child weapon is rendered below with the same transform
        // and must NOT aim again. Turrets are never mirrored (mirror only applies to wheels/parts).
        WeaponMount mount = animatable.getWeaponMountForKey(binding.key());
        boolean isMount = mount != null;
        int station = isMount ? mount.slotIndex() : -1;
        // Children of this part, if any. They are drawn even when THIS part's model is absent or hidden:
        // the m808's seat rack / m274's mini turret are appearance-cover-only mounts whose gun still has
        // to render, and it is bolted to a bone in the CHASSIS model, which is the pose we start from.
        List<PartBinding> children = this.childParts.getOrDefault(binding.key(), List.of());
        // Is the bone this part hangs on itself driven by the station yaw (VehicleWheelModel's
        // applyStationBones)? If so the pose stack we are handed ALREADY carries that yaw, and a mount /
        // child must not apply it a second time.
        ResolvedVehicle resolved = animatable.getResolvedVehicle();
        boolean mountYawed = resolved != null && resolved.stationBones().containsKey(bone.getName());

        boolean drawModel = binding.visible() && part.model() != null
                && GeckoLibCache.getBakedModels().containsKey(part.model());
        BakedGeoModel baked = null;
        GeoBone partRoot = null;
        if (drawModel) {
            GeoModel<VehicleWheelEntity> partModel = this.modelCache.computeIfAbsent(part, PartGeoModel::new);
            baked = partModel.getBakedModel(part.model());
            if (!baked.topLevelBones().isEmpty()) {
                partRoot = baked.topLevelBones().get(0);
            } else {
                drawModel = false;
            }
        }
        if (!drawModel && children.isEmpty()) {
            return;
        }

        // The pose stack is already at the base bone's pivot (axle/mount) with any procedural rotation
        // applied. Align the part's OWN top-level-bone pivot onto the base bone's pivot: a pose-local
        // point q lands at model point P + R(q-P) (P = base bone's baked pivot, R = spin/steer), so
        // to land the part pivot on P its pose-local position (T + partPivot) must equal P, giving
        // T = P - partPivot. (Derivation carried over from the original M12WheelLayer.)
        //
        // WHICH aim axes a mount gets is its `animation info` block (its `roll yaw` / `roll pitch` keys;
        // see AnimationInfo). A part that authors no block keeps both, the old behaviour. A part that
        // only grants yaw (a fixed-elevation mount) no longer gets a barrel pitch.
        AnimationInfo info = binding.animation() == null ? AnimationInfo.EMPTY : binding.animation();
        if (drawModel && isMount) {
            // Per-STATION aim: a vehicle has one synced aim (the driven station). A mount that is not
            // being driven keeps its own angle (VehicleWheelEntity.getTurretYaw(int, ...)), so the
            // m808's mini-turret light weapon does not swing with the main gun.
            float yaw = animatable.getTurretYaw(station, partialTick);
            float pitch = animatable.getBarrelPitch(station, partialTick);
            // Reload / shot clocks: these clock the `reload` clip and make a one-shot `fire` clip restart
            // per shot instead of looping under the trigger. Both come from the existing synced ammo tag.
            boolean reloading = animatable.isReloading(station);
            double reloadProgress = animatable.reloadProgress(station);
            double shotClock = animatable.shotClock(station);
            TurretPartAnimation anim = part.animation() == null ? null : TurretPartAnimation.of(part.animation());
            // The base bone may already carry the yaw (a slot-declared chassis ring like the m808's
            // `turret2`). Applying it here too would swing the mount twice as far.
            float localYaw = mountYawed ? 0.0f : yaw;
            if (anim != null) {
                anim.apply(animatable, partRoot, partialTick, info, animatable.isTurretFiring(station), reloading,
                        shotClock, reloadProgress, localYaw, pitch);
            } else {
                // No animation file: still honour the axis grants, so `roll pitch: false` locks a model
                // that has no clip just like one that does.
                TurretPartAnimation.applyAim(partRoot, info.followYaw() ? localYaw : 0.0f,
                        info.followPitch() ? pitch : 0.0f);
            }
        } else if (drawModel) {
            // A non-mount part can still ship an idle clip (a fan, a radar dish): play it. `animation info`
            // decides the clip name; the aim axes are irrelevant here (nothing drives them).
            if (part.animation() != null) {
                TurretPartAnimation anim = TurretPartAnimation.of(part.animation());
                if (anim != null) {
                    anim.apply(animatable, partRoot, partialTick, info, false, false, 0.0, 0.0, 0.0f, 0.0f);
                }
            }
            // Mirror: rotate the PART model's own root bone 180° about its pivot (left wheels: hub faces
            // inboard, tread outboard). The baked model is shared/global, so the rotation is reset on
            // every matching render. Applied AFTER the clip, because the clip may have written rotY too.
            partRoot.setRotY(binding.mirror() ? (float) Math.PI : 0.0f);
        }

        poseStack.pushPose();
        if (drawModel) {
            poseStack.translate((bone.getPivotX() - partRoot.getPivotX()) / 16f,
                    (bone.getPivotY() - partRoot.getPivotY()) / 16f,
                    (bone.getPivotZ() - partRoot.getPivotZ()) / 16f);

            // Black-out state for this draw: the whole part once every one of its units is gone (see
            // VehicleWheelEntity.isPartDamaged), OR just this bone's own unit when only that tire/tread
            // segment was shot out. The bone's pivot is converted to vehicle-local blocks the same way the
            // resolver converts model pivots (x/16, y/16, -z/16 - see PackManager.modelUnitsToLocal),
            // because that is the frame the armour boxes live in.
            Vec3 boneLocal = new Vec3(bone.getPivotX() / 16.0, bone.getPivotY() / 16.0, -bone.getPivotZ() / 16.0);
            boolean damaged = animatable.isWrecked() || animatable.isPartDamaged(binding.key())
                    || animatable.isUnitAtDown(binding.key(), boneLocal);
            this.renderBaked(poseStack, animatable, part, baked, partRoot, bufferSource, partialTick, packedLight,
                    packedOverlay, damaged);
        }

        // Nested attachments (a turret's weapon on its barrel bone) are drawn in the mount's pose,
        // after the mount itself, so they inherit its yaw/pitch exactly as the model hierarchy does.
        if (isMount && !children.isEmpty()) {
            for (PartBinding child : children) {
                this.renderChild(poseStack, animatable, partRoot, child, station, mountYawed, bufferSource,
                        partialTick, packedLight, packedOverlay);
            }
        }

        poseStack.popPose();
    }

    // A child part is authored around a bone in its PARENT's model (the turret's "barrel"). Rebuild that
    // bone's transform on the pose stack: yaw about the parent root, translate to the barrel pivot,
    // pitch about it, then place the child model's own root pivot there. This mirrors exactly what
    // TurretPartAnimation.applyAim did to the parent's GeoBones (same signs), so the gun sits on the
    // turret and follows the same aim the rounds use.
    private void renderChild(PoseStack poseStack, VehicleWheelEntity animatable, @Nullable GeoBone parentRoot,
                             PartBinding child, int station, boolean mountYawed, MultiBufferSource bufferSource,
                             float partialTick, int packedLight, int packedOverlay) {
        PartAppearance part = child.part();
        if (part.model() == null || !GeckoLibCache.getBakedModels().containsKey(part.model())) {
            return;
        }
        AttachmentBinding binding = animatable.getBindings().get(child.key());
        String boneName = binding == null || binding.bones().isEmpty() ? null : binding.bones().get(0);
        // `parentRoot` is null for a mount with no visible model: the pose stack is already at the
        // mount's binding bone (a chassis bone), so only the child's `chassisBoneOffset` can place it.
        GeoBone parentBone = parentRoot == null || boneName == null ? null : findBone(parentRoot, boneName);
        // The slot may bind a CHASSIS bone instead of one in the parent part's model (a
        // `cover.attachments` slot such as the m808's `turret2_weapon`). Then the bone's pivot is known
        // only as a vehicle-local offset from the parent's mount point, which the resolve pass attached
        // to the binding (AttachmentBinding.chassisBoneOffset).
        Vec3 chassisOffset = parentBone == null && binding != null ? binding.chassisBoneOffset() : null;
        GeoModel<VehicleWheelEntity> partModel = this.modelCache.computeIfAbsent(part, PartGeoModel::new);
        BakedGeoModel baked = partModel.getBakedModel(part.model());
        if (baked.topLevelBones().isEmpty()) {
            return;
        }
        GeoBone childRoot = baked.topLevelBones().get(0);
        // A weapon model carries the gun's idle/fire/reload clip (recoil, muzzle flash). Drive it here; the
        // aim itself is already on the pose stack, so pass 0/0 so the clip's final aim pass cannot add a
        // second rotation. WHICH clips those are is this child's own `animation info` (a coaxial gun can
        // name a different fire clip than its host turret).
        AnimationInfo info = binding == null || binding.animationInfo() == null
                ? AnimationInfo.EMPTY : binding.animationInfo();
        if (part.animation() != null) {
            TurretPartAnimation anim = TurretPartAnimation.of(part.animation());
            if (anim != null) {
                anim.apply(animatable, childRoot, partialTick, info, animatable.isTurretFiring(station),
                        animatable.isReloading(station), animatable.shotClock(station),
                        animatable.reloadProgress(station), 0.0f, 0.0f);
            }
        }

        // The aim inherited from the station. `roll yaw` / `roll pitch` on THIS child can lock an axis
        // (a strap-on launcher that only traverses with the turret but never elevates); absent = inherited,
        // which is what every weapon did before the field existed. `mountYawed` means the pose stack is
        // already inside the yawed chassis bone, so the yaw must not be applied twice.
        float yawRad = info.followYaw() && !mountYawed
                ? (float) Math.toRadians(-animatable.getTurretYaw(station, partialTick)) : 0.0f;
        float pitchRad = info.followPitch()
                ? (float) Math.toRadians(-animatable.getBarrelPitch(station, partialTick)) : 0.0f;
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(yawRad));
        if (parentBone != null) {
            poseStack.translate((parentBone.getPivotX() - parentRoot.getPivotX()) / 16f,
                    (parentBone.getPivotY() - parentRoot.getPivotY()) / 16f,
                    (parentBone.getPivotZ() - parentRoot.getPivotZ()) / 16f);
            poseStack.mulPose(Axis.XP.rotation(pitchRad));
        } else if (chassisOffset != null) {
            // Vehicle-local -> the baked model frame the pose stack lives in: GeckoLib bakes every pivot
            // with x negated and the part layer already consumed the 180-degree yaw, so x and z flip
            // sign and y does not (the same rule VehiclePartLayer's pivot translation follows).
            poseStack.translate(-chassisOffset.x, chassisOffset.y, -chassisOffset.z);
            poseStack.mulPose(Axis.XP.rotation(pitchRad));
        }
        poseStack.translate(-childRoot.getPivotX() / 16f, -childRoot.getPivotY() / 16f,
                -childRoot.getPivotZ() / 16f);
        this.renderBaked(poseStack, animatable, part, baked, childRoot, bufferSource, partialTick,
                packedLight, packedOverlay, animatable.isPartDamaged(child.key()));
        poseStack.popPose();
    }

    private void renderBaked(PoseStack poseStack, VehicleWheelEntity animatable, PartAppearance part,
                             BakedGeoModel baked, GeoBone root, MultiBufferSource bufferSource, float partialTick,
                             int packedLight, int packedOverlay, boolean damaged) {
        RenderType partRenderType = getRenderer().getRenderType(animatable, part.texture(), bufferSource, partialTick);
        if (partRenderType == null) {
            return;
        }
        // Render the part's top-level bones directly with renderRecursively instead of reRender:
        // reRender runs the full entity pipeline again (re-applying the vehicle's yaw/pitch/roll)
        // and skips drawing entirely when handed a null buffer.
        VertexConsumer partBuffer = bufferSource.getBuffer(partRenderType);
        // A KNOCKED-OUT part (armour model: HP hit zero once) is burnt out and renders PURE BLACK.
        //
        // The tint goes in as the VERTEX COLOUR, not via RenderSystem.setShaderColor: entity geometry is
        // queued into a shared RenderType buffer and flushed later, so a shader colour set here would
        // already be restored to white by the time the batch is drawn (that is why the earlier 50% tint did
        // nothing). GeckoLib multiplies this colour into every vertex (GeoRenderer.createVerticesOfQuad),
        // so 0xFF000000 survives batching and comes out black for the whole model.
        int colour = damaged ? 0xFF000000 : 0xFFFFFFFF;
        for (GeoBone group : baked.topLevelBones()) {
            getRenderer().renderRecursively(poseStack, animatable, group, partRenderType, bufferSource,
                    partBuffer, true, partialTick, packedLight, packedOverlay, colour);
        }
    }

    private static GeoBone findBone(GeoBone root, String name) {
        if (root.getName().equals(name)) {
            return root;
        }
        for (GeoBone child : root.getChildBones()) {
            GeoBone found = findBone(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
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
