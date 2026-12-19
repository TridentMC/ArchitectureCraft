package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class VoxelBreakdownOverlay {
    private static final GizmoStyle COLLISION_STYLE = GizmoStyle.stroke(0xFF4FD8FF, 1.5F);
    private static final GizmoStyle OUTLINE_STYLE = GizmoStyle.stroke(0xFFF2F2F2, 1.0F);
    private static final GizmoStyle RAW_STYLE = GizmoStyle.fill(0x3CB266FF);

    private VoxelBreakdownOverlay() {
    }

    static void render(ArchitectureDebugOptions.OverlayContext context) {
        var hit = context.hit();
        if (hit == null) {
            return;
        }
        var level = context.minecraft().level;
        var targetPos = hit.getBlockPos();
        if (level.getBlockState(targetPos) instanceof BlockStateShape state
                && state.getBlock() instanceof BlockShape<?> block) {
            draw(level, targetPos, block, state);
        }
        var preview = context.placement();
        if (preview != null) {
            draw(level, preview.pos(), preview.block(), preview.state());
        }
    }

    private static void draw(Level level, BlockPos pos, BlockShape<?> block, BlockStateShape state) {
        block.getDebugVoxelizer(state).ifPresent(voxelizer -> {
            for (var box : voxelizer.occupiedVoxelBoxes()) {
                var worldBox = state.getTransform().transformAABB(box).toMC().move(pos);
                Gizmos.cuboid(worldBox, RAW_STYLE).setAlwaysOnTop();
            }
        });
        drawShape(state.getShape(level, pos, CollisionContext.empty()), pos, OUTLINE_STYLE);
        drawShape(state.getCollisionShape(level, pos, CollisionContext.empty()), pos, COLLISION_STYLE);
    }

    private static void drawShape(VoxelShape shape, BlockPos pos, GizmoStyle style) {
        if (shape.isEmpty()) {
            return;
        }
        for (var box : shape.toAabbs()) {
            Gizmos.cuboid(box.move(pos), style).setAlwaysOnTop();
        }
    }
}
