package com.tridevmc.architecture.client.render.model.baked;

import com.tridevmc.architecture.core.math.IVector3;
import com.tridevmc.architecture.core.model.mesh.IVertex;
import com.tridevmc.architecture.core.model.mesh.Vertex;
import com.google.common.collect.Lists;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.ToDoubleFunction;

final class TextureClipper {
    private TextureClipper() {}

    static boolean needsDiagonal(List<IVertex> vertices) {
        if (vertices.size() != 4) {
            return false;
        }
        // Flipping the diagonal can fill a concave arch or distort its UVs.
        var a = vertices.get(0);
        var b = vertices.get(1);
        var c = vertices.get(2);
        var d = vertices.get(3);
        return a.getX() + c.getX() != b.getX() + d.getX()
                || a.getY() + c.getY() != b.getY() + d.getY()
                || a.getZ() + c.getZ() != b.getZ() + d.getZ()
                || a.getU() + c.getU() != b.getU() + d.getU()
                || a.getV() + c.getV() != b.getV() + d.getV();
    }

    static List<IVertex> clip(List<IVertex> vertices, ToDoubleFunction<IVertex> axis,
                              double boundary, boolean keepGreater) {
        if (vertices.isEmpty()) {
            return List.of();
        }
        boolean inside = false;
        boolean outside = false;
        for (var vertex : vertices) {
            double distance = axis.applyAsDouble(vertex) - boundary;
            inside |= keepGreater ? distance > 0 : distance < 0;
            outside |= keepGreater ? distance < 0 : distance > 0;
        }
        if (!outside && (inside || keepGreater)) {
            return vertices;
        }
        if (!inside) {
            return List.of();
        }
        var result = Lists.<IVertex>newArrayListWithCapacity(vertices.size() + 1);
        var previous = vertices.getLast();
        double from = axis.applyAsDouble(previous) - boundary;
        for (var current : vertices) {
            double to = axis.applyAsDouble(current) - boundary;
            if (from * to < 0) {
                result.add(interpolate(previous, current, from / (from - to)));
            }
            if (keepGreater ? to >= 0 : to <= 0) {
                result.add(current);
            }
            previous = current;
            from = to;
        }
        return result;
    }

    private static IVertex interpolate(IVertex a, IVertex b, double t) {
        var normal = IVector3.ofMutable(Mth.lerp(t, a.getNormalX(), b.getNormalX()),
                Mth.lerp(t, a.getNormalY(), b.getNormalY()),
                Mth.lerp(t, a.getNormalZ(), b.getNormalZ())).normalize();
        return new Vertex(Mth.lerp(t, a.getX(), b.getX()), Mth.lerp(t, a.getY(), b.getY()),
                Mth.lerp(t, a.getZ(), b.getZ()), normal.x(), normal.y(), normal.z(),
                Mth.lerp(t, a.getU(), b.getU()), Mth.lerp(t, a.getV(), b.getV()));
    }
}
