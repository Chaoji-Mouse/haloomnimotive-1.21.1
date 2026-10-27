package com.cmhh.haloomnimotive.block.entity;

import com.cmhh.haloomnimotive.HaloOmniMotive;
import com.cmhh.haloomnimotive.menu.LatheMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

// Block entity for the lathe. Animated via GeckoLib (model/texture placeholders for now) and opens
// the lathe GUI on right-click (MenuProvider). The old blueprint + car-key container is kept only for
// backwards compatibility with existing saves: the new GUI has no slots and reads the blueprint the
// player holds. The container's contents are still dropped when the lathe is broken.
public class LatheBlockEntity extends BlockEntity implements GeoBlockEntity, MenuProvider {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    // slot 0 = blueprint, slot 1 = car key. setChanged propagates so the chunk saves them.
    private final SimpleContainer machineContainer = new SimpleContainer(2) {
        @Override
        public void setChanged() {
            super.setChanged();
            LatheBlockEntity.this.setChanged();
        }
    };

    public LatheBlockEntity(BlockPos pos, BlockState state) {
        super(HaloOmniMotive.LATHE_BE.get(), pos, state);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // No animations yet - added when the lathe gets its animations
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    public SimpleContainer getMachineContainer() {
        return this.machineContainer;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.haloomnimotive.lathe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new LatheMenu(containerId, playerInventory, this.worldPosition);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Machine", Tag.TAG_LIST)) {
            this.machineContainer.fromTag(tag.getList("Machine", Tag.TAG_COMPOUND), registries);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Machine", this.machineContainer.createTag(registries));
    }
}
