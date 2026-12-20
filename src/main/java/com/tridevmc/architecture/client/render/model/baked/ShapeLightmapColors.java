package com.tridevmc.architecture.client.render.model.baked;

import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.util.Mth;

// Evaluates the current 16x16 lightmap texture using the render state's brightness colors and curves.
final class ShapeLightmapColors {
    private static final int MAX_LIGHTMAP_COORD = 240;
    private static final int MAX_LIGHT_INDEX = 15;
    private static final int LIGHT_LEVELS = MAX_LIGHT_INDEX + 1;
    private static final int TEXEL_TABLE_SIZE = LIGHT_LEVELS * LIGHT_LEVELS * 3;
    // Building the 16x16 texel table costs about the same as 17 direct quads; larger quads amortize it.
    private static final int TABLE_THRESHOLD_QUADS = 20;

    private final float[] lowLow = new float[3];
    private final float[] highLow = new float[3];
    private final float[] lowHigh = new float[3];
    private final float[] highHigh = new float[3];
    private final float[] blockR = new float[LIGHT_LEVELS];
    private final float[] blockG = new float[LIGHT_LEVELS];
    private final float[] blockB = new float[LIGHT_LEVELS];
    private final float[] skyR = new float[LIGHT_LEVELS];
    private final float[] skyG = new float[LIGHT_LEVELS];
    private final float[] skyB = new float[LIGHT_LEVELS];
    private final float[] texelTable = new float[TEXEL_TABLE_SIZE];
    private final float[] texelScratch = new float[3];

    private boolean useTexelTable;
    private float baseR;
    private float baseG;
    private float baseB;
    private float darknessScale;
    private float bossOverlayDarkening;
    private float brightness;

    void capture(LightmapRenderState state, int quadCount) {
        float blockFactor = state.blockFactor;
        float skyFactor = state.skyFactor;
        float nvFactor = state.nightVisionEffectIntensity;
        this.darknessScale = state.darknessEffectScale;
        this.bossOverlayDarkening = state.bossOverlayWorldDarkening;
        this.brightness = state.brightness;
        this.baseR = Math.max(state.ambientColor.x(), state.nightVisionColor.x() * nvFactor);
        this.baseG = Math.max(state.ambientColor.y(), state.nightVisionColor.y() * nvFactor);
        this.baseB = Math.max(state.ambientColor.z(), state.nightVisionColor.z() * nvFactor);

        float blockTintR = state.blockLightTint.x();
        float blockTintG = state.blockLightTint.y();
        float blockTintB = state.blockLightTint.z();
        float skyLightR = state.skyLightColor.x();
        float skyLightG = state.skyLightColor.y();
        float skyLightB = state.skyLightColor.z();
        for (int level = 0; level < LIGHT_LEVELS; level++) {
            float normalized = level / (float) MAX_LIGHT_INDEX;
            float curved = curve(normalized);
            float blockBrightness = curved * blockFactor;
            float skyBrightness = curved * skyFactor;
            float parabolic = (2.0F * normalized - 1.0F) * (2.0F * normalized - 1.0F);
            float blockMix = 0.9F * parabolic;
            this.blockR[level] = Mth.lerp(blockMix, blockTintR, 1.0F) * blockBrightness;
            this.blockG[level] = Mth.lerp(blockMix, blockTintG, 1.0F) * blockBrightness;
            this.blockB[level] = Mth.lerp(blockMix, blockTintB, 1.0F) * blockBrightness;
            this.skyR[level] = skyLightR * skyBrightness;
            this.skyG[level] = skyLightG * skyBrightness;
            this.skyB[level] = skyLightB * skyBrightness;
        }
        this.useTexelTable = quadCount >= TABLE_THRESHOLD_QUADS;
        if (this.useTexelTable) {
            buildTexelTable();
        }
    }

    private void buildTexelTable() {
        float[] table = this.texelTable;
        float[] scratch = this.texelScratch;
        for (int block = 0; block < LIGHT_LEVELS; block++) {
            for (int sky = 0; sky < LIGHT_LEVELS; sky++) {
                texelColor(block, sky, scratch);
                int offset = (block * LIGHT_LEVELS + sky) * 3;
                table[offset] = scratch[0];
                table[offset + 1] = scratch[1];
                table[offset + 2] = scratch[2];
            }
        }
    }

