package com.tridevmc.architecture.common.block;

import com.google.common.collect.ImmutableList;
import com.tridevmc.architecture.common.ArchitectureContent;
import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SecondaryMaterialSource;
import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.ShapeMeshes;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientation;
import com.tridevmc.architecture.common.shape.placement.IShapePlacementLogic;
import com.tridevmc.architecture.core.ArchitectureLog;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.math.ITrans3Immutable;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.physics.AABB;
import com.tridevmc.compound.core.reflect.WrappedField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Base class for all shape blocks, handles placement logic and state definition based on the shape.
 *
 * @param <T> a self-referential generic type.
 */
public class BlockShape<T extends BlockShape<T>> extends BlockArchitecture implements EntityBlock {

    private static final WrappedField<StateDefinition<Block, BlockState>> STATE_DEFINITION = WrappedField.create(Block.class, "stateDefinition", "f_49792_");

    static {
        if (STATE_DEFINITION == null) {
            ArchitectureLog.error("Failed to find field 'stateDefinition' in Block, this is a critical error and will cause crashes.");
        }
    }

    private final EnumShape shape;

    public BlockShape(EnumShape shape) {
        this(shape, propertiesFor(shape));
    }

    protected static Properties propertiesFor(EnumShape shape) {
        return BlockBehaviour.Properties.of().sound(SoundType.WOOD).setId(
                ResourceKey.create(Registries.BLOCK,
                        Identifier.fromNamespaceAndPath(ArchitectureContent.REGISTRY_PREFIX,
                                "shape_" + shape.getName())
                ));
    }

    public BlockShape(EnumShape shape, Properties properties) {
        this(shape, properties, ShapeOrientation::forState);
    }

    public BlockShape(EnumShape shape, Properties properties, ShapeOrientation orientation) {
        this(shape, properties, state -> orientation);
    }

    public BlockShape(EnumShape shape, Properties properties, Function<BlockStateShape, ShapeOrientation> orientationFunc) {
        // Shape states are shared by opaque and transparent block-entity materials. The raw state is
        // deliberately non-occluding; material-aware occlusion is resolved by position in the light engine.
        super(properties.noOcclusion().dynamicShape(), false);
        this.shape = shape;
        // We use a custom BlockState implementation, so we have to use reflection to force the state definition to use it.
        var builder = new StateDefinition.Builder<Block, BlockState>(this);
        var placementLogic = this.shape.getPlacementLogic();
        this.shape.getPlacementLogic().getProperties().forEach(builder::add);
        this.createBlockStateDefinition(builder);
        //noinspection DataFlowIssue -- We know this is not null, we check for it in the static block.
        STATE_DEFINITION.set(this,
                builder.create(Block::defaultBlockState,
                        (block, propertyKeys, propertyValues) ->
                                new BlockStateShape((BlockShape<?>) block, orientationFunc, propertyKeys, propertyValues)
                )
        );
        this.registerDefaultState(this.getStateDefinition().any());
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        if (state instanceof BlockStateShape shape && shape.isFullBlockShape()
                && ShapeLightTraits.materialOccludesAt(level, pos)) {
            return 0.2F;
        }
        return 1.0F;
    }

    public EnumShape getShape() {
        return this.shape;
    }

    public IShapePlacementLogic<T> getPlacementLogic() {
        return this.shape.getPlacementLogic();
    }

    public boolean canMountOn(BlockShape<?> support) {
        return support == this || support.getShape() == this.getShape().getDefaultGeometry();
    }

    @SuppressWarnings("unchecked")
    private T self() {
        return (T) this;
    }

    /**
     * Gets the parts of the mesh used for the given state, prior to any transformations being applied.
     *
     * @param state the state to get the mesh parts for.
     * @return the mesh parts for the given state.
     */
    public Collection<IPart<String, PolygonData>> getMeshPartsForState(BlockStateShape state) {
        return this.getMeshForState(state).getParts().values();
    }

    /**
     * Gets the mesh for the given state, prior to any transformations being applied.
     *
     * @param state the state to get the mesh for.
     * @return the mesh for the given state.
     */
    public IMesh<String, PolygonData> getMeshForState(BlockStateShape state) {
        return this.getGeometryShape(state).getMesh();
    }

