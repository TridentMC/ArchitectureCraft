package com.tridevmc.architecture.common.mixin;

import com.tridevmc.architecture.common.block.IHeightmapMaterialAccess;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Set;
import java.util.function.Predicate;

@Mixin(Heightmap.class)
public abstract class HeightmapMixin implements IHeightmapMaterialAccess {
    @Shadow
    @Final
    private ChunkAccess chunk;

    @Shadow
    @Final
    private Predicate<BlockState> isOpaque;

    @Shadow
    private int getFirstAvailable(int x, int z) {
        throw new AssertionError();
    }

    @Shadow
    private void setHeight(int x, int z, int height) {
        throw new AssertionError();
    }

    @Override
    public boolean architecturecraft$isOpaqueAt(BlockState state, BlockPos pos) {
        if (this.isOpaque.test(state)) {
            return true;
        }
        if (!(state instanceof BlockStateShape)) {
            return false;
        }
        var base = Blocks.OAK_PLANKS.defaultBlockState();
        var secondary = base;
        var blockEntity = this.chunk.getBlockEntity(pos);
        if (blockEntity instanceof BlockEntityShape shape) {
            base = shape.getEffectiveBaseMaterialState();
            secondary = shape.getEffectiveSecondaryMaterialState();
        }
        return this.isOpaque.test(base) || this.isOpaque.test(secondary);
    }

    @Override
    public int architecturecraft$getFirstAvailable(int x, int z) {
        return this.getFirstAvailable(x, z);
    }

    @Override
    public void architecturecraft$setHeight(int x, int z, int height) {
        this.setHeight(x, z, height);
    }

    @Inject(method = "primeHeightmaps", at = @At("HEAD"), cancellable = true)
    private static void architecturecraft$primeHeightmaps(ChunkAccess chunk, Set<Heightmap.Types> types, CallbackInfo ci) {
        ci.cancel();
        if (types.isEmpty()) {
            return;
        }

        var allHeightmaps = new ArrayList<Heightmap>(types.size());
        for (var type : types) {
            allHeightmaps.add(chunk.getOrCreateHeightmapUnprimed(type));
        }

        var remainingHeightmaps = new ArrayList<Heightmap>(types.size());
        int highestSectionPosition = chunk.getHighestSectionPosition() + 16;
        var pos = new BlockPos.MutableBlockPos();
        var worldPos = new BlockPos.MutableBlockPos();
        int minBlockX = chunk.getPos().getMinBlockX();
        int minBlockZ = chunk.getPos().getMinBlockZ();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                remainingHeightmaps.clear();
                remainingHeightmaps.addAll(allHeightmaps);

                for (int y = highestSectionPosition - 1; y >= chunk.getMinY(); y--) {
                    pos.set(x, y, z);
                    var state = chunk.getBlockState(pos);
                    if (!state.is(Blocks.AIR)) {
                        worldPos.set(minBlockX + x, y, minBlockZ + z);
                        for (int i = 0; i < remainingHeightmaps.size(); i++) {
                            var heightmap = remainingHeightmaps.get(i);
                            var access = (IHeightmapMaterialAccess) (Object) heightmap;
                            if (access.architecturecraft$isOpaqueAt(state, worldPos)) {
                                access.architecturecraft$setHeight(x, z, y + 1);
                                remainingHeightmaps.remove(i);
                                i--;
                            }
                        }

                        if (remainingHeightmaps.isEmpty()) {
                            break;
                        }
                    }
                }
            }
        }
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void architecturecraft$update(int localX, int localY, int localZ, BlockState state,
                                          CallbackInfoReturnable<Boolean> cir) {
        cir.cancel();
        int firstAvailable = this.getFirstAvailable(localX, localZ);
        if (localY <= firstAvailable - 2) {
            cir.setReturnValue(false);
            return;
        }

        var pos = new BlockPos.MutableBlockPos();
        pos.set(this.chunk.getPos().getMinBlockX() + localX, localY, this.chunk.getPos().getMinBlockZ() + localZ);
        if (this.architecturecraft$isOpaqueAt(state, pos)) {
            if (localY >= firstAvailable) {
                this.setHeight(localX, localZ, localY + 1);
                cir.setReturnValue(true);
                return;
            }
        } else if (firstAvailable - 1 == localY) {
            for (int y = localY - 1; y >= this.chunk.getMinY(); y--) {
                pos.set(this.chunk.getPos().getMinBlockX() + localX, y, this.chunk.getPos().getMinBlockZ() + localZ);
                if (this.architecturecraft$isOpaqueAt(this.chunk.getBlockState(pos), pos)) {
                    this.setHeight(localX, localZ, y + 1);
                    cir.setReturnValue(true);
                    return;
                }
            }

            this.setHeight(localX, localZ, this.chunk.getMinY());
            cir.setReturnValue(true);
            return;
        }

        cir.setReturnValue(false);
    }
}
