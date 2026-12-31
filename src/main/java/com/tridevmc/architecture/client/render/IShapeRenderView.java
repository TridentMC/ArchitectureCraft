package com.tridevmc.architecture.client.render;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/** A view that substitutes blocks while keeping the render region's lighting and tint. */
public interface IShapeRenderView extends BlockAndTintGetter {
    BlockAndTintGetter level();

    @Override
    default FluidState getFluidState(BlockPos pos) {
        return this.getBlockState(pos).getFluidState();
    }

    @Override
    default int getHeight() {
        return this.level().getHeight();
    }

    @Override
    default int getMinY() {
        return this.level().getMinY();
    }

    @Override
    default LevelLightEngine getLightEngine() {
        return this.level().getLightEngine();
    }

    @Override
    default CardinalLighting cardinalLighting() {
        return this.level().cardinalLighting();
    }

    @Override
    default int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return this.level().getBlockTint(pos, resolver);
    }
}
