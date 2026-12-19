package com.tridevmc.architecture.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

public final class ShapeHeightmaps {
    private static final List<Heightmap.Types> TYPES = List.of(
            Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR
    );

    private ShapeHeightmaps() {
    }

    public static void refresh(Level level, BlockPos pos, BlockState state) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        var chunk = level.getChunkAt(pos);
        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        for (var type : TYPES) {
            chunk.getOrCreateHeightmapUnprimed(type).update(localX, pos.getY(), localZ, state);
        }
        if (!level.isClientSide()) {
            chunk.markUnsaved();
        }
    }
}
