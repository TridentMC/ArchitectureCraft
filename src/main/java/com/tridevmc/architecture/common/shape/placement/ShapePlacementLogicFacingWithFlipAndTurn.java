package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.EnumFlip;
import com.tridevmc.architecture.common.shape.orientation.EnumTurn;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFlip;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyTurn;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

public class ShapePlacementLogicFacingWithFlipAndTurn implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicFacingWithFlipAndTurn INSTANCE = new ShapePlacementLogicFacingWithFlipAndTurn();
    private final ImmutableCollection<ShapeOrientationProperty<?>> properties = ImmutableList.of(
            ShapeOrientationPropertyFlip.INSTANCE,
            ShapeOrientationPropertyTurn.INSTANCE,
            ShapeOrientationPropertyFacing.INSTANCE
    );

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(@NotNull BlockArchitecture beingPlaced, @NotNull Level level, @NotNull BlockPos placementPos, @NotNull Player placer, @NotNull BlockHitResult hitResult) {
        var faceClicked = hitResult.getDirection();
        var lookAxis = placer.getDirection().getAxis();
        var turned = faceClicked.getAxis().isHorizontal()
                ? faceClicked.getAxis() != lookAxis : lookAxis == Direction.Axis.Z;

        return ShapeOrientation.forProperties(
                ShapeOrientationPropertyFacing.of(faceClicked.getOpposite()),
                ShapeOrientationPropertyFlip.of(placer.isSecondaryUseActive() ? EnumFlip.FLIPPED : EnumFlip.STANDARD),
                ShapeOrientationPropertyTurn.of(turned ? EnumTurn.TURNED : EnumTurn.UNTURNED)
        );
    }

    @Override
    public @NotNull ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }
}
