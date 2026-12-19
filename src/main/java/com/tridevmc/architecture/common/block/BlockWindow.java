package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape.SecondaryMaterialSource;
import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.orientation.EnumTurn;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyAxis;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyFacing;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertySpin;
import com.tridevmc.architecture.common.shape.orientation.ShapeOrientationPropertyTurn;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import com.tridevmc.architecture.core.physics.AABB;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.ImmutableList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class BlockWindow extends BlockShape<BlockWindow> implements IShapeConnections {

    public static final BooleanProperty GLAZED = BooleanProperty.create("glazed");
    private static final ImmutableList<String> FRAME_PARTS = ImmutableList.of(
            "edge.down", "edge.east", "edge.up", "edge.west",
            "corner.inner.down_east", "corner.inner.down_west",
            "corner.inner.up_east", "corner.inner.up_west");
    private static final ImmutableList<String> MULLION_PARTS = ImmutableList.<String>builder()
            .addAll(FRAME_PARTS).add("post").build();
    private static final ImmutableList<String> CORNER_PARTS = ImmutableList.of(
            "edge.south", "edge.west", "post", "post.down", "post.up",
            "corner.inner.down_south", "corner.inner.down_west",
            "corner.inner.up_south", "corner.inner.up_west");

    private record Layout(BlockStateShape state, ImmutableList<String> parts) {
    }

    protected record Bounds(VoxelShape selection, VoxelShape collision) {
    }

    private final Map<Layout, Bounds> connectedBounds = CacheBuilder.newBuilder().maximumSize(256)
            .<Layout, Bounds>build().asMap();

    public BlockWindow(EnumShape shape) {
        this(shape, propertiesFor(shape));
    }

    protected BlockWindow(EnumShape shape, Properties properties) {
        super(shape, properties);
        this.registerDefaultState(this.defaultBlockState().setValue(GLAZED, false));
    }

    public static boolean supports(EnumShape shape) {
        return shape == EnumShape.WINDOW_FRAME || shape == EnumShape.WINDOW_CORNER
                || shape == EnumShape.WINDOW_MULLION || shape == EnumShape.WINDOW_SMART
                || shape == EnumShape.WINDOW_MULLION_SMART;
    }

    public static ImmutableList<String> frameParts(EnumShape shape) {
        return switch (shape) {
            case WINDOW_CORNER -> CORNER_PARTS;
            case WINDOW_MULLION -> MULLION_PARTS;
            case WINDOW_SMART, WINDOW_MULLION_SMART -> SmartWindowConnections.preview(shape, false);
            default -> FRAME_PARTS;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GLAZED);
    }

    @Override
    public ImmutableList<IPart<String, PolygonData>> getMeshPartsForState(BlockStateShape state) {
        var mesh = this.getMeshForState(state);
        var parts = ImmutableList.<IPart<String, PolygonData>>builder();
        for (var name : frameParts(this.getShape())) {
            parts.add(mesh.getPart(name));
        }
        if (state.getValue(GLAZED)) {
            parts.add(mesh.getPart("glass"));
        }
        return parts.build();
    }

    public ImmutableList<IPart<String, PolygonData>> getMeshPartsForState(BlockGetter level, BlockPos pos,
                                                                          BlockStateShape state) {
        var parts = this.partNames(level, pos, state);
        return parts == null ? this.getMeshPartsForState(state) : this.meshParts(state, parts);
    }

    protected @Nullable ImmutableList<String> partNames(BlockGetter level, BlockPos pos, BlockStateShape state) {
        return WindowConnections.parts(level, pos, state);
    }

    protected ImmutableList<IPart<String, PolygonData>> meshParts(BlockStateShape state, ImmutableList<String> names) {
        var mesh = this.getMeshForState(state);
        return names.stream().map(mesh::getPart).collect(ImmutableList.toImmutableList());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        var player = context.getPlayer();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        var level = context.getLevel();
        if (state == null || player == null || context.replacingClickedOnBlock()
                || !(level.getBlockState(pos.relative(face.getOpposite())) instanceof BlockStateShape neighbor)) {
            return state;
        }
        if (this.getShape() == EnumShape.WINDOW_CORNER && state instanceof BlockStateShape cornerState) {
            var corner = WindowConnections.cornerForPlacement(level, pos, neighbor, face, cornerState, player.isSecondaryUseActive());
            if (corner != null) {
                return state.setValue(ShapeOrientationPropertyFacing.INSTANCE, corner.getValue(ShapeOrientationPropertyFacing.INSTANCE))
                        .setValue(ShapeOrientationPropertySpin.INSTANCE, corner.getValue(ShapeOrientationPropertySpin.INSTANCE));
            }
            return state;
        }
        if (player.isSecondaryUseActive()) {
            return state;
        }
        var plane = WindowConnections.planeAt(neighbor, face);
        if (plane != null) {
            state = state.setValue(ShapeOrientationPropertyAxis.INSTANCE, plane);
            var turn = ShapeOrientationPropertyTurn.INSTANCE;
            if (state instanceof BlockStateShape pane && state.hasProperty(turn)) {
                var unturned = (BlockStateShape) pane.setValue(turn, EnumTurn.UNTURNED);
                var height = neighbor.getTransform().transformDirection(Direction.UP).getAxis();
                var current = unturned.getTransform().transformDirection(Direction.UP).getAxis();
                return unturned.setValue(turn, current == height ? EnumTurn.UNTURNED : EnumTurn.TURNED);
            }
        }
        return state;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!(state instanceof BlockStateShape shapeState)) {
            return super.getCollisionShape(state, level, pos, context);
        }
        var bounds = this.connectedBounds(level, pos, shapeState);
        return bounds == null ? super.getCollisionShape(state, level, pos, context) : bounds.collision();
    }

    @Override
    public List<IShapeConnections.Link> connections(LevelReader level, BlockPos pos, BlockStateShape state) {
        var links = new ArrayList<IShapeConnections.Link>();
        for (var direction : Direction.values()) {
            if (WindowConnections.connected(level, pos, state, direction) != null) {
                links.add(new IShapeConnections.Link(pos.relative(direction),
                        IShapeConnections.EnumConnectionKind.CONNECTED));
            }
        }
        return links;
    }

    @Override
    public Optional<IVoxelizer> getDebugVoxelizer(BlockStateShape state) {
        // Window bounds come from the connected part list, not the geometry voxelizer.
        return Optional.empty();
    }

    protected @Nullable Bounds connectedBounds(BlockGetter level, BlockPos pos, BlockStateShape shapeState) {
        var names = this.partNames(level, pos, shapeState);
        if (names == null) {
            return null;
        }
        return this.connectedBounds.computeIfAbsent(new Layout(shapeState, names), layout -> {
            var bounds = Shapes.empty();
            for (var box : this.boxes(this.meshParts(layout.state(), layout.parts()), layout.state().getTransform())) {
                bounds = Shapes.or(bounds, Shapes.create(box.toMC()));
            }
            return new Bounds(bounds, ShapeCollision.snapToGrid(bounds));
        });
    }

    @Override
    public VoxelShape getCollisionShapeForState(BlockStateShape state) {
        return ShapeCollision.snapToGrid(state.getShape());
    }

    @Override
    public CompletableFuture<ImmutableList<AABB>> getBoxesForState(BlockStateArchitecture state) {
        if (!(state instanceof BlockStateShape shapeState)) {
            return CompletableFuture.completedFuture(DEFAULT_BOX);
        }
        return CompletableFuture.completedFuture(this.boxes(this.getMeshPartsForState(shapeState),
                this.getTransformForState(shapeState)));
    }

    private ImmutableList<AABB> boxes(ImmutableList<IPart<String, PolygonData>> parts, ITrans3 transform) {
        var boxes = ImmutableList.<AABB>builder();
        for (var part : parts) {
            if (this.getShape() == EnumShape.WINDOW_CORNER && part.getId().equals("glass")) {
                // Each pane gets its own box so the open corner stays passable.
                boxes.add(transform.transformAABB(new AABB(0, 0, 15 / 32D, 17 / 32D, 1, 17 / 32D)));
                boxes.add(transform.transformAABB(new AABB(15 / 32D, 0, 17 / 32D, 17 / 32D, 1, 1)));
            } else {
                boxes.add(transform.transformAABB(part.getBounds()));
            }
        }
        return boxes.build();
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                            Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(GLAZED) || !(stack.getItem() instanceof BlockItem item)
                || !(item.getBlock() == Blocks.GLASS_PANE || item.getBlock() instanceof StainedGlassPaneBlock)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        return this.applySecondaryMaterial(stack, state, level, pos, player, item.getBlock().defaultBlockState(),
                SecondaryMaterialSource.PANE);
    }

    @Override
    protected BlockState stateWithSecondaryMaterial(BlockState state) {
        return state.setValue(GLAZED, true);
    }

    public InteractionResult chisel(BlockStateShape state, Level level, BlockPos pos, Player player, Vec3 point, Direction face) {
        var local = point.subtract(Vec3.atCenterOf(pos));
        var distance = 3 / 8D;
        Direction edge = null;
        for (var side : Direction.values()) {
            var toward = local.dot(side.getUnitVec3());
            if (side != face && toward >= distance && (WindowConnections.planeAt(state, side) != null
                    || WindowConnections.cornerSpine(state, side))) {
                edge = side;
                distance = toward;
            }
        }
        if (edge == null) {
            return this.removeGlass(state, level, pos, player);
        }
        var here = BlockEntityShape.getAt(level, pos);
        var there = WindowConnections.compatibleNeighbor(level, pos, state, edge) == null
                ? null : BlockEntityShape.getAt(level, pos.relative(edge));
        if (here == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            var opposite = edge.getOpposite();
            var disabled = !here.isConnectionDisabled(edge) && (there == null || !there.isConnectionDisabled(opposite));
            here.setConnectionDisabled(edge, disabled);
            if (there != null) {
                there.setConnectionDisabled(opposite, disabled);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private InteractionResult removeGlass(BlockState state, Level level, BlockPos pos, Player player) {
        if (!state.getValue(GLAZED) || !(level.getBlockEntity(pos) instanceof BlockEntityShape window)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.setBlock(pos, state.setValue(GLAZED, false), Block.UPDATE_ALL)) {
            var pane = window.getSecondaryMaterialState();
            if (!player.isCreative()) {
                pane.ifPresent(material -> Block.popResource(level, pos, this.secondaryStack(window, material)));
            }
            window.setSecondaryMaterialState(null, SecondaryMaterialSource.PANE);
        }
        return InteractionResult.SUCCESS;
    }
}
