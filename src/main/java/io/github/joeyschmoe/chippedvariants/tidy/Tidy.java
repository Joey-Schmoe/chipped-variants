package io.github.joeyschmoe.chippedvariants.tidy;

import java.util.Collection;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Turns patterned stacks in a player's inventory into their plain form, always 1:1. Server side only.
 *
 * Each stack is first replaced in its own slot, so this never needs a free slot and nothing can end up
 * on the ground. Only then do the converted stacks join other stacks of the same item.
 */
public final class Tidy {
    private Tidy() {}

    /**
     * True if this stack can be replaced without losing anything. Stacks with extra data, such as a
     * custom name or a barrel's contents, are left alone: the plain stack wouldn't have it.
     */
    public static boolean canConvert(ItemStack stack, Map<Item, Item> plainForms) {
        Item plain = plainForms.get(stack.getItem());
        return plain != null && !stack.isEmpty() && stack.isComponentsPatchEmpty()
                && stack.getCount() <= new ItemStack(plain).getMaxStackSize();
    }

    /**
     * Converts the stacks in these slots, where possible.
     *
     * @param slots slots of the main inventory and hotbar (0-35); others are ignored
     * @return how many stacks were converted
     */
    public static int convert(Inventory inventory, Collection<Integer> slots, Map<Item, Item> plainForms) {
        SortedSet<Integer> converted = new TreeSet<>();
        for (int slot : slots) {
            if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) continue;
            ItemStack stack = inventory.getItem(slot);
            if (!canConvert(stack, plainForms)) continue;
            inventory.setItem(slot, new ItemStack(plainForms.get(stack.getItem()), stack.getCount()));
            converted.add(slot);
        }
        for (int slot : converted) merge(inventory, slot, converted);
        if (!converted.isEmpty()) inventory.setChanged();
        return converted.size();
    }

    /**
     * Moves a converted stack into others of the same item, lowest slot first, until it's empty or they
     * are full. Stacks that weren't converted are filled up too, but never move themselves.
     */
    private static void merge(Inventory inventory, int slot, SortedSet<Integer> converted) {
        ItemStack stack = inventory.getItem(slot);
        for (int other = 0; other < Inventory.INVENTORY_SIZE && !stack.isEmpty(); other++) {
            // Converted stacks only move to lower slots. The ones after this slot get their turn later.
            if (other == slot || (other > slot && converted.contains(other))) continue;
            ItemStack target = inventory.getItem(other);
            if (!ItemStack.isSameItemSameComponents(stack, target)) continue;
            int moved = Math.min(stack.getCount(), target.getMaxStackSize() - target.getCount());
            if (moved <= 0) continue;
            target.grow(moved);
            stack.shrink(moved);
        }
        if (stack.isEmpty()) inventory.setItem(slot, ItemStack.EMPTY);
    }
}
