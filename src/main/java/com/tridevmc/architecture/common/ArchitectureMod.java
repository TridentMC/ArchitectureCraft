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

package com.tridevmc.architecture.common;

import com.tridevmc.architecture.client.proxy.ClientProxy;
import com.tridevmc.architecture.common.proxy.CommonProxy;
import com.tridevmc.compound.drop.ModDrops;
import com.tridevmc.compound.network.core.CompoundNetwork;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;

import static com.tridevmc.architecture.common.ArchitectureMod.MOD_ID;

@Mod(MOD_ID)
public class ArchitectureMod {
    public static final String MOD_ID = "architecturecraft";

    public static final ArchitectureContent CONTENT = new ArchitectureContent();
    public static final ModDrops DROPS = new ModDrops();
    public static ArchitectureMod INSTANCE;

    public static CommonProxy PROXY;

    public ArchitectureMod() {
        var container = ModLoadingContext.get().getActiveContainer();
        ArchitectureMod.INSTANCE = this;
        PROXY = FMLEnvironment.getDist().isClient() ? new ClientProxy(container) : new CommonProxy();

        DROPS.load();
        var modEventBus = container.getEventBus();
        modEventBus.addListener(this::onSetup);
        modEventBus.register(CONTENT);
        // remove this check once we have an event handler in the commonproxy,
        // latest event bus screams at us for registering an empty object.
        if (FMLEnvironment.getDist().isClient()) {
            modEventBus.register(PROXY);
        }
    }

    public void onSetup(FMLCommonSetupEvent e) {
        PROXY.setup(e);
        DROPS.commonSetup();

        CompoundNetwork.createNetwork(ModLoadingContext.get().getActiveContainer(), "network");
    }

}

