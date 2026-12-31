package com.tridevmc.architecture.client.render.model.baked;

import com.tridevmc.architecture.core.model.mesh.IVertex;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Vector3fc;

import java.util.List;

public record TextureTile(BakedQuad.MaterialInfo material, float left, float top, float right, float bottom,
                          long topLeft, long topRight, long bottomLeft) {

    public static TextureTile from(BakedQuad quad) {
        var face = quad.direction();
        var u = u(face, quad.position0());
        var v = v(face, quad.position0());
        var oppositeU = u(face, quad.position2());
        var oppositeV = v(face, quad.position2());
        // Rotated models can start at any corner.
        int start = u < oppositeU ? (v < oppositeV ? 0 : 3) : (v < oppositeV ? 1 : 2);
        return new TextureTile(quad.materialInfo(), Math.min(u, oppositeU), Math.min(v, oppositeV),
                Math.max(u, oppositeU), Math.max(v, oppositeV), quad.packedUV(start),
                quad.packedUV((start + 3) % 4), quad.packedUV((start + 1) % 4));
    }

    private static float u(Direction face, Vector3fc pos) {
        return switch (face) {
            case NORTH -> 1 - pos.x();
            case EAST -> 1 - pos.z();
            case WEST -> pos.z();
            default -> pos.x();
        };
    }

    private static float v(Direction face, Vector3fc pos) {
        return switch (face) {
            case UP -> pos.z();
            case DOWN -> 1 - pos.z();
            default -> 1 - pos.y();
        };
    }

    public static boolean coversFace(List<TextureTile> tiles) {
        // Cutouts and overlapping details would leave gaps or double the geometry.
        float area = 0;
        for (int i = 0; i < tiles.size(); i++) {
            var tile = tiles.get(i);
            if (tile.left >= tile.right || tile.top >= tile.bottom || tile.left < 0 || tile.top < 0
                    || tile.right > 1 || tile.bottom > 1) {
                return false;
            }
            for (int j = 0; j < i; j++) {
                var other = tiles.get(j);
                if (tile.left < other.right && tile.right > other.left
                        && tile.top < other.bottom && tile.bottom > other.top) {
                    return false;
                }
            }
            area += (tile.right - tile.left) * (tile.bottom - tile.top);
        }
        return Math.abs(area - 1F) < 1.0E-4F;
    }

    List<IVertex> clip(List<IVertex> vertices) {
        if (this.left > 0) vertices = TextureClipper.clip(vertices, IVertex::getU, this.left, true);
        if (this.right < 1) vertices = TextureClipper.clip(vertices, IVertex::getU, this.right, false);
        if (this.top > 0) vertices = TextureClipper.clip(vertices, IVertex::getV, this.top, true);
        if (this.bottom < 1) vertices = TextureClipper.clip(vertices, IVertex::getV, this.bottom, false);
        return vertices;
    }

    long uv(IVertex vertex) {
        float u = Mth.clamp((float) ((vertex.getU() - this.left) / (this.right - this.left)), 0F, 1F);
        float v = Mth.clamp((float) ((vertex.getV() - this.top) / (this.bottom - this.top)), 0F, 1F);
        float u0 = UVPair.unpackU(this.topLeft);
        float v0 = UVPair.unpackV(this.topLeft);
        return UVPair.pack(u0 + u * (UVPair.unpackU(this.topRight) - u0) + v * (UVPair.unpackU(this.bottomLeft) - u0),
                v0 + u * (UVPair.unpackV(this.topRight) - v0) + v * (UVPair.unpackV(this.bottomLeft) - v0));
    }
}
