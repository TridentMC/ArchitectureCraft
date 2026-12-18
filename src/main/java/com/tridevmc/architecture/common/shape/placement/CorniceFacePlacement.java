package com.tridevmc.architecture.common.shape.placement;

import com.tridevmc.architecture.common.block.BlockSmartCornice;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class CorniceFacePlacement {
    private CorniceFacePlacement() {
    }

    public static Direction look(Direction playerLook, Direction face) {
        return face.getAxis().isHorizontal() ? face.getOpposite() : playerLook;
    }

    static @Nullable Direction edge(Direction look, BlockHitResult hit) {
        var top = hit.getDirection().getAxis().isHorizontal() ? Direction.UP : look;
        return switch (EnumBlockFaceSection.fromHitResult(look, hit)) {
            case TOP -> top;
            case BOTTOM -> top.getOpposite();
            case LEFT -> look.getCounterClockWise();
            case RIGHT -> look.getClockWise();
            case MIDDLE -> null;
        };
    }

    public static @Nullable ShapeOrientation extension(BlockState target, Direction face) {
        if (target instanceof BlockStateShape shape && target.getBlock() instanceof BlockSmartCornice
                && shape.getTransform().transformDirection(Direction.SOUTH).getAxis() == face.getAxis()) {
            return shape.getOrientation();
        }
        return null;
    }
}
