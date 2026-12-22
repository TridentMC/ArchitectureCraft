package com.tridevmc.architecture.common.shape.transformation;

import com.tridevmc.architecture.common.shape.orientation.EnumPlacementAnchor;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyAnchor;
import com.tridevmc.architecture.core.math.ITrans3;

import org.jetbrains.annotations.NotNull;

public final class ShapeTransformationResolverNewel implements IShapeTransformationResolver {

    public static final ShapeTransformationResolverNewel INSTANCE = new ShapeTransformationResolverNewel();

    private static final double CENTERING_DISTANCE = 0.375;

    private ShapeTransformationResolverNewel() {
    }

    @Override
    public @NotNull ITrans3 resolve(@NotNull ShapeOrientation orientation) {
        var base = ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(orientation);
        var anchor = orientation.getValue(ShapeOrientationPropertyAnchor.INSTANCE);
        if (anchor == null || anchor.value() != EnumPlacementAnchor.CENTER) {
            return base;
        }
        return ITrans3.ofImmutable(base.matrix().asMutable().translate(CENTERING_DISTANCE, 0, -CENTERING_DISTANCE));
    }
}
