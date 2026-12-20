package com.tridevmc.architecture.client.ui;

import com.tridevmc.architecture.common.block.container.ContainerSawbench;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.EnumShapeCategory;
import com.tridevmc.compound.ui.element.Column;
import com.tridevmc.compound.ui.element.Grid;
import com.tridevmc.compound.ui.element.InventorySlot;
import com.tridevmc.compound.ui.element.Label;
import com.tridevmc.compound.ui.element.Panel;
import com.tridevmc.compound.ui.element.Row;
import com.tridevmc.compound.ui.element.Spacer;
import com.tridevmc.compound.ui.element.Stack;
import com.tridevmc.compound.ui.element.Surface;
import com.tridevmc.compound.ui.layout.Alignment;
import com.tridevmc.compound.ui.scope.ICompositionScope;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

final class SawbenchPanel {
    static final int SLOT_SIZE = 18;

    private static final int PANEL_PADDING = 6;
    private static final int COLUMN_GAP = 8;
    private static final int CATEGORY_WIDTH = 92;
    // Sizes the body to 8x18px slots plus the 14px scrollbar, leaving no gap before the scrollbar.
    private static final int CUTTING_WIDTH = 88;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int INVENTORY_WIDTH = INVENTORY_COLUMNS * SLOT_SIZE;
    private static final int PANEL_WIDTH = 2 * PANEL_PADDING + CUTTING_WIDTH + COLUMN_GAP + INVENTORY_WIDTH;

    private final ContainerSawbench menu;
    private final Map<EnumShape, ItemStack> previews = new EnumMap<>(EnumShape.class);
    private final SawbenchShapeBrowser browser;
    private BlockState material;

    SawbenchPanel(ContainerSawbench menu, Consumer<EnumShape> onSelection) {
        this.menu = menu;
        this.browser = new SawbenchShapeBrowser(this.previews::get, onSelection);
        this.tick();
    }

    void tick() {
        var input = this.menu.getInputStack();
        var replacement = input.getItem() instanceof BlockItem block
                ? block.getBlock().defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
        if (replacement != this.material) {
            this.material = replacement;
            for (var shape : EnumShapeCategory.ALL.getShapes()) {
                this.previews.put(shape, ItemShape.createStack(shape, replacement));
            }
        }
        this.browser.synchronizeSelection(this.menu.getSelectedShape());
    }

    void compose(ICompositionScope scope) {
        scope.e(new Stack(), root -> {
            root.layout().fillMax().padding(4).contentAlignment(Alignment.CENTER);
            root.e(new Panel(), panel -> {
                panel.layout().fixedWidth(PANEL_WIDTH).fillMaxHeight().maxHeight(288);
                panel.fillSlot(Panel.CONTENT_SLOT, content -> content.e(new Column(), column -> {
                    column.layout().padding(PANEL_PADDING).fillMax().spacing(PANEL_PADDING);
                    column.e(new Label(Component.translatable("architecturecraft.gui.sawbench.title"),
                            0x404040, false));
                    this.browser.composeSearch(column);
                    column.e(new Row(), body -> {
                        body.layout().fillMaxWidth().weight(1).spacing(COLUMN_GAP);
                        this.browser.composeCategories(body, CATEGORY_WIDTH);
                        this.browser.composeGrid(body);
                    });
                    column.e(new Row(), footer -> {
                        footer.layout().fillMaxWidth().spacing(COLUMN_GAP).verticalAlignment(Alignment.CENTER);
                        this.composeInventory(footer);
                        this.composeCutting(footer);
                    });
                }));
            });
        });
    }

    boolean clearFocusedSearch() {
        return this.browser.clearFocusedSearch();
    }

    private void composeInventory(ICompositionScope scope) {
        scope.e(new Column(), inventory -> {
            inventory.layout().weight(1);
            inventory.e(new Label(Component.translatable("container.inventory"), 0x404040, false));
            inventory.e(new Spacer(0, 2));
            inventory.e(new Grid(INVENTORY_COLUMNS), grid -> {
                for (int i = 2; i < 29; i++) {
                    grid.e(new InventorySlot(this.menu, i));
                }
            });
            inventory.e(new Spacer(0, 4));
            inventory.e(new Grid(INVENTORY_COLUMNS), hotbar -> {
                for (int i = 29; i < 38; i++) {
                    hotbar.e(new InventorySlot(this.menu, i));
                }
            });
        });
    }

    private void composeCutting(ICompositionScope scope) {
        scope.e(new Surface(0xFFAAAAAA, 0xFF777777, 1), tray -> {
            tray.layout().fixedSize(CUTTING_WIDTH, 34);
            tray.fillSlot(Surface.CONTENT_SLOT, content -> content.e(new Stack(), center -> {
                center.layout().fillMax().contentAlignment(Alignment.CENTER);
                center.e(new Row(), slots -> {
                    slots.layout().spacing(6).verticalAlignment(Alignment.CENTER);
                    slots.e(new InventorySlot(this.menu, 0));
                    slots.e(new Label(Component.literal("→"), 0x404040, false));
                    slots.e(new InventorySlot(this.menu, 1));
                });
            }));
        });
    }

}
