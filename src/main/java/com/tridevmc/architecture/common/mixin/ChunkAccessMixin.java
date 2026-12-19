package com.tridevmc.architecture.common.mixin;

import com.tridevmc.architecture.common.block.IShapeLightChunk;
import com.tridevmc.architecture.common.block.ShapeLightTraits;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin implements IShapeLightChunk {
    @Unique
    private volatile ConcurrentHashMap<Long, Boolean> architecturecraft$shapeLightOccluders;

    @Unique
    private ConcurrentHashMap<Long, Boolean> architecturecraft$getShapeLightOccluders() {
        ConcurrentHashMap<Long, Boolean> map = this.architecturecraft$shapeLightOccluders;
        if (map == null) {
            synchronized (this) {
                map = this.architecturecraft$shapeLightOccluders;
                if (map == null) {
                    map = new ConcurrentHashMap<>();
                    this.architecturecraft$shapeLightOccluders = map;
                }
            }
        }
        return map;
    }

    @Override
    public boolean architecturecraft$isShapeLightOccluder(long pos) {
        ConcurrentHashMap<Long, Boolean> map = this.architecturecraft$shapeLightOccluders;
        return map != null && map.getOrDefault(pos, false);
    }

    @Override
    public boolean architecturecraft$setShapeLightOccluder(long pos, boolean occludes) {
        ConcurrentHashMap<Long, Boolean> map = this.architecturecraft$getShapeLightOccluders();
        boolean previous = map.getOrDefault(pos, false);
        if (occludes) {
            map.put(pos, Boolean.TRUE);
        } else {
            map.remove(pos);
        }
        return previous;
    }

    @Inject(method = "findBlockLightSources", at = @At("HEAD"), cancellable = true)
    private void architecturecraft$findBlockLightSources(BiConsumer<BlockPos, BlockState> consumer,
                                                       CallbackInfo ci) {
        ci.cancel();
        ChunkAccess self = (ChunkAccess) (Object) this;
        self.findBlocks(
                state -> state.hasDynamicLightEmission()
                        || state.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) != 0,
                (state, pos) -> state.getLightEmission(self, pos) != 0,
                (pos, state) -> consumer.accept(pos, ShapeLightTraits.wrapWorldState(state, self, pos))
        );
    }
}
