package com.tridevmc.architecture.client.render;

import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;

public enum ShapeBreakParticles implements IClientBlockExtensions {
    INSTANCE;

    @Override
    public boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine manager) {
        if (!state.shouldSpawnTerrainParticles()) {
            return true;
        }
        if (!(level instanceof ClientLevel client)) {
            return false;
        }
        var shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return true;
        }

        // Use one grid for the whole shape so voxel subdivisions cannot multiply the burst.
        var bounds = shape.bounds();
        var boxes = shape.toAabbs();
        int countX = sampleCount(bounds.getXsize());
        int countY = sampleCount(bounds.getYsize());
        int countZ = sampleCount(bounds.getZsize());
        double stepX = bounds.getXsize() / countX;
        double stepY = bounds.getYsize() / countY;
        double stepZ = bounds.getZsize() / countZ;
        for (int x = 0; x < countX; x++) {
            for (int y = 0; y < countY; y++) {
                for (int z = 0; z < countZ; z++) {
                    var cell = new AABB(bounds.minX + x * stepX, bounds.minY + y * stepY,
                            bounds.minZ + z * stepZ, bounds.minX + (x + 1) * stepX,
                            bounds.minY + (y + 1) * stepY, bounds.minZ + (z + 1) * stepZ);
                    for (var box : boxes) {
                        if (box.intersects(cell)) {
                            var point = box.intersect(cell).getCenter();
                            manager.add(new TerrainParticle(client, pos.getX() + point.x(),
                                    pos.getY() + point.y(), pos.getZ() + point.z(),
                                    (x + 0.5) / countX - 0.5, (y + 0.5) / countY - 0.5,
                                    (z + 0.5) / countZ - 0.5, state, pos).updateSprite(state, pos));
                            break;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static int sampleCount(double size) {
        return Mth.clamp(Mth.ceil(size / 0.25), 2, 4);
    }

    @Override
    public boolean playHitSound(BlockState state, Level level, BlockPos pos, Direction face, SoundManager soundManager) {
        var soundType = materialSoundType(level, pos);
        if (soundType == null) {
            return false;
        }
        soundManager.play(new SimpleSoundInstance(
                soundType.getHitSound(),
                SoundSource.BLOCKS,
                (soundType.getVolume() + 1.0F) / 8.0F,
                soundType.getPitch() * 0.5F,
                SoundInstance.createUnseededRandom(),
                pos
        ));
        return true;
    }

    @Override
    public boolean playBreakSound(BlockState state, Level level, BlockPos pos) {
        var soundType = materialSoundType(level, pos);
        if (soundType == null) {
            return false;
        }
        level.playLocalSound(pos, soundType.getBreakSound(), SoundSource.BLOCKS,
                (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F, false);
        return true;
    }

    private static SoundType materialSoundType(Level level, BlockPos pos) {
        var blockEntity = BlockEntityShape.getAt(level, pos);
        return blockEntity == null ? null : blockEntity.getEffectiveSoundType(level, pos, null);
    }
}
