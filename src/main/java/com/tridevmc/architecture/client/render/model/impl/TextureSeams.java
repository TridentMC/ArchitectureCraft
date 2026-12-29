package com.tridevmc.architecture.client.render.model.impl;

import com.tridevmc.architecture.client.render.model.baked.TextureProjection;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockWindow;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.IVector3;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

record TextureSeams(ImmutableListMultimap<Direction, Edge> edges, Set<TextureSurface> curves) {
    // Round off rotation errors below the mesh grid.
    private static final int SCALE = 100_000;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Map<Profile, TextureSeams> CACHE = Maps.newConcurrentMap();
    private static final TextureSeams CUBE = fromBoxes(Shapes.block());

    private record Profile(BlockStateShape state, List<String> parts) {}

    // A cap and its inset column can face the same direction on different planes.
    record Plane(Direction face, Vec3i normal, int depth) implements TextureSurface {
        static Plane of(IPolygon<?> polygon) {
            var normal = polygon.getFace().getNormal();
            var depth = snap(normal.dot(polygon.getVertex(0).getPos()));
            return new Plane(polygon.getPolygonData().face().toDirection(), grid(normal), depth);
        }

        @Override
        public Map<BlockPos, BlockState> project(BlockPos origin, BlockState material, Map<BlockPos, BlockState> contacts) {
            return contacts;
        }

        private Plane across(Direction side) {
            int shift = this.normal.get(side.getAxis()) * side.getAxisDirection().getStep();
            return shift == 0 ? this : new Plane(face, normal, depth - shift);
        }
    }

    private record Edge(Plane plane, int start, int end, TextureSurface surface, boolean secondary) {
        boolean overlaps(Edge other) {
            return this.start < other.end && other.start < this.end;
        }
    }

    private static TextureSeams at(BlockGetter level, BlockPos pos, BlockState state) {
        if (state instanceof BlockStateShape shape) {
            var block = (BlockShape<?>) shape.getBlock();
            if (block instanceof BlockWindow window) {
                var parts = window.getMeshPartsForState(level, pos, shape);
                var key = new Profile(shape, parts.stream().map(IPart::getId).toList());
                return CACHE.computeIfAbsent(key, k -> fromParts(parts, shape.getTransform()));
            }
            return CACHE.computeIfAbsent(new Profile(shape, List.of()),
                    k -> fromParts(block.getMeshPartsForState(shape), shape.getTransform()));
        }
        var boxes = state.getShape(level, pos);
        return boxes == Shapes.block() ? CUBE : fromBoxes(boxes);
    }

    private static TextureSeams fromParts(Collection<IPart<String, PolygonData>> parts, ITrans3 transform) {
        var edges = ImmutableListMultimap.<Direction, Edge>builder();
        var curves = ImmutableSet.<TextureSurface>builder();
        for (var part : parts) {
            for (var face : part.getFaces()) {
                for (var polygon : TextureProjection.WRAPPED.polygons(face, transform)) {
                    var surface = TextureSurface.of(polygon);
                    if (surface instanceof Plane plane) {
                        addEdges(edges, polygon, plane, plane);
                    } else {
                        curves.add(surface);
                        if (surface instanceof TextureSurface.Band) {
                            addEdges(edges, polygon, Plane.of(polygon), surface);
                        }
                    }
                }
            }
        }
        return new TextureSeams(edges.build(), curves.build());
    }

    private static void addEdges(ImmutableListMultimap.Builder<Direction, Edge> edges, IPolygon<?> polygon,
                                 Plane plane, TextureSurface surface) {
        var vertices = polygon.getVertices();
        var a = grid(vertices.getLast().getPos());
        for (var vertex : vertices) {
            var b = grid(vertex.getPos());
            for (var side : DIRECTIONS) {
                var axis = side.getAxis();
                if (a.get(axis) == border(side) && b.get(axis) == border(side)) {
                    addEdge(edges, plane, side, a, b, surface, polygon.getPolygonData().textureIndex() != 0);
                }
            }
            a = b;
        }
    }

