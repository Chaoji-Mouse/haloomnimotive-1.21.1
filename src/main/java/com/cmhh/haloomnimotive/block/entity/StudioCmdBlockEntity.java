package com.cmhh.haloomnimotive.block.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.StudioCmdBlock;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.menu.StudioCmdMenu;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// Block entity of the studio console. Owns the two things the GUI needs:
//
//   1. the STUDIO itself - the horizontal slab of `studio_base` the console is bolted to. Scanned with a
//      flood fill from the block behind the console, bounded to the design's 3x3 .. 16x16 limits, and it must
//      be a FILLED rectangle (area == width * depth);
//   2. the VEHICLE parked on that slab - any vehicle_wheel whose x/z sits inside the slab and whose body is
//      within a couple of blocks of its surface. That vehicle's chassis and equipped parts become the rows
//      the "载具详细" page lists.
public class StudioCmdBlockEntity extends BlockEntity implements GeoBlockEntity, MenuProvider {

    // GeckoLib: the console is drawn by StudioCmdRenderer from assets/haloomnimotive/geo/studio_cmd.geo.json.
    // No animation yet, so the controller list stays empty (GeckoLib still needs the cache).
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animationCache;
    }

    // Design limits for one studio: at least 3x3, at most 16x16 (the ratio is free).
    public static final int MIN_SIDE = 3;
    public static final int MAX_SIDE = 16;
    // Flood-fill guard: a 16x16 floor is 256 blocks, so anything beyond this is not one studio.
    private static final int MAX_SCAN = 4096;

    // Which vehicles are on the floor, keyed by UUID, stamped with the game tick they were first seen
    // inside the slab: the CONSOLE reads the earliest one when several are parked there.
    private final java.util.Map<UUID, Long> parkedSince = new java.util.HashMap<>();

    public StudioCmdBlockEntity(BlockPos pos, BlockState state) {
        super(HaloOmniMotive.STUDIO_CMD_BE.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.haloomnimotive.studio_cmd");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new StudioCmdMenu(containerId, playerInventory, this.worldPosition);
    }

    // A scanned studio: the horizontal slab of floor blocks the console belongs to.
    public record Studio(int minX, int minZ, int maxX, int maxZ, int y, int area) {
        public int width() {
            return this.maxX - this.minX + 1;
        }

        public int depth() {
            return this.maxZ - this.minZ + 1;
        }

        // Inside the 3x3..16x16 window and actually filled (no holes, no extra arms).
        public boolean valid() {
            int w = this.width();
            int d = this.depth();
            return w >= MIN_SIDE && w <= MAX_SIDE && d >= MIN_SIDE && d <= MAX_SIDE && this.area == w * d;
        }
    }

    // Scan the floor this console stands on. Empty when the block behind it is not a studio_base.
    public Optional<Studio> scanStudio() {
        if (this.level == null) {
            return Optional.empty();
        }
        BlockState state = this.getBlockState();
        if (!(state.getBlock() instanceof StudioCmdBlock)) {
            return Optional.empty();
        }
        Direction facing = state.getValue(StudioCmdBlock.FACING);
        BlockPos seed = StudioCmdBlock.findFloorSeed(this.level, this.worldPosition, facing);
        if (seed == null) {
            return Optional.empty();
        }
        return scanFloor(this.level, seed);
    }

    // Flood-fill the connected slab of `studio_base` at `seed`'s Y. Shared with the gas station, which seeds it
    // from the floor cell behind its own back face instead of from a console - a studio can refuel vehicles
    // whether or not a console was ever placed on it.
    public static Optional<Studio> scanFloor(net.minecraft.world.level.Level level, BlockPos seed) {
        if (level == null || seed == null) {
            return Optional.empty();
        }
        int y = seed.getY();
        List<BlockPos> floor = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(seed);
        seen.add(seed);
        int minX = seed.getX(), maxX = seed.getX(), minZ = seed.getZ(), maxZ = seed.getZ();
        while (!queue.isEmpty() && floor.size() < MAX_SCAN) {
            BlockPos cell = queue.poll();
            if (!StudioCmdBlock.isStudioBase(level.getBlockState(cell))) {
                continue;
            }
            floor.add(cell);
            minX = Math.min(minX, cell.getX());
            maxX = Math.max(maxX, cell.getX());
            minZ = Math.min(minZ, cell.getZ());
            maxZ = Math.max(maxZ, cell.getZ());
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos next = cell.relative(dir);
                if (next.getY() == y && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return Optional.of(new Studio(minX, minZ, maxX, maxZ, y, floor.size()));
    }

    // Every vehicle standing on the slab: its own x/z inside the slab and its body close above the surface.
    public static List<VehicleWheelEntity> vehiclesOn(net.minecraft.world.level.Level level, Studio studio) {
        List<VehicleWheelEntity> out = new ArrayList<>();
        if (level == null) {
            return out;
        }
        AABB area = new AABB(studio.minX() - 1.0, studio.y(), studio.minZ() - 1.0,
                studio.maxX() + 2.0, studio.y() + 4.0, studio.maxZ() + 2.0);
        for (VehicleWheelEntity vehicle : level.getEntitiesOfClass(VehicleWheelEntity.class, area)) {
            Vec3 centre = vehicle.position();
            if (centre.x < studio.minX() || centre.x > studio.maxX() + 1
                    || centre.z < studio.minZ() || centre.z > studio.maxZ() + 1) {
                continue;
            }
            if (vehicle.getY() < studio.y() - 0.5 || vehicle.getY() > studio.y() + 3.0) {
                continue;
            }
            out.add(vehicle);
        }
        return out;
    }

    // The vehicle standing on the studio slab (its own x/z inside the slab, its body close above it).
    //
    // When several vehicles are on the floor at once the console reads the FIRST ONE PARKED, not the nearest
    // one. "First parked" is remembered per console as the game tick each vehicle was first seen inside the
    // slab: the earliest entry wins, and a vehicle that leaves is forgotten so the slot frees up. (Picking by
    // distance made the choice flip whenever two vehicles were both close to the middle.)
    public Optional<VehicleWheelEntity> parkedVehicle(Studio studio) {
        if (this.level == null) {
            return Optional.empty();
        }
        List<VehicleWheelEntity> candidates = vehiclesOn(this.level, studio);
        if (candidates.isEmpty()) {
            this.parkedSince.clear();
            return Optional.empty();
        }
        long now = this.level.getGameTime();
        // Forget vehicles that have left, then stamp the ones that just arrived.
        Set<UUID> present = new HashSet<>();
        for (VehicleWheelEntity vehicle : candidates) {
            present.add(vehicle.getUUID());
        }
        this.parkedSince.keySet().removeIf(id -> !present.contains(id));
        for (VehicleWheelEntity vehicle : candidates) {
            this.parkedSince.putIfAbsent(vehicle.getUUID(), now);
        }
        VehicleWheelEntity earliest = null;
        long earliestTick = Long.MAX_VALUE;
        double earliestDistance = Double.MAX_VALUE;
        for (VehicleWheelEntity vehicle : candidates) {
            long since = this.parkedSince.getOrDefault(vehicle.getUUID(), now);
            double d = vehicle.position().distanceToSqr(studio.minX() + studio.width() * 0.5, studio.y() + 0.5,
                    studio.minZ() + studio.depth() * 0.5);
            if (since < earliestTick || (since == earliestTick && d < earliestDistance)) {
                earliestTick = since;
                earliestDistance = d;
                earliest = vehicle;
            }
        }
        return Optional.ofNullable(earliest);
    }

    // Persisted so a reload keeps the parking order instead of re-deciding it on the next query.
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.parkedSince.clear();
        CompoundTag since = tag.getCompound("parked since");
        for (String key : since.getAllKeys()) {
            try {
                this.parkedSince.put(UUID.fromString(key), since.getLong(key));
            } catch (IllegalArgumentException ignored) {
                // a stale/corrupt entry: drop it
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.parkedSince.isEmpty()) {
            CompoundTag since = new CompoundTag();
            this.parkedSince.forEach((id, tick) -> since.putLong(id.toString(), tick));
            tag.put("parked since", since);
        }
    }

    // Server tick (registered by StudioCmdBlock.getTicker): re-scan once a second so a vehicle is stamped with
    // the tick it actually arrived, not with the tick the GUI happened to be opened. Without this, two vehicles
    // already parked when the console is first used would tie and fall back to "nearest".
    private int scanCooldown;

    public void serverTick() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (--this.scanCooldown > 0) {
            return;
        }
        this.scanCooldown = 20;
        this.scanStudio().ifPresent(studio -> {
            if (studio.valid()) {
                this.parkedVehicle(studio); // stamps arrivals / forgets departures
            }
        });
    }
    // One linked gas station, as the GUI needs it: which kind it holds plus the amount/capacity to show on its
    // "加油站N" page.
    public record StationInfo(String kind, int amount, int capacity) {
    }

    // Every gas station attached to this studio: a station connects through its BACK face, which has to touch a
    // block of the floor - so the scan walks the floor cells and checks their horizontal neighbours. Sorted by
    // position so the page numbering (加油站1, 加油站2, ...) is stable between refreshes.
    public List<StationInfo> stationInfos() {
        List<StationInfo> out = new ArrayList<>();
        Optional<Studio> studio = this.scanStudio();
        if (studio.isEmpty() || this.level == null) {
            return out;
        }
        List<BlockPos> stations = new ArrayList<>();
        Studio s = studio.get();
        for (int x = s.minX(); x <= s.maxX(); x++) {
            for (int z = s.minZ(); z <= s.maxZ(); z++) {
                BlockPos floor = new BlockPos(x, s.y(), z);
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    BlockPos neighbour = floor.relative(dir);
                    if (!(this.level.getBlockState(neighbour).getBlock()
                            instanceof com.cmhh.haloomnimotive.block.GasStationBlock station)) {
                        continue;
                    }
                    BlockState state = this.level.getBlockState(neighbour);
                    if (state.getValue(com.cmhh.haloomnimotive.block.GasStationBlock.PART) != 0) {
                        continue;
                    }
                    Direction facing = state.getValue(com.cmhh.haloomnimotive.block.GasStationBlock.FACING);
                    // Back face against THIS floor cell? That is the only connection there is.
                    if (!neighbour.relative(facing.getOpposite()).equals(floor)) {
                        continue;
                    }
                    if (!stations.contains(neighbour)) {
                        stations.add(neighbour);
                    }
                }
            }
        }
        stations.sort(java.util.Comparator.<BlockPos>comparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getZ));
        for (BlockPos pos : stations) {
            if (this.level.getBlockEntity(pos)
                    instanceof com.cmhh.haloomnimotive.block.entity.GasStationBlockEntity station) {
                out.add(new StationInfo(switch (station.kind()) {
                    case DIESEL -> "diesel";
                    case GASOLINE -> "gasoline";
                    case ENERGY -> "energy";
                    case NONE -> "";
                }, station.storedAmount(), station.capacity()));
            }
        }
        return out;
    }
    // One line of the "载具详细" page: a label plus the detail lines shown on hover.
    public record Row(String label, List<String> tooltip) {
    }

    // Everything page 1 lists: the chassis first, then every equipped part in slot order.
    //
    // LOCALISATION: a row's label and each tooltip line are TRANSLATION KEYS with '|' separated arguments
    // (the client resolves them, so the language comes from the client's own lang file, not from whatever the
    // server happens to speak). A line that is not a key is drawn verbatim, and an "icon:<texture>" line is
    // stripped out and used as the row's picture.
    public List<Row> vehicleRows() {
        List<Row> rows = new ArrayList<>();
        Optional<Studio> studio = this.scanStudio();
        if (studio.isEmpty()) {
            rows.add(new Row("haloomnimotive.studio.row.noBase",
                    List.of("k:haloomnimotive.studio.tip.noBase")));
            return rows;
        }
        if (!studio.get().valid()) {
            rows.add(new Row("haloomnimotive.studio.row.badShape", List.of(
                    "k:haloomnimotive.studio.tip.shapeCurrent|" + studio.get().width() + "|" + studio.get().depth()
                            + "|" + studio.get().area(),
                    "k:haloomnimotive.studio.tip.shapeRequirement")));
            return rows;
        }
        Optional<VehicleWheelEntity> vehicle = this.parkedVehicle(studio.get());
        if (vehicle.isEmpty()) {
            rows.add(new Row("haloomnimotive.studio.row.noVehicle", List.of(
                    "k:haloomnimotive.studio.tip.floorSize|" + studio.get().width() + "|" + studio.get().depth(),
                    "k:haloomnimotive.studio.tip.parkFirst")));
            return rows;
        }
        VehicleWheelEntity v = vehicle.get();
        ResolvedVehicle resolved = v.getResolvedVehicle();
        String vehicleId = resolved == null ? "?" : resolved.base().id();
        List<String> chassisTooltip = new ArrayList<>();
        if (resolved == null) {
            chassisTooltip.add("k:haloomnimotive.studio.tip.unresolved");
        } else {
            chassisTooltip.add("k:haloomnimotive.studio.tip.mass|" + Math.round(resolved.mass()));
            chassisTooltip.add("k:haloomnimotive.studio.tip.health|" + Math.round(v.getHealth()) + "|"
                    + Math.round(v.getMaxHealth()));
            chassisTooltip.add("k:haloomnimotive.studio.tip.reliability|"
                    + Math.round(resolved.reliability() * 100.0));
            chassisTooltip.add("k:haloomnimotive.studio.tip.armor|" + fmt(resolved.base().armor().front()) + "|"
                    + fmt(resolved.base().armor().left()) + "|" + fmt(resolved.base().armor().rear()));
            chassisTooltip.add("k:haloomnimotive.studio.tip.floorSize|" + studio.get().width() + "|"
                    + studio.get().depth());
            if (resolved.base().icon() != null) {
                // The chassis card shows the base's PICTURE, not its name spelled out.
                chassisTooltip.add("icon:" + resolved.base().icon());
            }
        }
        rows.add(new Row("chassis|" + vehicleId, chassisTooltip));
        for (Map.Entry<String, PartAppearance> entry : v.getEquippedParts().entrySet()) {
            PartAppearance part = entry.getValue();
            List<String> tooltip = new ArrayList<>();
            tooltip.add("k:haloomnimotive.studio.tip.mass|" + Math.round(part.mass()));
            tooltip.add("k:haloomnimotive.studio.tip.health|" + Math.round(part.health()) + "|"
                    + Math.round(part.health()));
            tooltip.add("k:haloomnimotive.studio.tip.reliability|" + Math.round(part.reliability() * 100.0));
            tooltip.add("k:haloomnimotive.studio.tip.armor|" + fmt(part.armor().front()) + "|"
                    + fmt(part.armor().left()) + "|" + fmt(part.armor().rear()));
            tooltip.add(v.isPartDamaged(entry.getKey())
                    ? "k:haloomnimotive.studio.tip.damaged"
                    : "k:haloomnimotive.studio.tip.intact");
            if (part.icon() != null) {
                tooltip.add("icon:" + part.icon());
            }
            rows.add(new Row("part|" + entry.getKey() + "|" + part.id(), tooltip));
        }
        return rows;
    }

    private static String fmt(double value) {
        return String.valueOf(Math.round(value * 10.0) / 10.0);
    }

    // Convenience for the menu: label + tooltip pairs only (icons are resolved from the label suffix).
    public static String iconOf(List<String> tooltip) {
        for (String line : tooltip) {
            if (line.startsWith("icon:")) {
                return line.substring(5);
            }
        }
        return "";
    }

    public static List<String> textLines(List<String> tooltip) {
        List<String> out = new ArrayList<>();
        for (String line : tooltip) {
            if (!line.startsWith("icon:") && !line.isEmpty()) {
                out.add(line);
            }
        }
        return out;
    }
}
