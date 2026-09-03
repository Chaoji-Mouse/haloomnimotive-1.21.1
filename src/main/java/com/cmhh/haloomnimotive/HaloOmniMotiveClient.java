package com.cmhh.haloomnimotive;

import com.cmhh.haloomnimotive.block.entity.client.DesignDeskRenderer;
import com.cmhh.haloomnimotive.block.entity.client.LatheRenderer;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.client.VehicleWheelRenderer;
import com.cmhh.haloomnimotive.menu.client.DesignDeskScreen;
import com.cmhh.haloomnimotive.menu.client.LatheScreen;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.network.SwitchSeatPayload;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Optional;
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
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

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
        int frame = (int) Math.round(Mth.clamp(speedKmh / vehicle.getMaxSpeedKmh() * 56.0, 0, 56));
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

        // Lateral-G indicator layered on the dial face (same position): frames g-6..g6 map to
        // -2..+2 G (left max grip G x2 .. right max lateral G x2).
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        gui.blit(gTex, 0, 0, 0, 0.0f, 0.0f, 32, 32, 32, 32);
        gui.pose().popPose();

        // Gear indicator layered on the dial face (same position): R = reverse, D = drive (moving),
        // N = neutral (stopped).
        String gear = "d";
        if (vehicle.isReversing()) {
            gear = "r";
        } else if (vehicle.getDisplaySpeed() < 0.5) {
            gear = "n";
        }
        ResourceLocation gearTex = ResourceLocation.fromNamespaceAndPath(HaloOmniMotive.MODID, "textures/hud/" + gear + ".png");
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0);
        gui.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        gui.blit(gearTex, 0, 0, 0, 0.0f, 0.0f, 32, 32, 32, 32);
        gui.pose().popPose();

        // Speed number centered on the dial; above 80% of max speed it flashes red/white every 2 ticks.
        int color = 0xFFFFFFFF;
        if (speedKmh >= vehicle.getMaxSpeedKmh() * 0.8 && (mc.level.getGameTime() / 2 & 1) == 0) {
            color = 0xFFFF3030;
        }
        String text = String.valueOf((int) Math.round(speedKmh));
        int tx = x + (size - mc.font.width(text)) / 2;
        int ty = y + (size - mc.font.lineHeight) / 2;
        gui.drawString(mc.font, text, tx, ty, color);
    }

    private static boolean cameraWasFollowing; // whether the velocity-follow was active last tick
    private static KeyMapping dismountKey;     // hold J for 3s to dismount
    private static int dismountHoldTicks;
    private static KeyMapping switchSeatKey;   // press X to move to the next free seat

    // First-person tilt of a rider's view with the vehicle (advanced first-person): the camera banks
    // with the vehicle's visual roll and pitches with its visual pitch. Positive visualPitch = nose up
    // (so the view tilts up = -pitch on the down-positive camera xRot); visualRoll = lean (view banks).
    // Flip the sign constant if the corresponding direction feels inverted in-game.
    private static final float FP_TILT_PITCH = -1.0f;
    private static final float FP_TILT_ROLL = 1.0f;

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
        Vec3 eye = vehicle.firstPersonCameraAnchor(mc.player);
        if (eye == null) {
            return;
        }
        double feetY = eye.y - mc.player.getEyeHeight();
        mc.player.setPos(eye.x, feetY, eye.z);
    }

    // Hold J for 3 seconds to dismount (Shift-dismount is blocked by VehicleWheelEntity.removePassenger
    // for every rider). Runs for the driver AND any passenger, since passengers can't get out any
    // other way.
    private static void updateDismountHold(Minecraft mc) {
        if (dismountKey != null && dismountKey.isDown()) {
            dismountHoldTicks++;
            if (dismountHoldTicks >= 60) {
                dismountHoldTicks = 0;
                PacketDistributor.sendToServer(new DismountVehiclePayload());
            } else {
                // Item-bar hint: 长按 {bound key} 离开 {remaining seconds}
                double remaining = 3.0 - dismountHoldTicks / 20.0;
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
        if (vehicle.getControllingPassenger() != mc.player) {
            return;
        }
        double ky = vehicle.getKickOffsetYaw();
        double kp = vehicle.getKickOffsetPitch();
        double kr = vehicle.getKickOffsetRoll();
        if (ky == 0.0 && kp == 0.0 && kr == 0.0) {
            return;
        }
        event.setYaw((float) (event.getYaw() + ky));
        event.setPitch((float) (event.getPitch() + kp));
        event.setRoll((float) (event.getRoll() + kr)); // tilt the view too
    }

    // FOV scales with speed while driving (+0 at rest .. +30 at max speed); off the vehicle (or
    // any non-driving state) the event is untouched, so the original FOV is restored naturally.
    @SubscribeEvent
    static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleWheelEntity vehicle)) {
            return;
        }
        if (vehicle.getControllingPassenger() != mc.player) {
            return;
        }
        double ratio = Mth.clamp(vehicle.getDisplaySpeed() / (vehicle.getMaxSpeedKmh() / 3.6), 0.0, 1.0);
        event.setFOV(event.getFOV() + ratio * 30.0);
    }
}
