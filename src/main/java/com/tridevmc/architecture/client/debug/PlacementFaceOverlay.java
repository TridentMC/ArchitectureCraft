package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.placement.CorniceFacePlacement;
import com.tridevmc.architecture.common.shape.placement.EnumBlockFaceSection;
import com.tridevmc.architecture.common.shape.placement.IShapePlacementLogic;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnFace;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSlab;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSmart;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicStairLike;
import com.tridevmc.architecture.common.shape.placement.SlabSupportSurface;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

final class PlacementFaceOverlay {
    private static final int BORDER = 0xB0C8D7E8;
    private static final int ACTIVE_BORDER = 0xFFFFCB45;
    private static final GizmoStyle ACTIVE_FILL = GizmoStyle.fill(0x65FFCB45);
    private static final double FACE_OFFSET = 1.0 / 512.0;
    private static final IPlacementHint NO_HINT = context -> {
    };
    private static final Map<IShapePlacementLogic<?>, IPlacementHint> HINTS = Map.of(
            ShapePlacementLogicSlab.INSTANCE, PlacementFaceOverlay::renderSlabHint,
            ShapePlacementLogicStairLike.INSTANCE, PlacementFaceOverlay::renderSectionsHint,
            ShapePlacementLogicStairLike.CORNICE, PlacementFaceOverlay::renderSectionsHint,
            ShapePlacementLogicSmart.CORNICE, PlacementFaceOverlay::renderCorniceHint,
            ShapePlacementLogicSmart.BALUSTRADE, PlacementFaceOverlay::renderBalustradeHint,
            ShapePlacementLogicOnFace.EDGE, PlacementFaceOverlay::renderEdgeHint);

    private PlacementFaceOverlay() {
    }

    static void render(ArchitectureDebugOptions.OverlayContext overlay) {
        var hit = overlay.hit();
        if (hit == null) {
            return;
        }
        var minecraft = overlay.minecraft();
        var player = minecraft.player;
        var level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        var shape = ItemShape.getShapeFromStack(player.getMainHandItem());
        if (shape == null) {
            shape = ItemShape.getShapeFromStack(player.getOffhandItem());
        }
        if (shape == null) {
            return;
        }
        var normal = hit.getDirection();
        var origin = Vec3.atCenterOf(hit.getBlockPos());
        var face = new Face(origin, normal, hit.getLocation().subtract(origin).dot(normal.getUnitVec3()));
        HINTS.getOrDefault(shape.getPlacementLogic(), NO_HINT)
                .render(new HintContext(shape, player, level, hit, face));
    }

    private static void renderSlabHint(HintContext context) {
        if (!context.player().isSecondaryUseActive()) {
            renderSlab(context.face(), context.hit());
            return;
        }
        var bias = SlabSupportSurface.find(context.level(), context.hit(), context.player());
        if (bias != null) {
            var active = bias.facing(context.hit());
            draw(context.face(), context.face().corners(), false);
            for (var region : bias.regions(context.face().depth())) {
                draw(context.face(), region.vertices(), region.facing() == active);
            }
            return;
        }
        renderSections(context, ShapePlacementLogicSlab.getFaceSectionLook(context.face().normal()));
    }

    private static void renderSectionsHint(HintContext context) {
        renderSections(context, context.player().getDirection());
    }

    private static void renderSections(HintContext context, Direction look) {
        var face = context.face();
        var normal = face.normal();
        var active = EnumBlockFaceSection.fromHitResult(look, context.hit());
        for (var region : PlacementFaceRegions.sections(face.corners(), look, normal, active)) {
            draw(face, region.vertices(), region.active());
        }
    }

    private static void renderCorniceHint(HintContext context) {
        var normal = context.face().normal();
        if (!context.player().isSecondaryUseActive()
                && CorniceFacePlacement.extension(context.level().getBlockState(context.hit().getBlockPos()), normal) != null) {
            return;
        }
        renderSections(context, CorniceFacePlacement.look(context.player().getDirection(), normal));
    }

    private static void renderBalustradeHint(HintContext context) {
        var item = ItemShape.getItemFromShape(context.shape());
        if (item != null && item.getBlock() instanceof BlockArchitecture block
                && ShapePlacementLogicSmart.railExtension(block, context.level(), context.player(), context.hit()) != null) {
            return;
        }
        renderEdges(context);
    }

    private static void renderEdgeHint(HintContext context) {
        renderEdges(context);
    }

    private static void renderEdges(HintContext context) {
        var face = context.face();
        var basis = ShapePlacementLogicOnFace.getFaceBasis(face.normal());
        var active = ShapePlacementLogicOnFace.getEdgeDirection(context.hit());
        for (var region : PlacementFaceRegions.edges(face.corners(), basis.transformDirection(Direction.EAST),
                basis.transformDirection(Direction.SOUTH), active)) {
            draw(face, region.vertices(), region.active());
        }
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

    private record HintContext(EnumShape shape, Player player, Level level, BlockHitResult hit, Face face) {
    }

    @FunctionalInterface
    private interface IPlacementHint {
        void render(HintContext context);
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
