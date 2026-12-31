package com.tridevmc.architecture.client.render.model.impl;

import com.google.common.collect.Maps;
import com.tridevmc.architecture.client.render.ShapeSectionRenderer;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainer;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMesh;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMeshCached;
import com.tridevmc.architecture.client.render.model.baked.IBakedQuadContainer;
import com.tridevmc.architecture.client.render.model.baked.TextureProjection;
import com.tridevmc.architecture.client.render.model.baked.TextureTile;
import com.tridevmc.architecture.client.render.model.impl.ShapeTextures.Surface;
import com.tridevmc.architecture.client.render.model.impl.TextureSeams.EnumLayer;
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
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.List;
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

    private record ShapeMaterials(Surface base, Surface secondary) implements IQuadMetadataResolver<PolygonData> {
        private Surface surface(PolygonData data) {
            return data.textureIndex() == 0 ? this.base : this.secondary;
        }

        @Override
        public Material.Baked getMaterial(PolygonData data) {
            return this.surface(data).material();
        }

        @Override
        public TextureProjection getTextureProjection() {
            return new TextureProjection(this.base.wraps(), this.secondary.wraps());
        }

        @Override
        public List<TextureTile> getTextureTiles(PolygonData data, IPolygon<?> polygon) {
            return this.surface(data).tiles(polygon);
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
        var materials = ShapeMaterialView.materialsAt(level, pos);
        // The breaking overlay submits parts with the empty getter and origin pos, where no block entity is reachable.
        if (materials == null && level != BlockAndTintGetter.EMPTY) {
            return NO_QUADS;
        }
        if (resolver == METADATA_RESOLVER) {
            var surfaces = materials == null ? SurfaceMaterials.DEFAULT : materials;
            var textures = ShapeTextures.INSTANCE;
            if (surfaces.isUniform()) {
                var base = textures.resolve(level, pos, state, surfaces.safeBase(), EnumLayer.ALL);
                resolver = new ShapeMaterials(base, base);
            } else {
                var base = textures.resolve(level, pos, state, surfaces.safeBase(), EnumLayer.BASE);
                var secondary = textures.resolve(level, pos, state, surfaces.safeSecondary(), EnumLayer.SECONDARY);
                resolver = new ShapeMaterials(base, secondary);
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
        if (!ShapeSectionRenderer.isChunkRegion(level)) {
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
            var material = new Surface(getMaterialForState(ItemShape.getStateFromStack(stack)));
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