    private static TextureSeams fromBoxes(VoxelShape boxes) {
        var edges = ImmutableListMultimap.<Direction, Edge>builder();
        boxes.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            var min = new Vec3i(snap(x0), snap(y0), snap(z0));
            var max = new Vec3i(snap(x1), snap(y1), snap(z1));
            for (var face : DIRECTIONS) {
                int sign = face.getAxisDirection().getStep();
                int depth = sign * (sign > 0 ? max : min).get(face.getAxis());
                var plane = new Plane(face, face.getUnitVec3i().multiply(SCALE), depth);
                for (var side : DIRECTIONS) {
                    var bound = side.getAxisDirection().getStep() > 0 ? max : min;
                    if (bound.get(side.getAxis()) == border(side)) {
                        addEdge(edges, plane, side, min, max, plane, false);
                    }
                }
            }
        });
        return new TextureSeams(edges.build(), Set.of());
    }

    private static void addEdge(ImmutableListMultimap.Builder<Direction, Edge> edges, Plane plane, Direction side,
                                Vec3i a, Vec3i b, TextureSurface surface, boolean secondary) {
        if (side.getAxis() == plane.face.getAxis()) return;
        // Coplanar edges on this boundary share a line. A point of contact has zero length.
        var along = side.getClockWise(plane.face.getAxis()).getAxis();
        int start = Math.max(0, Math.min(a.get(along), b.get(along)));
        int end = Math.min(SCALE, Math.max(a.get(along), b.get(along)));
        if (start < end) {
            edges.put(side, new Edge(plane, start, end, surface, secondary));
        }
    }

    private static int border(Direction side) {
        return side.getAxisDirection().getStep() > 0 ? SCALE : 0;
    }

    private static Vec3i grid(IVector3 point) {
        return new Vec3i(snap(point.x()), snap(point.y()), snap(point.z()));
    }

    private static int snap(double value) {
        return (int) Math.round(value * SCALE);
    }

    static Map<TextureSurface, Map<BlockPos, BlockState>> connections(BlockGetter level, BlockPos origin,
                                                                      BlockStateShape shape) {
        var source = at(level, origin, shape);
        var neighbors = new EnumMap<Direction, TextureSeams>(Direction.class);
        var contacts = HashBasedTable.<Plane, Direction, Edge>create();
        var result = Maps.<TextureSurface, Map<BlockPos, BlockState>>newHashMap();
        for (var curve : source.curves) result.put(curve, Maps.newHashMap());
        for (var side : source.edges.keySet()) {
            var pos = origin.relative(side);
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            var neighbor = at(level, pos, state);
            neighbors.put(side, neighbor);
            for (var edge : source.edges.get(side)) {
                var plane = edge.plane.across(side);
                for (var other : neighbor.edges.get(side.getOpposite())) {
                    if (edge.overlaps(other) && other.plane.equals(plane)) {
                        contacts.put(edge.plane, side, edge);
                        result.computeIfAbsent(edge.surface, _ -> Maps.newHashMap())
                                .put(pos, ShapeMaterialView.materialAt(level, pos, state, other.secondary));
                        break;
                    }
                }
            }
        }
        for (var plane : contacts.rowKeySet()) {
            var sides = contacts.row(plane);
            for (var a : sides.keySet()) {
                for (var b : sides.keySet()) {
                    if (a.ordinal() >= b.ordinal() || a.getAxis() == b.getAxis()) continue;
                    // All four faces must meet at the corner.
                    var backA = a.getOpposite();
                    var backB = b.getOpposite();
                    if (!source.corner(plane, a, b) || !neighbors.get(a).corner(plane.across(a), backA, b)
                            || !neighbors.get(b).corner(plane.across(b), a, backB)) continue;
                    var pos = origin.relative(a).relative(b);
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    var diagonal = at(level, pos, state);
                    var far = plane.across(a).across(b);
                    var edge = diagonal.reaches(far, backA, backB);
                    if (edge != null && diagonal.reaches(far, backB, backA) != null) {
                        result.get(sides.get(a).surface).put(pos, ShapeMaterialView.materialAt(level, pos, state, edge.secondary));
                    }
                }
            }
        }
        return result;
    }

    private boolean corner(Plane plane, Direction a, Direction b) {
        return reaches(plane, a, b) != null && reaches(plane, b, a) != null;
    }

    private @Nullable Edge reaches(Plane plane, Direction side, Direction end) {
        int target = border(end);
        for (var edge : this.edges.get(side)) {
            if (edge.plane.equals(plane) && (edge.start == target || edge.end == target)) return edge;
        }
        return null;
    }
}
