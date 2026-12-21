package com.tridevmc.architecture.common.drop;

import com.tridevmc.architecture.core.ArchitectureLog;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforgespi.language.ModFileScanData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Discovers and manages mod drops using NeoForge's annotation scan data.
 */
public class ModDrops {

    private final List<IModDrop> loadedDrops = new ArrayList<>();

    /**
     * Scans for {@link RegisterDrop}-annotated drops and loads those whose requirements are met.
     */
    public void load() {
        if (!this.loadedDrops.isEmpty()) {
            return;
        }
        boolean client = FMLEnvironment.getDist().isClient();
        for (ModFileScanData scanData : ModList.get().getAllScanData()) {
            for (ModFileScanData.AnnotationData annotation : scanData.getAnnotations()) {
                if (!RegisterDrop.class.getName().equals(annotation.annotationType().getClassName())) {
                    continue;
                }
                Map<String, Object> data = annotation.annotationData();
                String requiredMod = data.get("requiredMod") instanceof String value ? value : "";
                boolean clientOnly = Boolean.TRUE.equals(data.get("clientOnly"));
                if (requiredMod.isEmpty() || !ModList.get().isLoaded(requiredMod)) {
                    continue;
                }
                if (clientOnly && !client) {
                    continue;
                }
                try {
                    Class<?> dropClass = Class.forName(annotation.memberName());
                    if (!IModDrop.class.isAssignableFrom(dropClass)) {
                        ArchitectureLog.warn("Ignoring drop {}: does not implement IModDrop", dropClass.getName());
                        continue;
                    }
                    IModDrop drop = (IModDrop) dropClass.getDeclaredConstructor().newInstance();
                    this.loadedDrops.add(drop);
                    drop.onLoad();
                    ArchitectureLog.info("Loaded mod drop {} for {}", dropClass.getSimpleName(), requiredMod);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ArchitectureLog.error("Failed to load mod drop " + annotation.memberName(), e);
                }
            }
        }
    }

    /**
     * Invokes the client setup hook on all loaded drops.
     */
    public void clientSetup() {
        for (IModDrop drop : this.loadedDrops) {
            try {
                drop.onClientSetup();
            } catch (RuntimeException | LinkageError e) {
                ArchitectureLog.error("Mod drop failed during client setup: " + drop.getClass().getName(), e);
            }
        }
    }

}
