package com.tridevmc.architecture.client.mixin;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.tridevmc.architecture.client.render.ShapeLighter;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess;
import net.caffeinemc.mods.sodium.client.model.light.data.QuadLightData;
import net.caffeinemc.mods.sodium.client.model.light.smooth.SmoothLightPipeline;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// Sodium's smooth pipeline diverges from NeoForge's enhanced lighter on irregular quads. Route shape blocks through
/// the same lighter as Vanilla and direct upload so all render paths agree.
@Pseudo
@Mixin(SmoothLightPipeline.class)
public abstract class SodiumSmoothLightPipelineMixin {
    @Shadow
    @Final
    private LightDataAccess lightCache;

    @Unique
    private ShapeLighter architecturecraft$lighter;
    @Unique
    private QuadInstance architecturecraft$instance;
    @Unique
    private Vector3f[] architecturecraft$positions;
    @Unique
    private BakedQuad.MaterialInfo[] architecturecraft$materialInfos;
    @Unique
    private long architecturecraft$lastPos = Long.MIN_VALUE;

    @Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
    private void architecturecraft$calculateShape(ModelQuadView quad, BlockPos pos, QuadLightData out,
                                                  Direction cullFace, Direction lightFace,
                                                  Direction shadeDirectionOverride, boolean enhanced,
                                                  CallbackInfo ci) {
        var level = this.lightCache.getLevel();
        var state = level.getBlockState(pos);
        if (!(state instanceof BlockStateShape) || lightFace == null) {
            return;
        }
        if (this.architecturecraft$lighter == null) {
            this.architecturecraft$lighter = new ShapeLighter();
            this.architecturecraft$instance = new QuadInstance();
            this.architecturecraft$positions = new Vector3f[]{
                    new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()
            };
            this.architecturecraft$materialInfos = new BakedQuad.MaterialInfo[Direction.values().length + 1];
            this.architecturecraft$lastPos = Long.MIN_VALUE;
        }
        long posKey = pos.asLong();
        if (posKey != this.architecturecraft$lastPos) {
            this.architecturecraft$lighter.reset();
            this.architecturecraft$lastPos = posKey;
        }
        Vector3f[] positions = this.architecturecraft$positions;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            positions[i].set(quad.sodium$getX(i), quad.sodium$getY(i), quad.sodium$getZ(i));
        }
        int infoIndex = shadeDirectionOverride == null ? 0 : shadeDirectionOverride.ordinal() + 1;
        BakedQuad.MaterialInfo materialInfo = this.architecturecraft$materialInfos[infoIndex];
        if (materialInfo == null) {
            // ShapeLighter reads only the shade direction override from the material info.
            materialInfo = new BakedQuad.MaterialInfo(null, null, null, null, null, -1,
                    shadeDirectionOverride, 0, true);
            this.architecturecraft$materialInfos[infoIndex] = materialInfo;
        }
        BakedNormals normals = BakedNormals.of(
                quad.sodium$getVertexNormal(0), quad.sodium$getVertexNormal(1),
                quad.sodium$getVertexNormal(2), quad.sodium$getVertexNormal(3));
        BakedQuad bakedQuad = new BakedQuad(positions[0], positions[1], positions[2], positions[3],
                0L, 0L, 0L, 0L, lightFace, materialInfo, normals, BakedColors.DEFAULT);
        this.architecturecraft$lighter.prepareQuadAmbientOcclusion(level, state, pos, bakedQuad,
                this.architecturecraft$instance);
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            out.br[i] = ARGB.red(this.architecturecraft$instance.getColor(i)) / 255.0F;
            out.lm[i] = this.architecturecraft$instance.getLightCoords(i);
        }
        ci.cancel();
    }
}
