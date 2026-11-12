package com.cmhh.haloomnimotive.fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

// The fluid BLOCK both liquid fuels use (diesel / gasoline). The fluid itself is a plain BaseFlowingFluid
// tuned to water's numbers (see HaloOmniMotive), so handling and flow match water; everything that makes it
// FUEL lives here, in the block that occupies the world:
//
//   - IGNITION: a block of fuel that touches lava, fire (or a magma/campfire-style hot block) goes up, and so
//     does any fuel spilled in the NETHER (ultra-warm dimensions light it off on its own). The whole
//     CONNECTED pool is cleared first and ONE blast is fired at the contact point - the touched part goes up
//     as a single bang instead of a block-by-block chain, and the ground the fuel soaked is left burning.
//
// IMPORTANT (see the 2026-10-29 crash): never touch the world from onPlace. onPlace runs INSIDE
// Level.setBlock, so placing another block there re-enters setBlock -> onPlace -> ... until the stack blows.
// onPlace now only schedules a tick; all real work happens in tick() / randomTick(), which run in the normal
// level-tick phase where world edits are safe.
public class FuelFluidBlock extends LiquidBlock {

    // Upper bound on how many blocks one detonation clears, so a fuel spill on an ocean surface cannot turn
    // a single spark into an unbounded flood-fill.
    private static final int MAX_POOL_CLEAR = 1024;

    // How hard this particular fuel goes up. Gasoline is the more energetic of the two.
    private final float blastPower;

    public FuelFluidBlock(FlowingFluid fluid, Properties properties, float blastPower) {
        super(fluid, properties);
        this.blastPower = blastPower;
    }

    // Runs for every new block of fuel, so it must stay side-effect free: the check is deferred to the
    // scheduled tick below.
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
    }

    // A spark arriving NEXT TO the fuel must not wait for a random tick (and a loaded-but-idle chunk may not
    // random-tick at all), so a neighbour update from a hot block schedules the reaction immediately.
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (level.isClientSide) {
            return;
        }
        if (isHot(block.defaultBlockState()) || level.dimensionType().ultraWarm()) {
            level.scheduleTick(pos, this, 1);
        }
    }

    // Deferred placement pass: check the freshly placed fuel for a spark.
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        this.handles(state, level, pos);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.randomTick(state, level, pos, random);
        this.handles(state, level, pos);
    }

    // Ignition check shared by both tick paths: returns true when the block is still there afterwards.
    private boolean handles(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide) {
            return false;
        }
        if (isIgnitionNearby(level, pos) || level.dimensionType().ultraWarm()) {
            this.detonate(level, pos);
            return false;
        }
        return true;
    }

    // A spark on spilled fuel clears the whole connected pool and blows ONCE, at the contact point. Clearing
    // first (with no neighbour updates) is what keeps the pool from cooking off again a block at a time.
    private void detonate(Level level, BlockPos pos) {
        List<BlockPos> pool = this.connectedFuel(level, pos);
        for (BlockPos cell : pool) {
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // A bigger pool makes a slightly bigger bang, but the base power is what matters.
        float power = this.blastPower + Math.min(2.0F, pool.size() / 64.0f);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, power,
                Level.ExplosionInteraction.BLOCK);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    12, 0.4, 0.4, 0.4, 0.3);
        }
        // The fuel is gone but the ground it soaked is still burning: drop fire over the area the fluid used
        // to cover (only where the blast left air and something solid to burn on, so the fire is not a sheet
        // of orphaned flame blocks that vanish on their first tick).
        this.igniteFootprint(level, pool);
    }

    // Fire over the old fuel footprint. Runs AFTER the explosion so the blast does not blow out the flames
    // it just created.
    private void igniteFootprint(Level level, List<BlockPos> pool) {
        BlockState fire = Blocks.FIRE.defaultBlockState();
        for (BlockPos cell : pool) {
            if (!level.getBlockState(cell).isAir()) {
                continue; // the blast left rubble or water here
            }
            BlockPos below = cell.below();
            if (!level.getBlockState(below).isSolidRender(level, below)) {
                continue; // nothing to burn on: vanilla would drop the fire on its next tick
            }
            level.setBlock(cell, fire, Block.UPDATE_CLIENTS);
        }
    }

    // The connected body of fuel around `start` (6-neighbour flood fill, bounded by MAX_POOL_CLEAR).
    private List<BlockPos> connectedFuel(Level level, BlockPos start) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && out.size() < MAX_POOL_CLEAR) {
            BlockPos cell = queue.poll();
            if (!(level.getBlockState(cell).getBlock() instanceof FuelFluidBlock)) {
                continue; // never walk out of the fuel body
            }
            out.add(cell);
            for (Direction dir : Direction.values()) {
                BlockPos next = cell.relative(dir);
                if (seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return out;
    }

    // Anything that would set a puddle of fuel alight, in all six directions (lava ABOVE drips, fire beside,
    // magma below).
    public static boolean isIgnitionNearby(BlockGetter level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (isHot(level.getBlockState(pos.relative(dir)))) {
                return true;
            }
        }
        return false;
    }

    // Everything that sets spilled fuel alight.
    public static boolean isHot(BlockState state) {
        return state.is(Blocks.LAVA)
                || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE);
    }
}
