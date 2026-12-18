package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.EnumSpin;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertySpin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

/**
 * Implementation of {@link IShapePlacementLogic} that points the shape based on the player's look vector, and spins
 * the shape based on the side of the block the player clicked on during placement.
 */
public class ShapePlacementLogicStairLike implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicStairLike INSTANCE = new ShapePlacementLogicStairLike();
    public static final ShapePlacementLogicStairLike CORNICE = new ShapePlacementLogicStairLike(true);

    private final boolean mountOnHorizontalFace;
    private final ImmutableCollection<ShapeOrientationProperty<?>> properties = ImmutableList.of(
            ShapeOrientationPropertyFacing.INSTANCE,
            ShapeOrientationPropertySpin.INSTANCE
    );

    public ShapePlacementLogicStairLike() {
        this(false);
    }

    private ShapePlacementLogicStairLike(boolean mountOnHorizontalFace) {
        this.mountOnHorizontalFace = mountOnHorizontalFace;
    }

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(
            @NotNull BlockArchitecture beingPlaced,
            @NotNull Level level,
            @NotNull BlockPos placementPos,
            @NotNull Player placer,
            @NotNull BlockHitResult hitResult) {
        var nearestDirection = Direction.orderedByNearest(placer)[0];
        var secondaryUse = placer.isSecondaryUseActive();
        var playerFacing = secondaryUse ? nearestDirection.getOpposite() : nearestDirection;

        var horizontalDirection = placer.getDirection();

        var hitSide = hitResult.getDirection();
        var hitSection = EnumBlockFaceSection.fromHitResult(horizontalDirection, placementPos, hitResult);

        var onHorizontalFace = this.mountOnHorizontalFace && hitSide.getAxis().isVertical() && !secondaryUse;
        // Secondary use on a side face also allows vertical poses.
        var vertical = onHorizontalFace || secondaryUse && hitSide.getAxis().isHorizontal()
                && nearestDirection.getAxis().isVertical();
        var facing = onHorizontalFace ? hitSide
                : vertical ? nearestDirection.getOpposite() : horizontalDirection.getOpposite();
        var spin = vertical ? EnumSpin.byIndex(horizontalDirection.get2DDataValue())
                : this.getSpin(hitSide, playerFacing, hitSection);

        return ShapeOrientation.forProperties(
                ShapeOrientationPropertyFacing.of(facing),
                ShapeOrientationPropertySpin.of(spin)
        );
    }

    @NotNull
    private EnumSpin getSpin(Direction hitSide, Direction playerFacing, EnumBlockFaceSection hitSection) {
        var spin = EnumSpin.NONE;
        if (hitSide == Direction.DOWN) {
            spin = EnumSpin.HALF;
        }

        if (playerFacing.getAxis().isVertical()) {
            if (playerFacing == Direction.UP) {
                spin = EnumSpin.HALF;
            }
        } else {
            if (hitSide.getAxis().isHorizontal()) {
                switch (hitSection) {
                    case TOP -> {
                        spin = EnumSpin.HALF;
                    }
                    case LEFT -> {
                        spin = EnumSpin.ONE_QUARTER;
                    }
                    case RIGHT -> {
                        spin = EnumSpin.THREE_QUARTER;
                    }
                }
            }
        }
        return spin;
    }

    @Override
    @NotNull
    public ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }

}
