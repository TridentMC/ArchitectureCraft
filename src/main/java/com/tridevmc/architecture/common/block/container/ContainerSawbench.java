package com.tridevmc.architecture.common.block.container;

import com.tridevmc.architecture.common.ArchitectureMod;
import com.tridevmc.architecture.common.item.ItemShape;
import com.tridevmc.architecture.common.shape.EnumShape;
import com.tridevmc.architecture.common.shape.EnumShapeCategory;
import com.tridevmc.compound.ui.container.CompoundContainerMenu;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;

public class ContainerSawbench extends CompoundContainerMenu {

    public final Inventory playerInventory;

    private final Container sawbenchInventory = new SimpleContainer(2);
    private final ContainerLevelAccess access;
    private final DataSlot selectedShapeIndex = DataSlot.standalone();
    private boolean resultPaid;

    public ContainerSawbench(Inventory playerInv, int id, ContainerLevelAccess access) {
        super(ArchitectureMod.CONTENT.universalMenuType, id);
        this.playerInventory = playerInv;
        this.access = access;

        // Add sawbench input slot (accepts blocks only)
        this.addSlot(new InputSlot());

        // Add sawbench output slot (result only, cannot place items)
        this.addSlot(new OutputSlot());

        // Player inventory (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, this.slots.size(), 0));
            }
        }

        // Hotbar (1x9)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, this.slots.size(), 0));
        }

        this.selectedShapeIndex.set(-1);
        this.addDataSlot(this.selectedShapeIndex);
    }

    public ContainerSawbench(Inventory playerInv, int id) {
        this(playerInv, id, ContainerLevelAccess.NULL);
    }

    public void selectShape(@Nullable EnumShape shape) {
        if (shape != null) {
            this.selectedShapeIndex.set(shape.ordinal());
        } else {
            this.selectedShapeIndex.set(-1);
        }
        this.updateResult();
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int buttonId) {
        if (buttonId >= 0 && buttonId < EnumShape.values().length) {
            var shape = EnumShape.values()[buttonId];
            if (!EnumShapeCategory.ALL.getShapes().contains(shape)) {
                return false;
            }
            this.selectShape(shape);
            return true;
        }
        return false;
    }

    @Nullable
    public EnumShape getSelectedShape() {
        int index = this.selectedShapeIndex.get();
        return index >= 0 && index < EnumShape.values().length ? EnumShape.values()[index] : null;
    }

    public @NotNull ItemStack getInputStack() {
        return this.sawbenchInventory.getItem(0);
    }

    private void updateResult() {
        if (this.resultPaid) {
            return;
        }
        var input = this.sawbenchInventory.getItem(0);
        var shape = this.getSelectedShape();
        var material = getInputMaterial(input);
        var result = ItemStack.EMPTY;
        if (shape != null && material != null && input.getCount() >= materialCost(shape, material)) {
            result = ItemShape.createStack(shape, material, shape.getItemsProduced());
        }
        this.sawbenchInventory.setItem(1, result);
    }

    @Nullable
    private static BlockState getInputMaterial(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return null;
        }
        var block = item.getBlock();
        var state = block.defaultBlockState();
        if (block == Blocks.GLASS || block instanceof StainedGlassBlock || block instanceof SlabBlock
                || state.isSolidRender() && !state.hasBlockEntity()) {
            return state;
        }
        return null;
    }

    private static int materialCost(EnumShape shape, BlockState material) {
        return shape.getMaterialCost() * (material.getBlock() instanceof SlabBlock ? 2 : 1);
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);

        if (slot != null && slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack.copy();

            if (slotIndex == 1) {
                // Taking from output slot
                if (!this.moveItemStackTo(slotStack, 2, 38, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(slotStack, result);
            } else if (slotIndex == 0) {
                // Taking from input slot
                if (!this.moveItemStackTo(slotStack, 2, 38, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // From player inventory - try to put in input
                if (getInputMaterial(slotStack) != null) {
                    if (!this.moveItemStackTo(slotStack, 0, 1, false)) {
                        return ItemStack.EMPTY;
                    }
                } else {
                    return ItemStack.EMPTY;
                }
            }

            if (slotStack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (slotStack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, slotStack);
        }

        return result;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return stillValid(this.access, player, ArchitectureMod.CONTENT.blockSawbench);
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        this.access.execute((level, pos) -> {
            if (!this.resultPaid) {
                this.sawbenchInventory.removeItemNoUpdate(1);
            }
            this.clearContainer(player, this.sawbenchInventory);
        });
    }

    private final class InputSlot extends Slot {
        private InputSlot() {
            super(ContainerSawbench.this.sawbenchInventory, 0, 0, 0);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return getInputMaterial(stack) != null;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            ContainerSawbench.this.updateResult();
        }
    }

    private final class OutputSlot extends Slot {
        private OutputSlot() {
            super(ContainerSawbench.this.sawbenchInventory, 1, 0, 0);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return false;
        }

        @Override
        public void onTake(@NotNull Player player, @NotNull ItemStack stack) {
            var menu = ContainerSawbench.this;
            if (!menu.resultPaid) {
                var input = menu.sawbenchInventory.getItem(0);
                var material = getInputMaterial(input);
                var shape = menu.getSelectedShape();
                if (material != null && shape != null) {
                    input.shrink(materialCost(shape, material));
                }
            }
            // A partial pickup leaves an already-paid batch in the result slot.
            menu.resultPaid = !this.getItem().isEmpty();
            menu.updateResult();
            super.onTake(player, stack);
        }
    }
}
