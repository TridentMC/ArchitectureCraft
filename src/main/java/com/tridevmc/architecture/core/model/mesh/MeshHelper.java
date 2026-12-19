package com.tridevmc.architecture.core.model.mesh;

import com.tridevmc.architecture.core.math.IVector2Mutable;
import com.tridevmc.architecture.core.math.IVector3;
import com.tridevmc.architecture.core.math.IVector3Immutable;
import com.tridevmc.architecture.core.math.floating.IVector2FMutable;

/**
 * Helper class for calculating data about various parts of a mesh while avoiding unnecessary allocations.
 */
public class MeshHelper {

    /**
     * Calculates the normal of a polygon from the given vertices.
     *
     * @param v0 the first vertex.
     * @param v1 the second vertex.
     * @param v2 the third vertex.
     * @return the normal of the polygon.
     */
    public static IVector3Immutable calculateNormal(IVertex v0, IVertex v1, IVertex v2) {
        return calculateNormal(v0.getPos(), v1.getPos(), v2.getPos());
    }

    /**
     * Calculates the normal of a polygon from the given vertices.
     *
     * @param v0 the first vertex.
     * @param v1 the second vertex.
     * @param v2 the third vertex.
     * @return the normal of the polygon.
     */
    public static IVector3Immutable calculateNormal(IVector3 v0, IVector3 v1, IVector3 v2) {
        var nX = (v1.getY() - v0.getY()) * (v2.getZ() - v0.getZ()) -
                (v1.getZ() - v0.getZ()) * (v2.getY() - v0.getY());
        var nY = (v1.getZ() - v0.getZ()) * (v2.getX() - v0.getX()) -
                (v1.getX() - v0.getX()) * (v2.getZ() - v0.getZ());
        var nZ = (v1.getX() - v0.getX()) * (v2.getY() - v0.getY()) -
                (v1.getY() - v0.getY()) * (v2.getX() - v0.getX());
        var nLength = Math.sqrt(nX * nX + nY * nY + nZ * nZ);
        return IVector3.ofImmutable(nX / nLength, nY / nLength, nZ / nLength);
    }

    /**
     * Wraps the given Vector2 to be within the range of 0.0D to 1.0D, as larger values are not valid for most UV maps.
     *
     * @param uvs the UVs to wrap.
     * @return the wrapped UVs.
     */
    public static IVector2Mutable wrapUVs(IVector2Mutable uvs) {
        var eps = 1e-6;
        if (Double.compare(uvs.u(), 0.0D - eps) < 0 || Double.compare(uvs.u(), 1.0D + eps) > 0) {
            uvs.setU(uvs.u() % 1.0D);
        }
        if (Double.compare(uvs.v(), 0.0D - eps) < 0 || Double.compare(uvs.v(), 1.0D + eps) > 0) {
            uvs.setV(uvs.v() % 1.0D);
        }
        return uvs;
    }

    /**
     * Wraps the given Vector2 to be within the range of 0.0D to 1.0D, as larger values are not valid for most UV maps.
     *
     * @param uvs the UVs to wrap.
     * @return the wrapped UVs.
     */
    public static IVector2FMutable wrapUVs(IVector2FMutable uvs) {
        var eps = 1e-6;
        if (Double.compare(uvs.u(), 0.0D - eps) < 0 || Double.compare(uvs.u(), 1.0D + eps) > 0) {
            uvs.setU(uvs.u() % 1.0D);
        }
        if (Double.compare(uvs.v(), 0.0D - eps) < 0 || Double.compare(uvs.v(), 1.0D + eps) > 0) {
            uvs.setV(uvs.v() % 1.0D);
        }
        return uvs;
    }

    private static final double FULL_FACE_EPSILON = 1.0E-4;

