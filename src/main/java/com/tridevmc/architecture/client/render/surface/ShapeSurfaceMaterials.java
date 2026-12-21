package com.tridevmc.architecture.client.render.surface;

import java.util.Objects;

/**
 * Holds the replaceable singleton that resolves connected/dynamic surface materials for shapes.
 * Drops replace {@link #provider} during load; the render path reads it once per bake.
 */
public final class ShapeSurfaceMaterials {

    public static volatile SurfaceMaterialProvider provider = SurfaceMaterialProvider.DEFAULT;

    private ShapeSurfaceMaterials() {
    }

    /**
     * Replaces the default provider with a drop's singleton implementation.
     *
     * @param implementation the provider singleton.
     */
    public static void replace(SurfaceMaterialProvider implementation) {
        Objects.requireNonNull(implementation);
        if (provider != SurfaceMaterialProvider.DEFAULT && provider != implementation) {
            throw new IllegalStateException("Surface material provider already replaced by "
                    + provider.getClass().getName());
        }
        provider = implementation;
    }

}