    void sample(int smoothBlock, int smoothSky, float[] out) {
        // The lightmap texture is 16x16 texels and sampled with linear filtering: smooth light coordinates select
        // a fractional texel index (value / 16), blending the four surrounding light levels.
        int blockCoord = Mth.clamp(smoothBlock, 0, MAX_LIGHTMAP_COORD);
        int skyCoord = Mth.clamp(smoothSky, 0, MAX_LIGHTMAP_COORD);
        int blockLow = Math.min(blockCoord >> 4, MAX_LIGHT_INDEX);
        int skyLow = Math.min(skyCoord >> 4, MAX_LIGHT_INDEX);
        int blockHigh = Math.min(blockLow + 1, MAX_LIGHT_INDEX);
        int skyHigh = Math.min(skyLow + 1, MAX_LIGHT_INDEX);
        float blockFrac = (blockCoord & 15) * 0.0625F;
        float skyFrac = (skyCoord & 15) * 0.0625F;
        if (this.useTexelTable) {
            float[] table = this.texelTable;
            int lowLowOffset = (blockLow * LIGHT_LEVELS + skyLow) * 3;
            int highLowOffset = (blockHigh * LIGHT_LEVELS + skyLow) * 3;
            int lowHighOffset = (blockLow * LIGHT_LEVELS + skyHigh) * 3;
            int highHighOffset = (blockHigh * LIGHT_LEVELS + skyHigh) * 3;
            for (int i = 0; i < 3; i++) {
                float low = Mth.lerp(blockFrac, table[lowLowOffset + i], table[highLowOffset + i]);
                float high = Mth.lerp(blockFrac, table[lowHighOffset + i], table[highHighOffset + i]);
                out[i] = Mth.clamp(Mth.lerp(skyFrac, low, high), 0.0F, 1.0F);
            }
            return;
        }
        texelColor(blockLow, skyLow, lowLow);
        texelColor(blockHigh, skyLow, highLow);
        texelColor(blockLow, skyHigh, lowHigh);
        texelColor(blockHigh, skyHigh, highHigh);
        for (int i = 0; i < 3; i++) {
            float low = Mth.lerp(blockFrac, lowLow[i], highLow[i]);
            float high = Mth.lerp(blockFrac, lowHigh[i], highHigh[i]);
            out[i] = Mth.clamp(Mth.lerp(skyFrac, low, high), 0.0F, 1.0F);
        }
    }

    private void texelColor(int blockLevelIndex, int skyLevelIndex, float[] out) {
        float r = this.baseR + this.skyR[skyLevelIndex];
        float g = this.baseG + this.skyG[skyLevelIndex];
        float b = this.baseB + this.skyB[skyLevelIndex];
        r += this.blockR[blockLevelIndex];
        g += this.blockG[blockLevelIndex];
        b += this.blockB[blockLevelIndex];

        if (this.bossOverlayDarkening != 0.0F) {
            r = Mth.lerp(this.bossOverlayDarkening, r, r * 0.7F);
            g = Mth.lerp(this.bossOverlayDarkening, g, g * 0.6F);
            b = Mth.lerp(this.bossOverlayDarkening, b, b * 0.6F);
        }
        r = Mth.clamp(r - this.darknessScale, 0.0F, 1.0F);
        g = Mth.clamp(g - this.darknessScale, 0.0F, 1.0F);
        b = Mth.clamp(b - this.darknessScale, 0.0F, 1.0F);

        if (this.brightness != 0.0F) {
            float maxComponent = Math.max(r, Math.max(g, b));
            if (maxComponent > 1.0E-6F) {
                float maxInverted = 1.0F - maxComponent;
                float maxScaled = 1.0F - maxInverted * maxInverted * maxInverted * maxInverted;
                float factor = maxScaled / maxComponent;
                float multiplier = 1.0F + this.brightness * (factor - 1.0F);
                r *= multiplier;
                g *= multiplier;
                b *= multiplier;
            }
        }
        out[0] = Mth.clamp(r, 0.0F, 1.0F);
        out[1] = Mth.clamp(g, 0.0F, 1.0F);
        out[2] = Mth.clamp(b, 0.0F, 1.0F);
    }

    private static float curve(float level) {
        return level / (4.0F - 3.0F * level);
    }
}
