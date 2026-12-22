package com.tridevmc.architecture.common.shape.orientation;

import net.minecraft.util.StringRepresentable;

public enum EnumPlacementAnchor implements StringRepresentable {
    CORNER("corner"),
    CENTER("center");

    private final String name;

    EnumPlacementAnchor(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
