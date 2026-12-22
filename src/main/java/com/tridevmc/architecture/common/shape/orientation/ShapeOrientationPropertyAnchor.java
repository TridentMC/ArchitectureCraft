package com.tridevmc.architecture.common.shape.orientation;

import java.util.List;

public class ShapeOrientationPropertyAnchor extends ShapeOrientationProperty<EnumPlacementAnchor> {

    public final static ShapeOrientationPropertyAnchor INSTANCE = new ShapeOrientationPropertyAnchor();

    protected ShapeOrientationPropertyAnchor() {
        super("anchor", EnumPlacementAnchor.class, List.of(EnumPlacementAnchor.CORNER, EnumPlacementAnchor.CENTER));
    }

    public static Value<EnumPlacementAnchor> of(EnumPlacementAnchor value) {
        return INSTANCE.findValue(value);
    }

}
