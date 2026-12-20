package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.IdentityHashMap;
import java.util.Map;

// Recolors shape quads with per-vertex lighting. Every returned quad uses the flat pipeline (UP shade override,
// ambient occlusion off) so all renderers interpolate the same baked colors and multiply them by the block lightmap.
public final class ShapeDynamicLighting {
    private static final ThreadLocal<FlatWorkspace> FLAT_WORKSPACES = ThreadLocal.withInitial(FlatWorkspace::new);

    private ShapeDynamicLighting() {
    }

    public static IBakedQuadContainer recolor(IBakedQuadContainer base, BlockGetter level, @Nullable BlockPos pos,
                                              @Nullable BlockState state) {
        if (!canRecolor(base, level, pos, state)) {
            return base;
        }
        var mc = Minecraft.getInstance();
        return recolor(base, level, pos, state, mc.options.ambientOcclusion().get(),
                mc.gameRenderer.gameRenderState().lightmapRenderState);
    }

    static IBakedQuadContainer recolor(IBakedQuadContainer base, BlockGetter level, @Nullable BlockPos pos,
                                       @Nullable BlockState state, boolean smoothLighting,
                                       LightmapRenderState lightmapState) {
        if (!canRecolor(base, level, pos, state)) {
            return base;
        }
        var allQuads = base.allQuads();
        var tintLevel = (BlockAndTintGetter) level;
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
            ShapeSmoothLighting.apply(allQuads, cullDirs, tintLevel, pos, state, lightmapState, replacements);
        } else {
            var workspace = FLAT_WORKSPACES.get();
            for (var quad : allQuads) {
                replacements.put(quad, recolorFlat(quad, tintLevel, workspace));
            }
        }
        return new BakedQuadContainer(
                replaceQuads(allQuads, replacements),
                replaceQuads(base.generalQuads(), replacements),
                replaceQuads(base.northQuads(), replacements),
                replaceQuads(base.southQuads(), replacements),
                replaceQuads(base.eastQuads(), replacements),
                replaceQuads(base.westQuads(), replacements),
                replaceQuads(base.upQuads(), replacements),
                replaceQuads(base.downQuads(), replacements)
        );
    }

    private static boolean canRecolor(IBakedQuadContainer base, BlockGetter level, @Nullable BlockPos pos,
                                      @Nullable BlockState state) {
        return !base.allQuads().isEmpty() && pos != null && state != null && level != BlockAndTintGetter.EMPTY
                && level instanceof BlockAndTintGetter;
    }

    private static void collectCullDirs(Map<BakedQuad, Direction> cullDirs, ImmutableList<BakedQuad> quads,
                                         @Nullable Direction cullDir) {
        for (var quad : quads) {
            if (!cullDirs.containsKey(quad)) {
                cullDirs.put(quad, cullDir);
            }
        }
    }

    private static ImmutableList<BakedQuad> replaceQuads(ImmutableList<BakedQuad> quads,
                                                         Map<BakedQuad, BakedQuad> replacements) {
        if (quads.isEmpty()) {
            return quads;
        }
        var result = ImmutableList.<BakedQuad>builderWithExpectedSize(quads.size());
        for (var quad : quads) {
            result.add(replacements.getOrDefault(quad, quad));
        }
        return result.build();
    }

    private static BakedQuad recolorFlat(BakedQuad quad, BlockAndTintGetter level, FlatWorkspace workspace) {
        geometricNormal(quad, workspace.normal);
        CardinalLighting cardinalLighting = level.cardinalLighting();
        float shade = directionalShade(workspace.normal[0], workspace.normal[1], workspace.normal[2], cardinalLighting);
        // The flat pipeline applies the cardinal UP factor to baked colors; divide it out so the shade stays final.
        float renderShade = Math.max(cardinalLighting.byFace(Direction.UP), 1.0E-4F);
        int gray = scale(shade / renderShade);
        int flatColor = packColor(gray, gray, gray);
        for (int v = 0; v < BakedQuad.VERTEX_COUNT; v++) {
            workspace.colors[v] = flatColor;
        }
        return buildQuad(quad, quad.materialInfo().lightEmission(), workspace.colors);
    }

    static BakedQuad buildQuad(BakedQuad quad, int emission, int[] colors) {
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

    static int packColor(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int shadeColor(float nx, float ny, float nz, CardinalLighting lighting) {
        float length = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1.0E-6F) {
            return -1;
        }
        int gray = scale(directionalShade(nx, ny, nz, lighting));
        return packColor(gray, gray, gray);
    }

    static int scale(float value) {
        return Mth.clamp((int) (value * 255.0F + 0.5F), 0, 255);
    }

    static float directionalShade(float nx, float ny, float nz, CardinalLighting lighting) {
        float length = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 1.0E-7F) {
            nx /= length;
            ny /= length;
            nz /= length;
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
        float length = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 1.0E-7F) {
            out[0] = nx / length;
            out[1] = ny / length;
            out[2] = nz / length;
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
        length = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (length > 1.0E-7F) {
            out[0] = sx / length;
            out[1] = sy / length;
            out[2] = sz / length;
            return;
        }
        out[0] = 0.0F;
        out[1] = 1.0F;
        out[2] = 0.0F;
    }

    private static final class FlatWorkspace {
        final float[] normal = new float[3];
        final int[] colors = new int[4];
    }
}
