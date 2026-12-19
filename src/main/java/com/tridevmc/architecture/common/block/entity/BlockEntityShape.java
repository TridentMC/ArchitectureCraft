package com.tridevmc.architecture.common.block.entity;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.BlockSmartCornice;
import com.tridevmc.architecture.common.block.BlockSmartTrim;
import com.tridevmc.architecture.common.block.ShapeHeightmaps;
import com.tridevmc.architecture.common.block.ShapeLightTraits;
import com.tridevmc.architecture.core.ArchitectureLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class BlockEntityShape extends BlockEntityArchitecture {

    public static final ModelProperty<SurfaceMaterials> SURFACE_MATERIALS = new ModelProperty<>();

    private volatile BlockState baseMaterialState;
    private BlockState secondaryMaterialState;
    private SecondaryMaterialSource secondaryMaterialSource = SecondaryMaterialSource.PANE;
    private int disabledConnections;
    private transient boolean materialStateSyncScheduled;

    public BlockEntityShape(BlockPos pos, BlockState state) {
        super(ArchitectureMod.CONTENT.blockEntityTypeShape, pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.scheduleMaterialStateSync();
        var block = this.getBlockState().getBlock();
        if (this.level instanceof ServerLevel server
                && (block instanceof BlockSmartCornice || block instanceof BlockSmartTrim trim && trim.isBalustrade())) {
            server.scheduleTick(this.worldPosition, block, 1);
        }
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
    public ModelData getModelData() {
        if (this.baseMaterialState == null) {
            return ModelData.EMPTY;
        }
        var materials = new SurfaceMaterials(this.getEffectiveBaseMaterialState(),
                this.getEffectiveSecondaryMaterialState());
        return ModelData.builder().with(SURFACE_MATERIALS, materials).build();
    }

    @Override
    protected void saveAdditional(ValueOutput tag) {
        super.saveAdditional(tag);

        tag.storeNullable("BaseMaterial", BlockState.CODEC, this.baseMaterialState);
        tag.storeNullable("SecondaryMaterial", BlockState.CODEC, this.secondaryMaterialState);
        if (this.secondaryMaterialSource != SecondaryMaterialSource.PANE) {
            tag.putBoolean("Cladding", true);
        }
        if (this.secondaryMaterialSource == SecondaryMaterialSource.SHEET) {
            tag.putBoolean("CladdingSheet", true);
        }
        if (this.disabledConnections != 0) {
            tag.putInt("DisabledConnections", this.disabledConnections);
        }
    }

    private static Optional<BlockState> readMaterial(ValueInput tag, String key) {
        // Older worlds stored numeric state IDs in BaseMaterialState and SecondaryMaterialState.
        return tag.read(key, BlockState.CODEC)
                .or(() -> tag.getInt(key + "State").filter(id -> id >= 0).map(Block::stateById))
                .filter(state -> !state.isAir());
    }

    @Override
    public void loadAdditional(ValueInput tag) {
        super.loadAdditional(tag);

        readMaterial(tag, "BaseMaterial").ifPresent(material -> this.baseMaterialState = material);
        this.disabledConnections = tag.getIntOr("DisabledConnections", 0);
        this.secondaryMaterialState = readMaterial(tag, "SecondaryMaterial").orElse(null);
        this.secondaryMaterialSource = SecondaryMaterialSource.PANE;
        if (this.secondaryMaterialState != null && tag.getBooleanOr("Cladding", false)) {
            this.secondaryMaterialSource = tag.getBooleanOr("CladdingSheet", false)
                    ? SecondaryMaterialSource.SHEET : SecondaryMaterialSource.CLADDING;
        }
        this.requestModelDataUpdate();
        this.scheduleMaterialStateSync();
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
        this.requestModelDataUpdate();
        this.syncMaterialState();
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
     * @param source The item used to apply the material.
     * @return This BlockEntityShape instance.
     */
    public BlockEntityShape setSecondaryMaterialState(@Nullable BlockState secondaryMaterialState, SecondaryMaterialSource source) {
        this.secondaryMaterialState = secondaryMaterialState;
        this.secondaryMaterialSource = secondaryMaterialState == null ? SecondaryMaterialSource.PANE : source;
        this.requestModelDataUpdate();
        this.syncMaterialState();
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
        return this;
    }

    public SecondaryMaterialSource getSecondaryMaterialSource() {
        return this.secondaryMaterialSource;
    }

    private void scheduleMaterialStateSync() {
        if (this.level == null || this.materialStateSyncScheduled) {
            return;
        }
        this.materialStateSyncScheduled = true;
        Runnable task = () -> {
            this.materialStateSyncScheduled = false;
            try {
                this.syncMaterialState();
            } catch (Exception e) {
                ArchitectureLog.error("Failed to sync shape material state at {}", this.worldPosition, e);
            }
        };
        if (this.level instanceof ServerLevel server) {
            server.getServer().execute(task);
        } else {
            ArchitectureMod.PROXY.execute(task);
        }
    }

    private void syncMaterialState() {
        if (this.level == null || this.isRemoved()) {
            return;
        }
        var state = this.getBlockState();
        if (!(state.getBlock() instanceof BlockShape<?>)) {
            return;
        }
        try {
            boolean occludes = ShapeLightTraits.materialOccludes(this.getEffectiveBaseMaterialState())
                    && ShapeLightTraits.materialOccludes(this.getEffectiveSecondaryMaterialState());
            if (ShapeLightTraits.setOccluder(this.level, this.worldPosition, occludes)) {
                ShapeLightTraits.refreshLight(this.level, this.worldPosition);
            }
        } catch (Exception e) {
            ArchitectureLog.error("Failed to sync shape light trait at {}", this.worldPosition, e);
        }
        try {
            ShapeHeightmaps.refresh(this.level, this.worldPosition, state);
        } catch (Exception e) {
            ArchitectureLog.error("Failed to sync shape heightmap at {}", this.worldPosition, e);
        }
    }

    @Override
    public void setRemoved() {
        var level = this.level;
        var pos = this.worldPosition;
        if (level != null && !this.isRemoved()) {
            try {
                if (ShapeLightTraits.removeOccluder(level, pos)) {
                    ShapeLightTraits.scheduleLightRefresh(level, pos);
                }
            } catch (Exception e) {
                ArchitectureLog.error("Failed to remove shape light trait at {}", pos, e);
            }
        }
        super.setRemoved();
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

    /**
     * Gets the sound type of this shape's effective base material, or null if the material
     * cannot provide a sound type on its own.
     *
     * @param level  The level the shape is in.
     * @param pos    The position of the shape.
     * @param entity The entity interacting with the shape, if any.
     * @return The sound type of the base material, or null if unavailable.
     */
    @Nullable
    public SoundType getEffectiveSoundType(LevelReader level, BlockPos pos, @Nullable Entity entity) {
        var material = this.getEffectiveBaseMaterialState();
        if (material.getBlock() instanceof BlockArchitecture) {
            return null;
        }
        return material.getSoundType(level, pos, entity);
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

    public enum SecondaryMaterialSource {
        PANE, CLADDING, SHEET
    }

    public record SurfaceMaterials(@Nullable BlockState base, @Nullable BlockState secondary) {
        public static final SurfaceMaterials DEFAULT = new SurfaceMaterials(
                Blocks.OAK_PLANKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState());

        public BlockState safeBase() {
            return this.base == null || this.base.isAir() ? Blocks.OAK_PLANKS.defaultBlockState() : this.base;
        }

        public BlockState safeSecondary() {
            return this.secondary == null || this.secondary.isAir() ? this.safeBase() : this.secondary;
        }

        public boolean canOcclude() {
            return this.safeBase().canOcclude() && this.safeSecondary().canOcclude();
        }

        public boolean isUniform() {
            return this.safeBase() == this.safeSecondary();
        }
    }
}
