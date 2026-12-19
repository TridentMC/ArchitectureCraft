package com.tridevmc.architecture.client.render.model.baked;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.List;

record BakedShapePart(IBakedQuadContainer quads, Material.Baked particleMaterial,
                      int hiddenFaces) implements BlockStateModelPart {

    @Override
    public List<BakedQuad> getQuads(@Nullable Direction direction) {
        if (direction != null && (this.hiddenFaces & (1 << direction.get3DDataValue())) != 0) {
            return List.of();
        }
        return this.quads.quadsFor(direction);
    }

    @Override
    public boolean useAmbientOcclusion() {
        var quads = this.quads.allQuads();
        return quads.isEmpty() || quads.getFirst().materialInfo().ambientOcclusion();
    }

    @Override
    public int materialFlags() {
        if (this.hiddenFaces == 0) {
            return flags(this.quads.allQuads());
        }
        int flags = flags(this.quads.generalQuads());
        for (var direction : Direction.values()) {
            flags |= flags(this.getQuads(direction));
        }
        return flags;
    }

    private static int flags(List<BakedQuad> quads) {
        int flags = 0;
        for (var quad : quads) {
            flags |= quad.materialInfo().flags();
        }
        return flags;
    }
}
