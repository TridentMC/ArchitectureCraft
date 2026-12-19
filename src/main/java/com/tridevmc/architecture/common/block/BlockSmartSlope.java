package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointedWithSpin;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class BlockSmartSlope extends BlockShape<BlockSmartSlope> implements IShapeConnections {
    private static final EnumProperty<Profile> PROFILE = EnumProperty.create("profile", Profile.class);
    private static final IMatrix4Immutable TURN = IMatrix4Immutable.ofRotationXYZ(0.5, 0.5, 0.5, 0, 90, 0);

    public BlockSmartSlope(EnumShape shape) {
        super(shape);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        if (this.hasCorners()) {
            builder.add(PROFILE);
        }
    }

    private boolean hasCorners() {
        return this.getShape() == EnumShape.ROOF || this.getShape() == EnumShape.STAIRS_SMART;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state instanceof BlockStateShape roof ? this.resolve(context.getLevel(), context.getClickedPos(), roof) : state;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return state instanceof BlockStateShape roof ? this.resolve(level, pos, roof)
                : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    public EnumShape getGeometryShape(BlockStateShape state) {
        return this.hasCorners() ? this.geometry(state.getValue(PROFILE)) : this.getShape();
    }

    @Override
    public List<EnumShape> getProfileGeometries() {
        if (!this.hasCorners()) {
            return List.of();
        }
        return Arrays.stream(Profile.values()).map(this::geometry).distinct().toList();
    }

    private EnumShape geometry(Profile profile) {
        return switch (profile) {
            case SLOPE -> this.getShape().getDefaultGeometry();
            case INNER, INNER_TURNED -> this.getShape() == EnumShape.ROOF ? EnumShape.ROOF_INNER_CORNER : EnumShape.STAIRS_INNER_CORNER;
            case OUTER, OUTER_TURNED -> this.getShape() == EnumShape.ROOF ? EnumShape.ROOF_OUTER_CORNER : EnumShape.STAIRS_OUTER_CORNER;
        };
    }

    @Override
    public ITrans3Immutable getTransformForState(BlockStateArchitecture state) {
        var transform = super.getTransformForState(state);
        return this.hasCorners() && state.getValue(PROFILE).turn
                ? ITrans3.ofImmutable(transform.matrix().asMutable().mul(TURN)) : transform;
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        if (this.getShape() != EnumShape.ROOF && this.getShape() != EnumShape.STAIRS_SMART) {
            return List.of();
        }
        return SlopeConnectionLinks.links(this, level, pos, state);
    }

    public BlockState resolve(BlockGetter level, BlockPos pos, BlockStateShape state) {
        if (!this.hasCorners()) {
            return state;
        }
        var orientation = frame(state);
        var up = orientation.transformDirection(Direction.UP);
        var uphill = orientation.transformDirection(Direction.EAST);
        var south = orientation.transformDirection(Direction.SOUTH);
        var uphillNeighbor = this.uphillAt(level, pos.relative(uphill), up);
        if (uphillNeighbor != null && uphillNeighbor.getAxis() != uphill.getAxis()
                && this.uphillAt(level, pos.relative(uphillNeighbor.getOpposite()), up) != uphill) {
            return state.setValue(PROFILE, uphillNeighbor == south ? Profile.OUTER : Profile.OUTER_TURNED);
        }
        var downhillNeighbor = this.uphillAt(level, pos.relative(uphill.getOpposite()), up);
        if (downhillNeighbor != null && downhillNeighbor.getAxis() != uphill.getAxis()
                && this.uphillAt(level, pos.relative(downhillNeighbor), up) != uphill) {
            return state.setValue(PROFILE, downhillNeighbor == south ? Profile.INNER : Profile.INNER_TURNED);
        }
        return state.setValue(PROFILE, Profile.SLOPE);
    }

    private @Nullable Direction uphillAt(BlockGetter level, BlockPos pos, Direction up) {
        if (!(level.getBlockState(pos) instanceof BlockStateShape state)
                || !(state.getBlock() instanceof BlockShape<?> block)
                || (block.getShape() != this.getShape() && block.getShape() != this.getShape().getDefaultGeometry())) {
            return null;
        }
        var transform = frame(state);
        return transform.transformDirection(Direction.UP) == up ? transform.transformDirection(Direction.EAST) : null;
    }

    private static ITrans3 frame(BlockStateShape state) {
        return ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(state);
    }

    private enum Profile implements StringRepresentable {
        SLOPE(false),
        INNER(false),
        INNER_TURNED(true),
        OUTER(false),
        OUTER_TURNED(true);

        private final boolean turn;

        Profile(boolean turn) {
            this.turn = turn;
        }

        @Override
        public String getSerializedName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }
}
