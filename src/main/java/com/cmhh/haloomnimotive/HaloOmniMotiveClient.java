package com.cmhh.haloomnimotive;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.OptionalDouble;

import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import com.cmhh.haloomnimotive.block.entity.client.DesignDeskRenderer;
import com.cmhh.haloomnimotive.block.entity.client.LatheRenderer;
import com.cmhh.haloomnimotive.block.entity.client.GasStationRenderer;
import com.cmhh.haloomnimotive.block.entity.client.StudioCmdRenderer;
import com.cmhh.haloomnimotive.block.entity.client.StudioMarkBloomRenderer;
import com.cmhh.haloomnimotive.block.entity.client.StudioMarkRenderer;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;
import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;
import com.cmhh.haloomnimotive.client.sound.EngineSoundManager;
import com.cmhh.haloomnimotive.client.sound.PackSoundInstance;
import com.cmhh.haloomnimotive.client.sound.VehicleSoundManager;
import com.cmhh.haloomnimotive.entity.OrientedBox;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.BulletGlowLayer;
import com.cmhh.haloomnimotive.entity.client.GunnerCrosshair;
import com.cmhh.haloomnimotive.entity.client.LargeCaliberBulletRenderer;
import com.cmhh.haloomnimotive.entity.client.SeatCameraAnchor;
import com.cmhh.haloomnimotive.entity.client.VehicleLightBloomRenderer;
import com.cmhh.haloomnimotive.entity.client.RiderAnimations;
import com.cmhh.haloomnimotive.entity.client.SeatMarkers;
import com.cmhh.haloomnimotive.entity.client.RiderTilt;
import com.cmhh.haloomnimotive.entity.client.VehicleVision;
import com.cmhh.haloomnimotive.entity.client.VehicleWheelRenderer;
import com.cmhh.haloomnimotive.menu.client.DesignDeskScreen;
import com.cmhh.haloomnimotive.menu.client.LatheScreen;
import com.cmhh.haloomnimotive.menu.client.StudioCmdScreen;
import com.cmhh.haloomnimotive.menu.client.VehicleScreen;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.network.GunnerAimPayload;
import com.cmhh.haloomnimotive.network.SwitchSeatPayload;
import com.cmhh.haloomnimotive.network.SwitchWeaponPayload;
import com.cmhh.haloomnimotive.network.VehicleActionPayload;
import com.cmhh.haloomnimotive.network.VehicleFirePayload;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.ScreenCover;
import com.cmhh.haloomnimotive.pack.model.PlayerAnimationDef;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.pack.model.WeaponDef;
import com.cmhh.haloomnimotive.pack.model.WeaponEntry;
import com.cmhh.haloomnimotive.pack.model.WeaponMount;
import com.cmhh.haloomnimotive.pack.model.ZoomSound;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import com.mojang.math.Axis;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = HaloOmniMotive.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = HaloOmniMotive.MODID, value = Dist.CLIENT)
public class HaloOmniMotiveClient {
    public HaloOmniMotiveClient(IEventBus modEventBus, ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json file.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Register block entity renderers
        modEventBus.addListener(HaloOmniMotiveClient::registerRenderers);
        // Register the hold-J dismount key (RegisterKeyMappingsEvent is a MOD-bus event; the class's
        // @EventBusSubscriber is on the GAME bus, so register it explicitly here).
        modEventBus.addListener(HaloOmniMotiveClient::onRegisterKeyMappings);
        // Register content-pack asset folders as client resource packs (AddPackFindersEvent is a
        // MOD-bus event, so register it explicitly here too).
        modEventBus.addListener(HaloOmniMotiveClient::onAddPackFinders);
        // Register the design desk GUI screen (RegisterMenuScreensEvent is a MOD-bus event).
        modEventBus.addListener(HaloOmniMotiveClient::onRegisterMenuScreens);
        // Fluid rendering extensions for the liquid fuels (RegisterClientExtensionsEvent is a MOD-bus event).
        modEventBus.addListener(HaloOmniMotiveClient::onRegisterClientExtensions);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HaloOmniMotive.DESIGN_DESK_BE.get(), DesignDeskRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.LATHE_BE.get(), LatheRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.STUDIO_CMD_BE.get(), StudioCmdRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.STUDIO_MARK_BE.get(), StudioMarkRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.GAS_STATION_BE.get(), GasStationRenderer::new);
        event.registerEntityRenderer(HaloOmniMotive.VEHICLE_WHEEL.get(), VehicleWheelRenderer::new);
        event.registerEntityRenderer(HaloOmniMotive.LARGE_CALIBER_BULLET_ENTITY.get(), LargeCaliberBulletRenderer::new);
    }

    // Register content packs as client resource packs, so the pack's <namespace>:geo/... and
    // <namespace>:textures/... resolve for GeckoLib (which lists "geo" resources at reload). Every
    // registered pack lives on disk: bundled packs (default_vehicle) are copied to
    // config/haloomnimotive/packs/ by PackManager.ensureBundledPacksOnDisk at common setup, and player
    // packs are read from the same dir - so one RepositorySource covers both. The standard layout is
    // <pack>/pack.mcmeta + <pack>/assets/<namespace>/...; the old <pack>/assets/pack.mcmeta is accepted
    // for compatibility.
    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return; // geo/texture loading is client-side
        }
        // Ensure every bundled pack (incl. its pack.mcmeta + geo/textures) is on disk BEFORE the pack
        // repository is discovered - commonSetup also syncs, but this guards the event ordering so the
        // default_vehicle namespace assets always resolve on the very first launch.
        PackManager.ensureBundledPacksOnDisk();
        event.addRepositorySource(onLoad -> {
            for (String packName : Config.CUSTOM_PACKS.get()) {
                Path packRoot = Paths.get("config", "haloomnimotive", "packs", packName);
                if (!Files.isDirectory(packRoot)) {
                    continue;
                }
                // Standard layout: <pack>/pack.mcmeta + <pack>/assets/<namespace>/...
                // Legacy layout (the bundled pack shipped this way until now): <pack>/assets/pack.mcmeta
                // + <pack>/assets/<namespace>/... . Both are served from the pack root so the vanilla
                // resource-manager path (root/assets/<ns>) resolves correctly.
                boolean legacyMeta = false;
                if (!Files.isRegularFile(packRoot.resolve("pack.mcmeta"))) {
                    if (!Files.isRegularFile(packRoot.resolve("assets").resolve("pack.mcmeta"))) {
                        HaloOmniMotive.LOGGER.warn(
                                "Content pack '{}' has no pack.mcmeta (expected {}/pack.mcmeta or {}/assets/pack.mcmeta) - its assets will not load",
                                packName, packRoot, packRoot);
                        continue;
                    }
                    legacyMeta = true;
                }
                PackLocationInfo loc = new PackLocationInfo("haloomnimotive:" + packName,
                        Component.literal(packName), PackSource.BUILT_IN, Optional.empty());
                Pack.ResourcesSupplier supplier = packSupplier(packRoot, legacyMeta);
                Pack pack = Pack.readMetaAndCreate(loc, supplier,
                        PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, true));
                if (pack != null) {
                    onLoad.accept(pack);
                }
            }
        });
    }

    // Vanilla PathPackResources resolves resources at <root>/assets/<namespace>/... . The pack root is
    // therefore the folder containing pack.mcmeta + assets, not the assets folder itself. Legacy packs
    // (pack.mcmeta inside assets/) are served by a small wrapper that redirects the metadata lookup to
    // that file while keeping the same standard resource root.
    private static Pack.ResourcesSupplier packSupplier(Path packRoot, boolean legacyMeta) {
        return new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo info) {
                return legacyMeta
                        ? new LegacyPackResources(info, packRoot, packRoot.resolve("assets").resolve("pack.mcmeta"))
                        : new PathPackResources(info, packRoot);
            }

            @Override
            public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                return openPrimary(info);
            }
        };
    }

    private static final class LegacyPackResources extends PathPackResources {
        private final Path legacyMeta;

        private LegacyPackResources(PackLocationInfo info, Path root, Path legacyMeta) {
            super(info, root);
            this.legacyMeta = legacyMeta;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            if (path.length == 1 && "pack.mcmeta".equals(path[0]) && Files.isRegularFile(this.legacyMeta)) {
                return IoSupplier.create(this.legacyMeta);
            }
            return super.getRootResource(path);
        }
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Diesel and gasoline render like water (translucent), not as solid blocks. Their textures and tint
        // come from the client extensions below.
        event.enqueueWork(() -> {
            // Rider player-animation layer (PlayerAnimator): one per player, filled in by RiderAnimations.
            RiderAnimations.register();
            RiderTilt.register();
            ItemBlockRenderTypes.setRenderLayer(HaloOmniMotive.DIESEL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(HaloOmniMotive.FLOWING_DIESEL.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(HaloOmniMotive.GASOLINE.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(HaloOmniMotive.FLOWING_GASOLINE.get(), RenderType.translucent());
        });
    }

    // --- Liquid fuels: fluid rendering -------------------------------------------------------------
    // Both fuels reuse vanilla's WATER textures and are tinted, so no extra art is needed: diesel is a deep
    // yellow, gasoline a pale off-white yellow. Alpha stays opaque - the translucent render layer above does
    // the see-through part, exactly like water.
    private static final ResourceLocation WATER_STILL =
            ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation WATER_FLOW =
            ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final int DIESEL_TINT = 0xFFB08A1E;
    private static final int GASOLINE_TINT = 0xFFF7EDC0;

    private static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(fuelExtensions(DIESEL_TINT), HaloOmniMotive.DIESEL_TYPE.get());
        event.registerFluidType(fuelExtensions(GASOLINE_TINT), HaloOmniMotive.GASOLINE_TYPE.get());
    }

    private static IClientFluidTypeExtensions fuelExtensions(int tint) {
        return new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return WATER_STILL;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return WATER_FLOW;
            }

            @Override
            public int getTintColor() {
                return tint;
            }
        };
    }

    // Register the design desk + lathe GUI screens (RegisterMenuScreensEvent is a MOD-bus event).
    private static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(HaloOmniMotive.DESIGN_DESK_MENU.get(), DesignDeskScreen::new);
        event.register(HaloOmniMotive.LATHE_MENU.get(), LatheScreen::new);
        event.register(HaloOmniMotive.STUDIO_CMD_MENU.get(), StudioCmdScreen::new);
        event.register(HaloOmniMotive.VEHICLE_MENU.get(), VehicleScreen::new);
    }

    // --- Driver instrument cluster ---------------------------------------------------------------
    // A STATIC dial with a ROTATING needle, replacing the old pre-rendered frames (hud/0..56.png for the
    // tacho/speedo, g-6..g6 for the lateral G bar, r/d/n for the gear plate, tb0..tb30 for the boost gauge).
    // Both dials are authored in their own texture space and drawn 1:1, so every coordinate below is a
    // pixel of that art AND a pixel on screen:
    //   - speed dial   `speed_dial.png`    64x64, face centred on (32,32)
    //   - speed needle `speed_pointer.png` 64x64, drawn from the centre DOWN (rotation centre = its centre)
    //   - boost dial   `tb_dial.png`       128x64, a small gauge centred on (16,48)
    //   - boost needle `tb_pointer.png`    31x31, the same shape at half length
    // The two dials are centred on the SAME point (the speed dial's), so the little boost gauge lands 48 px
    // left of / 16 px below it - which is exactly where the boost art draws it.
    private static final int HUD_DIAL_SIZE = 64;         // the speed dial's on-screen size (1:1 with the art)
    private static final int HUD_MARGIN = 12;
    private static final ResourceLocation SPEED_DIAL = hudTexture("speed_dial");
    private static final ResourceLocation SPEED_NEEDLE = hudTexture("speed_pointer");
    private static final ResourceLocation BOOST_DIAL = hudTexture("tb_dial");
    private static final ResourceLocation BOOST_NEEDLE = hudTexture("tb_pointer");
    // Rollover screen effect: a full-screen dark border drawn STRETCHED over the world while the hull is over
    // (2026-11-24). Same handling as the gunner's scope overlay (a stretched blit with the alpha carried by the
    // shader colour), and it fades in/out with the camera blend so it arrives with the rest of the rollover
    // treatment. The art is 256x144; it is stretched to the GUI size, so the aspect does not matter.
    private static final ResourceLocation ROLLOVER_SCREEN = hudTexture("bolderdark_screen");
    private static final int ROLLOVER_SCREEN_W = 256;
    private static final int ROLLOVER_SCREEN_H = 144;
    // Speed effect: a stretched vignette whose alpha IS the driver's speed FOV ratio (0 at rest .. 1 at top
    // speed), so it fades in exactly with the FOV change (2026-11-24). Same 256x144 art size as the rollover
    // screen; also stretched, so the aspect does not matter.
    private static final ResourceLocation SPEED_SCREEN = hudTexture("speed_g_screen");
    private static final int SPEED_SCREEN_W = 256;
    private static final int SPEED_SCREEN_H = 144;
    // Needle travel, CLOCKWISE from the needle's drawn orientation (pointing straight DOWN = 0 degrees): the
    // needle sweeps 0..225 / 0..230 degrees, i.e. down -> left -> up -> upper right, which is the lit part of
    // both dial faces (the dark sector on the lower right is the unused one - and the speed number panel).
    private static final float SPEED_SWEEP = 225.0f;
    private static final float BOOST_SWEEP = 230.0f;
    // Needle PIVOTS, measured off the art - each dial's white HUB dot, i.e. the point the eye reads as the
    // centre. That is NOT the texture centre: the speed dial's hub sits 1 px above its face's geometric
    // centre, and the boost gauge's hub is at half-pixel offsets inside its own 128x64 texture.
    //   speed hub dot spans x30..33 / y29..32   -> (32.0, 31.0) in the SPEED texture
    //   boost hub dot spans x15..17 / y47..49   -> (16.5, 48.5) in the BOOST texture
    private static final float SPEED_PIVOT_X = 32.0f;
    private static final float SPEED_PIVOT_Y = 31.0f;
    private static final float BOOST_PIVOT_X = 16.5f;
    private static final float BOOST_PIVOT_Y = 48.5f;
    // The boost art is 128 px wide but is centred on the 64 px dial face, so it starts at -32.
    private static final float BOOST_DIAL_ORIGIN_X = -32.0f;
    // Text boxes in the speed dial's texture space (the requested rectangles) and the font scales used in
    // them. The dial is drawn 1:1, so these are screen pixels too.
    private static final int SPEED_TEXT_X0 = 40;
    private static final int SPEED_TEXT_Y0 = 32;
    private static final int SPEED_TEXT_X1 = 60;
    private static final int SPEED_TEXT_Y1 = 46;
    private static final int GEAR_TEXT_X0 = 42;
    private static final int GEAR_TEXT_Y0 = 24;
    private static final int GEAR_TEXT_X1 = 62;
    private static final int GEAR_TEXT_Y1 = 31;
    private static final float SPEED_TEXT_SCALE = 1.0f;
    private static final float GEAR_TEXT_SCALE = 0.75f;
    private static final float UNIT_TEXT_SCALE = 0.5f;   // "kmh" at half the digits' size
    // Text colour: white up to RPM_WHITE_UP_TO of the redline, then a straight lerp to pure red at 100%.
    private static final float RPM_WHITE_UP_TO = 0.65f;
    private static final int TEXT_WHITE = 0xFFFFFFFF;
    // Red/white blink window: starts this fraction of the REDLINE below the gearbox's upshift rpm.
    private static final float SHIFT_BLINK_WINDOW = 0.05f;
    private static boolean hudTexturesPreloaded;

    private static ResourceLocation hudTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + name + ".png");
    }

    // Gunner's FIXED centre reticle: shown at screen centre in both POVs while the player mans a turret
    // (third-person vanilla draws no crosshair at all; the first-person vanilla one is cancelled by
    // onVanillaCrosshairLayer so the two never overlap). The texture is the mounted weapon part's
    // `crosshair center dot` field, so each turret brings its own sight picture; GUNNER_CROSSHAIR is the
    // fallback for a part that does not declare one. 16x16 PNGs (the fixed reticle is a single dot, so its
    // size is a constant across parts - unlike the projected `crosshair`, which is drawn verbatim).
    private static final ResourceLocation GUNNER_CROSSHAIR = ResourceLocation.fromNamespaceAndPath(
            HaloOmniMotive.MODID, "textures/hud/center_dot.png");
    private static final int GUNNER_CROSSHAIR_SIZE = 16;
    private static final int GUNNER_CROSSHAIR_HALF = GUNNER_CROSSHAIR_SIZE / 2;

    // Heat gauge frames: `hud/heat/crosshair_heat0..24.png`, 0 = cold, 24 = 100% of the weapon's heat cap.
    // Drawn centred on the fixed gunner crosshair, one frame per (rounded) heat step.
    private static final int HEAT_FRAME_COUNT = 24;
    private static final int HEAT_FRAME_SIZE = 24;
    private static final int HEAT_FRAME_HALF = HEAT_FRAME_SIZE / 2;
    // Heat art is drawn at 50% opacity (128/256) so the world/crosshair stays readable through it.
    private static final float HEAT_FRAME_ALPHA = 128.0f / 256.0f;

    private static ResourceLocation heatFrameTexture(int frame) {
        int i = Mth.clamp(frame, 0, HEAT_FRAME_COUNT);
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID,
                "textures/hud/heat/crosshair_heat" + i + ".png");
    }

    // Same alpha mask as the normal heat frame, with its painted pixels recoloured to #B02424. Used for
    // the whole overheat cooling window so the bar stays red without turning into an opaque rectangle.
    private static ResourceLocation heatOverheatFrameTexture(int frame) {
        int i = Mth.clamp(frame, 0, HEAT_FRAME_COUNT);
        return ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID,
                "textures/hud/heat/crosshair_heat" + i + "_red.png");
    }

    // Load every HUD texture into the TextureManager up-front so one referenced for the first time
    // mid-render can never flash the purple missing-texture tile.
    private static void preloadHudTextures() {
        if (hudTexturesPreloaded) {
            return;
        }
        hudTexturesPreloaded = true;
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        tm.getTexture(SPEED_DIAL);   // static cluster art (dial faces + the two needles)
        tm.getTexture(SPEED_NEEDLE);
        tm.getTexture(BOOST_DIAL);
        tm.getTexture(BOOST_NEEDLE);
        tm.getTexture(GUNNER_CROSSHAIR); // gunner's fixed centre reticle (16x16)
        tm.getTexture(ROLLOVER_SCREEN); // rollover screen effect (256x144, stretched)
        tm.getTexture(SPEED_SCREEN);    // speed effect vignette (256x144, stretched)
        for (ResourceLocation icon : FAULT_ICONS.values()) {
            tm.getTexture(icon); // malfunction HUD icons (fire / fuel leak / electronics / drivetrain)
        }
        for (int i = 0; i <= HEAT_FRAME_COUNT; i++) {
            tm.getTexture(heatFrameTexture(i)); // crosshair heat 0..24
            tm.getTexture(heatOverheatFrameTexture(i)); // overheat-red variant, same alpha mask
        }
    }

    @SubscribeEvent
    static void onRenderGui(RenderGuiEvent.Post event) {
        preloadHudTextures();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        // Rollover screen effect FIRST, so every HUD element (dial, reticles, seat markers) stays on top of it.
        // Drawn for every RIDER, not just the driver: a rolled hull is a crew-wide state.
        float hudPartialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        drawRolloverScreen(mc, event.getGuiGraphics(), hudPartialTick);
        // Speed effect, right after it (a speed-blur vignette that fades in with the SPEED FOV, see the ratio
        // in onComputeFov). Driver only, exactly like that FOV.
        drawSpeedScreen(mc, event.getGuiGraphics());
        if (vehicle.getControllingPassenger() != mc.player) {
            return; // only the driver sees the HUD
        }

        boolean drivetrain = vehicle.hasDrivetrain() && vehicle.getRedlineRpm() > 0.0;
        // Every reading below is integrated once per TICK; the HUD is drawn every frame, so the needles read
        // the partial-tick interpolation of the last two ticks or they step at 20 Hz.
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double rpm = vehicle.displayRpmAt(partialTick);
        double redline = vehicle.getRedlineRpm();
        double speedKmh = vehicle.displaySpeedKmhAt(partialTick);
        // NEEDLE: engine speed on a geared vehicle - the old dial's tachometer, with the road speed as the
        // number in the middle - and speed / top speed on a legacy vehicle, which has no rpm at all.
        float needleFraction = drivetrain
                ? (float) (rpm / Math.max(1.0, redline))
                : (float) (speedKmh / Math.max(1.0, vehicle.getMaxSpeedKmh()));
        int textColour = hudTextColour(vehicle, rpm, mc.level.getGameTime());

        GuiGraphics gui = event.getGuiGraphics();
        int[] centre = dialCentre(mc);
        float originX = centre[0] - HUD_DIAL_SIZE / 2.0f;
        float originY = centre[1] - HUD_DIAL_SIZE / 2.0f;

        // The blit's position_tex shader does not manage blend state, and RenderGuiEvent.Post runs with
        // blending off - so enable alpha blending explicitly or the dial's transparent pixels render opaque.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.pose().pushPose();
        gui.pose().translate(originX, originY, 0.0);

        // Boost gauge and its needle (forced induction only). Its art is 128 px wide and centred on the dial
        // face, so it is drawn from -32: everything inside the inner pose is the BOOST texture's own space,
        // (0,0)..(127,63), with the needle's pivot where the art puts it - (16,48).
        if (vehicle.hasForcedInduction()) {
            gui.pose().pushPose();
            gui.pose().translate(BOOST_DIAL_ORIGIN_X, 0.0, 0.0);
            gui.blit(BOOST_DIAL, 0, 0, 0, 0.0f, 0.0f, 128, 64, 128, 64);
            drawNeedle(gui, BOOST_NEEDLE, 31, BOOST_PIVOT_X, BOOST_PIVOT_Y, BOOST_SWEEP,
                    (float) Mth.clamp(vehicle.displayBoostAt(partialTick), 0.0, 1.0));
            gui.pose().popPose();
        }

        // Speed dial face, then its needle on top of it (pivot = the dial's white hub dot).
        gui.blit(SPEED_DIAL, 0, 0, 0, 0.0f, 0.0f, 64, 64, 64, 64);
        drawNeedle(gui, SPEED_NEEDLE, 64, SPEED_PIVOT_X, SPEED_PIVOT_Y, SPEED_SWEEP, needleFraction);

        // Gear: FONT only now (the old r/d/n plates are gone) - R while reversing, N when stopped, D for a
        // vehicle without a drivetrain, and the forward GEAR NUMBER on a geared one in motion.
        drawCentredText(gui, mc.font, gearLabel(vehicle, rpm),
                (GEAR_TEXT_X0 + GEAR_TEXT_X1) / 2.0f, (GEAR_TEXT_Y0 + GEAR_TEXT_Y1) / 2.0f,
                GEAR_TEXT_SCALE, textColour);
        // Road speed inside the dial's panel, with its unit right below it at half the digits' size.
        //
        // While the stabiliser KEY is held (sneak / Shift - pedals or not) the readout is marked with a dash
        // on each side: `-45-`. It reports the KEY, not the assist: the assist only takes the pedal over when
        // neither pedal is pressed, but the marker shows for the whole hold (docs/new-physics.md §12.4).
        String speedText = speedText(vehicle, speedKmh);
        drawCentredText(gui, mc.font, speedText,
                (SPEED_TEXT_X0 + SPEED_TEXT_X1) / 2.0f, (SPEED_TEXT_Y0 + SPEED_TEXT_Y1) / 2.0f,
                speedTextScale(mc, speedText), textColour);
        drawCentredText(gui, mc.font, "kmh",
                (SPEED_TEXT_X0 + SPEED_TEXT_X1) / 2.0f,
                (SPEED_TEXT_Y0 + SPEED_TEXT_Y1) / 2.0f
                        + mc.font.lineHeight * (SPEED_TEXT_SCALE + UNIT_TEXT_SCALE) * 0.5f + 1.0f,
                UNIT_TEXT_SCALE, textColour);

        gui.pose().popPose();
        RenderSystem.disableBlend();
    }

    // The rollover screen effect: `bolderdark_screen.png` stretched over the whole GUI, alpha driven by the
    // vehicle's camera blend (0 = upright and on the ground, 1 = rolled over / airborne), so it FADES IN with
    // the tilt cancellation and back out on recovery. Same technique as the gunner's scope overlay: a
    // stretched `blit` with the alpha carried by the shader colour rather than by the texture.
    private static void drawRolloverScreen(Minecraft mc, GuiGraphics gui, float partialTick) {
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        float alpha = vehicle.cameraRolledBlend(partialTick);
        if (alpha <= 0.002f) {
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, Mth.clamp(alpha, 0.0f, 1.0f));
        gui.blit(ROLLOVER_SCREEN, 0, 0, width, height, 0.0f, 0.0f,
                ROLLOVER_SCREEN_W, ROLLOVER_SCREEN_H, ROLLOVER_SCREEN_W, ROLLOVER_SCREEN_H);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    // The speed effect: `speed_g_screen.png` stretched over the whole GUI, its alpha being the SAME ratio the
    // speed FOV uses (+0 at rest .. +30 deg at max speed, see onComputeFov), so the two fade in together - the
    // view widens and the vignette comes up with it, and both go away again as the vehicle slows.
    private static void drawSpeedScreen(Minecraft mc, GuiGraphics gui) {
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        // Same audience as the speed FOV: the DRIVER, and not through a stabilised turret sight.
        if (vehicle.getControllingPassenger() != mc.player
                || SeatCameraAnchor.isStabilized(vehicle, mc.player)) {
            return;
        }
        double top = vehicle.getMaxSpeedKmh() / 3.6; // m/s
        if (top <= 1.0e-3) {
            return;
        }
        float alpha = (float) Mth.clamp(vehicle.getDisplaySpeed() / top, 0.0, 1.0);
        if (alpha <= 0.002f) {
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, Mth.clamp(alpha, 0.0f, 1.0f));
        gui.blit(SPEED_SCREEN, 0, 0, width, height, 0.0f, 0.0f,
                SPEED_SCREEN_W, SPEED_SCREEN_H, SPEED_SCREEN_W, SPEED_SCREEN_H);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    // Top-left of the speed dial's 64 px texture on screen, i.e. the dial's CENTRE minus half its drawn
    // size. The whole cluster is positioned from this one point.
    private static int[] dialCentre(Minecraft mc) {
        int right = dialRightEdge(mc);
        int bottom = mc.getWindow().getGuiScaledHeight() - HUD_MARGIN;
        return new int[]{right - HUD_DIAL_SIZE / 2, bottom - HUD_DIAL_SIZE / 2};
    }

    // The cluster is RIGHT-EDGE ALIGNED: the dial face ends HUD_MARGIN from the window's right edge. The
    // weapon HUD above right-aligns to this same line.
    private static int dialRightEdge(Minecraft mc) {
        return mc.getWindow().getGuiScaledWidth() - HUD_MARGIN;
    }

    // One needle, rotated about ITS OWN TEXTURE CENTRE. The needle is drawn pointing straight DOWN, and that
    // orientation is 0 degrees: the angle grows CLOCKWISE from there (8.1 -> +Z rotation is clockwise on
    // screen because GUI y points down), reaching `sweep` at full scale.
    private static void drawNeedle(GuiGraphics gui, ResourceLocation texture, int size,
                                   float pivotX, float pivotY, float sweep, float fraction) {
        float half = size / 2.0f;
        float angle = sweep * Mth.clamp(fraction, 0.0f, 1.0f);
        gui.pose().pushPose();
        gui.pose().translate(pivotX, pivotY, 0.0);
        gui.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        gui.pose().translate(-half, -half, 0.0);
        gui.blit(texture, 0, 0, 0, 0.0f, 0.0f, size, size, size, size);
        gui.pose().popPose();
    }

    private static void drawCentredText(GuiGraphics gui, Font font, String text,
                                        float centreX, float centreY, float scale, int colour) {
        gui.pose().pushPose();
        gui.pose().translate(centreX, centreY, 0.0);
        gui.pose().scale(scale, scale, 1.0f);
        gui.drawString(font, text, -font.width(text) / 2, -font.lineHeight / 2, colour);
        gui.pose().popPose();
    }

    // D / N / R, or the forward gear number - the old r/d/n plates are gone, this is all font now.
    //
    // The character is PREFIXED with a shift mark when the engine is close to a gearchange (see shiftMark):
    // `+3` = in the last 5% before the upshift, `-4` = just above the downshift. R and N never carry one.
    private static String gearLabel(VehicleWheelEntity vehicle, double rpm) {
        return shiftMark(vehicle, rpm) + gearBody(vehicle);
    }

    private static String gearBody(VehicleWheelEntity vehicle) {
        if (vehicle.isReversing()) {
            return "R";
        }
        if (vehicle.getDisplaySpeed() < 0.5) {
            return "N";
        }
        int gear = vehicle.getDisplayGear();
        if (!vehicle.hasDrivetrain() || gear < 1) {
            return "D";
        }
        return String.valueOf(gear);
    }

    // Within this fraction of the shifting engine speed the gear character gets a mark: 5% BEFORE OR AFTER
    // the gearbox's shift rpm (measured on the shift rpm itself, not on the redline). `↑` = the upshift
    // point, `↓` = the downshift point. Straddling both sides is deliberate: the on-throttle downshift has a
    // 1 s hold, so the rpm can sit just UNDER the downshift point for a while and still be in the gear - the
    // driver should see the mark for that whole time.
    //
    // TOP AND BOTTOM GEAR GET NO MARK (2026-11-24): in the highest gear there is nothing above to shift to,
    // so `↑` is suppressed - the red/white blink stays, because getShiftUpRpm() is untouched; in first there
    // is nothing below, which the entity already reports as a zero downshift rpm.
    //
    // The marks are the ARROWS `↑` / `↓` (2026-11-24, asked for by the author) rather than a `+` / `-`:
    // they say which way the box is about to change instead of reading as arithmetic. They are not in the
    // ASCII sheet, so Minecraft renders them from the unicode page that ships with the default font - a little
    // wider than a digit, which the gear text's centred draw handles.
    private static final double SHIFT_MARK_BAND = 0.05;

    private static String shiftMark(VehicleWheelEntity vehicle, double rpm) {
        if (!vehicle.hasDrivetrain() || rpm <= 0.0 || vehicle.isReversing()
                || vehicle.getDisplaySpeed() < 0.5) {
            return "";
        }
        int gear = vehicle.getDisplayGear();
        double up = vehicle.getShiftUpRpm();
        if (up > 0.0 && gear < vehicle.getGearCount()
                && Math.abs(rpm - up) <= up * SHIFT_MARK_BAND) {
            return "↑"; // at the upshift point (5% either side), never in top gear
        }
        double down = vehicle.getShiftDownRpm();
        if (down > 0.0 && gear > 1 && Math.abs(rpm - down) <= down * SHIFT_MARK_BAND) {
            return "↓"; // at the downshift point (5% either side), never in first
        }
        return "";
    }

    // The speed readout: the plain number, or `-45-` while the stabiliser key is held (docs/new-physics.md
    // §12.4). The marker is driven by the KEY, so pressing Shift with a pedal down shows it too.
    private static String speedText(VehicleWheelEntity vehicle, double speedKmh) {
        String digits = String.valueOf((int) Math.round(speedKmh));
        return vehicle.isCruiseKeyHeld() ? "-" + digits + "-" : digits;
    }

    // The speed text may not spill off the dial's right-hand edge (the readout sits right-of-centre on the
    // face: centre x = 50 of the 64 px texture, so 26 px is all the room there is). The dashed form is
    // 26 px at three digits, i.e. exactly the limit - which is why the digits keep their normal size and
    // only absurd values shrink.
    private static final int SPEED_TEXT_MAX_W = 26;

    // The speed text is centred, so the dashed form simply grows symmetrically. Never grows past normal.
    private static float speedTextScale(Minecraft mc, String text) {
        int width = mc.font.width(text);
        if (width <= SPEED_TEXT_MAX_W) {
            return SPEED_TEXT_SCALE;
        }
        return SPEED_TEXT_SCALE * SPEED_TEXT_MAX_W / width;
    }

    // Cluster text colour: white up to 65% of the REDLINE, then a straight lerp to pure red at 100%, and a
    // red/white blink inside the last 5% of the redline below the gearbox's upshift rpm. `rpm` is the
    // partial-tick interpolated reading, so the colour ramp follows the needle rather than stepping at 20 Hz.
    private static int hudTextColour(VehicleWheelEntity vehicle, double rpm, long gameTime) {
        if (!vehicle.hasDrivetrain()) {
            return TEXT_WHITE; // no tacho on a legacy vehicle: nothing can be near a redline
        }
        double redline = vehicle.getRedlineRpm();
        if (redline <= 0.0) {
            return TEXT_WHITE;
        }
        int ramp = rpmColour((float) (rpm / redline));
        double shiftUp = vehicle.getShiftUpRpm();
        if (shiftUp > 0.0 && rpm >= shiftUp - SHIFT_BLINK_WINDOW * redline) {
            // ~0.15 s per phase: fast enough to read as a warning, slow enough not to shimmer.
            return ((gameTime / 3) & 1L) == 0L ? TEXT_WHITE : ramp;
        }
        return ramp;
    }

    private static int rpmColour(float fraction) {
        if (fraction <= RPM_WHITE_UP_TO) {
            return TEXT_WHITE;
        }
        float t = Mth.clamp((fraction - RPM_WHITE_UP_TO) / (1.0f - RPM_WHITE_UP_TO), 0.0f, 1.0f);
        int low = (int) (255.0f * (1.0f - t)); // white (255,255,255) -> pure red (255,0,0)
        return 0xFF000000 | (255 << 16) | (low << 8) | low;
    }

    // --- Malfunction HUD -----------------------------------------------------------------------------
    // The active random malfunctions, as a vertical column of ICONS at the LEFT edge, centred vertically -
    // seen by EVERY rider, not just the driver (the dial above is the driver's; a broken transmission is the
    // whole crew's problem). The order is the repair order: fire, fuel leak, electronics, drivetrain - which
    // is exactly Malfunction's declaration order, so walking the enum needs no sort.
    //
    // ICONS, not text (2026-11-23): one 16x16 HUD texture per fault, so the state is readable at a glance and
    // in any language. The name keys (`haloomnimotive.fault.*`) are still what the vehicle GUI's repair page
    // shows; the HUD itself no longer prints a word.
    private static final int FAULT_ICON_LEFT = 8;
    // The textures are 16x16 pixel art, drawn 1:1 so no pixel is resampled (the GUI sampler is nearest):
    // a scaled blit would make some source pixels 1 px and their neighbours 2 px.
    private static final int FAULT_ICON_SIZE = 16;
    private static final int FAULT_ICON_GAP = 3; // between two icons, in screen px
    // Opacity of the 1 px silhouette drawn behind each icon (see the draw loop).
    private static final float FAULT_ICON_SHADOW_ALPHA = 0.45f;
    private static final Map<VehicleWheelEntity.Malfunction, ResourceLocation> FAULT_ICONS = Map.of(
            VehicleWheelEntity.Malfunction.FIRE, hudTexture("temp_high"),
            VehicleWheelEntity.Malfunction.FUEL_LEAK, hudTexture("fuel_lost"),
            VehicleWheelEntity.Malfunction.ELECTRONICS, hudTexture("ele_down"),
            VehicleWheelEntity.Malfunction.DRIVETRAIN, hudTexture("engine_down"));

    @SubscribeEvent
    static void onRenderFaultHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        int mask = vehicle.malfunctionMask();
        if (mask == 0) {
            return;
        }
        preloadHudTextures(); // idempotent; the icons must never flash the missing-texture tile
        int count = 0;
        for (VehicleWheelEntity.Malfunction fault : VehicleWheelEntity.Malfunction.values()) {
            if ((mask & fault.bit()) != 0) {
                count++;
            }
        }
        GuiGraphics gui = event.getGuiGraphics();
        int y = (mc.getWindow().getGuiScaledHeight()
                - count * FAULT_ICON_SIZE - (count - 1) * FAULT_ICON_GAP) / 2;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (VehicleWheelEntity.Malfunction fault : VehicleWheelEntity.Malfunction.values()) {
            if ((mask & fault.bit()) == 0) {
                continue;
            }
            ResourceLocation icon = FAULT_ICONS.get(fault);
            if (icon == null) {
                continue; // a fault with no art: draw nothing rather than a missing-texture tile
            }
            // A 1 px dark silhouette underneath, then the art: the text this replaced had a drop shadow, and
            // this column sits on top of the world (snow, lava, the sky), where red-on-bright can vanish.
            RenderSystem.setShaderColor(0.0f, 0.0f, 0.0f, FAULT_ICON_SHADOW_ALPHA);
            gui.blit(icon, FAULT_ICON_LEFT + 1, y + 1, FAULT_ICON_SIZE, FAULT_ICON_SIZE,
                    0.0f, 0.0f, 16, 16, 16, 16);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            gui.blit(icon, FAULT_ICON_LEFT, y, FAULT_ICON_SIZE, FAULT_ICON_SIZE,
                    0.0f, 0.0f, 16, 16, 16, 16);
            y += FAULT_ICON_SIZE + FAULT_ICON_GAP;
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    // Gunner reticles HUD, on top of the frame. Independent of onRenderGui (that one returns early for
    // non-drivers): the fixed centre crosshair draws whenever the local player mans a turret seat (both
    // POVs), and the projected ballistic crosshair draws where the round would land (GunnerCrosshair
    // gates itself on the part's `crosshair` texture field).
    @SubscribeEvent
    static void onRenderGunnerCrosshair(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        // Refresh the frame's field of view BEFORE anything projects with it: the projected reticle and the
        // world it marks must use the same scale, and the game's `fov` option is what decides that.
        refreshFrameFov(mc);
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        // First-person gunner sight housing (`view.screen cover`). Drawn before the reticles so the
        // crosshair/centre dot stay on top; only first person, only when this seat mans a turret whose
        // view declares the texture.
        drawGunnerScreenCover(mc, event.getGuiGraphics(), pt);
        if (playerIsGunner(mc)) {
            // The centre reticle. It is fixed at screen centre in both POVs; while scoped the camera also
            // stays on that fixed centre ray (the projected crosshair is only an off-centre impact
            // marker), so this dot remains the true aim point. The projection is kept so the scope
            // marker still lands at the same place if the camera binding is ever reintroduced.
            ResourceLocation dot = gunnerCenterDot(mc);
            mc.getTextureManager().getTexture(dot); // no-op once loaded
            GuiGraphics gui = event.getGuiGraphics();
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            int cx = width / 2;
            int cy = height / 2;
            // The centre reticle NEVER moves: it stays on the exact screen centre in both POVs. Scoping used to
            // re-seat it on the projected aim marker, and because that projection rounds a half pixel the dot
            // shifted one pixel to the left while zoomed. The scoped camera keeps the aim ray on the centre ray
            // anyway, so the centre IS the aim point.
            boolean draw = true;
            if (draw) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                // Weapon heat at the fixed crosshair: frame 0 = cold, frame 24 = 100% of the heat cap.
                // Per STATION: the gunner's own turret, not whichever one the vehicle happened to sync.
                if (mc.player.getVehicle() instanceof VehicleWheelEntity vehicle) {
                    SeatDef gunnerSeat = vehicle.seatDefOf(mc.player);
                    int heatSlot = gunnerSeat == null ? 0 : gunnerSeat.turretIndex();
                    int heatFrame = Math.round(Mth.clamp(vehicle.turretHeatFraction(heatSlot), 0.0f, 1.0f)
                            * HEAT_FRAME_COUNT);
                    ResourceLocation heatTexture = vehicle.turretOverheated(heatSlot)
                            ? heatOverheatFrameTexture(heatFrame)
                            : heatFrameTexture(heatFrame);
                    mc.getTextureManager().getTexture(heatTexture); // no-op once preloaded
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, HEAT_FRAME_ALPHA);
                    gui.blit(heatTexture, cx - HEAT_FRAME_HALF, cy - HEAT_FRAME_HALF,
                            0, 0.0f, 0.0f, HEAT_FRAME_SIZE, HEAT_FRAME_SIZE,
                            HEAT_FRAME_SIZE, HEAT_FRAME_SIZE);
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                }
                gui.blit(dot, cx - GUNNER_CROSSHAIR_HALF, cy - GUNNER_CROSSHAIR_HALF,
                        0, 0.0f, 0.0f, GUNNER_CROSSHAIR_SIZE, GUNNER_CROSSHAIR_SIZE,
                        GUNNER_CROSSHAIR_SIZE, GUNNER_CROSSHAIR_SIZE);
                RenderSystem.disableBlend();
            }
        }
        GunnerCrosshair.render(event.getGuiGraphics(), pt);
        // Shell glow: every round in flight gets its `flash_texture` drawn as a SCREEN-SPACE bloom on top of
        // the world (see BulletGlowLayer). Drawn after the reticles so a shell passing the crosshair does not
        // hide it.
        BulletGlowLayer.render(event.getGuiGraphics(), pt);
        // Chassis light blooms (headlights / brake / reverse lights) from the `light_bloom` data. Same
        // screen-space treatment and same frame FOV as the shell glow above.
        VehicleLightBloomRenderer.render(event.getGuiGraphics(), pt);
        // Studio corner marks: the four torch-bright pillars chase a blue bloom clockwise
        // (StudioMarkBloomRenderer / StudioMarkBlockEntity.blinkLit).
        StudioMarkBloomRenderer.render(event.getGuiGraphics(), pt);
        // Seat-picker markers: every seat within reach, with the one nearest the crosshair marked "up" (red when
        // it is already taken, because that click is a forced swap). See SeatMarkers.
        SeatMarkers.render(event.getGuiGraphics(), pt);
        // Weapon-switch HUD: top-right, vertically mirrored against the speedometer's bottom-right slot.
        drawWeaponHud(mc, event.getGuiGraphics());
    }

    // 0.25 s swap: on a weapon change the old current plate travels to the NEXT slot (up, small) while
    // the old next plate travels to the CURRENT slot (down, large). For a two-weapon station that is a
    // true exchange; the normal draw resumes when the animation ends.
    private static final long WEAPON_HUD_SWAP_NANOS = 250_000_000L;
    private static long weaponHudSwapStart;
    private static ResourceLocation weaponHudSwapFrom;
    private static ResourceLocation weaponHudSwapTo;
    private static int weaponHudFromCurX, weaponHudFromCurY, weaponHudFromCurW, weaponHudFromCurH;
    private static int weaponHudFromNextX, weaponHudFromNextY, weaponHudFromNextW, weaponHudFromNextH;
    private static int weaponHudLastVehicleId = -1;
    private static int weaponHudLastSlot = -1;
    private static int weaponHudLastSelected = -1;

    private static void drawWeaponHud(Minecraft mc, GuiGraphics gui) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null || seat.turretIndex() < 0) {
            return;
        }
        WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
        if (mount == null || mount.weapons().isEmpty()) {
            return;
        }
        List<WeaponDef> weapons = mount.weapons();
        int selected = vehicle.selectedWeaponIndex(mount.slotIndex(), weapons.size());
        ResourceLocation currentPlate = weapons.get(selected).textureSpec().hudTexture();
        if (currentPlate == null) {
            return; // this weapon has no HUD art; nothing to draw
        }
        int[] currentSize = weaponPlateSize(mc, currentPlate);
        if (currentSize == null) {
            return;
        }
        int currentW = currentSize[0];
        int currentH = currentSize[1];
        int margin = 12;
        int right = dialRightEdge(mc); // right-aligned with the speedometer dial
        // A single-weapon station still shows its plate; only multi-weapon stations get the smaller
        // "next weapon" preview above it.
        ResourceLocation nextPlate = weapons.size() > 1
                ? weapons.get((selected + 1) % weapons.size()).textureSpec().hudTexture() : null;
        int nextW = Math.max(1, Math.round(currentW * 0.7f));
        int nextH = Math.max(1, Math.round(currentH * 0.7f));
        boolean hasNext = weapons.size() > 1 && nextPlate != null;
        int nextY = margin;
        int currentY = nextY + (hasNext ? nextH : 0);

        // Context change (vehicle/seat) resets; a selected-index change while idle starts the swap.
        int vehicleId = vehicle.getId();
        if (vehicleId != weaponHudLastVehicleId || mount.slotIndex() != weaponHudLastSlot) {
            weaponHudSwapStart = 0;
            weaponHudLastVehicleId = vehicleId;
            weaponHudLastSlot = mount.slotIndex();
            weaponHudLastSelected = selected;
        } else if (weaponHudSwapStart == 0 && weaponHudLastSelected >= 0
                && weaponHudLastSelected != selected) {
            startWeaponHudSwap(mc, weapons, weaponHudLastSelected, right, margin);
            weaponHudLastSelected = selected;
        }

        long now = System.nanoTime();
        if (weaponHudSwapStart != 0) {
            long elapsed = now - weaponHudSwapStart;
            if (elapsed < WEAPON_HUD_SWAP_NANOS) {
                float p = Mth.clamp(elapsed / (float) WEAPON_HUD_SWAP_NANOS, 0.0f, 1.0f);
                float t = p * p * (3.0f - 2.0f * p);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                // Old current -> next slot (up, small); old next -> current slot (down, large).
                drawWeaponPlate(mc, gui, weaponHudSwapFrom,
                        lerp(weaponHudFromCurX, right - nextW, t),
                        lerp(weaponHudFromCurY, nextY, t),
                        lerp(weaponHudFromCurW, nextW, t),
                        lerp(weaponHudFromCurH, nextH, t));
                drawWeaponPlate(mc, gui, weaponHudSwapTo,
                        lerp(weaponHudFromNextX, right - currentW, t),
                        lerp(weaponHudFromNextY, currentY, t),
                        lerp(weaponHudFromNextW, currentW, t),
                        lerp(weaponHudFromNextH, currentH, t));
                RenderSystem.disableBlend();
                return;
            }
            weaponHudSwapStart = 0;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (hasNext) {
            drawWeaponPlate(mc, gui, nextPlate, right - nextW, nextY, nextW, nextH);
        }
        drawWeaponPlate(mc, gui, currentPlate, right - currentW, currentY, currentW, currentH);
        drawWeaponAmmo(mc, gui, vehicle, mount.slotIndex(), right, currentY + currentH);
        RenderSystem.disableBlend();
    }

    // Snapshot the old two-plate layout; the new layout is computed every frame from the new selection.
    private static void startWeaponHudSwap(Minecraft mc, List<WeaponDef> weapons, int oldSelected,
                                            int right, int margin) {
        if (oldSelected < 0 || oldSelected >= weapons.size()) {
            return;
        }
        ResourceLocation oldCurrent = weapons.get(oldSelected).textureSpec().hudTexture();
        ResourceLocation oldNext = weapons.get((oldSelected + 1) % weapons.size()).textureSpec().hudTexture();
        if (oldCurrent == null || oldNext == null) {
            return;
        }
        int[] oldCurrentSize = weaponPlateSize(mc, oldCurrent);
        if (oldCurrentSize == null) {
            return;
        }
        int oldCurrentW = oldCurrentSize[0];
        int oldCurrentH = oldCurrentSize[1];
        int oldNextW = Math.max(1, Math.round(oldCurrentW * 0.7f));
        int oldNextH = Math.max(1, Math.round(oldCurrentH * 0.7f));
        weaponHudSwapFrom = oldCurrent;
        weaponHudSwapTo = oldNext;
        weaponHudFromCurW = oldCurrentW;
        weaponHudFromCurH = oldCurrentH;
        weaponHudFromCurX = right - oldCurrentW;
        weaponHudFromCurY = margin + oldNextH;
        weaponHudFromNextW = oldNextW;
        weaponHudFromNextH = oldNextH;
        weaponHudFromNextX = right - oldNextW;
        weaponHudFromNextY = margin;
        weaponHudSwapStart = System.nanoTime();
    }

    private static int[] weaponPlateSize(Minecraft mc, ResourceLocation texture) {
        int[] nativeSize = screenCoverSize(mc, texture);
        if (nativeSize == null) {
            return null;
        }
        return new int[]{
                Math.max(1, Math.round(nativeSize[0] * 0.5f)),
                Math.max(1, Math.round(nativeSize[1] * 0.5f))
        };
    }

    private static int lerp(int from, int to, float t) {
        return Math.round(from + (to - from) * t);
    }

    // "loaded / reserve" under the CURRENT weapon plate. Magazine-fed: `2 / 38`; belt-fed: just `38`
    // (no magazine). Reserve > 9999 or creative: `INF` (the loaded number stays for magazine-fed).
    private static void drawWeaponAmmo(Minecraft mc, GuiGraphics gui, VehicleWheelEntity vehicle,
                                       int slotIndex, int right, int top) {
        VehicleWheelEntity.WeaponAmmo ammo = vehicle.weaponAmmo(slotIndex);
        if (ammo == null) {
            return;
        }
        String reserve = ammo.creative() || ammo.reserve() > 9999
                ? "INF" : Integer.toString(ammo.reserve());
        String text = ammo.belt() ? reserve : ammo.magazine() + " | " + reserve;
        gui.drawString(mc.font, text, right - mc.font.width(text), top + 2,
                0xFFB8E8FF, true);
    }

    private static void drawWeaponPlate(Minecraft mc, GuiGraphics gui, ResourceLocation texture,
                                        int x, int y, int width, int height) {
        int[] nativeSize = screenCoverSize(mc, texture);
        if (nativeSize == null) {
            return;
        }
        int texW = nativeSize[0];
        int texH = nativeSize[1];
        gui.blit(texture, x, y, width, height, 0.0f, 0.0f, texW, texH, texW, texH);
    }

    // First-person gunner sight housing / scope screen (`view.first-person offset.screen cover`).
    // The default layers are used normally, the optional zoom layers while RMB-zooming; either list can be
    // stretched full-screen or drawn at native PNG size (centred). LIST INDEX 0 IS THE TOP LAYER, so the
    // list is painted last-to-first. Drawn before the HUD reticles so the crosshair/centre dot stay on top.
    // No-op in third person or when the turret view has no cover.
    private static final Map<ResourceLocation, int[]> SCREEN_COVER_SIZES = new HashMap<>();

    private static void drawGunnerScreenCover(Minecraft mc, GuiGraphics gui, float partialTick) {
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        TurretView view = gunnerView(mc);
        ScreenCover cover = view == null ? null : view.screenCover();
        if (cover == null || cover.isEmpty()) {
            return;
        }
        List<ResourceLocation> baseTextures = cover.defaultTextures();
        List<ResourceLocation> zoomTextures = cover.zoomTextures();
        float zoomAlpha = zoomTextures.isEmpty() ? 0.0f : zoomTransitionSmooth(partialTick);
        if (baseTextures.isEmpty() && zoomAlpha <= 0.001f) {
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Default layers stay at full opacity; the zoom HUD fades in OVER them across the same 0.25 s
        // smoothstep as the FOV. A weapon with no default cover simply fades in from nothing.
        drawGunnerScreenCoverLayers(mc, gui, baseTextures, cover.stretch(), 1.0f, width, height);
        drawGunnerScreenCoverLayers(mc, gui, zoomTextures, cover.zoomStretch(), zoomAlpha, width, height);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    // Draw one screen-cover layer list (index 0 = TOP, so painted last-to-first) at the given alpha.
    private static void drawGunnerScreenCoverLayers(Minecraft mc, GuiGraphics gui, List<ResourceLocation> textures,
                                                    boolean stretch, float alpha, int width, int height) {
        if (textures.isEmpty() || alpha <= 0.001f) {
            return;
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, Mth.clamp(alpha, 0.0f, 1.0f));
        for (int i = textures.size() - 1; i >= 0; i--) {
            ResourceLocation texture = textures.get(i);
            int drawX = 0;
            int drawY = 0;
            int drawW = width;
            int drawH = height;
            if (!stretch) {
                int[] nativeSize = screenCoverSize(mc, texture);
                if (nativeSize != null) {
                    drawW = nativeSize[0];
                    drawH = nativeSize[1];
                    drawX = (width - drawW) / 2;
                    drawY = (height - drawH) / 2;
                }
            }
            // uWidth/textureWidth == width (and v likewise) => UV 0..1, so the full texture is drawn over
            // the quad regardless of its native resolution.
            gui.blit(texture, drawX, drawY, drawW, drawH, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
        }
    }

    // Native pixel size of a screen-cover PNG, cached. Used only when its stretch flag is false.
    private static int[] screenCoverSize(Minecraft mc, ResourceLocation texture) {
        int[] cached = SCREEN_COVER_SIZES.get(texture);
        if (cached != null) {
            return cached;
        }
        try (NativeImage image = NativeImage.read(mc.getResourceManager().open(texture))) {
            int[] size = {image.getWidth(), image.getHeight()};
            SCREEN_COVER_SIZES.put(texture, size);
            return size;
        } catch (IOException e) {
            HaloOmniMotive.LOGGER.error("Unable to read screen cover '{}' - {}", texture, e.getMessage());
            return null;
        }
    }

    // The centre-reticle texture for the weapon slot the local player is manning, or the mod's generic dot
    // when that part declares no `crosshair center dot`. Resolved through the same helper the projected
    // crosshair and the camera rigs use (SeatCameraAnchor.weaponPartFor), so "which part is this seat
    // operating" has exactly one definition.
    private static ResourceLocation gunnerCenterDot(Minecraft mc) {
        if (mc.player == null
                || !(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return GUNNER_CROSSHAIR;
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null) {
            return GUNNER_CROSSHAIR;
        }
        WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
        if (mount == null) {
            return GUNNER_CROSSHAIR;
        }
        WeaponEntry entry = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()));
        // The `crosshair` OBJECT carries its own `center dot` (that is where the reticle data lives now); the
        // separate `crosshair center dot` field stays supported for parts that only declare that one.
        if (entry.crosshairDef() != null && entry.crosshairDef().hasCenterDot()) {
            return entry.crosshairDef().centerDot();
        }
        ResourceLocation dot = entry.crosshairCenterDot();
        return dot != null ? dot : GUNNER_CROSSHAIR;
    }

    // Drop the vanilla centre crosshair while the local player mans a turret: the gunner reticle HUD
    // draws the mod's centre reticle instead, and the two overlapping in first person would look wrong.
    @SubscribeEvent
    static void onVanillaCrosshairLayer(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            return;
        }
        if (playerIsGunner(Minecraft.getInstance())) {
            event.setCanceled(true);
        }
    }

    // `view.first-person offset.hide inventory`: suppress the player inventory HUD (hotbar, XP bar/level,
    // selected item name) while the local gunner is in first person. Third person / non-gunners keep it.
    @SubscribeEvent
    static void onVanillaInventoryLayer(RenderGuiLayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        TurretView view = gunnerView(mc);
        if (view == null || !view.hideInventory()) {
            return;
        }
        ResourceLocation name = event.getName();
        if (name.equals(VanillaGuiLayers.HOTBAR)
                || name.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                || name.equals(VanillaGuiLayers.SELECTED_ITEM_NAME)) {
            event.setCanceled(true);
        }
    }

    // `view.first-person offset.hide hand`: no first-person hand / held item while manning the turret.
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        TurretView view = gunnerView(mc);
        if (view != null && view.hideHand()) {
            event.setCanceled(true);
        }
    }

    private static boolean playerIsGunner(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle
                && vehicle.turretIndexOf(mc.player) >= 0;
    }

    // The equipped turret view the local player is manning, or null. `gunnerView` is the general form
    // (hides hand/inventory, screen cover); `gunnerZoomView` additionally requires canZoom + a distance.
    private static TurretView gunnerView(Minecraft mc) {
        if (mc.player == null) {
            return null;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return null;
        }
        if (vehicle.turretIndexOf(mc.player) < 0) {
            return null;
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null) {
            return null;
        }
        WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
        if (mount == null) {
            return null;
        }
        int selected = vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size());
        return mount.entry(selected).view();
    }

    // The zoomable turret view for the local gunner (equipped part `view` with canZoom + a zoom
    // distance), or null. Right-click "aim down sight" is only offered when this is present.
    private static TurretView gunnerZoomView(Minecraft mc) {
        TurretView view = gunnerView(mc);
        if (view == null || !view.canZoom() || view.zoomDistance() <= 0.0) {
            return null;
        }
        return view;
    }

    // Per-tick RMB zoom state: while a zoomable gunner holds right-click the camera is forced to first
    // person (so it also zooms in from third person), and the FOV eases from base to base/zoomDistance
    // over 0.25 s. On release it eases back and the camera type is restored after the fade completes.
    private static void updateGunnerZoom(Minecraft mc) {
        TurretView activeView = gunnerZoomView(mc);
        boolean active = mc.options.keyUse.isDown() && activeView != null;
        if (active) {
            if (!gunnerZoomWasActive) {
                if (gunnerZoomSavedType == null) {
                    gunnerZoomSavedType = mc.options.getCameraType();
                }
                playZoomSound(mc, activeView, true);
            }
            if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        } else if (gunnerZoomWasActive) {
            // Restore the camera type only after the zoom-out fade (below), so third person does not pop
            // back while the FOV is still 1/zoomDistance of the way in.
            playZoomSound(mc, gunnerZoomView(mc), false);
        }
        // 0.25 s at 20 tps = 5 ticks; the FOV code interpolates between prev/current with the frame's
        // partial tick, so the 20 Hz step does not show.
        gunnerZoomProgressPrev = gunnerZoomProgress;
        float step = 1.0f / ZOOM_TRANSITION_TICKS;
        if (active) {
            gunnerZoomProgress = Math.min(1.0f, gunnerZoomProgress + step);
        } else {
            gunnerZoomProgress = Math.max(0.0f, gunnerZoomProgress - step);
        }
        if (!active && gunnerZoomProgress <= 0.0f && gunnerZoomSavedType != null) {
            mc.options.setCameraType(gunnerZoomSavedType);
            gunnerZoomSavedType = null;
        }
        if (!active) {
            scopeRawAimDirection = null; // leaving the scope: the camera and the centre dot are the same again
        }
        gunnerZoomWasActive = active;
    }

    // Smoothstep of the linear 0..1 zoom progress: an ease-in/out 0.25 s transition.
    private static float smoothZoomProgress(float progress) {
        float p = Mth.clamp(progress, 0.0f, 1.0f);
        return p * p * (3.0f - 2.0f * p);
    }

    // The effective FOV divisor during the transition: 1 = no zoom, view.zoomDistance = fully scoped.
    // `partialTick` interpolates between the previous/current 20 Hz progress so the FOV changes per frame.
    public static double zoomFovDivisor(TurretView view, float partialTick) {
        if (view == null) {
            return 1.0;
        }
        float smooth = zoomTransitionSmooth(partialTick);
        return 1.0 + (view.zoomDistance() - 1.0) * smooth;
    }

    // Smoothed 0..1 zoom transition at a frame partial tick; also drives the zoom-HUD fade-in.
    private static float zoomTransitionSmooth(float partialTick) {
        float p = Mth.lerp(Mth.clamp(partialTick, 0.0f, 1.0f),
                gunnerZoomProgressPrev, gunnerZoomProgress);
        return smoothZoomProgress(p);
    }

    // Weapon switch key (V): only a gunner whose station carries more than one weapon spec sends the
    // request; the server cycles the synced selection and the HUD/firing read it back.
    private static void updateWeaponSwitch(Minecraft mc) {
        if (switchWeaponKey == null || mc.screen != null) {
            return;
        }
        while (switchWeaponKey.consumeClick()) {
            if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
                continue;
            }
            SeatDef seat = vehicle.seatDefOf(mc.player);
            if (seat == null || seat.turretIndex() < 0) {
                continue;
            }
            WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
            if (mount != null && mount.weapons().size() > 1) {
                PacketDistributor.sendToServer(new SwitchWeaponPayload());
            }
        }
    }

    // Play the view's zoomin/zoomout one-shot at the local player. Pack audio is not in sounds.json, so
    // this uses PackSoundInstance (resolve() builds the Sound from the .ogg itself).
    private static void playZoomSound(Minecraft mc, TurretView view, boolean zoomIn) {
        if (mc.player == null || view == null || view.zoomSound() == null) {
            return;
        }
        ZoomSound sound = view.zoomSound();
        ResourceLocation raw = zoomIn ? sound.zoomIn() : sound.zoomOut();
        if (raw == null) {
            return;
        }
        String filePath = raw.getPath();
        if (!filePath.startsWith("sounds/")) {
            filePath = "sounds/" + filePath;
        }
        if (!filePath.endsWith(".ogg")) {
            filePath = filePath + ".ogg";
        }
        ResourceLocation file = raw.withPath(filePath);
        if (mc.getResourceManager().getResource(file).isEmpty()) {
            HaloOmniMotive.LOGGER.error("Missing zoom sound '{}'", file);
            return;
        }
        String idPath = raw.getPath();
        if (idPath.startsWith("sounds/")) {
            idPath = idPath.substring("sounds/".length());
        }
        if (idPath.endsWith(".ogg")) {
            idPath = idPath.substring(0, idPath.length() - ".ogg".length());
        }
        Vec3 at = mc.player.getEyePosition();
        mc.getSoundManager().play(new PackSoundInstance(raw.withPath(idPath), raw,
                at.x, at.y, at.z, sound.volume(), 1.0f));
    }

    // Send the gunner's current ACTUAL centre-crosshair aim (world point under the real eye for this
    // camera mode) to the server every tick while it mans a muzzle-rig turret. `muzzle` is the exact
    // world barrel tip the server will spawn from; the projected crosshair uses this same last-sent point
    // (not a newer per-frame one) so a moving vehicle does not show a one-tick-old shot as a miss.
    // Last muzzle/target sent to the server; used to skip redundant aim packets (only resend when they
    // actually moved, or while firing / every so often as a heartbeat).
    private static Vec3 lastAimMuzzle;
    private static Vec3 lastAimTarget;
    private static Vec3 lastAimDir;

    // The muzzle the server is currently firing from (the last packet it can have received). Null until
    // the first aim packet / for a non-gunner.
    public static Vec3 lastSentAimMuzzle() {
        return lastAimMuzzle;
    }

    private static void updateGunnerAim(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            lastAimMuzzle = null;
            lastAimTarget = null;
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            lastAimMuzzle = null;
            lastAimTarget = null;
            return;
        }
        int turretIndex = vehicle.turretIndexOf(mc.player);
        if (turretIndex < 0) {
            lastAimMuzzle = null;
            lastAimTarget = null;
            return;
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        if (seat == null) {
            lastAimMuzzle = null;
            lastAimTarget = null;
            return;
        }
        WeaponMount mount = SeatCameraAnchor.weaponMountFor(vehicle, seat.turretIndex());
        if (mount == null || mount.weapons().isEmpty()) {
            lastAimMuzzle = null; // only muzzle-rig weapons use the zeroed aim
            lastAimTarget = null;
            return;
        }
        WeaponEntry entry = mount.entry(vehicle.selectedWeaponIndex(mount.slotIndex(), mount.weapons().size()));
        if (entry.muzzle() == null || entry.muzzle().cameraOffset() == null) {
            lastAimMuzzle = null;
            lastAimTarget = null;
            return;
        }
        double maxDist = entry.weapon().range() > 0.0 ? entry.weapon().range() : 256.0;
        // The FIXED centre crosshair target: the first surface under the camera/eye request, NOT under the
        // barrel's current (possibly still-slewing) aim. The server zeroes the barrel to this point with
        // gravity + platform compensation, so the projected reticle stays at screen centre and the round
        // actually lands there.
        Vec3 request = GunnerCrosshair.aimDirection(mc);
        Vec3 eye = GunnerCrosshair.actualAimOrigin(mc, vehicle, mc.player, 0.0f);
        Vec3 target = GunnerCrosshair.surfaceTarget(mc.level, mc.player, eye, request, maxDist);
        // True barrel tip from the TURRET origin (mount bone pivot), not the gunner seat.
        Vec3 muzzle = SeatCameraAnchor.muzzleWorld(vehicle, seat.turretIndex(), entry.muzzle(), 0.0f);
        if (muzzle == null) {
            return;
        }
        // Resend only when the aim actually moved (>0.25 m) or while firing, plus a 10 Hz heartbeat so a
        // fresh seat always reaches the server quickly. (surfaceTarget is a short bounded ray now, so the
        // per-tick recompute is cheap; this just trims the packet stream.)
        // Resend when the barrel or its zeroed target moved (>0.25 m), when the REQUESTED direction moved
        // (the turret must keep traversing toward it even once the barrel is pinned at a limit), or while
        // firing, plus a 10 Hz heartbeat so a fresh seat reaches the server quickly. (surfaceTarget is a
        // short bounded ray now, so the per-tick recompute is cheap; this just trims the packet stream.)
        boolean firing = mc.options.keyAttack.isDown();
        boolean moved = lastAimTarget == null || lastAimMuzzle == null || lastAimDir == null
                || lastAimTarget.distanceToSqr(target) > 0.25 * 0.25
                || lastAimMuzzle.distanceToSqr(muzzle) > 0.25 * 0.25
                || lastAimDir.distanceToSqr(request) > 1.0e-4;
        boolean heartbeat = mc.level.getGameTime() % 10 == 0;
        if (!(firing || moved || heartbeat)) {
            return;
        }
        lastAimMuzzle = muzzle;
        lastAimTarget = target;
        lastAimDir = request;
        PacketDistributor.sendToServer(new GunnerAimPayload(muzzle, target, request));
    }

    private static boolean cameraWasFollowing; // whether the velocity-follow was active last tick
    private static KeyMapping dismountKey;     // hold J for 3s to dismount
    private static int dismountHoldTicks;
    private static KeyMapping switchSeatKey;   // press X to move to the next free seat
    private static KeyMapping switchWeaponKey; // press V to cycle the manned station's weapon list
    private static boolean fireKeyWasDown;     // last sent LEFT-mouse hold state (edge -> VehicleFirePayload)

    // First-person tilt of a rider's view with the vehicle (advanced first-person): the camera banks
    // with the vehicle's visual roll and pitches with its visual pitch. Positive visualPitch = nose up
    // (so the view tilts up = -pitch on the down-positive camera xRot); visualRoll = lean (view banks).
    // The pitch sign is the one that may need flipping; the roll's negative sign is required by the camera
    // quaternion (see below).
    //
    // The ROLL gets half the chassis lean: a full 1.0 made the world swing too hard when cornering, so the
    // horizon banks at half the vehicle's angle. Camera.setRotation feeds the roll into
    // Quaternionf.rotationYXZ(..., -roll), so a POSITIVE event roll banks the view OPPOSITE to the model's
    // Z(+visualRoll): the sign must be NEGATIVE for the view to lean WITH the body. Third person has its
    // own, independent pair in CameraMixin (TP_TILT_* = -0.25) and is deliberately left alone.
    private static final float FP_TILT_PITCH = -1.0f;
    private static final float FP_TILT_ROLL = -0.5f;

    // Gunner RMB "aim down sight": right-click (keyUse) is otherwise unused for gunners (interactions
    // are blocked by the input mixins), so holding it while in a zoomable turret (part view canZoom)
    // snaps the camera to first person and snaps the FOV to base / zoomDistance (no animation). On
    // release the camera returns to the type that was active before the press.
    private static boolean gunnerZoomWasActive;           // RMB zoom held last tick
    // 0.25 s transition: 5 client ticks at 20 tps, then smoothstepped and interpolated per frame.
    private static final int ZOOM_TRANSITION_TICKS = 5;
    private static float gunnerZoomProgress;              // linear 0..1, current tick
    private static float gunnerZoomProgressPrev;          // linear 0..1, previous tick
    private static CameraType gunnerZoomSavedType;        // camera type to restore on release (null = none)
    // World-space aim direction captured from the camera BEFORE the scoped camera is slaved to the impact
    // point. This is the player's actual traverse request; the on-screen centre dot follows it while the
    // camera itself follows the projected crosshair.
    private static Vec3 scopeRawAimDirection;

    public static boolean isGunnerZoomActive() {
        return gunnerZoomWasActive;
    }

    // 16:9 screen coefficient. Zoom sensitivity is scaled by coefficient / zoomDistance, so the
    // SCREEN-SPACE distance per mouse count stays the same at every zoom level (FOV = base / zoomDistance;
    // the 1.778 is the 16:9 reference gain, i.e. zoomDistance 1.778 == the unzoomed feel).
    private static final double ZOOM_SENSITIVITY_SCREEN_COEFFICIENT = 1.778;

    @SubscribeEvent
    static void onCalculatePlayerTurn(CalculatePlayerTurnEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !playerIsGunner(mc)) {
            return;
        }
        TurretView view = gunnerZoomView(mc);
        if (view == null || !view.canZoom() || view.zoomDistance() <= 0.0) {
            return;
        }
        float smooth = smoothZoomProgress(gunnerZoomProgress);
        if (smooth <= 0.0001f) {
            return;
        }
        double divisor = 1.0 + (view.zoomDistance() - 1.0) * smooth;
        double factor = ZOOM_SENSITIVITY_SCREEN_COEFFICIENT / divisor;
        event.setMouseSensitivity(event.getMouseSensitivity() * factor);
    }

    public static Vec3 scopeRawAimDirection() {
        return scopeRawAimDirection;
    }

    // The vertical FOV (degrees) the gunner's projected crosshair must project with, refreshed EVERY FRAME
    // from the game's own `fov` option (see refreshFrameFov). It used to be written only by onComputeFov, and
    // that handler turned out never to run in game: 72 sampled frames reported this value pinned at 70.0 while
    // the option went 30..110, so the reticle projected at a fixed 70 degrees for ever. That is precisely the
    // reported symptom - the marker lines up at FOV 70, sits OUTSIDE the impact at 120 and INSIDE it at 30.
    public static double currentFrameFov = 70.0;

    // The world pass's ACTUAL projection matrix, captured at AFTER_WEATHER. The option FOV + our own
    // modifiers is not enough for screen-space overlays pinned to world points: vanilla dynamic FOV
    // (sprinting), other mods' ComputeFov changes, etc. make the real projection differ, and the overlay
    // then drifts away from the model toward the screen edges. The light blooms use this matrix.
    public static final Matrix4f worldProjection = new Matrix4f();

    // Recompute `currentFrameFov` from what the game is actually configured to render with, applying the mod's
    // own modifiers (gunner RMB zoom, driver speed FOV) exactly as onComputeFov does. Called once per frame
    // while the HUD is drawn, so the projected reticle and the rendered world always share one field of view.
    public static void refreshFrameFov(Minecraft mc) {
        if (mc == null) {
            return;
        }
        double fov = mc.options.fov().get();
        if (mc.player != null && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle) {
            if (playerIsGunner(mc)) {
                TurretView view = gunnerZoomView(mc);
                if (view != null && (gunnerZoomWasActive || gunnerZoomProgress > 0.001f)) {
                    float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
                    fov = fov / zoomFovDivisor(view, partialTick);
                }
            } else if (vehicle.getControllingPassenger() == mc.player) {
                double ratio = Mth.clamp(vehicle.getDisplaySpeed() / (vehicle.getMaxSpeedKmh() / 3.6), 0.0, 1.0);
                fov += ratio * 30.0;
            }
        }
        currentFrameFov = fov;
    }

    @SubscribeEvent
    static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        // Guard against double registration: if this ever fires twice (e.g. the event reaching both
        // the mod and game buses in some version), a second KeyMapping with the same name would make
        // the game write a duplicate key line to options.txt - and FML's early display window parses
        // options.txt with Collectors.toMap, which throws IllegalStateException on the duplicate and
        // crashes the game before any mod loads (DisplayWindow.initialize).
        if (dismountKey != null)
            return;
        dismountKey = new KeyMapping("key.haloomnimotive.dismount", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.movement");
        event.register(dismountKey);
        switchSeatKey = new KeyMapping("key.haloomnimotive.switch_seat", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.movement");
        event.register(switchSeatKey);
        switchWeaponKey = new KeyMapping("key.haloomnimotive.switch_weapon", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.movement");
        event.register(switchWeaponKey);
    }

    // --- Speed stabiliser key (docs/new-physics.md §12) ------------------------------------------------
    // The RAW sneak key, sent to the server. Vanilla CONSUMES the sneak flag while riding
    // (LocalPlayer.rideTick clears input.shiftKeyDown, and the server's Player.rideTick clears the shared
    // flag), so neither isShiftKeyDown() nor ServerboundPlayerInputPacket can carry a HELD sneak - the
    // assist read "not held" a tick into every press and never engaged. `Options.keyShift.isDown()` is the
    // physical key and is untouched by that, so the client owns the state and mirrors it to the server.
    //
    // Runs BEFORE the level tick (Pre), so the driver's own prediction uses the key on the same tick the
    // server will; the packet is only sent when the bit actually changes (or when the ride changes, which
    // is what re-syncs it after mounting).
    private static boolean cruiseKeySent;        // last bit sent
    private static int cruiseKeySentVehicle = -1; // last vehicle id sent for

    @SubscribeEvent
    static void onClientTickEarly(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            cruiseKeySentVehicle = -1;
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)
                || vehicle.getControllingPassenger() != mc.player) {
            cruiseKeySentVehicle = -1; // not driving: the next mount resends
            return;
        }
        boolean held = mc.options.keyShift.isDown();
        vehicle.setCruiseKey(held); // local prediction
        if (held != cruiseKeySent || vehicle.getId() != cruiseKeySentVehicle) {
            cruiseKeySent = held;
            cruiseKeySentVehicle = vehicle.getId();
            PacketDistributor.sendToServer(new VehicleActionPayload(vehicle.getId(),
                    VehicleActionPayload.CRUISE, held ? "1" : "0"));
        }
    }

    // The driver's camera follows the vehicle's velocity direction above 15 km/h. The mouse input
    // becomes a free-look offset (view still rotates with the velocity), and after ~1s of no mouse
    // input the view smoothly re-centers onto the velocity direction. Below 15 km/h / parked = free
    // look, and the follow re-baselines when it starts again.
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        updateFireState(mc);
        updateGunnerZoom(mc);
        updateWeaponSwitch(mc);
        updateGunnerAim(mc);
        // A seat's `vision` (default view + smooth time): switches the camera on mount / dismount / seat
        // change and runs the pose blend. Before the riding early-out below, so a dismount still restores.
        VehicleVision.tick(mc);
        // Rider player animations (get in / get out / idle / steering). Runs for EVERY player in view, so it
        // must not sit after the "are we riding?" early-out below.
        RiderAnimations.tick(mc);
        // Engine audio runs for EVERY vehicle in view, not just the one being ridden, so it sits before
        // the "are we riding?" early-out below. Same for the chassis one-shots (impacts, landings, tire
        // squeal), which must be heard from the ground as well as from the driver's seat.
        EngineSoundManager.tick(mc.player);
        VehicleSoundManager.tick(mc.player);
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            cameraWasFollowing = false; // dismounted: reset so the next mount re-baselines
            dismountHoldTicks = 0;
            return;
        }
        // X: move to the next free seat (driver and passengers alike - e.g. a passenger takes over the
        // driver seat after the driver left). The server re-binds and syncs the new seating.
        if (switchSeatKey != null && switchSeatKey.consumeClick()) {
            PacketDistributor.sendToServer(new SwitchSeatPayload());
        }
        if (vehicle.getControllingPassenger() != mc.player) {
            // A passenger (Shift-dismount is blocked for every rider) still holds J to get out; it
            // just doesn't see the HUD / follow-camera (those belong to the driver).
            updateDismountHold(mc);
            // A yaw-constrained seat (e.g. a rear hitch) only lets the rider look within its arc; clamp
            // the local view here so it never points through the vehicle. The server clamps too.
            if (vehicle.seatRestrictsYaw(mc.player)) {
                mc.player.setYRot(vehicle.clampRiderYaw(mc.player, mc.player.getYRot()));
            }
            applyAdvancedCameraAnchor(vehicle, mc);
            return;
        }
        updateDismountHold(mc);
        // A stabilised turret sight must not be dragged around by the velocity-follow driver camera.
        // (The m808's only seat is both driver and gunner, so this is the branch that used to make the
        // sight swing with the hull's travel direction above 15 km/h.)
        boolean stabilized = SeatCameraAnchor.isStabilized(vehicle, mc.player);
        // Halo-style look steering ("steer with view"): the view is the steering aim, so it must stay
        // exactly where the player's mouse put it - no velocity-follow, which would drag the aim back
        // onto the travel direction (the exact opposite of what look steering wants).
        boolean following = !stabilized && !vehicle.isSteerWithView() && vehicle.getDisplaySpeed() > 15.0 / 3.6;
        if (following && !cameraWasFollowing) {
            vehicle.resetDriverCamera(); // avoid a stale-baseline jump when the follow starts
        }
        cameraWasFollowing = following;
        if (following) {
            mc.player.setYRot(vehicle.updateDriverCamera(mc.player.getYRot(), mc.player.getXRot()));
        }
        applyAdvancedCameraAnchor(vehicle, mc);
    }

    // Advanced first-person camera anchor (no mixin): Camera.setup derives the first-person position from
    // the local player's eye each frame, so set the player's feet to put that eye exactly on the seat's
    // "advanced first-person offset" anchor; vanilla's xo->x partial-tick lerp then smooths between
    // consecutive anchors as the vehicle moves (positionRider re-seats the player mid-tick, but no frame
    // ever renders it - we override after the tick, before the frame). The view tilts with the vehicle in
    // onComputeCameraAngles. Third person is handled by the Camera mixin's advanced chase cam instead.
    private static void applyAdvancedCameraAnchor(VehicleWheelEntity vehicle, Minecraft mc) {
        if (!mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        // Gunner/turret view anchor (turret-local rig) when the turret part provides one; otherwise the
        // plain vehicle-local "advanced first-person offset" anchor (e.g. the driver cockpit).
        Vec3 eye = SeatCameraAnchor.firstPersonWorld(vehicle, mc.player, 0.0f);
        if (eye == null) {
            eye = vehicle.firstPersonCameraAnchor(mc.player);
        }
        if (eye == null) {
            return;
        }
        double feetY = eye.y - mc.player.getEyeHeight();
        mc.player.setPos(eye.x, feetY, eye.z);
    }

    // Turret fire trigger: while the local player rides a vehicle in a weapon seat (turretIndexOf >= 0),
    // holding the fire key sends one start/stop packet per press/release edge; the server-authoritative
    // weapon tick (VehicleWheelEntity.updateWeapons) then fires at the data-driven rate while held. Not
    // in a gunner seat (or not riding) the key is treated as released, so a dismount / seat switch while
    // holding cannot leave the gun "stuck" firing on the server.
    private static void updateFireState(Minecraft mc) {
        // Fire is hard-bound to the LEFT mouse button, read RAW (not via a KeyMapping - its saved
        // options.txt binding would override a default change). The vanilla left-click is consumed by
        // MinecraftVehicleInputMixin while seated, so this is the only action the button drives.
        boolean down = mc.player != null && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle
                && vehicle.turretIndexOf(mc.player) >= 0
                && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down != fireKeyWasDown) {
            fireKeyWasDown = down;
            PacketDistributor.sendToServer(new VehicleFirePayload(down));
        }
    }

    // Hold J for half a second (DISMOUNT_HOLD_TICKS) to dismount (Shift-dismount is blocked by
    // VehicleWheelEntity.removePassenger for every rider). Runs for the driver AND any passenger, since
    // passengers can't get out any other way. 2026-12-29 user: "下车从1秒改为0.5秒".
    private static final int DISMOUNT_HOLD_TICKS = 10; // 0.5 s at 20 tps

    private static void updateDismountHold(Minecraft mc) {
        // The get-out clip IS the dismount: while it runs, the request is already in flight (RiderAnimations
        // sends the packet on the clip's last frame). A held J must not start a SECOND countdown - it used to
        // re-arm `beginGetOut` every second, which restarted the clip from its first frame and pushed the actual
        // dismount back for as long as the key was held.
        if (mc.player != null && RiderAnimations.isGettingOut(mc.player)) {
            dismountHoldTicks = 0;
            return;
        }
        if (dismountKey != null && dismountKey.isDown()) {
            dismountHoldTicks++;
            if (dismountHoldTicks >= DISMOUNT_HOLD_TICKS) {
                dismountHoldTicks = 0;
                // A seat's `animation.get out` plays FIRST, and the dismount packet is sent by RiderAnimations
                // when that clip ends (so the rider visibly climbs out instead of popping onto the ground).
                if (!RiderAnimations.beginGetOut(mc.player)) {
                    PacketDistributor.sendToServer(new DismountVehiclePayload());
                }
            } else {
                // Item-bar hint: 长按 {bound key} 离开 {remaining seconds}
                double remaining = DISMOUNT_HOLD_TICKS / 20.0 - dismountHoldTicks / 20.0;
                mc.gui.setOverlayMessage(
                        Component.translatable("haloomnimotive.dismount.hint",
                                dismountKey.getTranslatedKeyMessage(),
                                String.format(Locale.ROOT, "%.1f", remaining)),
                        false);
            }
        } else {
            dismountHoldTicks = 0;
        }
    }

    // First-person view tilt + damage camera kick while riding.
    // - Advanced first-person: in first person a rider's view pitches/rolls WITH the vehicle (bolted to
    //   the chassis rather than a level floating head), so hills and leans are felt. Applies to the
    //   driver and passengers alike.
    // - Damage kick (driver only): when the vehicle takes damage the view smoothly rotates to a random
    //   offset and back (sin-curve, see VehicleWheelEntity.getKickOffsetYaw/Pitch).
    @SubscribeEvent
    static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        if (mc.options.getCameraType().isFirstPerson()) {
            // A stabilised sight stays level in world space: never inherit the chassis pitch/roll.
            boolean stabilized = SeatCameraAnchor.isStabilized(vehicle, mc.player);
            // CAMERA tilt, not the raw visual one: a tip-over spins the hull a full 360 degrees, and the
            // view must not go with it (the camera levels out and eases back afterwards).
            float pitch = vehicle.getCameraPitch((float) event.getPartialTick());
            float roll = vehicle.getCameraRoll((float) event.getPartialTick());
            if (!stabilized && (pitch != 0.0f || roll != 0.0f)) {
                event.setPitch(event.getPitch() + FP_TILT_PITCH * pitch);
                event.setRoll(event.getRoll() + FP_TILT_ROLL * roll);
            }
        }
        // Damage kick applies to the DRIVER only. A stabilised sight filters it out as well: the sight
        // must not shake with the hull, or the stabilizer would only be cosmetic.
        double pt = event.getPartialTick();
        boolean stabilized = SeatCameraAnchor.isStabilized(vehicle, mc.player);
        if (!stabilized && vehicle.getControllingPassenger() == mc.player) {
            // Partial tick is REQUIRED here, not optional: the kick advances once per tick (20 Hz) while this
            // event runs once per FRAME, so the stepped value reads as a 20 Hz staircase against an otherwise
            // smooth frame - the choppiness this fixes.
            double ky = vehicle.getKickOffsetYaw(pt);
            double kp = vehicle.getKickOffsetPitch(pt);
            double kr = vehicle.getKickOffsetRoll(pt);
            if (ky != 0.0 || kp != 0.0 || kr != 0.0) {
                event.setYaw((float) (event.getYaw() + ky));
                event.setPitch((float) (event.getPitch() + kp));
                event.setRoll((float) (event.getRoll() + kr)); // tilt the view too
            }
        }

        // Capture the player's raw traverse request from the camera angles. The camera is NOT moved again
        // below: the fixed centre crosshair is the aim. `GunnerCrosshair.aimDirection` and the centre dot
        // use this; the projected crosshair is an off-centre impact indicator while the turret slews.
        if (gunnerZoomWasActive && mc.options.getCameraType().isFirstPerson()) {
            scopeRawAimDirection = Vec3.directionFromRotation(event.getPitch(), event.getYaw());
        } else {
            scopeRawAimDirection = null;
        }

        // SCOPED: the camera stays on the player's FIXED centre crosshair. Earlier builds slaved the camera
        // to the projected impact point (`GunnerCrosshair.impactPoint`) so the ballistic marker sat at
        // screen centre - that made the whole view wander with the turret and the shell's landing point.
        // That binding is intentionally gone: the fixed centre ray is the aim now, while the projected
        // crosshair remains an off-centre impact indicator as the turret slews toward it.
    }

    // FOV modifiers: gunners ease their FOV to base / zoomDistance while RMB-zoom is active (the camera
    // is forced first-person by updateGunnerZoom, so this works from third person too); drivers scale
    // FOV with speed (+0 at rest .. +30 at max speed). Off the vehicle (or any other state) the event is
    // untouched, so the original FOV is restored naturally.
    //
    // ⚠️ This handler only MODIFIES the frame's field of view. It must NOT be the source of
    // `currentFrameFov` for the projected reticle: measured in game, this method never ran at all (72 sampled
    // frames reported `tracked=70.0` while the game's FOV option went 30..110), so the reticle projected with
    // the initialiser - 70 - for ever. That is exactly the reported behaviour: the marker lines up at FOV 70,
    // sits OUTSIDE the impact at 120 and INSIDE it at 30. The reticle now derives its field of view per frame
    // from the game's own `fov` option instead (see currentFrameFov).
    @SubscribeEvent
    static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        double fov = event.getFOV();
        if (mc.player != null && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle) {
            if (playerIsGunner(mc)) {
                // Gunner RMB zoom: ease to base / zoomDistance over 0.25 s (see updateGunnerZoom). Gunners
                // never get the driver's speed FOV.
                TurretView view = gunnerZoomView(mc);
                if (view != null && (gunnerZoomWasActive || gunnerZoomProgress > 0.001f)) {
                    fov = fov / zoomFovDivisor(view, (float) event.getPartialTick());
                }
            } else if (vehicle.getControllingPassenger() == mc.player
                    && !SeatCameraAnchor.isStabilized(vehicle, mc.player)) {
                // Driver speed FOV: +0 at rest .. +30 at max speed. A stabilised turret sight never
                // takes this (the gunner branch above already excludes it; this also covers a chassis
                // whose stabilised sight / driver share a seat).
                double ratio = Mth.clamp(vehicle.getDisplaySpeed() / (vehicle.getMaxSpeedKmh() / 3.6), 0.0, 1.0);
                fov += ratio * 30.0;
            }
        }
        event.setFOV(fov);
    }

    // The F3+B wireframe's X-RAY render type, now used ONLY for the vehicle the LOCAL PLAYER IS
    // RIDING (user, 十一改: "当玩家在这个载具上时要覆盖在最上面"): no depth test, so its hull, probes
    // and CG stay readable through the body while driving. Every other vehicle draws with the
    // depth-tested twin below instead.
    private static final RenderType OBB_LINES = RenderType.create("haloomnimotive_obb_lines",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.empty()))
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // The depth-tested twin of OBB_LINES (user, 十一改: "开F3+B时，OBB 碰撞箱、探测点、重心也要和
    // 线框一样不要覆盖在最上面"): every vehicle the player is NOT riding draws its debug wireframe
    // with a normal LEQUAL depth test, so terrain, walls and other hulls correctly hide it - exactly
    // the rule the studio outline strips follow. No depth WRITE (it can never occlude anything
    // drawn after it), and VIEW_OFFSET_Z_LAYERING keeps the on-surface lines from z-fighting the
    // model they coincide with.
    private static final RenderType OBB_LINES_DEPTH = RenderType.create("haloomnimotive_obb_lines_depth",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.empty()))
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // The studio area outline's render type: flat translucent COLOURED QUADS - a genuinely wide
    // painted strip on the ground. Depth-TESTED (so terrain and vehicles correctly hide the
    // strips, exactly like Create's area outlines) but never WRITING depth, and submitted FIRST
    // inside the AFTER_WEATHER pass (drawStudioAreaOutlines, called before the F3+B block), so
    // the x-ray wireframes always paint over it. (The old version reused the x-ray OBB_LINES type: no
    // depth test made the outline draw through everything above it, including the F3+B OBB boxes
    // and probe crosses - user: "这个线为什么会遮挡他上方的东西，包括f3+b里面的obb碰撞箱和
    // 探测点之类的".)
    private static final RenderType OBB_QUADS = RenderType.create("haloomnimotive_obb_quads",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // F3+B (debug entity hitboxes): draw every rendered vehicle's authored OBB hulls as yellow
    // wireframes alongside the vanilla (axis-aligned, white) hitbox. Vanilla's own hitbox pass can
    // only draw AABBs in the entity's local frame, so the oriented boxes get their own pass at the
    // AFTER_WEATHER stage - on the main framebuffer in both graphics modes.
    //
    // The boxes are REBUILT at render time from the entity's INTERPOLATED pose (xOld->x, yRotO->yRot,
    // prev->current tilt - exactly what the entity renderer draws with). Reusing the tick-granular
    // collision boxes instead made the wireframe step at 20 Hz against the smoothly-rendered model,
    // which read as stutter/flicker while the vehicle moved. The interpolated overlay is display-only:
    // collision and hit tests keep using the authoritative per-tick boxes.
    //
    // NOTE: the event's pose stack carries the camera ROTATION only (vanilla passes camera coords
    // separately everywhere, e.g. renderHitOutline), so the world-space corners need an explicit
    // -cameraPos translation to land on the vehicle.
    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        // Capture this frame's real world projection BEFORE the debug-box early-outs: the HUD light
        // blooms project through it later in the same frame.
        worldProjection.set(event.getProjectionMatrix());
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // ALWAYS on (independent of F3+B): the studio area outline strips. Drawn and FLUSHED first,
        // inside THIS handler - no reliance on event stage or listener order (user, 2026-12-29:
        // "OBB 碰撞箱、探测点、重心永远画在线框上面，不再被盖这点没实现" with the separate
        // AFTER_PARTICLES stage) - so whatever the F3+B block below submits paints strictly after.
        drawStudioAreaOutlines(mc, event);
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z); // event pose = camera rotation only -> world space
        // The debug wireframe batch is picked PER VEHICLE inside the loop: x-ray (always on top)
        // only for the vehicle the local player is riding, depth-tested for everyone else.
        VertexConsumer buffer = null;
        Entity ridingEntity = mc.player == null ? null : mc.player.getVehicle();
        PoseStack.Pose pose = poseStack.last();
        boolean drew = false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof VehicleWheelEntity vehicle) || vehicle.getResolvedVehicle() == null) {
                continue;
            }
            // Interpolated body pose - the same values the model renderer draws with.
            double px = Mth.lerp(partialTick, e.xOld, e.getX());
            double py = Mth.lerp(partialTick, e.yOld, e.getY());
            double pz = Mth.lerp(partialTick, e.zOld, e.getZ());
            float yaw = Mth.rotLerp(partialTick, e.yRotO, e.getYRot());
            if (!event.getFrustum().isVisible(new AABB(px, py, pz, px, py, pz).inflate(6.0))) {
                continue;
            }
            drew = true;
            // X-ray batch for the RIDING player's own vehicle, depth-tested batch (hidden behind
            // terrain / hulls, like the studio outline strips) for every other vehicle.
            buffer = mc.renderBuffers().bufferSource().getBuffer(e.is(ridingEntity) ? OBB_LINES : OBB_LINES_DEPTH);
            Vec3 origin = new Vec3(px, py, pz);
            float pitch = vehicle.getPitch(partialTick);
            float roll = vehicle.getRoll(partialTick);
            if (vehicle.hasObbs()) {
                // Joint aims are interpolated too, so a jointed box tracks the drawn turret/barrel
                // instead of stepping at 20 Hz. Each box follows ITS OWN station
                // (ResolvedObb.stationIndex): the interpolated synced value only describes the driven
                // station, so a second mount (the m808's mini-turret light weapon) is drawn at its
                // own angle.
                ResolvedVehicle resolved = vehicle.getResolvedVehicle();
                List<ResolvedObb> defs = resolved == null ? List.of() : resolved.obbs();
                for (ResolvedObb def : defs) {
                    int station = def.stationIndex();
                    float turretYaw = station < 0 ? 0.0f : vehicle.getTurretYaw(station, partialTick);
                    float barrelPitch = station < 0 ? 0.0f : vehicle.getBarrelPitch(station, partialTick);
                    OrientedBox box = OrientedBox.of(def, origin, yaw, pitch, roll, turretYaw, barrelPitch);
                    for (int[] edge : OrientedBox.EDGES) {
                        Vec3 a = box.corner(edge[0]);
                        Vec3 b = box.corner(edge[1]);
                        debugLine(buffer, pose, a, b, 255, 255, 0);
                    }
                }
            }
            // ROLLOVER DEBUG (F3+B, user 2026-12-29): the rollover solver's own geometry - the 8
            // PROBE POINTS, the DETECTION FACES outlined (all 12 prism edges, with the face the
            // CG's plumb line currently leaves through highlighted red), the CG itself and its
            // VERTICAL PLUMB LINE. Same prism, same mass centre the solver reads.
            Vec3[] w = vehicle.debugRollCornersWorld(partialTick);
            debugLine(buffer, pose, w[0], w[1], 200, 200, 255);
            debugLine(buffer, pose, w[1], w[3], 200, 200, 255);
            debugLine(buffer, pose, w[3], w[2], 200, 200, 255);
            debugLine(buffer, pose, w[2], w[0], 200, 200, 255);
            debugLine(buffer, pose, w[4], w[5], 200, 200, 255);
            debugLine(buffer, pose, w[5], w[7], 200, 200, 255);
            debugLine(buffer, pose, w[7], w[6], 200, 200, 255);
            debugLine(buffer, pose, w[6], w[4], 200, 200, 255);
            for (int i = 0; i < 4; i++) {
                debugLine(buffer, pose, w[i], w[i + 4], 200, 200, 255);
            }
            int[] ring = VehicleWheelEntity.debugRollFaceRing(vehicle.debugRollFace());
            for (int i = 0; i < 4; i++) {
                debugLine(buffer, pose, w[ring[i]], w[ring[(i + 1) % 4]], 255, 80, 80);
            }
            for (Vec3 p : w) {
                debugLine(buffer, pose, p.add(-0.08, 0.0, 0.0), p.add(0.08, 0.0, 0.0), 255, 255, 255);
                debugLine(buffer, pose, p.add(0.0, -0.08, 0.0), p.add(0.0, 0.08, 0.0), 255, 255, 255);
                debugLine(buffer, pose, p.add(0.0, 0.0, -0.08), p.add(0.0, 0.0, 0.08), 255, 255, 255);
            }
            Vec3 cg = vehicle.debugRollMassCenterWorld(partialTick);
            debugBox(buffer, pose, cg, 0.06, 80, 255, 80);
            debugLine(buffer, pose, cg.add(0.0, 1.2, 0.0), cg.add(0.0, -3.0, 0.0), 80, 255, 80);
        }
        if (drew) {
            mc.renderBuffers().bufferSource().endBatch(OBB_LINES_DEPTH);
            mc.renderBuffers().bufferSource().endBatch(OBB_LINES);
        }
        poseStack.popPose();
    }

    // --- The studio area outlines (user 2026-12-29: "工作区和机器区分开框2个框框...8格开始") -------
    // Create-style WORLD-SPACE lines, always on (NOT the F3+B debug pass): within 8 blocks of a
    // studio, two ground boxes fade in - the WORKING AREA (the parked-vehicle rect; halo blue while
    // empty, red once a vehicle stands on it, matching the corner beacons) and the MACHINE ROW (the
    // console's own front edge row, always halo blue). The colours are sampled from the HUD bloom
    // textures themselves (blue_bloom.png tint 24,0,255 / red_bloom.png 255,0,0), so the outlines
    // and the beacons read as one system. Lines ride the shared OBB_LINES buffer with depth
    // testing, so a box hides behind terrain exactly like Create's area outlines.
    // The halo blue (user, corrected 2026-12-29: "那个蓝色是工作站gui里面的那个蓝色") is the
    // STUDIO CONSOLE GUI's own slider blue - StudioCmdScreen's fill colour #4EA3C4.
    private static final int[] OUTLINE_BLUE = {78, 163, 196};
    // Occupied = yellow-orange (user 2026-12-29 六改: "把红色改为黄橙色").
    private static final int[] OUTLINE_OCCUPIED = {255, 179, 0};
    // The working area's distance gate (user, 十改: "停车框显示距离改为32格"): fades in from 32
    // blocks, solid from 24 (the old 8/6 window scaled up).
    private static final double OUTLINE_TRIGGER = 32.0;
    private static final double OUTLINE_SOLID = 24.0;
    // The machine row is a CLOSE-RANGE, AIMED reveal (user, 十改: "设备区框框只有当在玩家reach
    // 范围内且准心移动到附近时显示"): within vanilla interaction reach of the row, and fading in as
    // the crosshair's world point comes within 3.0 blocks of the row's rect (solid within 1.5).
    private static final double OUTLINE_MACHINE_REACH = 4.5;
    private static final double OUTLINE_MACHINE_AIM = 3.0;
    // Line "thickness" is a REAL flat quad strip per edge (the old three-parallel-lines trick read
    // as three separate lines - user: "怎么一条边渲染了3条线啊"). The strip HALF-width grows with
    // proximity (user: "框框线条粗细应该在粗些，进入范围之后应该再粗点"): 0.05 at the fade-in
    // edge, 0.09 when standing next to it. No corner verticals (removed on user feedback).
    private static final double OUTLINE_STRIP_FAR = 0.05;
    private static final double OUTLINE_STRIP_NEAR = 0.09;
    // Occupancy colour CROSSFADE (user, 2026-12-29 七改: "颜色变化添加淡入"): the working-area
    // colour eases between the empty blue and the occupied amber instead of snapping when the
    // 2 s occupancy cache flips.
    private static final Map<BlockPos, Float> OCCUPANCY_BLEND = new HashMap<>();
    private static final double OCCUPANCY_BLEND_RATE = 5.0;   // 1/s exponential - about a 0.2 s fade
    private static long lastOutlineNanos;

    // The studio area outline pass, called from onRenderLevelStage BEFORE the F3+B block. It draws
    // into its OWN batch (OBB_QUADS) and flushes it before the debug overlay's OBB_LINES is even
    // requested - one method, one call order, so the strips can never end up over the debug
    // wireframes regardless of how the event stages, the listener order or the buffer source's
    // lazy flushing interleave.
    private static void drawStudioAreaOutlines(Minecraft mc, RenderLevelStageEvent event) {
        if (mc.player == null) {
            return;
        }
        List<StudioMarkBlockEntity.StudioArea> areas = StudioMarkBlockEntity.loadedStudioAreas();
        if (areas.isEmpty()) {
            return;
        }
        double px = mc.player.getX();
        double py = mc.player.getY() + 1.0;
        double pz = mc.player.getZ();
        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z); // event pose = camera rotation only -> world space
        VertexConsumer buffer = mc.renderBuffers().bufferSource().getBuffer(OBB_QUADS);
        PoseStack.Pose pose = poseStack.last();
        boolean drew = false;
        long nowNanos = System.nanoTime();
        double dt = lastOutlineNanos == 0L ? 0.0 : Math.min(0.25, (nowNanos - lastOutlineNanos) / 1.0e9);
        lastOutlineNanos = nowNanos;
        Set<BlockPos> seen = new HashSet<>();
        for (StudioMarkBlockEntity.StudioArea area : areas) {
            StudioCmdBlockEntity.Studio studio = area.studio();
            // The WORKING AREA rect (the area cells only - the console row draws as its own box).
            double ax0 = studio.minX();
            double ax1 = studio.maxX() + 1.0;
            double az0 = studio.minZ();
            double az1 = studio.maxZ() + 1.0;
            // The MACHINE ROW rect: the console's own front edge row (d = 0), the same width span.
            Direction right = studio.facing().getClockWise();
            int minOff = -(studio.width() / 2);
            int lastOff = minOff + studio.width() - 1;
            BlockPos ra = studio.cmdPos().offset(right.getStepX() * minOff, 0, right.getStepZ() * minOff);
            BlockPos rb = studio.cmdPos().offset(right.getStepX() * lastOff, 0, right.getStepZ() * lastOff);
            double mx0 = Math.min(ra.getX(), rb.getX());
            double mx1 = Math.max(ra.getX(), rb.getX()) + 1.0;
            double mz0 = Math.min(ra.getZ(), rb.getZ());
            double mz1 = Math.max(ra.getZ(), rb.getZ()) + 1.0;
            seen.add(studio.cmdPos());
            // The occupancy blend (per console, exponential toward the 2 s cache's answer).
            float target = area.occupied() ? 1.0f : 0.0f;
            float blend = OCCUPANCY_BLEND.getOrDefault(studio.cmdPos(), target);
            blend += (target - blend) * (float) (1.0 - Math.exp(-OCCUPANCY_BLEND_RATE * dt));
            OCCUPANCY_BLEND.put(studio.cmdPos(), blend);
            // The WORKING AREA: its own distance gate (32 blocks).
            double cx = Mth.clamp(px, ax0, ax1);
            double cy = Mth.clamp(py, studio.y(), studio.y() + 3.0);
            double cz = Mth.clamp(pz, az0, az1);
            double dist = Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy) + (pz - cz) * (pz - cz));
            double frac = Mth.clamp((OUTLINE_TRIGGER - dist) / (OUTLINE_TRIGGER - OUTLINE_SOLID), 0.0, 1.0);
            int alpha = (int) (frac * 255.0);
            if (alpha > 4) {
                drew = true;
                double halfWidth = OUTLINE_STRIP_FAR + (OUTLINE_STRIP_NEAR - OUTLINE_STRIP_FAR) * frac;
                int[] working = {
                        (int) Math.round(OUTLINE_BLUE[0] + (OUTLINE_OCCUPIED[0] - OUTLINE_BLUE[0]) * blend),
                        (int) Math.round(OUTLINE_BLUE[1] + (OUTLINE_OCCUPIED[1] - OUTLINE_BLUE[1]) * blend),
                        (int) Math.round(OUTLINE_BLUE[2] + (OUTLINE_OCCUPIED[2] - OUTLINE_BLUE[2]) * blend)};
                drawAreaOutline(buffer, pose, ax0, az0, ax1, az1, studio.y() + 0.02, working, alpha, halfWidth);
            }
            // The MACHINE ROW: within reach AND aimed at. The aim point is the crosshair's picked
            // block position, or the eye ray's endpoint when aiming into the air above the row.
            double mcx = Mth.clamp(px, mx0, mx1);
            double mcy = Mth.clamp(py, studio.y(), studio.y() + 3.0);
            double mcz = Mth.clamp(pz, mz0, mz1);
            double reach = Math.sqrt((px - mcx) * (px - mcx) + (py - mcy) * (py - mcy) + (pz - mcz) * (pz - mcz));
            if (reach <= OUTLINE_MACHINE_REACH) {
                Vec3 look = Vec3.directionFromRotation(event.getCamera().getXRot(), event.getCamera().getYRot());
                Vec3 aim = mc.hitResult != null ? mc.hitResult.getLocation()
                        : event.getCamera().getPosition().add(look.scale(OUTLINE_MACHINE_REACH));
                double adx = Math.max(mx0 - aim.x, 0.0) + Math.max(aim.x - mx1, 0.0);
                double adz = Math.max(mz0 - aim.z, 0.0) + Math.max(aim.z - mz1, 0.0);
                double aimDist = Math.sqrt(adx * adx + adz * adz);
                int machineAlpha = (int) (Mth.clamp((OUTLINE_MACHINE_AIM - aimDist) / 1.5, 0.0, 1.0) * 255.0);
                if (machineAlpha > 4) {
                    // Inset the row's SHARED edge (七改): its far edge IS the area's near edge -
                    // pull that one edge inward so the two outlines never draw on top of each other.
                    double inset = OUTLINE_STRIP_NEAR + 0.08;
                    if (Math.abs(mz0 - az1) < 1.0e-9) {
                        mz0 += inset;
                    } else if (Math.abs(mz1 - az0) < 1.0e-9) {
                        mz1 -= inset;
                    } else if (Math.abs(mx0 - ax1) < 1.0e-9) {
                        mx0 += inset;
                    } else if (Math.abs(mx1 - ax0) < 1.0e-9) {
                        mx1 -= inset;
                    }
                    drew = true;
                    drawAreaOutline(buffer, pose, mx0, mz0, mx1, mz1, studio.y() + 0.02,
                            OUTLINE_BLUE, machineAlpha, OUTLINE_STRIP_NEAR);
                }
            }
        }
        OCCUPANCY_BLEND.keySet().retainAll(seen);
        if (drew) {
            mc.renderBuffers().bufferSource().endBatch(OBB_QUADS);
        }
        poseStack.popPose();
    }

    // One area box: a ground rectangle painted as four flat translucent strips.
    private static void drawAreaOutline(VertexConsumer buffer, PoseStack.Pose pose,
                                        double x0, double z0, double x1, double z1, double y,
                                        int[] colour, int alpha, double halfWidth) {
        drawStrip(buffer, pose, new Vec3(x0, y, z0), new Vec3(x1, y, z0), colour, alpha, halfWidth);
        drawStrip(buffer, pose, new Vec3(x1, y, z0), new Vec3(x1, y, z1), colour, alpha, halfWidth);
        drawStrip(buffer, pose, new Vec3(x1, y, z1), new Vec3(x0, y, z1), colour, alpha, halfWidth);
        drawStrip(buffer, pose, new Vec3(x0, y, z1), new Vec3(x0, y, z0), colour, alpha, halfWidth);
    }

    // One edge as a flat quad on the ground: the edge inflated by halfWidth along its XZ
    // perpendicular - a genuinely thick painted line, one quad, no gaps, no triple lines.
    private static void drawStrip(VertexConsumer buffer, PoseStack.Pose pose, Vec3 a, Vec3 b,
                                  int[] colour, int alpha, double halfWidth) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        double ox = len < 1.0e-6 ? 0.0 : -dz / len * halfWidth;
        double oz = len < 1.0e-6 ? 0.0 : dx / len * halfWidth;
        buffer.addVertex(pose, (float) (a.x + ox), (float) a.y, (float) (a.z + oz))
                .setColor(colour[0], colour[1], colour[2], alpha);
        buffer.addVertex(pose, (float) (b.x + ox), (float) b.y, (float) (b.z + oz))
                .setColor(colour[0], colour[1], colour[2], alpha);
        buffer.addVertex(pose, (float) (b.x - ox), (float) b.y, (float) (b.z - oz))
                .setColor(colour[0], colour[1], colour[2], alpha);
        buffer.addVertex(pose, (float) (a.x - ox), (float) a.y, (float) (a.z - oz))
                .setColor(colour[0], colour[1], colour[2], alpha);
    }

    // One debug line segment on the shared OBB_LINES buffer (the F3+B overlay draws everything with
    // it: the OBB edges, the rollover prism, the probe crosses and the CG plumb line).
    private static void debugLine(VertexConsumer buffer, PoseStack.Pose pose, Vec3 a, Vec3 b, int r, int g, int bl) {
        debugLine(buffer, pose, a, b, r, g, bl, 255);
    }

    // The alpha-taking variant: the area outlines fade with the player's distance.
    private static void debugLine(VertexConsumer buffer, PoseStack.Pose pose, Vec3 a, Vec3 b,
                                  int r, int g, int bl, int alpha) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double dz = b.z - a.z;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len < 1.0e-6 ? 0.0f : (float) (dx / len);
        float ny = len < 1.0e-6 ? 0.0f : (float) (dy / len);
        float nz = len < 1.0e-6 ? 0.0f : (float) (dz / len);
        buffer.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha).setNormal(pose, nx, ny, nz);
        buffer.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha).setNormal(pose, nx, ny, nz);
    }

    // A small axis-aligned wire box around a world point (the CG marker).
    private static void debugBox(VertexConsumer buffer, PoseStack.Pose pose, Vec3 centre, double half, int r, int g, int bl) {
        Vec3[] q = {
                centre.add(-half, -half, -half), centre.add(half, -half, -half),
                centre.add(half, -half, half), centre.add(-half, -half, half),
                centre.add(-half, half, -half), centre.add(half, half, -half),
                centre.add(half, half, half), centre.add(-half, half, half)};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] edge : edges) {
            debugLine(buffer, pose, q[edge[0]], q[edge[1]], r, g, bl);
        }
    }
}
