package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.BlockSawbench;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.core.math.IVector3;
import com.tridevmc.architecture.core.math.integer.IVector3i;
import com.tridevmc.architecture.core.math.integer.IVector3iMutable;
import com.tridevmc.architecture.core.model.mesh.IPolygonData;
import com.tridevmc.architecture.core.model.mesh.Quad;
import com.tridevmc.architecture.core.model.mesh.Tri;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.physics.Ray;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.LinkedHashMap;
import java.util.SequencedMap;

public class ArchitectureDebugEventListeners {

    private record DebugRenderData(BlockPos pos, IVoxelizer voxelizer, IVector3iMutable offset) {
        void onActivate(Player player, BlockHitResult hit) {
            var face = hit.getDirection().getOpposite();
            offset.add(face.getStepX(), face.getStepY(), face.getStepZ());
            player.sendOverlayMessage(Component.literal("Voxelizer offset set to " + offset));
        }
    }

    private static final int MAX_DEBUG_RENDER_DATA = 6;
    private static final SequencedMap<BlockPos, DebugRenderData> DEBUG_RENDER_DATA = new LinkedHashMap<>();
    private static boolean placementOverlayVisible = true;

    @SubscribeEvent
    public static void onExtractLevelRenderState(ExtractLevelRenderStateEvent event) {
        try (var collector = event.getLevelExtractor().collectPerFrameMainThreadGizmos()) {
            if (placementOverlayVisible) {
                PlacementFaceOverlay.render(Minecraft.getInstance());
            }
            for (var data : DEBUG_RENDER_DATA.values()) {
                if (data != null) {
                    renderDebugData(data);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getKey() == InputConstants.KEY_F8 && event.getAction() == InputConstants.PRESS
                && Minecraft.getInstance().gui.screen() == null) {
            placementOverlayVisible = !placementOverlayVisible;
        }
    }

    private static void renderDebugData(DebugRenderData data) {
        var voxelizer = data.voxelizer();
        var pos = data.pos();
        var voxOffset = data.offset();

        var box = voxelizer.getBoxForOffset(voxOffset.x(), voxOffset.y(), voxOffset.z());
        var point = box.center();

        var meshBounds = voxelizer.getMesh().getBounds();
        var fromPoint = IVector3.ofImmutable(meshBounds.minX() - 1, point.y(), point.z());
        var rayDirection = IVector3.ofImmutable(1, 0, 0);
        var ray = new Ray(fromPoint, rayDirection);
        var hits = ray.intersectUnfiltered(voxelizer.getMesh()).toList();
        var matchingPolys = voxelizer.getMesh().getAABBTree().searchStream(new com.tridevmc.architecture.core.physics.AABB(fromPoint, fromPoint.add(rayDirection.mul(1000D)))).toList();

        renderBox(voxelizer, pos, box);
        hits.forEach(hit -> {
            renderRayHit(pos, point, hit);
        });
        // Render each potential hit box in the mesh as purple.
        matchingPolys.forEach(b -> {
            if (b instanceof Quad<? extends IPolygonData<?>> quad) {
                var v0 = quad.getVertex(0).getPos();
                var v1 = quad.getVertex(1).getPos();
                var v2 = quad.getVertex(2).getPos();
                var v3 = quad.getVertex(3).getPos();
                renderLine(pos, v0, v1, 1F, 0, 1F, 1F);
                renderLine(pos, v1, v2, 1F, 0, 1F, 1F);
                renderLine(pos, v2, v3, 1F, 0, 1F, 1F);
                renderLine(pos, v3, v0, 1F, 0, 1F, 1F);
            } else if (b instanceof Tri<? extends IPolygonData<?>> tri) {
                var v0 = tri.getVertex(0).getPos();
                var v1 = tri.getVertex(1).getPos();
                var v2 = tri.getVertex(2).getPos();
                renderLine(pos, v0, v1, 1F, 0, 1F, 1F);
                renderLine(pos, v1, v2, 1F, 0, 1F, 1F);
                renderLine(pos, v2, v0, 1F, 0, 1F, 1F);
            }
        });
        if (voxelizer.isBoxValidVoxel(box)) {
            Gizmos.cuboid(box.deflate(1 / 32D).toMC().move(pos), GizmoStyle.stroke(0xFF0000FF, 1F)).setAlwaysOnTop();
        } else {
            Gizmos.cuboid(box.deflate(1 / 32D).toMC().move(pos), GizmoStyle.stroke(ARGB.colorFromFloat(1, 1F, 0.5F, 0), 1F)).setAlwaysOnTop();
        }
    }

    private static void renderBox(IVoxelizer voxelizer, BlockPos pos, com.tridevmc.architecture.core.physics.AABB box) {
        if (voxelizer.doesBoxIntersect(box)) {
            Gizmos.cuboid(box.toMC().move(pos), GizmoStyle.stroke(ARGB.colorFromFloat(.8F, 0, 1F, 0), 1F)).setAlwaysOnTop();
        } else {
            Gizmos.cuboid(box.toMC().move(pos), GizmoStyle.stroke(ARGB.colorFromFloat(.8F, 1F, 0, 0), 1F)).setAlwaysOnTop();
        }
    }

    private static void renderRayHit(BlockPos pos, IVector3 point, Ray.Hit hit) {
        if (hit.isValidHit()) {
            renderLine(pos, hit.ray().origin(), hit.point(), 0, 1F, 0, .8F);
            Gizmos.cuboid(new AABB(hit.point().x(), hit.point().y(), hit.point().z(), hit.point().x(), hit.point().y(), hit.point().z()).inflate(1D / 256D).move(pos),
                    GizmoStyle.stroke(ARGB.colorFromFloat(.8F,
                            hit.point().x() < point.x() ? 1F : 0F,
                            1F,
                            0F), 1F)).setAlwaysOnTop();
        } else {
            renderLine(pos, hit.ray().origin(), hit.ray().origin().add(hit.ray().direction()), 1F, 0, 0, .8F);
        }
    }

    private static void renderLine(BlockPos pos, IVector3 from, IVector3 to, float r, float g, float b, float a) {
        var offset = Vec3.atLowerCornerOf(pos);
        Gizmos.line(new Vec3(from.x(), from.y(), from.z()).add(offset),
                new Vec3(to.x(), to.y(), to.z()).add(offset), ARGB.colorFromFloat(a, r, g, b), 1F).setAlwaysOnTop();
    }

    @SubscribeEvent
    public static void onVoxelizedBlockClicked(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (!event.getLevel().isClientSide() || !player.isCrouching() || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return;
        }
        var pos = event.getPos();
        var block = event.getLevel().getBlockState(pos).getBlock();
        IVoxelizer voxelizer;
        if (block instanceof BlockShape<?> shape) {
            voxelizer = shape.getShape().getVoxelizer();
        } else if (block instanceof BlockSawbench) {
            voxelizer = BlockSawbench.MODEL.voxelizer();
        } else {
            return;
        }

        var data = DEBUG_RENDER_DATA.get(pos);
        if (data != null && data.voxelizer() == voxelizer) {
            data.onActivate(player, event.getHitVec());
        } else {
            DEBUG_RENDER_DATA.putLast(pos, new DebugRenderData(pos, voxelizer, IVector3i.ofMutable(0, 0, 0)));
            if (DEBUG_RENDER_DATA.size() > MAX_DEBUG_RENDER_DATA) {
                DEBUG_RENDER_DATA.pollFirstEntry();
            }
            player.sendOverlayMessage(Component.literal("Added voxelizer debug data for " + pos));
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
