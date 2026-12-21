package com.tridevmc.architecture.compat.fusion;

import com.tridevmc.architecture.client.render.surface.ShapeSurfaceMaterials;
import com.tridevmc.architecture.common.drop.IModDrop;
import com.tridevmc.architecture.common.drop.RegisterDrop;

/**
 * Client-only compatibility drop that lets shapes sample Fusion's dynamic block state models,
 * enabling connected textures such as Rechiseled's connecting blocks.
 */
@RegisterDrop(requiredMod = "fusion", clientOnly = true)
public class FusionDrop implements IModDrop {

    @Override
    public void onClientSetup() {
        ShapeSurfaceMaterials.replace(FusionSurfaceMaterialProvider.INSTANCE);
    }

}
