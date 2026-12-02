package com.tridevmc.architecture.common.shape.placement;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.EnumTurn;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyAxis;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyTurn;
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

    public static final ShapePlacementLogicWindowFrame INSTANCE = new ShapePlacementLogicWindowFrame(false);
    public static final ShapePlacementLogicWindowFrame MULLION = new ShapePlacementLogicWindowFrame(true);

    private final boolean mullion;
    private final ImmutableList<ShapeOrientationProperty<?>> properties;

    private ShapePlacementLogicWindowFrame(boolean mullion) {
        this.mullion = mullion;
        this.properties = mullion
                ? ImmutableList.of(ShapeOrientationPropertyAxis.INSTANCE, ShapeOrientationPropertyTurn.INSTANCE)
                : ImmutableList.of(ShapeOrientationPropertyAxis.INSTANCE);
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
        var normal = ShapeOrientationPropertyAxis.of(axis);
        if (!this.mullion) {
            return ShapeOrientation.forProperties(normal);
        }
        var turned = axis == Direction.Axis.Y ? player.getDirection().getAxis() == Direction.Axis.X
                : player.isSecondaryUseActive();
        var turn = turned ? EnumTurn.TURNED : EnumTurn.UNTURNED;
        return ShapeOrientation.forProperties(normal, ShapeOrientationPropertyTurn.of(turn));
    }

    @Override
    public @NotNull ImmutableList<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }

    public static ITrans3 transform(ShapeOrientation orientation) {
        var transform = switch (orientation.getValue(ShapeOrientationPropertyAxis.INSTANCE).value()) {
            case X -> ITrans3.ofImmutable(IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 90, 0));
            case Y -> ITrans3.ofImmutable(IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 90, 0, 0));
            case Z -> ITrans3.ofIdentity();
        };
        var turn = orientation.getValue(ShapeOrientationPropertyTurn.INSTANCE);
        if (turn != null && turn.value() == EnumTurn.TURNED) {
            return ITrans3.ofImmutable(transform.matrix().asMutable()
                    .mul(IMatrix4Immutable.ofRotationXYZ(.5, .5, .5, 0, 0, 90)));
        }
        return transform;
    }
}
