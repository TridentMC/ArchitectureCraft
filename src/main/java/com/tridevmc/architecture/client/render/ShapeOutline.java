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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShapeOutline {
    private static final double SHARP_EDGE_DOT = Math.cos(Math.PI / 4);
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
        var candidates = new HashMap<Segment, List<IVector3>>();
        for (var part : parts) {
            for (var face : part.getFaces()) {
                for (var polygon : face.getPolygons()) {
                    var normal = polygon.getNormal();
                    var vertices = polygon.getVertices();
                    for (int i = 0; i < vertices.size(); i++) {
                        var a = Point.of(vertices.get(i).getPos());
                        var b = Point.of(vertices.get((i + 1) % vertices.size()).getPos());
                        if (!a.equals(b)) {
                            var segment = a.compareTo(b) < 0 ? new Segment(a, b) : new Segment(b, a);
                            candidates.computeIfAbsent(segment, ignored -> new ArrayList<>(2)).add(normal);
                        }
                    }
                }
            }
        }
        return candidates.entrySet().stream()
                .filter(entry -> hasBoundaryOrCrease(entry.getValue()))
                .map(entry -> new Edge(entry.getKey(), List.copyOf(entry.getValue()))).toList();
    }

    private static boolean hasBoundaryOrCrease(List<IVector3> normals) {
        return normals.size() == 1
                || normals.stream().skip(1).anyMatch(normal -> Math.abs(normal.dot(normals.getFirst())) < 1 - 1.0E-6);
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

    private record Segment(Point a, Point b) {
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
