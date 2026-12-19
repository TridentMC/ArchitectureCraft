package com.tridevmc.architecture.common.block;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

final class SmartWindowConnections {
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private static final List<Direction> HEIGHTS = List.of(Direction.DOWN, Direction.UP);
    private static final Set<Direction> STRAIGHT = Set.of(Direction.EAST, Direction.WEST);

    private SmartWindowConnections() {
    }

    static ImmutableList<String> preview(EnumShape shape, boolean glazed) {
        return selectParts(shape, STRAIGHT, Set.of(), glazed, new EnumMap<>(Direction.class), new EnumMap<>(Direction.class), Set.of());
    }

    static ImmutableList<String> parts(BlockGetter level, BlockPos pos, BlockStateShape state) {
        var transform = state.getTransform();
        var connections = connections(level, pos, state);
        var arms = resolveArms(level, pos, state, connections.keySet());
        var windows = EnumSet.noneOf(Direction.class);
        var glazedWindows = EnumSet.noneOf(Direction.class);
        connections.forEach((side, connection) -> {
            if (connection == Connection.WINDOW || connection == Connection.GLAZED_WINDOW) {
                windows.add(side);
                if (connection == Connection.GLAZED_WINDOW) {
                    glazedWindows.add(side);
                }
            }
        });
        var stacked = new EnumMap<Direction, Set<Direction>>(Direction.class);
        var glazedStacked = new EnumMap<Direction, Set<Direction>>(Direction.class);
        for (var height : HEIGHTS) {
            var vertical = transform.transformDirection(height);
            var neighbor = WindowConnections.connected(level, pos, state, vertical);
            if (neighbor != null) {
                var matching = matchingArms(level, pos.relative(vertical), state, neighbor, arms);
                stacked.put(height, matching);
                if (neighbor.getValue(BlockWindow.GLAZED)) {
                    glazedStacked.put(height, matching);
                }
            }
        }
        return selectParts(((BlockWindow) state.getBlock()).getShape(), arms, windows, state.getValue(BlockWindow.GLAZED), stacked, glazedStacked, glazedWindows);
    }

    private static Set<Direction> matchingArms(BlockGetter level, BlockPos neighborPos, BlockStateShape state,
                                                 BlockStateShape neighbor, Set<Direction> arms) {
        var matches = EnumSet.noneOf(Direction.class);
        var smartNeighbor = neighbor.getBlock() instanceof BlockSmartWindow;
        var otherArms = smartNeighbor ? worldArms(neighbor, resolveArms(level, neighborPos, neighbor,
                connections(level, neighborPos, neighbor).keySet())) : Set.<Direction>of();
        for (var side : arms) {
            var worldSide = state.getTransform().transformDirection(side);
            if (smartNeighbor ? otherArms.contains(worldSide)
                    : WindowConnections.planeAt(state, worldSide) == WindowConnections.planeAt(neighbor, worldSide)) {
                matches.add(side);
            }
        }
        return matches;
    }

    static List<IShapeConnections.Link> supportLinks(BlockGetter level, BlockPos pos, BlockStateShape state) {
        var transform = state.getTransform();
        var links = new ArrayList<IShapeConnections.Link>();
        connections(level, pos, state).forEach((side, connection) -> {
            if (connection == Connection.SOLID) {
                links.add(new IShapeConnections.Link(pos.relative(transform.transformDirection(side)),
                        IShapeConnections.EnumConnectionKind.SUPPORT));
            }
        });
        return List.copyOf(links);
    }

    private static Set<Direction> resolveArms(BlockGetter level, BlockPos pos, BlockStateShape state,
                                              Set<Direction> connected) {
        if (!connected.isEmpty()) {
            return connected;
        }
        var transform = state.getTransform();
        var inherited = EnumSet.noneOf(Direction.class);
        for (var height : HEIGHTS) {
            var direction = transform.transformDirection(height);
            var neighbor = WindowConnections.connected(level, pos, state, direction);
            if (neighbor != null && neighbor.getBlock() instanceof BlockSmartWindow) {
                var neighborArms = worldArms(neighbor, connections(level, pos.relative(direction), neighbor).keySet());
                for (var side : SIDES) {
                    if (neighborArms.contains(transform.transformDirection(side))) {
                        inherited.add(side);
                    }
                }
            }
        }
        return inherited.isEmpty() ? STRAIGHT : inherited;
    }

