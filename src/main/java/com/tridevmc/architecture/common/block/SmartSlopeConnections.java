package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.BlockSmartSlope.Profile;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnFace;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointedWithSpin;
import com.tridevmc.architecture.core.math.ITrans3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

final class SmartSlopeConnections {
    private static final Direction[][] PERPENDICULAR = perpendicularDirections();
    private static final Optional<Geometry> SLOPE_GEOMETRY = Optional.of(Geometry.SLOPE);
    private static final Optional<Geometry> INNER_GEOMETRY = Optional.of(Geometry.INNER);
    private static final Optional<Geometry> OUTER_GEOMETRY = Optional.of(Geometry.OUTER);

    private SmartSlopeConnections() {
    }

    static ShapeOrientation orientationForPlacement(SlopeFamily family, BlockGetter level, BlockPos pos,
                                                    ShapeOrientation fallback) {
        var frame = frame(ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(fallback));
        var neighbors = neighborPatterns(family, level, pos, frame.up());
        var uphill = choosePlacement(frame.up(), frame.uphill(), neighbors);
        return ShapePlacementLogicOnFace.forFrame(uphill.getOpposite(), frame.up());
    }

    static Profile profile(SlopeFamily family, BlockGetter level, BlockPos pos, BlockStateShape state) {
        var frame = frame(ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state));
        return bestProfile(frame, neighborPatterns(family, level, pos, frame.up())).profile();
    }

    static List<IShapeConnections.Link> connections(SlopeFamily family, BlockGetter level, BlockPos pos,
                                                    BlockStateShape state) {
        var frame = frame(ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state));
        var neighbors = neighborPatterns(family, level, pos, frame.up());
        var best = bestProfile(frame, neighbors).profile();
        var effective = best.turn() ? frame.turned() : frame;
        var links = new ArrayList<IShapeConnections.Link>();
        for (var direction : PERPENDICULAR[frame.up().getAxis().ordinal()]) {
            if (matches(best, effective, neighbors, direction)) {
                links.add(new IShapeConnections.Link(pos.relative(direction),
                        IShapeConnections.EnumConnectionKind.CONNECTED));
            }
        }
        return List.copyOf(links);
    }

    private static Direction choosePlacement(Direction up, Direction defaultUphill, FacePattern[] neighbors) {
        Direction bestUphill = defaultUphill;
        var best = new Choice(Profile.SLOPE, -1);
        int bestDistance = Integer.MAX_VALUE;
        for (var uphill : PERPENDICULAR[up.getAxis().ordinal()]) {
            var choice = bestProfile(new Frame(up, uphill, cross(uphill, up)), neighbors);
            int distance = uphill == defaultUphill ? 0 : uphill == defaultUphill.getOpposite() ? 2 : 1;
            if (choice.score() > best.score()
                    || choice.score() == best.score() && (distance < bestDistance
                    || distance == bestDistance && choice.profile().ordinal() < best.profile().ordinal())) {
                bestUphill = uphill;
                best = choice;
                bestDistance = distance;
            }
        }
        return bestUphill;
    }

    private static Choice bestProfile(Frame frame, FacePattern[] neighbors) {
        var best = new Choice(Profile.SLOPE, -1);
        for (var profile : Profile.values()) {
            int score = score(profile, frame, neighbors);
            if (score > best.score()) {
                best = new Choice(profile, score);
            }
        }
        return best;
    }

    private static int score(Profile profile, Frame frame, FacePattern[] neighbors) {
        var effective = profile.turn() ? frame.turned() : frame;
        int score = 0;
        for (var direction : PERPENDICULAR[frame.up().getAxis().ordinal()]) {
            if (matches(profile, effective, neighbors, direction)) {
                score++;
            }
        }
        return score;
    }

    private static boolean matches(Profile profile, Frame effective, FacePattern[] neighbors, Direction direction) {
        var neighbor = neighbors[direction.ordinal()];
        return neighbor != FacePattern.ABSENT
                && facePattern(profile.kind(), effective, direction, cross(direction, effective.up())) == neighbor;
    }

    private static FacePattern[] neighborPatterns(SlopeFamily family, BlockGetter level, BlockPos pos, Direction up) {
        var patterns = new FacePattern[Direction.values().length];
        Arrays.fill(patterns, FacePattern.ABSENT);
        for (var side : PERPENDICULAR[up.getAxis().ordinal()]) {
            patterns[side.ordinal()] = neighborPattern(family, level, pos, up, side);
        }
        return patterns;
    }

    private static FacePattern neighborPattern(SlopeFamily family, BlockGetter level, BlockPos pos,
                                               Direction up, Direction side) {
        var neighborPos = pos.relative(side);
        if (level instanceof LevelReader reader && !reader.hasChunkAt(neighborPos)) {
            return FacePattern.ABSENT;
        }
        if (!(level.getBlockState(neighborPos) instanceof BlockStateShape state)
                || !(state.getBlock() instanceof BlockShape<?> block)
                || !family.supportsProfile(block.getShape())) {
            return FacePattern.ABSENT;
        }
        var transform = state.getTransform();
        if (transform.transformDirection(Direction.UP) != up) {
            return FacePattern.ABSENT;
        }
        var geometry = geometryOf(block.getGeometryShape(state));
        if (geometry.isEmpty()) {
            return FacePattern.ABSENT;
        }
        return facePattern(geometry.get(), frame(transform), side.getOpposite(), cross(side, up));
    }

    private static FacePattern facePattern(Geometry geometry, Frame frame, Direction face, Direction tangent) {
        int faceH = dot(face, frame.uphill());
        int faceS = dot(face, frame.side());
        int tangentH = dot(tangent, frame.uphill());
        int tangentS = dot(tangent, frame.side());
        return FacePattern.of(
                geometry.high(2 * faceH + tangentH, 2 * faceS + tangentS),
                geometry.high(2 * faceH - tangentH, 2 * faceS - tangentS)
        );
    }

    private static Frame frame(ITrans3 transform) {
        return new Frame(
                transform.transformDirection(Direction.UP),
                transform.transformDirection(Direction.EAST),
                transform.transformDirection(Direction.SOUTH)
        );
    }

    private static Optional<Geometry> geometryOf(EnumShape shape) {
        return switch (shape) {
            case STAIRS, ROOF_TILE -> SLOPE_GEOMETRY;
            case STAIRS_INNER_CORNER, ROOF_INNER_CORNER -> INNER_GEOMETRY;
            case STAIRS_OUTER_CORNER, ROOF_OUTER_CORNER -> OUTER_GEOMETRY;
            default -> Optional.empty();
        };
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

    private static Direction[][] perpendicularDirections() {
        var order = new Direction[]{Direction.EAST, Direction.SOUTH, Direction.WEST,
                Direction.NORTH, Direction.UP, Direction.DOWN};
        var result = new Direction[Direction.Axis.values().length][];
        for (var axis : Direction.Axis.values()) {
            result[axis.ordinal()] = Arrays.stream(order)
                    .filter(direction -> direction.getAxis() != axis)
                    .toArray(Direction[]::new);
        }
        return result;
    }

    private record Frame(Direction up, Direction uphill, Direction side) {
        Frame turned() {
            return new Frame(this.up, this.side.getOpposite(), this.uphill);
        }
    }

    private record Choice(Profile profile, int score) {
    }

    enum Geometry {
        SLOPE {
            @Override
            boolean high(int localX, int localZ) {
                return localX > 0;
            }
        },
        INNER {
            @Override
            boolean high(int localX, int localZ) {
                return localX > 0 || localZ > 0;
            }
        },
        OUTER {
            @Override
            boolean high(int localX, int localZ) {
                return localX > 0 && localZ > 0;
            }
        };

        abstract boolean high(int localX, int localZ);
    }

    private enum FacePattern {
        ABSENT, NONE, POSITIVE, NEGATIVE, FULL;

        static FacePattern of(boolean positiveHalf, boolean negativeHalf) {
            if (positiveHalf) {
                return negativeHalf ? FULL : POSITIVE;
            }
            return negativeHalf ? NEGATIVE : NONE;
        }
    }
}
