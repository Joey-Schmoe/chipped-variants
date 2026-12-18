package io.github.joeyschmoe.chippedvariants.workbench;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

/**
 * The crafting rules of our workbench: what an item can become, how many you get, and the
 * inventory change itself. The client uses the same rules to show the amounts, but only the
 * server changes items.
 *
 * Patterns come from Chipped's own workbench recipes, read while the game runs, so nothing
 * here lists blocks. Shapes come from our registry. In this class a null shape means the
 * full block (or any Chipped item that has no shapes, such as a door).
 */
public final class ShapeConversion {
    /** Main inventory plus hotbar. Armor and offhand are never touched. */
    public static final int INVENTORY_SLOTS = Inventory.INVENTORY_SIZE;

    /** Built on first use, after every item is registered. */
    private static final class Lookup {
        static final Map<Item, EnumMap<VariantShape, Item>> SHAPES = new HashMap<>();
        static final Map<Item, Item> PARENTS = new HashMap<>();
        static final Map<Item, VariantShape> SHAPE_OF = new HashMap<>();

        static {
            for (VariantRegistry.Registered v : VariantRegistry.variants()) {
                Item parent = BuiltInRegistries.ITEM.get(v.entry().parent());
                Item item = v.item().get();
                SHAPES.computeIfAbsent(parent, p -> new EnumMap<>(VariantShape.class)).put(v.shape(), item);
                PARENTS.put(item, parent);
                SHAPE_OF.put(item, v.shape());
            }
        }
    }

    /** How many items one conversion uses up, and how many it makes. */
    public record Plan(int used, int made) {
        static final Plan NOTHING = new Plan(0, 0);
    }

    private ShapeConversion() {}

    @Nullable
    public static VariantShape shapeOf(Item item) {
        return Lookup.SHAPE_OF.get(item);
    }

    /** The same pattern in another shape, or null if it doesn't come in that shape. */
    @Nullable
    public static Item withShape(Item item, @Nullable VariantShape shape) {
        Item block = Lookup.PARENTS.getOrDefault(item, item);
        if (shape == null) return block;
        Map<VariantShape, Item> shapes = Lookup.SHAPES.get(block);
        return shapes == null ? null : shapes.get(shape);
    }

    /** Every pattern this item can become in the given shape, in Chipped's order. Empty if none. */
    public static List<Item> options(Level level, Item item, @Nullable VariantShape shape) {
        ItemStack block = new ItemStack(withShape(item, null));
        // A set, because Chipped lists a few groups twice.
        Set<Item> patterns = new LinkedHashSet<>();
        for (var recipe : level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.WORKBENCH.get())) {
            for (Ingredient group : recipe.value().ingredients()) {
                if (!group.test(block)) continue;
                for (ItemStack member : group.getItems()) patterns.add(member.getItem());
            }
        }
        List<Item> options = new ArrayList<>();
        for (Item pattern : patterns) {
            Item option = withShape(pattern, shape);
            if (option != null) options.add(option);
        }
        return options;
    }

    public static boolean isSupported(Level level, Item item) {
        return !options(level, item, null).isEmpty();
    }

    public static boolean canConvert(Level level, Item from, Item to) {
        return from != to && options(level, from, shapeOf(to)).contains(to);
    }

    /** The fewest items of the first shape that make a whole number of the second: 2 slabs -> 1 block. */
    public static int smallestInput(Item from, Item to) {
        return Math.max(1, quarters(to) / quarters(from));
    }

    private static int smallestOutput(Item from, Item to) {
        return Math.max(1, quarters(from) / quarters(to));
    }

    private static int quarters(Item item) {
        VariantShape shape = shapeOf(item);
        return shape == null ? VariantShape.FULL_BLOCK_QUARTERS : shape.quarters();
    }

    /**
     * Works out converting the stack in one slot: as much of it as possible, limited by the
     * free space. 64 blocks become 128 slabs, which need a second slot.
     */
    public static Plan plan(Inventory inventory, int slot, Item target) {
        ItemStack input = inventory.getItem(slot);
        if (input.isEmpty()) return Plan.NOTHING;
        int in = smallestInput(input.getItem(), target);
        int out = smallestOutput(input.getItem(), target);
        int times = input.getCount() / in;
        if (times == 0) return Plan.NOTHING;

        ItemStack output = input.transmuteCopy(target, 1);
        int max = inventory.getMaxStackSize(output);
        int space = 0;
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            if (i != slot) space += spaceFor(inventory.getItem(i), output, max);
        }
        // Using up the whole stack also frees its own slot.
        boolean usesWholeStack = times * in == input.getCount();
        if (times * out > space + (usesWholeStack ? max : 0)) {
            times = Math.min(times, space / out);
        }
        return new Plan(times * in, times * out);
    }

    private static int spaceFor(ItemStack existing, ItemStack output, int max) {
        if (existing.isEmpty()) return max;
        return ItemStack.isSameItemSameComponents(existing, output) ? Math.max(0, max - existing.getCount()) : 0;
    }

    /**
     * Converts the stack in one slot as planned. The result goes into the same slot if that is
     * now empty, then onto matching stacks, then into empty slots. Custom names are kept.
     */
    public static void convert(Inventory inventory, int slot, Item target) {
        Plan plan = plan(inventory, slot, target);
        if (plan.made() == 0) return;
        ItemStack output = inventory.getItem(slot).transmuteCopy(target, plan.made());
        inventory.removeItem(slot, plan.used());

        if (inventory.getItem(slot).isEmpty()) put(inventory, slot, output);
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            if (!inventory.getItem(i).isEmpty()) put(inventory, i, output);
        }
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            if (inventory.getItem(i).isEmpty()) put(inventory, i, output);
        }
        if (!output.isEmpty()) {
            throw new IllegalStateException("No room for " + output + ", although the plan said there was");
        }
    }

    /** Moves as much of the output as fits into one slot. */
    private static void put(Inventory inventory, int slot, ItemStack output) {
        if (output.isEmpty()) return;
        ItemStack existing = inventory.getItem(slot);
        int amount = Math.min(output.getCount(), spaceFor(existing, output, inventory.getMaxStackSize(output)));
        if (amount == 0) return;
        inventory.setItem(slot, output.copyWithCount(existing.getCount() + amount));
        output.shrink(amount);
    }
}
