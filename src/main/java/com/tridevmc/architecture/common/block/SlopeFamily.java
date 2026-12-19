package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.shape.EnumShape;

import java.util.Optional;

enum SlopeFamily {
    ROOF(EnumShape.ROOF_TILE, EnumShape.ROOF_INNER_CORNER, EnumShape.ROOF_OUTER_CORNER),
    STAIRS(EnumShape.STAIRS, EnumShape.STAIRS_INNER_CORNER, EnumShape.STAIRS_OUTER_CORNER);

    private final EnumShape slope;
    private final EnumShape inner;
    private final EnumShape outer;

    SlopeFamily(EnumShape slope, EnumShape inner, EnumShape outer) {
        this.slope = slope;
        this.inner = inner;
        this.outer = outer;
    }

    static Optional<SlopeFamily> ofShape(EnumShape shape) {
        return switch (shape) {
            case ROOF, ROOF_TILE, ROOF_INNER_CORNER, ROOF_OUTER_CORNER, ROOF_RIDGE, ROOF_VALLEY,
                 ROOF_SMART_RIDGE, ROOF_SMART_VALLEY -> Optional.of(ROOF);
            case STAIRS_SMART, STAIRS, STAIRS_INNER_CORNER, STAIRS_OUTER_CORNER -> Optional.of(STAIRS);
            default -> Optional.empty();
        };
    }

    static boolean supportsProfiles(EnumShape shape) {
        return shape == EnumShape.ROOF || shape == EnumShape.STAIRS_SMART;
    }

    boolean supportsProfile(EnumShape shape) {
        return switch (this) {
            case ROOF -> shape == EnumShape.ROOF || shape == EnumShape.ROOF_TILE
                    || shape == EnumShape.ROOF_INNER_CORNER || shape == EnumShape.ROOF_OUTER_CORNER;
            case STAIRS -> shape == EnumShape.STAIRS_SMART || shape == EnumShape.STAIRS
                    || shape == EnumShape.STAIRS_INNER_CORNER || shape == EnumShape.STAIRS_OUTER_CORNER;
        };
    }

    boolean supportsMount(EnumShape shape) {
        return switch (this) {
            case ROOF -> supportsProfile(shape) || shape == EnumShape.ROOF_RIDGE || shape == EnumShape.ROOF_VALLEY
                    || shape == EnumShape.ROOF_SMART_RIDGE || shape == EnumShape.ROOF_SMART_VALLEY;
            case STAIRS -> supportsProfile(shape);
        };
    }

    EnumShape geometry(BlockSmartSlope.Profile profile) {
        return switch (profile) {
            case SLOPE -> this.slope;
            case INNER, INNER_TURNED -> this.inner;
            case OUTER, OUTER_TURNED -> this.outer;
        };
    }
}
