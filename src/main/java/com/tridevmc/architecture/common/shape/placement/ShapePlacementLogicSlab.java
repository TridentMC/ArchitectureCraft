package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

/**
 * An implementation of {@link IShapePlacementLogic} intended to emulate vanilla slab placement logic but providing
 * support for slabs to be placed on walls when the player is crouching.
 */
public class ShapePlacementLogicSlab implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicSlab INSTANCE = new ShapePlacementLogicSlab();
    private final ImmutableCollection<ShapeOrientationProperty<?>> properties = ImmutableList.of(
            ShapeOrientationPropertyFacing.INSTANCE
    );

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(
            @NotNull BlockArchitecture beingPlaced,
            @NotNull Level level,
            @NotNull BlockPos placementPos,
            @NotNull Player placer,
            @NotNull BlockHitResult hitResult) {
        var secondaryUse = placer.isSecondaryUseActive();
        var bias = secondaryUse ? SlabSupportSurface.find(level, hitResult, placer) : null;
        var facing = bias != null ? bias.facing(hitResult)
                : secondaryUse ? getCrouchedFacing(hitResult) : getRegularFacing(placementPos, hitResult);
        return ShapeOrientation.forProperties(ShapeOrientationPropertyFacing.of(facing));
    }

    public static Direction getRegularFacing(BlockPos placementPos, BlockHitResult hit) {
        var clickedFace = hit.getDirection();
        if (clickedFace.getAxis().isVertical()) {
            return clickedFace.getOpposite();
        }
        return hit.getLocation().y - placementPos.getY() > 0.5 ? Direction.UP : Direction.DOWN;
    }

    public static Direction getFaceSectionLook(Direction face) {
        return face.getAxis().isVertical() ? Direction.NORTH : face.getOpposite();
    }

    private static Direction getCrouchedFacing(BlockHitResult hit) {
        var face = hit.getDirection();
        var look = getFaceSectionLook(face);
        var top = face.getAxis().isVertical() ? look : Direction.UP;
        return switch (EnumBlockFaceSection.fromHitResult(look, hit)) {
            case TOP -> top;
            case BOTTOM -> top.getOpposite();
            case LEFT -> look.getCounterClockWise();
            case RIGHT -> look.getClockWise();
            case MIDDLE -> face.getOpposite();
        };
    }

    @Override
    @NotNull
    public ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }
}
