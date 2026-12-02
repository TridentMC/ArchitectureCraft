package com.tridevmc.architecture.common.shape.placement;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyAxis;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.google.common.collect.ImmutableList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

public final class ShapePlacementLogicWindowFrame implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicWindowFrame INSTANCE = new ShapePlacementLogicWindowFrame();
    private static final ImmutableList<ShapeOrientationProperty<?>> PROPERTIES =
            ImmutableList.of(ShapeOrientationPropertyAxis.INSTANCE);

    private ShapePlacementLogicWindowFrame() {
    }

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(@NotNull BlockArchitecture block,
            @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        var face = hit.getDirection();
        var axis = face.getAxis().isHorizontal() && !player.isSecondaryUseActive()
                ? face.getClockWise().getAxis() : player.getDirection().getAxis();
        if (player.isSecondaryUseActive() && Direction.orderedByNearest(player)[0].getAxis().isVertical()) {
            axis = Direction.Axis.Y;
        }
        return ShapeOrientation.forProperties(ShapeOrientationPropertyAxis.of(axis));
    }

    @Override
    public @NotNull ImmutableList<ShapeOrientationProperty<?>> getProperties() {
        return PROPERTIES;
    }

    public static ITrans3 transform(ShapeOrientation orientation) {
        return switch (orientation.getValue(ShapeOrientationPropertyAxis.INSTANCE).value()) {
            case X -> ITrans3.ofImmutable(IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 90, 0));
            case Y -> ITrans3.ofImmutable(IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 90, 0, 0));
            case Z -> ITrans3.ofIdentity();
        };
    }
}
