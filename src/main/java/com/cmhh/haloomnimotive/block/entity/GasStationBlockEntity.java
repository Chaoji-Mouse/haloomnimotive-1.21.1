package com.cmhh.haloomnimotive.block.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.block.GasStationBlock;
import com.cmhh.haloomnimotive.block.StudioCmdBlock;
import com.cmhh.haloomnimotive.entity.VehicleWheelEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;

// Storage of one gas station: EITHER one of the two liquid fuels (16 buckets) OR electricity (1600 FE), never
// two at once. The exclusivity is the point of the block, so it is enforced on every path:
//   - filling with diesel sets the kind to DIESEL; filling with gasoline then reports 0 accepted;
//   - receiving FE only works while nothing else is stored, and vice versa;
//   - draining a fuel does not free the station for the other fuel until its tank is empty (a tank is
//     drained, not swapped), while an EMPTY station accepts whichever kind arrives first.
// Breaking the block loses everything (see GasStationBlock.playerWillDestroy - no contents are dropped).
public class GasStationBlockEntity extends BlockEntity implements GeoBlockEntity, IFluidHandler, IEnergyStorage {

    public static final int FLUID_CAPACITY = 16_000; // 16 buckets
    public static final int ENERGY_CAPACITY = 1_600; // FE

    // Which kind of thing this station holds. NONE = empty and free to accept any of the three.
    public enum Kind {
        NONE, DIESEL, GASOLINE, ENERGY
    }

    private Kind kind = Kind.NONE;
    private int fluidAmount;
    private int energy;

    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

    public GasStationBlockEntity(BlockPos pos, BlockState state) {
        super(HaloOmniMotive.GAS_STATION_BE.get(), pos, state);
    }

