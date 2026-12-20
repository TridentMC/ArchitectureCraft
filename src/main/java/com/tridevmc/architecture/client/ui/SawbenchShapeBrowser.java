package com.tridevmc.architecture.client.ui;

import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.EnumShapeCategory;
import com.tridevmc.compound.ui.element.Button;
import com.tridevmc.compound.ui.element.EnumSelectionMode;
import com.tridevmc.compound.ui.element.ILazyCollection;
import com.tridevmc.compound.ui.element.ILazySource;
import com.tridevmc.compound.ui.element.ISelection;
import com.tridevmc.compound.ui.element.ItemDisplay;
import com.tridevmc.compound.ui.element.Label;
import com.tridevmc.compound.ui.element.ListView;
import com.tridevmc.compound.ui.element.PrimitiveElement;
import com.tridevmc.compound.ui.element.Row;
import com.tridevmc.compound.ui.element.ScrollArea;
import com.tridevmc.compound.ui.element.Sprite;
import com.tridevmc.compound.ui.element.Stack;
import com.tridevmc.compound.ui.element.Surface;
import com.tridevmc.compound.ui.element.TextInput;
import com.tridevmc.compound.ui.element.Tooltip;
import com.tridevmc.compound.ui.layout.Alignment;
import com.tridevmc.compound.ui.layout.Bounds;
import com.tridevmc.compound.ui.layout.Constraints;
import com.tridevmc.compound.ui.layout.LayoutProperties;
import com.tridevmc.compound.ui.layout.Size;
import com.tridevmc.compound.ui.scope.ICompositionScope;
import com.tridevmc.compound.ui.screen.IScreenContext;
import com.tridevmc.compound.ui.sprite.IScreenSprite;
import com.tridevmc.compound.ui.state.State;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

final class SawbenchShapeBrowser {
    private static final int GRID_COLUMNS = 8;
    private static final IScreenSprite RECIPE_SLOT = IScreenSprite.of(
            Identifier.withDefaultNamespace("container/slot"));

    private static final long SELECTION_FLASH_NANOS = 220_000_000L;

    private final ILazySource.Mutable<EnumShape, EnumShape> source =
            ILazySource.mutable(EnumShapeCategory.ALL.getShapes(), shape -> shape);
    private final ListView<EnumShapeCategory> categories = new ListView<>();
    private final ISelection<EnumShape> selection = ISelection.create(EnumSelectionMode.SINGLE);
    private final ScrollArea shapeScroll = new ScrollArea();
    private final TextInput search = new TextInput();
    private final Button clear = new Button(false);
    private final Function<EnumShape, ItemStack> preview;
    private EnumShapeCategory category = EnumShapeCategory.ALL;
    private EnumShape flashedShape;
    private long selectionFlashStart;
    private boolean syncingSelection;

    SawbenchShapeBrowser(Function<EnumShape, ItemStack> preview, Consumer<EnumShape> onSelection) {
        this.preview = preview;
        // The creative-inventory scrollbar sits flush against the last column with no reserved gutter.
        this.shapeScroll.scrollbarStyle(ScrollArea.ScrollbarStyle.GRIPPY).scrollbarPadding(0);
        this.categories.setItems(List.of(EnumShapeCategory.values()));
        this.categories.setDisplayTextProvider(value ->
                Component.translatable(value.getTranslationKey()).getString());
        this.categories.setItemHeight(18);
        this.categories.setSelectedIndex(0);
        this.categories.setOnSelectionChanged(this::setCategory);
        this.selection.setOnSelectionChanged(shapes -> {
            if (!this.syncingSelection && !shapes.isEmpty()) {
                var selected = shapes.getFirst();
                this.flashedShape = selected;
                this.selectionFlashStart = System.nanoTime();
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                onSelection.accept(selected);
            }
        });
        this.search.setMaxLength(96)
                .setHint(Component.translatable("container.architecturecraft.sawbench.search")
                        .withStyle(ChatFormatting.GRAY))
                .setResponder(this::filter);
        this.clear.addPressListener((x, y) -> this.search.setValue(""));
        this.clear.setEnabled(false);
    }

    void composeSearch(ICompositionScope scope) {
        scope.e(new Row(), toolbar -> {
            toolbar.layout().fillMaxWidth().fixedHeight(18).spacing(4);
            toolbar.e(this.search, input -> input.layout().weight(1).fixedHeight(18));
            toolbar.e(this.clear, button -> {
                button.layout().fixedSize(40, 18);
                button.fillSlot(Button.CONTENT_SLOT, text -> text.e(new Label(
                        Component.translatable("container.architecturecraft.sawbench.clear"),
                        0xFFFFFF, true)));
            });
        });
    }

    void composeCategories(ICompositionScope scope, int width) {
        scope.e(this.categories, list -> list.layout().fixedWidth(width).fillMaxHeight());
    }

