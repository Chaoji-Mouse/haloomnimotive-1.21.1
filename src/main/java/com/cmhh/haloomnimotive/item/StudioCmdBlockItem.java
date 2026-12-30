package com.cmhh.haloomnimotive.item;

import com.cmhh.haloomnimotive.block.StudioCmdBlock;
import com.cmhh.haloomnimotive.block.entity.StudioCmdBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;

// The studio console item. Before normal placement it checks the studio footprint: no second console
// inside an existing studio, no overlap with another studio, and the whole candidate footprint must be
// free. A refusal reports the reason to the player ("位置不可用 ...") instead of silently doing nothing.
public class StudioCmdBlockItem extends BlockItem {
    public StudioCmdBlockItem(StudioCmdBlock block, Item.Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction facing = context.getHorizontalDirection().getOpposite();
        String error = StudioCmdBlockEntity.checkPlacement(level, context.getClickedPos(), facing,
                StudioCmdBlockEntity.DEFAULT_SIDE, StudioCmdBlockEntity.DEFAULT_SIDE);
        if (error != null) {
            Player player = context.getPlayer();
            if (player != null) {
                player.displayClientMessage(Component.translatable(error).withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }
}
