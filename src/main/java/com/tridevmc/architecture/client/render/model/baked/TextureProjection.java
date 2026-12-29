package com.tridevmc.architecture.client.render.model.baked;

import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IFace;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.IPolygonData;
import com.google.common.collect.ImmutableList;

import java.util.List;

public record TextureProjection(boolean base, boolean secondary) {
    public static final TextureProjection WORLD = new TextureProjection(false, false);
    public static final TextureProjection WRAPPED = new TextureProjection(true, true);
    public static final double NORMAL_EPSILON = 0.01;

    public static boolean isCurved(IPolygon<?> polygon) {
        var normal = polygon.getVertex(0).getNormal();
        for (int i = 1; i < polygon.getVertexCount(); i++) {
            if (normal.distanceSquared(polygon.getVertex(i).getNormal()) > NORMAL_EPSILON * NORMAL_EPSILON) return true;
        }
        return false;
    }

    private boolean wraps(IPolygon<?> polygon) {
        return (polygon.getPolygonData().textureIndex() == 0 ? this.base : this.secondary) && isCurved(polygon);
    }

    public <D extends IPolygonData<D>> List<IPolygon<D>> polygons(IFace<D> face, ITrans3 frame) {
        var source = face.getPolygons();
        if (frame.equals(ITrans3.IDENTITY)) return source;
        if (!this.base && !this.secondary) return face.transform(frame, true).getPolygons();
        // Rotating each facet's UVs independently splits a horizontal column into strips.
        boolean wrap = wraps(source.getFirst());
        var placed = face.transform(frame, !wrap).getPolygons();
        for (int i = 1; i < source.size(); i++) {
            if (wraps(source.get(i)) == wrap) continue;
            // A face can share vertices between a curved band and a flat cap.
            var other = face.transform(frame, wrap).getPolygons();
            var result = ImmutableList.<IPolygon<D>>builderWithExpectedSize(source.size());
            for (int j = 0; j < source.size(); j++) {
                result.add(wraps(source.get(j)) == wrap ? placed.get(j) : other.get(j));
            }
            return result.build();
        }
        return placed;
    }
}
