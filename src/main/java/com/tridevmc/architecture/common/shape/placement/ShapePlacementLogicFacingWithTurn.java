package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.EnumTurn;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyTurn;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

public class ShapePlacementLogicFacingWithTurn implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicFacingWithTurn INSTANCE = new ShapePlacementLogicFacingWithTurn();
    private final ImmutableCollection<ShapeOrientationProperty<?>> properties = ImmutableList.of(
            ShapeOrientationPropertyTurn.INSTANCE,
            ShapeOrientationPropertyFacing.INSTANCE
    );

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(@NotNull BlockArchitecture beingPlaced, @NotNull Level level, @NotNull BlockPos placementPos, @NotNull Player placer, @NotNull BlockHitResult hitResult) {
        var aligned = ArchPlacement.align(beingPlaced, level, placer, hitResult);
        if (aligned != null) {
            return aligned;
        }
        var face = hitResult.getDirection();
        var facing = placer.isSecondaryUseActive() ? face : face.getOpposite();
        var depth = ShapePlacementLogicOnFace.tangent(face, placer).getAxis();
        var turned = face.getAxis().isVertical() ? depth == Direction.Axis.X : depth == Direction.Axis.Y;
        return ShapeOrientation.forProperties(
                ShapeOrientationPropertyFacing.of(facing),
                ShapeOrientationPropertyTurn.of(turned ? EnumTurn.TURNED : EnumTurn.UNTURNED)
        );
    }

    @Override
    public @NotNull ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }
}