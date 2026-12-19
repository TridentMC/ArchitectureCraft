package com.tridevmc.architecture.client.debug;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.core.ArchitectureLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugEntryNoop;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RegisterDebugEntriesEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

public final class ArchitectureDebugOptions {
    private static final EnumSet<EnumOverlay> FAILED = EnumSet.noneOf(EnumOverlay.class);

    private ArchitectureDebugOptions() {
    }

    @SubscribeEvent
    public static void onExtractLevelRenderState(ExtractLevelRenderStateEvent event) {
        var minecraft = Minecraft.getInstance();
        var active = EnumSet.noneOf(EnumOverlay.class);
        for (var overlay : EnumOverlay.values()) {
            if (!overlay.isEnabled(minecraft)) {
                FAILED.remove(overlay);
            } else if (!FAILED.contains(overlay)) {
                active.add(overlay);
            }
        }
        if (active.isEmpty()) {
            return;
        }
        var hit = DebugShapeTargets.blockHit(minecraft);
        var needsPlacement = active.contains(EnumOverlay.VOXEL_HITBOX) || active.contains(EnumOverlay.VOXEL_BREAKDOWN);
        var placement = hit != null && needsPlacement
                ? DebugShapeTargets.heldShapePlacement(minecraft, hit) : null;
        var context = new OverlayContext(minecraft, hit, placement);
        try (var collector = event.getLevelExtractor().collectPerFrameMainThreadGizmos()) {
            for (var overlay : active) {
                try {
                    overlay.render(context);
                } catch (Exception e) {
                    FAILED.add(overlay);
                    ArchitectureLog.error("Debug overlay failed and stays off until toggled again: {}", overlay.id(), e);
                }
            }
        }
    }

    public static void register(RegisterDebugEntriesEvent event) {
        for (var overlay : EnumOverlay.values()) {
            event.register(overlay.id(), new DebugEntryNoop());
        }
    }

    record OverlayContext(Minecraft minecraft, @Nullable BlockHitResult hit,
                          @Nullable DebugShapeTargets.Placement placement) {
    }

    private enum EnumOverlay {
        PLACEMENT_OVERLAY("placement_overlay", PlacementFaceOverlay::render),
        VOXEL_HITBOX("voxel_hitbox", VoxelHitboxOverlay::render),
        VOXEL_BREAKDOWN("voxel_breakdown", VoxelBreakdownOverlay::render),
        SMART_CONNECTIONS("smart_connections", SmartConnectionOverlay::render);

        private final Identifier id;
        private final IOverlayRenderer renderer;

        EnumOverlay(String path, IOverlayRenderer renderer) {
            this.id = Identifier.fromNamespaceAndPath(ArchitectureMod.MOD_ID, path);
            this.renderer = renderer;
        }

        Identifier id() {
            return this.id;
        }

        boolean isEnabled(Minecraft minecraft) {
            return minecraft.debugEntries.isCurrentlyEnabled(this.id);
        }

        void render(OverlayContext context) {
            this.renderer.render(context);
        }
    }

    @FunctionalInterface
    private interface IOverlayRenderer {
        void render(OverlayContext context);
    }
}
