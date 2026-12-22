package com.tridevmc.architecture.common.shape;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.block.BlockArchitecture;
import com.tridevmc.architecture.common.shape.placement.IShapePlacementLogic;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicCladding;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicBanister;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicConnected;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicFacingWithFlip;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicFacingWithFlipAndTurn;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicFacingWithTurn;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicGableOverhang;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicNewel;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnAxis;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicOnFace;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicPointedByPlacedFace;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicRounded;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSlab;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicSmart;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicStairLike;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicStatic;
import com.tridevmc.architecture.common.shape.placement.ShapePlacementLogicWindowFrame;
import com.tridevmc.architecture.common.shape.transformation.IShapeTransformationResolver;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverCladding;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverBanister;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverFacingWithFlip;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverFacingWithFlipAndTurn;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverFacingWithTurn;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverNewel;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverOnAxis;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointed;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverPointedWithSpin;
import com.tridevmc.architecture.common.shape.transformation.ShapeTransformationResolverSlab;
import com.tridevmc.architecture.core.math.IMatrix4Immutable;
import com.tridevmc.architecture.core.math.ITrans3;
import com.tridevmc.architecture.core.model.mesh.IMesh;
import com.tridevmc.architecture.core.model.mesh.PolygonData;
import com.tridevmc.architecture.core.model.voxelize.IVoxelizer;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.tridevmc.architecture.common.shape.BalustradeLayout.Style.FANCY;
import static com.tridevmc.architecture.common.shape.BalustradeLayout.Style.PLAIN;

public enum EnumShape {

    SLAB("slab", ShapePlacementLogicSlab.INSTANCE, ShapeTransformationResolverSlab.INSTANCE, 1, 2),