    public EnumShape getGeometryShape(BlockStateShape state) {
        return this.shape;
    }

    public Optional<IVoxelizer> getDebugVoxelizer(BlockStateShape state) {
        return Optional.ofNullable(this.getGeometryShape(state).getVoxelizer());
    }

    public List<EnumShape> getProfileGeometries() {
        return List.of();
    }

    @Override
    public ITrans3Immutable getTransformForState(BlockStateArchitecture state) {
        if (!(state instanceof BlockStateShape shapeState)) {
            ArchitectureLog.error("BlockShape#getTransformForState called with a non-shape state.");
            return ITrans3.ofIdentity();
        }
        return this.shape.getTransformationResolver().resolve(shapeState).asImmutable();
    }

    @Override
    public CompletableFuture<ImmutableList<AABB>> getBoxesForState(BlockStateArchitecture state) {
        if (!(state instanceof BlockStateShape shapeState)) {
            ArchitectureLog.error("BlockShape#getBoxesForState called with a non-shape state.");
            return CompletableFuture.completedFuture(DEFAULT_BOX);
        }
        var voxelizer = this.getGeometryShape(shapeState).getVoxelizer();
        var transform = this.getTransformForState(shapeState);
        var voxelsCompletableFuture = Optional.ofNullable(voxelizer).map(IVoxelizer::voxelize).orElse(CompletableFuture.completedFuture(DEFAULT_BOX));
        return voxelsCompletableFuture.thenApplyAsync(aabbs -> aabbs.stream().map(transform::transformAABB).collect(ImmutableList.toImmutableList()));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (this.hasCollision && state instanceof BlockStateShape shapeState) {
            return shapeState.getCollisionShape();
        }
        return super.getCollisionShape(state, level, pos, context);
    }