    // Vanilla's FaceInfo corner order for each direction, indexed by FaceDirection.getIndex().
    // Each entry encodes the four corners of a full block face as (firstAxisHigh << 1) | secondAxisHigh,
    // where the in-plane axes are (X, Z) for Y faces, (X, Y) for Z faces, and (Y, Z) for X faces.
    private static final int[][] FULL_FACE_CORNERS = {
            {0b01, 0b00, 0b10, 0b11}, // DOWN
            {0b00, 0b01, 0b11, 0b10}, // UP
            {0b11, 0b10, 0b00, 0b01}, // NORTH
            {0b01, 0b00, 0b10, 0b11}, // SOUTH
            {0b10, 0b00, 0b01, 0b11}, // WEST
            {0b11, 0b01, 0b00, 0b10}  // EAST
    };

    /**
     * Returns the vertex slot order that puts a full block-face quad into vanilla's FaceInfo corner order,
     * or {@code null} if the given vertices do not form a full block face aligned with the given direction.
     * Smooth lighting maps per-vertex ambient occlusion and light values by vertex index, so full block faces
     * must be emitted in this order.
     *
     * @param face      the face direction of the quad.
     * @param x         the x position of each vertex.
     * @param y         the y position of each vertex.
     * @param z         the z position of each vertex.
     * @param minCoord  the coordinate of the block's minimum corner on each axis.
     * @param maxCoord  the coordinate of the block's maximum corner on each axis.
     * @return the slot order, or {@code null} if the quad is not a full block face.
     */
    public static int[] canonicalFullFaceOrder(FaceDirection face, double[] x, double[] y, double[] z,
                                               double minCoord, double maxCoord) {
        if (x.length != 4 || y.length != 4 || z.length != 4) {
            return null;
        }
        int index = face.getIndex();
        int axis = index <= 1 ? 1 : index <= 3 ? 2 : 0;
        int firstAxis = axis == 0 ? 1 : 0;
        int secondAxis = axis == 1 ? 2 : axis == 2 ? 1 : 2;
        double[] axisCoords = new double[4];
        double[] first = new double[4];
        double[] second = new double[4];
        for (int i = 0; i < 4; i++) {
            axisCoords[i] = axis == 0 ? x[i] : axis == 1 ? y[i] : z[i];
            first[i] = firstAxis == 0 ? x[i] : firstAxis == 1 ? y[i] : z[i];
            second[i] = secondAxis == 0 ? x[i] : secondAxis == 1 ? y[i] : z[i];
        }
        for (int i = 1; i < 4; i++) {
            if (Math.abs(axisCoords[i] - axisCoords[0]) > FULL_FACE_EPSILON) {
                return null;
            }
        }
        double minFirst = Math.min(Math.min(first[0], first[1]), Math.min(first[2], first[3]));
        double maxFirst = Math.max(Math.max(first[0], first[1]), Math.max(first[2], first[3]));
        double minSecond = Math.min(Math.min(second[0], second[1]), Math.min(second[2], second[3]));
        double maxSecond = Math.max(Math.max(second[0], second[1]), Math.max(second[2], second[3]));
        if (minFirst > minCoord + FULL_FACE_EPSILON || minSecond > minCoord + FULL_FACE_EPSILON
                || maxFirst < maxCoord - FULL_FACE_EPSILON || maxSecond < maxCoord - FULL_FACE_EPSILON) {
            return null;
        }
        double mid = (minCoord + maxCoord) * 0.5;
        int[] corners = FULL_FACE_CORNERS[index];
        int[] order = new int[4];
        for (int slot = 0; slot < 4; slot++) {
            int target = corners[slot];
            int match = -1;
            for (int i = 0; i < 4; i++) {
                int bits = ((first[i] > mid ? 1 : 0) << 1) | (second[i] > mid ? 1 : 0);
                if (bits == target) {
                    if (match != -1) {
                        return null;
                    }
                    match = i;
                }
            }
            if (match == -1) {
                return null;
            }
            order[slot] = match;
        }
        return order;
    }

}
