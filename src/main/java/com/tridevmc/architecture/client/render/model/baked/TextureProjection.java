package com.tridevmc.architecture.client.render.model.baked;

import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.tridevmc.architecture.core.model.mesh.IPolygonData;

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

    private boolean transformsUV(IPolygon<?> polygon) {
        // Rotating each facet's UVs independently splits a horizontal column into strips.
        return !((polygon.getPolygonData().textureIndex() == 0 ? this.base : this.secondary) && isCurved(polygon));
    }

    public <I, D extends IPolygonData<D>> IMesh<I, D> transform(IMesh<I, D> mesh, ITrans3 frame) {
        if (frame.equals(ITrans3.IDENTITY)) return mesh;
        return !this.base && !this.secondary ? mesh.transform(frame, true) : mesh.transform(frame, this::transformsUV);
    }

    public <I, D extends IPolygonData<D>> IPart<I, D> transform(IPart<I, D> part, ITrans3 frame) {
        if (frame.equals(ITrans3.IDENTITY)) return part;
        return !this.base && !this.secondary ? part.transform(frame, true) : part.transform(frame, this::transformsUV);
    }
}
