package com.tridevmc.architecture.client.render;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.tridevmc.architecture.client.proxy.ClientProxy;
import com.tridevmc.architecture.client.render.model.baked.IArchitectureBakedModel;
import com.tridevmc.architecture.common.block.BlockShape;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.common.item.ItemShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

public final class ShapePlacementPreview {

    private static final int PREVIEW_COLOUR = 0x99FFFFFF;

    private ShapePlacementPreview() {
    }

    public static void extract(ExtractBlockOutlineRenderStateEvent event) {
        if (!ClientProxy.showPlacementPreview()) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        var level = minecraft.level;
        if (player == null || level == null || player.isSpectator()) {
            return;
        }

        var held = heldShape(player);
        if (held == null) {
            return;
        }

        if (!(event.getHitResult() instanceof BlockHitResult blockHit)) {
            return;
        }

        var context = new BlockPlaceContext(player, held.hand(), held.stack(), blockHit);
        if (!context.canPlace()) {
            return;
        }

        var block = held.item().getBlock();
        if (!(block instanceof BlockShape<?>)) {
            return;
        }

        var placedState = block.getStateForPlacement(context);
        if (!(placedState instanceof BlockStateShape shapeState)) {
            return;
        }

        var placePos = context.getClickedPos();
        var model = minecraft.getModelManager().getBlockStateModelSet().get(shapeState);
        if (!(model instanceof IArchitectureBakedModel shapeModel)) {
            return;
        }

        // The preview position is air, so there is no block entity to supply the surface material.
        // Feed the model the held stack's material through a model-data view of the real level.
        var material = ItemShape.getStateFromStack(held.stack());
        var surfaceMaterials = new BlockEntityShape.SurfaceMaterials(material, material);
        var previewModelData = ModelData.builder()
                .with(BlockEntityShape.SURFACE_MATERIALS, surfaceMaterials)
                .build();
        var previewLevel = new PreviewLevel(level, placePos, shapeState, previewModelData);
        var quads = shapeModel.getQuads(previewLevel, placePos, shapeState).allQuads();
        if (quads.isEmpty()) {
            return;
        }

        var instance = new QuadInstance();
        instance.setColor(PREVIEW_COLOUR);

        event.addCustomRenderer((outline, collector, poses, levelState) -> {
            var camera = levelState.cameraRenderState.pos;
            poses.pushPose();
            poses.translate(placePos.getX() - camera.x, placePos.getY() - camera.y, placePos.getZ() - camera.z);
            collector.submitCustomGeometry(poses, RenderTypes.translucentMovingBlock(), (pose, vertices) -> {
                for (var quad : quads) {
                    vertices.putBakedQuad(pose, quad, instance);
                }
            });
            poses.popPose();
            return false;
        });
    }

    private record PreviewLevel(BlockGetter level, BlockPos target, BlockState state, ModelData data)
            implements BlockGetter {
        @Override
        public ModelData getModelData(BlockPos pos) {
            return target.equals(pos) ? data : level.getModelData(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return target.equals(pos) ? state : level.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return target.equals(pos) ? state.getFluidState() : level.getFluidState(pos);
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return target.equals(pos) ? null : level.getBlockEntity(pos);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinY() {
            return level.getMinY();
        }
    }

    private static @Nullable HeldShape heldShape(Player player) {
        var main = player.getMainHandItem();
        if (main.getItem() instanceof ItemShape mainShape) {
            return new HeldShape(InteractionHand.MAIN_HAND, main, mainShape);
        }
        var off = player.getOffhandItem();
        if (off.getItem() instanceof ItemShape offShape) {
            return new HeldShape(InteractionHand.OFF_HAND, off, offShape);
        }
        return null;
    }

    private record HeldShape(InteractionHand hand, ItemStack stack, ItemShape item) {
    }
}
