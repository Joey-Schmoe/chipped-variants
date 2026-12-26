package io.github.joeyschmoe.chippedvariants.tidy;

import java.util.Collection;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Turns patterned stacks in a player's inventory or a chest into their plain form, always 1:1. Server side only.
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
     * @param container a player's inventory, or the contents of a chest
     * @param slots     slots that don't exist are ignored
     * @return the slots that were converted
     */
    public static SortedSet<Integer> convert(Container container, Collection<Integer> slots, Map<Item, Item> plainForms) {
        SortedSet<Integer> converted = new TreeSet<>();
        for (int slot : slots) {
            if (slot < 0 || slot >= size(container)) continue;
            ItemStack stack = container.getItem(slot);
            if (!canConvert(stack, plainForms)) continue;
            container.setItem(slot, new ItemStack(plainForms.get(stack.getItem()), stack.getCount()));
            converted.add(slot);
        }
        if (!converted.isEmpty()) container.setChanged();
        return converted;
    }

    /** How many slots the keys may touch. For a player: main inventory and hotbar, no armor or offhand. */
    public static int size(Container container) {
        return container instanceof Inventory ? Inventory.INVENTORY_SIZE : container.getContainerSize();
    }

    /**
     * Moves converted stacks into others of the same item. Stacks that weren't converted are filled up
     * too, but never move themselves. In a player's inventory, the held stack never moves either, so
     * nothing vanishes from the player's hand; it's filled up first instead.
     */
    public static void join(Container container, SortedSet<Integer> converted) {
        int held = container instanceof Inventory inventory ? inventory.selected : -1;
        for (int slot : converted) {
            if (slot == held) continue;
            if (held >= 0) moveInto(container, slot, held);
            for (int other = 0; other < size(container); other++) {
                // Converted stacks only move to lower slots. The ones after this slot get their turn later.
                if (other < slot || !converted.contains(other)) moveInto(container, slot, other);
            }
        }
    }

    /** Moves as much as fits. Does nothing if the stacks don't match, or if it's the same slot. */
    private static void moveInto(Container container, int from, int to) {
        ItemStack stack = container.getItem(from);
        ItemStack target = container.getItem(to);
        if (from == to || stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, target)) return;
        int moved = Math.min(stack.getCount(), container.getMaxStackSize(target) - target.getCount());
        if (moved <= 0) return;
        target.grow(moved);
        stack.shrink(moved);
        // Put both back, so that a chest knows it has changed and gets saved.
        container.setItem(to, target);
        container.setItem(from, stack.isEmpty() ? ItemStack.EMPTY : stack);
    }
}
