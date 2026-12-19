package com.tridevmc.architecture.common.shape.placement;

import com.google.common.collect.ImmutableCollection;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockSmartTrim;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationProperty;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public enum ShapePlacementLogicSmart implements IShapePlacementLogic<BlockArchitecture> {
    ROOF_JOINT {
        @Override
        public ShapeOrientation getShapeOrientationForPlacement(BlockArchitecture block, Level level, BlockPos pos,
                                                               Player player, BlockHitResult hit) {
            var normal = mountingFace(block, level, player, hit);
            return ShapeOrientation.forProperties(ShapeOrientationPropertyFacing.of(normal));
        }

        @Override
        public ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
            return ShapePlacementLogicPointedByPlacedFace.INSTANCE.getProperties();
        }
    },
    ALONG_RUN {
        @Override
        public ShapeOrientation getShapeOrientationForPlacement(BlockArchitecture block, Level level, BlockPos pos,
                                                               Player player, BlockHitResult hit) {
            var up = mountingFace(block, level, player, hit);
            var uphill = ShapePlacementLogicOnFace.tangent(up, player);
            var fallback = ShapePlacementLogicOnFace.along(up, ShapePlacementLogicOnFace.cross(uphill, up));
            if (!player.isSecondaryUseActive() && block instanceof BlockSmartTrim trim && !trim.isBalustrade()) {
                return trim.orientationForPlacement(level, pos, fallback, hit.getBlockPos());
            }
            return fallback;
        }
    },
    BALUSTRADE {
        @Override
        public ShapeOrientation getShapeOrientationForPlacement(BlockArchitecture block, Level level, BlockPos pos,
                                                               Player player, BlockHitResult hit) {
            var extension = railExtension(block, level, player, hit);
            if (extension != null) {
                return extension;
            }
            return ShapePlacementLogicOnFace.EDGE.getShapeOrientationForPlacement(block, level, pos, player, hit);
        }
    },
    CORNICE {
        @Override
        public ShapeOrientation getShapeOrientationForPlacement(BlockArchitecture block, Level level, BlockPos pos,
                                                               Player player, BlockHitResult hit) {
            var outward = hit.getDirection();
            if (!player.isSecondaryUseActive()) {
                var extension = CorniceFacePlacement.extension(level.getBlockState(hit.getBlockPos()), outward);
                if (extension != null) {
                    return extension;
                }
            }
            var look = CorniceFacePlacement.look(player.getDirection(), outward);
            var edge = CorniceFacePlacement.edge(look, hit);
            if (edge != null) {
                // The trim is authored along the local bottom edge of the block.
                return ShapePlacementLogicOnFace.encode(outward, edge.getOpposite());
            }
            var up = outward.getAxis().isHorizontal()
                    ? Direction.UP : look;
            var connected = player.isSecondaryUseActive() ? null : corniceFrame(block, level, pos, outward, up);
            return connected != null ? connected : ShapePlacementLogicOnFace.encode(outward, up);
        }
    };

    @Override
    public ImmutableCollection<ShapeOrientationProperty<?>> getProperties() {
        return ShapePlacementLogicOnFace.ALONG_LOOK.getProperties();
    }

    private static Direction mountingFace(BlockArchitecture block, Level level, Player player, BlockHitResult hit) {
        var face = hit.getDirection();
        if (!player.isSecondaryUseActive() && block instanceof BlockShape<?> placing
                && level.getBlockState(hit.getBlockPos()) instanceof BlockStateShape support
                && support.getBlock() instanceof BlockShape<?> placed) {
            var compatible = switch (placing.getShape()) {
                case ROOF, ROOF_SMART_RIDGE, ROOF_SMART_VALLEY -> switch (placed.getShape()) {
                    case ROOF, ROOF_TILE, ROOF_INNER_CORNER, ROOF_OUTER_CORNER, ROOF_RIDGE, ROOF_VALLEY,
                         ROOF_SMART_RIDGE, ROOF_SMART_VALLEY -> true;
                    default -> false;
                };
                default -> support.is(block) || placed.getShape() == placing.getShape().getDefaultGeometry();
            };
            if (compatible) {
                var mount = support.getTransform().transformDirection(Direction.UP);
                if (mount.getAxis() != face.getAxis()) {
                    return mount;
                }
            }
        }
        return face;
    }

    public static @Nullable ShapeOrientation railExtension(BlockArchitecture block, Level level, Player player,
                                                             BlockHitResult hit) {
        if (!player.isSecondaryUseActive() && block instanceof BlockSmartTrim trim
                && level.getBlockState(hit.getBlockPos()) instanceof BlockStateShape support) {
            var edge = trim.getRailEdgeForExtension(support, hit.getDirection());
            if (edge != null) {
                return ShapePlacementLogicOnFace.along(support.getTransform().transformDirection(Direction.UP), edge);
            }
        }
        return null;
    }

    private static @Nullable ShapeOrientation corniceFrame(BlockArchitecture block, Level level, BlockPos pos,
                                                          Direction outward, Direction up) {
        var side = ShapePlacementLogicOnFace.cross(outward, up);
        ShapeOrientation frame = null;
        for (var direction : List.of(side, side.getOpposite(), up, up.getOpposite())) {
            var neighbor = pos.relative(direction);
            if (level.hasChunkAt(neighbor) && level.getBlockState(neighbor) instanceof BlockStateShape cornice
                    && cornice.is(block) && cornice.getTransform().transformDirection(Direction.WEST) == outward
                    && cornice.getTransform().transformDirection(Direction.SOUTH).getAxis() == direction.getAxis()) {
                if (frame != null && frame != cornice.getOrientation()) {
                    return null;
                }
                frame = cornice.getOrientation();
            }
        }
        if (frame != null) {
            return frame;
        }
        for (var horizontal : List.of(side, side.getOpposite())) {
            for (var vertical : List.of(up, up.getOpposite())) {
                var neighbor = pos.relative(horizontal).relative(vertical);
                if (level.hasChunkAt(neighbor) && level.getBlockState(neighbor) instanceof BlockStateShape cornice
                        && cornice.is(block) && cornice.getTransform().transformDirection(Direction.WEST) == outward) {
                    if (frame != null && frame != cornice.getOrientation()) {
                        return null;
                    }
                    frame = cornice.getOrientation();
                }
            }
        }
        return frame;
    }
}
