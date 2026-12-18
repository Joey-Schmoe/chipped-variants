package io.github.joeyschmoe.chippedvariants.workbench;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Chipped's workbench menu with a choice of shape.
 *
 * Like Chipped's, it has no input slot: you select a stack in your own inventory and crafting
 * replaces it there. So no items are ever inside the menu, and closing it can't lose any.
 *
 * It extends Chipped's menu so that Chipped's screen can draw it, but every choice (selection,
 * shape, search, results) is kept here. Those choices only matter on the client. The server
 * gets the slot and the wanted item with each craft request and checks them from scratch.
 */
public class VariantWorkbenchMenu extends WorkbenchMenu {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ChippedVariants.MOD_ID);

    /** Typed as Chipped's menu because Chipped's screen class, which ours extends, is too. */
    public static final DeferredHolder<MenuType<?>, MenuType<WorkbenchMenu>> TYPE = MENUS.register("workbench",
            () -> IMenuTypeExtension.create((id, inventory, data) ->
                    new VariantWorkbenchMenu(id, inventory, data.readVarInt())));

    private static final int NONE = -1;

    private int selectedSlot = NONE;
    /** What the selected slot held when it was selected, to notice when it changes. */
    @Nullable
    private Item selectedItem;
    @Nullable
    private VariantShape shape;
    private ItemStack chosen = ItemStack.EMPTY;
    private String filter = "";
    private final List<ItemStack> results = new ArrayList<>();

    /** @param slot the inventory slot (0-35) to start with */
    public VariantWorkbenchMenu(int id, Inventory inventory, int slot) {
        super(id, inventory);
        select(slot);
    }

    @Override
    public MenuType<?> getType() {
        return TYPE.get();
    }

    // --- Selection and results (used by the screen) ---

    /** Called by Chipped's code with a slot number of this menu, for every click on a slot. */
    @Override
    public void selectStack(int menuSlot) {
        if (menuSlot >= 0 && menuSlot < slots.size()) select(slots.get(menuSlot).getContainerSlot());
    }

    private void select(int slot) {
        if (slot < 0 || slot >= ShapeConversion.INVENTORY_SLOTS || inventory.getItem(slot).isEmpty()) {
            reset();
            return;
        }
        selectedSlot = slot;
        selectedItem = inventory.getItem(slot).getItem();
        shape = ShapeConversion.shapeOf(selectedItem);
        chosen = new ItemStack(selectedItem);
        updateResults(filter);
    }

    /** Re-selects the slot if its item changed, e.g. after crafting. Returns true if it did. */
    public boolean refreshSelection() {
        if (selectedSlot == NONE || inventory.getItem(selectedSlot).is(selectedItem)) return false;
        select(selectedSlot);
        return true;
    }

    @Nullable
    public VariantShape shape() {
        return shape;
    }

    /** Switches to another shape, keeping the chosen pattern if it comes in that shape. */
    public void setShape(@Nullable VariantShape shape) {
        if (selectedSlot == NONE) return;
        this.shape = shape;
        Item pattern = ShapeConversion.withShape(chosen.isEmpty() ? selectedItem : chosen.getItem(), shape);
        chosen = pattern == null ? ItemStack.EMPTY : new ItemStack(pattern);
        updateResults(filter);
    }

    /** Every item the selected stack can become in this shape, ignoring the search. */
    public List<Item> options(@Nullable VariantShape shape) {
        return selectedSlot == NONE ? List.of() : ShapeConversion.options(level, selectedItem, shape);
    }

    @Override
    public void updateResults(@Nullable String filter) {
        setFilter(filter);
        results.clear();
        if (!level.isClientSide) return;
        String search = this.filter.toLowerCase(Locale.ROOT);
        for (Item option : options(shape)) {
            ItemStack stack = new ItemStack(option);
            if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(search)) results.add(stack);
        }
    }

    @Override
    public void setFilter(@Nullable String filter) {
        this.filter = filter == null ? "" : filter.strip();
    }

    @Override
    public void reset() {
        selectedSlot = NONE;
        selectedItem = null;
        shape = null;
        chosen = ItemStack.EMPTY;
        results.clear();
    }

    public int selectedSlot() {
        return selectedSlot;
    }

    public boolean hasSelection() {
        return selectedSlot != NONE;
    }

    /** The real stack in the inventory, not a copy: Chipped's screen compares it by identity. */
    @Override
    public ItemStack selectedStack() {
        return selectedSlot == NONE ? ItemStack.EMPTY : inventory.getItem(selectedSlot);
    }

    @Override
    public ItemStack chosenStack() {
        return chosen;
    }

    @Override
    public void setChosenStack(ItemStack stack) {
        chosen = stack;
    }

    @Override
    public List<ItemStack> results() {
        return results;
    }

    // --- Crafting (server) ---

    /** Chipped's own craft packet ends up here. It only knows 1:1 crafting, so it does nothing. */
    @Override
    public void craft(ItemStack stack, boolean replaceAll) {}

    /**
     * Handles a craft request. Nothing from the client is trusted: the slot must hold an item
     * that can become the target right now.
     *
     * @param all also convert every other stack of the same item
     */
    public void craft(int slot, Item target, boolean all) {
        if (slot < 0 || slot >= ShapeConversion.INVENTORY_SLOTS) return;
        Item source = inventory.getItem(slot).getItem();
        if (!ShapeConversion.canConvert(level, source, target)) return;
        ShapeConversion.convert(inventory, slot, target);
        if (all) {
            for (int i = 0; i < ShapeConversion.INVENTORY_SLOTS; i++) {
                if (i != slot && inventory.getItem(i).is(source)) ShapeConversion.convert(inventory, i, target);
            }
        }
        broadcastChanges();
    }
}
