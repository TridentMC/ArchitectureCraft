package com.tridevmc.architecture.common.block;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.RoofSections;
import com.tridevmc.architecture.common.shape.RoofSections.Edge;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.physics.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class BlockRoof extends BlockSmartSlope {
    private static final IntegerProperty JOINT = IntegerProperty.create("joins", 0, 15);
    private static final IntegerProperty SLOPE = IntegerProperty.create("joins", 0, 3);

    public BlockRoof(EnumShape shape) {
        super(shape);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        if (this.getShape() != null) {
            builder.add(this.joins());
        }
    }

    private IntegerProperty joins() {
        return RoofSections.joint(this.getShape()) ? JOINT : SLOPE;
    }

    @Override
    public BlockState resolve(BlockGetter level, BlockPos pos, BlockStateShape state) {
        var roof = (BlockStateShape) super.resolve(level, pos, state);
        var shape = this.getGeometryShape(roof);
        var frame = roof.getTransform();
        var up = frame.transformDirection(Direction.UP);
        int joins = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = RoofSections.edge(shape, side);
            if (edge != Edge.LOW && edge != Edge.HIGH) {
                continue;
            }
            var direction = frame.transformDirection(side);
            if (level.getBlockState(pos.relative(direction)) instanceof BlockStateShape neighbor
                    && neighbor.getBlock() instanceof BlockShape<?> block
                    && neighbor.getTransform().transformDirection(Direction.UP) == up) {
                var other = block.getGeometryShape(neighbor);
                var opposite = Edge.NONE;
                for (var back : Direction.Plane.HORIZONTAL) {
                    if (neighbor.getTransform().transformDirection(back) == direction.getOpposite()) {
                        opposite = RoofSections.edge(other, back);
                        break;
                    }
                }
                if ((RoofSections.joint(shape) || RoofSections.joint(other)) && edge == opposite
                        || edge == Edge.LOW && opposite == Edge.RIDGE
                        || edge == Edge.HIGH && opposite == Edge.VALLEY) {
                    joins |= RoofSections.bit(shape, side);
                }
            }
        }
        return roof.setValue(this.joins(), joins);
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        var links = new ArrayList<IShapeConnections.Link>(super.connections(level, pos, state));
        var sections = this.sections(state);
        if (sections != null) {
            var transform = state.getTransform();
            for (var side : sections.joinedSides()) {
                var neighbor = pos.relative(transform.transformDirection(side));
                if (level.hasChunkAt(neighbor)) {
                    links.add(new IShapeConnections.Link(neighbor, IShapeConnections.EnumConnectionKind.CONNECTED));
                }
            }
        }
        return links;
    }

    @Override
    public Optional<IVoxelizer> getDebugVoxelizer(BlockStateShape state) {
        var sections = this.sections(state);
        return sections != null ? Optional.of(sections.selection()) : super.getDebugVoxelizer(state);
    }

    public @Nullable RoofSections sections(BlockStateShape state) {
        int joins = state.getValue(this.joins());
        return joins == 0 && !RoofSections.joint(this.getShape()) ? null : RoofSections.of(this.getGeometryShape(state), joins);
    }

    @Override
    public IMesh<String, PolygonData> getMeshForState(BlockStateShape state) {
        var parts = this.sections(state);
        return parts == null ? super.getMeshForState(state) : parts.mesh();
    }

    @Override
    public CompletableFuture<ImmutableList<AABB>> getBoxesForState(BlockStateArchitecture state) {
        var parts = state instanceof BlockStateShape roof ? this.sections(roof) : null;
        if (parts == null) {
            return super.getBoxesForState(state);
        }
        var transform = this.getTransformForState(state);
        return parts.selection().voxelize().thenApply(boxes -> boxes.stream()
                .map(transform::transformAABB).collect(ImmutableList.toImmutableList()));
    }

    @Override
    public VoxelShape getCollisionShapeForState(BlockStateShape state) {
        var parts = this.sections(state);
        return parts == null ? super.getCollisionShapeForState(state)
                : ShapeCollision.fromBoxes(parts.collision(), state.getTransform());
    }
}
