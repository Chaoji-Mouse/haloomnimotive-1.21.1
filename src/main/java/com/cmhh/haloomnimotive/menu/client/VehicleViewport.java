package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.VehiclePartLayer;
import com.cmhh.haloomnimotive.entity.client.VehicleWheelModel;
import com.cmhh.haloomnimotive.pack.model.AttachmentDef;
import com.cmhh.haloomnimotive.pack.model.BaseVehicleData;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.Level;

import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Optional;

// Renders a content-pack vehicle (base chassis + equipped attachment parts) inside a GUI viewport
// rectangle, with the same camera controls as ModelViewport (scroll zoom, left-drag pan, right-drag
// orbit). Parts render through VehiclePartLayer (fired per base-model bone), so the preview follows
// the current design. Camera / bounds / mouse handling come from GuiViewport; this class only
// supplies the vehicle model source.
public class VehicleViewport extends GuiViewport {
    private final GeoModel<VehicleWheelEntity> model = new VehicleWheelModel();

    private VehicleWheelEntity dummy;
    private final GeoRenderer<VehicleWheelEntity> renderer = new GeoRenderer<>() {
        private List<GeoRenderLayer<VehicleWheelEntity>> layers;

        @Override
        public GeoModel<VehicleWheelEntity> getGeoModel() {
            return model;
        }

        @Override
        public VehicleWheelEntity getAnimatable() {
            return dummy;
        }

        @Override
        public List<GeoRenderLayer<VehicleWheelEntity>> getRenderLayers() {
            if (this.layers == null) {
                this.layers = List.of(new VehiclePartLayer(this));
            }
            return this.layers;
        }

        @Override
        public void fireCompileRenderLayersEvent() {
        }

        @Override
        public boolean firePreRenderEvent(PoseStack poseStack, BakedGeoModel bakedModel,
                                          MultiBufferSource bufferSource, float partialTick, int packedLight) {
            return true;
        }

        @Override
        public void firePostRenderEvent(PoseStack poseStack, BakedGeoModel bakedModel,
                                        MultiBufferSource bufferSource, float partialTick, int packedLight) {
        }

        @Override
        public void updateAnimatedTextureFrame(VehicleWheelEntity animatable) {
        }
    };

    // Set which vehicle the preview shows (chassis id + equipped parts). Reuses the client dummy if
    // already built; the base model stays the same so the bbox is re-fitted.
    public void setVehicle(String chassisId, Map<String, String> parts) {
        if (this.dummy == null) {
            Level level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            this.dummy = new VehicleWheelEntity(HaloOmniMotive.VEHICLE_WHEEL.get(), level);
        }
        this.dummy.setVehicleId(chassisId);
        this.dummy.setParts(parts);
        resetCamera(); // re-fit camera for a new chassis
    }

    // Update only the equipped parts (the preview follows the design); keeps the camera as-is.
    public void updateParts(Map<String, String> parts) {
        if (this.dummy != null) {
            this.dummy.setParts(parts);
        }
    }

    // Move the camera so it centers on (and pivots around) the bones of the given attachment tag -
    // e.g. the wheel bones when editing the "medium wheel" slot. Falls back to the bbox center when
    // the tag has no bindable bones.
    public void focusTag(BaseVehicleData base, String tag) {
        if (this.dummy == null || base == null) {
            return;
        }
        AttachmentDef def = base.attachments().get(tag);
        if (def == null || !GeckoLibCache.getBakedModels().containsKey(this.dummy.getModelLocation())) {
            return; // no bones to orbit to (or resources not baked yet) - keep the current view
        }
        BakedGeoModel baked = this.renderer.getGeoModel().getBakedModel(this.dummy.getModelLocation());
        // Single orbit target: the chassis's own bone, or the first wheel bone that appears in the
        // chassis data file for wheel tags (wheelBones order follows the JSON file order).
        String targetName = null;
        if (def.bone() != null) {
            targetName = def.bone();
        } else if (def.wheelBones() != null) {
            for (List<String> slot : def.wheelBones().values()) {
                for (String b : slot) {
                    if (b != null && !b.isEmpty()) {
                        targetName = b;
                        break;
                    }
                }
                if (targetName != null) {
                    break;
                }
            }
        }
        if (targetName == null) {
            orbitToDefault(); // no bindable bone - rotate back to the default view
            return;
        }
        Optional<GeoBone> bone = baked.getBone(targetName);
        if (bone.isEmpty()) {
            // The catalog names a bone the model does not have (a typo in the pack data, most likely):
            // say so rather than silently leaving the camera where it was.
            HaloOmniMotive.LOGGER.warn("Vehicle preview: tag '{}' binds bone '{}' which is not in {}",
                    tag, targetName, this.dummy.getModelLocation());
            orbitToDefault();
            return;
        }
        Vector3f c = boneCentroid(bone.get());
        if (c != null) {
            orbitToBone(c);
        }
    }

