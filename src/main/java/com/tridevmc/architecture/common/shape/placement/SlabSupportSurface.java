package com.tridevmc.architecture.common.shape.placement;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class SlabSupportSurface {
    private static final double EPSILON = Shapes.EPSILON;
    private static final List<Half> HALVES = List.of(
            new Half(Shapes.box(0, 0, 0, 0.5, 1, 1), true, AxisDirection.NEGATIVE),
            new Half(Shapes.box(0.5, 0, 0, 1, 1, 1), true, AxisDirection.POSITIVE),
            new Half(Shapes.box(0, 0, 0, 1, 0.5, 1), false, AxisDirection.NEGATIVE),
            new Half(Shapes.box(0, 0.5, 0, 1, 1, 1), false, AxisDirection.POSITIVE));
    private static final ThreadLocal<Sample> LAST_SAMPLE = new ThreadLocal<>();

    private SlabSupportSurface() {
    }

    public static @Nullable SlabFaceBias find(BlockGetter level, BlockHitResult hit, Entity placer) {
        if (hit.isInside()) {
            return null;
        }
        var pos = hit.getBlockPos();
        var outline = level.getBlockState(pos).getShape(level, pos, CollisionContext.of(placer));
        if (outline == Shapes.block() || outline.isEmpty()) {
            return null;
        }
        var normal = hit.getDirection();
        var local = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        var plane = normal.getAxis().choose(local.x, local.y, local.z);
        var previous = LAST_SAMPLE.get();
        if (previous != null && previous.outline() == outline && previous.normal() == normal
                && Math.abs(previous.plane() - plane) < EPSILON) {
            return previous.bias();
        }
        var occupied = occupiedHalf(outline, normal, plane);
        var bias = occupied == null ? null : SlabFaceBias.forFacing(normal, occupied);
        LAST_SAMPLE.set(new Sample(outline, normal, plane, bias));
        return bias;
    }

    static @Nullable Direction occupiedHalf(VoxelShape outline, Direction normal, double plane) {
        var axis = normal.getAxis();
        var u = axis == Axis.X ? Axis.Z : Axis.X;
        var v = axis == Axis.Y ? Axis.Z : Axis.Y;
        var outward = normal.getAxisDirection() == AxisDirection.POSITIVE;
        var planeAlongNormal = outward ? plane : -plane;
        var inwardSlice = Shapes.empty();
        var outwardSlice = Shapes.empty();
        for (var box : outline.toAabbs()) {
            var far = outward ? box.min(axis) : -box.max(axis);
            var near = outward ? box.max(axis) : -box.min(axis);
            var coversInward = far < planeAlongNormal - EPSILON && near >= planeAlongNormal - EPSILON;
            var coversOutward = far <= planeAlongNormal + EPSILON && near > planeAlongNormal + EPSILON;
            if (coversInward || coversOutward) {
                var projection = Shapes.box(box.min(u), box.min(v), 0, box.max(u), box.max(v), 1);
                if (coversInward) {
                    inwardSlice = Shapes.joinUnoptimized(inwardSlice, projection, BooleanOp.OR);
                }
                if (coversOutward) {
                    outwardSlice = Shapes.joinUnoptimized(outwardSlice, projection, BooleanOp.OR);
                }
            }
        }
        // A solid on both sides of the plane hides that part of the surface.
        var exposed = Shapes.joinUnoptimized(inwardSlice, outwardSlice, BooleanOp.ONLY_FIRST);
        for (var half : HALVES) {
            if (Shapes.equal(exposed, half.shape())) {
                return Direction.fromAxisAndDirection(half.alongU() ? u : v, half.sign());
            }
        }
        return null;
    }

    private record Half(VoxelShape shape, boolean alongU, AxisDirection sign) {
    }

    private record Sample(VoxelShape outline, Direction normal, double plane, @Nullable SlabFaceBias bias) {
    }
}
