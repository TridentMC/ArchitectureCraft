package com.tridevmc.architecture.client.render.model.geometry;

import com.tridevmc.architecture.common.shape.EnumShape;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.joml.Vector3f;
import org.joml.Matrix4fc;

import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.resources.Identifier;

import java.util.Optional;

public record ArchitectureItemModel(Optional<EnumShape> shape) implements ItemModel.Unbaked {
    private static final Identifier STAIRS_MODEL = Identifier.withDefaultNamespace("block/stairs");
    public static final MapCodec<ArchitectureItemModel> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(ArchitectureMeshModels.SHAPE_CODEC.optionalFieldOf("shape")
                    .forGetter(ArchitectureItemModel::shape)).apply(instance, ArchitectureItemModel::new));

    @Override
    public MapCodec<ArchitectureItemModel> type() {
        return CODEC;
    }

    @Override
    public void resolveDependencies(Resolver resolver) {
        resolver.markDependency(ArchitectureMeshModels.BASE_MODEL);
        if (this.view() != View.DEFAULT) {
            resolver.markDependency(STAIRS_MODEL);
        }
    }

    @Override
    public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
        var baker = context.blockModelBaker();
        var transforms = baker.getModel(ArchitectureMeshModels.BASE_MODEL).getTopTransforms();
        var view = this.view();
        if (view != View.DEFAULT) {
            var gui = baker.getModel(STAIRS_MODEL).getTopTransforms().gui();
            if (view == View.MIRRORED_STAIRS) {
                var rotation = new Vector3f(gui.rotation());
                rotation.y = 180 - rotation.y;
                gui = new ItemTransform(rotation, gui.translation(), gui.scale(), gui.rightRotation());
            }
            transforms = new ItemTransforms(transforms.thirdPersonLeftHand(), transforms.thirdPersonRightHand(),
                    transforms.firstPersonLeftHand(), transforms.firstPersonRightHand(), transforms.head(), gui,
                    transforms.ground(), transforms.fixed(), transforms.fixedFromBottom(), transforms.moddedTransforms());
        }
        return new BakedItemModel(ArchitectureMeshModels.bake(this.shape), transforms, transformation,
                this.usesFrontGuiLight());
    }

    private View view() {
        return this.shape.map(EnumShape::getDefaultGeometry).map(geometry -> switch (geometry) {
            case STAIRS, STAIRS_INNER_CORNER, STAIRS_OUTER_CORNER,
                 CYLINDER_HALF, CYLINDER_QUARTER, CYLINDER_LARGE_QUARTER, ANTICYLINDER_LARGE_QUARTER,
                 ROOF_TILE, ROOF_INNER_CORNER, ROOF_OUTER_CORNER,
                 ROOF_OVERHANG, ROOF_OVERHANG_INNER_CORNER, ROOF_OVERHANG_OUTER_CORNER,
                 BEVELLED_INNER_CORNER,
                 ROOF_OVERHANG_GABLE_LH, ROOF_OVERHANG_GABLE_END_LH,
                 CORNICE_LH, CORNICE_END_LH, CORNICE_BOTTOM, CORNICE_RIDGE, CORNICE_VALLEY -> View.STAIRS;
            case ROOF_OVERHANG_GABLE_RH, ROOF_OVERHANG_GABLE_END_RH,
                 CORNICE_RH, CORNICE_END_RH -> View.MIRRORED_STAIRS;
            default -> View.DEFAULT;
        }).orElse(View.DEFAULT);
    }

    private boolean usesFrontGuiLight() {
        return this.shape.map(EnumShape::getDefaultGeometry).map(geometry -> switch (geometry) {
            case CYLINDER, CYLINDER_HALF, CYLINDER_QUARTER, CYLINDER_LARGE_QUARTER, ANTICYLINDER_LARGE_QUARTER -> true;
            default -> false;
        }).orElse(false);
    }

    private enum View {
        DEFAULT, STAIRS, MIRRORED_STAIRS
    }
}
