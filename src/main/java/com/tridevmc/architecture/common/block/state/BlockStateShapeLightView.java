package com.tridevmc.architecture.common.block.state;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A transient, material-aware view of a shape state used only by lighting code.
 * It is never registered as a world block state and never persisted.
 */
final class BlockStateShapeLightView extends BlockState {
    private final boolean occludes;
    private final VoxelShape occlusionShape;
    private final boolean solidRender;
    private final boolean propagatesSkylightDown;
    private final int lightDampening;

    BlockStateShapeLightView(BlockStateShape source, boolean occludes) {
        super(source.getBlock(), new Property<?>[0], new Comparable<?>[0]);
        this.occludes = occludes;
        VoxelShape geometry = source.getShape();
        boolean fullGeometry = Block.isShapeFullBlock(geometry);
        this.occlusionShape = occludes ? geometry : Shapes.empty();
        this.solidRender = occludes && fullGeometry;
        this.propagatesSkylightDown = !fullGeometry;
        this.lightDampening = this.solidRender ? 15 : (this.propagatesSkylightDown ? 0 : 1);
    }

    @Override
    public boolean canOcclude() {
        return this.occludes;
    }

    @Override
    public boolean useShapeForLightOcclusion() {
        return this.occludes;
    }

    @Override
    public VoxelShape getOcclusionShape() {
        return this.occlusionShape;
    }

    @Override
    public VoxelShape getFaceOcclusionShape(Direction direction) {
        return this.occlusionShape.isEmpty()
                ? Shapes.empty()
                : this.occlusionShape.getFaceShape(direction);
    }

    @Override
    public int getLightDampening() {
        return this.lightDampening;
    }

    @Override
    public boolean propagatesSkylightDown() {
        return this.propagatesSkylightDown;
    }

    @Override
    public boolean isSolidRender() {
        return this.solidRender;
    }

    @Override
    public boolean isLightPermeable() {
        return !this.solidRender || this.lightDampening == 0;
    }
}
