package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.collect.Maps;
import com.tridevmc.architecture.client.render.model.resolver.IQuadMetadataResolver;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import com.tridevmc.architecture.core.model.mesh.CullFace;
import com.tridevmc.architecture.core.model.mesh.IFace;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.IPolygonData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.List;
import java.util.function.Predicate;

/**
 * A baked quad container provider that uses a mesh to generate the quads.
 *
 * @param <I> The type of the part id.
 * @param <D> The type of the polygon data.
 */
public class BakedQuadContainerProviderMesh<I, D extends IPolygonData<D>> implements IMultipartBakedQuadContainerProvider<I, D> {

    private static final double BLOCK_SPACE_EPSILON = 1.0E-4;
    private final IMesh<I, D> mesh;
    private final Map<ITrans3Immutable, IMesh<I, D>> cache;
    private final Map<I, Map<ITrans3Immutable, IPart<I, D>>> partCache = Maps.newConcurrentMap();
    private static final Predicate<Direction> ALL_FACES = direction -> true;

    public BakedQuadContainerProviderMesh(IMesh<I, D> mesh) {
        this.mesh = mesh;
        // Chunk building is multithreaded, so we need a concurrent map here.
        this.cache = Maps.newConcurrentMap();
        this.cache.put(ITrans3Immutable.IDENTITY, mesh);
    }

    private IMesh<I, D> getMesh(ITrans3Immutable transform) {
        return this.cache.computeIfAbsent(transform, t -> this.mesh.transform(t, true));
    }

    @Override
    public IBakedQuadContainer getQuads(@Nullable I partId, BlockGetter level, BlockPos pos, BlockState state, IQuadMetadataResolver<D> metadataResolver, ITrans3 transform, boolean forceRebuild) {
        return this.getQuadsTakesAll(partId, level, pos, state, null, metadataResolver, transform, forceRebuild);
    }

    @Override
    public IBakedQuadContainer getQuads(@Nullable I partId, ItemStack stack, IQuadMetadataResolver<D> metadataResolver, ITrans3 transform, boolean forceRebuild) {
        return this.getQuadsTakesAll(partId, null, null, null, stack, metadataResolver, transform, forceRebuild);
    }

    @Override
    public IBakedQuadContainer getQuads(@Nullable I partId, IQuadMetadataResolver<D> metadataResolver, ITrans3 transform, boolean forceRebuild) {
        return this.getQuadsTakesAll(partId, null, null, null, null, metadataResolver, transform, forceRebuild);
    }

    public IBakedQuadContainer getSelectedQuads(List<I> parts, BlockGetter level, BlockPos pos, BlockState state,
                                                IQuadMetadataResolver<D> metadataResolver, ITrans3 transform,
                                                Predicate<Direction> isVisible) {
        var builder = new BakedQuadContainer.Builder();
        var baker = new QuadBakingVertexConsumer();
        var frame = transform.asImmutable();
        for (var partId : parts) {
            this.bake(this.faces(partId, frame), level, pos, state, null, metadataResolver, isVisible, baker, builder);
        }
        return builder.build();
    }

    private IBakedQuadContainer getQuadsTakesAll(@Nullable I partId, @Nullable BlockGetter level, @Nullable BlockPos pos,
                                                 @Nullable BlockState state, @Nullable ItemStack stack,
                                                 IQuadMetadataResolver<D> metadataResolver, ITrans3 transform,
                                                 boolean forceRebuild) {
        var builder = new BakedQuadContainer.Builder();
        this.bake(this.faces(partId, transform.asImmutable()), level, pos, state, stack, metadataResolver, ALL_FACES,
                new QuadBakingVertexConsumer(), builder);
        return builder.build();
    }

