package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.core.math.ITrans3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;

import java.util.ArrayList;
import java.util.List;

final class SlopeConnectionLinks {
    private SlopeConnectionLinks() {
    }

    static List<IShapeConnections.Link> links(BlockSmartSlope slope, LevelReader level, BlockPos pos,
                                              BlockStateShape state) {
        var frame = frame(state.getTransform());
        var kind = geometryKind(slope.getGeometryShape(state));
        if (kind == Geometry.NONE) {
            return List.of();
        }
        var links = new ArrayList<IShapeConnections.Link>();
        for (var side : Direction.values()) {
            if (side.getAxis() == frame.up().getAxis()) {
                continue;
            }
            if (!(level.getBlockState(pos.relative(side)) instanceof BlockStateShape neighborState)
                    || !(neighborState.getBlock() instanceof BlockShape<?> neighborBlock)
                    || !isCompatible(slope.getShape(), neighborBlock.getShape())) {
                continue;
            }
            var neighborTransform = neighborState.getTransform();
            if (neighborTransform.transformDirection(Direction.UP) != frame.up()) {
                continue;
            }
            var neighborKind = geometryKind(neighborBlock.getGeometryShape(neighborState));
            if (neighborKind == Geometry.NONE) {
                continue;
            }
            var tangent = cross(side, frame.up());
            if (facePattern(kind, frame, side, tangent)
                    == facePattern(neighborKind, frame(neighborTransform), side.getOpposite(), tangent)) {
                links.add(new IShapeConnections.Link(pos.relative(side),
                        IShapeConnections.EnumConnectionKind.CONNECTED));
            }
        }
        return links;
    }

    private static Frame frame(ITrans3 transform) {
        return new Frame(
                transform.transformDirection(Direction.UP),
                transform.transformDirection(Direction.EAST),
                transform.transformDirection(Direction.SOUTH)
        );
    }

    private static boolean isCompatible(EnumShape family, EnumShape shape) {
        return switch (family) {
            case STAIRS_SMART -> shape == EnumShape.STAIRS_SMART || shape == EnumShape.STAIRS
                    || shape == EnumShape.STAIRS_INNER_CORNER || shape == EnumShape.STAIRS_OUTER_CORNER;
            case ROOF -> shape == EnumShape.ROOF || shape == EnumShape.ROOF_TILE
                    || shape == EnumShape.ROOF_INNER_CORNER || shape == EnumShape.ROOF_OUTER_CORNER;
            default -> shape == family;
        };
    }

    private static Geometry geometryKind(EnumShape shape) {
        return switch (shape) {
            case STAIRS, ROOF_TILE -> Geometry.SLOPE;
            case STAIRS_INNER_CORNER, ROOF_INNER_CORNER -> Geometry.INNER;
            case STAIRS_OUTER_CORNER, ROOF_OUTER_CORNER -> Geometry.OUTER;
            default -> Geometry.NONE;
        };
    }

    private static FacePattern facePattern(Geometry geometry, Frame frame, Direction face, Direction tangent) {
        int faceH = dot(face, frame.uphill());
        int faceS = dot(face, frame.side());
        int tangentH = dot(tangent, frame.uphill());
        int tangentS = dot(tangent, frame.side());
        return FacePattern.of(
                geometry.isHigh(2 * faceH + tangentH, 2 * faceS + tangentS),
                geometry.isHigh(2 * faceH - tangentH, 2 * faceS - tangentS)
        );
    }

    private static int dot(Direction a, Direction b) {
        return a.getStepX() * b.getStepX() + a.getStepY() * b.getStepY() + a.getStepZ() * b.getStepZ();
    }

    private static Direction cross(Direction a, Direction b) {
        return Direction.getApproximateNearest(
                a.getStepY() * b.getStepZ() - a.getStepZ() * b.getStepY(),
                a.getStepZ() * b.getStepX() - a.getStepX() * b.getStepZ(),
                a.getStepX() * b.getStepY() - a.getStepY() * b.getStepX()
        );
    }

    private record Frame(Direction up, Direction uphill, Direction side) {
    }

    private enum Geometry {
        NONE {
            @Override
            boolean isHigh(int localX, int localZ) {
                return false;
            }
        },
        SLOPE {
            @Override
            boolean isHigh(int localX, int localZ) {
                return localX > 0;
            }
        },
        INNER {
            @Override
            boolean isHigh(int localX, int localZ) {
                return localX > 0 || localZ > 0;
            }
        },
        OUTER {
            @Override
            boolean isHigh(int localX, int localZ) {
                return localX > 0 && localZ > 0;
            }
        };

        abstract boolean isHigh(int localX, int localZ);
    }

    private enum FacePattern {
        NONE, POSITIVE, NEGATIVE, FULL;

        static FacePattern of(boolean positiveHalf, boolean negativeHalf) {
            if (positiveHalf) {
                return negativeHalf ? FULL : POSITIVE;
            }
            return negativeHalf ? NEGATIVE : NONE;
        }
    }
}