    // --- GeckoLib (rendered by GasStationRenderer) ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.animationCache;
    }

    // --- Read-out for the console ---

    public Kind kind() {
        return this.kind;
    }

    // 0 for energy stations, the stored mB for fuel, 0 for an empty station.
    public int storedAmount() {
        return this.kind == Kind.ENERGY ? this.energy : this.fluidAmount;
    }

    public int capacity() {
        return this.kind == Kind.ENERGY ? ENERGY_CAPACITY : FLUID_CAPACITY;
    }

    // The fuel this station holds, or null (empty / energy).
    @Nullable
    public Fluid fluid() {
        return switch (this.kind) {
            case DIESEL -> HaloOmniMotive.DIESEL.get();
            case GASOLINE -> HaloOmniMotive.GASOLINE.get();
            default -> null;
        };
    }

    // --- IFluidHandler ---

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        Fluid fluid = this.fluid();
        return fluid == null || this.fluidAmount <= 0 ? FluidStack.EMPTY
                : new FluidStack(fluid, this.fluidAmount);
    }

    @Override
    public int getTankCapacity(int tank) {
        return FLUID_CAPACITY;
    }

    // Only the two liquid fuels, and only while the station holds that fuel or nothing at all.
    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        Kind incoming = kindOf(stack.getFluid());
        if (incoming == Kind.NONE) {
            return false;
        }
        return this.kind == Kind.NONE || this.kind == incoming;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !this.isFluidValid(0, resource)) {
            return 0;
        }
        int space = FLUID_CAPACITY - (this.kind == Kind.NONE ? 0 : this.fluidAmount);
        int accepted = Math.min(space, resource.getAmount());
        if (accepted <= 0) {
            return 0;
        }
        if (action.execute()) {
            if (this.kind == Kind.NONE) {
                this.kind = kindOf(resource.getFluid());
                this.fluidAmount = 0;
            }
            this.fluidAmount += accepted;
            this.setChanged();
            this.syncToClient();
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || this.fluid() == null || !resource.getFluid().isSame(this.fluid())) {
            return FluidStack.EMPTY;
        }
        return this.drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        Fluid fluid = this.fluid();
        if (fluid == null || this.fluidAmount <= 0 || maxDrain <= 0) {
            return FluidStack.EMPTY;
        }
        int drained = Math.min(maxDrain, this.fluidAmount);
        FluidStack out = new FluidStack(fluid, drained);
        if (action.execute()) {
            this.fluidAmount -= drained;
            if (this.fluidAmount <= 0) {
                this.fluidAmount = 0;
                this.kind = Kind.NONE; // empty again: free to accept any of the three
            }
            this.setChanged();
            this.syncToClient();
        }
        return out;
    }

    // --- IEnergyStorage ---

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        if (toReceive <= 0 || (this.kind != Kind.NONE && this.kind != Kind.ENERGY)) {
            return 0;
        }
        int accepted = Math.min(ENERGY_CAPACITY - this.energy, toReceive);
        if (accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            this.kind = Kind.ENERGY;
            this.energy += accepted;
            this.setChanged();
            this.syncToClient();
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        if (toExtract <= 0 || this.kind != Kind.ENERGY) {
            return 0;
        }
        int taken = Math.min(this.energy, toExtract);
        if (taken <= 0) {
            return 0;
        }
        if (!simulate) {
            this.energy -= taken;
            if (this.energy <= 0) {
                this.energy = 0;
                this.kind = Kind.NONE;
            }
            this.setChanged();
            this.syncToClient();
        }
        return taken;
    }

    @Override
    public int getEnergyStored() {
        return this.kind == Kind.ENERGY ? this.energy : 0;
    }

    @Override
    public int getMaxEnergyStored() {
        return ENERGY_CAPACITY;
    }

    @Override
    public boolean canExtract() {
        return this.kind == Kind.ENERGY || this.fluid() != null;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    private static Kind kindOf(Fluid fluid) {
        if (fluid.isSame(HaloOmniMotive.DIESEL.get())) {
            return Kind.DIESEL;
        }
        if (fluid.isSame(HaloOmniMotive.GASOLINE.get())) {
            return Kind.GASOLINE;
        }
        if (fluid.isSame(Fluids.WATER) || fluid.isSame(Fluids.LAVA)) {
            return Kind.NONE;
        }
        return Kind.NONE;
    }

    // Cheap "something changed" nudge so a comparator / a client sync can follow. The station has no GUI of its
    // own, so no bespoke packet is needed: the console asks the server when it needs the numbers.
    private void syncToClient() {
        if (this.level != null && !this.level.isClientSide) {
            this.level.updateNeighbourForOutputSignal(this.worldPosition, this.getBlockState().getBlock());
        }
    }

    // --- Refuelling a parked vehicle ---------------------------------------------------------------
    // A station bolted to a studio_base floor tops up EVERY vehicle parked on that floor whose engine burns
    // what the station holds (diesel / gasoline / electricity). It runs here, on the station, rather than on a
    // console: a studio refuels even when nobody ever placed a console on it. Once per second, 400 units at a
    // time - a 2000 mB tank takes five seconds.

    private static final int REFUEL_INTERVAL_TICKS = 20;
    private static final int REFUEL_PER_INTERVAL = 400;

    private int refuelCooldown;

    public void serverTick() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (--this.refuelCooldown > 0) {
            return;
        }
        this.refuelCooldown = REFUEL_INTERVAL_TICKS;
        if (this.kind == Kind.NONE || this.storedAmount() <= 0) {
            return;
        }
        String fuelKind = this.fuelKindString();
        if (fuelKind.isEmpty()) {
            return;
        }
        Optional<StudioCmdBlockEntity.Studio> studio = this.floorBehind();
        if (studio.isEmpty() || !studio.get().valid()) {
            return;
        }
        for (VehicleWheelEntity vehicle : StudioCmdBlockEntity.vehiclesOn(this.level, studio.get())) {
            this.refuel(vehicle, fuelKind);
        }
    }

    // The studio floor this station is bolted to: its BACK face has to touch a studio_base cell - the same
    // connection the console lists on its "加油站N" pages.
    private Optional<StudioCmdBlockEntity.Studio> floorBehind() {
        if (this.level == null) {
            return Optional.empty();
        }
        BlockState state = this.getBlockState();
        if (!(state.getBlock() instanceof GasStationBlock)) {
            return Optional.empty();
        }
        BlockPos back = this.worldPosition.relative(state.getValue(GasStationBlock.FACING).getOpposite());
        if (!StudioCmdBlock.isStudioBase(this.level.getBlockState(back))) {
            return Optional.empty();
        }
        return StudioCmdBlockEntity.scanFloor(this.level, back);
    }

    // What an engine's `fuel` field calls this kind.
    private String fuelKindString() {
        return switch (this.kind) {
            case DIESEL -> "diesel";
            case GASOLINE -> "gasoline";
            case ENERGY -> "electric";
            case NONE -> "";
        };
    }

    private void refuel(VehicleWheelEntity vehicle, String fuelKind) {
        if (vehicle.isWrecked() || !vehicle.acceptsFuel(fuelKind)) {
            return;
        }
        // Never take more than the tank can hold: whatever leaves the station has to fit in the vehicle.
        int want = (int) Math.min(REFUEL_PER_INTERVAL, Math.floor(vehicle.fuelSpace()));
        if (want <= 0) {
            return;
        }
        if (this.kind == Kind.ENERGY) {
            vehicle.addFuel(this.extractEnergy(want, false));
        } else {
            FluidStack drained = this.drain(want, IFluidHandler.FluidAction.EXECUTE);
            vehicle.addFuel(drained.getAmount());
        }
    }

    // --- Persistence ---

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.kind = switch (tag.getString("kind")) {
            case "diesel" -> Kind.DIESEL;
            case "gasoline" -> Kind.GASOLINE;
            case "energy" -> Kind.ENERGY;
            default -> Kind.NONE;
        };
        this.fluidAmount = Math.max(0, Math.min(FLUID_CAPACITY, tag.getInt("fluid")));
        this.energy = Math.max(0, Math.min(ENERGY_CAPACITY, tag.getInt("energy")));
        if (this.kind != Kind.ENERGY) {
            this.energy = 0;
        }
        if (this.kind == Kind.ENERGY) {
            this.fluidAmount = 0;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("kind", switch (this.kind) {
            case DIESEL -> "diesel";
            case GASOLINE -> "gasoline";
            case ENERGY -> "energy";
            case NONE -> "";
        });
        tag.putInt("fluid", this.fluidAmount);
        tag.putInt("energy", this.energy);
    }
}
