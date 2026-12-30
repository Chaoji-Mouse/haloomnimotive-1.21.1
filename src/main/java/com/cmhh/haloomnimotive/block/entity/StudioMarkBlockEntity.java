package com.cmhh.haloomnimotive.block.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// Block entity for a studio-corner mark (studio_mark). It only exists so GeckoLib can draw the mark model;
// StudioCmdBlockEntity owns the placement, movement and removal of the marks.
//
// 2026-12-29 corner beacon (user request: "工作站用来定位的4个mark柱子应该...像车灯一样蓝色辉光...
// 顺时针依次闪烁"): the BLOCK itself is torch-bright (lightLevel 14 on the block properties), and each
// mark knows its corner's turn in the clockwise chase, which the HUD bloom pass (StudioMarkBloomRenderer)
// reads as a SIZE PULSE (2026-12-29 二改: "尺寸从小到大再最小，一个的小大小过程结束后另一个立刻
// 开始"): each corner owns a 1 s slot during which its glow grows from nothing to full and back, and the
// next corner takes over the instant it ends - a continuous clockwise chase with no dead gap.
public class StudioMarkBlockEntity extends BlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

    // One corner's full grow-and-shrink pulse: 10 ticks (2026-12-29 五改: "闪烁速度快一点" -
    // 0.15 s fast-in + 0.35 s eased-out, so the full clockwise chase circles in 2 s).
    private static final double SLOT_TICKS = 10.0;
    // 快入缓出 (user, 2026-12-29): the pulse rises FAST through the first 30% of its slot and then
    // decays slowly through the remaining 70%, instead of the old symmetric triangle.
    private static final double BLINK_RISE = 0.3;
    // This corner's index (0..3) in the owning studio's cornerCells ring; -1 until resolved.
    private int blinkSlot = -1;
    private long blinkSlotChecked = Long.MIN_VALUE;
    // The owning studio, cached with the slot so the AREA OUTLINE pass (HaloOmniMotiveClient) can
    // enumerate the rectangles without scanning for consoles.
    private StudioCmdBlockEntity.Studio blinkStudio;
    // 2026-12-29 (user: "工作站调整完大小后辉光贴图与范围框框都不显示了"): the console STAMPS each mark
    // with the studio geometry it was placed for. After a resize the client console's copy can still
    // hold the OLD width/depth while the marks have already moved to the new corners - the scan
    // below then rejects every new corner and the glow + outlines vanished forever. The stamp is
    // the mark's own truth: persisted in NBT, shipped in the update tag, and used as the FALLBACK
    // whenever the console scan cannot see this mark.
    private BlockPos studioCmdPos;
    private Direction studioFacing;
    private int studioWidth;
    private int studioDepth;

    // Client-side registry of loaded marks: the HUD bloom pass iterates it instead of scanning blocks
    // every frame. Server instances never join (nothing renders them).
    private static final Set<StudioMarkBlockEntity> LOADED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    public StudioMarkBlockEntity(BlockPos pos, BlockState state) {
        super(HaloOmniMotive.STUDIO_MARK_BE.get(), pos, state);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animationCache;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level != null && this.level.isClientSide) {
            LOADED.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LOADED.remove(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        LOADED.remove(this);
    }

    // This corner's index (0..3) in its studio's cornerCells ring, or -1 while unknown. Cached and
    // revalidated every 2 s: the console only moves marks on a resize, which removes the old marks
    // anyway. The console's size rides its UPDATE TAG (StudioCmdBlockEntity.getUpdateTag), so the
    // CLIENT's findStudioContaining sees the real rectangle, not the 3x3 default.
    // The same refresh computes the studio's OCCUPANCY (blue beacon when empty, red when a vehicle
    // is parked on it - user, corrected 2026-12-29: "没车的时候蓝光，有车红光") with the same area query the
    // server's parkedVehicle uses, so the marks need no extra sync for it.
    private boolean blinkOccupied;

    public int blinkSlot() {
        if (this.level == null) {
            return -1;
        }
        long now = this.level.getGameTime();
        if (this.blinkSlot < 0 || now - this.blinkSlotChecked >= 40) {
            this.blinkSlotChecked = now;
            this.blinkSlot = -1;
            var studio = StudioCmdBlockEntity.findStudioContaining(this.level, this.worldPosition);
            if (studio.isEmpty()) {
                // The console scan failed - on the client that usually means the console's own
                // width/depth sync has not caught up with a resize. Fall back to the STAMP.
                studio = this.stampedStudio();
            }
            this.blinkStudio = studio.orElse(null);
            if (studio.isPresent()) {
                List<BlockPos> corners = studio.get().cornerCells();
                for (int i = 0; i < corners.size(); i++) {
                    if (corners.get(i).equals(this.worldPosition)) {
                        this.blinkSlot = i;
                        break;
                    }
                }
                this.blinkOccupied = !StudioCmdBlockEntity.vehiclesOn(this.level, studio.get()).isEmpty();
            }
        }
        return this.blinkSlot;
    }

    // Server-side, called by the console whenever it (re)places a mark: remembers the studio this
    // corner belongs to, persists + re-syncs it, and drops the blink cache so the next query
    // re-solves immediately.
    public void stampStudio(StudioCmdBlockEntity.Studio studio) {
        this.studioCmdPos = studio.cmdPos();
        this.studioFacing = studio.facing();
        this.studioWidth = studio.width();
        this.studioDepth = studio.depth();
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL);
        }
        this.blinkSlot = -1;
        this.blinkSlotChecked = Long.MIN_VALUE;
    }

    // The stamped studio, if this mark still lies inside it (a stale stamp from an older geometry
    // self-rejects here).
    private Optional<StudioCmdBlockEntity.Studio> stampedStudio() {
        if (this.studioCmdPos == null || this.studioFacing == null) {
            return Optional.empty();
        }
        StudioCmdBlockEntity.Studio studio =
                new StudioCmdBlockEntity.Studio(this.studioCmdPos, this.studioFacing, this.studioWidth, this.studioDepth);
        return studio.inFootprint(this.worldPosition) ? Optional.of(studio) : Optional.empty();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        this.writeStamp(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("studio cmd")) {
            this.studioCmdPos = BlockPos.of(tag.getLong("studio cmd"));
            this.studioFacing = Direction.values()[tag.getInt("studio facing")];
            this.studioWidth = tag.getInt("studio width");
            this.studioDepth = tag.getInt("studio depth");
        } else {
            this.studioCmdPos = null;
        }
        // A freshly synced stamp invalidates the cached slot/studio - the next query re-solves.
        this.blinkSlot = -1;
        this.blinkSlotChecked = Long.MIN_VALUE;
    }

    // The block-entity UPDATE tag (chunk load + every BE data packet): ships the stamp so a client
    // mark knows its studio without depending on the console's own sync - the same fix the console
    // itself got for width/depth (StudioCmdBlockEntity.getUpdateTag).
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        this.writeStamp(tag);
        return tag;
    }

    private void writeStamp(CompoundTag tag) {
        if (this.studioCmdPos != null) {
            tag.putLong("studio cmd", this.studioCmdPos.asLong());
            tag.putInt("studio facing", this.studioFacing.ordinal());
            tag.putInt("studio width", this.studioWidth);
            tag.putInt("studio depth", this.studioDepth);
        }
    }

    // Whether a vehicle currently stands on this mark's studio (drives the beacon colour).
    public boolean blinkOccupied() {
        return this.blinkOccupied;
    }

    // The constructor's cornerCells order is front-left, front-right, REAR-LEFT, REAR-RIGHT, so the
    // clockwise PERIMETER walk (seen from in front of the console, looking into the workshop) is
    // 0 -> 1 -> 3 -> 2: near-left, near-right, far-right, far-left.
    private static int blinkTurn(int cornerIndex) {
        return cornerIndex == 2 ? 3 : cornerIndex == 3 ? 2 : cornerIndex;
    }

    // This corner's current pulse size factor (0..1): 0 while it is not this corner's turn (or its
    // studio is unknown), otherwise a triangle over its 1 s slot - grows 0 -> 1 through the first
    // half, shrinks 1 -> 0 through the second. The next corner's slot starts at 0 the same instant
    // this one ends, so the chase is seamless.
    public double blinkSizeFactor(float partialTick) {
        int slot = this.blinkSlot();
        if (slot < 0 || this.level == null) {
            return 0.0;
        }
        double slotTime = (this.level.getGameTime() + partialTick) % (SLOT_TICKS * 4.0);
        int turn = (int) Math.floor(slotTime / SLOT_TICKS);
        if (turn != blinkTurn(slot)) {
            return 0.0;
        }
        double p = (slotTime - turn * SLOT_TICKS) / SLOT_TICKS;
        // 快入缓出: fast linear in, then a long eased decay (pow 1.5 - gently flattening to zero).
        if (p < BLINK_RISE) {
            return p / BLINK_RISE;
        }
        double t = (1.0 - p) / (1.0 - BLINK_RISE);
        return t * Math.sqrt(t);
    }

    // One studio as the area-outline renderer needs it: the rect plus whether a vehicle stands on it.
    public record StudioArea(StudioCmdBlockEntity.Studio studio, boolean occupied) {
    }

    // The distinct studios whose corners currently have loaded marks (deduped by console), with
    // their cached occupancy - the area outlines iterate this instead of scanning for consoles.
    public static List<StudioArea> loadedStudioAreas() {
        Map<BlockPos, StudioArea> out = new LinkedHashMap<>();
        for (StudioMarkBlockEntity mark : LOADED) {
            if (mark.level == null || mark.blinkStudio == null) {
                continue;
            }
            out.putIfAbsent(mark.blinkStudio.cmdPos(), new StudioArea(mark.blinkStudio, mark.blinkOccupied));
        }
        return new ArrayList<>(out.values());
    }

    // Client-side, from StudioResizePayload: drop every loaded mark's blink cache so the next
    // query re-resolves against the console's freshly adopted size.
    public static void invalidateAllBlinkCaches() {
        for (StudioMarkBlockEntity mark : LOADED) {
            mark.blinkSlot = -1;
            mark.blinkSlotChecked = Long.MIN_VALUE;
        }
    }

    // The loaded client-side marks near a point, for the bloom pass' cheap per-frame iteration.
    public static List<StudioMarkBlockEntity> loadedNear(Vec3 centre, double range) {
        List<StudioMarkBlockEntity> out = new ArrayList<>();
        for (StudioMarkBlockEntity mark : LOADED) {
            if (mark.level == null) {
                continue;
            }
            Vec3 p = new Vec3(mark.worldPosition.getX() + 0.5, mark.worldPosition.getY() + 1.1,
                    mark.worldPosition.getZ() + 0.5);
            if (Math.abs(p.x - centre.x) <= range && Math.abs(p.y - centre.y) <= range
                    && Math.abs(p.z - centre.z) <= range) {
                out.add(mark);
            }
        }
        return out;
    }
}
