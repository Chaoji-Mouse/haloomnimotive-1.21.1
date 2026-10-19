package com.cmhh.haloomnimotive;

import com.cmhh.haloomnimotive.block.entity.client.DesignDeskRenderer;
import com.cmhh.haloomnimotive.block.entity.client.LatheRenderer;
import com.cmhh.haloomnimotive.client.sound.EngineSoundManager;
import com.cmhh.haloomnimotive.client.sound.VehicleSoundManager;
import com.cmhh.haloomnimotive.entity.OrientedBox;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.BulletGlowLayer;
import com.cmhh.haloomnimotive.entity.client.GunnerCrosshair;
import com.cmhh.haloomnimotive.entity.client.LargeCaliberBulletRenderer;
import com.cmhh.haloomnimotive.entity.client.SeatCameraAnchor;
import com.cmhh.haloomnimotive.entity.client.VehicleLightBloomRenderer;
import com.cmhh.haloomnimotive.entity.client.VehicleWheelRenderer;
import com.cmhh.haloomnimotive.menu.client.DesignDeskScreen;
import com.cmhh.haloomnimotive.menu.client.LatheScreen;
import com.cmhh.haloomnimotive.pack.PackManager;
import com.cmhh.haloomnimotive.pack.model.ResolvedObb;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;
import com.cmhh.haloomnimotive.pack.model.SeatDef;
import com.cmhh.haloomnimotive.pack.model.TurretView;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.network.GunnerAimPayload;
import com.cmhh.haloomnimotive.network.SwitchSeatPayload;
import com.cmhh.haloomnimotive.network.VehicleFirePayload;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import org.joml.Matrix4f;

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
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HaloOmniMotive.DESIGN_DESK_BE.get(), DesignDeskRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.LATHE_BE.get(), LatheRenderer::new);
        event.registerEntityRenderer(HaloOmniMotive.VEHICLE_WHEEL.get(), VehicleWheelRenderer::new);
        event.registerEntityRenderer(HaloOmniMotive.LARGE_CALIBER_BULLET_ENTITY.get(), LargeCaliberBulletRenderer::new);
    }

    // Register content-pack asset folders (<pack>/assets) as client resource packs, so the pack's
    // <namespace>:geo/... and <namespace>:textures/... resolve for GeckoLib (which lists "geo"
    // resources at reload). Every registered pack lives on disk here - bundled packs (default_vehicle)
    // are copied to config/haloomnimotive/packs/ by PackManager.ensureBundledPacksOnDisk at common
    // setup, and player packs are read from the same dir - so one RepositorySource + PathPackResources
    // covers both. Each folder needs a pack.mcmeta.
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
                Path assets = Paths.get("config", "haloomnimotive", "packs", packName, "assets");
                if (!Files.isDirectory(assets) || !Files.exists(assets.resolve("pack.mcmeta"))) {
                    continue; // a resource-pack folder needs a pack.mcmeta
                }
                PackLocationInfo loc = new PackLocationInfo("haloomnimotive:" + packName,
                        Component.literal(packName), PackSource.BUILT_IN, Optional.empty());
                Pack.ResourcesSupplier supplier = BuiltInPackSource.fromName(l -> new PathPackResources(l, assets));
                Pack pack = Pack.readMetaAndCreate(loc, supplier,
                        PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, true));
                if (pack != null) {
                    onLoad.accept(pack);
                }
            }
        });
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Some client setup code
        HaloOmniMotive.LOGGER.info("HELLO FROM CLIENT SETUP");
        HaloOmniMotive.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }

    // Register the design desk + lathe GUI screens (RegisterMenuScreensEvent is a MOD-bus event).
    private static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(HaloOmniMotive.DESIGN_DESK_MENU.get(), DesignDeskScreen::new);
        event.register(HaloOmniMotive.LATHE_MENU.get(), LatheScreen::new);
    }

    // Speed HUD while driving a vehicle_wheel: bottom-right gauge (32px frame per speed step, frame 0-56
    // map to 0-max speed) with the numeric speed shown above it. See assets/haloomnimotive/textures/hud.
    private static final int HUD_SCALE = 2; // 32px gauge frame -> HUD_SCALE*32 px on screen
    private static boolean hudTexturesPreloaded;

    // Tachometer needle position, in dial FRAMES (0..56). The rpm it reads is NOT smooth on its own, but the
    // smoothing happens AT THE SOURCE: VehicleWheelEntity eases the displayed engine speed (rule in
    // Powertrain.displayEase, tied to the gearbox's `shift time`), so this just places the needle on the
    // frame for that value. Easing it again here would stack two exponentials and close a shift's rev drop in
    // ~2.5 ticks instead of the shift's own window - which is exactly the mismatch this used to have.
    // Visual only: nothing here touches the physics or the synced RPM.
    private static float tachFrame;                      // tacho needle position (dial frames 0..56)
    private static int tachFrameVehicleId = -1;          // which vehicle tachFrame belongs to
    // Same treatment for the boost gauge (tb0..tb30): it reads the already-eased boost, so it also just lands
    // on the frame for that value.
    private static float boostFrame;                     // boost needle position (tb frames 0..30)
    private static int boostFrameVehicleId = -1;         // which vehicle boostFrame belongs to
    private static final int BOOST_FRAMES = 30;          // tb0..tb30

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

    // Load every HUD frame into the TextureManager up-front so a frame referenced for the first
    // time mid-render can never flash the purple missing-texture tile.
    private static void preloadHudTextures() {
        if (hudTexturesPreloaded) {
            return;
        }
        hudTexturesPreloaded = true;
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        for (int i = 0; i <= 56; i++) {
            tm.getTexture(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + i + ".png"));
        }
        for (int i = 0; i <= 28; i++) {
            tm.getTexture(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/hp" + i + ".png"));
        }
        for (int i = -6; i <= 6; i++) {
            tm.getTexture(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/g" + i + ".png"));
        }
        for (String s : new String[]{"r", "d", "n"}) {
            tm.getTexture(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + s + ".png"));
        }
        for (int i = 0; i <= BOOST_FRAMES; i++) { // forced-induction gauge (tb0..tb30)
            tm.getTexture(ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/tb" + i + ".png"));
        }
        tm.getTexture(GUNNER_CROSSHAIR); // gunner's fixed centre reticle (16x16)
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
        if (vehicle.getControllingPassenger() != mc.player) {
            return; // only the driver sees the HUD
        }

        double speedKmh = vehicle.getDisplaySpeed() * 3.6;
        double rpm = vehicle.getDisplayRpm();
        double redline = vehicle.getRedlineRpm();
        boolean tacho = vehicle.hasDrivetrain() && redline > 0.0;
        // The dial is the TACHOMETER on a geared vehicle - the 0..56 frame set is remapped to
        // rpm/redline instead of speed/max speed - and stays a speedometer on legacy vehicles, so
        // both kinds keep a meaningful full-scale sweep. On a geared vehicle the frame comes from the
        // needle eased in onClientTick, so an abrupt rpm change sweeps through the frames instead of
        // jumping straight to the target one; a legacy speedometer keeps its instant mapping.
        int frame = tacho ? (int) Math.round(tachFrame) : dialFrame(vehicle);
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + frame + ".png");
        int gFrame = (int) Math.round(Mth.clamp(-vehicle.getDisplayLatG() / 2.0 * 6.0, -6, 6));
        ResourceLocation gTex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/g" + gFrame + ".png");

        GuiGraphics gui = event.getGuiGraphics();
        int size = 32 * HUD_SCALE;
        int margin = 12;
        // Instrument cluster: speed dial + G indicator layered at the SAME position. Anchored where
        // the G gauge used to sit - the old speed spot hugged the right edge too much.
        int x = mc.getWindow().getGuiScaledWidth() - size - margin - size - 8;
        int y = mc.getWindow().getGuiScaledHeight() - size - margin;

        // Gauge backgrounds (scaled up from the 32px frames). The blit's position_tex shader does
        // not manage blend state, and RenderGuiEvent.Post runs with blending off - so enable alpha
        // blending explicitly or the gauge's transparent pixels render opaque.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Speed dial (background).
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        gui.blit(tex, 0, 0, 0, 0.0f, 0.0f, 32, 32, 32, 32);
        gui.pose().popPose();

        // Health gauge: hp0..hp28 map to 0..100 HP. The hp frames are 64x32 vs the 32x32 dial, so
        // offset it left so its CENTER coincides with the dial's center (64/2 - 32/2 = 16 px of the
        // 32px frame, at HUD_SCALE -> 32 screen px).
        int hpFrame = (int) Math.round(Mth.clamp(vehicle.getHealth() / vehicle.getMaxHealth() * 28.0, 0, 28));
        ResourceLocation hpTex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/hp" + hpFrame + ".png");
        int hpOffsetX = (64 - 32) / 2 * HUD_SCALE;
        gui.pose().pushPose();
        gui.pose().translate(x - hpOffsetX, y, 0);
        gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        gui.blit(hpTex, 0, 0, 0, 0.0f, 0.0f, 64, 32, 64, 32);
        gui.pose().popPose();

        // Boost gauge (forced induction only): tb0..tb30 map to boost 0..1, the same 64x32 frame size and
        // the same centre-on-the-dial offset as the health bar above. Its frame comes from the needle
        // eased in updateTachNeedle, swept by the same rule as the tacho, so a shift or a lift - both of
        // which drop boost in one tick - glides down the frames instead of snapping.
        if (vehicle.hasForcedInduction()) {
            int tbFrame = (int) Math.round(Mth.clamp(boostFrame, 0.0f, (float) BOOST_FRAMES));
            ResourceLocation tbTex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/tb" + tbFrame + ".png");
            gui.pose().pushPose();
            gui.pose().translate(x - hpOffsetX, y, 0);
            gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
            gui.blit(tbTex, 0, 0, 0, 0.0f, 0.0f, 64, 32, 64, 32);
            gui.pose().popPose();
        }

        // Lateral-G indicator layered on the dial face (same position): frames g-6..g6 map to
        // -2..+2 G (left max grip G x2 .. right max lateral G x2).
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        gui.blit(gTex, 0, 0, 0, 0.0f, 0.0f, 32, 32, 32, 32);
        gui.pose().popPose();

        // Dial-face plate: R = reverse, N = neutral (stopped), D = drive. A geared vehicle in a FORWARD
        // gear draws no plate at all - its gear NUMBER is drawn as text in the same spot (below) - while
        // a vehicle with no drivetrain keeps the plain "d" it always had (docs/powertrain.md §7.1).
        int gearCode = vehicle.getDisplayGear();
        String plate = vehicle.isReversing() ? "r"
                : vehicle.getDisplaySpeed() < 0.5 ? "n"
                : (!tacho || gearCode < 1) ? "d" : null;
        if (plate != null) {
            ResourceLocation gearTex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + plate + ".png");
            gui.pose().pushPose();
            gui.pose().translate(x, y, 0);
            gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
            gui.blit(gearTex, 0, 0, 0, 0.0f, 0.0f, 32, 32, 32, 32);
            gui.pose().popPose();
        } else {
            // Gear number drawn as TEXT where the plate would sit: the plate glyphs live on texture rows
            // 6..10, so HUD_SCALE * 6 lands the text on the same line.
            String gearText = String.valueOf(gearCode);
            gui.drawString(mc.font, gearText, x + (size - mc.font.width(gearText)) / 2,
                    y + 6 * HUD_SCALE, 0xFFFFFFFF);
        }

        // Road speed centered on the dial. The dial SWEEP is engine speed on a geared vehicle (it is a
        // tacho) while the number stays the speed, so the two readings complement each other. The flash
        // follows the sweep: the redline on a geared vehicle, 80% of top speed on a legacy one.
        boolean atRedline = tacho && rpm >= redline * 0.92;
        int color = 0xFFFFFFFF;
        if ((tacho ? atRedline : speedKmh >= vehicle.getMaxSpeedKmh() * 0.8)
                && (mc.level.getGameTime() / 2 & 1) == 0) {
            color = 0xFFFF3030;
        }
        String text = String.valueOf((int) Math.round(speedKmh));
        int tx = x + (size - mc.font.width(text)) / 2;
        int ty = y + (size - mc.font.lineHeight) / 2;
        gui.drawString(mc.font, text, tx, ty, color);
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
        if (playerIsGunner(mc)) {
            // The centre reticle. Normally it is fixed at screen centre; while scoped the camera is
            // slaved to the projected crosshair instead, so this dot becomes the WANDERING marker for
            // the player's raw traverse request (the pre-scope camera look). Clamp it to the screen
            // edge while the turret is still slewing, so the request direction stays readable.
            ResourceLocation dot = gunnerCenterDot(mc);
            mc.getTextureManager().getTexture(dot); // no-op once loaded
            GuiGraphics gui = event.getGuiGraphics();
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            int cx = width / 2;
            int cy = height / 2;
            boolean draw = true;
            if (gunnerZoomWasActive) {
                int[] marker = GunnerCrosshair.scopeMarkerScreen(mc);
                if (marker == null) {
                    draw = false; // raw request is behind the scoped camera
                } else {
                    cx = Mth.clamp(marker[0], GUNNER_CROSSHAIR_HALF, width - GUNNER_CROSSHAIR_HALF);
                    cy = Mth.clamp(marker[1], GUNNER_CROSSHAIR_HALF, height - GUNNER_CROSSHAIR_HALF);
                }
            }
            if (draw) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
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
        PartAppearance part = SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex());
        ResourceLocation dot = part == null ? null : part.crosshairCenterDot();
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

    private static boolean playerIsGunner(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof VehicleWheelEntity vehicle
                && vehicle.turretIndexOf(mc.player) >= 0;
    }

    // TEMP debug: round a coordinate to 3 decimals for the [aim] diagnostics log.
    private static double r(double v) {
        return (double) Math.round(v * 1000.0) / 1000.0;
    }

    // The zoomable turret view for the local gunner (equipped part `view` with canZoom + a zoom
    // distance), or null. Right-click "aim down sight" is only offered when this is present.
    private static TurretView gunnerZoomView(Minecraft mc) {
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
        PartAppearance part = SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex());
        if (part == null) {
            return null;
        }
        TurretView view = part.view();
        if (view == null || !view.canZoom() || view.zoomDistance() <= 0.0) {
            return null;
        }
        return view;
    }

    // Per-tick RMB zoom state: while a zoomable gunner holds right-click the camera is forced to first
    // person (so it also zooms in from third person), snapping back out and restoring the camera type
    // active before the press when released / the seat or weapon is left. The FOV snap itself is applied
    // in onComputeFov while gunnerZoomWasActive.
    private static void updateGunnerZoom(Minecraft mc) {
        boolean active = mc.options.keyUse.isDown() && gunnerZoomView(mc) != null;
        if (active) {
            if (!gunnerZoomWasActive) {
                gunnerZoomSavedType = mc.options.getCameraType();
            }
            if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        } else if (gunnerZoomWasActive) {
            if (gunnerZoomSavedType != null) {
                mc.options.setCameraType(gunnerZoomSavedType);
            }
            gunnerZoomSavedType = null;
        }
        if (!active) {
            scopeRawAimDirection = null; // leaving the scope: the camera and the centre dot are the same again
        }
        gunnerZoomWasActive = active;
    }

    // Send the gunner's current ACTUAL centre-crosshair aim (world point under the real eye for this
    // camera mode) to the server every tick while it mans a muzzle-rig turret, so fired rounds are zeroed
    // on the fixed crosshair (VehicleWheelEntity.fireWeapon aims at this point).
    // Last muzzle/target sent to the server; used to skip redundant aim packets (only resend when they
    // actually moved, or while firing / every so often as a heartbeat).
    private static Vec3 lastAimMuzzle;
    private static Vec3 lastAimTarget;
    private static Vec3 lastAimDir;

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
        if (mc.level.getGameTime() % 20 == 0) { // TEMP debug: report where the rider sits, once/sec
            int ti = vehicle.turretIndexOf(mc.player);
            SeatDef debugSeat = vehicle.seatDefOf(mc.player);
            HaloOmniMotive.LOGGER.info("[ride] seated={} turretIndex={} controlling={} vehicleY={}",
                    debugSeat != null, ti, vehicle.getControllingPassenger() == mc.player, r(vehicle.getY()));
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
        PartAppearance part = SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex());
        if (part == null || part.muzzle() == null || part.muzzle().cameraOffset() == null
                || part.weapons().isEmpty()) {
            lastAimMuzzle = null; // only muzzle-rig weapons use the zeroed aim
            lastAimTarget = null;
            return;
        }
        double maxDist = part.weapons().get(0).range() > 0.0 ? part.weapons().get(0).range() : 256.0;
        // What the gunner is REQUESTING (the centre crosshair's ray = the camera's forward, whose tilt the
        // raw entity look lacks - the turret traverses toward this, clamped by the part's arc/elevation
        // limits) versus where the barrel ACTUALLY points right now (the synced turret aim, trailing the
        // request by `yawspeed`/`pitchspeed`). The round follows the barrel, so the zeroed target is taken
        // along the ACTUAL aim; the request only steers the turret.
        Vec3 request = GunnerCrosshair.aimDirection(mc);
        Vec3 actual = SeatCameraAnchor.turretAimDirection(vehicle, 0.0f);
        Vec3 eye = GunnerCrosshair.actualAimOrigin(mc, vehicle, mc.player, 0.0f);
        Vec3 target = GunnerCrosshair.surfaceTarget(mc.level, mc.player, eye, actual, maxDist);
        // True barrel tip from the TURRET origin (mount bone pivot), not the gunner seat.
        Vec3 muzzle = SeatCameraAnchor.muzzleWorld(vehicle, seat.turretIndex(), part.muzzle(), 0.0f);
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
        if (mc.level.getGameTime() % 20 == 0) { // TEMP debug: once per second
            HaloOmniMotive.LOGGER.info("[aim] eye=({},{},{}) target=({},{},{}) muzzle=({},{},{}) req=({},{},{})",
                    r(eye.x), r(eye.y), r(eye.z),
                    r(target.x), r(target.y), r(target.z),
                    r(muzzle.x), r(muzzle.y), r(muzzle.z),
                    r(request.x), r(request.y), r(request.z));
        }
        PacketDistributor.sendToServer(new GunnerAimPayload(muzzle, target, request));
    }

    private static boolean cameraWasFollowing; // whether the velocity-follow was active last tick
    private static KeyMapping dismountKey;     // hold J for 3s to dismount
    private static int dismountHoldTicks;
    private static KeyMapping switchSeatKey;   // press X to move to the next free seat
    private static boolean fireKeyWasDown;     // last sent LEFT-mouse hold state (edge -> VehicleFirePayload)

    // First-person tilt of a rider's view with the vehicle (advanced first-person): the camera banks
    // with the vehicle's visual roll and pitches with its visual pitch. Positive visualPitch = nose up
    // (so the view tilts up = -pitch on the down-positive camera xRot); visualRoll = lean (view banks).
    // Flip the sign constant if the corresponding direction feels inverted in-game.
    //
    // The ROLL gets half the chassis lean: a full 1.0 made the world swing too hard when cornering, so the
    // horizon banks at half the vehicle's angle. Third person has its own, independent pair in CameraMixin
    // (TP_TILT_* = 0.25) and is deliberately left alone.
    private static final float FP_TILT_PITCH = -1.0f;
    private static final float FP_TILT_ROLL = 0.5f;

    // Gunner RMB "aim down sight": right-click (keyUse) is otherwise unused for gunners (interactions
    // are blocked by the input mixins), so holding it while in a zoomable turret (part view canZoom)
    // snaps the camera to first person and snaps the FOV to base / zoomDistance (no animation). On
    // release the camera returns to the type that was active before the press.
    private static boolean gunnerZoomWasActive;           // RMB zoom held last tick
    private static CameraType gunnerZoomSavedType;        // camera type to restore on release (null = none)
    // World-space aim direction captured from the camera BEFORE the scoped camera is slaved to the impact
    // point. This is the player's actual traverse request; the on-screen centre dot follows it while the
    // camera itself follows the projected crosshair.
    private static Vec3 scopeRawAimDirection;

    public static boolean isGunnerZoomActive() {
        return gunnerZoomWasActive;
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
                if (gunnerZoomWasActive) {
                    TurretView view = gunnerZoomView(mc);
                    if (view != null) {
                        fov = fov / view.zoomDistance();
                    }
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
    }

    // Track the tachometer needle. The engine speed it reads is already EASED at the source (see
    // Powertrain.displayEase, applied in VehicleWheelEntity.updateEngineSpeed), so the needle snaps to the
    // dial frame that value maps to rather than being smoothed a second time here. Easing twice stacked two
    // exponentials and closed a shift's rev drop in ~2.5 ticks instead of the gearbox's own `shift time`,
    // which is what made the sweep and the shift disagree. The frame conversion already quantises to the
    // dial's own resolution (57 frames), which is where the needle's smoothness comes from.
    private static void updateTachNeedle(VehicleWheelEntity vehicle) {
        if (!vehicle.hasDrivetrain() || vehicle.getRedlineRpm() <= 0.0) {
            tachFrameVehicleId = -1;
        } else {
            float target = dialFrame(vehicle);
            if (vehicle.getId() != tachFrameVehicleId) {
                // Mounting, or switching vehicles: start AT the reading. Sweeping up from the last
                // vehicle's needle would be nonsense.
                tachFrameVehicleId = vehicle.getId();
            }
            tachFrame = target;
        }
        // Boost gauge, same treatment. It simply has no needle at all on a vehicle without forced
        // induction (the gauge is not drawn then either).
        if (!vehicle.hasForcedInduction()) {
            boostFrameVehicleId = -1;
            return;
        }
        if (vehicle.getId() != boostFrameVehicleId) {
            boostFrameVehicleId = vehicle.getId();
        }
        boostFrame = boostDialFrame(vehicle);
    }

    // The boost-gauge frame a reading maps to (0..30 = tb0..tb30), from the 0..1 boost level. Shared by
    // the eased needle and the instant path, like dialFrame.
    private static int boostDialFrame(VehicleWheelEntity vehicle) {
        return (int) Math.round(Mth.clamp(vehicle.getDisplayBoost(), 0.0, 1.0) * BOOST_FRAMES);
    }

    // The dial frame a reading maps to (0..56), shared by the eased needle and the instant path.
    private static int dialFrame(VehicleWheelEntity vehicle) {
        double rpm = vehicle.getDisplayRpm();
        double redline = vehicle.getRedlineRpm();
        boolean tacho = vehicle.hasDrivetrain() && redline > 0.0;
        double frac = tacho ? rpm / redline : vehicle.getDisplaySpeed() * 3.6 / vehicle.getMaxSpeedKmh();
        return (int) Math.round(Mth.clamp(frac * 56.0, 0.0, 56.0));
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
        updateGunnerAim(mc);
        // Engine audio runs for EVERY vehicle in view, not just the one being ridden, so it sits before
        // the "are we riding?" early-out below. Same for the chassis one-shots (impacts, landings, tire
        // squeal), which must be heard from the ground as well as from the driver's seat.
        EngineSoundManager.tick(mc.player);
        VehicleSoundManager.tick(mc.player);
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            cameraWasFollowing = false; // dismounted: reset so the next mount re-baselines
            dismountHoldTicks = 0;
            tachFrameVehicleId = -1;    // and drop the tacho needle so the next mount re-baselines
            return;
        }
        updateTachNeedle(vehicle);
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
        boolean following = vehicle.getDisplaySpeed() > 15.0 / 3.6; // below 15 km/h the camera is free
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

    // Hold J for 1 second (DISMOUNT_HOLD_TICKS) to dismount (Shift-dismount is blocked by
    // VehicleWheelEntity.removePassenger for every rider). Runs for the driver AND any passenger, since
    // passengers can't get out any other way.
    private static final int DISMOUNT_HOLD_TICKS = 20; // 1 s at 20 tps

    private static void updateDismountHold(Minecraft mc) {
        if (dismountKey != null && dismountKey.isDown()) {
            dismountHoldTicks++;
            if (dismountHoldTicks >= DISMOUNT_HOLD_TICKS) {
                dismountHoldTicks = 0;
                PacketDistributor.sendToServer(new DismountVehiclePayload());
            } else {
                // Item-bar hint: 长按 {bound key} 离开 {remaining seconds}
                double remaining = 1.0 - dismountHoldTicks / 20.0;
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
            float pitch = vehicle.getPitch((float) event.getPartialTick());
            float roll = vehicle.getRoll((float) event.getPartialTick());
            if (pitch != 0.0f || roll != 0.0f) {
                event.setPitch(event.getPitch() + FP_TILT_PITCH * pitch);
                event.setRoll(event.getRoll() + FP_TILT_ROLL * roll);
            }
        }
        // Damage kick applies to the DRIVER only. It is applied before the scoped-camera binding below so
        // the captured raw aim sees the same view the player does (and the kick can be re-added to the
        // scope angles; otherwise looking at the impact would silently swallow the hit shake).
        double pt = event.getPartialTick();
        double kickYaw = 0.0;
        double kickPitch = 0.0;
        if (vehicle.getControllingPassenger() == mc.player) {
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
                kickYaw = ky;
                kickPitch = kp;
            }
        }

        // Capture the player's raw traverse request from the camera angles BEFORE slaving the camera to the
        // impact point. `GunnerCrosshair.aimDirection` and the wandering centre dot use this; the camera
        // itself is about to be pointed at the projected crosshair instead.
        if (gunnerZoomWasActive && mc.options.getCameraType().isFirstPerson()) {
            scopeRawAimDirection = Vec3.directionFromRotation(event.getPitch(), event.getYaw());
        } else {
            scopeRawAimDirection = null;
        }

        // SCOPED: bind the camera centre to the projected crosshair. The projected hit is a world point; a
        // camera looking from the eye at that point puts the marker exactly at screen centre. The player's
        // mouse still drives `scopeRawAimDirection` (the turret request); only the VIEW is moved.
        if (!gunnerZoomWasActive || !mc.options.getCameraType().isFirstPerson() || !playerIsGunner(mc)) {
            return;
        }
        SeatDef seat = vehicle.seatDefOf(mc.player);
        PartAppearance part = seat == null ? null : SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex());
        if (part == null || part.weapons().isEmpty()) {
            return;
        }
        Vec3 hit = GunnerCrosshair.impactPoint(mc, vehicle, seat, part, (float) pt);
        // Use the position Camera.setup is about to use (the local player's interpolated eye), not the
        // turret anchor's tick position: the HUD projects the marker from the actual camera, so aiming
        // the camera from the same point is what puts that marker exactly in the centre.
        Vec3 eye = mc.player.getEyePosition((float) pt);
        if (hit == null || eye == null) {
            return;
        }
        Vec3 look = hit.subtract(eye);
        double horizontal = Math.hypot(look.x, look.z);
        if (look.lengthSqr() < 1.0e-8 || horizontal < 1.0e-6) {
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(look.y, horizontal));
        event.setYaw((float) (yaw + kickYaw));
        event.setPitch((float) (pitch + kickPitch));
        // Keep the existing roll (vehicle lean); roll does not change where the camera forward points.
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
                // Gunner RMB zoom: snap to base / zoomDistance (no animation). Gunners never get the
                // driver's speed FOV.
                if (gunnerZoomWasActive) {
                    TurretView view = gunnerZoomView(mc);
                    if (view != null) {
                        fov = fov / view.zoomDistance();
                    }
                }
            } else if (vehicle.getControllingPassenger() == mc.player) {
                // Driver speed FOV: +0 at rest .. +30 at max speed.
                double ratio = Mth.clamp(vehicle.getDisplaySpeed() / (vehicle.getMaxSpeedKmh() / 3.6), 0.0, 1.0);
                fov += ratio * 30.0;
            }
        }
        event.setFOV(fov);
    }

    // The F3+B wireframe's render type: vanilla's lines() but with the depth test off, so the hulls
    // draw as an always-visible x-ray overlay - the boxes coincide with the model surface, and a
    // depth-tested wireframe would z-fight/shimmer against that very surface (and hide half of every
    // box inside the model).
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
        if (mc.level == null || !mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z); // event pose = camera rotation only -> world space
        VertexConsumer buffer = mc.renderBuffers().bufferSource().getBuffer(OBB_LINES);
        PoseStack.Pose pose = poseStack.last();
        boolean drew = false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof VehicleWheelEntity vehicle) || !vehicle.hasObbs()) {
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
            Vec3 origin = new Vec3(px, py, pz);
            float pitch = vehicle.getPitch(partialTick);
            float roll = vehicle.getRoll(partialTick);
            ResolvedVehicle resolved = vehicle.getResolvedVehicle();
            List<ResolvedObb> defs = resolved == null ? List.of() : resolved.obbs();
            // Joint aims are interpolated too, so a jointed box tracks the drawn turret/barrel instead
            // of stepping at 20 Hz. (The authoritative colliders in VehicleWheelEntity use the raw
            // per-tick values - display interpolates, collision does not.)
            float turretYaw = vehicle.getTurretYaw(partialTick);
            float barrelPitch = vehicle.getBarrelPitch(partialTick);
            for (ResolvedObb def : defs) {
                OrientedBox box = OrientedBox.of(def, origin, yaw, pitch, roll, turretYaw, barrelPitch);
                for (int[] edge : OrientedBox.EDGES) {
                    Vec3 a = box.corner(edge[0]);
                    Vec3 b = box.corner(edge[1]);
                    double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float nx = len < 1.0e-6 ? 0.0f : (float) (dx / len);
                    float ny = len < 1.0e-6 ? 0.0f : (float) (dy / len);
                    float nz = len < 1.0e-6 ? 0.0f : (float) (dz / len);
                    buffer.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(255, 255, 0, 255).setNormal(pose, nx, ny, nz);
                    buffer.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(255, 255, 0, 255).setNormal(pose, nx, ny, nz);
                }
            }
        }
        if (drew) {
            mc.renderBuffers().bufferSource().endBatch(OBB_LINES);
        }
        poseStack.popPose();
    }
}
