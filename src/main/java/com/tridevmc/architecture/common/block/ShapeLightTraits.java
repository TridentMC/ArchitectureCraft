package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/**
 * Thread-safe, position-indexed material traits for shape blocks.
 * The data lives on the chunk beside the block entity and is never part of the block state definition.
 */
public final class ShapeLightTraits {
    private ShapeLightTraits() {
    }

    private static IShapeLightChunk traitChunk(ChunkAccess chunk) {
        ChunkAccess current = chunk;
        while (current instanceof ImposterProtoChunk imposter) {
            current = imposter.getWrapped();
        }
        return (IShapeLightChunk) current;
    }

    public static boolean setOccluder(Level level, BlockPos pos, boolean occludes) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        ChunkAccess chunk = level.getChunkAt(pos);
        boolean previous = traitChunk(chunk).architecturecraft$setShapeLightOccluder(pos.asLong(), occludes);
        return previous != occludes;
    }

    public static boolean removeOccluder(Level level, BlockPos pos) {
        return setOccluder(level, pos, false);
    }

    public static void refreshLight(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        ChunkAccess chunk = level.getChunkAt(pos);
        chunk.getSkyLightSources().update(chunk, pos.getX() & 15, pos.getY(), pos.getZ() & 15);
        level.getChunkSource().getLightEngine().checkBlock(pos);
    }

    public static void scheduleLightRefresh(Level level, BlockPos pos) {
        BlockPos immutable = pos.immutable();
        Runnable task = () -> {
            if (level.hasChunkAt(immutable)) {
                refreshLight(level, immutable);
            }
        };
        if (level instanceof ServerLevel server) {
            server.getServer().execute(task);
        } else {
            ArchitectureMod.PROXY.execute(task);
        }
    }

    public static boolean isOccluder(@Nullable LightChunk chunk, long pos) {
        if (!(chunk instanceof ChunkAccess access)) {
            return false;
        }
        return traitChunk(access).architecturecraft$isShapeLightOccluder(pos);
    }

    public static BlockState wrapWorldState(BlockState state, @Nullable LightChunk chunk, BlockPos worldPos) {
        if (!(state instanceof BlockStateShape shapeState)
                || !(chunk instanceof ChunkAccess access)) {
            return state;
        }
        boolean occludes = traitChunk(access).architecturecraft$isShapeLightOccluder(worldPos.asLong());
        return shapeState.getLightView(occludes);
    }

    public static BlockState wrapWorldState(BlockState state, ChunkAccess chunk,
                                            int worldX, int worldY, int worldZ) {
        if (!(state instanceof BlockStateShape shapeState)) {
            return state;
        }
        long key = BlockPos.asLong(worldX, worldY, worldZ);
        boolean occludes = traitChunk(chunk).architecturecraft$isShapeLightOccluder(key);
        return shapeState.getLightView(occludes);
    }

    public static BlockGetter wrapStateReadingGetter(BlockGetter level) {
        return level instanceof ShapeLightBlockGetter ? level : new ShapeLightBlockGetter(level);
    }

    // ChunkSkyLightSources reads from chunk-local x/z coordinates while iterating sections.
    private static BlockState wrapGetterState(BlockState state, BlockGetter delegate, BlockPos localPos) {
        if (!(state instanceof BlockStateShape shapeState)) {
            return state;
        }
        if (delegate instanceof ChunkAccess chunk) {
            ChunkPos chunkPos = chunk.getPos();
            int worldX = chunkPos.getMinBlockX() + (localPos.getX() & 15);
            int worldZ = chunkPos.getMinBlockZ() + (localPos.getZ() & 15);
            long key = BlockPos.asLong(worldX, localPos.getY(), worldZ);
            boolean occludes = traitChunk(chunk).architecturecraft$isShapeLightOccluder(key);
            return shapeState.getLightView(occludes);
        }
        if (delegate instanceof Level level) {
            if (!level.hasChunkAt(localPos)) {
                return shapeState.getLightView(false);
            }
            ChunkAccess chunk = level.getChunkAt(localPos);
            boolean occludes = traitChunk(chunk).architecturecraft$isShapeLightOccluder(localPos.asLong());
            return shapeState.getLightView(occludes);
        }
        return shapeState.getLightView(false);
    }

    public static boolean materialOccludes(BlockState material) {
        return material.canOcclude();
    }

    public static boolean materialOccludesAt(BlockGetter level, BlockPos pos) {
        var materials = level.getModelData(pos).get(BlockEntityShape.SURFACE_MATERIALS);
        if (materials != null) {
            return materials.canOcclude();
        }
        BlockEntityShape shape = BlockEntityShape.getAt(level, pos);
        if (shape != null) {
            return shape.getEffectiveBaseMaterialState().canOcclude()
                    && shape.getEffectiveSecondaryMaterialState().canOcclude();
        }
        return true;
    }

    private static final class ShapeLightBlockGetter implements BlockGetter {
        private final BlockGetter delegate;

        private ShapeLightBlockGetter(BlockGetter delegate) {
            this.delegate = delegate;
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return this.delegate.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return ShapeLightTraits.wrapGetterState(this.delegate.getBlockState(pos), this.delegate, pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return this.delegate.getFluidState(pos);
        }

        @Override
        public int getHeight() {
            return this.delegate.getHeight();
        }

        @Override
        public int getMinY() {
            return this.delegate.getMinY();
        }
    }
}
