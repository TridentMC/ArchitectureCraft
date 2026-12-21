package com.tridevmc.architecture.client.render.model.impl;

import com.google.common.collect.Maps;
import com.tridevmc.architecture.client.render.surface.ShapeSurfaceMaterials;
import com.tridevmc.architecture.client.render.surface.SurfaceMaterialProvider;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainer;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMesh;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMeshCached;
import com.tridevmc.architecture.client.render.model.baked.IBakedQuadContainer;
import com.tridevmc.architecture.client.render.model.resolver.IModelResolver;
import com.tridevmc.architecture.client.render.model.resolver.IQuadMetadataResolver;
import com.tridevmc.architecture.client.render.model.resolver.functional.FunctionalQuadMetadataResolver;
import com.tridevmc.architecture.common.block.BlockRoof;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockWindow;
import com.tridevmc.architecture.common.block.ShapeFaceCulling;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SurfaceMaterials;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.ShapeMeshes;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

public class ModelResolverShapeGeneric implements IModelResolver<PolygonData> {

    private static final IBakedQuadContainer NO_QUADS = new BakedQuadContainer.Builder().build();
    private static final Map<String, BakedQuadContainerProviderMesh<String, PolygonData>> PART_MODELS = Maps.newConcurrentMap();
    private static final IQuadMetadataResolver<PolygonData> METADATA_RESOLVER;

    static {
        var builder = FunctionalQuadMetadataResolver.<PolygonData>builder();
        METADATA_RESOLVER = builder.materialResolver(
                d -> getMaterialForState(Blocks.OAK_PLANKS.defaultBlockState())
        ).blockMaterialResolver(
                (level, pos, state, metadata) -> {
                    // Get the tile entity so we can pull in the material states.
                    var shapeBe = BlockEntityShape.getAt(level, pos);
                    Objects.requireNonNull(shapeBe, "Shape tile entity was null when resolving block texture.");
                    return getMaterialForState(shapeBe.getMaterialStateForIndex(metadata.textureIndex()));
                }
        ).itemMaterialResolver(
                // Shapes and cladding items have a single material. Secondary materials are applied after placement.
                (stack, metadata) -> getMaterialForState(ItemShape.getStateFromStack(stack))
        ).tintIndexResolver(
                d -> -1
        ).build();
    }

    private record ShapeMaterials(Material.Baked base, Material.Baked secondary)
            implements IQuadMetadataResolver<PolygonData> {
        @Override
        public Material.Baked getMaterial(PolygonData data) {
            return data.textureIndex() == 0 ? this.base : this.secondary;
        }

        @Override
        public int getTintIndex(PolygonData data) {
            return -1;
        }
    }

    private static final class ConnectedShapeMaterials implements IQuadMetadataResolver<PolygonData> {
        private final SurfaceMaterialProvider provider;
        private final BlockGetter level;
        private final BlockPos pos;
        private final BlockStateShape shapeState;
        private final BlockState baseState;
        private final BlockState secondaryState;
        private final Material.Baked baseFallback;
        private final Material.Baked secondaryFallback;
        private final Map<BlockState, Map<Direction, Material.Baked>> resolved = new IdentityHashMap<>();

        private ConnectedShapeMaterials(SurfaceMaterialProvider provider, BlockGetter level, BlockPos pos,
                                        BlockStateShape shapeState, BlockState baseState, BlockState secondaryState,
                                        Material.Baked baseFallback, Material.Baked secondaryFallback) {
            this.provider = provider;
            this.level = level;
            this.pos = pos;
            this.shapeState = shapeState;
            this.baseState = baseState;
            this.secondaryState = secondaryState;
            this.baseFallback = baseFallback;
            this.secondaryFallback = secondaryFallback;
        }

        @Override
        public Material.Baked getMaterial(BlockGetter level, BlockPos pos, BlockState state, PolygonData data) {
            boolean base = data.textureIndex() == 0;
            BlockState surfaceState = base ? this.baseState : this.secondaryState;
            Material.Baked fallback = base ? this.baseFallback : this.secondaryFallback;
            Map<Direction, Material.Baked> faces;
            if (this.resolved.containsKey(surfaceState)) {
                faces = this.resolved.get(surfaceState);
            } else {
                faces = this.provider.resolve(this.level, this.pos, this.shapeState, surfaceState);
                this.resolved.put(surfaceState, faces);
            }
            if (faces != null) {
                Material.Baked faceMaterial = faces.get(data.face().toDirection());
                if (faceMaterial != null) {
                    return faceMaterial;
                }
            }
            return fallback;
        }

        @Override
        public Material.Baked getMaterial(PolygonData data) {
            return data.textureIndex() == 0 ? this.baseFallback : this.secondaryFallback;
        }

        @Override
        public int getTintIndex(PolygonData data) {
            return -1;
        }
    }

    private final BakedQuadContainerProviderMesh<String, PolygonData> mesh;
    private final Map<EnumShape, BakedQuadContainerProviderMesh<String, PolygonData>> variantMeshes =
            Maps.newConcurrentMap();
    private final EnumShape shape;

    public ModelResolverShapeGeneric(EnumShape shape) {
        this.shape = shape;
        this.mesh = new BakedQuadContainerProviderMeshCached<>(ShapeMeshes.getMesh(shape));
    }

    static Material.Baked getMaterialForState(BlockState state) {
        if (state != null)
            return Minecraft.getInstance().getModelManager()
                    .getBlockStateModelSet().getParticleMaterial(state);
        else
            return null;
    }

