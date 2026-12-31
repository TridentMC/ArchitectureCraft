/*
 * MIT License
 *
 * Copyright (c) 2017 Benjamin K
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package com.tridevmc.architecture.client.proxy;

import com.tridevmc.architecture.client.ArchitectureConfig;
import com.tridevmc.architecture.client.debug.ArchitectureDebugEventListeners;
import com.tridevmc.architecture.client.debug.ArchitectureDebugOptions;
import com.tridevmc.architecture.client.render.ShapeBreakParticles;
import com.tridevmc.architecture.client.render.ShapeOutline;
import com.tridevmc.architecture.client.render.ShapePlacementPreview;
import com.tridevmc.architecture.client.render.ShapeSectionRenderer;
import com.tridevmc.architecture.client.render.model.geometry.ArchitectureBlockModel;
import com.tridevmc.architecture.client.render.model.geometry.ArchitectureItemModel;
import com.tridevmc.architecture.client.render.model.impl.BakedModelSawbench;
import com.tridevmc.architecture.client.ui.UISawbench;
import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.block.container.ContainerSawbench;
import com.tridevmc.architecture.common.proxy.CommonProxy;

import com.tridevmc.compound.config.CompoundConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.event.RegisterDebugEntriesEvent;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;

public class ClientProxy extends CommonProxy {
    private static ArchitectureConfig config;

    public ClientProxy(ModContainer container) {
        config = CompoundConfig.of(ArchitectureConfig.class, container, ArchitectureMod.MOD_ID + "-client.toml");
    }

    public static boolean useDirectGeometryUpload() {
        return config != null && config.directGeometryUpload;
    }

    public static boolean useConnectedTextures() {
        return config != null && config.connectedTextures;
    }

    public static boolean showPlacementPreview() {
        return config == null || config.showPlacementPreview;
    }


    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onConfigReloading(ModConfigEvent.Reloading event) {
        if (!event.getConfig().getModId().equals(ArchitectureMod.MOD_ID)) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.level != null) {
                minecraft.levelExtractor.allChanged();
            }
        });
    }

    @Override
    public void setup(FMLCommonSetupEvent e) {
        super.setup(e);
        NeoForge.EVENT_BUS.addListener(ShapeOutline::extract);
        NeoForge.EVENT_BUS.addListener(ShapePlacementPreview::extract);
        NeoForge.EVENT_BUS.addListener(ShapeSectionRenderer::addGeometry);
        NeoForge.EVENT_BUS.register(ArchitectureDebugOptions.class);
        if (!FMLEnvironment.isProduction())
            NeoForge.EVENT_BUS.register(ArchitectureDebugEventListeners.class);
    }

    @SubscribeEvent
    public void onClientSetup(FMLClientSetupEvent event) {
        ArchitectureMod.DROPS.clientSetup();
    }

    @SubscribeEvent
    public void onRegisterDebugEntries(RegisterDebugEntriesEvent event) {
        ArchitectureDebugOptions.register(event);
    }

    @SubscribeEvent
    public void onBlockModels(RegisterBlockStateModels event) {
        event.registerModel(Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, "mesh"),
                ArchitectureBlockModel.CODEC);
    }

    @SubscribeEvent
    public void onItemModels(RegisterItemModelsEvent event) {
        event.register(Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, "mesh"),
                ArchitectureItemModel.CODEC);
    }

    @SubscribeEvent
    public void onMenuScreenRegisterEvent(RegisterMenuScreensEvent e) {
        e.<ContainerSawbench, UISawbench>register(ArchitectureMod.CONTENT.universalMenuType,
                (menu, inventory, title) -> new UISawbench(menu, inventory.player));
    }

    @SubscribeEvent
    public void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerBlock(ShapeBreakParticles.INSTANCE, ArchitectureMod.CONTENT.blockShapes.values().toArray(Block[]::new));
    }

    @Override
    public void registerHandlers() {
        super.registerHandlers();
    }

    @Override
    public void execute(Runnable task) {
        Minecraft.getInstance().execute(task);
    }

}
