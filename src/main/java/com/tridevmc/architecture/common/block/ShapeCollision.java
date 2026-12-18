package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.shape.ShapeMeshes;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.physics.AABB;

import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class ShapeCollision {
    private ShapeCollision() {
    }

    static VoxelShape fromBoxes(Iterable<AABB> boxes, ITrans3 transform) {
        var collision = Shapes.empty();
        for (var box : boxes) {
            collision = Shapes.or(collision, Shapes.create(transform.transformAABB(box).toMC()));
        }
        return collision;
    }

    static VoxelShape snapToGrid(VoxelShape source) {
        var collision = Shapes.empty();
        for (var box : source.toAabbs()) {
            var snapped = Shapes.box(floor(box.minX), floor(box.minY), floor(box.minZ),
                    ceil(box.maxX), ceil(box.maxY), ceil(box.maxZ));
            collision = Shapes.or(collision, snapped);
        }
        return collision;
    }

    private static double floor(double value) {
        var resolution = ShapeMeshes.COLLISION_RESOLUTION;
        return Math.floor((value + Shapes.EPSILON) * resolution) / resolution;
    }

    private static double ceil(double value) {
        var resolution = ShapeMeshes.COLLISION_RESOLUTION;
        return Math.ceil((value - Shapes.EPSILON) * resolution) / resolution;
    }
}
