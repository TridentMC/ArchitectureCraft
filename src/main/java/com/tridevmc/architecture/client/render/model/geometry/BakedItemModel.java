package com.tridevmc.architecture.client.render.model.geometry;

import com.tridevmc.architecture.client.render.model.baked.IArchitectureBakedModel;

import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

final class BakedItemModel implements ItemModel {
    private final IArchitectureBakedModel model;
    private final ItemTransforms transforms;
    private final Matrix4fc transformation;
    private final boolean frontGuiLight;
    private volatile @Nullable ItemTransform centeredGuiTransform;

    BakedItemModel(IArchitectureBakedModel model, ItemTransforms transforms, Matrix4fc transformation,
                  boolean frontGuiLight) {
        this.model = model;
        this.transforms = transforms;
        this.transformation = new Matrix4f(transformation);
        this.frontGuiLight = frontGuiLight;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, @Nullable ClientLevel level,
                       @Nullable ItemOwner owner, int seed) {
        var quads = this.model.getQuads(stack);
        output.appendModelIdentityElement(this.model);
        output.appendModelIdentityElement(quads);
        var layer = output.newLayer();
        layer.setQuads(ItemQuads.split(quads));
        boolean useSideLight = displayContext != ItemDisplayContext.GUI || !this.frontGuiLight;
        new ModelRenderProperties(useSideLight, this.model.particleMaterial(), this.transforms)
                .applyToLayer(layer, displayContext);
        if (displayContext == ItemDisplayContext.GUI && !quads.isEmpty()) {
            var guiTransform = this.centeredGuiTransform;
            if (guiTransform == null) {
                guiTransform = this.centerGuiTransform(quads);
                this.centeredGuiTransform = guiTransform;
            }
            layer.setItemTransform(guiTransform);
        }
        layer.setExtents(() -> CuboidItemModelWrapper.computeExtents(quads));
        if (quads.stream().anyMatch(q -> (q.materialInfo().flags() & BakedQuad.FLAG_ANIMATED) != 0)) {
            output.setAnimated();
        }
        if (stack.hasFoil()) {
            layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
            output.setAnimated();
        }
        layer.setLocalTransform(this.transformation);
    }

    private ItemTransform centerGuiTransform(List<BakedQuad> quads) {
        var gui = this.transforms.gui();
        var pose = new PoseStack().last();
        gui.apply(false, pose);
        pose.mulPose(this.transformation);

        var point = new Vector3f();
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (var quad : quads) {
            for (int vertex = 0; vertex < BakedQuad.VERTEX_COUNT; vertex++) {
                pose.pose().transformPosition(quad.position(vertex), point);
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                maxX = Math.max(maxX, point.x);
                maxY = Math.max(maxY, point.y);
            }
        }

        var translation = new Vector3f(gui.translation());
        translation.x -= (minX + maxX) * 0.5F;
        translation.y -= (minY + maxY) * 0.5F;
        return new ItemTransform(gui.rotation(), translation, gui.scale(), gui.rightRotation());
    }
}
