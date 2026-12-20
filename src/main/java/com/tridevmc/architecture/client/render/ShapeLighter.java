package com.tridevmc.architecture.client.render;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.ao.EnhancedBlockModelLighter;

public final class ShapeLighter extends EnhancedBlockModelLighter {
    @Override
    public void prepareQuadFlat(BlockAndTintGetter level, BlockState state, BlockPos pos, int lightCoords,
                                BakedQuad quad, QuadInstance output) {
        ShapeLighting.prepareFlat(level, state, pos, lightCoords, quad, output);
    }
}
