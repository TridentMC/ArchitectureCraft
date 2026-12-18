package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.core.math.ITrans3;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ShapePlacementLogicGableOverhang implements IShapePlacementLogic<BlockArchitecture> {
    public static final ShapePlacementLogicGableOverhang LEFT = new ShapePlacementLogicGableOverhang(Direction.SOUTH);
    public static final ShapePlacementLogicGableOverhang RIGHT = new ShapePlacementLogicGableOverhang(Direction.NORTH);

    private final Direction localUphillDirection;

    private ShapePlacementLogicGableOverhang(Direction localUphillDirection) {
        this.localUphillDirection = localUphillDirection;
    }

    @Override
    public @NotNull ShapeOrientation getShapeOrientationForPlacement(
            @NotNull BlockArchitecture block, @NotNull Level level, @NotNull BlockPos placementPos,
            @NotNull Player placer, @NotNull BlockHitResult hit) {
        if (!placer.isSecondaryUseActive()
                && level.getBlockState(hit.getBlockPos()) instanceof BlockStateShape support
                && support.getBlock() instanceof BlockShape<?> roof) {
            var shape = roof.getGeometryShape(support);
            var frame = support.getTransform();
            if (block instanceof BlockShape<?> placing && shape.getPlacementLogic() == placing.getPlacementLogic()
                    && frame.transformDirection(Direction.SOUTH).getAxis() == hit.getDirection().getAxis()) {
                return support.getOrientation();
            }
            var aligned = this.align(shape, frame, hit.getDirection());
            if (aligned != null) {
                return aligned;
            }
        }
        return ShapePlacementLogicStairLike.INSTANCE.getShapeOrientationForPlacement(
                block, level, placementPos, placer, hit);
    }

    @Override
    public @NotNull ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return ShapePlacementLogicStairLike.INSTANCE.getProperties();
    }

    private @Nullable ShapeOrientation align(EnumShape roof, ITrans3 roofTransform, Direction clickedFace) {
        var localUphill = switch (roof) {
            case ROOF_TILE, ROOF_OVERHANG -> clickedFace.getAxis()
                    == roofTransform.transformDirection(Direction.NORTH).getAxis() ? Direction.EAST : null;
            case ROOF_INNER_CORNER, ROOF_OVERHANG_INNER_CORNER ->
                    cornerUphill(roofTransform, clickedFace, Direction.NORTH, Direction.WEST);
            case ROOF_OUTER_CORNER, ROOF_OVERHANG_OUTER_CORNER -> cornerUphill(roofTransform, clickedFace, Direction.SOUTH, Direction.EAST);
            default -> null;
        };
        if (localUphill == null) {
            return null;
        }

        var uphill = roofTransform.transformDirection(localUphill);
        var up = roofTransform.transformDirection(Direction.UP);
        var forward = this.localUphillDirection == Direction.SOUTH ? uphill : uphill.getOpposite();

        var orientation = ShapePlacementLogicOnFace.along(up, forward);
        // Facing is the world direction of the model's west edge, which mounts to the roof.
        var facing = orientation.getValue(ShapeOrientationPropertyFacing.INSTANCE);
        return facing.value() == clickedFace ? orientation : null;
    }

    private static @Nullable Direction cornerUphill(ITrans3 transform, Direction clickedFace,
                                                    Direction eastSlopeEdge, Direction southSlopeEdge) {
        if (clickedFace == transform.transformDirection(eastSlopeEdge)) {
            return Direction.EAST;
        }
        if (clickedFace == transform.transformDirection(southSlopeEdge)) {
            return Direction.SOUTH;
        }
        return null;
    }
}
