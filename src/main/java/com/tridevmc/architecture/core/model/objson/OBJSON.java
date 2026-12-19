package com.tridevmc.architecture.core.model.objson;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.*;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.model.voxelize.Voxelizers;
import com.tridevmc.architecture.core.physics.AABB;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public record OBJSON(OBJSONData data, IMesh<String, PolygonData> mesh, IVoxelizer voxelizer) {

    public OBJSON(OBJSONData data, IMesh<String, PolygonData> mesh, int blockResolution) {
        this(data, mesh, Voxelizers.of(mesh, blockResolution));
    }

    public OBJSON(OBJSONData data, IMesh<String, PolygonData> mesh) {
        this(data, mesh, 16);
    }

    public OBJSON(OBJSONData data, @NotNull ITrans3 trans, int blockResolution) {
        this(data, createMesh(data).transform(trans, false), blockResolution);
    }

    public OBJSON(OBJSONData data, @NotNull ITrans3 trans) {
        this(data, trans, 16);
    }

    public static OBJSON fromResource(Identifier location) {
        return OBJSON.fromResource(location, ITrans3.BLOCK_CENTER);
    }

    public static OBJSON fromResource(Identifier location, ITrans3 trans) {
        return OBJSON.fromResource(location, trans, 16);
    }

    public static OBJSON fromResource(Identifier location, ITrans3 trans, int blockResolution) {
        return new OBJSON(OBJSONData.fromResource(location), trans, blockResolution);
    }

    public static IMesh<String, PolygonData> loadMesh(Identifier location) {
        return createMesh(OBJSONData.fromResource(location)).transform(ITrans3.BLOCK_CENTER, false);
    }

    private static Vertex vertex(OBJSONData.FaceData face, OBJSONData.VertexData vertex) {
        var n = vertex.normal();
        var f = face.normal();
        // Some exports smooth across sharp edges, including the corners of slabs.
        if (n == null || n[0] * f[0] + n[1] * f[1] + n[2] * f[2] < Math.cos(Math.PI / 8)) {
            n = f;
        }
        return new Vertex(vertex.pos(), n, vertex.uv());
    }

    private static IMesh<String, PolygonData> createMesh(OBJSONData data) {
        // TODO: Might be able to simplify this now that our faces pool vertices for faster transforms just like OBJSON does?
        // OBJSON stores parts and faces in a slightly different way to how our mesh implementation, so we'll need to convert as we build.
        var builder = new Mesh.Builder<String, PolygonData>(data.name());

        for (var partData : data.parts()) {
            var part = new Part.Builder<String, PolygonData>().setId(partData.name());
            var faceMap = new Int2ObjectOpenHashMap<Face.Builder<PolygonData>>();

            for (OBJSONData.TriangleData triData : partData.trianglesAsOptional().orElse(new OBJSONData.TriangleData[0])) {
                // OBJSON doesn't currently support tinting, so we'll just use the default value of -1.
                var tri = new Tri.Builder<PolygonData>();
                var faceData = data.faces()[triData.face()];
                var face = faceMap.computeIfAbsent(triData.face(), i -> new Face.Builder<>());

                for (int vertIndex : triData.vertices()) {
                    var vertData = faceData.vertices()[vertIndex];
                    tri.addVertex(vertex(faceData, vertData));
                }

                face.addPolygon(tri.setData(
                        new PolygonData(triData.cullFace(), faceData.face(), triData.texture(), -1)
                ).build());
            }

            for (OBJSONData.QuadData quadData : partData.quadsAsOptional().orElse(new OBJSONData.QuadData[0])) {
                var quad = new Quad.Builder<PolygonData>();
                var faceData = data.faces()[quadData.face()];
                var face = faceMap.computeIfAbsent(quadData.face(), i -> new Face.Builder<>());

                for (int vertIndex : canonicalQuadVertexOrder(faceData, quadData.vertices())) {
                    var vertData = faceData.vertices()[vertIndex];
                    quad.addVertex(vertex(faceData, vertData));
                }

                face.addPolygon(quad.setData(
                        new PolygonData(quadData.cullFace(), faceData.face(), quadData.texture(), -1)
                ).build());
            }

            for (var face : faceMap.values()) {
                part.addFace(face.build());
            }

            builder.addPart(part.build());
        }

        return builder.build();
    }

    /**
     * Full block faces are emitted in vanilla's FaceInfo corner order because smooth lighting maps
     * per-vertex ambient occlusion and light values by vertex index. OBJSON stores vertex positions in
     * block-centered space, where the face plane sits on an axis coordinate of +-0.5 and the in-plane
     * axes span -0.5 to 0.5.
     */
    private static int[] canonicalQuadVertexOrder(OBJSONData.FaceData face, int[] indices) {
        if (indices.length != 4 || face.face() == null) {
            return indices;
        }
        double[] x = new double[4];
        double[] y = new double[4];
        double[] z = new double[4];
        for (int i = 0; i < 4; i++) {
            double[] pos = face.vertices()[indices[i]].pos();
            x[i] = pos[0];
            y[i] = pos[1];
            z[i] = pos[2];
        }
        int[] order = MeshHelper.canonicalFullFaceOrder(face.face(), x, y, z, -0.5, 0.5);
        if (order == null || (order[0] == 0 && order[1] == 1 && order[2] == 2 && order[3] == 3)) {
            return indices;
        }
        return new int[]{indices[order[0]], indices[order[1]], indices[order[2]], indices[order[3]]};
    }

    public String name() {
        return this.data.name();
    }

    public CompletableFuture<ImmutableList<AABB>> voxelize() {
        return this.voxelizer.voxelize();
    }

    public List<AABB> voxelizeNow() {
        return this.voxelizer.voxelizeNow();
    }

}
