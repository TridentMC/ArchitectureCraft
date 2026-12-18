package com.tridevmc.architecture.common.shape.placement;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class SlabFaceBias {
    private static final double INNER_EDGE = 0.5 - EnumBlockFaceSection.CENTER_HALF_WIDTH;
    private static final double FLUSH_TOP = 11.0 / 32.0;
    private static final double BOW = 0.34;
    private static final int CURVE_SEGMENTS = 12;
    private static final List<Point> CURVE = makeCurve();
    private static final List<Point> CONTINUATION = makeContinuation();
    private static final List<Point> TOP = makeTop();
    private static final List<Point> BOTTOM = TOP.stream().map(Point::mirrorVertically).toList();
    private static final List<Point> FLUSH = List.of(new Point(INNER_EDGE, FLUSH_TOP),
            new Point(0.5, FLUSH_TOP), new Point(0.5, 1 - FLUSH_TOP), new Point(INNER_EDGE, 1 - FLUSH_TOP));

    private final Direction normal;
    private final Direction continuation;
    private final Direction bottom;

    private SlabFaceBias(Direction normal, Direction continuation) {
        this.normal = normal;
        this.continuation = continuation;
        this.bottom = Direction.getApproximateNearest(normal.getUnitVec3().cross(continuation.getUnitVec3()));
    }

    static @Nullable SlabFaceBias forFacing(Direction normal, Direction occupiedHalf) {
        return normal.getAxis() == occupiedHalf.getAxis() ? null : new SlabFaceBias(normal, occupiedHalf);
    }

    public Direction facing(BlockHitResult hit) {
        var centered = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        double u = 0.5 - centered.dot(continuation.getUnitVec3());
        double v = 0.5 + centered.dot(bottom.getUnitVec3());
        if (u < INNER_EDGE) {
            double edge = curveHeight(u / INNER_EDGE);
            if (v >= edge && v <= 1 - edge) {
                return continuation;
            }
        } else if (u <= 1 - INNER_EDGE && v >= FLUSH_TOP && v <= 1 - FLUSH_TOP) {
            return normal.getOpposite();
        } else if (u > 1 - INNER_EDGE && v >= 1 - u && v <= u) {
            return continuation.getOpposite();
        }
        return v < 0.5 ? bottom.getOpposite() : bottom;
    }

    public List<Region> regions(double depth) {
        return List.of(region(continuation, CONTINUATION, depth), region(normal.getOpposite(), FLUSH, depth),
                region(bottom.getOpposite(), TOP, depth), region(bottom, BOTTOM, depth));
    }

    private Region region(Direction facing, List<Point> outline, double depth) {
        var offset = normal.getUnitVec3().scale(depth);
        var across = continuation.getUnitVec3();
        var down = bottom.getUnitVec3();
        var vertices = outline.stream().map(point -> offset.add(across.scale(0.5 - point.u()))
                .add(down.scale(point.v() - 0.5))).toList();
        return new Region(facing, vertices);
    }

    private static double curveHeight(double t) {
        return INNER_EDGE * t - BOW * t * (1 - t);
    }

    private static List<Point> makeCurve() {
        var curve = new ArrayList<Point>(CURVE_SEGMENTS + 1);
        for (int i = 0; i <= CURVE_SEGMENTS; i++) {
            double t = (double) i / CURVE_SEGMENTS;
            curve.add(new Point(INNER_EDGE * t, curveHeight(t)));
        }
        return List.copyOf(curve);
    }

    private static List<Point> makeContinuation() {
        var outline = new ArrayList<>(CURVE);
        for (var point : CURVE.reversed()) {
            outline.add(point.mirrorVertically());
        }
        return List.copyOf(outline);
    }

    private static List<Point> makeTop() {
        // The first vertex can see both sides of the flush step, so a triangle fan fills this outline.
        var outline = new ArrayList<>(List.of(new Point(INNER_EDGE, 0), new Point(0.5, 0),
                new Point(0.5, FLUSH_TOP), new Point(INNER_EDGE, FLUSH_TOP)));
        outline.addAll(CURVE.reversed());
        return List.copyOf(outline);
    }

    public record Region(Direction facing, List<Vec3> vertices) {
    }

    private record Point(double u, double v) {
        Point mirrorVertically() {
            return new Point(u, 1 - v);
        }
    }
}
