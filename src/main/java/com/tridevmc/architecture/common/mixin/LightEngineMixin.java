package com.tridevmc.architecture.common.mixin;

import com.tridevmc.architecture.common.block.ShapeLightTraits;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightEngine.class)
public abstract class LightEngineMixin {
    @Shadow
    protected abstract LightChunk getChunk(int chunkX, int chunkZ);

    @Inject(method = "getState", at = @At("RETURN"), cancellable = true)
    private void architecturecraft$wrapShapeState(BlockPos pos,
                                                  CallbackInfoReturnable<BlockState> cir) {
        BlockState state = cir.getReturnValue();
        if (!(state instanceof BlockStateShape)) {
            return;
        }
        LightChunk chunk = this.getChunk(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())
        );
        cir.setReturnValue(ShapeLightTraits.wrapWorldState(state, chunk, pos));
    }
}