    public VoxelShape getCollisionShapeForState(BlockStateShape state) {
        var boxes = ShapeMeshes.getCollisionBoxes(this.getGeometryShape(state));
        return boxes.isEmpty() ? ShapeCollision.snapToGrid(state.getShape())
                : ShapeCollision.fromBoxes(boxes, state.getTransform());
    }

    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state,
                                     BlockState neighborState, Direction direction) {
        return ShapeFaceCulling.hidesNeighborFace(level, pos, state, neighborState, direction);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getPlayer() == null) {
            ArchitectureLog.error("BlockShape#getStateForPlacement called with a null player.");
            return this.defaultBlockState();
        }
        ShapeOrientation orientation;
        try {
            var placementPos = context.getClickedPos();
            var placement = this.getPlacementLogic();
            var clickedPos = context.replacingClickedOnBlock() ? placementPos
                    : placementPos.relative(context.getClickedFace().getOpposite());
            orientation = placement.getShapeOrientationForPlacement(
                    this.self(),
                    context.getLevel(),
                    placementPos,
                    context.getPlayer(),
                    new BlockHitResult(
                            context.getClickLocation(),
                            context.getClickedFace(),
                            clickedPos,
                            context.isInside()
                    )
            );
        } catch (Exception e) {
            ArchitectureLog.error("BlockShape#getStateForPlacement threw an exception.", e);
            return this.defaultBlockState();
        }
        return orientation.applyToState(this.defaultBlockState());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel server && state instanceof BlockStateShape cornice
                && CorniceConnections.isCornice(this.shape)) {
            if (oldState.is(this) && oldState instanceof BlockStateShape previous) {
                if (previous.getOrientation() == cornice.getOrientation()) {
                    return;
                }
                CorniceConnections.scheduleUpdates(server, pos, previous);
            }
            CorniceConnections.scheduleUpdates(server, pos, cornice);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (state instanceof BlockStateShape cornice && CorniceConnections.isCornice(this.shape)) {
            CorniceConnections.scheduleUpdates(level, pos, cornice);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityShape(pos, state);
    }


    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        var entity = blockEntity instanceof BlockEntityShape shapeEntity ? shapeEntity : null;
        var shape = this.shapeStack(entity);
        if (entity == null) {
            return List.of(shape);
        }
        return entity.getSecondaryMaterialState().filter(material -> !material.isAir())
                .map(material -> List.of(shape, this.secondaryStack(entity, material)))
                .orElseGet(() -> List.of(shape));
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state,
                                       boolean includeData, Player player) {
        return this.shapeStack(BlockEntityShape.getAt(level, pos));
    }

    private ItemStack shapeStack(@Nullable BlockEntityShape entity) {
        return entity == null ? ItemShape.getItemFromShape(this.shape).getDefaultInstance()
                : ItemShape.createStack(this.shape, entity.getEffectiveBaseMaterialState());
    }

    protected ItemStack secondaryStack(BlockEntityShape entity, BlockState material) {
        return switch (entity.getSecondaryMaterialSource()) {
            case SHEET -> ItemShape.createStack(EnumShape.CLADDING_SHEET, material);
            case CLADDING -> ArchitectureMod.CONTENT.itemCladding.newStack(material, 1);
            case PANE -> this instanceof BlockWindow ? new ItemStack(material.getBlock())
                    : ArchitectureMod.CONTENT.itemCladding.newStack(material, 1);
        };
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        var entity = BlockEntityShape.getAt(level, pos);
        if (entity != null && !(entity.getEffectiveBaseMaterialState().getBlock() instanceof BlockArchitecture)) {
            return entity.getEffectiveBaseMaterialState().getDestroyProgress(player, level, pos);
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public boolean hasDynamicLightEmission(BlockState state) {
        return true;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        var entity = BlockEntityShape.getAt(level, pos);
        return entity == null ? 0 : entity.getEffectiveBaseMaterialState().getLightEmission();
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        var blockEntity = BlockEntityShape.getAt(level, pos);
        var soundType = blockEntity == null ? null : blockEntity.getEffectiveSoundType(level, pos, entity);
        return soundType == null ? super.getSoundType(state, level, pos, entity) : soundType;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean claddingItem = stack.is(ArchitectureMod.CONTENT.itemCladding);
        if (!claddingItem && ItemShape.getShapeFromStack(stack) != EnumShape.CLADDING_SHEET) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!this.acceptsCladding()) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        var material = claddingItem ? ArchitectureMod.CONTENT.itemCladding.blockStateFromStack(stack)
                : ItemShape.getStateFromStack(stack);
        if (material.isAir() || material.getBlock() instanceof BlockArchitecture) {
            return InteractionResult.PASS;
        }
        var source = claddingItem ? SecondaryMaterialSource.CLADDING : SecondaryMaterialSource.SHEET;
        return this.applySecondaryMaterial(stack, state, level, pos, player, material, source);
    }

    protected InteractionResult applySecondaryMaterial(ItemStack stack, BlockState state, Level level,
                                                        BlockPos pos, Player player, BlockState material,
                                                        SecondaryMaterialSource source) {
        var entity = BlockEntityShape.getAt(level, pos);
        if (entity == null) {
            return InteractionResult.PASS;
        }
        var previous = entity.getSecondaryMaterialState();
        var updated = this.stateWithSecondaryMaterial(state);
        if (state == updated && previous.filter(material::equals).isPresent()) {
            return InteractionResult.SUCCESS;
        }
        if (state != updated && !level.isUnobstructed(updated, pos, CollisionContext.placementContext(player))) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            if (state != updated && !level.setBlock(pos, updated, Block.UPDATE_ALL)) {
                return InteractionResult.FAIL;
            }
            if (!player.isCreative()) {
                previous.ifPresent(old -> Block.popResource(level, pos, this.secondaryStack(entity, old)));
            }
            entity.setSecondaryMaterialState(material, source);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    protected BlockState stateWithSecondaryMaterial(BlockState state) {
        return state;
    }

    public InteractionResult removeCladding(Level level, BlockPos pos, Player player) {
        var entity = BlockEntityShape.getAt(level, pos);
        var material = entity == null ? null : entity.getSecondaryMaterialState().orElse(null);
        if (material == null || this instanceof BlockWindow) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            if (!player.isCreative()) {
                Block.popResource(level, pos, this.secondaryStack(entity, material));
            }
            entity.setSecondaryMaterialState(null, SecondaryMaterialSource.PANE);
        }
        return InteractionResult.SUCCESS;
    }

    protected boolean acceptsCladding() {
        var mesh = this.shape.getMesh();
        return mesh != null && mesh.getFaceStream().flatMap(face -> face.getPolygons().stream())
                .anyMatch(polygon -> polygon.getPolygonData().textureIndex() > 0);
    }
}
