package com.tridevmc.architecture.client.render;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3fc;

final class ShapeLighter extends BlockModelLighter {
    private final int[] light = new int[28];
    private final float[] brightness = new float[28];
    private int sampled;

    @Override
    public void reset() {
        super.reset();
        this.sampled = 0;
    }

    @Override
    public void prepareQuadAmbientOcclusion(BlockAndTintGetter level, BlockState state, BlockPos pos,
                                             BakedQuad quad, QuadInstance output) {
        int faceNormal = 0;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            int normal = quad.bakedNormals().normal(i);
            if (BakedNormals.isUnspecified(normal)) {
                if (faceNormal == 0) {
                    faceNormal = BakedNormals.computeQuadNormal(quad.position0(), quad.position1(),
                            quad.position2(), quad.position3());
                }
                normal = faceNormal;
            }
            this.lightVertex(level, state, pos, quad, quad.position(i), normal, output, i);
        }
    }

    private void lightVertex(BlockAndTintGetter level, BlockState state, BlockPos pos, BakedQuad quad,
                             Vector3fc vertex, int normal, QuadInstance output, int index) {
        float nx = BakedNormals.unpackX(normal);
        float ny = BakedNormals.unpackY(normal);
        float nz = BakedNormals.unpackZ(normal);
        var shadeOverride = quad.materialInfo().shadeDirectionOverride();
        float shade = shadeOverride != null ? level.cardinalLighting().byFace(shadeOverride)
                : 0.6F * nx * nx + (ny > 0 ? 1F : 0.5F) * ny * ny + 0.8F * nz * nz;

        // The 1.12 sampling cube is centered half a block along the vertex normal.
        float x = vertex.x() + 0.5F * nx - 0.5F;
        float y = vertex.y() + 0.5F * ny - 0.5F;
        float z = vertex.z() + 0.5F * nz - 0.5F;
        int x0 = Mth.floor(x);
        int y0 = Mth.floor(y);
        int z0 = Mth.floor(z);
        x -= x0;
        y -= y0;
        z -= z0;

        float sky = 0, block = 0, ao = 0, weight = 0;
        for (int i = 0; i < 8; i++) {
            float w = ((i & 1) == 0 ? 1 - x : x) * ((i & 2) == 0 ? 1 - y : y)
                    * ((i & 4) == 0 ? 1 - z : z);
            if (w == 0) {
                continue;
            }
            int dx = x0 + (i & 1);
            int dy = y0 + ((i >> 1) & 1);
            int dz = z0 + (i >> 2);
            int sample = this.sample(level, state, pos, dx, dy, dz);
            ao += w * this.brightness[sample];
            int packed = this.light[sample];
            block += w * LightCoordsUtil.smoothBlock(packed);
            sky += w * LightCoordsUtil.smoothSky(packed);
            weight += w;
        }
        output.setColor(index, ARGB.gray(Math.min(1F, shade * ao)));
        output.setLightCoords(index, weight == 0 ? this.light[this.sample(level, state, pos, 0, 0, 0)]
                : LightCoordsUtil.smoothPack(Math.round(block / weight), Math.round(sky / weight)));
    }

    private int sample(BlockAndTintGetter level, BlockState state, BlockPos pos, int x, int y, int z) {
        int slot = 13 + x + 3 * y + 9 * z;
        boolean outside = Math.abs(x) > 1 || Math.abs(y) > 1 || Math.abs(z) > 1;
        if (outside) {
            slot = 27;
        }
        int bit = outside ? 0 : 1 << slot;
        if ((this.sampled & bit) == 0) {
            this.scratchPos.setWithOffset(pos, x, y, z);
            var neighbor = slot == 13 ? state : level.getBlockState(this.scratchPos);
            this.light[slot] = this.cache.getLightCoords(neighbor, level, this.scratchPos);
            this.brightness[slot] = slot == 13 ? 1F : this.cache.getShadeBrightness(neighbor, level, this.scratchPos);
            this.sampled |= bit;
        }
        return slot;
    }
}
