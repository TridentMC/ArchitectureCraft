package com.tridevmc.architecture.client;

import com.tridevmc.compound.config.ConfigType;
import com.tridevmc.compound.config.ConfigValue;
import net.neoforged.fml.config.ModConfig;

@ConfigType(ModConfig.Type.CLIENT)
public class ArchitectureConfig {
    @ConfigValue(requiresWorldRestart = true,
            comment = "Use experimental 1.12 vertex lighting with ambient occlusion. Requires reopening the world.")
    public boolean experimentalShapeLighting = false;
}
