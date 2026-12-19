package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

public final class BlockSmartCornice extends BlockShape<BlockSmartCornice> implements IShapeConnections {
    private static final EnumProperty<Profile> PROFILE = EnumProperty.create("profile", Profile.class);

    public BlockSmartCornice() {
        super(EnumShape.CORNICE_SMART);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PROFILE);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state instanceof BlockStateShape cornice
                ? cornice.setValue(PROFILE, CorniceConnections.profile(context.getLevel(), context.getClickedPos(), cornice))
                : state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state instanceof BlockStateShape cornice) {
            var profile = CorniceConnections.profile(level, pos, cornice);
            if (state.getValue(PROFILE) != profile) {
                level.setBlock(pos, state.setValue(PROFILE, profile), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    public EnumShape getGeometryShape(BlockStateShape state) {
        return state.getValue(PROFILE).mesh;
    }

    @Override
    public List<EnumShape> getProfileGeometries() {
        return Arrays.stream(Profile.values()).map(profile -> profile.mesh).toList();
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        return CorniceConnections.connections(level, pos, state);
    }

    enum Profile implements StringRepresentable {
        FLAT(EnumShape.CORNICE_BOTTOM),
        RISING_SOUTH(EnumShape.CORNICE_LH),
        RISING_NORTH(EnumShape.CORNICE_RH),
        END_SOUTH(EnumShape.CORNICE_END_LH),
        END_NORTH(EnumShape.CORNICE_END_RH),
        RIDGE(EnumShape.CORNICE_RIDGE),
        VALLEY(EnumShape.CORNICE_VALLEY);

        private final EnumShape mesh;

        Profile(EnumShape mesh) {
            this.mesh = mesh;
        }

        @Override
        public String getSerializedName() {
            return this.mesh.getName().substring("cornice_".length());
        }
    }
}
