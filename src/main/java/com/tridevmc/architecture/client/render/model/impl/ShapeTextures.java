package com.tridevmc.architecture.client.render.model.impl;

import com.tridevmc.architecture.client.proxy.ClientProxy;
import com.tridevmc.architecture.client.render.IShapeTextures;
import com.tridevmc.architecture.client.render.model.baked.IArchitectureBakedModel;
import com.tridevmc.architecture.client.render.model.baked.TextureTile;
import com.tridevmc.architecture.client.render.model.impl.TextureSeams.EnumLayer;
import com.tridevmc.architecture.common.block.state.BlockStateShape;
import com.tridevmc.architecture.core.model.mesh.IPolygon;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.MultimapBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

public final class ShapeTextures implements IShapeTextures {
    public static final ShapeTextures INSTANCE = new ShapeTextures();
    private static final Direction[] DIRECTIONS = Direction.values();

    private volatile Predicate<TextureAtlasSprite> connected = sprite -> false;

    private ShapeTextures() {}

    @Override
    public synchronized void register(Predicate<TextureAtlasSprite> matcher) {
        this.connected = this.connected.or(Objects.requireNonNull(matcher));
    }

    Surface resolve(BlockGetter level, BlockPos pos, BlockState shape, BlockState original, EnumLayer layer) {
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (!ClientProxy.useConnectedTextures()) {
            return new Surface(models.getParticleMaterial(original));
        }
        var state = ShapeMaterialView.fullBlock(original);
        var model = models.get(state);
        var material = model.particleMaterial();
        if (!(level instanceof BlockAndTintGetter region) || level == BlockAndTintGetter.EMPTY
                || !(shape instanceof BlockStateShape shapeState) || model instanceof IArchitectureBakedModel
                || !this.connected.test(material.sprite())) {
            return new Surface(original == state ? material : models.getParticleMaterial(original));
        }

        var isolated = sample(model, new ShapeMaterialView(region, pos, state, Map.of()));
        var samples = Maps.<Map<BlockPos, BlockState>, ImmutableListMultimap<Direction, TextureTile>>newHashMap();
        var joined = Maps.<ITextureSurface, List<TextureTile>>newHashMap();
        TextureSeams.connections(region, pos, shapeState, layer, state).forEach((surface, contacts) -> {
            var neighbors = surface.project(pos, state, contacts);
            var tiles = samples.computeIfAbsent(neighbors, positions ->
                    sample(model, new ShapeMaterialView(region, pos, state, positions))).get(surface.face());
            if (!tiles.equals(isolated.get(surface.face()))) joined.put(surface, tiles);
        });
        return new Surface(material, isolated, Map.copyOf(joined));
    }

    private static ImmutableListMultimap<Direction, TextureTile> sample(BlockStateModel model, ShapeMaterialView view) {
        var state = view.material();
        var pos = view.origin();
        var parts = Lists.<BlockStateModelPart>newArrayListWithExpectedSize(1);
        model.collectParts(view, pos, state, RandomSource.create(state.getSeed(pos)), parts);
        var tiles = MultimapBuilder.enumKeys(Direction.class).arrayListValues().<Direction, TextureTile>build();
        for (var part : parts) {
            for (var direction : DIRECTIONS) {
                for (var quad : part.getQuads(direction)) {
                    tiles.put(direction, TextureTile.from(quad));
                }
            }
            for (var quad : part.getQuads(null)) {
                tiles.put(quad.direction(), TextureTile.from(quad));
            }
        }
        for (var direction : DIRECTIONS) {
            if (!TextureTile.coversFace(tiles.get(direction))) {
                tiles.removeAll(direction);
            }
        }
        return ImmutableListMultimap.copyOf(tiles);
    }

    record Surface(Material.Baked material, ImmutableListMultimap<Direction, TextureTile> isolated,
                   Map<ITextureSurface, List<TextureTile>> joined) {
        Surface(Material.Baked material) {
            this(material, ImmutableListMultimap.of(), Map.of());
        }

        boolean wraps() {
            return !this.isolated.isEmpty();
        }

        List<TextureTile> tiles(IPolygon<?> polygon) {
            var tiles = this.isolated.get(polygon.getPolygonData().face().toDirection());
            return this.joined.isEmpty() ? tiles : this.joined.getOrDefault(ITextureSurface.of(polygon), tiles);
        }
    }
}
