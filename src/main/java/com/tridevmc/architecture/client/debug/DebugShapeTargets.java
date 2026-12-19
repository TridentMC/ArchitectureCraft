package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.core.ArchitectureLog;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

final class DebugShapeTargets {
    record Placement(BlockShape<?> block, BlockStateShape state, BlockPos pos) {
    }

    private DebugShapeTargets() {
    }

    static @Nullable BlockHitResult blockHit(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null || minecraft.gui.screen() != null) {
            return null;
        }
        return minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                ? hit : null;
    }

    static @Nullable Placement heldShapePlacement(Minecraft minecraft, BlockHitResult hit) {
        var player = minecraft.player;
        var level = minecraft.level;
        if (player == null || level == null) {
            return null;
        }
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof ItemShape shapeItem)
                    || !(shapeItem.getBlock() instanceof BlockShape<?> block)) {
                continue;
            }
            var context = new BlockPlaceContext(level, player, hand, stack, hit);
            if (!context.canPlace()) {
                continue;
            }
            try {
                if (block.getStateForPlacement(context) instanceof BlockStateShape placed) {
                    return new Placement(block, placed, context.getClickedPos());
                }
            } catch (Exception e) {
                ArchitectureLog.error("Failed to predict shape placement at {} for {}",
                        hit.getBlockPos(), stack.getItem(), e);
            }
        }
        return null;
    }
}
