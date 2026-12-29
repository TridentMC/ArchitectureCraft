package com.tridevmc.architecture.client.render;

import com.tridevmc.architecture.client.render.model.impl.ShapeTextures;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.util.function.Predicate;

/** Registry for connected-texture sprite matchers used on shape surfaces. */
public interface IShapeTextures {
    static IShapeTextures instance() {
        return ShapeTextures.INSTANCE;
    }

    void register(Predicate<TextureAtlasSprite> matcher);
}
