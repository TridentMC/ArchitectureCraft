/*
 * MIT License
 *
 * Copyright (c) 2017 Benjamin K
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package com.tridevmc.architecture.common.item;

import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockWindow;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.legacy.common.block.LegacyBlockHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class ItemChisel extends Item {

    public ItemChisel(Identifier id) {
        super(new Item.Properties().stacksTo(1).setId(ResourceKey.create(Registries.ITEM, id)));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var player = context.getPlayer();
        var state = world.getBlockState(pos);
        if (player != null && state instanceof BlockStateShape shapeState && state.getBlock() instanceof BlockWindow window) {
            return window.chisel(shapeState, world, pos, player, context.getClickLocation(), context.getClickedFace());
        }
        if (player != null && state.getBlock() instanceof BlockShape<?> shape) {
            return shape.removeCladding(world, pos, player);
        }
        var block = state.getBlock();
        if ((block == Blocks.GLASS) || (block == Blocks.GLASS_PANE)
                || (block == Blocks.GLOWSTONE) || (block == Blocks.ICE)) {
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 0x3);
            if (!world.isClientSide()) {
                this.dropBlockAsItem(world, pos, state);
                world.levelEvent(2001, pos, Block.getId(Blocks.STONE.defaultBlockState())); // block breaking sound and particles
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    private void dropBlockAsItem(Level world, BlockPos pos, BlockState state) {
        ItemStack stack = LegacyBlockHelper.blockStackWithState(state, 1);
        Block.popResource(world, pos, stack);
    }

}
