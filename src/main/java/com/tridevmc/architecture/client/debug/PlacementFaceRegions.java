package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.shape.placement.EnumBlockFaceSection;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

final class PlacementFaceRegions {
    private PlacementFaceRegions() {
    }

    static List<Region> sections(List<Vec3> face, Direction look, Direction normal,
                                 EnumBlockFaceSection active) {
        ToDoubleFunction<Vec3> across = point -> EnumBlockFaceSection.project(look, normal, point).across();
        ToDoubleFunction<Vec3> height = point -> EnumBlockFaceSection.project(look, normal, point).height();
        var center = EnumBlockFaceSection.CENTER_HALF_WIDTH;
        var middle = clip(clip(clip(clip(face, p -> center + across.applyAsDouble(p)),
                p -> center - across.applyAsDouble(p)), p -> center + height.applyAsDouble(p)),
                p -> center - height.applyAsDouble(p));
        return List.of(
                new Region(middle, active == EnumBlockFaceSection.MIDDLE),
                new Region(side(face, across, height), active == EnumBlockFaceSection.LEFT),
                new Region(side(face, p -> -across.applyAsDouble(p), height), active == EnumBlockFaceSection.RIGHT),
                new Region(side(face, height, across), active == EnumBlockFaceSection.TOP),
                new Region(side(face, p -> -height.applyAsDouble(p), across), active == EnumBlockFaceSection.BOTTOM));
    }

    static List<Region> edges(List<Vec3> face, Direction east, Direction south, Direction active) {
        ToDoubleFunction<Vec3> across = point -> point.dot(east.getUnitVec3());
        ToDoubleFunction<Vec3> height = point -> point.dot(south.getUnitVec3());
        return List.of(
                new Region(wedge(face, across, height), active == east),
                new Region(wedge(face, p -> -across.applyAsDouble(p), height), active == east.getOpposite()),
                new Region(wedge(face, height, across), active == south),
                new Region(wedge(face, p -> -height.applyAsDouble(p), across), active == south.getOpposite()));
    }

    private static List<Vec3> side(List<Vec3> face, ToDoubleFunction<Vec3> outward,
                                   ToDoubleFunction<Vec3> across) {
        var beyondCenter = clip(face, p -> outward.applyAsDouble(p) - EnumBlockFaceSection.CENTER_HALF_WIDTH);
        return wedge(beyondCenter, outward, across);
    }

    private static List<Vec3> wedge(List<Vec3> face, ToDoubleFunction<Vec3> outward,
                                    ToDoubleFunction<Vec3> across) {
        var oneEdge = clip(face, p -> outward.applyAsDouble(p) - across.applyAsDouble(p));
        return clip(oneEdge, p -> outward.applyAsDouble(p) + across.applyAsDouble(p));
    }

    private static List<Vec3> clip(List<Vec3> polygon, ToDoubleFunction<Vec3> distance) {
        if (polygon.isEmpty()) {
            return polygon;
        }
        var result = new ArrayList<Vec3>();
        var previous = polygon.getLast();
        var previousDistance = distance.applyAsDouble(previous);
        for (var point : polygon) {
            var currentDistance = distance.applyAsDouble(point);
            if ((currentDistance < 0) != (previousDistance < 0)) {
                result.add(previous.lerp(point, previousDistance / (previousDistance - currentDistance)));
            }
            if (currentDistance >= 0) {
                result.add(point);
            }
            previous = point;
            previousDistance = currentDistance;
        }
        return result;
    }

    record Region(List<Vec3> vertices, boolean active) {
    }
}
