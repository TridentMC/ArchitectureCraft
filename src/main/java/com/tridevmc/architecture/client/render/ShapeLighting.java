package com.tridevmc.architecture.client.render;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

public final class ShapeLighting {
    private static final float BOUNDARY_EPSILON = 1.0E-4F;

    private ShapeLighting() {
    }

    /// Applies flat shape shading. A light coordinate other than -1 marks a culled direction quad and uses that
    /// neighbor sample; -1 resolves the light position from the quad geometry like vanilla flat lighting.
    public static void prepareFlat(BlockAndTintGetter level, BlockState state, BlockPos pos, int lightCoords,
                                   BakedQuad quad, QuadInstance output) {
        CardinalLighting cardinal = level.cardinalLighting();
        Direction direction = quad.direction();
        Direction override = quad.materialInfo().shadeDirectionOverride();
        boolean faceCubic = lightCoords == -1 && isFaceCubic(level, state, pos, quad);
        Direction shaded = override != null ? override : direction;

        float shade;
        int packedLight;
        if (lightCoords != -1 || faceCubic) {
            shade = cardinal.byFace(shaded);
            BlockPos lightPos = lightCoords != -1 ? pos : pos.relative(direction);
            packedLight = lightCoords != -1 ? lightCoords
                    : LightCoordsUtil.getLightCoords(LightCoordsUtil.BrightnessGetter.DEFAULT, level, state, lightPos);
        } else {
            shade = override != null ? cardinal.byFace(override) : geometricShade(quad, cardinal);
            packedLight = LightCoordsUtil.getLightCoords(LightCoordsUtil.BrightnessGetter.DEFAULT, level, state, pos);
        }

        output.setLightCoords(packedLight);
        output.setColor(ARGB.gray(Mth.clamp(shade, 0.0F, 1.0F)));
    }

    private static boolean isFaceCubic(BlockAndTintGetter level, BlockState state, BlockPos pos, BakedQuad quad) {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            Vector3fc p = quad.position(i);
            minX = Math.min(minX, p.x());
            minY = Math.min(minY, p.y());
            minZ = Math.min(minZ, p.z());
            maxX = Math.max(maxX, p.x());
            maxY = Math.max(maxY, p.y());
            maxZ = Math.max(maxZ, p.z());
        }
        boolean parallel = switch (quad.direction().getAxis()) {
            case X -> minX == maxX;
            case Y -> minY == maxY;
            case Z -> minZ == maxZ;
        };
        if (!parallel) {
            return false;
        }
        boolean boundary = switch (quad.direction()) {
            case DOWN -> minY < BOUNDARY_EPSILON;
            case UP -> maxY > 1.0F - BOUNDARY_EPSILON;
            case NORTH -> minZ < BOUNDARY_EPSILON;
            case SOUTH -> maxZ > 1.0F - BOUNDARY_EPSILON;
            case WEST -> minX < BOUNDARY_EPSILON;
            case EAST -> maxX > 1.0F - BOUNDARY_EPSILON;
        };
        return boundary || state.isCollisionShapeFullBlock(level, pos);
    }

    private static float normalShade(float nx, float ny, float nz, CardinalLighting cardinal) {
        float sum = 0.0F;
        float total = 0.0F;
        if (nx != 0.0F) {
            float weight = Math.abs(nx);
            sum += weight * cardinal.byFace(nx > 0.0F ? Direction.EAST : Direction.WEST);
            total += weight;
        }
        if (ny != 0.0F) {
            float weight = Math.abs(ny);
            sum += weight * cardinal.byFace(ny > 0.0F ? Direction.UP : Direction.DOWN);
            total += weight;
        }
        if (nz != 0.0F) {
            float weight = Math.abs(nz);
            sum += weight * cardinal.byFace(nz > 0.0F ? Direction.SOUTH : Direction.NORTH);
            total += weight;
        }
        return total == 0.0F ? 1.0F : sum / total;
    }

    private static float geometricShade(BakedQuad quad, CardinalLighting cardinal) {
        Vector3fc p0 = quad.position(0);
        Vector3fc p1 = quad.position(1);
        Vector3fc p2 = quad.position(2);
        Vector3fc p3 = quad.position(3);
        float dx0 = p2.x() - p0.x();
        float dy0 = p2.y() - p0.y();
        float dz0 = p2.z() - p0.z();
        float dx1 = p3.x() - p1.x();
        float dy1 = p3.y() - p1.y();
        float dz1 = p3.z() - p1.z();
        float nx = dy0 * dz1 - dz0 * dy1;
        float ny = dz0 * dx1 - dx0 * dz1;
        float nz = dx0 * dy1 - dy0 * dx1;
        if (nx * nx + ny * ny + nz * nz <= 1.0E-14F) {
            Direction direction = quad.direction();
            nx = direction.getStepX();
            ny = direction.getStepY();
            nz = direction.getStepZ();
        }
        return normalShade(nx, ny, nz, cardinal);
    }
}