    @Override
    public IQuadMetadataResolver<PolygonData> getMetadataResolver() {
        return METADATA_RESOLVER;
    }

    @Override
    public IBakedQuadContainer getQuads(BlockGetter level, BlockPos pos, BlockState state,
                                        IQuadMetadataResolver<PolygonData> resolver, ITrans3 transform) {
        var materials = level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
        if (materials == null && !(level instanceof RenderSectionRegion)) {
            var entity = BlockEntityShape.getAt(level, pos);
            if (entity != null) {
                materials = entity.getModelData().get(BlockEntityShape.SURFACE_MATERIALS);
            }
        }
        // The breaking overlay submits parts with the empty getter and origin pos, where no block entity is reachable.
        if (materials == null && level != BlockAndTintGetter.EMPTY) {
            return NO_QUADS;
        }
        if (resolver == METADATA_RESOLVER) {
            var surfaces = materials == null ? SurfaceMaterials.DEFAULT : materials;
            var base = surfaces.safeBase();
            var secondary = surfaces.safeSecondary();
            var material = getMaterialForState(base);
            var secondaryMaterial = base == secondary ? material : getMaterialForState(secondary);
            var surfaceProvider = ShapeSurfaceMaterials.provider;
            if (state instanceof BlockStateShape shapeState && surfaceProvider != SurfaceMaterialProvider.DEFAULT
                    && (surfaceProvider.handles(level, pos, shapeState, base)
                    || (base != secondary && surfaceProvider.handles(level, pos, shapeState, secondary)))) {
                resolver = new ConnectedShapeMaterials(surfaceProvider, level, pos, shapeState, base, secondary,
                        material, secondaryMaterial);
            } else {
                resolver = new ShapeMaterials(material, secondaryMaterial);
            }
        }
        if (state instanceof BlockStateShape shapeState && state.getBlock() instanceof BlockWindow window) {
            var parts = window.getMeshPartsForState(level, pos, shapeState).stream().map(part -> part.getId()).toList();
            return this.mesh.getSelectedQuads(parts, level, pos, state, resolver, transform, visibleFaces(level, pos, shapeState));
        }
        var provider = this.mesh;
        if (state instanceof BlockStateShape shapeState && state.getBlock() instanceof BlockShape<?> block) {
            var geometry = block.getGeometryShape(shapeState);
            var roof = block instanceof BlockRoof tile ? tile.sections(shapeState) : null;
            var parts = roof == null ? ShapeMeshes.getMultipartModel(block, geometry) : roof.model();
            if (parts != null) {
                provider = PART_MODELS.computeIfAbsent(parts.mesh().getName(),
                        name -> new BakedQuadContainerProviderMeshCached<>(parts.mesh()));
                return provider.getSelectedQuads(parts.parts(), level, pos, state, resolver, transform,
                        visibleFaces(level, pos, shapeState));
            }
            if (geometry != this.shape.getDefaultGeometry()) {
                provider = this.variantMeshes.computeIfAbsent(geometry,
                        variant -> new BakedQuadContainerProviderMeshCached<>(variant.getMesh()));
            }
        }
        return resolver instanceof ShapeMaterials
                ? provider.getQuads(null, resolver, transform)
                : provider.getQuads(null, level, pos, state, resolver, transform);
    }

    private static Predicate<Direction> visibleFaces(BlockGetter level, BlockPos pos, BlockStateShape state) {
        // Moving blocks and other render contexts can request faces without neighbor culling.
        if (!(level instanceof RenderSectionRegion)) {
            return direction -> true;
        }
        var materials = level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
        var visibility = new EnumMap<Direction, Boolean>(Direction.class);
        return direction -> visibility.computeIfAbsent(direction, side ->
                Block.shouldRenderFace(level, pos, state, level.getBlockState(pos.relative(side)), side)
                        && !ShapeFaceCulling.hidesShapeFace(level, pos, state, materials, side));
    }

    @Override
    public IBakedQuadContainer getQuads(ItemStack stack, IQuadMetadataResolver<PolygonData> resolver, ITrans3 transform) {
        if (resolver == METADATA_RESOLVER) {
            var material = getMaterialForState(ItemShape.getStateFromStack(stack));
            resolver = new ShapeMaterials(material, material);
        }
        if (BlockWindow.supports(this.shape)) {
            var builder = new BakedQuadContainer.Builder();
            for (var name : BlockWindow.frameParts(this.shape)) {
                append(builder, resolver instanceof ShapeMaterials
                        ? mesh.getQuads(name, resolver, transform)
                        : mesh.getQuads(name, stack, resolver, transform));
            }
            return builder.build();
        }
        return resolver instanceof ShapeMaterials
                ? mesh.getQuads(null, resolver, transform)
                : mesh.getQuads(null, stack, resolver, transform);
    }

    private static void append(BakedQuadContainer.Builder builder, IBakedQuadContainer part) {
        for (var direction : Direction.values()) {
            for (var quad : part.quadsFor(direction)) {
                builder.addForDirection(quad, direction);
            }
        }
        for (var quad : part.generalQuads()) {
            builder.addGeneralQuad(quad);
        }
    }

    @Override
    public Material.Baked getDefaultMaterial() {
        return ModelResolverShapeGeneric.getMaterialForState(Blocks.OAK_PLANKS.defaultBlockState());
    }
}
