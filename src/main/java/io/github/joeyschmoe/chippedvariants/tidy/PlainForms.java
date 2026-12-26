package io.github.joeyschmoe.chippedvariants.tidy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;

/**
 * Finds the plain form of an item: patterned stone -> stone, a patterned stone slab -> stone slab.
 *
 * It only reads the groups of Chipped's workbench, where every item can already be swapped 1:1 for any
 * other of its group. So a plain form never has another shape or another value than the item itself.
 */
public final class PlainForms {
    private static final String CHIPPED = "chipped";

    private PlainForms() {}

    /**
     * The plain form of each of these items. Items that are plain already, or have no plain form, are
     * left out of the result.
     *
     * Nothing is remembered between calls: recipes can change while the game runs (/reload), and an
     * outdated answer would convert items into the wrong thing. Skipping groups without any of the wanted
     * items keeps it fast.
     */
    public static Map<Item, Item> find(RecipeManager recipes, Set<Item> wanted) {
        Map<Item, Item> plainForms = new HashMap<>();
        Set<Item> unclear = new HashSet<>();
        for (RecipeHolder<ChippedRecipe> recipe : recipes.getAllRecipesFor(ModRecipeTypes.WORKBENCH.get())) {
            for (Ingredient group : recipe.value().ingredients()) {
                if (Arrays.stream(group.getItems()).noneMatch(stack -> wanted.contains(stack.getItem()))) continue;
                Set<Item> plain = new HashSet<>();
                List<Item> patterned = new ArrayList<>();
                for (ItemStack stack : group.getItems()) {
                    if (isPlain(stack.getItem())) plain.add(stack.getItem());
                    else if (wanted.contains(stack.getItem())) patterned.add(stack.getItem());
                }
                // None, or a choice between several: this group doesn't say what plain is.
                if (plain.size() != 1) continue;
                Item target = plain.iterator().next();
                for (Item item : patterned) {
                    Item other = plainForms.putIfAbsent(item, target);
                    if (other != null && other != target) unclear.add(item);
                }
            }
        }
        // Two groups that disagree. Chipped 4.0.2 has none, but a data pack could add one. Leave those items alone.
        plainForms.keySet().removeAll(unclear);
        return plainForms;
    }

    /** Vanilla's and Quark's items are plain, and so are our variants of vanilla blocks. */
    private static boolean isPlain(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (Block.byItem(item) instanceof VariantBlock variant) id = BuiltInRegistries.BLOCK.getKey(variant.parent());
        return !id.getNamespace().equals(CHIPPED) && !id.getNamespace().equals(ChippedVariants.MOD_ID);
    }
}
