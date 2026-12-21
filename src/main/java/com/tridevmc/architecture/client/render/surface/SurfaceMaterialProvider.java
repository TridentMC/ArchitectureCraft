package com.tridevmc.architecture.client.render.surface;

import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Singleton service that supplies world-position-dependent materials for shape surfaces,
 * such as connected textures. The default implementation is a no-op; drops replace the
 * singleton slot in {@link ShapeSurfaceMaterials}.
 */
public interface SurfaceMaterialProvider {

    /**
     * The fallback provider used when no drop replaces the slot.
     */
    SurfaceMaterialProvider DEFAULT = new SurfaceMaterialProvider() {
        @Override
        public boolean handles(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState) {
            return false;
        }

        @Override
        @Nullable
        public Map<Direction, Material.Baked> resolve(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState) {
            return null;
        }
    };

    /**
     * Returns whether this provider wants to resolve the given material state.
     *
     * @param level         the render-time block getter.
     * @param pos           the shape position.
     * @param shapeState    the shape block state.
     * @param materialState the stored material block state.
     * @return true if this provider handles the material state.
     */
    boolean handles(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState);

    /**
     * Resolves per-face materials for the material state at the given shape position.
     * Missing faces fall back to the material's default particle material.
     *
     * @param level         the render-time block getter.
     * @param pos           the shape position.
     * @param shapeState    the shape block state.
     * @param materialState the stored material block state.
     * @return the resolved face materials, or null if unavailable.
     */
    @Nullable
    Map<Direction, Material.Baked> resolve(BlockGetter level, BlockPos pos, BlockStateShape shapeState, BlockState materialState);

}
