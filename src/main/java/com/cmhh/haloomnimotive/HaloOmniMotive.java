package com.cmhh.haloomnimotive;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.cmhh.haloomnimotive.block.CollisionFillerBlock;
import com.cmhh.haloomnimotive.block.DesignDeskBlock;
import com.cmhh.haloomnimotive.block.LatheBlock;
import com.cmhh.haloomnimotive.block.GasStationBlock;
import com.cmhh.haloomnimotive.block.StudioCmdBlock;
import com.cmhh.haloomnimotive.block.StudioMarkBlock;
import com.cmhh.haloomnimotive.block.entity.GasStationBlockEntity;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;
import com.cmhh.haloomnimotive.block.entity.StudioMarkBlockEntity;
import net.minecraft.world.level.block.SoundType;
import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;
import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;
import com.cmhh.haloomnimotive.command.VehicleCommands;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.item.StudioCmdBlockItem;
import com.cmhh.haloomnimotive.menu.DesignDeskMenu;
import com.cmhh.haloomnimotive.menu.LatheMenu;
import com.cmhh.haloomnimotive.menu.StudioCmdMenu;
import com.cmhh.haloomnimotive.menu.VehicleMenu;
import com.cmhh.haloomnimotive.network.CreateVehiclePayload;
import com.cmhh.haloomnimotive.network.DesignDeskHintPayload;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.network.GenerateBlueprintPayload;
import com.cmhh.haloomnimotive.network.GunnerAimPayload;
import com.cmhh.haloomnimotive.network.LatheCountsPayload;
import com.cmhh.haloomnimotive.network.LatheRequestPayload;
import com.cmhh.haloomnimotive.network.StudioEditPayload;
import com.cmhh.haloomnimotive.network.StudioInfoPayload;
import com.cmhh.haloomnimotive.network.StudioRefreshPayload;
import com.cmhh.haloomnimotive.network.StudioTuneInfoPayload;
import com.cmhh.haloomnimotive.network.StudioResizePayload;
import com.cmhh.haloomnimotive.network.StudioTunePayload;
import com.cmhh.haloomnimotive.network.SwitchSeatPayload;
import com.cmhh.haloomnimotive.network.SwitchWeaponPayload;
import com.cmhh.haloomnimotive.network.VehicleBrakeStatePayload;
import com.cmhh.haloomnimotive.network.VehicleHullStatePayload;
import com.cmhh.haloomnimotive.network.VehicleImpactEventPayload;
import com.cmhh.haloomnimotive.network.VehicleActionPayload;
import com.cmhh.haloomnimotive.network.VehicleInfoPayload;
import com.cmhh.haloomnimotive.network.VehicleMotionStatePayload;
import com.cmhh.haloomnimotive.network.VehicleFirePayload;
import com.cmhh.haloomnimotive.network.VehicleTunePayload;
import com.cmhh.haloomnimotive.network.WeaponImpactSoundPayload;
import com.cmhh.haloomnimotive.pack.PackManager;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.cmhh.haloomnimotive.fluid.FuelFluidBlock;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(HaloOmniMotive.MODID)
public class HaloOmniMotive {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "haloomnimotive";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();
    // Deferred Register to hold Items, registered under the "haloomnimotive" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    // Car key item - right-click a vehicle to store its config in the key, right-click a block to respawn it.
    public static final DeferredItem<CarKeyItem> CAR_KEY = ITEMS.register("carkey", () -> new CarKeyItem(new Item.Properties().stacksTo(1)));

    // Blueprint item - blank paper until the design desk writes a design into it (non-stackable).
    public static final DeferredItem<BlueprintItem> BLUE_PRINT = ITEMS.register("blue_print", () -> new BlueprintItem(new Item.Properties().stacksTo(1)));

