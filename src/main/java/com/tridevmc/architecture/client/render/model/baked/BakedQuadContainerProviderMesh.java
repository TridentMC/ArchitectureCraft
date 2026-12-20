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

import java.util.List;
import java.util.Map;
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
                var vertexCount = polygon.getVertexCount();
                var direction = polygonData.face().toDirection();
                // Planar polygons belong to their authored face group. Using the group direction for their
                // normals keeps lighting continuous across adjacent polygons of the same face.
                boolean planar = hasConstantNormals(polygon);
                baker.setSprite(material);
                baker.setTintIndex(tintIndex);
                baker.setDirection(direction);
                baker.setShadeOverride(shadeOverride(polygonData, polygon));
                baker.setAmbientOcclusion(true);
                var startIndex = 0;
                if (polygon.getVertexCount() == 3) {
                    startIndex = -1;
                }
                for (int i = startIndex; i < vertexCount; i++) {
                    var vertexIndex = Math.max(0, i);
                    var v = polygon.getVertex(vertexIndex);
                    float nx = planar ? direction.getStepX() : (float) v.getNormalX();
                    float ny = planar ? direction.getStepY() : (float) v.getNormalY();
                    float nz = planar ? direction.getStepZ() : (float) v.getNormalZ();
                    baker.addVertex((float) v.getX(), (float) v.getY(), (float) v.getZ())
                            .setColor(-1)
                            .setNormal(nx, ny, nz)
                            .setUv(texture.getU((float) v.getU()), texture.getV((float) v.getV()))
                            .setUv2(1, 0)
                            .setUv1(1, 0);
                }
                builder.addQuad(baker.bakeQuad(), isCulled);
            }
        }
    }

    private static boolean hasConstantNormals(IPolygon<?> polygon) {
        int count = polygon.getVertexCount();
        if (count < 2) {
            return false;
        }
        var first = polygon.getVertex(0);
        double nx = first.getNormalX();
        double ny = first.getNormalY();
        double nz = first.getNormalZ();
        for (int i = 1; i < count; i++) {
            var v = polygon.getVertex(i);
            if (nx * v.getNormalX() + ny * v.getNormalY() + nz * v.getNormalZ() < 0.99999) {
                return false;
            }
        }
        return true;
    }

    private static Direction shadeOverride(IPolygonData<?> polygonData, IPolygon<?> polygon) {
        Direction face = polygonData.face().toDirection();
        // Only sloped faces with an up/down face direction need the override. Axis-aligned faces already
        // shade by their face direction, and other override directions collide in NeoForge's
        // FullFaceCalculator cache bitmask (an int bitmask used for 84 direction/shade variants).
        if (face.getAxis() != Direction.Axis.Y) {
            return null;
        }
        var normal = polygon.getVertex(0);
        float nx = (float) normal.getNormalX();
        float ny = (float) normal.getNormalY();
        float nz = (float) normal.getNormalZ();
        // Keep smooth shading for curved surfaces; only cardinal and 45-degree planar faces
        // (roof slopes, wedges) should use their authored face brightness like vanilla blocks.
        if (!isCardinalOrDiagonal(nx) || !isCardinalOrDiagonal(ny) || !isCardinalOrDiagonal(nz)) {
            return null;
        }
        // Cardinal up/down faces are already axis-aligned; skip the redundant override.
        if (Math.abs(Math.abs(ny) - 1F) < 1.0E-3F) {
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
