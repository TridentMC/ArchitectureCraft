package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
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

    private SlopeFamily family() {
        // Resolved lazily because the superclass constructor builds block states before subclass fields initialize.
        return SlopeFamily.ofShape(this.getShape())
                .orElseThrow(() -> new IllegalArgumentException("Not a slope shape: " + this.getShape()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        if (this.hasCorners()) {
            builder.add(PROFILE);
        }
    }

    private boolean hasCorners() {
        return SlopeFamily.supportsProfiles(this.getShape());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state instanceof BlockStateShape roof ? this.resolve(context.getLevel(), context.getClickedPos(), roof) : state;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (state instanceof BlockStateShape shape) {
            // Profiles and roof joins only depend on neighbours around the shape's up axis.
            var up = shape.getTransform().transformDirection(Direction.UP);
            return direction.getAxis() == up.getAxis() ? state : this.resolve(level, pos, shape);
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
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
        return this.family().geometry(profile);
    }

    @Override
    public ITrans3Immutable getTransformForState(BlockStateArchitecture state) {
        var transform = super.getTransformForState(state);
        return this.hasCorners() && state.getValue(PROFILE).turn()
                ? ITrans3.ofImmutable(transform.matrix().asMutable().mul(TURN)) : transform;
    }

    @Override
    public ShapeOrientation orientationForPlacement(Level level, BlockPos pos, ShapeOrientation fallback,
                                                    BlockHitResult hit, Player player) {
        return !player.isSecondaryUseActive() && this.hasCorners()
                ? SmartSlopeConnections.orientationForPlacement(this.family(), level, pos, fallback)
                : fallback;
    }

    @Override
    public boolean canMountOn(BlockShape<?> support) {
        return this.family().supportsMount(support.getShape());
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        return this.hasCorners()
                ? SmartSlopeConnections.connections(this.family(), level, pos, state)
                : List.of();
    }

    public BlockState resolve(BlockGetter level, BlockPos pos, BlockStateShape state) {
        return this.hasCorners()
                ? state.setValue(PROFILE, SmartSlopeConnections.profile(this.family(), level, pos, state))
                : state;
    }

    enum Profile implements StringRepresentable {
        SLOPE(false, SmartSlopeConnections.Geometry.SLOPE),
        INNER(false, SmartSlopeConnections.Geometry.INNER),
        OUTER(false, SmartSlopeConnections.Geometry.OUTER),
        INNER_TURNED(true, SmartSlopeConnections.Geometry.INNER),
        OUTER_TURNED(true, SmartSlopeConnections.Geometry.OUTER);

        private final boolean turn;
        private final SmartSlopeConnections.Geometry kind;

        Profile(boolean turn, SmartSlopeConnections.Geometry kind) {
            this.turn = turn;
            this.kind = kind;
        }

        boolean turn() {
            return this.turn;
        }

        SmartSlopeConnections.Geometry kind() {
            return this.kind;
        }

        @Override
        public String getSerializedName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }
}
