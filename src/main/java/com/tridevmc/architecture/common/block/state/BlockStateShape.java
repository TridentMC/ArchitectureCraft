package com.tridevmc.architecture.common.block.state;

import com.google.common.base.Suppliers;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * An extension of {@link BlockStateArchitecture} that provides a cached ShapeOrientation to avoid any lookups.
 */
public class BlockStateShape extends BlockStateArchitecture {

    private final ShapeOrientation cachedOrientation;
    private final Supplier<VoxelShape> cachedCollisionShape;
    private volatile Boolean fullBlockShape;
    private volatile BlockStateShapeLightView occludingLightView;
    private volatile BlockStateShapeLightView transparentLightView;

    public BlockStateShape(BlockShape<?> block, Property<?>[] propertyKeys, Comparable<?>[] propertyValues) {
        this(block, ShapeOrientation::forState, propertyKeys, propertyValues);
    }

    public BlockStateShape(BlockShape<?> block, ShapeOrientation orientation,
                           Property<?>[] propertyKeys, Comparable<?>[] propertyValues) {
        this(block, s -> orientation, propertyKeys, propertyValues);
    }

    public BlockStateShape(BlockShape<?> block, Function<BlockStateShape, ShapeOrientation> orientationFunc,
                           Property<?>[] propertyKeys, Comparable<?>[] propertyValues) {
        super(block, propertyKeys, propertyValues);
        this.cachedOrientation = orientationFunc.apply(this);
        this.cachedCollisionShape = Suppliers.memoize(() -> block.getCollisionShapeForState(this));
        this.postConstruct();
    }

    @NotNull
    public ShapeOrientation getOrientation() {
        return this.cachedOrientation;
    }

    @NotNull
    public VoxelShape getCollisionShape() {
        return this.cachedCollisionShape.get();
    }

    public boolean isFullBlockShape() {
        Boolean full = this.fullBlockShape;
        if (full == null) {
            full = Block.isShapeFullBlock(this.getShape());
            this.fullBlockShape = full;
        }
        return full;
    }

    public BlockState getLightView(boolean occludes) {
        BlockStateShapeLightView view = occludes ? this.occludingLightView : this.transparentLightView;
        if (view == null) {
            synchronized (this) {
                view = occludes ? this.occludingLightView : this.transparentLightView;
                if (view == null) {
                    view = new BlockStateShapeLightView(this, occludes);
                    if (occludes) {
                        this.occludingLightView = view;
                    } else {
                        this.transparentLightView = view;
                    }
                }
            }
        }
        return view;
    }

}
