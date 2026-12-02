package com.tridevmc.architecture.client.render.model.impl;

import com.google.common.collect.Maps;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainer;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMesh;
import com.tridevmc.architecture.client.render.model.baked.BakedQuadContainerProviderMeshCached;
import com.tridevmc.architecture.client.render.model.baked.IBakedQuadContainer;
import com.tridevmc.architecture.client.render.model.resolver.IModelResolver;
import com.tridevmc.architecture.client.render.model.resolver.IQuadMetadataResolver;
import com.tridevmc.architecture.client.render.model.resolver.functional.FunctionalQuadMetadataResolver;
import com.tridevmc.architecture.common.block.BlockWindow;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.ShapeMeshes;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Objects;

public class ModelResolverShapeGeneric implements IModelResolver<PolygonData> {

    private static final Map<BlockState, Material.Baked> MATERIAL_CACHE = Maps.newConcurrentMap();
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
                (stack, metadata) -> {
                    // Pull the shape and material states from the item stack, no secondary states are on the items. They get applied with cladding instead.
                    var shape = ItemShape.getShapeFromStack(stack);
                    var material = ItemShape.getStateFromStack(stack);
                    Objects.requireNonNull(shape, "Shape was null when resolving item texture.");
                    return getMaterialForState(material);
                }
        ).tintIndexResolver(
                d -> -1
        ).build();
    }

    private final BakedQuadContainerProviderMesh<String, PolygonData> mesh;
    private final EnumShape shape;

    public ModelResolverShapeGeneric(EnumShape shape) {
        this.shape = shape;
        this.mesh = new BakedQuadContainerProviderMeshCached<>(ShapeMeshes.getMesh(shape));
    }

    private static Material.Baked getMaterialForState(BlockState state) {
        return MATERIAL_CACHE.computeIfAbsent(state, ModelResolverShapeGeneric::calculateMaterialForState);
    }

    private static Material.Baked calculateMaterialForState(BlockState state) {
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
        if (state instanceof BlockStateShape shapeState && state.getBlock() instanceof BlockWindow window) {
            var builder = new BakedQuadContainer.Builder();
            for (var part : window.getMeshPartsForState(level, pos, shapeState)) {
                append(builder, mesh.getQuads(part.getId(), level, pos, state, resolver, transform));
            }
            return builder.build();
        }
        return mesh.getQuads(null, level, pos, state, resolver, transform);
    }

    @Override
    public IBakedQuadContainer getQuads(ItemStack stack, IQuadMetadataResolver<PolygonData> resolver, ITrans3 transform) {
        if (BlockWindow.supports(this.shape)) {
            var builder = new BakedQuadContainer.Builder();
            for (var name : BlockWindow.frameParts(this.shape)) {
                append(builder, mesh.getQuads(name, stack, resolver, transform));
            }
            return builder.build();
        }
        return mesh.getQuads(null, stack, resolver, transform);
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
