package com.cmhh.haloomnimotive;

import com.cmhh.haloomnimotive.block.entity.client.DesignDeskRenderer;
import com.cmhh.haloomnimotive.block.entity.client.LatheRenderer;
import com.cmhh.haloomnimotive.entity.client.M12Renderer;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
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
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HaloOmniMotive.DESIGN_DESK_BE.get(), DesignDeskRenderer::new);
        event.registerBlockEntityRenderer(HaloOmniMotive.LATHE_BE.get(), LatheRenderer::new);
        event.registerEntityRenderer(HaloOmniMotive.M12.get(), M12Renderer::new);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Some client setup code
        HaloOmniMotive.LOGGER.info("HELLO FROM CLIENT SETUP");
        HaloOmniMotive.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }
}