    private List<IFace<D>> faces(@Nullable I partId, ITrans3Immutable frame) {
        if (partId == null) {
            return this.getMesh(frame).getFaces();
        }
        var part = this.mesh.getPart(partId);
        return this.partCache.computeIfAbsent(partId, id -> Maps.newConcurrentMap())
                .computeIfAbsent(frame, t -> frame.equals(ITrans3Immutable.IDENTITY) ? part : part.transform(t, true)).getFaces();
    }

    private void bake(List<IFace<D>> faces, @Nullable BlockGetter level, @Nullable BlockPos pos,
                      @Nullable BlockState state, @Nullable ItemStack stack, IQuadMetadataResolver<D> metadataResolver,
                      Predicate<Direction> isVisible, QuadBakingVertexConsumer baker, BakedQuadContainer.Builder builder) {
        for (var face : faces) {
            for (var polygon : face.getPolygons()) {
                var polygonData = polygon.getPolygonData();
                // Faces past the block space cannot be culled against this block's neighbours.
                var isCulled = polygonData.cullFace() != CullFace.NONE && withinBlockSpace(polygon);
                if (isCulled && !isVisible.test(polygonData.face().toDirection())) {
                    continue;
                }
                var material = metadataResolver.getMaterial(level, pos, state, stack, polygonData);
                var texture = material.sprite();
                var tintIndex = metadataResolver.getTintIndex(level, pos, state, stack, polygonData);
                baker.setSprite(material);
                baker.setTintIndex(tintIndex);
                baker.setDirection(polygonData.face().toDirection());
                baker.setShadeOverride(shadeOverride(polygonData, polygon));
                baker.setAmbientOcclusion(true);
                for (int vertexIndex : vertexOrder(polygon, polygonData.face().toDirection())) {
                    var v = polygon.getVertex(vertexIndex);
                    baker.addVertex((float) v.getX(), (float) v.getY(), (float) v.getZ())
                            .setColor(-1)
                            .setNormal((float) v.getNormalX(), (float) v.getNormalY(), (float) v.getNormalZ())
                            .setUv(texture.getU((float) v.getU()), texture.getV((float) v.getV()))
                            .setUv2(1, 0)
                            .setUv1(1, 0);
                }
                builder.addQuad(baker.bakeQuad(), isCulled);
            }
        }
    }

    private static final int[] TRIANGLE_VERTEX_ORDER = {0, 0, 1, 2};
    private static final int[] QUAD_VERTEX_ORDER = {0, 1, 2, 3};

    // Vanilla's FaceInfo corner order for each direction, indexed by Direction.get3DDataValue().
    // Each entry encodes the four corners of a full block face as (firstAxisHigh << 1) | secondAxisHigh,
    // where the in-plane axes are (X, Z) for Y faces, (X, Y) for Z faces, and (Y, Z) for X faces.
    private static final int[][] FULL_FACE_CORNERS = {
            {0b01, 0b00, 0b10, 0b11}, // DOWN
            {0b00, 0b01, 0b11, 0b10}, // UP
            {0b11, 0b10, 0b00, 0b01}, // NORTH
            {0b01, 0b00, 0b10, 0b11}, // SOUTH
            {0b10, 0b00, 0b01, 0b11}, // WEST
            {0b11, 0b01, 0b00, 0b10}  // EAST
    };

    /**
     * Returns the polygon vertex indices to emit as baked quad vertices. Triangles become degenerate
     * quads by repeating the first vertex. Full block faces are emitted in vanilla's corner order,
     * because smooth lighting maps per-vertex ambient occlusion and light values by vertex index.
     */
    private static int[] vertexOrder(IPolygon<?> polygon, Direction face) {
        if (polygon.getVertexCount() == 3) {
            return TRIANGLE_VERTEX_ORDER;
        }
        if (polygon.getVertexCount() == 4) {
            var order = canonicalFullFaceOrder(polygon, face);
            if (order != null) {
                return order;
            }
        }
        return QUAD_VERTEX_ORDER;
    }

