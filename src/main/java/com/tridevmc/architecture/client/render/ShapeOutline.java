package com.tridevmc.architecture.client.render;

import com.tridevmc.architecture.common.block.BlockSawbench;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockWindow;
import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.IVector3;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.PolygonData;

import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class ShapeOutline {
    private static final double SHARP_EDGE_DOT = Math.cos(Math.PI / 4);
    private static final double MERGE_TOLERANCE = 1.0E-4;
    private static final double CREASE_TOLERANCE = 1.0E-6;
    private static final long POINT_TOLERANCE = Math.round(MERGE_TOLERANCE * Point.PRECISION);
    private static final long POINT_TOLERANCE_SQUARED = POINT_TOLERANCE * POINT_TOLERANCE;
    private static final long SPLIT_CELL_SIZE = 62_500;
    private static final Map<Layout, List<Edge>> OUTLINES = CacheBuilder.newBuilder()
            .maximumSize(128).<Layout, List<Edge>>build().asMap();

    private ShapeOutline() {
    }

    public static void extract(ExtractBlockOutlineRenderStateEvent event) {
        if (SharedConstants.DEBUG_SHAPES || !(event.getBlockState() instanceof BlockStateArchitecture state)) {
            return;
        }
        List<IPart<String, PolygonData>> parts;
        EnumShape geometry = null;
        if (state instanceof BlockStateShape shapeState && state.getBlock() instanceof BlockShape<?> block
                && block.getMeshForState(shapeState) != null) {
            geometry = block.getGeometryShape(shapeState);
            parts = block instanceof BlockWindow window
                    ? window.getMeshPartsForState(event.getLevel(), event.getBlockPos(), shapeState)
                    : List.copyOf(block.getMeshPartsForState(shapeState));
        } else if (state.getBlock() instanceof BlockSawbench) {
            parts = List.copyOf(BlockSawbench.MODEL.mesh().getParts().values());
        } else {
            return;
        }
        var layout = new Layout(state.getBlock(), geometry, parts.stream().map(IPart::getId).toList());
        var edges = OUTLINES.computeIfAbsent(layout, ignored -> collectEdges(parts));
        if (edges.isEmpty()) {
            return;
        }

        var renderer = Minecraft.getInstance().gameRenderer;
        var normalType = renderer.useImprovedTransparency()
                ? RenderTypes.linesTranslucentNoDepthWrite() : RenderTypes.linesTranslucent();
        var lineWidth = renderer.gameRenderState().windowRenderState.appropriateLineWidth;
        var transform = state.getTransform();
        event.addCustomRenderer((outline, collector, poses, level) -> {
            var camera = level.cameraRenderState.pos;
            var pos = outline.pos();
            var cameraOffset = camera.subtract(pos.getX(), pos.getY(), pos.getZ());
            var visible = visibleEdges(edges, transform, cameraOffset);
            poses.pushPose();
            poses.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (outline.highContrast()) {
                submit(collector, poses, RenderTypes.secondaryBlockOutline(), visible, 0xFF000000, 7);
                submit(collector, poses, RenderTypes.linesDepthBias(), visible, 0xFF57FFE1, lineWidth);
            } else {
                submit(collector, poses, normalType, visible, 0x66000000, lineWidth);
            }
            poses.popPose();
            return true;
        });
    }

    private static List<Edge> collectEdges(Collection<IPart<String, PolygonData>> parts) {
        var snapper = new PointSnapper();
        var normals = new ArrayList<IVector3>();
        var candidates = new HashMap<Segment, List<EdgeFace>>();
        for (var part : parts) {
            for (var face : part.getFaces()) {
                for (var polygon : face.getPolygons()) {
                    var normal = polygon.getNormal();
                    int polygonId = normals.size();
                    normals.add(normal);
                    var vertices = polygon.getVertices();
                    var points = new ArrayList<Point>(vertices.size());
                    for (var vertex : vertices) {
                        points.add(snapper.snap(vertex.getPos()));
                    }
                    for (int i = 0; i < points.size(); i++) {
                        var a = points.get(i);
                        var b = points.get((i + 1) % points.size());
                        if (a.equals(b)) {
                            continue;
                        }
                        var segment = ordered(a, b);
                        candidates.computeIfAbsent(segment, ignored -> new ArrayList<>(2))
                                .add(new EdgeFace(polygonId, normal));
                    }
                }
            }
        }
        var split = splitAtInteriorVertices(candidates);
        var hidden = hiddenPolygons(normals, split);
        var edges = new ArrayList<Edge>();
        for (var entry : split.entrySet()) {
            var kept = new ArrayList<IVector3>(entry.getValue().size());
            for (var face : entry.getValue()) {
                if (!hidden[face.polygon()]) {
                    kept.add(face.normal());
                }
            }
            if (!kept.isEmpty() && hasBoundaryOrCrease(kept)) {
                edges.add(new Edge(entry.getKey(), List.copyOf(kept)));
            }
        }
        return List.copyOf(edges);
    }

    private static boolean[] hiddenPolygons(List<IVector3> normals, Map<Segment, List<EdgeFace>> split) {
        int count = normals.size();
        var parent = new int[count];
        for (int i = 0; i < count; i++) {
            parent[i] = i;
        }
        for (var faces : split.values()) {
            for (int i = 0; i < faces.size(); i++) {
                var a = faces.get(i);
                for (int j = i + 1; j < faces.size(); j++) {
                    var b = faces.get(j);
                    if (a.polygon() != b.polygon() && opposite(a.normal(), b.normal())) {
                        union(parent, a.polygon(), b.polygon());
                    }
                }
            }
        }
        var perimeter = new double[count];
        for (var entry : split.entrySet()) {
            var faces = entry.getValue();
            var length = entry.getKey().length();
            for (int i = 0; i < faces.size(); i++) {
                var face = faces.get(i);
                boolean sharedWithCoplanar = false;
                for (int j = 0; j < faces.size(); j++) {
                    if (i != j && faces.get(j).polygon() != face.polygon()
                            && coplanar(face.normal(), faces.get(j).normal())) {
                        sharedWithCoplanar = true;
                        break;
                    }
                }
                if (!sharedWithCoplanar) {
                    perimeter[face.polygon()] += length;
                }
            }
        }
        var components = new HashMap<Integer, List<Integer>>();
        for (int i = 0; i < count; i++) {
            components.computeIfAbsent(find(parent, i), ignored -> new ArrayList<>()).add(i);
        }
        var hidden = new boolean[count];
        for (var members : components.values()) {
            if (members.size() < 2) {
                continue;
            }
            var reference = normals.get(members.getFirst());
            double positive = 0;
            double negative = 0;
            for (int id : members) {
                if (dot(normals.get(id), reference) >= 0) {
                    positive += perimeter[id];
                } else {
                    negative += perimeter[id];
                }
            }
            double total = positive + negative;
            if (total <= 0 || Math.abs(positive - negative) <= total * CREASE_TOLERANCE) {
                continue;
            }
            boolean keepPositive = positive > negative;
            for (int id : members) {
                if ((dot(normals.get(id), reference) >= 0) != keepPositive) {
                    hidden[id] = true;
                }
            }
        }
        return hidden;
    }

    private static Map<Segment, List<EdgeFace>> splitAtInteriorVertices(
            Map<Segment, List<EdgeFace>> candidates) {
        var vertices = new LinkedHashSet<Point>();
        for (var segment : candidates.keySet()) {
            vertices.add(segment.a());
            vertices.add(segment.b());
        }
        var grid = new HashMap<Cell, List<Point>>();
        for (var vertex : vertices) {
            grid.computeIfAbsent(cell(vertex, SPLIT_CELL_SIZE), ignored -> new ArrayList<>()).add(vertex);
        }
        var split = new HashMap<Segment, List<EdgeFace>>();
        for (var entry : candidates.entrySet()) {
            var segment = entry.getKey();
            var interior = interiorPoints(segment, grid);
            var previous = segment.a();
            for (var point : interior) {
                addSplit(split, previous, point, entry.getValue());
                previous = point;
            }
            addSplit(split, previous, segment.b(), entry.getValue());
        }
        return split;
    }

    private static List<Point> interiorPoints(Segment segment, Map<Cell, List<Point>> grid) {
        var a = segment.a();
        var b = segment.b();
        double ax = a.x();
        double ay = a.y();
        double az = a.z();
        double dx = b.x() - ax;
        double dy = b.y() - ay;
        double dz = b.z() - az;
        double lengthSq = dx * dx + dy * dy + dz * dz;
        if (lengthSq == 0) {
            return List.of();
        }
        long minCellX = Math.floorDiv(Math.min(a.x(), b.x()) - POINT_TOLERANCE, SPLIT_CELL_SIZE);
        long maxCellX = Math.floorDiv(Math.max(a.x(), b.x()) + POINT_TOLERANCE, SPLIT_CELL_SIZE);
        long minCellY = Math.floorDiv(Math.min(a.y(), b.y()) - POINT_TOLERANCE, SPLIT_CELL_SIZE);
        long maxCellY = Math.floorDiv(Math.max(a.y(), b.y()) + POINT_TOLERANCE, SPLIT_CELL_SIZE);
        long minCellZ = Math.floorDiv(Math.min(a.z(), b.z()) - POINT_TOLERANCE, SPLIT_CELL_SIZE);
        long maxCellZ = Math.floorDiv(Math.max(a.z(), b.z()) + POINT_TOLERANCE, SPLIT_CELL_SIZE);
        var interior = new ArrayList<Point>();
        for (long cx = minCellX; cx <= maxCellX; cx++) {
            for (long cy = minCellY; cy <= maxCellY; cy++) {
                for (long cz = minCellZ; cz <= maxCellZ; cz++) {
                    var points = grid.get(new Cell(cx, cy, cz));
                    if (points == null) {
                        continue;
                    }
                    for (var point : points) {
                        if (point.equals(a) || point.equals(b)) {
                            continue;
                        }
                        double px = point.x() - ax;
                        double py = point.y() - ay;
                        double pz = point.z() - az;
                        double along = px * dx + py * dy + pz * dz;
                        if (along <= 0 || along >= lengthSq) {
                            continue;
                        }
                        double crossX = py * dz - pz * dy;
                        double crossY = pz * dx - px * dz;
                        double crossZ = px * dy - py * dx;
                        double crossSq = crossX * crossX + crossY * crossY + crossZ * crossZ;
                        if (crossSq <= (double) POINT_TOLERANCE_SQUARED * lengthSq) {
                            interior.add(point);
                        }
                    }
                }
            }
        }
        if (interior.size() > 1) {
            interior.sort(Comparator.comparingDouble(point ->
                    (point.x() - ax) * dx + (point.y() - ay) * dy + (point.z() - az) * dz));
        }
        return interior;
    }

    private static void addSplit(Map<Segment, List<EdgeFace>> split, Point a, Point b,
                                 List<EdgeFace> faces) {
        if (a.equals(b)) {
            return;
        }
        split.computeIfAbsent(ordered(a, b), ignored -> new ArrayList<>(faces.size())).addAll(faces);
    }

    private static Segment ordered(Point a, Point b) {
        return a.compareTo(b) < 0 ? new Segment(a, b) : new Segment(b, a);
    }

    private static Cell cell(Point point, long size) {
        return new Cell(Math.floorDiv(point.x(), size), Math.floorDiv(point.y(), size),
                Math.floorDiv(point.z(), size));
    }

    private static int find(int[] parent, int index) {
        while (parent[index] != index) {
            parent[index] = parent[parent[index]];
            index = parent[index];
        }
        return index;
    }

    private static void union(int[] parent, int a, int b) {
        int rootA = find(parent, a);
        int rootB = find(parent, b);
        if (rootA != rootB) {
            parent[rootB] = rootA;
        }
    }

    private static boolean opposite(IVector3 a, IVector3 b) {
        return dot(a, b) < -1.0 + CREASE_TOLERANCE;
    }

    private static boolean coplanar(IVector3 a, IVector3 b) {
        return Math.abs(dot(a, b)) > 1.0 - CREASE_TOLERANCE;
    }

    private static double dot(IVector3 a, IVector3 b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    private static boolean hasBoundaryOrCrease(List<IVector3> normals) {
        return normals.size() == 1
                || normals.stream().skip(1).anyMatch(normal -> Math.abs(dot(normal, normals.getFirst())) < 1 - CREASE_TOLERANCE);
    }

    private static List<Line> visibleEdges(List<Edge> edges, ITrans3 transform, Vec3 camera) {
        var visible = new ArrayList<Line>();
        for (var edge : edges) {
            var a = transform.transformPosImmutable(edge.segment().a().vector());
            var towardCamera = camera.subtract(a.x(), a.y(), a.z());
            if (isVisible(edge.normals(), transform, towardCamera)) {
                visible.add(new Line(a, transform.transformPosImmutable(edge.segment().b().vector())));
            }
        }
        return visible;
    }

    private static boolean isVisible(List<IVector3> normals, ITrans3 transform, Vec3 towardCamera) {
        IVector3 firstFront = null;
        boolean back = false;
        for (var normal : normals) {
            var worldNormal = transform.transformNormalImmutable(normal);
            if (worldNormal.dot(towardCamera.x, towardCamera.y, towardCamera.z) > 1.0E-6) {
                if (back || firstFront != null && firstFront.dot(worldNormal) < SHARP_EDGE_DOT) {
                    return true;
                }
                if (firstFront == null) {
                    firstFront = worldNormal;
                }
            } else {
                if (firstFront != null) {
                    return true;
                }
                back = true;
            }
        }
        return normals.size() == 1 && firstFront != null;
    }

    private static void submit(SubmitNodeCollector collector, PoseStack poses, RenderType type,
                               List<Line> edges, int colour, float width) {
        collector.submitCustomGeometry(poses, type, (pose, vertices) -> {
            for (var edge : edges) {
                var a = edge.a();
                var b = edge.b();
                var tangent = new Vec3(b.x() - a.x(), b.y() - a.y(), b.z() - a.z()).normalize();
                writeVertex(vertices, pose, a, tangent, colour, width);
                writeVertex(vertices, pose, b, tangent, colour, width);
            }
        });
    }

    private static void writeVertex(VertexConsumer vertices, PoseStack.Pose pose, IVector3 point,
                                    Vec3 tangent, int colour, float width) {
        vertices.addVertex(pose, (float) point.x(), (float) point.y(), (float) point.z())
                .setColor(colour).setNormal(pose, (float) tangent.x, (float) tangent.y, (float) tangent.z)
                .setLineWidth(width);
    }

    private record Layout(Block block, @Nullable EnumShape geometry, List<String> parts) {
    }

    private record Edge(Segment segment, List<IVector3> normals) {
    }

    private record Line(IVector3 a, IVector3 b) {
    }

    private record EdgeFace(int polygon, IVector3 normal) {
    }

    private record Segment(Point a, Point b) {
        double length() {
            double dx = (b.x() - a.x()) / Point.PRECISION;
            double dy = (b.y() - a.y()) / Point.PRECISION;
            double dz = (b.z() - a.z()) / Point.PRECISION;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private static final class PointSnapper {
        private final Map<Point, Point> snapped = new HashMap<>();
        private final Map<Cell, List<Point>> cells = new HashMap<>();

        Point snap(IVector3 vector) {
            var point = Point.of(vector);
            var existing = this.snapped.get(point);
            if (existing != null) {
                return existing;
            }
            long cx = Math.floorDiv(point.x(), POINT_TOLERANCE);
            long cy = Math.floorDiv(point.y(), POINT_TOLERANCE);
            long cz = Math.floorDiv(point.z(), POINT_TOLERANCE);
            Point match = null;
            search:
            for (long dx = -1; dx <= 1; dx++) {
                for (long dy = -1; dy <= 1; dy++) {
                    for (long dz = -1; dz <= 1; dz++) {
                        for (var candidate : this.cells.getOrDefault(new Cell(cx + dx, cy + dy, cz + dz), List.of())) {
                            if (withinTolerance(point, candidate)) {
                                match = candidate;
                                break search;
                            }
                        }
                    }
                }
            }
            if (match == null) {
                match = point;
                this.cells.computeIfAbsent(new Cell(cx, cy, cz), ignored -> new ArrayList<>()).add(point);
            }
            this.snapped.put(point, match);
            return match;
        }

        private static boolean withinTolerance(Point a, Point b) {
            long dx = a.x() - b.x();
            long dy = a.y() - b.y();
            long dz = a.z() - b.z();
            return dx * dx + dy * dy + dz * dz <= POINT_TOLERANCE_SQUARED;
        }
    }

    private record Cell(long x, long y, long z) {
    }

    private record Point(long x, long y, long z) implements Comparable<Point> {
        private static final double PRECISION = 1_000_000;

        static Point of(IVector3 vector) {
            return new Point(Math.round(vector.x() * PRECISION), Math.round(vector.y() * PRECISION),
                    Math.round(vector.z() * PRECISION));
        }

        IVector3 vector() {
            return IVector3.ofImmutable(x / PRECISION, y / PRECISION, z / PRECISION);
        }

        @Override
        public int compareTo(Point other) {
            int comparison = Long.compare(x, other.x);
            if (comparison == 0) {
                comparison = Long.compare(y, other.y);
            }
            return comparison == 0 ? Long.compare(z, other.z) : comparison;
        }
    }

}
