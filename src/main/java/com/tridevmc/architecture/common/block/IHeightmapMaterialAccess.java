package com.tridevmc.architecture.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public interface IHeightmapMaterialAccess {
    boolean architecturecraft$isOpaqueAt(BlockState state, BlockPos pos);

    int architecturecraft$getFirstAvailable(int x, int z);

    void architecturecraft$setHeight(int x, int z, int height);
}