    private static int[] canonicalFullFaceOrder(IPolygon<?> polygon, Direction face) {
        float[] axis = new float[4];
        float[] first = new float[4];
        float[] second = new float[4];
        for (int i = 0; i < 4; i++) {
            var v = polygon.getVertex(i);
            float x = (float) v.getX();
            float y = (float) v.getY();
            float z = (float) v.getZ();
            switch (face.getAxis()) {
                case X -> {
                    axis[i] = x;
                    first[i] = y;
                    second[i] = z;
                }
                case Y -> {
                    axis[i] = y;
                    first[i] = x;
                    second[i] = z;
                }
                case Z -> {
                    axis[i] = z;
                    first[i] = x;
                    second[i] = y;
                }
            }
        }
        for (int i = 1; i < 4; i++) {
            if (Math.abs(axis[i] - axis[0]) > BLOCK_SPACE_EPSILON) {
                return null;
            }
        }
        float minFirst = Math.min(Math.min(first[0], first[1]), Math.min(first[2], first[3]));
        float maxFirst = Math.max(Math.max(first[0], first[1]), Math.max(first[2], first[3]));
        float minSecond = Math.min(Math.min(second[0], second[1]), Math.min(second[2], second[3]));
        float maxSecond = Math.max(Math.max(second[0], second[1]), Math.max(second[2], second[3]));
        if (minFirst > BLOCK_SPACE_EPSILON || minSecond > BLOCK_SPACE_EPSILON
                || maxFirst < 1F - BLOCK_SPACE_EPSILON || maxSecond < 1F - BLOCK_SPACE_EPSILON) {
            return null;
        }
        var corners = FULL_FACE_CORNERS[face.get3DDataValue()];
        var order = new int[4];
        for (int slot = 0; slot < 4; slot++) {
            int target = corners[slot];
            int match = -1;
            for (int i = 0; i < 4; i++) {
                int bits = ((first[i] > 0.5F ? 1 : 0) << 1) | (second[i] > 0.5F ? 1 : 0);
                if (bits == target) {
                    if (match != -1) {
                        return null;
                    }
                    match = i;
                }
            }
            if (match == -1) {
                return null;
            }
            order[slot] = match;
        }
        return order;
    }

    private static Direction shadeOverride(IPolygonData<?> polygonData, IPolygon<?> polygon) {
        Direction face = polygonData.face().toDirection();
        var normal = polygon.getVertex(0);
        float nx = (float) normal.getNormalX();
        float ny = (float) normal.getNormalY();
        float nz = (float) normal.getNormalZ();
        // Keep smooth shading for curved surfaces; only cardinal and 45-degree planar faces
        // (roof slopes, wedges) should use their authored face brightness like vanilla blocks.
        if (!isCardinalOrDiagonal(nx) || !isCardinalOrDiagonal(ny) || !isCardinalOrDiagonal(nz)) {
            return null;
        }
        float dot = nx * face.getStepX() + ny * face.getStepY() + nz * face.getStepZ();
        return dot >= 0.7F ? face : null;
    }

    private static boolean isCardinalOrDiagonal(float component) {
        float abs = Math.abs(component);
        return abs < 1.0E-3F || Math.abs(abs - 0.70710678F) < 1.0E-3F || Math.abs(abs - 1F) < 1.0E-3F;
    }

    private static boolean withinBlockSpace(IPolygon<?> polygon) {
        for (int i = 0; i < polygon.getVertexCount(); i++) {
            var vertex = polygon.getVertex(i);
            if (vertex.getX() < -BLOCK_SPACE_EPSILON || vertex.getX() > 1 + BLOCK_SPACE_EPSILON
                    || vertex.getY() < -BLOCK_SPACE_EPSILON || vertex.getY() > 1 + BLOCK_SPACE_EPSILON
                    || vertex.getZ() < -BLOCK_SPACE_EPSILON || vertex.getZ() > 1 + BLOCK_SPACE_EPSILON) {
                return false;
            }
        }
        return true;
    }

}
