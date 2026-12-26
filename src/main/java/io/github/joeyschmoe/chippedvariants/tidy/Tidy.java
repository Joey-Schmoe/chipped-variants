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
 * on the ground. Joining them with other stacks of the same item is a second step.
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
     * Converts the stacks in these slots, where possible. Every stack stays in its slot.
     *
     * @param slots slots of the main inventory and hotbar (0-35); others are ignored
     * @return the slots that were converted
     */
    public static SortedSet<Integer> convert(Inventory inventory, Collection<Integer> slots, Map<Item, Item> plainForms) {
        SortedSet<Integer> converted = new TreeSet<>();
        for (int slot : slots) {
            if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) continue;
            ItemStack stack = inventory.getItem(slot);
            if (!canConvert(stack, plainForms)) continue;
            inventory.setItem(slot, new ItemStack(plainForms.get(stack.getItem()), stack.getCount()));
            converted.add(slot);
        }
        if (!converted.isEmpty()) inventory.setChanged();
        return converted;
    }

    /**
     * Moves converted stacks into others of the same item. Stacks that weren't converted are filled up
     * too, but never move themselves.
     *
     * @param held the selected hotbar slot. Its stack never moves, so nothing vanishes from the player's
     *             hand; it's filled up first instead.
     */
    public static void join(Inventory inventory, SortedSet<Integer> converted, int held) {
        for (int slot : converted) {
            if (slot == held) continue;
            moveInto(inventory, slot, held);
            for (int other = 0; other < Inventory.INVENTORY_SIZE; other++) {
                // Converted stacks only move to lower slots. The ones after this slot get their turn later.
                if (other < slot || !converted.contains(other)) moveInto(inventory, slot, other);
            }
        }
    }

    /** Moves as much as fits. Does nothing if the stacks don't match, or if it's the same slot. */
    private static void moveInto(Inventory inventory, int from, int to) {
        ItemStack stack = inventory.getItem(from);
        ItemStack target = inventory.getItem(to);
        if (from == to || stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, target)) return;
        int moved = Math.min(stack.getCount(), target.getMaxStackSize() - target.getCount());
        if (moved <= 0) return;
        target.grow(moved);
        stack.shrink(moved);
        if (stack.isEmpty()) inventory.setItem(from, ItemStack.EMPTY);
    }
}
