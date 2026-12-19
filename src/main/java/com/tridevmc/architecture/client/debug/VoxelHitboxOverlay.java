package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class VoxelHitboxOverlay {
    private static final GizmoStyle TARGET_STYLE = GizmoStyle.stroke(0xFF4FD8FF, 1.5F);
    private static final GizmoStyle PLACEMENT_STYLE = GizmoStyle.stroke(0xFF62FF8A, 1.5F);

    private VoxelHitboxOverlay() {
    }

    static void render(ArchitectureDebugOptions.OverlayContext context) {
        var hit = context.hit();
        if (hit == null) {
            return;
        }
        var level = context.minecraft().level;
        var targetPos = hit.getBlockPos();
        if (level.getBlockState(targetPos) instanceof BlockStateShape shapeState) {
            draw(shapeState.getCollisionShape(level, targetPos, CollisionContext.empty()), targetPos, TARGET_STYLE);
        }
        var preview = context.placement();
        if (preview != null) {
            draw(preview.state().getCollisionShape(level, preview.pos(), CollisionContext.empty()),
                    preview.pos(), PLACEMENT_STYLE);
        }
    }

    private static void draw(VoxelShape shape, BlockPos pos, GizmoStyle style) {
        if (shape.isEmpty()) {
            return;
        }
        for (var box : shape.toAabbs()) {
            Gizmos.cuboid(box.move(pos), style).setAlwaysOnTop();
        }
    }
}
