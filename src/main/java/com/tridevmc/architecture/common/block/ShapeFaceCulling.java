package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SurfaceMaterials;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

public final class ShapeFaceCulling {
    private ShapeFaceCulling() {
    }

    static boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state,
                                     BlockState neighbor, Direction towardNeighbor) {
        var occluder = materials(level, pos, state);
        if (occluder == null) {
            return false;
        }
        var neighborPos = pos.relative(towardNeighbor);
        var neighborSide = towardNeighbor.getOpposite();
        if (!occluder.canOcclude()
                && !skipMaterialFace(materials(level, neighborPos, neighbor), occluder, neighborSide)) {
            return false;
        }
        return coversFace(level, pos, state, neighborPos, neighbor, towardNeighbor, occluder.canOcclude());
    }

    public static boolean hidesShapeFace(BlockGetter level, BlockPos pos, BlockStateShape state,
                                         @Nullable SurfaceMaterials rendered, Direction side) {
        if (rendered == null || !rendered.isUniform()) {
            return false;
        }
        var neighborPos = pos.relative(side);
        var neighbor = level.getBlockState(neighborPos);
        if (neighbor instanceof BlockStateShape || !rendered.base().skipRendering(neighbor, side)) {
            return false;
        }
        // Vanilla applies opaque neighbour culling and the shape-neighbour hook itself.
        return coversFace(level, neighborPos, neighbor, pos, state, side.getOpposite(), false);
    }

    private static boolean skipMaterialFace(@Nullable SurfaceMaterials rendered, @Nullable SurfaceMaterials neighbor,
                                            Direction side) {
        return rendered != null && neighbor != null && rendered.isUniform() && neighbor.isUniform()
                && rendered.base().skipRendering(neighbor.base(), side);
    }

    private static @Nullable SurfaceMaterials materials(BlockGetter level, BlockPos pos, BlockState state) {
        if (state instanceof BlockStateShape) {
            return level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
        }
        return new SurfaceMaterials(state, state);
    }

    private static boolean coversFace(BlockGetter level, BlockPos occluderPos, BlockState occluder,
                                      BlockPos renderedPos, BlockState rendered, Direction towardRendered,
                                      boolean opaque) {
        var cover = occluder.getShape(level, occluderPos).getFaceShape(towardRendered);
        if (cover.isEmpty()) {
            return false;
        }
        if (opaque && Shapes.equal(cover, Shapes.block())) {
            return true;
        }
        var renderedSide = towardRendered.getOpposite();
        var face = rendered.getFaceOcclusionShape(renderedSide);
        if (face.isEmpty()) {
            face = rendered.getShape(level, renderedPos).getFaceShape(renderedSide);
        }
        return !face.isEmpty() && !Shapes.joinIsNotEmpty(face, cover, BooleanOp.ONLY_FIRST);
    }
}
