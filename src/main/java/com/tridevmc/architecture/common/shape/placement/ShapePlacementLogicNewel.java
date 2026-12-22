package com.tridevmc.architecture.common.shape.placement;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.orientation.EnumPlacementAnchor;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyAnchor;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertySpin;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public final class ShapePlacementLogicNewel implements IShapePlacementLogic<BlockArchitecture> {

    public static final ShapePlacementLogicNewel INSTANCE = new ShapePlacementLogicNewel();

    private final ImmutableCollection<ShapeOrientationProperty<?>> properties =
            ImmutableList.<ShapeOrientationProperty<?>>builder()
                    .addAll(ShapePlacementLogicOnFace.CORNER.getProperties())
                    .add(ShapeOrientationPropertyAnchor.INSTANCE).build();

    private ShapePlacementLogicNewel() {
    }

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(@NotNull BlockArchitecture block,
            @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        var corner = ShapePlacementLogicOnFace.CORNER.getShapeOrientationForPlacement(block, level, pos, player, hit);
        var anchor = EnumPlacementAnchor.CORNER;
        if (player.isSecondaryUseActive()
                && EnumBlockFaceSection.fromHitResult(player.getDirection(), hit) == EnumBlockFaceSection.MIDDLE) {
            anchor = EnumPlacementAnchor.CENTER;
        }
        return ShapeOrientation.forProperties(
                corner.getValue(ShapeOrientationPropertyFacing.INSTANCE),
                corner.getValue(ShapeOrientationPropertySpin.INSTANCE),
                ShapeOrientationPropertyAnchor.of(anchor));
    }

    @Override
    public @NotNull ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return this.properties;
    }
}