    STAIRS("stairs", ShapePlacementLogicConnected.STAIRS, ShapeTransformationResolverPointedWithSpin.INSTANCE, 3, 4),
    STAIRS_OUTER_CORNER("stairs_outer_corner", ShapePlacementLogicConnected.STAIRS_OUTER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 2, 3),
    STAIRS_INNER_CORNER("stairs_inner_corner", ShapePlacementLogicConnected.STAIRS_INNER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    STAIRS_SMART("stairs_smart", ShapePlacementLogicSmart.ALONG_RUN, ShapeTransformationResolverPointedWithSpin.INSTANCE, 3, 4),

    PILLAR("pillar", ShapePlacementLogicOnAxis.INSTANCE, ShapeTransformationResolverOnAxis.INSTANCE),
    POST("post", ShapePlacementLogicOnAxis.INSTANCE, ShapeTransformationResolverOnAxis.INSTANCE, 1, 4),
    POLE("pole", ShapePlacementLogicOnAxis.INSTANCE, ShapeTransformationResolverOnAxis.INSTANCE, 1, 16),

    CYLINDER("cylinder", ShapePlacementLogicOnAxis.INSTANCE, ShapeTransformationResolverOnAxis.INSTANCE),
    CYLINDER_HALF("cylinder_half", ShapePlacementLogicFacingWithFlipAndTurn.INSTANCE, ShapeTransformationResolverFacingWithFlipAndTurn.INSTANCE),
    CYLINDER_QUARTER("cylinder_quarter", ShapePlacementLogicRounded.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    CYLINDER_LARGE_QUARTER("cylinder_large_quarter", ShapePlacementLogicRounded.CORNER, orientation -> ITrans3.ofImmutable(
            ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(orientation).matrix().asMutable()
                    .mul(IMatrix4Immutable.ofRotationXYZ(0.5, 0.5, 0.5, -90, 0, 0)))),
    ANTICYLINDER_LARGE_QUARTER("anticylinder_large_quarter", ShapePlacementLogicRounded.CORNER, orientation -> ITrans3.ofImmutable(
            ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(orientation).matrix().asMutable()
                    .mul(IMatrix4Immutable.ofRotationXYZ(0.5, 0.5, 0.5, -90, 0, 0))), 1, 2),

    SPHERE_FULL("sphere_full", ShapePlacementLogicStatic.INSTANCE, (s) -> ITrans3.ofIdentity()),
    SPHERE_HALF("sphere_half", ShapePlacementLogicFacingWithFlip.INSTANCE, ShapeTransformationResolverFacingWithFlip.INSTANCE, 1, 2),
    SPHERE_QUARTER("sphere_quarter", ShapePlacementLogicRounded.EDGE, orientation -> ITrans3.ofImmutable(
            ShapeTransformationResolverPointedWithSpin.INSTANCE.resolve(orientation).matrix().asMutable()
                    .mul(IMatrix4Immutable.ofRotationXYZ(0.5, 0.5, 0.5, 180, 0, 0))), 1, 4),
    SPHERE_EIGHTH("sphere_eighth", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 8),
    SPHERE_EIGHTH_LARGE("sphere_eighth_large", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    SPHERE_EIGHTH_LARGE_REV("sphere_eighth_large_rev", ShapePlacementLogicRounded.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),

    BEVELLED_OUTER_CORNER("bevelled_outer_corner", ShapePlacementLogicStairLike.INSTANCE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 3),
    BEVELLED_INNER_CORNER("bevelled_inner_corner", ShapePlacementLogicStairLike.INSTANCE, ShapeTransformationResolverPointedWithSpin.INSTANCE),

    ROOF_TILE("roof_tile", ShapePlacementLogicConnected.ROOF, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ROOF_OUTER_CORNER("roof_outer_corner", ShapePlacementLogicConnected.ROOF_OUTER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 3),
    ROOF_INNER_CORNER("roof_inner_corner", ShapePlacementLogicConnected.ROOF_INNER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 2, 3),
    ROOF_RIDGE("roof_ridge", ShapePlacementLogicConnected.ROOF_RIDGE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_SMART_RIDGE("roof_smart_ridge", ShapePlacementLogicSmart.ROOF_JOINT, ShapeTransformationResolverPointed.INSTANCE, 1, 2),
    ROOF_VALLEY("roof_valley", ShapePlacementLogicConnected.ROOF_VALLEY, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ROOF_SMART_VALLEY("roof_smart_valley", ShapePlacementLogicSmart.ROOF_JOINT, ShapeTransformationResolverPointed.INSTANCE),

    ROOF_OVERHANG("roof_overhang", ShapePlacementLogicConnected.ROOF, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ROOF_OVERHANG_OUTER_CORNER("roof_overhang_outer_corner", ShapePlacementLogicConnected.ROOF_OUTER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 3),
    ROOF_OVERHANG_INNER_CORNER("roof_overhang_inner_corner", ShapePlacementLogicConnected.ROOF_INNER_CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 2, 3),
    ROOF_OVERHANG_GABLE_LH("roof_overhang_gable_lh", ShapePlacementLogicGableOverhang.LEFT, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_OVERHANG_GABLE_RH("roof_overhang_gable_rh", ShapePlacementLogicGableOverhang.RIGHT, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_OVERHANG_GABLE_END_LH("roof_overhang_gable_end_lh", ShapePlacementLogicGableOverhang.LEFT, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_OVERHANG_GABLE_END_RH("roof_overhang_gable_end_rh", ShapePlacementLogicGableOverhang.RIGHT, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_OVERHANG_RIDGE("roof_overhang_ridge", ShapePlacementLogicStairLike.INSTANCE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ROOF_OVERHANG_VALLEY("roof_overhang_valley", ShapePlacementLogicStairLike.INSTANCE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),

    PILLAR_BASE("pillar_base", ShapePlacementLogicPointedByPlacedFace.INSTANCE, ShapeTransformationResolverPointed.INSTANCE),
    DORIC_CAPITAL("doric_capital", ShapePlacementLogicPointedByPlacedFace.INSTANCE, ShapeTransformationResolverPointed.INSTANCE),
    IONIC_CAPITAL("ionic_capital", ShapePlacementLogicOnFace.ALONG_LOOK, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    CORINTHIAN_CAPITAL("corinthian_capital", ShapePlacementLogicPointedByPlacedFace.INSTANCE, ShapeTransformationResolverPointed.INSTANCE),
    DORIC_TRIGLYPH("doric_triglyph", ShapePlacementLogicConnected.STRAIGHT, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    DORIC_TRIGLYPH_CORNER("doric_triglyph_corner", ShapePlacementLogicConnected.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    DORIC_METOPE("doric_metope", ShapePlacementLogicConnected.STRAIGHT, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    ARCHITRAVE("architrave", ShapePlacementLogicConnected.STRAIGHT, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    ARCHITRAVE_CORNER("architrave_corner", ShapePlacementLogicConnected.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE),

    CORNICE_LH("cornice_lh", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_RH("cornice_rh", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_END_LH("cornice_end_lh", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_END_RH("cornice_end_rh", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_RIDGE("cornice_ridge", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_VALLEY("cornice_valley", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    CORNICE_BOTTOM("cornice_bottom", ShapePlacementLogicStairLike.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),

    WINDOW_FRAME("window_frame", ShapePlacementLogicWindowFrame.INSTANCE, ShapePlacementLogicWindowFrame::transform, 1, 4),
    WINDOW_CORNER("window_corner", ShapePlacementLogicStairLike.INSTANCE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    WINDOW_MULLION("window_mullion", ShapePlacementLogicWindowFrame.MULLION, ShapePlacementLogicWindowFrame::transform, 1, 2),
    WINDOW_SMART("window_smart", ShapePlacementLogicWindowFrame.SMART, ShapePlacementLogicWindowFrame::transform, 1, 4),
    WINDOW_MULLION_SMART("window_mullion_smart", ShapePlacementLogicWindowFrame.SMART, ShapePlacementLogicWindowFrame::transform, 1, 2),

    ARCH_D1("arch_d1", ShapePlacementLogicFacingWithTurn.INSTANCE, ShapeTransformationResolverFacingWithTurn.INSTANCE),
    ARCH_D2("arch_d2", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ARCH_D3A("arch_d3a", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ARCH_D3B("arch_d3b", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    ARCH_D3C("arch_d3c", ShapePlacementLogicFacingWithTurn.INSTANCE, ShapeTransformationResolverFacingWithTurn.INSTANCE),
    ARCH_D4A("arch_d4a", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    ARCH_D4B("arch_d4b", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    ARCH_D4C("arch_d4c", ShapePlacementLogicOnFace.ARCH, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),

    BANISTER_PLAIN_BOTTOM("banister_plain_bottom", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 10),
    BANISTER_PLAIN("banister_plain", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 10),
    BANISTER_PLAIN_TOP("banister_plain_top", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 10),
    BANISTER_PLAIN_END("banister_plain_end", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 8),
    BANISTER_PLAIN_INNER_CORNER("banister_plain_inner_corner", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 6),

    BANISTER_FANCY_BOTTOM("banister_fancy_bottom", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 5),
    BANISTER_FANCY("banister_fancy", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 5),
    BANISTER_FANCY_TOP("banister_fancy_top", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 5),
    BANISTER_FANCY_END("banister_fancy_end", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 2),
    BANISTER_FANCY_NEWEL_TALL("banister_fancy_newel_tall", ShapePlacementLogicNewel.INSTANCE, ShapeTransformationResolverNewel.INSTANCE, 1, 2),

    BALUSTRADE_PLAIN("balustrade_plain", ShapePlacementLogicOnFace.EDGE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 10),
    BALUSTRADE_PLAIN_OUTER_CORNER("balustrade_plain_outer_corner", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    BALUSTRADE_PLAIN_INNER_CORNER("balustrade_plain_inner_corner", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 8),
    BALUSTRADE_PLAIN_WITH_NEWEL("balustrade_plain_with_newel", ShapePlacementLogicOnFace.EDGE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 6),
    BALUSTRADE_PLAIN_END("balustrade_plain_end", ShapePlacementLogicBanister.INSTANCE, ShapeTransformationResolverBanister.INSTANCE, 1, 8),

    BALUSTRADE_FANCY("balustrade_fancy", ShapePlacementLogicOnFace.EDGE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 5),
    BALUSTRADE_FANCY_OUTER_CORNER("balustrade_fancy_outer_corner", ShapePlacementLogicOnFace.CORNER, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    BALUSTRADE_FANCY_WITH_NEWEL("balustrade_fancy_with_newel", ShapePlacementLogicOnFace.EDGE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 3),
    BALUSTRADE_FANCY_NEWEL("balustrade_fancy_newel", ShapePlacementLogicNewel.INSTANCE, ShapeTransformationResolverNewel.INSTANCE, 1, 4),

    CLADDING_SHEET("cladding_sheet", ShapePlacementLogicCladding.INSTANCE, ShapeTransformationResolverCladding.INSTANCE, 1, 16),
    ROOF("roof", ShapePlacementLogicSmart.ALONG_RUN, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 2),
    CORNICE_SMART("cornice_smart", ShapePlacementLogicSmart.CORNICE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 4),
    ARCHITRAVE_SMART("architrave_smart", ShapePlacementLogicSmart.ALONG_RUN, ShapeTransformationResolverPointedWithSpin.INSTANCE),
    BALUSTRADE_PLAIN_SMART("balustrade_plain_smart", ShapePlacementLogicSmart.BALUSTRADE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 10),
    BALUSTRADE_FANCY_SMART("balustrade_fancy_smart", ShapePlacementLogicSmart.BALUSTRADE, ShapeTransformationResolverPointedWithSpin.INSTANCE, 1, 5),
    BALUSTRADE_PLAIN_MIXED_LEFT("balustrade_plain_mixed_left", BalustradeLayout.MIXED_LEFT.variant(PLAIN)),
    BALUSTRADE_PLAIN_MIXED_RIGHT("balustrade_plain_mixed_right", BalustradeLayout.MIXED_RIGHT.variant(PLAIN)),
    BALUSTRADE_FANCY_MIXED_LEFT("balustrade_fancy_mixed_left", BalustradeLayout.MIXED_LEFT.variant(FANCY)),
    BALUSTRADE_FANCY_MIXED_RIGHT("balustrade_fancy_mixed_right", BalustradeLayout.MIXED_RIGHT.variant(FANCY)),
    BALUSTRADE_PLAIN_T_NORTH_WEST("balustrade_plain_t_north_west", BalustradeLayout.T_NORTH_WEST.variant(PLAIN)),
    BALUSTRADE_PLAIN_T_NORTH_EAST("balustrade_plain_t_north_east", BalustradeLayout.T_NORTH_EAST.variant(PLAIN)),
    BALUSTRADE_PLAIN_T_SOUTH_WEST("balustrade_plain_t_south_west", BalustradeLayout.T_SOUTH_WEST.variant(PLAIN)),
    BALUSTRADE_PLAIN_T_SOUTH_EAST("balustrade_plain_t_south_east", BalustradeLayout.T_SOUTH_EAST.variant(PLAIN)),
    BALUSTRADE_PLAIN_CROSS("balustrade_plain_cross", BalustradeLayout.CROSS.variant(PLAIN)),
    BALUSTRADE_FANCY_T_NORTH_WEST("balustrade_fancy_t_north_west", BalustradeLayout.T_NORTH_WEST.variant(FANCY)),
    BALUSTRADE_FANCY_T_NORTH_EAST("balustrade_fancy_t_north_east", BalustradeLayout.T_NORTH_EAST.variant(FANCY)),
    BALUSTRADE_FANCY_T_SOUTH_WEST("balustrade_fancy_t_south_west", BalustradeLayout.T_SOUTH_WEST.variant(FANCY)),
    BALUSTRADE_FANCY_T_SOUTH_EAST("balustrade_fancy_t_south_east", BalustradeLayout.T_SOUTH_EAST.variant(FANCY)),
    BALUSTRADE_FANCY_CROSS("balustrade_fancy_cross", BalustradeLayout.CROSS.variant(FANCY)),
    BALUSTRADE_PLAIN_CROSS_SPLIT_WEST("balustrade_plain_cross_split_west", BalustradeLayout.CROSS_SPLIT_WEST.variant(PLAIN)),
    BALUSTRADE_PLAIN_CROSS_SPLIT_EAST("balustrade_plain_cross_split_east", BalustradeLayout.CROSS_SPLIT_EAST.variant(PLAIN)),
    BALUSTRADE_FANCY_CROSS_SPLIT_WEST("balustrade_fancy_cross_split_west", BalustradeLayout.CROSS_SPLIT_WEST.variant(FANCY)),
    BALUSTRADE_FANCY_CROSS_SPLIT_EAST("balustrade_fancy_cross_split_east", BalustradeLayout.CROSS_SPLIT_EAST.variant(FANCY));


    private static final Map<String, EnumShape> NAME_LOOKUP = Arrays.stream(values())
            .collect(Collectors.toMap(EnumShape::getName, Function.identity()));
    private static final Map<Identifier, EnumShape> ID_LOOKUP = Arrays.stream(values())
            .collect(Collectors.toMap(EnumShape::getId, Function.identity()));
    private static final Map<BalustradeLayout.Variant, EnumShape> BALUSTRADE_GEOMETRY = Arrays.stream(values())
            .filter(EnumShape::isGeometryOnly).collect(Collectors.toMap(shape -> shape.balustrade, Function.identity()));
    private final String name;
    private final String localizationKey;
    private final Identifier id;
    private final IShapePlacementLogic<?> placementLogic;
    private final IShapeTransformationResolver transformationResolver;
    private final int materialCost;
    private final int itemsProduced;
    private final @Nullable BalustradeLayout.Variant balustrade;

    EnumShape(String name, BalustradeLayout.Variant balustrade) {
        this(name, ShapePlacementLogicStatic.INSTANCE, orientation -> ITrans3.ofIdentity(), 1, 1, balustrade);
    }

    EnumShape(String name, IShapePlacementLogic<?> placementLogic,
              IShapeTransformationResolver transformationResolver) {
        this(name, placementLogic, transformationResolver, 1, 1);
    }

    EnumShape(String name, IShapePlacementLogic<?> placementLogic,
              IShapeTransformationResolver transformationResolver, int materialCost, int itemsProduced) {
        this(name, placementLogic, transformationResolver, materialCost, itemsProduced, null);
    }

    EnumShape(String name, IShapePlacementLogic<?> placementLogic,
              IShapeTransformationResolver transformationResolver, int materialCost, int itemsProduced,
              @Nullable BalustradeLayout.Variant balustrade) {
        this.name = name;
        this.localizationKey = String.format("shape.%s.%s", ArchitectureMod.MOD_ID, name);
        this.id = Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, String.format("shape/%s", name));
        this.placementLogic = placementLogic;
        this.transformationResolver = transformationResolver;
        this.materialCost = materialCost;
        this.itemsProduced = itemsProduced;
        this.balustrade = balustrade;
    }

    public boolean isGeometryOnly() {
        return this.balustrade != null;
    }

    public @Nullable BalustradeLayout getBalustradeLayout() {
        return this.balustrade == null ? null : this.balustrade.layout();
    }

    @Nullable BalustradeLayout.Variant balustradeVariant() {
        return this.balustrade;
    }

    public static EnumShape balustradeGeometry(BalustradeLayout layout, BalustradeLayout.Style style) {
        return Objects.requireNonNull(BALUSTRADE_GEOMETRY.get(layout.variant(style)));
    }

    public int getMaterialCost() {
        return this.materialCost;
    }

    public int getItemsProduced() {
        return this.itemsProduced;
    }

    /**
     * Gets the EnumShape with the given name.
     *
     * @param name The name of the EnumShape.
     * @return The EnumShape with the given name.
     * @throws NullPointerException if there is no EnumShape with the given name.
     */
    public static EnumShape byName(String name) {
        var shape = NAME_LOOKUP.get(name);
        return Objects.requireNonNull(shape, "No shape with name " + name);
    }

    /**
     * Gets the EnumShape with the given id.
     *
     * @param id The id of the EnumShape.
     * @return The EnumShape with the given id.
     * @throws NullPointerException if there is no EnumShape with the given id.
     */
    public static EnumShape byId(Identifier id) {
        var shape = ID_LOOKUP.get(id);
        return Objects.requireNonNull(shape, "No shape with id " + id);
    }

    public String getName() {
        return this.name;
    }

    public Identifier getId() {
        return this.id;
    }

    public Identifier getAssetLocation() {
        return Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, String.format("shape/%s.objson", this == CLADDING_SHEET ? "cladding" : this.name));
    }

    public String getLocalizationKey() {
        return this.localizationKey;
    }

    public <T extends BlockArchitecture> IShapePlacementLogic<T> getPlacementLogic() {
        // We're just using the minimum bounds of the interface so this is perfectly safe
        // noinspection unchecked
        return (IShapePlacementLogic<T>) this.placementLogic;
    }

    public IShapeTransformationResolver getTransformationResolver() {
        return this.transformationResolver;
    }

    public IMesh<String, PolygonData> getMesh() {
        return ShapeMeshes.getMesh(this);
    }

    public EnumShape getDefaultGeometry() {
        return switch (this) {
            case ROOF -> ROOF_TILE;
            case WINDOW_MULLION_SMART -> WINDOW_SMART;
            case STAIRS_SMART -> STAIRS;
            case CORNICE_SMART -> CORNICE_BOTTOM;
            case ARCHITRAVE_SMART -> ARCHITRAVE;
            case BALUSTRADE_PLAIN_SMART -> BALUSTRADE_PLAIN;
            case BALUSTRADE_FANCY_SMART -> BALUSTRADE_FANCY;
            default -> this;
        };
    }

    public IVoxelizer getVoxelizer() {
        return ShapeMeshes.getVoxelizer(this);
    }
}
