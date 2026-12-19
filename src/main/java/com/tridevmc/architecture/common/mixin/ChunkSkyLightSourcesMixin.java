package com.tridevmc.architecture.common.mixin;

import com.tridevmc.architecture.common.block.ShapeLightTraits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSkyLightSources.class)
public abstract class ChunkSkyLightSourcesMixin {
    @Shadow
    @Final
    private int minY;
    @Shadow
    @Final
    private BlockPos.MutableBlockPos mutablePos1;
    @Shadow
    @Final
    private BlockPos.MutableBlockPos mutablePos2;

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, index = 1)
    private BlockGetter architecturecraft$wrapLevel(BlockGetter level) {
        return ShapeLightTraits.wrapStateReadingGetter(level);
    }

    @Inject(method = "findLowestSourceY", at = @At("HEAD"), cancellable = true)
    private void architecturecraft$findLowestSourceY(ChunkAccess chunk, int topSectionIndex, int x, int z,
                                                     CallbackInfoReturnable<Integer> cir) {
        int topY = SectionPos.sectionToBlockCoord(
                chunk.getSectionYFromSectionIndex(topSectionIndex) + 1);
        BlockPos.MutableBlockPos topPos = this.mutablePos1.set(x, topY, z);
        BlockPos.MutableBlockPos bottomPos = this.mutablePos2.setWithOffset(topPos, Direction.DOWN);
        BlockState topState = Blocks.AIR.defaultBlockState();
        int worldX = chunk.getPos().getMinBlockX() + x;
        int worldZ = chunk.getPos().getMinBlockZ() + z;

        for (int sectionIndex = topSectionIndex; sectionIndex >= 0; sectionIndex--) {
            LevelChunkSection section = chunk.getSection(sectionIndex);
            if (section.hasOnlyAir()) {
                topState = Blocks.AIR.defaultBlockState();
                int sectionY = chunk.getSectionYFromSectionIndex(sectionIndex);
                topPos.setY(SectionPos.sectionToBlockCoord(sectionY));
                bottomPos.setY(topPos.getY() - 1);
            } else {
                int sectionBaseY = SectionPos.sectionToBlockCoord(
                        chunk.getSectionYFromSectionIndex(sectionIndex));
                for (int y = 15; y >= 0; y--) {
                    BlockState bottomState = ShapeLightTraits.wrapWorldState(
                            section.getBlockState(x, y, z),
                            chunk,
                            worldX,
                            sectionBaseY + y,
                            worldZ
                    );
                    if (architecturecraft$isEdgeOccluded(topState, bottomState)) {
                        cir.setReturnValue(topPos.getY());
                        return;
                    }

                    topState = bottomState;
                    topPos.set(bottomPos);
                    bottomPos.move(Direction.DOWN);
                }
            }
        }

        cir.setReturnValue(this.minY);
    }

    private static boolean architecturecraft$isEdgeOccluded(BlockState topState,
                                                           BlockState bottomState) {
        if (bottomState.getLightDampening() != 0) {
            return true;
        }
        VoxelShape topShape = LightEngine.getOcclusionShape(topState, Direction.DOWN);
        VoxelShape bottomShape = LightEngine.getOcclusionShape(bottomState, Direction.UP);
        return Shapes.faceShapeOccludes(topShape, bottomShape);
    }
}