    // AABB center of a bone's geometry (its cubes + child cubes), in the same baked block space as
    // the bbox - unlike GeoBone.getModelPosition this stays consistent with the rendered model.
    //
    // An EMPTY bone (no cubes anywhere in its subtree) falls back to its own pivot: those are the
    // chassis's bare MOUNTS, whose geometry ships in the PART's model instead - the turret and every
    // wheel bone are exactly this. Returning null there used to make focusTag do nothing at all, so
    // switching to the turret (or a wheel) slot left the camera where it was; the bumpers worked only
    // because they happen to carry geometry in the base model. The pivot is in the model's own units,
    // i.e. the same space as the baked cube vertices once divided by 16 (the same UNIT_SCALE
    // SeatCameraAnchor uses for bone pivots).
    private static Vector3f boneCentroid(GeoBone bone) {
        float[] acc = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        collectBoneCubes(bone, acc);
        if (acc[0] > acc[3]) {
            return new Vector3f(bone.getPivotX() / 16.0f, bone.getPivotY() / 16.0f, bone.getPivotZ() / 16.0f);
        }
        return new Vector3f((acc[0] + acc[3]) / 2.0f, (acc[1] + acc[4]) / 2.0f, (acc[2] + acc[5]) / 2.0f);
    }

    private static void collectBoneCubes(GeoBone bone, float[] acc) {
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) {
                    continue;
                }
                for (GeoVertex vertex : quad.vertices()) {
                    Vector3f pos = vertex.position();
                    acc[0] = Math.min(acc[0], pos.x());
                    acc[1] = Math.min(acc[1], pos.y());
                    acc[2] = Math.min(acc[2], pos.z());
                    acc[3] = Math.max(acc[3], pos.x());
                    acc[4] = Math.max(acc[4], pos.y());
                    acc[5] = Math.max(acc[5], pos.z());
                }
            }
        }
        for (GeoBone child : bone.getChildBones()) {
            collectBoneCubes(child, acc);
        }
    }

    @Override
    protected boolean canRender() {
        if (this.dummy == null) {
            return false;
        }
        return GeckoLibCache.getBakedModels().containsKey(this.dummy.getModelLocation());
    }

    @Override
    protected BakedGeoModel bakedModel() {
        return this.renderer.getGeoModel().getBakedModel(this.dummy.getModelLocation());
    }

    @Override
    protected void beforeRender(PoseStack pose, BakedGeoModel baked, MultiBufferSource.BufferSource bufferSource, float partialTick) {
        // defaultRender doesn't run setCustomAnimations, so apply the chassis's default-appearance
        // bone hiding manually (in-game vehicles get it via the model's setCustomAnimations).
        ((VehicleWheelModel) this.model).applyAppearance(this.dummy);
    }

    @Override
    protected void renderModel(PoseStack pose, MultiBufferSource.BufferSource bufferSource, float partialTick) {
        // A non-null RenderType makes GeckoLib allocate a buffer, so VehiclePartLayer's renderForBone
        // runs with a non-null buffer and the equipped parts are drawn on their base bones.
        RenderType rt = this.renderer.getRenderType(this.dummy, this.dummy.getTextureLocation(), bufferSource, partialTick);
        if (rt != null) {
            this.renderer.defaultRender(pose, this.dummy, bufferSource, rt, null, 0.0f, partialTick, 0xF000F0);
        }
    }
}
