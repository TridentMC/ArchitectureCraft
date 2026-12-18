package com.tridevmc.architecture.client;

import com.tridevmc.compound.config.ConfigType;
import com.tridevmc.compound.config.ConfigValue;
import net.neoforged.fml.config.ModConfig;

@ConfigType(ModConfig.Type.CLIENT)
public class ArchitectureConfig {
    @ConfigValue(requiresWorldRestart = true,
            comment = "Upload shape geometry directly with ArchitectureCraft vertex lighting when ambient occlusion is enabled. Requires reopening the world.")
    public boolean directGeometryUpload = false;
}