    private static Set<Direction> worldArms(BlockStateShape state, Set<Direction> arms) {
        var worldArms = EnumSet.noneOf(Direction.class);
        var transform = state.getTransform();
        for (var arm : arms) {
            worldArms.add(transform.transformDirection(arm));
        }
        return worldArms;
    }

    private static EnumMap<Direction, Connection> connections(BlockGetter level, BlockPos pos, BlockStateShape state) {
        var connections = new EnumMap<Direction, Connection>(Direction.class);
        var transform = state.getTransform();
        var skylight = transform.transformDirection(Direction.NORTH).getAxis() == Direction.Axis.Y;
        for (var side : SIDES) {
            var worldSide = transform.transformDirection(side);
            var neighbor = WindowConnections.connected(level, pos, state, worldSide);
            if (neighbor != null) {
                connections.put(side, neighbor.getValue(BlockWindow.GLAZED) ? Connection.GLAZED_WINDOW : Connection.WINDOW);
            } else if (!skylight || worldSide.getAxis().isHorizontal()) {
                var otherPos = pos.relative(worldSide);
                var other = level.getBlockState(otherPos);
                if (!(other.getBlock() instanceof BlockWindow) && !WindowConnections.isDisabled(level, pos, worldSide)
                        && other.isFaceSturdy(level, otherPos, worldSide.getOpposite())) {
                    connections.put(side, Connection.SOLID);
                }
            }
        }
        return connections;
    }

    private static ImmutableList<String> selectParts(EnumShape shape, Set<Direction> arms, Set<Direction> windows, boolean glazed,
            EnumMap<Direction, Set<Direction>> stacked, EnumMap<Direction, Set<Direction>> glazedStacked,
            Set<Direction> glazedWindows) {
        var parts = ImmutableList.<String>builder();
        var post = shape == EnumShape.WINDOW_MULLION_SMART || arms.size() != 2 || arms.stream().noneMatch(arm -> arms.contains(arm.getOpposite()));
        if (post) {
            parts.add("post");
        }
        for (var height : HEIGHTS) {
            var joined = stacked.getOrDefault(height, Set.of());
            boolean hasRail = false;
            for (var side : SIDES) {
                if (arms.contains(side) && !joined.contains(side)) {
                    parts.add("rail." + height.getName() + "." + side.getName());
                    hasRail = true;
                }
            }
            if (hasRail && !post) {
                parts.add("hub." + height.getName());
                for (var side : SIDES) {
                    if (!arms.contains(side) || joined.contains(side)) {
                        parts.add("hub." + height.getName() + "." + side.getName());
                    }
                }
            }
        }
        for (var side : SIDES) {
            if (!arms.contains(side)) {
                continue;
            }
            var name = side.getName();
            if (!windows.contains(side)) {
                parts.add("edge." + name);
            }
            if (glazed) {
                parts.add("glass." + name);
                if (!glazedWindows.contains(side) && windows.contains(side)) {
                    parts.add("glass." + name + ".end");
                }
                for (var height : HEIGHTS) {
                    // Only cap pane edges where a rail was removed for a connected neighbour and it is not glazed.
                    if (stacked.getOrDefault(height, Set.of()).contains(side)
                            && !glazedStacked.getOrDefault(height, Set.of()).contains(side)) {
                        parts.add("glass." + name + "." + height.getName());
                    }
                }
            }
        }
        if (glazed && !post) {
            var eastWest = arms.contains(Direction.EAST) && arms.contains(Direction.WEST);
            var northSouth = arms.contains(Direction.NORTH) && arms.contains(Direction.SOUTH);
            for (var height : HEIGHTS) {
                var joined = stacked.getOrDefault(height, Set.of());
                var glazedJoined = glazedStacked.getOrDefault(height, Set.of());
                if (eastWest && joined.contains(Direction.EAST) && joined.contains(Direction.WEST)
                        && (!glazedJoined.contains(Direction.EAST) || !glazedJoined.contains(Direction.WEST))) {
                    parts.add("glass.center.ew." + height.getName());
                }
                if (northSouth && joined.contains(Direction.NORTH) && joined.contains(Direction.SOUTH)
                        && (!glazedJoined.contains(Direction.NORTH) || !glazedJoined.contains(Direction.SOUTH))) {
                    parts.add("glass.center.ns." + height.getName());
                }
            }
        }
        return parts.build();
    }

    private enum Connection {
        SOLID, WINDOW, GLAZED_WINDOW
    }
}
