package com.tridevmc.architecture.client.render;

import com.tridevmc.architecture.client.proxy.ClientProxy;
import com.tridevmc.architecture.client.render.model.baked.IArchitectureBakedModel;
import com.tridevmc.architecture.common.block.entity.BlockEntityShape;
import com.tridevmc.architecture.common.block.state.BlockStateShape;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent.SectionRenderingContext;

import java.util.ArrayList;
import java.util.List;

public final class ShapeSectionRenderer {
    private static final Direction[] DIRECTIONS = Direction.values();

    private final SectionRenderingContext context;
    private final ShapeLighter lighter = new ShapeLighter();
    private final QuadInstance instance = new QuadInstance();

    private ShapeSectionRenderer(SectionRenderingContext context) {
        this.context = context;
    }

    public static boolean handles(BlockAndTintGetter level, BlockPos pos) {
        return ClientProxy.useDirectGeometryUpload() && level instanceof RenderSectionRegion
                && Minecraft.getInstance().options.ambientOcclusion().get()
                && level.getBlockEntity(pos) instanceof BlockEntityShape;
    }

    public static void addGeometry(AddSectionGeometryEvent event) {
        if (!ClientProxy.useDirectGeometryUpload() || !Minecraft.getInstance().options.ambientOcclusion().get()) {
            return;
        }
        var origin = event.getSectionOrigin();
        var chunk = event.getLevel().getChunkAt(origin);
        var section = chunk.getSection(chunk.getSectionIndex(origin.getY()));
        if (!section.maybeHas(state -> state instanceof BlockStateShape)) {
            return;
        }
        var positions = new ArrayList<BlockPos>();
        for (var entity : chunk.getBlockEntities().values()) {
            var pos = entity.getBlockPos();
            if (entity instanceof BlockEntityShape && (pos.getY() & ~15) == origin.getY()) {
                positions.add(pos);
            }
        }
        if (!positions.isEmpty()) {
            event.addRenderer(context -> new ShapeSectionRenderer(context).render(positions));
        }
    }

    private void render(List<BlockPos> positions) {
        var level = this.context.getRegion();
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        for (var pos : positions) {
            if (!(level.getBlockState(pos) instanceof BlockStateShape state)
                    || !(models.get(state) instanceof IArchitectureBakedModel model) || !handles(level, pos)) {
                continue;
            }
            var part = model.getPart(level, pos, state);
            this.lighter.reset();
            for (var direction : DIRECTIONS) {
                var quads = part.getQuads(direction);
                if (!quads.isEmpty() && Block.shouldRenderFace(level, pos, state,
                        level.getBlockState(pos.relative(direction)), direction)) {
                    this.emit(pos, state, quads);
                }
            }
            this.emit(pos, state, part.getQuads(null));
        }
    }

    private void emit(BlockPos pos, BlockStateShape state, List<BakedQuad> quads) {
        var level = this.context.getRegion();
        int x = SectionPos.sectionRelative(pos.getX());
        int y = SectionPos.sectionRelative(pos.getY());
        int z = SectionPos.sectionRelative(pos.getZ());
        for (var quad : quads) {
            var material = quad.materialInfo();
            if (material.ambientOcclusion()) {
                this.lighter.prepareQuadAmbientOcclusion(level, state, pos, quad, this.instance);
            } else {
                this.lighter.prepareQuadFlat(level, state, pos, -1, quad, this.instance);
            }
            if (material.isTinted()) {
                var tint = Minecraft.getInstance().getBlockColors().getTintSource(state, material.tintIndex());
                if (tint != null) {
                    this.instance.multiplyColor(tint.colorInWorld(state, level, pos));
                }
            }
            this.context.getOrCreateChunkBuffer(material.layer()).putBlockBakedQuad(x, y, z, quad, this.instance);
        }
    }
}
