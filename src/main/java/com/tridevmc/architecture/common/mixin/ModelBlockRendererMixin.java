package com.tridevmc.architecture.common.mixin;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.tridevmc.architecture.client.render.ShapeLighting;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/// Routes vanilla flat shape lighting through the same geometric-normal shading used by direct upload and Sodium.
@Mixin(ModelBlockRenderer.class)
public class ModelBlockRendererMixin {
    @Redirect(
            method = {"tesselateAmbientOcclusion", "tesselateFlat"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/block/BlockModelLighter;prepareQuadFlat(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;ILnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V"
            )
    )
    private void architecturecraft$prepareShapeFlat(BlockModelLighter lighter, BlockAndTintGetter level,
                                                    BlockState state, BlockPos pos, int lightCoords,
                                                    BakedQuad quad, QuadInstance output) {
        if (state instanceof BlockStateShape) {
            ShapeLighting.prepareFlat(level, state, pos, lightCoords, quad, output);
        } else {
            lighter.prepareQuadFlat(level, state, pos, lightCoords, quad, output);
        }
    }
}
