package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.tridevmc.architecture.client.render.model.resolver.IQuadMetadataResolver;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.IPolygonData;
import org.jetbrains.annotations.Nullable;


/**
 * An extension of {@link BakedQuadContainerProviderMesh} that caches the quad containers it generates.
 *
 * @param <I> The type of the part ID.
 * @param <D> The type of the polygon data.
 */
public class BakedQuadContainerProviderMeshCached<I, D extends IPolygonData<D>> extends BakedQuadContainerProviderMesh<I, D> {

    private final Cache<Key<I, D>, IBakedQuadContainer> cache = CacheBuilder.newBuilder()
            .concurrencyLevel(1)
            .maximumWeight(4096)
            .<Key<I, D>, IBakedQuadContainer>weigher((key, quads) -> Math.max(16, quads.allQuads().size()))
            .build();

    private record Key<I, D>(@Nullable I part, IQuadMetadataResolver<D> resolver, ITrans3Immutable transform) {}

    public BakedQuadContainerProviderMeshCached(IMesh<I, D> mesh) {
        super(mesh);
    }

    @Override
    public IBakedQuadContainer getQuads(@Nullable I partId, IQuadMetadataResolver<D> metadataResolver, ITrans3 transform, boolean forceRebuild) {
        var key = new Key<>(partId, metadataResolver, transform.asImmutable());
        if (!forceRebuild) {
            var cached = this.cache.getIfPresent(key);
            if (cached != null) {
                return cached;
            }
        }
        var baked = super.getQuads(partId, metadataResolver, key.transform(), forceRebuild);
        this.cache.put(key, baked);
        return baked;
    }

}
