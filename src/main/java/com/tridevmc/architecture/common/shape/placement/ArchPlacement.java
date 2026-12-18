package com.tridevmc.architecture.common.shape.placement;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.EnumTurn;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyTurn;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

final class ArchPlacement {
    private ArchPlacement() {
    }

    static @Nullable ShapeOrientation align(BlockArchitecture block, Level level, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive() || !(block instanceof BlockShape<?> placing)
                || !(level.getBlockState(hit.getBlockPos()) instanceof BlockStateShape support)
                || !(support.getBlock() instanceof BlockShape<?> neighbor)) {
            return null;
        }
        var from = neighbor.getShape();
        var to = placing.getShape();
        var frame = support.getTransform();
        var east = frame.transformDirection(Direction.EAST);
        var up = frame.transformDirection(Direction.UP);
        var side = hit.getDirection();
        if (from == EnumShape.ARCH_D2 && to == from) {
            if (side == east) {
                return ShapePlacementLogicOnFace.encode(east, up);
            }
            if (side == up.getOpposite()) {
                return ShapePlacementLogicOnFace.encode(east.getOpposite(), side);
            }
        }
        if (from == EnumShape.ARCH_D4C && to == from && side == up) {
            return ShapePlacementLogicOnFace.encode(east.getOpposite(), up.getOpposite());
        }
        if (from == EnumShape.ARCH_D3C && to == EnumShape.ARCH_D3B && side.getAxis() == up.getAxis()) {
            return ShapePlacementLogicOnFace.encode(east.getOpposite(), side.getOpposite());
        }
        if (from == EnumShape.ARCH_D3B && to == EnumShape.ARCH_D3C && side == up) {
            var turn = east.getAxis().isVertical() ? up.getAxis() == Direction.Axis.Z : up.getAxis().isHorizontal();
            return ShapeOrientation.forProperties(ShapeOrientationPropertyFacing.of(east),
                    ShapeOrientationPropertyTurn.of(turn ? EnumTurn.TURNED : EnumTurn.UNTURNED));
        }
        if (continues(from, to, side, east, up) || continues(to, from, side.getOpposite(), east, up)) {
            return support.getOrientation();
        }
        return null;
    }

    private static boolean continues(EnumShape from, EnumShape to, Direction side, Direction east, Direction up) {
        return switch (from) {
            case ARCH_D3A -> side == east && to == EnumShape.ARCH_D3B;
            case ARCH_D4A -> side == east && to == EnumShape.ARCH_D4B;
            case ARCH_D4B -> side == up && to == EnumShape.ARCH_D4C;
            default -> false;
        };
    }
}
