package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.IShapeConnections;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class SmartConnectionOverlay {
    private static final Style CONNECTED = new Style(0xFF5CFF7A, GizmoStyle.stroke(0xFF5CFF7A, 2.0F));
    private static final Style HIGHER = new Style(0xFFFFCB45, GizmoStyle.stroke(0xFFFFCB45, 2.0F));
    private static final Style LOWER = new Style(0xFF4FD8FF, GizmoStyle.stroke(0xFF4FD8FF, 2.0F));
    private static final Style SUPPORT = new Style(0xFFE8E8E8, GizmoStyle.stroke(0xFFE8E8E8, 2.0F));

    private SmartConnectionOverlay() {
    }

    static void render(ArchitectureDebugOptions.OverlayContext context) {
        var hit = context.hit();
        if (hit == null) {
            return;
        }
        var level = context.minecraft().level;
        var pos = hit.getBlockPos();
        if (!(level.getBlockState(pos) instanceof BlockStateShape state)
                || !(state.getBlock() instanceof IShapeConnections connections)) {
            return;
        }
        var links = connections.connections(level, pos, state);
        if (links.isEmpty()) {
            return;
        }
        var origin = Vec3.atCenterOf(pos);
        for (var link : links) {
            var target = Vec3.atCenterOf(link.neighbor());
            var style = switch (link.kind()) {
                case CONNECTED -> CONNECTED;
                case HIGHER -> HIGHER;
                case LOWER -> LOWER;
                case SUPPORT -> SUPPORT;
            };
            Gizmos.line(origin, target, style.color(), 2.0F).setAlwaysOnTop();
            Gizmos.cuboid(new AABB(target, target).inflate(0.12), style.stroke()).setAlwaysOnTop();
        }
    }

    private record Style(int color, GizmoStyle stroke) {
    }
}
