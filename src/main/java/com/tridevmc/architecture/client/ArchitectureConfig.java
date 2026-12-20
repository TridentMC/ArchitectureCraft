package com.tridevmc.architecture.client;

import com.tridevmc.compound.config.ConfigType;
import com.tridevmc.compound.config.ConfigValue;
import net.neoforged.fml.config.ModConfig;

@ConfigType(ModConfig.Type.CLIENT)
public class ArchitectureConfig {
    @ConfigValue(
            comment = "Client-side. Upload shape geometry directly with ArchitectureCraft vertex lighting when ambient occlusion is enabled. Applies immediately.")
    public boolean directGeometryUpload = true;
}
