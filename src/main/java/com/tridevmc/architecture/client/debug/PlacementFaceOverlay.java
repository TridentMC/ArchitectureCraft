package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.placement.CorniceFacePlacement;
import com.tridevmc.architecture.common.shape.placement.EnumBlockFaceSection;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnFace;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSlab;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSmart;
import com.tridevmc.architecture.common.shape.placement.SlabSupportSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

final class PlacementFaceOverlay {
    private static final int BORDER = 0xB0C8D7E8;
    private static final int ACTIVE_BORDER = 0xFFFFCB45;
    private static final GizmoStyle ACTIVE_FILL = GizmoStyle.fill(0x65FFCB45);
    private static final double FACE_OFFSET = 1.0 / 512.0;

    private PlacementFaceOverlay() {
    }

    static void render(Minecraft minecraft) {
        if (FMLEnvironment.isProduction() || minecraft.player == null || minecraft.gui.screen() != null
                || !(minecraft.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        var player = minecraft.player;
        var shape = ItemShape.getShapeFromStack(player.getMainHandItem());
        if (shape == null) {
            shape = ItemShape.getShapeFromStack(player.getOffhandItem());
        }
        if (shape == null) {
            return;
        }

        var origin = Vec3.atCenterOf(hit.getBlockPos());
        var normal = hit.getDirection();
        var face = new Face(origin, normal, hit.getLocation().subtract(origin).dot(normal.getUnitVec3()));
        var slab = shape == EnumShape.SLAB;
        var cornice = shape == EnumShape.CORNICE_SMART;
        if (cornice && !player.isSecondaryUseActive() && minecraft.level != null
                && CorniceFacePlacement.extension(minecraft.level.getBlockState(hit.getBlockPos()), normal) != null) {
            return;
        }
        var secondaryUse = player.isSecondaryUseActive();
        var placement = shape.getPlacementLogic();
        if (placement == ShapePlacementLogicSmart.ALONG_RUN) {
            return;
        }
        if (placement == ShapePlacementLogicSmart.BALUSTRADE || placement == ShapePlacementLogicOnFace.EDGE) {
            if (placement == ShapePlacementLogicSmart.BALUSTRADE && minecraft.level != null
                    && ItemShape.getItemFromShape(shape).getBlock() instanceof BlockArchitecture block
                    && ShapePlacementLogicSmart.railExtension(block, minecraft.level, player, hit) != null) {
                return;
            }
            var basis = ShapePlacementLogicOnFace.getFaceBasis(normal);
            var active = ShapePlacementLogicOnFace.getEdgeDirection(hit);
            for (var region : PlacementFaceRegions.edges(face.corners(), basis.transformDirection(Direction.EAST),
                    basis.transformDirection(Direction.SOUTH), active)) {
                draw(face, region.vertices(), region.active());
            }
            return;
        }
        var bias = slab && secondaryUse && minecraft.level != null
                ? SlabSupportSurface.find(minecraft.level, hit, player) : null;
        if (bias != null) {
            var active = bias.facing(hit);
            draw(face, face.corners(), false);
            for (var region : bias.regions(face.depth())) {
                draw(face, region.vertices(), region.facing() == active);
            }
        } else if (slab && !secondaryUse) {
            renderSlab(face, hit);
        } else {
            var look = slab ? ShapePlacementLogicSlab.getFaceSectionLook(normal)
                    : cornice ? CorniceFacePlacement.look(player.getDirection(), normal) : player.getDirection();
            var active = EnumBlockFaceSection.fromHitResult(look, hit);
            for (var region : PlacementFaceRegions.sections(face.corners(), look, normal, active)) {
                draw(face, region.vertices(), region.active());
            }
        }
    }

    static boolean holdsShape(Player player) {
        return player.getMainHandItem().getItem() instanceof ItemShape
                || player.getOffhandItem().getItem() instanceof ItemShape;
    }

    private static void renderSlab(Face face, BlockHitResult hit) {
        if (face.normal().getAxis().isVertical()) {
            draw(face, face.corners(), true);
        } else {
            var facing = ShapePlacementLogicSlab.getRegularFacing(hit.getBlockPos(), hit);
            draw(face, face.rectangle(-0.5, -0.5, 0.5, 0), facing == Direction.DOWN);
            draw(face, face.rectangle(-0.5, 0, 0.5, 0.5), facing == Direction.UP);
        }
    }

    private static void draw(Face face, List<Vec3> polygon, boolean active) {
        if (polygon.size() < 3) {
            return;
        }
        var points = polygon.stream().map(face::toWorld).toList();
        if (active) {
            for (int i = 1; i < points.size() - 1; i++) {
                var end = points.get(i + 1);
                Gizmos.rect(points.getFirst(), points.get(i), end, end, ACTIVE_FILL);
            }
        }
        for (int i = 0; i < points.size(); i++) {
            Gizmos.line(points.get(i), points.get((i + 1) % points.size()),
                    active ? ACTIVE_BORDER : BORDER, active ? 2.5F : 1F);
        }
    }

    private record Face(Vec3 origin, Direction normal, double depth) {
        List<Vec3> corners() {
            return rectangle(-0.5, -0.5, 0.5, 0.5);
        }

        List<Vec3> rectangle(double left, double bottom, double right, double top) {
            return List.of(point(left, bottom), point(right, bottom), point(right, top), point(left, top));
        }

        private Vec3 point(double u, double v) {
            var fixed = depth * normal.getAxisDirection().getStep();
            return switch (normal.getAxis()) {
                case X -> new Vec3(fixed, v, u);
                case Y -> new Vec3(u, fixed, v);
                case Z -> new Vec3(u, v, fixed);
            };
        }

        Vec3 toWorld(Vec3 point) {
            return point.add(origin).add(normal.getUnitVec3().scale(FACE_OFFSET));
        }
    }
}