    void composeGrid(ICompositionScope scope) {
        scope.e(new Stack(), shapes -> {
            shapes.layout().fillMaxHeight().weight(1);
            shapes.e(new Surface(0xFF8B8B8B, 0xFF555555, 1), background -> background.layout().fillMax());
            shapes.e(new Label(() -> this.source.size() == 0
                    ? Component.translatable("container.architecturecraft.sawbench.no_matches")
                    : Component.empty(), () -> 0xFFFFFF, () -> true).setWrap(true),
                    empty -> empty.layout().fillMaxWidth().margin(3));
            shapes.e(this.shapeScroll, scroll -> {
                scroll.layout().fillMax();
                scroll.fillSlot(ScrollArea.CONTENT_SLOT, content -> {
                    // The default white outline vanishes into the slot's white bottom/right border.
                    var grid = ILazyCollection.grid(this.source, GRID_COLUMNS, SawbenchPanel.SLOT_SIZE,
                            SawbenchPanel.SLOT_SIZE, 0, this::composeShape).selection(this.selection);
                    grid.selectionOutline(0xFFFFD54F, 0xFF808080);
                    content.e(grid);
                });
            });
        });
    }

    private void composeShape(EnumShape shape, ICompositionScope scope) {
        var hovered = State.of(false);
        var tooltip = new Tooltip(Component.translatable(shape.getLocalizationKey()));
        tooltip.setDelay(0);
        scope.e(tooltip, tooltipScope -> {
            tooltipScope.layout().fixedSize(SawbenchPanel.SLOT_SIZE, SawbenchPanel.SLOT_SIZE);
            tooltipScope.onMouseEnter(() -> hovered.set(true));
            tooltipScope.onMouseExit(() -> hovered.set(false));
            tooltipScope.fillSlot(Tooltip.CONTENT_SLOT, content -> content.e(new Stack(), tile -> {
                tile.layout().fillMax().contentAlignment(Alignment.CENTER);
                tile.e(new Sprite(RECIPE_SLOT), background -> background.layout().fillMax());
                tile.e(new ShapeHighlight(shape, hovered), highlight -> highlight.layout().fillMax());
                tile.e(new ItemDisplay(() -> this.preview.apply(shape)));
            }));
        });
    }

    private final class ShapeHighlight extends PrimitiveElement {
        private final EnumShape shape;
        private final State<Boolean> hovered;

        private ShapeHighlight(EnumShape shape, State<Boolean> hovered) {
            this.shape = shape;
            this.hovered = hovered;
        }

        @Override
        public boolean isHitTestable() {
            return false;
        }

        @Override
        public Size measure(Constraints constraints, LayoutProperties props, List<Size> children) {
            return new Size(0, 0);
        }

        @Override
        protected void drawElement(IScreenContext context, @Nonnull Bounds bounds) {
            boolean selected = SawbenchShapeBrowser.this.selection.isSelected(this.shape);
            boolean hover = this.hovered.get();
            int x = bounds.x();
            int y = bounds.y();
            int width = bounds.width();
            int height = bounds.height();
            if (selected) {
                context.drawRect(x, y, width, height, 0x44FFD54F);
            }
            if (hover) {
                context.drawRect(x, y, width, height, selected ? 0x2EFFFFFF : 0x40FFFFFF);
            }
            long elapsed = System.nanoTime() - SawbenchShapeBrowser.this.selectionFlashStart;
            if (SawbenchShapeBrowser.this.flashedShape == this.shape
                    && elapsed >= 0 && elapsed < SELECTION_FLASH_NANOS) {
                float remaining = 1.0F - (float) elapsed / SELECTION_FLASH_NANOS;
                int alpha = (int) (0xB0 * remaining * remaining);
                context.drawRect(x, y, width, height, (alpha << 24) | 0x00FFE9A8);
            }
            if (hover && !selected) {
                context.drawRectOutline(x, y, width, height, 0x99FFFFFF, 1);
            }
        }
    }

    private void setCategory(EnumShapeCategory category) {
        if (this.category == category) {
            return;
        }
        this.category = category;
        this.filter(this.search.getValue());
    }

    private void filter(String query) {
        var words = Arrays.stream(normalize(query).split("\\s+"))
                .filter(word -> !word.isEmpty()).toList();
        this.source.reset(this.category.getShapes().stream().filter(shape -> {
            var name = normalize(Component.translatable(shape.getLocalizationKey()).getString()
                    + " " + shape.getName());
            return words.stream().allMatch(name::contains);
        }).toList());
        this.shapeScroll.scrollTo(0, 0);
        this.clear.setEnabled(!query.isEmpty());
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ').strip();
    }

    void synchronizeSelection(@Nullable EnumShape selected) {
        this.syncingSelection = true;
        try {
            this.selection.setSelectedKeys(selected != null && this.selection.getKeys().contains(selected)
                    ? List.of(selected) : List.of());
        } finally {
            this.syncingSelection = false;
        }
    }

    boolean clearFocusedSearch() {
        if (!this.search.isFocused() || this.search.getValue().isEmpty()) {
            return false;
        }
        this.search.setValue("");
        return true;
    }
}
