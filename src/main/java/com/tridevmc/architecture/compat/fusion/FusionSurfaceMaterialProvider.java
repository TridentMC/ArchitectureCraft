package com.tridevmc.architecture.compat.fusion;

import com.tridevmc.architecture.client.render.model.baked.IArchitectureBakedModel;
import com.tridevmc.architecture.client.render.surface.SurfaceMaterialProvider;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SurfaceMaterials;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;

/**
 * Singleton provider that samples Fusion's position-sensitive block state models through a
 * virtual view presenting neighboring shapes as their stored material block states.
 */
final class FusionSurfaceMaterialProvider implements SurfaceMaterialProvider {

    static final FusionSurfaceMaterialProvider INSTANCE = new FusionSurfaceMaterialProvider();

    private static final String FUSION_PACKAGE = "com.supermartijn642.fusion.";
    private static final Direction[] DIRECTIONS = Direction.values();

    private FusionSurfaceMaterialProvider() {
    }

    @Override
    public boolean handles(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState) {
        if (materialState == null || materialState.isAir()) {
            return false;
        }
        BlockStateModel model = modelFor(materialState);
        return model != null && model.getClass().getName().startsWith(FUSION_PACKAGE);
    }

    @Override
    @Nullable
    public Map<Direction, Material.Baked> resolve(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState) {
        if (!(level instanceof BlockAndTintGetter tintLevel) || materialState == null || materialState.isAir()) {
            return null;
        }
        BlockStateModel model = modelFor(materialState);
        if (model == null || model instanceof IArchitectureBakedModel) {
            return null;
        }
        BlockAndTintGetter overlay = new MaterialOverlayLevel(tintLevel, pos, materialState);
        var parts = new ArrayList<BlockStateModelPart>(1);
        model.collectParts(overlay, pos, materialState, RandomSource.create(pos.asLong()), parts);
        var faces = new EnumMap<Direction, Material.Baked>(Direction.class);
        for (BlockStateModelPart part : parts) {
            for (Direction direction : DIRECTIONS) {
                if (faces.containsKey(direction)) {
                    continue;
                }
                var quads = part.getQuads(direction);
                if (quads.isEmpty()) {
                    continue;
                }
                var materialInfo = quads.getFirst().materialInfo();
                if (materialInfo.sprite() == null) {
                    continue;
                }
                faces.put(direction, new Material.Baked(materialInfo.sprite(), materialInfo.layer().translucent()));
            }
        }
        return faces.isEmpty() ? null : faces;
    }

    @Nullable
    private static BlockStateModel modelFor(BlockState state) {
        BlockStateModelSet modelSet = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (modelSet == null) {
            return null;
        }
        return modelSet.get(state);
    }

    /**
     * A BlockAndTintGetter view that substitutes the shape's material block state at the shape
     * position and neighboring shape positions, and delegates everything else to the real view.
     */
    private static final class MaterialOverlayLevel implements BlockAndTintGetter {

        private final BlockAndTintGetter delegate;
        private final BlockPos pos;
        private final BlockState materialState;

        private MaterialOverlayLevel(BlockAndTintGetter delegate, BlockPos pos, BlockState materialState) {
            this.delegate = delegate;
            this.pos = pos;
            this.materialState = materialState;
        }

        @Override
        public BlockState getBlockState(BlockPos queryPos) {
            if (queryPos.equals(this.pos)) {
                return this.materialState;
            }
            BlockState real = this.delegate.getBlockState(queryPos);
            if (real instanceof BlockStateShape) {
                BlockState material = shapeMaterialAt(this.delegate, queryPos);
                if (material != null) {
                    return material;
                }
            }
            return real;
        }

        @Nullable
        private static BlockState shapeMaterialAt(BlockAndTintGetter level, BlockPos pos) {
            SurfaceMaterials materials = level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
            if (materials == null && !(level instanceof RenderSectionRegion)) {
                BlockEntityShape entity = BlockEntityShape.getAt(level, pos);
                if (entity != null) {
                    materials = entity.getModelData().get(BlockEntityShape.SURFACE_MATERIALS);
                }
            }
            return materials == null ? null : materials.safeBase();
        }

        @Override
        public FluidState getFluidState(BlockPos queryPos) {
            return this.delegate.getFluidState(queryPos);
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos queryPos) {
            return this.delegate.getBlockEntity(queryPos);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return this.delegate.getLightEngine();
        }

        @Override
        public int getHeight() {
            return this.delegate.getHeight();
        }

        @Override
        public int getMinY() {
            return this.delegate.getMinY();
        }

        @Override
        public CardinalLighting cardinalLighting() {
            return this.delegate.cardinalLighting();
        }

        @Override
        public int getBlockTint(BlockPos queryPos, ColorResolver resolver) {
            return this.delegate.getBlockTint(queryPos, resolver);
        }

    }

}
