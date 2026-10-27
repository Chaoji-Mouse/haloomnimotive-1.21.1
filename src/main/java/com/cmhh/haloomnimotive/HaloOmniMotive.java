package com.cmhh.haloomnimotive;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import com.cmhh.haloomnimotive.block.CollisionFillerBlock;
import com.cmhh.haloomnimotive.block.DesignDeskBlock;
import com.cmhh.haloomnimotive.block.LatheBlock;
import com.cmhh.haloomnimotive.block.entity.DesignDeskBlockEntity;
import com.cmhh.haloomnimotive.block.entity.LatheBlockEntity;
import com.cmhh.haloomnimotive.command.VehicleCommands;
import com.cmhh.haloomnimotive.entity.LargeCaliberBulletEntity;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.item.BlueprintItem;
import com.cmhh.haloomnimotive.item.CarKeyItem;
import com.cmhh.haloomnimotive.menu.DesignDeskMenu;
import com.cmhh.haloomnimotive.menu.LatheMenu;
import com.cmhh.haloomnimotive.network.CreateVehiclePayload;
import com.cmhh.haloomnimotive.network.DesignDeskHintPayload;
import com.cmhh.haloomnimotive.network.DismountVehiclePayload;
import com.cmhh.haloomnimotive.network.GenerateBlueprintPayload;
import com.cmhh.haloomnimotive.network.GunnerAimPayload;
import com.cmhh.haloomnimotive.network.LatheCountsPayload;
import com.cmhh.haloomnimotive.network.LatheRequestPayload;
import com.cmhh.haloomnimotive.network.SwitchSeatPayload;
import com.cmhh.haloomnimotive.network.SwitchWeaponPayload;
import com.cmhh.haloomnimotive.network.VehicleBrakeStatePayload;
import com.cmhh.haloomnimotive.network.VehicleImpactEventPayload;
import com.cmhh.haloomnimotive.network.VehicleMotionStatePayload;
import com.cmhh.haloomnimotive.network.VehicleFirePayload;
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
                    })
                    .build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public HaloOmniMotive(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(HaloOmniMotive::registerPayloads);

        // Register the Deferred Registers to the mod event bus so items/blocks/block entity types/entity types/menus get registered
        ITEMS.register(modEventBus);
        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        MENUS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (HaloOmniMotive) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);
        // Debug/test commands (RegisterCommandsEvent is a game-bus event).
        NeoForge.EVENT_BUS.addListener(VehicleCommands::register);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    // Register custom payloads: hold-J to dismount, design desk generates a written blueprint.
    // Version 2 added VehicleMotionStatePayload / VehicleImpactEventPayload; version 3 added the
    // lathe's LatheRequestPayload / LatheCountsPayload. Bumping the registrar makes an old client fail
    // the handshake instead of silently missing the new remote-state stream.
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToServer(
                DismountVehiclePayload.TYPE,
                DismountVehiclePayload.STREAM_CODEC,
                DismountVehiclePayload::handle);
        event.registrar("3").playToServer(
                GenerateBlueprintPayload.TYPE,
                GenerateBlueprintPayload.STREAM_CODEC,
                GenerateBlueprintPayload::handle);
        event.registrar("3").playToServer(
                CreateVehiclePayload.TYPE,
                CreateVehiclePayload.STREAM_CODEC,
                CreateVehiclePayload::handle);
        // Lathe material counts: the screen requests them (on open and once per second) because
        // adjacent chest inventories are not otherwise synced to the client.
        event.registrar("3").playToServer(
                LatheRequestPayload.TYPE,
                LatheRequestPayload.STREAM_CODEC,
                LatheRequestPayload::handle);
        event.registrar("3").playToClient(
                LatheCountsPayload.TYPE,
                LatheCountsPayload.STREAM_CODEC,
                LatheCountsPayload::handle);
        event.registrar("3").playToServer(
                SwitchSeatPayload.TYPE,
                SwitchSeatPayload.STREAM_CODEC,
                SwitchSeatPayload::handle);
        event.registrar("3").playToServer(
                SwitchWeaponPayload.TYPE,
                SwitchWeaponPayload.STREAM_CODEC,
                SwitchWeaponPayload::handle);
        event.registrar("3").playToServer(
                VehicleFirePayload.TYPE,
                VehicleFirePayload.STREAM_CODEC,
                VehicleFirePayload::handle);
        event.registrar("3").playToServer(
                GunnerAimPayload.TYPE,
                GunnerAimPayload.STREAM_CODEC,
                GunnerAimPayload::handle);
        event.registrar("3").playToClient(
                DesignDeskHintPayload.TYPE,
                DesignDeskHintPayload.STREAM_CODEC,
                DesignDeskHintPayload::handle);
        // The one sound event the client cannot recompute: a weapon impact's damage and kill are
        // server-authoritative, so the crew's hit / super_hit / kill one-shot is pushed from the server
        // (see WeaponImpactSoundPayload).
        event.registrar("3").playToClient(
                WeaponImpactSoundPayload.TYPE,
                WeaponImpactSoundPayload.STREAM_CODEC,
                WeaponImpactSoundPayload::handle);
        // Brake-light state for the `light_bloom` condition (S pedal, reverse brake, or handbrake).
        event.registrar("3").playToClient(
                VehicleBrakeStatePayload.TYPE,
                VehicleBrakeStatePayload.STREAM_CODEC,
                VehicleBrakeStatePayload::handle);
        // Motion state / one-shot events that only a remote observer needs (it does not run physics).
        event.registrar("3").playToClient(
                VehicleMotionStatePayload.TYPE,
                VehicleMotionStatePayload.STREAM_CODEC,
                VehicleMotionStatePayload::handle);
        event.registrar("3").playToClient(
                VehicleImpactEventPayload.TYPE,
                VehicleImpactEventPayload.STREAM_CODEC,
                VehicleImpactEventPayload::handle);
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
