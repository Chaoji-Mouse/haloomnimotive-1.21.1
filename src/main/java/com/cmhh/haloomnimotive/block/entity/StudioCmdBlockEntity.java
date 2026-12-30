package com.cmhh.haloomnimotive.block.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.GasStationBlock;
import com.cmhh.haloomnimotive.block.StudioCmdBlock;
import com.cmhh.haloomnimotive.block.StudioMarkBlock;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;
import com.cmhh.haloomnimotive.entity.VehicleTuning;
import com.cmhh.haloomnimotive.menu.StudioCmdMenu;
import com.cmhh.haloomnimotive.network.VehicleTunePayload;
import com.cmhh.haloomnimotive.network.StudioResizePayload;
import com.cmhh.haloomnimotive.pack.model.PartAppearance;
import com.cmhh.haloomnimotive.pack.model.ResolvedVehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// Block entity of the studio console. Since 2026-12-28 the studio is NO LONGER a floor of studio_base
// blocks: the console itself stores its rectangle.
//
//   * Default footprint: a width-3 x depth-3 working AREA behind the console plus the front EDGE row the
//     console sits on -> 3 x 4 cells in total. Width/depth can be edited 3..16 from the GUI's last page.
//   * The four corners of the working area are marked by studio_mark blocks (the mark model).
//   * Work blocks (gas stations) are detected anywhere inside the footprint (front edge row included).
//   * Vehicles park inside the working area; that vehicle's chassis and parts become the "载具详细" rows.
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
    public static final int DEFAULT_SIDE = 3;
    // Occupancy clearance checked above a candidate footprint (console is 2 tall, a station 3 tall).
    private static final int CLEARANCE_HEIGHT = 3;
    private static final int SEARCH_RADIUS = MAX_SIDE * 2 + 4;

    public static final String ERROR_RANGE = "haloomnimotive.studio.edit.outOfRange";
    public static final String ERROR_OVERLAP = "haloomnimotive.studio.edit.overlap";
    public static final String ERROR_BLOCKED = "haloomnimotive.studio.edit.blocked";
    public static final String ERROR_IN_WORKSHOP = "haloomnimotive.studio.place.inWorkshop";
    public static final String ERROR_PLACE_OVERLAP = "haloomnimotive.studio.place.overlap";
    public static final String ERROR_PLACE_BLOCKED = "haloomnimotive.studio.place.blocked";
    public static final String NOTICE_UPDATED = "haloomnimotive.studio.edit.updated";
    public static final String NOTICE_NO_VEHICLE = "haloomnimotive.studio.tune.noVehicle";
    public static final String NOTICE_TUNE_UPDATED = "haloomnimotive.studio.tune.updated";

    // Persisted in NBT.
    private int width = DEFAULT_SIDE;
    private int depth = DEFAULT_SIDE;
    // Transient message for the edit page (kept between auto-refreshes of the open GUI).
    private String editNotice = "";

    // Which vehicles are on the floor, keyed by UUID, stamped with the game tick they were first seen
    // inside the area: the CONSOLE reads the earliest one when several are parked there.
    private final Map<UUID, Long> parkedSince = new HashMap<>();

    public StudioCmdBlockEntity(BlockPos pos, BlockState state) {
        super(HaloOmniMotive.STUDIO_CMD_BE.get(), pos, state);
    }

    public int width() {
        return this.width;
    }

    public int depth() {
        return this.depth;
    }

    public String editNotice() {
        return this.editNotice == null ? "" : this.editNotice;
    }

    public void clearEditNotice() {
        this.editNotice = "";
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

    // =================================================================================================
    // The rectangle
    // =================================================================================================

    // A studio region: the working AREA (width x depth behind the console) plus the front EDGE row
    // (the console's row, same width). World axes are always cardinal because FACING is horizontal.
    public static final class Studio {
        private final BlockPos cmdPos;
        private final Direction facing;
        private final int width;
        private final int depth;
        private final int y;
        private final List<BlockPos> areaCells = new ArrayList<>();
        private final List<BlockPos> footprintCells = new ArrayList<>();
        private final List<BlockPos> cornerCells = new ArrayList<>();
        private final Set<BlockPos> areaSet = new HashSet<>();
        private final Set<BlockPos> footprintSet = new HashSet<>();
        private int minX;
        private int minZ;
        private int maxX;
        private int maxZ;

        public Studio(BlockPos cmdPos, Direction facing, int width, int depth) {
            this.cmdPos = cmdPos.immutable();
            this.facing = facing;
            this.width = width;
            this.depth = depth;
            this.y = cmdPos.getY();
            Direction right = facing.getClockWise();
            Direction back = facing.getOpposite();
            int minOff = -(width / 2);
            int first = Integer.MAX_VALUE;
            int last = Integer.MIN_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (int d = 0; d <= depth; d++) {
                for (int off = minOff; off < minOff + width; off++) {
                    BlockPos cell = cmdPos.offset(right.getStepX() * off + back.getStepX() * d, 0,
                            right.getStepZ() * off + back.getStepZ() * d);
                    this.footprintCells.add(cell);
                    this.footprintSet.add(cell);
                    if (d >= 1) {
                        this.areaCells.add(cell);
                        this.areaSet.add(cell);
                        first = Math.min(first, cell.getX());
                        last = Math.max(last, cell.getX());
                        minZ = Math.min(minZ, cell.getZ());
                        maxZ = Math.max(maxZ, cell.getZ());
                    }
                }
            }
            this.minX = first;
            this.maxX = last;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.cornerCells.add(this.cellAt(right, back, minOff, 1));
            this.cornerCells.add(this.cellAt(right, back, minOff + width - 1, 1));
            this.cornerCells.add(this.cellAt(right, back, minOff, depth));
            this.cornerCells.add(this.cellAt(right, back, minOff + width - 1, depth));
        }

        private BlockPos cellAt(Direction right, Direction back, int off, int d) {
            return this.cmdPos.offset(right.getStepX() * off + back.getStepX() * d, 0,
                    right.getStepZ() * off + back.getStepZ() * d);
        }

        public BlockPos cmdPos() {
            return this.cmdPos;
        }

        public Direction facing() {
            return this.facing;
        }

        public int width() {
            return this.width;
        }

        public int depth() {
            return this.depth;
        }

        public int y() {
            return this.y;
        }

        public int area() {
            return this.width * this.depth;
        }

        public int minX() {
            return this.minX;
        }

        public int maxX() {
            return this.maxX;
        }

        public int minZ() {
            return this.minZ;
        }

        public int maxZ() {
            return this.maxZ;
        }

        public List<BlockPos> areaCells() {
            return Collections.unmodifiableList(this.areaCells);
        }

        public List<BlockPos> footprintCells() {
            return Collections.unmodifiableList(this.footprintCells);
        }

        public List<BlockPos> cornerCells() {
            return Collections.unmodifiableList(this.cornerCells);
        }

        public boolean inArea(BlockPos pos) {
            return pos.getY() == this.y && this.areaSet.contains(pos);
        }

        public boolean inFootprint(BlockPos pos) {
            return pos.getY() == this.y && this.footprintSet.contains(pos);
        }

        // Inside the 3x3..16x16 window and actually a filled rectangle.
        public boolean valid() {
            return this.width >= MIN_SIDE && this.width <= MAX_SIDE
                    && this.depth >= MIN_SIDE && this.depth <= MAX_SIDE
                    && this.areaCells.size() == this.width * this.depth;
        }
    }

    public static boolean validSide(int side) {
        return side >= MIN_SIDE && side <= MAX_SIDE;
    }

    private Studio studioFor(int w, int d) {
        Direction facing = this.getBlockState().getValue(StudioCmdBlock.FACING);
        return new Studio(this.worldPosition, facing, w, d);
    }

    // The studio this console defines. No floor scan any more: it is always available for a placed console.
    public Optional<Studio> scanStudio() {
        if (this.level == null) {
            return Optional.empty();
        }
        BlockState state = this.getBlockState();
        if (!(state.getBlock() instanceof StudioCmdBlock)) {
            return Optional.empty();
        }
        return Optional.of(this.studioFor(this.width, this.depth));
    }

    // All other studios whose console can be near enough for their footprint to touch `centre`'s box.
    private static List<Studio> studiosNear(Level level, BlockPos centre, @Nullable StudioCmdBlockEntity exclude) {
        List<Studio> out = new ArrayList<>();
        int r = SEARCH_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                BlockPos p = new BlockPos(centre.getX() + dx, centre.getY(), centre.getZ() + dz);
                BlockState state = level.getBlockState(p);
                if (!state.is(HaloOmniMotive.STUDIO_CMD_BLOCK.get())) {
                    continue;
                }
                if (state.getValue(StudioCmdBlock.HALF) != DoubleBlockHalf.LOWER) {
                    continue;
                }
                if (exclude != null && p.equals(exclude.worldPosition)) {
                    continue;
                }
                if (level.getBlockEntity(p) instanceof StudioCmdBlockEntity other) {
                    other.scanStudio().ifPresent(out::add);
                }
            }
        }
        return out;
    }

    // The studio whose FOOTPRINT (working area + front edge row) contains `pos`, if any.
    public static Optional<Studio> findStudioContaining(Level level, BlockPos pos) {
        if (level == null) {
            return Optional.empty();
        }
        int r = MAX_SIDE + 2;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                BlockPos p = new BlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
                BlockState state = level.getBlockState(p);
                if (!state.is(HaloOmniMotive.STUDIO_CMD_BLOCK.get())
                        || state.getValue(StudioCmdBlock.HALF) != DoubleBlockHalf.LOWER) {
                    continue;
                }
                if (level.getBlockEntity(p) instanceof StudioCmdBlockEntity cmd
                        && cmd.scanStudio().filter(s -> s.inFootprint(pos)).isPresent()) {
                    return cmd.scanStudio();
                }
            }
        }
        return Optional.empty();
    }

    // Check a NEW console before it is placed. Returns null when allowed, otherwise a lang-key reason.
    @Nullable
    public static String checkPlacement(Level level, BlockPos cmdPos, Direction facing, int width, int depth) {
        if (!validSide(width) || !validSide(depth)) {
            return ERROR_RANGE;
        }
        Studio target = new Studio(cmdPos, facing, width, depth);
        List<Studio> others = studiosNear(level, cmdPos, null);
        // A second console inside any existing studio is always forbidden.
        for (Studio other : others) {
            if (other.inFootprint(cmdPos)) {
                return ERROR_IN_WORKSHOP;
            }
        }
        // After placing, the whole new footprint must not overlap another studio's footprint.
        for (Studio other : others) {
            for (BlockPos cell : target.footprintCells()) {
                if (other.inFootprint(cell)) {
                    return ERROR_PLACE_OVERLAP;
                }
            }
        }
        // The full candidate footprint must be free (air); the console position itself will be replaced
        // by this placement, so its lower cell is skipped. 3 vertical cells are checked.
        for (BlockPos cell : target.footprintCells()) {
            for (int dy = 0; dy < CLEARANCE_HEIGHT; dy++) {
                BlockPos p = cell.above(dy);
                if (dy == 0 && p.equals(cmdPos)) {
                    continue;
                }
                if (!level.getBlockState(p).isAir()) {
                    return ERROR_PLACE_BLOCKED;
                }
            }
        }
        return null;
    }

    // Validate a RESIZE. Returns null when allowed, otherwise a lang-key reason. Sets editNotice.
    @Nullable
    public String validateResize(int newWidth, int newDepth) {
        if (!validSide(newWidth) || !validSide(newDepth)) {
            this.editNotice = ERROR_RANGE;
            return ERROR_RANGE;
        }
        if (this.level == null || this.level.isClientSide) {
            return ERROR_RANGE;
        }
        Studio old = this.studioFor(this.width, this.depth);
        Studio target = this.studioFor(newWidth, newDepth);
        // Overlap with another studio (self excluded): the full target footprint is checked.
        for (Studio other : studiosNear(this.level, this.worldPosition, this)) {
            for (BlockPos cell : target.footprintCells()) {
                if (other.inFootprint(cell)) {
                    this.editNotice = ERROR_OVERLAP;
                    return ERROR_OVERLAP;
                }
            }
        }
        // Only NEWLY acquired cells must be free; work blocks already placed in the old footprint stay.
        for (BlockPos cell : target.footprintCells()) {
            if (old.inFootprint(cell)) {
                continue;
            }
            for (int dy = 0; dy < CLEARANCE_HEIGHT; dy++) {
                if (!this.level.getBlockState(cell.above(dy)).isAir()) {
                    this.editNotice = ERROR_BLOCKED;
                    return ERROR_BLOCKED;
                }
            }
        }
        // The four new corner cells must be free (old studio_mark markers are fine; they are moved).
        for (BlockPos corner : target.cornerCells()) {
            BlockState state = this.level.getBlockState(corner);
            if (!state.isAir() && !(state.getBlock() instanceof StudioMarkBlock)) {
                this.editNotice = ERROR_BLOCKED;
                return ERROR_BLOCKED;
            }
        }
        return null;
    }

    // Apply a previously validated size and move the four mark blocks.
    public void applyResize(int newWidth, int newDepth) {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        Studio old = this.studioFor(this.width, this.depth);
        this.width = newWidth;
        this.depth = newDepth;
        this.removeMarkers(old);
        this.ensureMarkers(this.studioFor(newWidth, newDepth));
        this.setChanged();
        this.editNotice = NOTICE_UPDATED;
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL);
        }
        // 2026-12-29 (user, twice: "工作站调整完大小后辉光贴图与范围框框都不显示了"): the vanilla BE data
        // sync did not reach the already-loaded clients reliably, so their console copies kept the
        // OLD size and every freshly moved mark failed findStudioContaining. Push the new size
        // through the custom payload channel (the transport every other studio packet uses).
        if (this.level instanceof ServerLevel server) {
            PacketDistributor.sendToPlayersTrackingChunk(server, new ChunkPos(this.worldPosition),
                    new StudioResizePayload(this.worldPosition, newWidth, newDepth));
        }
    }

    // Client-side, from StudioResizePayload: adopt the size the server just applied so the loaded
    // marks' findStudioContaining sees the real rectangle without waiting for a chunk resync.
    public void adoptClientSize(int width, int depth) {
        if (this.level == null || !this.level.isClientSide) {
            return;
        }
        this.width = width;
        this.depth = depth;
    }

    // Server entry for the edit page: validate, apply or report. Returns the notice key.
    public String requestResize(int newWidth, int newDepth) {
        String error = this.validateResize(newWidth, newDepth);
        if (error != null) {
            return error;
        }
        int w = Math.max(MIN_SIDE, Math.min(MAX_SIDE, newWidth));
        int d = Math.max(MIN_SIDE, Math.min(MAX_SIDE, newDepth));
        if (w == this.width && d == this.depth) {
            // Still refresh the markers in case one went missing; report success.
            this.ensureMarkers(this.studioFor(w, d));
            this.editNotice = NOTICE_UPDATED;
            return NOTICE_UPDATED;
        }
        this.applyResize(w, d);
        return NOTICE_UPDATED;
    }

    // =================================================================================================
    // 载具调教 (the console's second page: per-instance TUNE of the parked vehicle)
    // =================================================================================================

    // One TUNE page's worth of data for the parked vehicle (see StudioTuneInfoPayload).
    public record TuneInfo(int[] notches, boolean hasVehicle, boolean electronicsCapable,
                           boolean hasTurbo, int gearCount, int shiftUpRpm, int redlineRpm, int baseMass,
                           int lockBasePct, int turboSpinPct, int turboFullPct, boolean driveBiasCapable) {
    }

    // The parked vehicle's tune + the page's capability flags. `hasVehicle` false (nothing parked /
    // bad studio shape) draws the waiting card instead of the sliders.
    public TuneInfo tuneInfo() {
        Optional<Studio> studio = this.scanStudio();
        if (this.level == null || studio.isEmpty() || !studio.get().valid()) {
            return new TuneInfo(new int[VehicleTuning.FIXED_SLOTS], false, false, false, 0, 0, 0, 0, 0, 0, 0, false);
        }
        Optional<VehicleWheelEntity> found = this.parkedVehicle(studio.get());
        if (found.isEmpty()) {
            return new TuneInfo(new int[VehicleTuning.FIXED_SLOTS], false, false, false, 0, 0, 0, 0, 0, 0, 0, false);
        }
        VehicleWheelEntity v = found.get();
        v.getResolvedVehicle(); // lazy-resolve so the base values / gear count are real
        return new TuneInfo(v.tuningNotches(), true, v.hasElectronicsPart(), v.hasTurboPart(),
                v.tuneGearCount(), (int) v.tuneShiftUpRpm(), (int) v.tuneRedlineRpm(),
                (int) v.tuneBaseMass(), v.tuneLockMaxBasePct(), v.tuneTurboSpinPct(), v.tuneTurboFullPct(),
                v.tuneDriveBiasCapable());
    }

    // Server entry for the "载具调教" page: apply a notch set to the PARKED vehicle (per-slot
    // range-clamped in VehicleTuning.fromArray), persist it with the entity (NBT) and broadcast it
    // to every tracking client - the driver's prediction and any watching client stay in step. The
    // receiving clients fold the notches in through the same applyTuning() this side runs. Returns
    // the notice key.
    public String requestTune(int[] notches) {
        Optional<Studio> studio = this.scanStudio();
        if (this.level == null || studio.isEmpty() || !studio.get().valid()) {
            this.editNotice = NOTICE_NO_VEHICLE;
            return NOTICE_NO_VEHICLE;
        }
        Optional<VehicleWheelEntity> found = this.parkedVehicle(studio.get());
        if (found.isEmpty()) {
            this.editNotice = NOTICE_NO_VEHICLE;
            return NOTICE_NO_VEHICLE;
        }
        VehicleWheelEntity vehicle = found.get();
        vehicle.getResolvedVehicle(); // the lazy resolve must run before the tune folds in
        vehicle.applyTuningNotches(notches);
        PacketDistributor.sendToPlayersTrackingEntity(vehicle, VehicleTunePayload.of(vehicle));
        this.editNotice = NOTICE_TUNE_UPDATED;
        return NOTICE_TUNE_UPDATED;
    }

    // =================================================================================================
    // Markers
    // =================================================================================================

    private void removeMarkers(Studio studio) {
        if (this.level == null) {
            return;
        }
        for (BlockPos corner : studio.cornerCells()) {
            if (this.level.getBlockState(corner).getBlock() instanceof StudioMarkBlock) {
                this.level.setBlock(corner, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    private void ensureMarkers(Studio studio) {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        for (BlockPos corner : studio.cornerCells()) {
            BlockState state = this.level.getBlockState(corner);
            if (state.isAir()) {
                this.level.setBlock(corner, HaloOmniMotive.STUDIO_MARK_BLOCK.get().defaultBlockState(),
                        Block.UPDATE_ALL);
            } else if (state.getBlock() instanceof StudioMarkBlock) {
                // already marked
            }
            // anything else is left alone; the GUI's marker repair is limited to free cells
            // 2026-12-29 (user: "工作站调整完大小后辉光贴图与范围框框都不显示了"): stamp EVERY mark this
            // pass touches - placed now or pre-existing - with this studio's geometry, so a mark
            // never depends on the console's own client sync to know its corner after a resize.
            if (this.level.getBlockEntity(corner) instanceof StudioMarkBlockEntity mark) {
                mark.stampStudio(studio);
            }
        }
    }

    // Called once when a console is placed: default 3x3 working area + four mark blocks.
    public void initializeNewStudio() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        this.width = DEFAULT_SIDE;
        this.depth = DEFAULT_SIDE;
        this.editNotice = "";
        this.ensureMarkers(this.studioFor(this.width, this.depth));
        this.setChanged();
    }

    // Called when the console is removed: take its four markers with it.
    public void removeStudioMarkers() {
        this.removeMarkers(this.studioFor(this.width, this.depth));
    }

    // =================================================================================================
    // Persistence
    // =================================================================================================

    // Persisted so a reload keeps the parking order instead of re-deciding it on the next query.
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int loadedW = tag.contains("studio width") ? tag.getInt("studio width") : DEFAULT_SIDE;
        int loadedD = tag.contains("studio depth") ? tag.getInt("studio depth") : DEFAULT_SIDE;
        this.width = Math.max(MIN_SIDE, Math.min(MAX_SIDE, loadedW));
        this.depth = Math.max(MIN_SIDE, Math.min(MAX_SIDE, loadedD));
        this.editNotice = "";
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
        tag.putInt("studio width", this.width);
        tag.putInt("studio depth", this.depth);
        if (!this.parkedSince.isEmpty()) {
            CompoundTag since = new CompoundTag();
            this.parkedSince.forEach((id, tick) -> since.putLong(id.toString(), tick));
            tag.put("parked since", since);
        }
    }

    // Client sync: the corner marks' blink order needs the studio rect ON THE CLIENT
    // (StudioMarkBlockEntity.blinkSlot -> findStudioContaining there). The DEFAULT update tag is
    // EMPTY, which left every client-side console at the 3x3 default and its real corners
    // unrecognised - so carry the size explicitly (loadAdditional reads the same keys).
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("studio width", this.width);
        tag.putInt("studio depth", this.depth);
        return tag;
    }

    // =================================================================================================
    // Queries
    // =================================================================================================

    // Every vehicle standing in the working AREA: its own x/z inside the area and its body close above it.
    public static List<VehicleWheelEntity> vehiclesOn(Level level, Studio studio) {
        List<VehicleWheelEntity> out = new ArrayList<>();
        if (level == null || studio == null) {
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

    // The vehicle standing on the studio (first parked wins; see parkedSince).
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

    // Server tick: re-scan once a second so a vehicle is stamped with the tick it actually arrived, and
    // repair missing markers (e.g. a legacy save or a manually removed mark block).
    private int scanCooldown;

    public void serverTick() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        // Keep the four marks present (a creative break, a legacy save without markers, etc.).
        this.scanStudio().ifPresent(this::ensureMarkers);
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

    // One linked gas station, as the GUI needs it.
    public record StationInfo(String kind, int amount, int capacity) {
    }

    // Every gas station whose column base sits anywhere in this studio's FOOTPRINT (working area plus the
    // console's edge row). No orientation/back-side requirement any more: the studio region is the
    // detection area. Sorted by position so the page numbering is stable.
    public List<StationInfo> stationInfos() {
        List<StationInfo> out = new ArrayList<>();
        Optional<Studio> studio = this.scanStudio();
        if (studio.isEmpty() || this.level == null) {
            return out;
        }
        List<BlockPos> stations = new ArrayList<>();
        for (BlockPos cell : studio.get().footprintCells()) {
            BlockState state = this.level.getBlockState(cell);
            if (!(state.getBlock() instanceof GasStationBlock)) {
                continue;
            }
            if (state.getValue(GasStationBlock.PART) != 0) {
                continue;
            }
            if (!stations.contains(cell)) {
                stations.add(cell);
            }
        }
        stations.sort(Comparator.<BlockPos>comparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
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
    public List<Row> vehicleRows() {
        List<Row> rows = new ArrayList<>();
        Optional<Studio> studio = this.scanStudio();
        if (studio.isEmpty()) {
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
