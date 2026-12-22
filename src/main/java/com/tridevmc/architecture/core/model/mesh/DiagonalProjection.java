package com.tridevmc.architecture.core.model.mesh;

import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.IVector3;

final class DiagonalProjection {
    private static final double EPS = 1e-6;
    private static final double DIAGONAL = Math.sqrt(0.5);

    private DiagonalProjection() {}

    static boolean matches(IFace<?> face, IVector3 target) {
        var n = face.getNormal();
        if (!isDiagonal(n) || !isDiagonal(target)) {
            return false;
        }
        // Only a plane through the centre can swap projection axes without shifting the UVs.
        for (var vertex : face.getVertices()) {
            var p = vertex.getPos();
            if (Math.abs(n.dot(p) - n.dot(IVector3.BLOCK_CENTER)) > EPS
                    || Math.abs(vertex.getU() - u(n, p, IVector3.BLOCK_CENTER)) > EPS
                    || Math.abs(vertex.getV() - (1 - p.y())) > EPS) {
                return false;
            }
        }
        return true;
    }

    private static boolean isDiagonal(IVector3 n) {
        double x = Math.abs(n.x()), y = Math.abs(n.y()), z = Math.abs(n.z());
        return Math.min(x, Math.min(y, z)) < EPS
                && Math.abs(Math.max(x, Math.max(y, z)) - DIAGONAL) < EPS;
    }

    private static double u(IVector3 n, IVector3 p, IVector3 center) {
        // Prefer X on vertical diagonals so both placements use the same horizontal axis.
        return Math.abs(n.x()) > EPS
                ? 0.5 - Math.signum(n.x()) * (p.z() - center.z())
                : 0.5 + Math.signum(n.z()) * (p.x() - center.x());
    }

    static Vertex transform(IVertex vertex, ITrans3 transform, IVector3 normal, IVector3 center) {
        var p = transform.transformPosImmutable(vertex.getPos());
        var n = transform.transformNormalImmutable(vertex.getNormal());
        return new Vertex(p.x(), p.y(), p.z(), n.x(), n.y(), n.z(),
                u(normal, p, center), 0.5 - (p.y() - center.y()));
    }
}
