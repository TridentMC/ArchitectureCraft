package com.tridevmc.architecture.client;

import com.tridevmc.compound.config.ConfigType;
import com.tridevmc.compound.config.ConfigValue;
import net.neoforged.fml.config.ModConfig;

@ConfigType(ModConfig.Type.CLIENT)
public class ArchitectureConfig {
    @ConfigValue(comment = "Connect Fusion textures across shared edges and wrap them around curved shapes. Applies immediately.")
    public boolean connectedTextures = true;

    @ConfigValue(
            comment = "Client-side. Upload shape geometry directly with ArchitectureCraft vertex lighting when ambient occlusion is enabled. Applies immediately.")
    public boolean directGeometryUpload = true;

    @ConfigValue(
            comment = "Client-side. Show a ghost preview of how a shape block will be placed when holding a shape item. Applies immediately.")
    public boolean showPlacementPreview = true;
}
