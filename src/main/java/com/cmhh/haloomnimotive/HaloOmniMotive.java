package com.cmhh.haloomnimotive;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.cmhh.haloomnimotive.block.CollisionFillerBlock;
import com.cmhh.haloomnimotive.block.DesignDeskBlock;
import com.cmhh.haloomnimotive.block.LatheBlock;
import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;
import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;
import com.cmhh.haloomnimotive.entity.M12Vehicle;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(HaloOmniMotive.MODID)
public class HaloOmniMotive {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "haloomnimotive";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();
    // Deferred Register to hold Items, registered under the "haloomnimotive" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    // Car key item - used in the vehicle crafting flow to bind and store a vehicle (id "haloomnimotive:carkey")
    public static final DeferredItem<Item> CAR_KEY = ITEMS.register("carkey", () -> new Item(new Item.Properties().stacksTo(1)));

    // Deferred Register to hold Blocks, registered under the "haloomnimotive" namespace
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    // Deferred Register to hold BlockEntityTypes, registered under the "haloomnimotive" namespace
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    // Design desk block - block entity animated via GeckoLib, custom model/texture (placeholders for now)
    public static final DeferredBlock<DesignDeskBlock> DESIGN_DESK_BLOCK = BLOCKS.register("design_desk",
            () -> new DesignDeskBlock(BlockBehaviour.Properties.of().strength(2.0f).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DesignDeskBlockEntity>> DESIGN_DESK_BE = BLOCK_ENTITY_TYPES.register("design_desk",
            () -> BlockEntityType.Builder.of(DesignDeskBlockEntity::new, DESIGN_DESK_BLOCK.get()).build(null));
    public static final DeferredItem<BlockItem> DESIGN_DESK_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("design_desk", DESIGN_DESK_BLOCK);

    // Lathe block - block entity animated via GeckoLib, custom model/texture (placeholders for now)
    public static final DeferredBlock<LatheBlock> LATHE_BLOCK = BLOCKS.register("lathe",
            () -> new LatheBlock(BlockBehaviour.Properties.of().strength(2.0f).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LatheBlockEntity>> LATHE_BE = BLOCK_ENTITY_TYPES.register("lathe",
            () -> BlockEntityType.Builder.of(LatheBlockEntity::new, LATHE_BLOCK.get()).build(null));
    public static final DeferredItem<BlockItem> LATHE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("lathe", LATHE_BLOCK);

    // Invisible structural block filling the non-master cells of multi-block machines (no item, not obtainable)
    public static final DeferredBlock<CollisionFillerBlock> COLLISION_FILLER_BLOCK = BLOCKS.register("collision_filler",
            () -> new CollisionFillerBlock(BlockBehaviour.Properties.of()
                    .strength(3.0f)
                    .noLootTable()
                    .noOcclusion()
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .isValidSpawn((state, level, pos, entityType) -> false)));

    // Deferred Register to hold EntityTypes, registered under the "haloomnimotive" namespace
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);

    // M12 warthog vehicle entity (early driving physics, see docs/physics.md).
    // Vanilla-style square collision box (width x width x height), bottom at the entity position.
    public static final DeferredHolder<EntityType<?>, EntityType<M12Vehicle>> M12 = ENTITY_TYPES.register("m12",
            () -> EntityType.Builder.<M12Vehicle>of(M12Vehicle::new, MobCategory.MISC)
                    .sized(M12Vehicle.WIDTH, M12Vehicle.HEIGHT)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("m12"));

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public HaloOmniMotive(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(HaloOmniMotive::registerPayloads);

        // Register the Deferred Registers to the mod event bus so items/blocks/block entity types/entity types get registered
        ITEMS.register(modEventBus);
        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (HaloOmniMotive) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    // Register custom payloads (hold-J to dismount the M12).
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(
                DismountVehiclePayload.TYPE,
                DismountVehiclePayload.STREAM_CODEC,
                DismountVehiclePayload::handle);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.LOG_DIRT_BLOCK.getAsBoolean()) {
            LOGGER.info("DIRT BLOCK >> {}", BuiltInRegistries.BLOCK.getKey(Blocks.DIRT));
        }

        LOGGER.info("{}{}", Config.MAGIC_NUMBER_INTRODUCTION.get(), Config.MAGIC_NUMBER.getAsInt());

        Config.ITEM_STRINGS.get().forEach((item) -> LOGGER.info("ITEM >> {}", item));
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }
}
