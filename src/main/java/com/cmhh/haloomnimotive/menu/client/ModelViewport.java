package com.cmhh.haloomnimotive.menu.client;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

// A static GeckoLib model preview (the workbench model) rendered inside a GUI viewport rectangle.
// Camera / bounds / mouse handling come from GuiViewport; this class only supplies the model source.
public class ModelViewport extends GuiViewport {
    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "geo/design_desk.geo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/block/design_desk.png");
    private static final ResourceLocation ANIMATION =
            ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "animations/design_desk.animation.json");

    // The GeckoLib renderer just needs a GeoAnimatable instance to tick; this dummy is never animated.
    private static final DummyAnim DUMMY = new DummyAnim();

    private final GeoModel<DummyAnim> model = new GeoModel<>() {
        @Override
        public ResourceLocation getModelResource(DummyAnim animatable) {
            return MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(DummyAnim animatable) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(DummyAnim animatable) {
            return ANIMATION;
        }
    };

    private final GeoRenderer<DummyAnim> renderer = new GeoRenderer<>() {
        @Override
        public GeoModel<DummyAnim> getGeoModel() {
            return model;
        }

        @Override
        public DummyAnim getAnimatable() {
            return DUMMY;
        }

        // No render layers / animated textures for the GUI preview - the event hooks are no-ops.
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
        public void updateAnimatedTextureFrame(DummyAnim animatable) {
        }
    };

    @Override
    protected boolean canRender() {
        return GeckoLibCache.getBakedModels().containsKey(MODEL);
    }

    @Override
    protected BakedGeoModel bakedModel() {
        return this.renderer.getGeoModel().getBakedModel(MODEL);
    }

    @Override
    protected void renderModel(PoseStack pose, MultiBufferSource.BufferSource bufferSource, float partialTick) {
        this.renderer.defaultRender(pose, DUMMY, bufferSource, null, null, 0.0f, partialTick, 0xF000F0);
    }

    private static final class DummyAnim implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return this.cache;
        }

        @Override
        public double getTick(Object object) {
            return 0;
        }
    }
}
