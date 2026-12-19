package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertySpin;
import com.google.common.collect.ImmutableList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class WindowConnections {

    private static final List<Direction> HEIGHTS = List.of(Direction.DOWN, Direction.UP);
    private static final List<Direction> FRAME_SIDES = List.of(Direction.EAST, Direction.WEST);
    private static final List<Direction> CORNER_SIDES = List.of(Direction.SOUTH, Direction.WEST);

    private WindowConnections() {
    }

    static @Nullable ImmutableList<String> parts(BlockGetter level, BlockPos pos, BlockStateShape state) {
        var shape = ((BlockWindow) state.getBlock()).getShape();
        var corner = shape == EnumShape.WINDOW_CORNER;
        var mullion = shape == EnumShape.WINDOW_MULLION;
        var sides = corner ? CORNER_SIDES : FRAME_SIDES;
        var transform = state.getTransform();
        var parts = ImmutableList.<String>builder();
        boolean joined = false;
        for (var height : HEIGHTS) {
            var vertical = transform.transformDirection(height);
            var upper = connected(level, pos, state, vertical);
            joined |= upper != null;
            if (corner) {
                parts.add((upper == null ? "post." : "post.connected.") + height.getName());
            } else if (upper == null) {
                parts.add("edge." + height.getName());
            } else if (mullion) {
                parts.add("post.connected." + height.getName());
            }
            addGlassCap(parts, state, upper, height);
            for (var side : sides) {
                var horizontal = transform.transformDirection(side);
                var across = connected(level, pos, state, horizontal);
                var variant = cornerVariant(level, pos, corner, vertical, horizontal, upper, across);
                if (variant != null) {
                    parts.add("corner." + variant + "." + height.getName() + "_" + side.getName());
                }
            }
        }
        for (var side : sides) {
            var across = connected(level, pos, state, transform.transformDirection(side));
            joined |= across != null;
            if (across == null) {
                parts.add("edge." + side.getName());
            }
            addGlassCap(parts, state, across, side);
        }
        if (!joined) {
            return null;
        }
        if (corner || mullion) {
            parts.add("post");
        }
        if (state.getValue(BlockWindow.GLAZED)) {
            parts.add("glass");
        }
        return parts.build();
    }

    private static @Nullable String cornerVariant(BlockGetter level, BlockPos pos, boolean corner,
            Direction vertical, Direction horizontal, @Nullable BlockStateShape upper, @Nullable BlockStateShape across) {
        if (upper == null) {
            return across == null ? "inner" : corner ? "across" : "horizontal";
        }
        if (across == null) {
            return "vertical";
        }
        // An inside post is only exposed when neither neighboring frame closes the diagonal.
        return connected(level, pos.relative(vertical), upper, horizontal) == null
                && connected(level, pos.relative(horizontal), across, vertical) == null ? "detached" : null;
    }

    private static void addGlassCap(ImmutableList.Builder<String> parts, BlockStateShape state,
                                     @Nullable BlockStateShape neighbor, Direction localSide) {
        if (neighbor != null && state.getValue(BlockWindow.GLAZED) && !neighbor.getValue(BlockWindow.GLAZED)) {
            var mullion = ((BlockWindow) state.getBlock()).getShape() == EnumShape.WINDOW_MULLION;
            var prefix = mullion && localSide.getAxis().isVertical() ? "glass.mullion_" : "glass.";
            parts.add(prefix + localSide.getName());
        }
    }

    static @Nullable BlockStateShape connected(BlockGetter level, BlockPos pos, BlockStateShape state, Direction side) {
        var other = compatibleNeighbor(level, pos, state, side);
        if (other == null) {
            return null;
        }
        return isDisabled(level, pos, side) ? null : other;
    }

    static boolean isDisabled(BlockGetter level, BlockPos pos, Direction side) {
        var here = BlockEntityShape.getAt(level, pos);
        var there = BlockEntityShape.getAt(level, pos.relative(side));
        return here != null && here.isConnectionDisabled(side)
                || there != null && there.isConnectionDisabled(side.getOpposite());
    }

    static @Nullable BlockStateShape compatibleNeighbor(BlockGetter level, BlockPos pos, BlockStateShape state, Direction side) {
        if (!(level.getBlockState(pos.relative(side)) instanceof BlockStateShape other)
                || !(other.getBlock() instanceof BlockWindow)) {
            return null;
        }
        if (state.getBlock() instanceof BlockSmartWindow && other.getBlock() instanceof BlockSmartWindow) {
            return spine(state) == spine(other) ? other : null;
        }
        var normal = planeAt(state, side);
        if (normal != null) {
            if (normal != planeAt(other, side.getOpposite())) {
                return null;
            }
            // Turned and unturned mullions run their posts along different axes; joining them leaves open frame ends.
            if (isMullion(state) && isMullion(other) && spine(state) != spine(other)) {
                return null;
            }
            return other;
        }
        if (!cornerSpine(state, side) || !cornerSpine(other, side.getOpposite())) {
            return null;
        }
        var transform = state.getTransform();
        var west = transform.transformDirection(Direction.WEST);
        var south = transform.transformDirection(Direction.SOUTH);
        var otherTransform = other.getTransform();
        var otherWest = otherTransform.transformDirection(Direction.WEST);
        var otherSouth = otherTransform.transformDirection(Direction.SOUTH);
        return west == otherWest && south == otherSouth || west == otherSouth && south == otherWest ? other : null;
    }

    static @Nullable Direction.Axis planeAt(BlockStateShape state, Direction side) {
        if (!(state.getBlock() instanceof BlockWindow window)) {
            return null;
        }
        var transform = state.getTransform();
        var spine = spine(state);
        if (window instanceof BlockSmartWindow && side.getAxis() != spine) {
            for (var axis : Direction.Axis.values()) {
                if (axis != side.getAxis() && axis != spine) {
                    return axis;
                }
            }
        }
        if (window.getShape() == EnumShape.WINDOW_CORNER) {
            if (side == transform.transformDirection(Direction.WEST)) {
                return transform.transformDirection(Direction.NORTH).getAxis();
            }
            if (side == transform.transformDirection(Direction.SOUTH)) {
                return transform.transformDirection(Direction.EAST).getAxis();
            }
            return null;
        }
        var plane = transform.transformDirection(Direction.NORTH).getAxis();
        return plane == side.getAxis() ? null : plane;
    }

    static @Nullable BlockStateShape cornerForPlacement(BlockGetter level, BlockPos pos, BlockStateShape neighbor,
                                                        Direction face, BlockStateShape target, boolean alternate) {
        if (cornerSpine(neighbor, face)) {
            return neighbor;
        }
        var plane = planeAt(neighbor, face);
        if (plane == null) {
            return null;
        }
        var transform = neighbor.getTransform();
        var along = transform.transformDirection(Direction.UP);
        if (along.getAxis() == face.getAxis()) {
            along = transform.transformDirection(Direction.EAST);
        }
        for (var end : List.of(along.getOpposite(), along)) {
            if (level.getBlockState(pos.relative(end)) instanceof BlockStateShape corner && cornerSpine(corner, end)
                    && connects(corner, neighbor, face.getOpposite())) {
                return corner;
            }
        }
        if (neighbor.getBlock() instanceof BlockWindow window && window.getShape() == EnumShape.WINDOW_CORNER) {
            return null;
        }
        var spineAxis = thirdAxis(plane, face.getAxis());
        var neighborUp = transform.transformDirection(Direction.UP);
        var spineDirection = neighborUp.getAxis() == spineAxis
                ? neighborUp : Direction.get(Direction.AxisDirection.POSITIVE, spineAxis);
        var armDir = face.getOpposite();
        var preferredArm = face.getAxis().isHorizontal() ? face.getClockWise() : null;
        var candidates = new ArrayList<BlockStateShape>();
        for (var possible : target.getBlock().getStateDefinition().getPossibleStates()) {
            if (!(possible instanceof BlockStateShape candidate) || candidate.getValue(BlockWindow.GLAZED)) {
                continue;
            }
            var candidateTransform = candidate.getTransform();
            if (candidateTransform.transformDirection(Direction.UP) != spineDirection) {
                continue;
            }
            if (!connects(candidate, neighbor, armDir)) {
                continue;
            }
            var otherArm = otherArm(candidate, armDir);
            if (otherArm == null) {
                continue;
            }
            if (compatibleNeighbor(level, pos, candidate, otherArm) != null) {
                return candidate;
            }
            var facing = ShapeOrientationPropertyFacing.INSTANCE;
            var spin = ShapeOrientationPropertySpin.INSTANCE;
            if (candidates.stream().noneMatch(existing ->
                    existing.getValue(facing) == candidate.getValue(facing) && existing.getValue(spin) == candidate.getValue(spin))) {
                candidates.add(candidate);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        BlockStateShape fallback = candidates.get(0);
        if (preferredArm != null) {
            for (var candidate : candidates) {
                if (otherArm(candidate, armDir) == preferredArm) {
                    fallback = candidate;
                    break;
                }
            }
        }
        if (!alternate) {
            return fallback;
        }
        for (var candidate : candidates) {
            if (candidate != fallback) {
                return candidate;
            }
        }
        return fallback;
    }

    private static @Nullable Direction otherArm(BlockStateShape corner, Direction armDir) {
        var transform = corner.getTransform();
        var west = transform.transformDirection(Direction.WEST);
        var south = transform.transformDirection(Direction.SOUTH);
        if (west == armDir) {
            return south;
        }
        if (south == armDir) {
            return west;
        }
        return null;
    }

    private static boolean connects(BlockStateShape state, BlockStateShape neighbor, Direction side) {
        var plane = planeAt(state, side);
        return plane != null && plane == planeAt(neighbor, side.getOpposite());
    }

    private static Direction.Axis thirdAxis(Direction.Axis first, Direction.Axis second) {
        for (var axis : Direction.Axis.values()) {
            if (axis != first && axis != second) {
                return axis;
            }
        }
        return Direction.Axis.Y;
    }

    private static boolean isMullion(BlockStateShape state) {
        return state.getBlock() instanceof BlockWindow window && window.getShape() == EnumShape.WINDOW_MULLION;
    }

    static boolean cornerSpine(BlockStateShape state, Direction side) {
        return state.getBlock() instanceof BlockWindow window && window.getShape() == EnumShape.WINDOW_CORNER
                && state.getTransform().transformDirection(Direction.UP).getAxis() == side.getAxis();
    }

    static Direction.Axis spine(BlockStateShape state) {
        return state.getTransform().transformDirection(Direction.UP).getAxis();
    }
}
