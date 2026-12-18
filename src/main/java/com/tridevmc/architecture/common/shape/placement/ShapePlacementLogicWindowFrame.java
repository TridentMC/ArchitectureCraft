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

    public static final ShapePlacementLogicWindowFrame INSTANCE = new ShapePlacementLogicWindowFrame(Kind.FRAME);
    public static final ShapePlacementLogicWindowFrame MULLION = new ShapePlacementLogicWindowFrame(Kind.MULLION);
    public static final ShapePlacementLogicWindowFrame SMART = new ShapePlacementLogicWindowFrame(Kind.SMART);

    private final Kind kind;
    private final ImmutableList<ShapeOrientationProperty<?>> properties;

    private ShapePlacementLogicWindowFrame(Kind kind) {
        this.kind = kind;
        this.properties = kind != Kind.FRAME
                ? ImmutableList.of(ShapeOrientationPropertyAxis.INSTANCE, ShapeOrientationPropertyTurn.INSTANCE)
                : ImmutableList.of(ShapeOrientationPropertyAxis.INSTANCE);
    }

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(@NotNull BlockArchitecture block,
            @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        var face = hit.getDirection();
        var secondaryUse = player.isSecondaryUseActive();
        var axis = face.getAxis().isHorizontal() && !secondaryUse
                ? face.getClockWise().getAxis() : player.getDirection().getAxis();
        if (secondaryUse && ((this.kind != Kind.MULLION && hit.getLocation().y() <= player.getEyeY())
                || Direction.orderedByNearest(player)[0].getAxis().isVertical())) {
            axis = Direction.Axis.Y;
        }
        var normal = ShapeOrientationPropertyAxis.of(axis);
        if (this.kind == Kind.FRAME) {
            return ShapeOrientation.forProperties(normal);
        }
        var turned = axis == Direction.Axis.Y ? player.getDirection().getAxis() == Direction.Axis.X : secondaryUse;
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

    private enum Kind {
        FRAME, MULLION, SMART
    }
}
