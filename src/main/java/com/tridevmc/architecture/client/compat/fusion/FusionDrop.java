package com.tridevmc.architecture.client.compat.fusion;

import com.tridevmc.architecture.client.render.model.impl.ShapeTextures;
import com.tridevmc.compound.drop.IModDrop;
import com.tridevmc.compound.drop.RegisterDrop;
import com.supermartijn642.fusion.api.texture.DefaultTextureTypes;
import com.supermartijn642.fusion.api.texture.SpriteHelper;

@RegisterDrop(requiredMod = "fusion", clientOnly = true)
public final class FusionDrop implements IModDrop {
    @Override
    public void onClientSetup() {
        ShapeTextures.INSTANCE.register(sprite -> SpriteHelper.getTextureType(sprite) == DefaultTextureTypes.CONNECTING);
    }
}
