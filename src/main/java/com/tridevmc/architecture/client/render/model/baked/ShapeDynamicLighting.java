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
 * and folds the final smooth lighting result into the quad colors relative to the renderer's flat reference
 * lightmap. The quad's light emission is raised just enough that the reference lightmap is never darker than the
 * brightest folded vertex, so bright corners do not clip while the renderer's lightmap still tracks the world
 * lighting. When smooth lighting is disabled in the client options the colors are reduced to a single flat
 * directional shade per quad so the flat lighting option behaves normally.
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

        float[] desiredRGB = new float[12];
        byte[] flatBlocks = new byte[1];
        byte[] flatSkies = new byte[1];
        int[] normalPacked = new int[4];
        int[] posNext = new int[4];
        long[] posKeys = new long[0];
        int[] posHeads = new int[0];
        int[] clusterVerts = new int[4];
        int[] clusterParent = new int[4];

        void ensureSmoothCapacity(int quads) {
            int vertices = quads * 4;
            if (this.desiredRGB.length < vertices * 3) {
                this.desiredRGB = new float[vertices * 3];
            }
            if (this.flatBlocks.length < quads) {
                this.flatBlocks = new byte[quads];
                this.flatSkies = new byte[quads];
            }
            if (this.normalPacked.length < vertices) {
                this.normalPacked = new int[vertices];
                this.posNext = new int[vertices];
                this.clusterVerts = new int[vertices];
                this.clusterParent = new int[vertices];
            }
            int needed = 1;
            int target = Math.max(8, vertices * 2);
            while (needed < target) {
                needed <<= 1;
            }
            if (this.posKeys.length < needed) {
                this.posKeys = new long[needed];
                this.posHeads = new int[needed];
            }
        }
    }

    private ShapeDynamicLighting() {
    }

    public static IBakedQuadContainer recolor(IBakedQuadContainer base, BlockGetter level, @Nullable BlockPos pos,
                                             @Nullable BlockState state) {
        var allQuads = base.allQuads();
        if (allQuads.isEmpty() || pos == null || state == null || level == BlockAndTintGetter.EMPTY
                || !(level instanceof BlockAndTintGetter tintLevel)) {
            return base;
        }
        var mc = Minecraft.getInstance();
        boolean smoothLighting = mc.options.ambientOcclusion().get();
        var threadState = STATE.get();
        LightmapFactors factors = null;
        if (smoothLighting) {
            threadState.factors.capture(mc);
            factors = threadState.factors;
        }
        var cullDirs = new IdentityHashMap<BakedQuad, Direction>(allQuads.size());
        collectCullDirs(cullDirs, base.generalQuads(), null);
        collectCullDirs(cullDirs, base.northQuads(), Direction.NORTH);
        collectCullDirs(cullDirs, base.southQuads(), Direction.SOUTH);
        collectCullDirs(cullDirs, base.eastQuads(), Direction.EAST);
        collectCullDirs(cullDirs, base.westQuads(), Direction.WEST);
        collectCullDirs(cullDirs, base.upQuads(), Direction.UP);
        collectCullDirs(cullDirs, base.downQuads(), Direction.DOWN);
        var replacements = new IdentityHashMap<BakedQuad, BakedQuad>(allQuads.size());
        if (smoothLighting) {
            recolorSmooth(allQuads, cullDirs, tintLevel, pos, state, threadState, factors, replacements);
        } else {
            for (var quad : allQuads) {
                if (!replacements.containsKey(quad)) {
                    replacements.put(quad, recolorFlat(quad, tintLevel, threadState));
                }
            }
        }
        var general = mapQuads(base.generalQuads(), replacements);
        var north = mapQuads(base.northQuads(), replacements);
        var south = mapQuads(base.southQuads(), replacements);
        var east = mapQuads(base.eastQuads(), replacements);
        var west = mapQuads(base.westQuads(), replacements);
        var up = mapQuads(base.upQuads(), replacements);
        var down = mapQuads(base.downQuads(), replacements);
        var all = new ArrayList<BakedQuad>(allQuads.size());
        for (var quad : allQuads) {
            all.add(replacements.getOrDefault(quad, quad));
        }
        return new BakedQuadContainer(ImmutableList.copyOf(all), general, north, south, east, west, up, down);
    }

    private static void collectCullDirs(Map<BakedQuad, Direction> cullDirs, ImmutableList<BakedQuad> quads,
                                         @Nullable Direction cullDir) {
        for (var quad : quads) {
            if (!cullDirs.containsKey(quad)) {
                cullDirs.put(quad, cullDir);
            }
        }
    }

    private static ImmutableList<BakedQuad> mapQuads(ImmutableList<BakedQuad> quads,
                                                      Map<BakedQuad, BakedQuad> replacements) {
        if (quads.isEmpty()) {
            return quads;
        }
        var result = new ArrayList<BakedQuad>(quads.size());
        for (var quad : quads) {
            result.add(replacements.getOrDefault(quad, quad));
        }
        return ImmutableList.copyOf(result);
    }

    private static void recolorSmooth(ImmutableList<BakedQuad> allQuads,
                                      Map<BakedQuad, Direction> cullDirs, BlockAndTintGetter level, BlockPos pos,
                                      BlockState state, ThreadState ts, LightmapFactors factors,
                                      Map<BakedQuad, BakedQuad> replacements) {
        int quads = allQuads.size();
        ts.ensureSmoothCapacity(quads);
        float[] desired = ts.desiredRGB;
        byte[] flatBlocks = ts.flatBlocks;
        byte[] flatSkies = ts.flatSkies;
        int[] normals = ts.normalPacked;
        var lighter = ts.lighter;
        var instance = ts.instance;
        lighter.reset();
        for (int qi = 0; qi < quads; qi++) {
            var quad = allQuads.get(qi);
            var lightQuad = lightingQuad(quad);
            lighter.prepareQuadAmbientOcclusion(level, state, pos, lightQuad, instance);
            int reference = referenceLightCoords(lighter, level, pos, state, lightQuad, cullDirs.get(quad));
            flatBlocks[qi] = (byte) LightCoordsUtil.block(reference);
            flatSkies[qi] = (byte) LightCoordsUtil.sky(reference);
            for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                int argb = instance.getColor(v);
                float shade = ((argb >> 16) & 0xFF) / 255.0F;
                int packed = instance.getLightCoords(v);
                factors.lightmapColor(LightCoordsUtil.smoothBlock(packed), LightCoordsUtil.smoothSky(packed),
                        ts.color);
                int offset = (qi * 4 + v) * 3;
                desired[offset] = shade * ts.color[0];
                desired[offset + 1] = shade * ts.color[1];
                desired[offset + 2] = shade * ts.color[2];
                normals[qi * 4 + v] = lightQuad.bakedNormals().normal(v);
            }
        }
        // Keep vertex lighting continuous where polygons share an authored face or a smooth normal so no
        // brightness seam is exposed across their shared edge.
        smoothSharedVertices(allQuads, ts);
        for (int qi = 0; qi < quads; qi++) {
            var quad = allQuads.get(qi);
            int offset = qi * 12;
            float maxR = 0.0F;
            float maxG = 0.0F;
            float maxB = 0.0F;
            for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                int o = offset + v * 3;
                maxR = Math.max(maxR, desired[o]);
                maxG = Math.max(maxG, desired[o + 1]);
                maxB = Math.max(maxB, desired[o + 2]);
            }
            int flatBlock = flatBlocks[qi] & 0xFF;
            int flatSky = flatSkies[qi] & 0xFF;
            factors.lightmapColor(flatBlock * 16, flatSky * 16, ts.refColor);
            int emission = 0;
            if (!covers(ts.refColor, maxR, maxG, maxB)) {
                for (int e = 1; e <= 15; e++) {
                    factors.lightmapColor(Math.max(flatBlock, e) * 16, Math.max(flatSky, e) * 16,
                            ts.refColor);
                    emission = e;
                    if (covers(ts.refColor, maxR, maxG, maxB)) {
                        break;
                    }
                }
            }
            int[] colors = ts.colors;
            for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                int o = offset + v * 3;
                int r = scale(safeRatio(desired[o], ts.refColor[0]));
                int g = scale(safeRatio(desired[o + 1], ts.refColor[1]));
                int b = scale(safeRatio(desired[o + 2], ts.refColor[2]));
                colors[v] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
            replacements.put(quad, buildQuad(quad, emission, colors));
        }
    }

    private static BakedQuad lightingQuad(BakedQuad quad) {
        if (!quad.materialInfo().ambientOcclusion()) {
            return quad;
        }
        // Flat-normal models author each polygon's shading face. Lighting sloped polygons with their actual
        // diagonal normals makes adjacent polygons of the same authored face shade inconsistently and exposes
        // seams across shared edges, so light them along the authored face direction instead.
        Direction face = quad.direction();
        int packed = BakedNormals.pack(face.getStepX(), face.getStepY(), face.getStepZ());
        var normals = quad.bakedNormals();
        if (normals.normal(0) == packed && normals.normal(1) == packed
                && normals.normal(2) == packed && normals.normal(3) == packed) {
            return quad;
        }
        return new BakedQuad(
                quad.position(0), quad.position(1), quad.position(2), quad.position(3),
                quad.packedUV(0), quad.packedUV(1), quad.packedUV(2), quad.packedUV(3),
                quad.direction(), quad.materialInfo(), BakedNormals.of(packed), quad.bakedColors()
        );
    }

    private static BakedQuad recolorFlat(BakedQuad quad, BlockAndTintGetter level, ThreadState ts) {
        geometricNormal(quad, ts.normal);
        float shade = directionalShade(ts.normal[0], ts.normal[1], ts.normal[2], level.cardinalLighting());
        int gray = scale(shade);
        int flat = 0xFF000000 | (gray << 16) | (gray << 8) | gray;
        int[] colors = ts.colors;
        for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
            colors[v] = flat;
        }
        return buildQuad(quad, quad.materialInfo().lightEmission(), colors);
    }

    private static BakedQuad buildQuad(BakedQuad quad, int emission, int[] colors) {
        var info = quad.materialInfo();
        var recoloredInfo = new BakedQuad.MaterialInfo(
                info.sprite(),
                info.layer(),
                info.itemRenderType(),
                info.itemGlintRenderType(),
                info.itemGlintSpecialRenderType(),
                info.tintIndex(),
                Direction.UP,
                emission,
                false
        );
        return new BakedQuad(
                quad.position(0), quad.position(1), quad.position(2), quad.position(3),
                quad.packedUV(0), quad.packedUV(1), quad.packedUV(2), quad.packedUV(3),
                quad.direction(), recoloredInfo, quad.bakedNormals(),
                BakedColors.of(colors[0], colors[1], colors[2], colors[3])
        );
    }

    private static final long EMPTY_POS_KEY = Long.MIN_VALUE;

    private static long positionKey(Vector3fc position) {
        long x = Math.round(position.x() * 1024.0F) & 0x1FFFFFL;
        long y = Math.round(position.y() * 1024.0F) & 0x1FFFFFL;
        long z = Math.round(position.z() * 1024.0F) & 0x1FFFFFL;
        return (x << 42) | (y << 21) | z;
    }

    private static int mixKey(long key) {
        key ^= key >>> 33;
        key *= 0xFF51AFD7ED558CCDL;
        key ^= key >>> 33;
        return (int) key;
    }

    private static void smoothSharedVertices(ImmutableList<BakedQuad> allQuads, ThreadState ts) {
        int vertices = allQuads.size() * 4;
        long[] keys = ts.posKeys;
        int[] heads = ts.posHeads;
        int mask = keys.length - 1;
        java.util.Arrays.fill(keys, EMPTY_POS_KEY);
        int[] next = ts.posNext;
        int[] normals = ts.normalPacked;
        for (int vi = 0; vi < vertices; vi++) {
            var quad = allQuads.get(vi >> 2);
            long key = positionKey(quad.position(vi & 3));
            int slot = mixKey(key) & mask;
            while (keys[slot] != EMPTY_POS_KEY && keys[slot] != key) {
                slot = (slot + 1) & mask;
            }
            if (keys[slot] == EMPTY_POS_KEY) {
                keys[slot] = key;
                heads[slot] = -1;
            }
            next[vi] = heads[slot];
            heads[slot] = vi;
        }
        int[] verts = ts.clusterVerts;
        int[] parent = ts.clusterParent;
        float[] desired = ts.desiredRGB;
        for (int bucket = 0; bucket < keys.length; bucket++) {
            if (keys[bucket] == EMPTY_POS_KEY) {
                continue;
            }
            int count = 0;
            for (int vi = heads[bucket]; vi != -1; vi = next[vi]) {
                verts[count++] = vi;
            }
            if (count < 2) {
                continue;
            }
            for (int i = 0; i < count; i++) {
                parent[i] = i;
            }
            for (int i = 0; i < count; i++) {
                int vi = verts[i];
                var qa = allQuads.get(vi >> 2);
                Direction da = qa.direction();
                int na = normals[vi];
                for (int j = i + 1; j < count; j++) {
                    int vj = verts[j];
                    var qb = allQuads.get(vj >> 2);
                    boolean share = da == qb.direction();
                    if (!share) {
                        int nb = normals[vj];
                        if (!BakedNormals.isUnspecified(na) && !BakedNormals.isUnspecified(nb)) {
                            float dot = BakedNormals.unpackX(na) * BakedNormals.unpackX(nb)
                                    + BakedNormals.unpackY(na) * BakedNormals.unpackY(nb)
                                    + BakedNormals.unpackZ(na) * BakedNormals.unpackZ(nb);
                            share = dot > 0.9999F;
                        }
                    }
                    if (share) {
                        int ri = findRoot(parent, i);
                        int rj = findRoot(parent, j);
                        if (ri != rj) {
                            parent[rj] = ri;
                        }
                    }
                }
            }
            for (int i = 0; i < count; i++) {
                int root = findRoot(parent, i);
                if (root != i) {
                    continue;
                }
                float sumR = 0.0F;
                float sumG = 0.0F;
                float sumB = 0.0F;
                int members = 0;
                for (int j = 0; j < count; j++) {
                    if (findRoot(parent, j) != root) {
                        continue;
                    }
                    int offset = verts[j] * 3;
                    sumR += desired[offset];
                    sumG += desired[offset + 1];
                    sumB += desired[offset + 2];
                    members++;
                }
                float avgR = sumR / members;
                float avgG = sumG / members;
                float avgB = sumB / members;
                for (int j = 0; j < count; j++) {
                    if (findRoot(parent, j) != root) {
                        continue;
                    }
                    int offset = verts[j] * 3;
                    desired[offset] = avgR;
                    desired[offset + 1] = avgG;
                    desired[offset + 2] = avgB;
                }
            }
        }
    }

    private static int findRoot(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static boolean covers(float[] reference, float r, float g, float b) {
        return reference[0] >= r && reference[1] >= g && reference[2] >= b;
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

    private static float safeRatio(float value, float reference) {
        return value / Math.max(reference, 1.0E-4F);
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
