package com.tridevmc.architecture.client.render.model.impl;

import com.tridevmc.architecture.client.render.IShapeRenderView;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SurfaceMaterials;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

record ShapeMaterialView(BlockAndTintGetter level, BlockPos origin, BlockState material,
                         Map<BlockPos, BlockState> neighbors) implements IShapeRenderView {
    static @Nullable SurfaceMaterials materialsAt(BlockGetter level, BlockPos pos) {
        var materials = level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
        if (materials == null && !(level instanceof RenderSectionRegion)) {
            var entity = BlockEntityShape.getAt(level, pos);
            if (entity != null) {
                return entity.getModelData().get(BlockEntityShape.SURFACE_MATERIALS);
            }
        }
        return materials;
    }

    // The shape supplies the geometry, so panes and slabs need a full texture.
    static BlockState fullBlock(BlockState state) {
        if (state.is(Blocks.GLASS_PANE)) {
            return Blocks.GLASS.defaultBlockState();
        }
        if (state.getBlock() instanceof StainedGlassPaneBlock pane
                && state.is(Blocks.STAINED_GLASS_PANE.pick(pane.getColor()))) {
            return Blocks.STAINED_GLASS.pick(pane.getColor()).defaultBlockState();
        }
        if (state.getBlock() instanceof SlabBlock) {
            return state.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        }
        return state;
    }

    static BlockState materialAt(BlockGetter level, BlockPos pos, BlockState state, boolean secondary) {
        if (!(state instanceof BlockStateShape)) return state;
        var materials = materialsAt(level, pos);
        if (materials == null) return Blocks.AIR.defaultBlockState();
        return fullBlock(secondary ? materials.safeSecondary() : materials.safeBase());
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return this.origin.equals(pos) ? this.material : this.neighbors.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    private boolean exposesEntity(BlockPos pos) {
        var state = this.neighbors.get(pos);
        return state != null && state == this.level.getBlockState(pos);
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return this.exposesEntity(pos) ? this.level.getBlockEntity(pos) : null;
    }

    @Override
    public ModelData getModelData(BlockPos pos) {
        return this.exposesEntity(pos) ? this.level.getModelData(pos) : ModelData.EMPTY;
    }
}
