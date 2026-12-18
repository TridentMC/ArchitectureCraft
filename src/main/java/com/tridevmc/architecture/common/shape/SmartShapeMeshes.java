package com.tridevmc.architecture.common.shape;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.core.math.IVector3Immutable;
import com.tridevmc.architecture.core.model.mesh.CullFace;
import com.tridevmc.architecture.core.model.mesh.Face;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.IVertex;
import com.tridevmc.architecture.core.model.mesh.Mesh;
import com.tridevmc.architecture.core.model.mesh.Part;
import com.tridevmc.architecture.core.model.mesh.PolygonData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class SmartShapeMeshes {
    private static final Comparator<IVertex> VERTEX_ORDER = Comparator.comparingDouble(IVertex::getX)
            .thenComparingDouble(IVertex::getY).thenComparingDouble(IVertex::getZ)
            .thenComparingDouble(IVertex::getU).thenComparingDouble(IVertex::getV);

    private SmartShapeMeshes() {
    }

    static Map<EnumShape, ShapeMeshes.MultipartModel> models(BlockShape<?> block) {
        var profiles = block.getProfileGeometries().stream().filter(shape -> !shape.isGeometryOnly()).toList();
        return profiles.isEmpty() ? Map.of() : compile(block.getShape(), profiles);
    }

    private static Map<EnumShape, ShapeMeshes.MultipartModel> compile(EnumShape shape, List<EnumShape> profiles) {
        var surfaces = new LinkedHashMap<Surface, List<ProfilePolygon>>();
        for (var profile : profiles) {
            var mesh = ShapeMeshes.getMesh(profile);
            if (mesh == null) {
                continue;
            }
            mesh.getFaceStream().flatMap(face -> face.getPolygonStream()).forEach(polygon -> {
                var copies = surfaces.computeIfAbsent(Surface.of(polygon), key -> new ArrayList<>());
                for (var copy : copies) {
                    if (copy.profiles.add(profile)) {
                        return;
                    }
                }
                copies.add(new ProfilePolygon(polygon, EnumSet.of(profile)));
            });
        }
        // A part is used by a fixed set of profiles and can be rejected as a unit when its face is hidden.
        var sections = new LinkedHashMap<Section, Part.Builder<String, PolygonData>>();
        for (var copies : surfaces.values()) {
            for (var copy : copies) {
                var polygon = copy.polygon;
                var key = new Section(copy.profiles, polygon.getPolygonData().cullFace());
                var part = sections.computeIfAbsent(key, section ->
                        new Part.Builder<String, PolygonData>().setId("surface_" + sections.size()));
                var face = polygon.getFace();
                part.addFace(new Face<>(face.getVertices(), ImmutableList.of(polygon), face.getNormal()));
            }
        }

        var mesh = new Mesh.Builder<String, PolygonData>(shape.getName() + "_surfaces");
        var selections = new EnumMap<EnumShape, List<String>>(EnumShape.class);
        sections.forEach((section, builder) -> {
            var part = builder.build();
            mesh.addPart(part);
            for (var profile : section.profiles) {
                selections.computeIfAbsent(profile, ignored -> new ArrayList<>()).add(part.getId());
            }
        });
        var library = mesh.build();
        var models = new EnumMap<EnumShape, ShapeMeshes.MultipartModel>(EnumShape.class);
        selections.forEach((profile, parts) -> models.put(profile, new ShapeMeshes.MultipartModel(library, List.copyOf(parts))));
        return models;
    }

    private record Surface(IVector3Immutable normal, PolygonData data, List<IVertex> vertices) {
        static Surface of(IPolygon<PolygonData> polygon) {
            var vertices = polygon.getVertices();
            int first = 0;
            for (int i = 1; i < vertices.size(); i++) {
                if (VERTEX_ORDER.compare(vertices.get(i), vertices.get(first)) < 0) {
                    first = i;
                }
            }
            var ordered = ImmutableList.<IVertex>builder();
            ordered.addAll(vertices.subList(first, vertices.size()));
            ordered.addAll(vertices.subList(0, first));
            return new Surface(polygon.getFace().getNormal(), polygon.getPolygonData(), ordered.build());
        }
    }

    private record ProfilePolygon(IPolygon<PolygonData> polygon, Set<EnumShape> profiles) {
    }

    private record Section(Set<EnumShape> profiles, CullFace cullFace) {
    }
}
