package com.tridevmc.architecture.common.block;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

public final class BlockSmartWindow extends BlockWindow {
    public BlockSmartWindow(EnumShape shape) {
        super(shape);
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        var links = new ArrayList<IShapeConnections.Link>(super.connections(level, pos, state));
        links.addAll(SmartWindowConnections.supportLinks(level, pos, state));
        return links;
    }

    @Override
    public ImmutableList<IPart<String, PolygonData>> getMeshPartsForState(BlockStateShape state) {
        return this.meshParts(state, SmartWindowConnections.preview(this.getShape(), state.getValue(GLAZED)));
    }

    @Override
    protected ImmutableList<String> partNames(BlockGetter level, BlockPos pos, BlockStateShape state) {
        return SmartWindowConnections.parts(level, pos, state);
    }

    @Override
    protected boolean isCollisionShapeFullBlock(BlockState state, BlockGetter level, BlockPos pos) {
        // Even a glazed four-way intersection leaves the corners open.
        return false;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state instanceof BlockStateShape window) {
            var bounds = this.connectedBounds(level, pos, window);
            if (bounds != null) {
                return bounds.selection();
            }
        }
        return super.getShape(state, level, pos, context);
    }
}
