package com.tridevmc.architecture.common.shape;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.Mesh;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.objson.OBJSON;
import com.tridevmc.architecture.core.model.voxelize.Voxelizer;
import com.tridevmc.architecture.core.physics.AABB;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class RoofSections {
    private static final IMesh<String, PolygonData> LIBRARY = OBJSON.loadMesh(
            Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, "shape/roof_sections.objson"));
    private static final ConcurrentHashMap<Layout, RoofSections> MODELS = new ConcurrentHashMap<>();
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private final ShapeMeshes.MultipartModel model;
    private final IMesh<String, PolygonData> mesh;
    private final Voxelizer selection;
    private final ImmutableList<AABB> collision;
    private final Set<Direction> joinedSides;

    private RoofSections(Layout layout) {
        var names = ImmutableList.<String>builder().add("bottom");
        var shape = layout.shape();
        var joined = EnumSet.noneOf(Direction.class);
        for (var side : SIDES) {
            var edge = edge(shape, side);
            if (edge == Edge.LOW || edge == Edge.HIGH) {
                if ((layout.joins() & bit(shape, side)) != 0) {
                    edge = edge == Edge.LOW ? Edge.RIDGE : Edge.VALLEY;
                    joined.add(side);
                }
            }
            names.add(side.getName() + "." + edge.name().toLowerCase(java.util.Locale.ROOT));
        }
        this.joinedSides = Set.copyOf(joined);
        this.model = new ShapeMeshes.MultipartModel(LIBRARY, names.build());
        var builder = new Mesh.Builder<String, PolygonData>(shape.getName() + "_joins_" + layout.joins());
        this.model.parts().forEach(name -> builder.addPart(LIBRARY.getPart(name)));
        this.mesh = builder.build();
        this.selection = new Voxelizer(this.mesh, 16);
        this.collision = new Voxelizer(this.mesh, ShapeMeshes.COLLISION_RESOLUTION).voxelizeNow();
    }

    public static RoofSections of(EnumShape shape, int joins) {
        return MODELS.computeIfAbsent(new Layout(shape, joins), RoofSections::new);
    }

    public static boolean joint(EnumShape shape) {
        return shape == EnumShape.ROOF_SMART_RIDGE || shape == EnumShape.ROOF_SMART_VALLEY;
    }

    public static int bit(EnumShape shape, Direction side) {
        if (joint(shape)) {
            return 1 << side.get2DDataValue();
        }
        if (shape == EnumShape.ROOF_TILE) {
            return side == Direction.WEST ? 1 : 2;
        }
        return side.getAxis() == Direction.Axis.X ? 1 : 2;
    }

    public static Edge edge(EnumShape shape, Direction side) {
        return switch (shape) {
            case ROOF_SMART_RIDGE -> Edge.LOW;
            case ROOF_SMART_VALLEY -> Edge.HIGH;
            case ROOF_RIDGE -> side.getAxis() == Direction.Axis.Z ? Edge.RIDGE : Edge.NONE;
            case ROOF_VALLEY -> side.getAxis() == Direction.Axis.Z ? Edge.VALLEY : Edge.NONE;
            case ROOF_TILE -> switch (side) {
                case WEST -> Edge.LOW;
                case EAST -> Edge.HIGH;
                case NORTH -> Edge.FALL;
                default -> Edge.RISE;
            };
            case ROOF_INNER_CORNER -> switch (side) {
                case WEST -> Edge.RISE;
                case NORTH -> Edge.FALL;
                default -> Edge.HIGH;
            };
            case ROOF_OUTER_CORNER -> switch (side) {
                case EAST -> Edge.FALL;
                case SOUTH -> Edge.RISE;
                default -> Edge.LOW;
            };
            default -> Edge.NONE;
        };
    }

    public ShapeMeshes.MultipartModel model() {
        return this.model;
    }

    public Set<Direction> joinedSides() {
        return this.joinedSides;
    }

    public IMesh<String, PolygonData> mesh() {
        return this.mesh;
    }

    public Voxelizer selection() {
        return this.selection;
    }

    public ImmutableList<AABB> collision() {
        return this.collision;
    }

    public enum Edge {
        NONE, LOW, HIGH, RISE, FALL, RIDGE, VALLEY
    }

    private record Layout(EnumShape shape, int joins) {
    }
}
