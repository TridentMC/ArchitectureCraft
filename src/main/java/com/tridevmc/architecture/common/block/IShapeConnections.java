package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;

import java.util.List;

/**
 * Read-only diagnostics for the debug overlays: lists the neighbours a smart shape's profile or
 * connection rules accepted for the block at a position.
 */
public interface IShapeConnections {
    List<Link> connections(LevelReader level, BlockPos pos, BlockStateShape state);

    record Link(BlockPos neighbor, EnumConnectionKind kind) {
    }

    enum EnumConnectionKind {
        CONNECTED, HIGHER, LOWER, SUPPORT
    }
}