    // Ammo material items for the turret system. Crafted on a crafting table: copper ingot +
    // gunpowder form the primer, the primer is then built into a large-caliber cartridge.
    public static final DeferredItem<Item> PRIMER = ITEMS.register("primer", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> LARGE_CALIBER_BULLET = ITEMS.register("large_caliber_bullet", () -> new Item(new Item.Properties().stacksTo(64)));
    // Armor-piercing round: the core is the lathe-turned penetrator, the finished round is
    // core + propellant + primer. Both are plain materials, no custom behaviour.
    public static final DeferredItem<Item> AP_BULLET_CORE = ITEMS.register("ap_bullet_core", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> AP_BULLET = ITEMS.register("ap_bullet", () -> new Item(new Item.Properties().stacksTo(64)));
    // Rocket round: the fuse is the impact trigger, the rocket itself is fuse + TNT warhead +
    // propellant + primer. Plain materials too - the blast comes from the weapon's `explosion` spec.
    public static final DeferredItem<Item> FUSE = ITEMS.register("fuse", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> ROCKET = ITEMS.register("rocket", () -> new Item(new Item.Properties().stacksTo(64)));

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

    // Studio console: two blocks tall, four-way facing, and the host of the studio GUI. Since 2026-12-28
    // it carries its own area (width x depth, default 3x3 behind the console) - the studio_base floor block
    // and its scanning have been removed.
    public static final DeferredBlock<StudioCmdBlock> STUDIO_CMD_BLOCK = BLOCKS.register("studio_cmd",
            () -> new StudioCmdBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.5F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StudioCmdBlockEntity>> STUDIO_CMD_BE =
            BLOCK_ENTITY_TYPES.register("studio_cmd",
                    () -> BlockEntityType.Builder.of(StudioCmdBlockEntity::new, STUDIO_CMD_BLOCK.get()).build(null));
    public static final DeferredItem<BlockItem> STUDIO_CMD_BLOCK_ITEM = ITEMS.register("studio_cmd",
            () -> new StudioCmdBlockItem(STUDIO_CMD_BLOCK.get(), new Item.Properties()));

    // Studio area corner mark: an internal, non-colliding visual block (no item) placed by the console
    // block entity at the four corners of the working area. Drawn by StudioMarkRenderer from the mark geo.
    public static final DeferredBlock<StudioMarkBlock> STUDIO_MARK_BLOCK = BLOCKS.register("studio_mark",
            () -> new StudioMarkBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(-1.0F, 3600000.0F)
                    .sound(SoundType.STONE)
                    .noCollission()
                    .noOcclusion()
                    .noLootTable()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    // 2026-12-29: the corner marks glow like torches (user: "应该发出和火把一样的光").
                    .lightLevel(state -> 14)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StudioMarkBlockEntity>> STUDIO_MARK_BE =
            BLOCK_ENTITY_TYPES.register("studio_mark",
                    () -> BlockEntityType.Builder.of(StudioMarkBlockEntity::new, STUDIO_MARK_BLOCK.get()).build(null));

    // Gas station: a three-block-tall column holding EITHER one liquid fuel (16 buckets) OR electricity
    // (1600 FE), never two - see GasStationBlockEntity. A station placed anywhere inside a studio footprint
    // is detected by that console and listed as its own "加油站N" page.
    public static final DeferredBlock<GasStationBlock> GAS_STATION_BLOCK = BLOCKS.register("gas_station",
            () -> new GasStationBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasStationBlockEntity>> GAS_STATION_BE =
            BLOCK_ENTITY_TYPES.register("gas_station",
                    () -> BlockEntityType.Builder.of(GasStationBlockEntity::new, GAS_STATION_BLOCK.get()).build(null));
    public static final DeferredItem<BlockItem> GAS_STATION_BLOCK_ITEM =
            ITEMS.registerSimpleBlockItem("gas_station", GAS_STATION_BLOCK);

    // --- Liquid fuels (diesel / gasoline) ---------------------------------------------------------
    // Two BaseFlowingFluid pairs tuned to WATER's numbers (spread 4, one level per block, 5-tick cadence),
    // plus their fluid types, fluid blocks (see FuelFluidBlock for the ignition / water rules) and buckets.
    // The bucket ITEM texture is assets/haloomnimotive/textures/item/tank.png for both of them.
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, MODID);

    // Fluid TYPES carry the physics of the liquid: same density/viscosity as water so it flows identically.
    public static final DeferredHolder<FluidType, FluidType> DIESEL_TYPE = FLUID_TYPES.register("diesel",
            () -> new FluidType(FluidType.Properties.create().descriptionId("diesel").density(1000)
                    .viscosity(1000).motionScale(0.014D).canDrown(false)));
    public static final DeferredHolder<FluidType, FluidType> GASOLINE_TYPE = FLUID_TYPES.register("gasoline",
            () -> new FluidType(FluidType.Properties.create().descriptionId("gasoline").density(1000)
                    .viscosity(1000).motionScale(0.014D).canDrown(false)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> DIESEL =
            FLUIDS.register("diesel", () -> new BaseFlowingFluid.Source(dieselProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_DIESEL =
            FLUIDS.register("flowing_diesel", () -> new BaseFlowingFluid.Flowing(dieselProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> GASOLINE =
            FLUIDS.register("gasoline", () -> new BaseFlowingFluid.Source(gasolineProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_GASOLINE =
            FLUIDS.register("flowing_gasoline", () -> new BaseFlowingFluid.Flowing(gasolineProperties()));

    // The blocks that put the fluid in the world. `randomTicks()` is what makes a pool look for a spark.
    public static final DeferredBlock<FuelFluidBlock> DIESEL_BLOCK = BLOCKS.register("diesel",
            () -> new FuelFluidBlock(DIESEL.get(), liquidFuelProperties(MapColor.COLOR_YELLOW), 3.0F));
    public static final DeferredBlock<FuelFluidBlock> GASOLINE_BLOCK = BLOCKS.register("gasoline",
            () -> new FuelFluidBlock(GASOLINE.get(), liquidFuelProperties(MapColor.COLOR_YELLOW), 4.0F));

    public static final DeferredItem<BucketItem> DIESEL_BUCKET = ITEMS.register("diesel_bucket",
            () -> new BucketItem(DIESEL.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    public static final DeferredItem<BucketItem> GASOLINE_BUCKET = ITEMS.register("gasoline_bucket",
            () -> new BucketItem(GASOLINE.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

    // Water-like block settings, plus `randomTicks()` (the once-in-a-while spark check in FuelFluidBlock).
    private static BlockBehaviour.Properties liquidFuelProperties(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).replaceable().noCollission().strength(100.0F)
                .pushReaction(PushReaction.DESTROY).noLootTable().liquid().randomTicks();
    }

    // Built lazily: the properties need the fluid/block/bucket holders, which are created above them.
    private static BaseFlowingFluid.Properties dieselProperties;

    private static BaseFlowingFluid.Properties dieselProperties() {
        if (dieselProperties == null) {
            dieselProperties = new BaseFlowingFluid.Properties(DIESEL_TYPE, DIESEL, FLOWING_DIESEL)
                    .block(DIESEL_BLOCK).bucket(DIESEL_BUCKET)
                    // WATER's numbers, so it spreads and settles exactly like water.
                    .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(5).explosionResistance(100.0F);
        }
        return dieselProperties;
    }

    private static BaseFlowingFluid.Properties gasolineProperties;

    private static BaseFlowingFluid.Properties gasolineProperties() {
        if (gasolineProperties == null) {
            gasolineProperties = new BaseFlowingFluid.Properties(GASOLINE_TYPE, GASOLINE, FLOWING_GASOLINE)
                    .block(GASOLINE_BLOCK).bucket(GASOLINE_BUCKET)
                    .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(5).explosionResistance(100.0F);
        }
        return gasolineProperties;
    }

    // Invisible structural block filling the non-master cells of multi-block machines (no item, not obtainable)
    public static final DeferredBlock<CollisionFillerBlock> COLLISION_FILLER_BLOCK = BLOCKS.register("collision_filler",
            () -> new CollisionFillerBlock(BlockBehaviour.Properties.of()
                    .strength(3.0f)
                    .noLootTable()
                    .noOcclusion()
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .isValidSpawn((state, level, pos, entityType) -> false)));

    // Deferred Register to hold MenuTypes, registered under the "haloomnimotive" namespace
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    // Design desk GUI menu - opened by right-clicking the block (see DesignDeskScreen).
    public static final DeferredHolder<MenuType<?>, MenuType<DesignDeskMenu>> DESIGN_DESK_MENU =
            MENUS.register("design_desk", () -> new MenuType<>((id, inv) -> new DesignDeskMenu(id, inv), FeatureFlags.DEFAULT_FLAGS));

    // Lathe GUI menu - opened by right-clicking the block (see LatheScreen). The server builds it via
    // LatheBlockEntity.createMenu with the real block position; this factory runs on the client.
    public static final DeferredHolder<MenuType<?>, MenuType<LatheMenu>> LATHE_MENU =
            MENUS.register("lathe", () -> new MenuType<>(LatheMenu::new, FeatureFlags.DEFAULT_FLAGS));

    // Studio console GUI menu - opened by right-clicking the console (see StudioCmdScreen). No slots: it only
    // forwards the block position so the screen can ask the server for a fresh scan.
    //
    // IMenuTypeExtension, NOT a plain MenuType: opening the GUI sends the block position, and the client-side
    // factory must READ that buffer. With a plain MenuType the extra data was never consumed, which is what
    // crashed the client when the console GUI was opened.
    public static final DeferredHolder<MenuType<?>, MenuType<StudioCmdMenu>> STUDIO_CMD_MENU =
            MENUS.register("studio_cmd", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new StudioCmdMenu(id, inv, buf.readBlockPos())));

    // Vehicle GUI menu - opened by sneak-right-clicking the vehicle or pressing E while riding (see
    // VehicleScreen). No slots: it only carries the vehicle ENTITY id so the client can resolve it in its own
    // level, and the server writes that id into the open-screen buffer.
    public static final DeferredHolder<MenuType<?>, MenuType<VehicleMenu>> VEHICLE_MENU =
            MENUS.register("vehicle", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new VehicleMenu(id, inv, buf.readVarInt())));

    // Deferred Register to hold EntityTypes, registered under the "haloomnimotive" namespace
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);

    // Generic wheel-physics vehicle entity; appearance + physics are content-pack driven (the synced
    // `vehicle` id resolves through the pack registry, see docs/architecture.md §4). Vanilla-style square
    // collision box (width x width x height), bottom at the entity position.
    //
    // The size here is only the FALLBACK: each chassis authors its real box in its own `hitbox` field
    // (data/base/<id>.json, see HitboxDef) and VehicleWheelEntity.getDimensions() answers with that. These
    // defaults are what an unresolved instance uses - a design-desk preview, or a vehicle whose id has not
    // synced yet - and what a chassis that authors no `hitbox` resolves to.
    public static final DeferredHolder<EntityType<?>, EntityType<VehicleWheelEntity>> VEHICLE_WHEEL =
            ENTITY_TYPES.register("vehicle_wheel",
                    () -> EntityType.Builder.<VehicleWheelEntity>of(VehicleWheelEntity::new, MobCategory.MISC)
                            .sized(VehicleWheelEntity.DEFAULT_WIDTH, VehicleWheelEntity.DEFAULT_HEIGHT)
                            .clientTrackingRange(16)
                            .updateInterval(1)
                            .build("vehicle_wheel"));

    // Large-caliber bullet projectile (S1-4 turret ammunition, see entity/LargeCaliberBulletEntity).
    // Tiny, high update rate; the turret code spawns it via LargeCaliberBulletEntity.shoot(...).
    public static final DeferredHolder<EntityType<?>, EntityType<LargeCaliberBulletEntity>> LARGE_CALIBER_BULLET_ENTITY =
            ENTITY_TYPES.register("large_caliber_bullet",
                    () -> EntityType.Builder.<LargeCaliberBulletEntity>of(LargeCaliberBulletEntity::new, MobCategory.MISC)
                            .sized(0.2f, 0.2f)
                            .clientTrackingRange(8)
                            .updateInterval(2)
                            .build("large_caliber_bullet"));

    // Data-driven damage type for the large-caliber round (data/haloomnimotive/damage_type/
    // large_caliber_bullet.json): credits the gunner as the killer and interacts like a projectile.
    public static final ResourceKey<DamageType> LARGE_CALIBER_BULLET_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    ResourceLocation.fromNamespaceAndPath(MODID, "large_caliber_bullet"));

    // Data-driven damage type for the vehicle hull running a living entity over (data/haloomnimotive/
    // damage_type/vehicle_crush.json): the vehicle is the direct entity and its driver the cause, so
    // the death message and kill credit point at the driver when there is one.
    public static final ResourceKey<DamageType> VEHICLE_CRUSH_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE,
                    ResourceLocation.fromNamespaceAndPath(MODID, "vehicle_crush"));

    // Deferred Register to hold creative mode tabs, registered under the "haloomnimotive" namespace.
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // Creative tab named after the mod (localized) with the car key as its icon, holding the mod's items.
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB =
            CREATIVE_TABS.register("haloomnimotive", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.haloomnimotive"))
                    .icon(() -> new ItemStack(CAR_KEY.get()))
                    .displayItems((params, output) -> {
                        output.accept(CAR_KEY.get());
                        output.accept(BLUE_PRINT.get());
                        output.accept(DESIGN_DESK_BLOCK_ITEM.get());
                        output.accept(LATHE_BLOCK_ITEM.get());
                        output.accept(PRIMER.get());
                        output.accept(LARGE_CALIBER_BULLET.get());
                        output.accept(AP_BULLET_CORE.get());
                        output.accept(AP_BULLET.get());
                        output.accept(FUSE.get());
                        output.accept(ROCKET.get());
                        output.accept(STUDIO_CMD_BLOCK_ITEM.get());
                        output.accept(GAS_STATION_BLOCK_ITEM.get());
                        output.accept(DIESEL_BUCKET.get());
                        output.accept(GASOLINE_BUCKET.get());
                    })
                    .build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public HaloOmniMotive(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(HaloOmniMotive::registerPayloads);
        modEventBus.addListener(HaloOmniMotive::registerCapabilities);

        // Register the Deferred Registers to the mod event bus so items/blocks/block entity types/entity types/menus get registered
        ITEMS.register(modEventBus);
        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        MENUS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        FLUID_TYPES.register(modEventBus);
        FLUIDS.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (HaloOmniMotive) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);
        // Debug/test commands (RegisterCommandsEvent is a game-bus event).
        NeoForge.EVENT_BUS.addListener(VehicleCommands::register);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    // Block capabilities: the gas station exposes its tank and its battery through the standard NeoForge
    // handlers, so pipes/cables/buckets of any other mod work with it (see GasStationBlockEntity).
    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                GAS_STATION_BE.get(), (be, side) -> be);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                GAS_STATION_BE.get(), (be, side) -> be);
    }
    // Register custom payloads: hold-J to dismount, design desk generates a written blueprint.
    // Version 2 added VehicleMotionStatePayload / VehicleImpactEventPayload; version 3 added the
    // lathe's LatheRequestPayload / LatheCountsPayload; version 4 added the vehicle GUI's
    // VehicleActionPayload / VehicleInfoPayload (and then changed VehicleInfoPayload's layout: per-part
    // repair cooldowns + the running repair direction code); version 5 added VehicleBrakeStatePayload;
    // version 6 added VehicleHullStatePayload (driver -> server hull pose). Bumping the registrar makes an
    // old client fail the handshake instead of silently misreading the panel.
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("6").playToServer(
                DismountVehiclePayload.TYPE,
                DismountVehiclePayload.STREAM_CODEC,
                DismountVehiclePayload::handle);
        event.registrar("6").playToServer(
                GenerateBlueprintPayload.TYPE,
                GenerateBlueprintPayload.STREAM_CODEC,
                GenerateBlueprintPayload::handle);
        event.registrar("6").playToServer(
                CreateVehiclePayload.TYPE,
                CreateVehiclePayload.STREAM_CODEC,
                CreateVehiclePayload::handle);
        // Lathe material counts: the screen requests them (on open and once per second) because
        // adjacent chest inventories are not otherwise synced to the client.
        event.registrar("6").playToServer(
                LatheRequestPayload.TYPE,
                LatheRequestPayload.STREAM_CODEC,
                LatheRequestPayload::handle);
        event.registrar("6").playToClient(
                LatheCountsPayload.TYPE,
                LatheCountsPayload.STREAM_CODEC,
                LatheCountsPayload::handle);
        // Studio console: the big button (and opening the screen) asks for a re-scan; the server answers with
        // the row list. The refresh MUST be registered playToServer - an unregistered direction throws
        // "may not be sent to the server" the moment the screen opens.
        event.registrar("6").playToServer(
                StudioRefreshPayload.TYPE,
                StudioRefreshPayload.STREAM_CODEC,
                StudioRefreshPayload::handle);
        event.registrar("6").playToClient(
                StudioInfoPayload.TYPE,
                StudioInfoPayload.STREAM_CODEC,
                StudioInfoPayload::handle);
        event.registrar("6").playToServer(
                StudioEditPayload.TYPE,
                StudioEditPayload.STREAM_CODEC,
                StudioEditPayload::handle);
        // Studio console "载具调教" page: the apply request (client -> server) and the tune info /
        // per-vehicle tune broadcasts (server -> client). See StudioTunePayload / StudioTuneInfoPayload
        // / VehicleTunePayload.
        event.registrar("6").playToServer(
                StudioTunePayload.TYPE,
                StudioTunePayload.STREAM_CODEC,
                StudioTunePayload::handle);
        event.registrar("6").playToClient(
                StudioTuneInfoPayload.TYPE,
                StudioTuneInfoPayload.STREAM_CODEC,
                StudioTuneInfoPayload::handle);
        event.registrar("6").playToClient(
                VehicleTunePayload.TYPE,
                VehicleTunePayload.STREAM_CODEC,
                VehicleTunePayload::handle);
        // Studio console RESIZE push (server -> client): the live size change must reach the
        // already-loaded clients without waiting for a chunk resync (2026-12-29 resize glow bug).
        event.registrar("6").playToClient(
                StudioResizePayload.TYPE,
                StudioResizePayload.STREAM_CODEC,
                StudioResizePayload::handle);
        // Vehicle GUI: one client->server action payload (refresh / repair / open / open-storage) and one
        // server->client panel payload. Both directions must be registered or opening the screen throws.
        event.registrar("6").playToServer(
                VehicleActionPayload.TYPE,
                VehicleActionPayload.STREAM_CODEC,
                VehicleActionPayload::handle);
        event.registrar("6").playToClient(
                VehicleInfoPayload.TYPE,
                VehicleInfoPayload.STREAM_CODEC,
                VehicleInfoPayload::handle);
        event.registrar("6").playToServer(
                SwitchSeatPayload.TYPE,
                SwitchSeatPayload.STREAM_CODEC,
                SwitchSeatPayload::handle);
        event.registrar("6").playToServer(
                SwitchWeaponPayload.TYPE,
                SwitchWeaponPayload.STREAM_CODEC,
                SwitchWeaponPayload::handle);
        event.registrar("6").playToServer(
                VehicleFirePayload.TYPE,
                VehicleFirePayload.STREAM_CODEC,
                VehicleFirePayload::handle);
        event.registrar("6").playToServer(
                GunnerAimPayload.TYPE,
                GunnerAimPayload.STREAM_CODEC,
                GunnerAimPayload::handle);
        event.registrar("6").playToClient(
                DesignDeskHintPayload.TYPE,
                DesignDeskHintPayload.STREAM_CODEC,
                DesignDeskHintPayload::handle);
        // The one sound event the client cannot recompute: a weapon impact's damage and kill are
        // server-authoritative, so the crew's hit / super_hit / kill one-shot is pushed from the server
        // (see WeaponImpactSoundPayload).
        event.registrar("6").playToClient(
                WeaponImpactSoundPayload.TYPE,
                WeaponImpactSoundPayload.STREAM_CODEC,
                WeaponImpactSoundPayload::handle);
        // Brake-light state for the `light_bloom` condition (S pedal, reverse brake, or handbrake).
        event.registrar("6").playToClient(
                VehicleBrakeStatePayload.TYPE,
                VehicleBrakeStatePayload.STREAM_CODEC,
                VehicleBrakeStatePayload::handle);
        // Motion state / one-shot events that only a remote observer needs (it does not run physics).
        event.registrar("6").playToClient(
                VehicleMotionStatePayload.TYPE,
                VehicleMotionStatePayload.STREAM_CODEC,
                VehicleMotionStatePayload::handle);
        event.registrar("6").playToClient(
                VehicleImpactEventPayload.TYPE,
                VehicleImpactEventPayload.STREAM_CODEC,
                VehicleImpactEventPayload::handle);
        // Driver -> server: the hull pose that client is actually drawing (the rollover fit is chaotic enough
        // that the two sides drift apart, and the hull jumped when the server's pose took over on dismount).
        event.registrar("6").playToServer(
                VehicleHullStatePayload.TYPE,
                VehicleHullStatePayload.STREAM_CODEC,
                VehicleHullStatePayload::handle);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // Copy bundled packs (default_vehicle) to config/haloomnimotive/packs/ on first run, so they
        // exist on disk before the client resource pack repository is built (their assets/ then load
        // as a normal disk resource pack). Pack definitions themselves are loaded lazily by
        // PackManager on first resolve (server and client both run it).
        PackManager.ensureBundledPacksOnDisk();
        LOGGER.info("Halo OmniMotive common setup");
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Load/validate content packs eagerly so data errors show up at startup instead of on first use.
        PackManager.init();
    }
}
