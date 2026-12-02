package com.tridevmc.architecture.common.block;

import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateArchitecture;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.core.model.mesh.IPart;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.physics.AABB;
import com.google.common.collect.ImmutableList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.concurrent.CompletableFuture;

public final class BlockWindow extends BlockShape<BlockWindow> {

    public static final BooleanProperty GLAZED = BooleanProperty.create("glazed");
    private static final ImmutableList<String> FRAME_PARTS = ImmutableList.of(
            "edge.down", "edge.east", "edge.up", "edge.west",
            "corner.inner.down_east", "corner.inner.down_west",
            "corner.inner.up_east", "corner.inner.up_west");
    private static final ImmutableList<String> MULLION_PARTS = ImmutableList.of(
            "edge.down", "edge.east", "edge.up", "edge.west", "post");
    private static final ImmutableList<String> CORNER_PARTS = ImmutableList.of(
            "edge.south", "edge.west", "post", "post.down", "post.up",
            "corner.inner.down_south", "corner.inner.down_west",
            "corner.inner.up_south", "corner.inner.up_west");

    public BlockWindow(EnumShape shape) {
        super(shape);
        this.registerDefaultState(this.defaultBlockState().setValue(GLAZED, false));
    }

    public static boolean supports(EnumShape shape) {
        return shape == EnumShape.WINDOW_FRAME || shape == EnumShape.WINDOW_CORNER || shape == EnumShape.WINDOW_MULLION;
    }

    public static ImmutableList<String> frameParts(EnumShape shape) {
        return switch (shape) {
            case WINDOW_CORNER -> CORNER_PARTS;
            case WINDOW_MULLION -> MULLION_PARTS;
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

    @Override
    public CompletableFuture<ImmutableList<AABB>> getBoxesForState(BlockStateArchitecture state) {
        if (!(state instanceof BlockStateShape shapeState)) {
            return CompletableFuture.completedFuture(DEFAULT_BOX);
        }
        var boxes = ImmutableList.<AABB>builder();
        var transform = this.getTransformForState(shapeState);
        for (var part : this.getMeshPartsForState(shapeState)) {
            if (this.getShape() == EnumShape.WINDOW_CORNER && part.getId().equals("glass")) {
                // Each pane gets its own box so the open corner stays passable.
                boxes.add(transform.transformAABB(new AABB(0, 0, 15 / 32D, 17 / 32D, 1, 17 / 32D)));
                boxes.add(transform.transformAABB(new AABB(15 / 32D, 0, 17 / 32D, 17 / 32D, 1, 1)));
            } else {
                boxes.add(transform.transformAABB(part.getBounds()));
            }
        }
        return CompletableFuture.completedFuture(boxes.build());
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                            Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(GLAZED) || !(stack.getItem() instanceof BlockItem item)
                || !(item.getBlock() == Blocks.GLASS_PANE || item.getBlock() instanceof StainedGlassPaneBlock)
                || !(level.getBlockEntity(pos) instanceof BlockEntityShape window)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        var glazed = state.setValue(GLAZED, true);
        if (!level.isUnobstructed(glazed, pos, CollisionContext.placementContext(player))) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide() && level.setBlock(pos, glazed, Block.UPDATE_ALL)) {
            window.setSecondaryMaterialState(item.getBlock().defaultBlockState());
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    public InteractionResult removeGlass(BlockState state, Level level, BlockPos pos, Player player) {
        if (!state.getValue(GLAZED) || !(level.getBlockEntity(pos) instanceof BlockEntityShape window)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.setBlock(pos, state.setValue(GLAZED, false), Block.UPDATE_ALL)) {
            var pane = window.getSecondaryMaterialState();
            window.setSecondaryMaterialState(null);
            if (!player.isCreative()) {
                pane.ifPresent(material -> Block.popResource(level, pos, new ItemStack(material.getBlock())));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
