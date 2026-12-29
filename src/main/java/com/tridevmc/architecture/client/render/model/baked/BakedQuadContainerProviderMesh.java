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
import com.tridevmc.architecture.core.model.mesh.IVertex;
import net.minecraft.client.model.geom.builders.UVPair;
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

    private record MeshKey(ITrans3Immutable frame, TextureProjection projection) {}

    private record PartKey<I>(I part, ITrans3Immutable frame, TextureProjection projection) {}

    // Chunk building is multithreaded, so we need concurrent maps here.
    private final Map<MeshKey, IMesh<I, D>> cache = Maps.newConcurrentMap();
    private final Map<PartKey<I>, IPart<I, D>> partCache = Maps.newConcurrentMap();
    private static final Predicate<Direction> ALL_FACES = direction -> true;

    public BakedQuadContainerProviderMesh(IMesh<I, D> mesh) {
        this.mesh = mesh;
        this.cache.put(new MeshKey(ITrans3Immutable.IDENTITY, TextureProjection.WORLD), mesh);
    }

    private IMesh<I, D> getMesh(ITrans3Immutable transform, TextureProjection projection) {
        return this.cache.computeIfAbsent(new MeshKey(transform, projection),
                key -> key.projection().transform(this.mesh, key.frame()));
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
        var projection = metadataResolver.getTextureProjection();
        for (var partId : parts) {
            this.bake(this.faces(partId, frame, projection), level, pos, state, null,
                    metadataResolver, isVisible, baker, builder);
        }
        return builder.build();
    }

    private IBakedQuadContainer getQuadsTakesAll(@Nullable I partId, @Nullable BlockGetter level, @Nullable BlockPos pos,
                                                 @Nullable BlockState state, @Nullable ItemStack stack,
                                                 IQuadMetadataResolver<D> metadataResolver, ITrans3 transform,
                                                 boolean forceRebuild) {
        var builder = new BakedQuadContainer.Builder();
        this.bake(this.faces(partId, transform.asImmutable(), metadataResolver.getTextureProjection()),
                level, pos, state, stack, metadataResolver, ALL_FACES,
                new QuadBakingVertexConsumer(), builder);
        return builder.build();
    }

    private List<IFace<D>> faces(@Nullable I partId, ITrans3Immutable frame, TextureProjection projection) {
        if (partId == null) {
            return this.getMesh(frame, projection).getFaces();
        }
        return this.partCache.computeIfAbsent(new PartKey<>(partId, frame, projection),
                key -> key.projection().transform(this.mesh.getPart(key.part()), key.frame())).getFaces();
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
                var tiles = metadataResolver.getTextureTiles(polygonData, polygon);
                var direction = polygonData.face().toDirection();
                var shade = shadeOverride(polygonData, polygon);
                var tintIndex = metadataResolver.getTintIndex(level, pos, state, stack, polygonData);
                if (!tiles.isEmpty()) {
                    bakeTiles(polygon.getVertices(), tiles, direction, shade, tintIndex, isCulled, baker, builder);
                    continue;
                }

                var material = metadataResolver.getMaterial(level, pos, state, stack, polygonData);
                var texture = material.sprite();
                baker.setSprite(material);
                baker.setTintIndex(tintIndex);
                baker.setDirection(direction);
                baker.setShadeOverride(shade);
                for (int i = polygon.getVertexCount() - 4; i < polygon.getVertexCount(); i++) {
                    var vertex = polygon.getVertex(Math.max(0, i));
                    addVertex(baker, vertex, texture.getU((float) vertex.getU()), texture.getV((float) vertex.getV()));
                }
                builder.addQuad(baker.bakeQuad(), isCulled);
            }
        }
    }

    private static void bakeTiles(List<IVertex> vertices, List<TextureTile> tiles, Direction direction,
                                  @Nullable Direction shade, int tintIndex, boolean culled,
                                  QuadBakingVertexConsumer baker, BakedQuadContainer.Builder builder) {
        if (tiles.size() > 1 && TextureClipper.needsDiagonal(vertices)) {
            bakeTiles(vertices.subList(0, 3), tiles, direction, shade, tintIndex, culled, baker, builder);
            var second = List.of(vertices.get(0), vertices.get(2), vertices.get(3));
            bakeTiles(second, tiles, direction, shade, tintIndex, culled, baker, builder);
            return;
        }
        for (var tile : tiles) {
            var clipped = tile.clip(vertices);
            var material = tile.material();
            // A clipped polygon can span several quads.
            for (int i = 1; i + 1 < clipped.size(); i += 2) {
                baker.setSprite(material.sprite(), material.layer(), material.itemRenderType(),
                        material.itemGlintRenderType(), material.itemGlintSpecialRenderType());
                baker.setTintIndex(tintIndex);
                baker.setLightEmission(material.lightEmission());
                baker.setAmbientOcclusion(material.ambientOcclusion());
                baker.setDirection(direction);
                baker.setShadeOverride(shade);
                int count = Math.min(3, clipped.size() - i);
                for (int j = count - 4; j < count; j++) {
                    var vertex = clipped.get(j < 0 ? 0 : i + j);
                    long uv = tile.uv(vertex);
                    addVertex(baker, vertex, UVPair.unpackU(uv), UVPair.unpackV(uv));
                }
                builder.addQuad(baker.bakeQuad(), culled);
            }
        }
    }

    private static void addVertex(QuadBakingVertexConsumer baker, IVertex vertex, float u, float v) {
        baker.addVertex((float) vertex.getX(), (float) vertex.getY(), (float) vertex.getZ())
                .setColor(-1)
                .setNormal((float) vertex.getNormalX(), (float) vertex.getNormalY(), (float) vertex.getNormalZ())
                .setUv(u, v);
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
