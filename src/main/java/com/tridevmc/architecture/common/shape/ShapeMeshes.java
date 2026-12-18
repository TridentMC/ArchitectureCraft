package com.tridevmc.architecture.common.shape;

import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.core.ArchitectureLog;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.Mesh;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.objson.OBJSON;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.model.voxelize.Voxelizer;
import com.tridevmc.architecture.core.model.voxelize.Voxelizers;
import com.tridevmc.architecture.core.physics.AABB;
import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Responsible for getting a mesh for a given shape enum, and a voxelizer for a given shape enum.
 */
public class ShapeMeshes {

    public static final int COLLISION_RESOLUTION = 4;

    private static final Map<EnumShape, IMesh<String, PolygonData>> MESHES = new HashMap<>();
    private static final Map<EnumShape, IVoxelizer> VOXELIZERS = new HashMap<>();
    private static final Map<EnumShape, MultipartModel> MULTIPART_MODELS = new HashMap<>();
    private static final Map<EnumShape, Map<EnumShape, MultipartModel>> SMART_MODELS = new ConcurrentHashMap<>();
    private static final Map<EnumShape, ImmutableList<AABB>> COLLISION_BOXES = new ConcurrentHashMap<>();

    static {
        Arrays.stream(EnumShape.values()).forEach(
                enumShape -> {
                    if (enumShape.getDefaultGeometry() != enumShape) {
                        return;
                    }
                    try {
                        if (RoofSections.joint(enumShape)) {
                            var roof = RoofSections.of(enumShape, 0);
                            register(enumShape, roof.mesh(), roof.selection());
                            return;
                        }
                        var balustrade = enumShape.balustradeVariant();
                        if (balustrade != null) {
                            var model = BalustradeMeshes.model(balustrade);
                            var builder = new Mesh.Builder<String, PolygonData>(enumShape.getName() + "_parts");
                            model.parts().forEach(part -> builder.addPart(model.mesh().getPart(part)));
                            var mesh = builder.build();
                            register(enumShape, mesh, Voxelizers.of(mesh, 16));
                            MULTIPART_MODELS.put(enumShape, model);
                            return;
                        }
                        // Cladding is 1/16 thick and centered on 1/32 boundaries.
                        var objson = enumShape == EnumShape.CLADDING_SHEET
                                ? OBJSON.fromResource(enumShape.getAssetLocation(), ITrans3.BLOCK_CENTER, 32)
                                : OBJSON.fromResource(enumShape.getAssetLocation());
                        var mesh = objson.mesh();
                        var voxelizer = objson.voxelizer();
                        register(enumShape, mesh, voxelizer);
                    } catch (Exception e) {
                        ArchitectureLog.error("Failed to load mesh for shape: " + enumShape.getAssetLocation(), e);
                    }
                }
        );
    }

    private static void register(EnumShape enumShape, IMesh<String, PolygonData> mesh, IVoxelizer voxelizer) {
        MESHES.put(enumShape, mesh);
        VOXELIZERS.put(enumShape, voxelizer);
    }

    public static IMesh<String, PolygonData> getMesh(EnumShape enumShape) {
        return MESHES.get(enumShape.getDefaultGeometry());
    }

    public static @Nullable MultipartModel getMultipartModel(BlockShape<?> block, EnumShape geometry) {
        var authoredParts = MULTIPART_MODELS.get(geometry);
        return authoredParts != null ? authoredParts
                : SMART_MODELS.computeIfAbsent(block.getShape(), shape -> SmartShapeMeshes.models(block)).get(geometry);
    }

    public record MultipartModel(IMesh<String, PolygonData> mesh, List<String> parts) {
    }

    public static IVoxelizer getVoxelizer(EnumShape enumShape) {
        return VOXELIZERS.get(enumShape.getDefaultGeometry());
    }

    public static ImmutableList<AABB> getCollisionBoxes(EnumShape enumShape) {
        return COLLISION_BOXES.computeIfAbsent(enumShape.getDefaultGeometry(), shape -> {
            var mesh = getMesh(shape);
            // The shared voxelizer cache is keyed by mesh name, without resolution.
            return mesh == null ? ImmutableList.of() : new Voxelizer(mesh, COLLISION_RESOLUTION).voxelizeNow();
        });
    }

}
