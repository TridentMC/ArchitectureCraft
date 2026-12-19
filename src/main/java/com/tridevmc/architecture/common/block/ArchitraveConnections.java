package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.BlockSmartTrim.Port;
import com.tridevmc.architecture.common.block.BlockSmartTrim.Profile;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnFace;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointedWithSpin;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.Set;

final class ArchitraveConnections {
    private ArchitraveConnections() {
    }

    static ShapeOrientation orientationForPlacement(LevelReader level, BlockPos pos,
                                                    ShapeOrientation fallback, BlockPos clickedNeighbor) {
        Optional<ITrans3> first = Optional.empty();
        for (var direction : Direction.values()) {
            var neighborPos = pos.relative(direction);
            var continuation = findNeighborContinuation(level, neighborPos, direction.getOpposite());
            if (continuation.isEmpty()) {
                continue;
            }
            if (neighborPos.equals(clickedNeighbor)) {
                return orientationForFrame(continuation.get());
            }
            if (first.isEmpty()) {
                first = continuation;
            }
        }
        return first.isPresent() ? orientationForFrame(first.get()) : fallback;
    }

    static BlockState updateProfile(BlockSmartTrim trim, LevelReader level, BlockPos pos,
                                    BlockStateShape state) {
        var resolved = resolveProfile(trim, level, pos, state);
        var current = state.getValue(trim.profileProperty());
        if (current != Profile.STRAIGHT
                && allPortsConnected(trim.geometry(current),
                        trim.turn(resolved.frame(), current), resolved.connected())) {
            return state;
        }
        if (resolved.connected().isEmpty()
                || hasConnectedPort(trim.geometry(resolved.profile()),
                        trim.turn(resolved.frame(), resolved.profile()), resolved.connected())) {
            return state.setValue(trim.profileProperty(), resolved.profile());
        }
        // The stored run no longer serves any neighbour; turn to follow the one that still connects.
        var continuation = findConnectedContinuation(level, pos, resolved.connected());
        if (continuation.isPresent()) {
            var orientation = orientationForFrame(continuation.get());
            var oriented = orientation.applyToState(state);
            if (oriented instanceof BlockStateShape shape) {
                return withOrientationProfile(trim, level, pos, shape);
            }
        }
        return state.setValue(trim.profileProperty(), resolved.profile());
    }

    static BlockState withOrientationProfile(BlockSmartTrim trim, LevelReader level, BlockPos pos,
                                             BlockStateShape state) {
        return state.setValue(trim.profileProperty(), resolveProfile(trim, level, pos, state).profile());
    }

    private static ResolvedProfile resolveProfile(BlockSmartTrim trim, LevelReader level, BlockPos pos,
                                                  BlockStateShape state) {
        var frame = frameOf(state.getOrientation());
        var connected = trim.levelConnections(level, pos, frame, frame.transformDirection(Direction.UP));
        return new ResolvedProfile(frame, connected, trim.levelProfile(frame, connected));
    }

    private static boolean hasConnectedPort(EnumShape geometry, ITrans3 transform, Set<Port> connected) {
        return BlockSmartTrim.ports(geometry).stream()
                .map(port -> port.transform(transform))
                .anyMatch(connected::contains);
    }

    private static boolean allPortsConnected(EnumShape geometry, ITrans3 transform, Set<Port> connected) {
        return BlockSmartTrim.ports(geometry).stream()
                .map(port -> port.transform(transform))
                .allMatch(connected::contains);
    }

    private static Optional<ITrans3> findConnectedContinuation(LevelReader level, BlockPos pos,
                                                               Set<Port> connected) {
        for (var direction : Direction.values()) {
            if (connected.stream().noneMatch(port -> port.face() == direction)) {
                continue;
            }
            var continuation = findNeighborContinuation(level, pos.relative(direction),
                    direction.getOpposite());
            if (continuation.isPresent()) {
                return continuation;
            }
        }
        return Optional.empty();
    }

    private static Optional<ITrans3> findNeighborContinuation(LevelReader level, BlockPos neighborPos,
                                                              Direction portFace) {
        if (!level.hasChunkAt(neighborPos)
                || !(level.getBlockState(neighborPos) instanceof BlockStateShape neighborState)
                || !(neighborState.getBlock() instanceof BlockShape<?> neighborBlock)) {
            return Optional.empty();
        }
        var geometry = neighborBlock.getGeometryShape(neighborState);
        if (geometry != EnumShape.ARCHITRAVE && geometry != EnumShape.ARCHITRAVE_CORNER) {
            return Optional.empty();
        }
        var transform = neighborState.getTransform();
        return BlockSmartTrim.ports(geometry).stream()
                .filter(port -> port.transform(transform).face() == portFace)
                .findFirst()
                .map(port -> continuationFrame(geometry, transform, port.face()));
    }

    private static ITrans3 continuationFrame(EnumShape geometry, ITrans3 transform, Direction localFace) {
        if (geometry == EnumShape.ARCHITRAVE_CORNER && localFace == Direction.SOUTH) {
            return BlockSmartTrim.turnFrame(transform, 3);
        }
        return transform;
    }

    private static ShapeOrientation orientationForFrame(ITrans3 frame) {
        return ShapePlacementLogicOnFace.forFrame(frame.transformDirection(Direction.WEST),
                frame.transformDirection(Direction.UP));
    }

    static void scheduleNeighbors(ServerLevel level, BlockPos pos) {
        for (var direction : Direction.values()) {
            var neighborPos = pos.relative(direction);
            if (level.hasChunkAt(neighborPos)
                    && level.getBlockState(neighborPos).getBlock() instanceof BlockSmartTrim trim
                    && !trim.isBalustrade()) {
                level.scheduleTick(neighborPos, trim, 1);
            }
        }
    }

    private static ITrans3Immutable frameOf(ShapeOrientation orientation) {
        return ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(orientation)
                .asImmutable();
    }

    private record ResolvedProfile(ITrans3Immutable frame, Set<Port> connected, Profile profile) {
    }
}
