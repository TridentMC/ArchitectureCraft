package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.ao.EnhancedBlockModelLighter;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.Map;

// Smooth pass: computes per-vertex light and AO, averages shared corners and folds colors relative to each quad's
// flat reference lightmap so no vertex clips.
final class ShapeSmoothLighting {
    private static final ThreadLocal<Workspace> WORKSPACES = ThreadLocal.withInitial(Workspace::new);
    private static final int MAX_LIGHT_LEVEL = 15;
    private static final int LIGHT_LEVEL_SCALE = 16;

    private ShapeSmoothLighting() {
    }

    static void apply(ImmutableList<BakedQuad> allQuads, Map<BakedQuad, Direction> cullDirs,
                      BlockAndTintGetter level, BlockPos pos, BlockState state,
                      LightmapRenderState lightmapState, Map<BakedQuad, BakedQuad> replacements) {
        var workspace = WORKSPACES.get();
        workspace.lightmapColors.capture(lightmapState, allQuads.size());
        workspace.recolor(allQuads, cullDirs, level, pos, state, replacements);
    }

    private static final class Workspace {
        final EnhancedBlockModelLighter lighter = new EnhancedBlockModelLighter();
        final QuadInstance instance = new QuadInstance();
        final ShapeLightmapColors lightmapColors = new ShapeLightmapColors();
        final ShapeSharedVertexSmoother vertexSmoother = new ShapeSharedVertexSmoother();
        final float[] color = new float[3];
        final float[] referenceColor = new float[3];
        final int[] colors = new int[4];
        float[] desiredRgb = new float[12];
        byte[] flatBlocks = new byte[1];
        byte[] flatSkies = new byte[1];
        int[] packedNormals = new int[4];

        void ensureCapacity(int quads) {
            int vertices = quads * 4;
            if (desiredRgb.length < vertices * 3) {
                desiredRgb = new float[vertices * 3];
            }
            if (flatBlocks.length < quads) {
                flatBlocks = new byte[quads];
                flatSkies = new byte[quads];
            }
            if (packedNormals.length < vertices) {
                packedNormals = new int[vertices];
            }
        }

        void recolor(ImmutableList<BakedQuad> allQuads, Map<BakedQuad, Direction> cullDirs,
                     BlockAndTintGetter level, BlockPos pos, BlockState state,
                     Map<BakedQuad, BakedQuad> replacements) {
            int quads = allQuads.size();
            ensureCapacity(quads);
            float[] desired = desiredRgb;
            byte[] flatBlocks = this.flatBlocks;
            byte[] flatSkies = this.flatSkies;
            int[] normals = packedNormals;
            // The flat pipeline multiplies baked colors by the cardinal UP factor after interpolation; cancel it
            // in the folded ratio/reference so dimensions with other cardinal lighting (e.g. the Nether) match.
            float renderShade = Math.max(level.cardinalLighting().byFace(Direction.UP), 1.0E-4F);
            lighter.reset();
            for (int qi = 0; qi < quads; qi++) {
                var quad = allQuads.get(qi);
                var lightQuad = withFaceDirectionNormals(quad);
                lighter.prepareQuadAmbientOcclusion(level, state, pos, lightQuad, instance);
                int reference = referenceLightCoords(lighter, level, pos, state, lightQuad, cullDirs.get(quad));
                flatBlocks[qi] = (byte) LightCoordsUtil.block(reference);
                flatSkies[qi] = (byte) LightCoordsUtil.sky(reference);
                for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                    int argb = instance.getColor(v);
                    float shade = ((argb >> 16) & 0xFF) / 255.0F;
                    int packed = instance.getLightCoords(v);
                    lightmapColors.sample(LightCoordsUtil.smoothBlock(packed), LightCoordsUtil.smoothSky(packed),
                            color);
                    int offset = (qi * 4 + v) * 3;
                    desired[offset] = shade * color[0];
                    desired[offset + 1] = shade * color[1];
                    desired[offset + 2] = shade * color[2];
                    normals[qi * 4 + v] = lightQuad.bakedNormals().normal(v);
                }
            }
            // Keep lighting continuous across an authored face or a smooth surface so shared edges cannot show a seam.
            vertexSmoother.smooth(allQuads, desired, normals);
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
                int emission = chooseEmission(flatBlocks[qi] & 0xFF, flatSkies[qi] & 0xFF, maxR, maxG, maxB,
                        renderShade);
                for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
                    int o = offset + v * 3;
                    int r = ShapeDynamicLighting.scale(safeRatio(desired[o], referenceColor[0]));
                    int g = ShapeDynamicLighting.scale(safeRatio(desired[o + 1], referenceColor[1]));
                    int b = ShapeDynamicLighting.scale(safeRatio(desired[o + 2], referenceColor[2]));
                    colors[v] = ShapeDynamicLighting.packColor(r, g, b);
                }
                replacements.put(quad, ShapeDynamicLighting.buildQuad(quad, emission, colors));
            }
        }

        private int chooseEmission(int flatBlock, int flatSky, float maxR, float maxG, float maxB,
                                   float renderShade) {
            lightmapColors.sample(flatBlock * LIGHT_LEVEL_SCALE, flatSky * LIGHT_LEVEL_SCALE, referenceColor);
            scaleColor(referenceColor, renderShade);
            if (covers(referenceColor, maxR, maxG, maxB)) {
                return 0;
            }
            // Raise the reference lightmap just enough to cover the brightest folded vertex; keep the floor as
            // low as possible so live world lightmap changes still modulate the quad at render time.
            for (int emission = 1; emission <= MAX_LIGHT_LEVEL; emission++) {
                lightmapColors.sample(Math.max(flatBlock, emission) * LIGHT_LEVEL_SCALE,
                        Math.max(flatSky, emission) * LIGHT_LEVEL_SCALE, referenceColor);
                scaleColor(referenceColor, renderShade);
                if (covers(referenceColor, maxR, maxG, maxB)) {
                    return emission;
                }
            }
            return MAX_LIGHT_LEVEL;
        }
    }

    private static BakedQuad withFaceDirectionNormals(BakedQuad quad) {
        Direction face = quad.direction();
        int packed = BakedNormals.pack(face.getStepX(), face.getStepY(), face.getStepZ());
        var normals = quad.bakedNormals();
        int first = normals.normal(0);
        if (first == packed && normals.normal(1) == packed && normals.normal(2) == packed
                && normals.normal(3) == packed) {
            return quad;
        }
        // Constant vertex normals mark a flat-normal polygon; varying normals belong to a smooth curved surface.
        // Flat polygons in mixed meshes need authored-face lighting too, or their diagonal normals expose seams.
        if (normals.normal(1) != first || normals.normal(2) != first || normals.normal(3) != first) {
            return quad;
        }
        return new BakedQuad(
                quad.position(0), quad.position(1), quad.position(2), quad.position(3),
                quad.packedUV(0), quad.packedUV(1), quad.packedUV(2), quad.packedUV(3),
                quad.direction(), quad.materialInfo(), BakedNormals.of(packed), quad.bakedColors()
        );
    }

    private static void scaleColor(float[] color, float scale) {
        color[0] *= scale;
        color[1] *= scale;
        color[2] *= scale;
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
        // Match the flat pipeline's reference light position: the culled neighbor or an exposed/full-block face.
        BlockPos lightPos = offsetDir == null ? pos : pos.relative(offsetDir);
        return lighter.getLightCoords(state, level, lightPos);
    }

    private static float safeRatio(float value, float reference) {
        return value / Math.max(reference, 1.0E-4F);
    }
}
