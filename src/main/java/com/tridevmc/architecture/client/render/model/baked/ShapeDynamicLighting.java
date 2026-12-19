package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.ao.EnhancedBlockModelLighter;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes per-position smooth lighting for shape meshes and stores it in the baked vertex colors.
 * <p>
 * All shape meshes are submitted with the flat lighting path so that every renderer interpolates the same
 * per-vertex lighting result. This class performs the smooth lighting pass using the NeoForge block model lighter
 * and folds smoothlight/AO shading into the quad colors. When smooth lighting is disabled in the client options the
 * colors are reduced to a single flat directional shade per quad so the flat lighting option behaves normally.
 */
public final class ShapeDynamicLighting {
    private static final ThreadLocal<ThreadState> STATE = ThreadLocal.withInitial(ThreadState::new);

    private static final class ThreadState {
        final EnhancedBlockModelLighter lighter = new EnhancedBlockModelLighter();
        final QuadInstance instance = new QuadInstance();
        final float[] color = new float[3];
        final float[] refColor = new float[3];
        final float[] normal = new float[3];
        final int[] colors = new int[4];
        final LightmapFactors factors = new LightmapFactors();
    }

    private ShapeDynamicLighting() {
    }

    public static IBakedQuadContainer recolor(IBakedQuadContainer base, BlockGetter level, @Nullable BlockPos pos,
                                             @Nullable BlockState state) {
        var allQuads = base.allQuads();
        if (allQuads.isEmpty() || pos == null || state == null || !(level instanceof BlockAndTintGetter tintLevel)) {
            return base;
        }
        var mc = Minecraft.getInstance();
        boolean smoothLighting = mc.options.ambientOcclusion().get();
        var threadState = STATE.get();
        LightmapFactors factors = null;
        if (smoothLighting) {
            threadState.factors.capture(mc);
            factors = threadState.factors;
            threadState.lighter.reset();
        }
        var replacements = new IdentityHashMap<BakedQuad, BakedQuad>(allQuads.size());
        var general = remap(base.generalQuads(), null, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var north = remap(base.northQuads(), Direction.NORTH, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var south = remap(base.southQuads(), Direction.SOUTH, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var east = remap(base.eastQuads(), Direction.EAST, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var west = remap(base.westQuads(), Direction.WEST, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var up = remap(base.upQuads(), Direction.UP, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var down = remap(base.downQuads(), Direction.DOWN, tintLevel, pos, state, smoothLighting, threadState,
                factors, replacements);
        var all = new ArrayList<BakedQuad>(allQuads.size());
        for (var quad : allQuads) {
            var replaced = replacements.get(quad);
            all.add(replaced != null ? replaced : quad);
        }
        return new BakedQuadContainer(ImmutableList.copyOf(all), general, north, south, east, west, up, down);
    }

    private static ImmutableList<BakedQuad> remap(ImmutableList<BakedQuad> quads, @Nullable Direction cullDir,
                                                   BlockAndTintGetter level, BlockPos pos, BlockState state,
                                                   boolean smoothLighting, ThreadState threadState,
                                                   @Nullable LightmapFactors factors,
                                                   Map<BakedQuad, BakedQuad> replacements) {
        if (quads.isEmpty()) {
            return quads;
        }
        var result = new ArrayList<BakedQuad>(quads.size());
        for (var quad : quads) {
            var replaced = replacements.get(quad);
            if (replaced == null) {
                replaced = recolorQuad(quad, cullDir, level, pos, state, smoothLighting, threadState, factors);
                replacements.put(quad, replaced);
            }
            result.add(replaced);
        }
        return ImmutableList.copyOf(result);
    }

    private static BakedQuad recolorQuad(BakedQuad quad, @Nullable Direction cullDir, BlockAndTintGetter level,
                                          BlockPos pos, BlockState state, boolean smoothLighting,
                                          ThreadState threadState, @Nullable LightmapFactors factors) {
        int[] colors = threadState.colors;
        if (smoothLighting) {
            var lighter = threadState.lighter;
            var instance = threadState.instance;
            lighter.prepareQuadAmbientOcclusion(level, state, pos, quad, instance);
            int reference = referenceLightCoords(lighter, level, pos, state, quad, cullDir);
            int refBlock = LightCoordsUtil.smoothBlock(reference);
            int refSky = LightCoordsUtil.smoothSky(reference);
            factors.lightmapColor(refBlock, refSky, threadState.refColor);
            for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                int argb = instance.getColor(v);
                float shade = ((argb >> 16) & 0xFF) / 255.0F;
                int packed = instance.getLightCoords(v);
                factors.lightmapColor(LightCoordsUtil.smoothBlock(packed), LightCoordsUtil.smoothSky(packed),
                        threadState.color);
                int r = scale(shade * safeRatio(threadState.color[0], threadState.refColor[0]));
                int g = scale(shade * safeRatio(threadState.color[1], threadState.refColor[1]));
                int b = scale(shade * safeRatio(threadState.color[2], threadState.refColor[2]));
                colors[v] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        } else {
            geometricNormal(quad, threadState.normal);
            float shade = directionalShade(threadState.normal[0], threadState.normal[1], threadState.normal[2],
                    level.cardinalLighting());
            int gray = scale(shade);
            int flat = 0xFF000000 | (gray << 16) | (gray << 8) | gray;
            for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                colors[v] = flat;
            }
        }
        var info = quad.materialInfo();
        var recoloredInfo = new BakedQuad.MaterialInfo(
                info.sprite(),
                info.layer(),
                info.itemRenderType(),
                info.itemGlintRenderType(),
                info.itemGlintSpecialRenderType(),
                info.tintIndex(),
                Direction.UP,
                info.lightEmission(),
                false
        );
        return new BakedQuad(
                quad.position(0), quad.position(1), quad.position(2), quad.position(3),
                quad.packedUV(0), quad.packedUV(1), quad.packedUV(2), quad.packedUV(3),
                quad.direction(), recoloredInfo, quad.bakedNormals(), BakedColors.of(colors[0], colors[1], colors[2], colors[3])
        );
    }

    private static int referenceLightCoords(EnhancedBlockModelLighter lighter, BlockAndTintGetter level, BlockPos pos,
                                             BlockState state, BakedQuad quad, @Nullable Direction cullDir) {
        Direction offsetDir = cullDir;
        if (offsetDir == null) {
            Direction direction = quad.direction();
            float min = Float.POSITIVE_INFINITY;
            float max = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                Vector3fc p = quad.position(i);
                float coordinate = switch (direction.getAxis()) {
                    case X -> p.x();
                    case Y -> p.y();
                    case Z -> p.z();
                };
                min = Math.min(min, coordinate);
                max = Math.max(max, coordinate);
            }
            boolean parallel = min == max;
            boolean boundary = switch (direction) {
                case DOWN -> min < 1.0E-4F;
                case UP -> max > 0.9999F;
                case NORTH -> min < 1.0E-4F;
                case SOUTH -> max > 0.9999F;
                case WEST -> min < 1.0E-4F;
                case EAST -> max > 0.9999F;
            };
            if (parallel && (boundary || state.isCollisionShapeFullBlock(level, pos))) {
                offsetDir = direction;
            }
        }
        BlockPos lightPos = offsetDir == null ? pos : pos.relative(offsetDir);
        return lighter.getLightCoords(state, level, lightPos);
    }

    private static void geometricNormal(BakedQuad quad, float[] out) {
        Vector3fc p0 = quad.position(0);
        Vector3fc p1 = quad.position(1);
        Vector3fc p2 = quad.position(2);
        Vector3fc p3 = quad.position(3);
        float ax = p2.x() - p0.x();
        float ay = p2.y() - p0.y();
        float az = p2.z() - p0.z();
        float bx = p3.x() - p1.x();
        float by = p3.y() - p1.y();
        float bz = p3.z() - p1.z();
        float nx = ay * bz - az * by;
        float ny = az * bx - ax * bz;
        float nz = ax * by - ay * bx;
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1.0E-7F) {
            out[0] = nx / len;
            out[1] = ny / len;
            out[2] = nz / len;
            return;
        }
        float sx = 0.0F;
        float sy = 0.0F;
        float sz = 0.0F;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            int normal = quad.bakedNormals().normal(i);
            if (!BakedNormals.isUnspecified(normal)) {
                sx += BakedNormals.unpackX(normal);
                sy += BakedNormals.unpackY(normal);
                sz += BakedNormals.unpackZ(normal);
            }
        }
        len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (len > 1.0E-7F) {
            out[0] = sx / len;
            out[1] = sy / len;
            out[2] = sz / len;
            return;
        }
        out[0] = 0.0F;
        out[1] = 1.0F;
        out[2] = 0.0F;
    }

    private static float directionalShade(float nx, float ny, float nz, CardinalLighting lighting) {
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1.0E-7F) {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        float shade = 0.0F;
        if (nx != 0.0F) {
            shade += nx * nx * lighting.byFace(nx > 0.0F ? Direction.EAST : Direction.WEST);
        }
        if (ny != 0.0F) {
            shade += ny * ny * lighting.byFace(ny > 0.0F ? Direction.UP : Direction.DOWN);
        }
        if (nz != 0.0F) {
            shade += nz * nz * lighting.byFace(nz > 0.0F ? Direction.SOUTH : Direction.NORTH);
        }
        return Mth.clamp(shade, 0.0F, 1.0F);
    }

    private static float safeRatio(float value, float reference) {
        return value / Math.max(reference, 1.0E-4F);
    }

    private static int scale(float value) {
        return Mth.clamp((int) (value * 255.0F + 0.5F), 0, 255);
    }

    private static final class LightmapFactors {
        private final float[] lowLow = new float[3];
        private final float[] highLow = new float[3];
        private final float[] lowHigh = new float[3];
        private final float[] highHigh = new float[3];

        private float blockFactor;
        private float skyFactor;
        private float nightVisionFactor;
        private float darknessScale;
        private float bossOverlayDarkening;
        private float brightness;
        private Vector3fc blockLightTint;
        private Vector3fc skyLightColor;
        private Vector3fc ambientColor;
        private Vector3fc nightVisionColor;

        void capture(Minecraft mc) {
            LightmapRenderState state = mc.gameRenderer.gameRenderState().lightmapRenderState;
            this.blockFactor = state.blockFactor;
            this.skyFactor = state.skyFactor;
            this.nightVisionFactor = state.nightVisionEffectIntensity;
            this.darknessScale = state.darknessEffectScale;
            this.bossOverlayDarkening = state.bossOverlayWorldDarkening;
            this.brightness = state.brightness;
            this.blockLightTint = state.blockLightTint;
            this.skyLightColor = state.skyLightColor;
            this.ambientColor = state.ambientColor;
            this.nightVisionColor = state.nightVisionColor;
        }

        void lightmapColor(int smoothBlock, int smoothSky, float[] out) {
            // The lightmap texture is 16x16 texels and sampled with linear filtering: smooth light coordinates
            // select a fractional texel index (value / 16), blending the four surrounding light levels.
            float blockIndex = Mth.clamp(smoothBlock, 0, 240) / 16.0F;
            float skyIndex = Mth.clamp(smoothSky, 0, 240) / 16.0F;
            int blockLow = Math.min((int) blockIndex, 15);
            int skyLow = Math.min((int) skyIndex, 15);
            int blockHigh = Math.min(blockLow + 1, 15);
            int skyHigh = Math.min(skyLow + 1, 15);
            float blockFrac = blockLow == 15 ? 0.0F : blockIndex - blockLow;
            float skyFrac = skyLow == 15 ? 0.0F : skyIndex - skyLow;
            this.texelColor(blockLow, skyLow, this.lowLow);
            this.texelColor(blockHigh, skyLow, this.highLow);
            this.texelColor(blockLow, skyHigh, this.lowHigh);
            this.texelColor(blockHigh, skyHigh, this.highHigh);
            for (int i = 0; i < 3; i++) {
                float low = Mth.lerp(blockFrac, this.lowLow[i], this.highLow[i]);
                float high = Mth.lerp(blockFrac, this.lowHigh[i], this.highHigh[i]);
                out[i] = Mth.clamp(Mth.lerp(skyFrac, low, high), 0.0F, 1.0F);
            }
        }

        private void texelColor(int blockLevelIndex, int skyLevelIndex, float[] out) {
            float blockLevel = blockLevelIndex / 15.0F;
            float skyLevel = skyLevelIndex / 15.0F;
            float blockBrightness = curve(blockLevel) * this.blockFactor;
            float skyBrightness = curve(skyLevel) * this.skyFactor;

            float nvFactor = this.nightVisionFactor;
            float r = Math.max(this.ambientColor.x(), this.nightVisionColor.x() * nvFactor);
            float g = Math.max(this.ambientColor.y(), this.nightVisionColor.y() * nvFactor);
            float b = Math.max(this.ambientColor.z(), this.nightVisionColor.z() * nvFactor);

            r += this.skyLightColor.x() * skyBrightness;
            g += this.skyLightColor.y() * skyBrightness;
            b += this.skyLightColor.z() * skyBrightness;

            float parabolic = (2.0F * blockLevel - 1.0F) * (2.0F * blockLevel - 1.0F);
            float blockMix = 0.9F * parabolic;
            r += Mth.lerp(blockMix, this.blockLightTint.x(), 1.0F) * blockBrightness;
            g += Mth.lerp(blockMix, this.blockLightTint.y(), 1.0F) * blockBrightness;
            b += Mth.lerp(blockMix, this.blockLightTint.z(), 1.0F) * blockBrightness;

            r = Mth.lerp(this.bossOverlayDarkening, r, r * 0.7F);
            g = Mth.lerp(this.bossOverlayDarkening, g, g * 0.6F);
            b = Mth.lerp(this.bossOverlayDarkening, b, b * 0.6F);

            r = Mth.clamp(r - this.darknessScale, 0.0F, 1.0F);
            g = Mth.clamp(g - this.darknessScale, 0.0F, 1.0F);
            b = Mth.clamp(b - this.darknessScale, 0.0F, 1.0F);

            float maxComponent = Math.max(r, Math.max(g, b));
            if (maxComponent > 1.0E-6F) {
                float maxInverted = 1.0F - maxComponent;
                float maxScaled = 1.0F - maxInverted * maxInverted * maxInverted * maxInverted;
                float factor = maxScaled / maxComponent;
                r = Mth.lerp(this.brightness, r, r * factor);
                g = Mth.lerp(this.brightness, g, g * factor);
                b = Mth.lerp(this.brightness, b, b * factor);
            }
            out[0] = Mth.clamp(r, 0.0F, 1.0F);
            out[1] = Mth.clamp(g, 0.0F, 1.0F);
            out[2] = Mth.clamp(b, 0.0F, 1.0F);
        }

        private static float curve(float level) {
            return level / (4.0F - 3.0F * level);
        }
    }
}
