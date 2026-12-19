package com.tridevmc.architecture.core.math;

import com.tridevmc.architecture.core.math.integer.IVector3iImmutable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Clusters points within a fixed Euclidean tolerance using a spatial hash.
 * <p>
 * Each point passed to {@link #snap(IVector3)} returns a canonical representative for its cluster;
 * repeated or nearby points resolve to the same representative.
 */
public final class PointSnapper {
    private final double tolerance;
    private final double toleranceSquared;
    private final Map<IVector3iImmutable, List<IVector3Immutable>> cells = new HashMap<>();

    public PointSnapper(double tolerance) {
        if (!(tolerance > 0) || Double.isInfinite(tolerance)) {
            throw new IllegalArgumentException("Tolerance must be finite and positive");
        }
        this.tolerance = tolerance;
        this.toleranceSquared = tolerance * tolerance;
    }

    public IVector3Immutable snap(IVector3 vector) {
        int cx = this.cellCoordinate(vector.x());
        int cy = this.cellCoordinate(vector.y());
        int cz = this.cellCoordinate(vector.z());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var candidates = this.cells.get(IVector3iImmutable.of(cx + dx, cy + dy, cz + dz));
                    if (candidates == null) {
                        continue;
                    }
                    for (var candidate : candidates) {
                        if (withinTolerance(vector, candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        }
        var snapped = IVector3.ofImmutable(vector);
        this.cells.computeIfAbsent(IVector3iImmutable.of(cx, cy, cz), ignored -> new ArrayList<>()).add(snapped);
        return snapped;
    }

    private int cellCoordinate(double coordinate) {
        return (int) Math.floor(coordinate / this.tolerance);
    }

    private boolean withinTolerance(IVector3 a, IVector3 b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz <= this.toleranceSquared;
    }
}
