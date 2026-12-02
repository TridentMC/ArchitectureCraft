package com.tridevmc.architecture.common.block.entity;

import com.tridevmc.architecture.common.ArchitectureMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class BlockEntityShape extends BlockEntityArchitecture {

    private BlockState baseMaterialState, secondaryMaterialState;
    private int disabledConnections;

    public BlockEntityShape(BlockPos pos, BlockState state) {
        super(ArchitectureMod.CONTENT.blockEntityTypeShape, pos, state);
    }

    /**
     * Gets the BlockEntityShape at the given position, if it exists. Returns an empty optional if it does not.
     *
     * @param world The world to get the BlockEntityShape from.
     * @param pos   The position to get the BlockEntityShape from.
     * @return An optional containing the BlockEntityShape, or an empty optional if it does not exist.
     */
    public static Optional<BlockEntityShape> getAtOptionally(BlockGetter world, BlockPos pos) {
        return Optional.ofNullable(world.getBlockEntity(pos)).map(te -> te instanceof BlockEntityShape ? (BlockEntityShape) te : null);
    }

    /**
     * Gets the BlockEntityShape at the given position, if it exists. Returns null if it does not.
     *
     * @param world The world to get the BlockEntityShape from.
     * @param pos   The position to get the BlockEntityShape from.
     * @return The BlockEntityShape, or null if it does not exist.
     */
    @Nullable
    public static BlockEntityShape getAt(BlockGetter world, BlockPos pos) {
        var te = world.getBlockEntity(pos);
        if (te instanceof BlockEntityShape) {
            return (BlockEntityShape) te;
        }
        return null;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveCustomOnly(registries);
    }

    @Override
    protected void saveAdditional(ValueOutput tag) {
        super.saveAdditional(tag);

        tag.putInt("BaseMaterialState", Block.getId(this.getBaseMaterialState().orElse(Blocks.OAK_PLANKS.defaultBlockState())));
        tag.putInt("SecondaryMaterialState", this.getSecondaryMaterialState().map(Block::getId).orElse(-1));
        if (this.disabledConnections != 0) {
            tag.putInt("DisabledConnections", this.disabledConnections);
        }
    }

    @Override
    public void loadAdditional(ValueInput tag) {
        super.loadAdditional(tag);

        this.baseMaterialState = Block.stateById(tag.getIntOr("BaseMaterialState", 0));
        this.disabledConnections = tag.getIntOr("DisabledConnections", 0);
        this.secondaryMaterialState = Optional.of(tag.getIntOr("SecondaryMaterialState", -1))
                .filter(id -> id != -1).map(Block::stateById).filter(state -> !state.isAir()).orElse(null);
        if (this.level != null) {
            this.level.getChunkSource().getLightEngine().checkBlock(this.worldPosition);
        }
        if (this.level != null && this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Gets the base material state of this shape wrapped in an optional for additional safety.
     *
     * @return The base material state of this shape.
     */
    public Optional<BlockState> getBaseMaterialState() {
        return Optional.ofNullable(this.baseMaterialState);
    }

    /**
     * Sets the base material state of this shape.
     *
     * @param baseMaterialState The base material state to set.
     * @return This BlockEntityShape instance.
     */
    public BlockEntityShape setBaseMaterialState(BlockState baseMaterialState) {
        this.baseMaterialState = baseMaterialState;
        this.setChanged();
        if (this.level != null) {
            this.level.getChunkSource().getLightEngine().checkBlock(this.worldPosition);
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
        return this;
    }

    /**
     * Gets the secondary material state of this shape wrapped in an optional for additional safety, if the secondary material state is not set then the base material should be used.
     *
     * @return The secondary material state of this shape.
     */
    public Optional<BlockState> getSecondaryMaterialState() {
        return Optional.ofNullable(this.secondaryMaterialState);
    }

    /**
     * Sets the secondary material state of this shape.
     *
     * @param secondaryMaterialState The secondary material state to set.
     * @return This BlockEntityShape instance.
     */
    public BlockEntityShape setSecondaryMaterialState(BlockState secondaryMaterialState) {
        this.secondaryMaterialState = secondaryMaterialState;
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
        return this;
    }

    /**
     * Gets the effective base material state of this shape, if the base material state is not set then oak planks should be used to prevent crashes.
     *
     * @return The effective base material state of this shape.
     */
    public BlockState getEffectiveBaseMaterialState() {
        return this.baseMaterialState == null ? Blocks.OAK_PLANKS.defaultBlockState() : this.baseMaterialState;
    }

    /**
     * Gets the effective secondary material state of this shape, if the secondary material state is not set then the effective base material state should be used.
     *
     * @return The effective secondary material state of this shape.
     */
    public BlockState getEffectiveSecondaryMaterialState() {
        return this.secondaryMaterialState == null ? this.getEffectiveBaseMaterialState() : this.secondaryMaterialState;
    }

    /**
     * Gets the material state for the given index, if the index is 0 then the base material state should be used, otherwise the secondary material state should be used.
     *
     * @param i The index to get the material state for.
     * @return The material state for the given index.
     */
    public BlockState getMaterialStateForIndex(int i) {
        return i == 0 ? this.getEffectiveBaseMaterialState() : this.getEffectiveSecondaryMaterialState();
    }

    public boolean isConnectionDisabled(Direction side) {
        return (this.disabledConnections & 1 << side.get3DDataValue()) != 0;
    }

    public void setConnectionDisabled(Direction side, boolean disabled) {
        var bit = 1 << side.get3DDataValue();
        this.disabledConnections = disabled ? this.disabledConnections | bit : this.disabledConnections & ~bit;
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
