package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.gametest.VariantRecipeTests.RecipesByItem;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.tidy.PlainForms;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The keys that turn patterned items back into their plain form. */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class TidyTests {
    /**
     * A wrong plain form would turn one material or shape into another, for free. So every item is checked:
     *  - our variants and their full blocks against the base block in variants.json, and for the shapes
     *    against what that base block is crafted into. Neither comes from the workbench's groups;
     *  - everything else (doors, carpets, lanterns...) against Chipped's groups, read directly.
     */
    @GameTest(template = "empty")
    public static void plainForms(GameTestHelper helper) {
        Problems problems = new Problems();
        RecipeManager recipeManager = helper.getLevel().getRecipeManager();
        // It runs on the server at every key press, so its speed matters. The worst case: 36 different stacks.
        Set<Item> inventory = new HashSet<>();
        for (int i = 0; i < 36; i++) inventory.add(patterned(i * 400));
        List<Long> micros = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            long start = System.nanoTime();
            Map<Item, Item> found = PlainForms.find(recipeManager, inventory);
            micros.add((System.nanoTime() - start) / 1000);
            problems.check(found.keySet().equals(inventory), "Asked for 36 items, but got " + found.keySet());
        }
        Map<Item, Item> plainForms = PlainForms.find(recipeManager, new HashSet<>(BuiltInRegistries.ITEM.stream().toList()));


        Map<Item, Item> expected = new HashMap<>();
        Set<Item> plain = new HashSet<>();
        RecipesByItem<CraftingInput, CraftingRecipe> recipes = new RecipesByItem<>(helper, RecipeType.CRAFTING);
        Map<ResourceLocation, Block> ours = new HashMap<>();
        for (Registered v : VariantRegistry.variants()) ours.put(v.block().getId(), v.block().get());
        for (Registered v : VariantRegistry.variants()) {
            ResourceLocation family = v.entry().family();
            Block base = BuiltInRegistries.BLOCK.get(family);
            Block shaped = ours.get(v.shape().idFor(family));
            if (shaped == null) shaped = VariantRecipeTests.vanillaShape(helper, recipes, base, v.shape());
            problems.check(shaped != null, "Test setup: " + family + " has no plain " + v.shape());
            if (shaped == null) continue;
            plain.add(base.asItem());
            plain.add(shaped.asItem());
            if (v.entry().parent().equals(family)) continue; // this one is plain itself
            expected.put(v.item().get(), shaped.asItem());
            expected.put(BuiltInRegistries.ITEM.get(v.entry().parent()), base.asItem());
        }
        int fromFamilies = expected.size();

        Map<Item, Set<Item>> others = new HashMap<>(); // Chipped's items without variants -> the plain items next to them
        for (RecipeHolder<ChippedRecipe> holder : recipeManager.getAllRecipesFor(ModRecipeTypes.WORKBENCH.get())) {
            if (holder.id().getNamespace().equals(ChippedVariants.MOD_ID)) continue;
            for (Ingredient group : holder.value().ingredients()) {
                List<Item> patterned = new ArrayList<>();
                Set<Item> vanilla = new HashSet<>();
                for (ItemStack stack : group.getItems()) {
                    (BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("chipped") ? patterned : vanilla).add(stack.getItem());
                }
                plain.addAll(vanilla);
                for (Item item : patterned) {
                    if (!expected.containsKey(item)) others.computeIfAbsent(item, i -> new HashSet<>()).addAll(vanilla);
                }
            }
        }
        others.forEach((item, vanilla) -> {
            problems.check(vanilla.size() == 1, item + " is grouped with the plain items " + vanilla);
            if (vanilla.size() == 1) expected.put(item, vanilla.iterator().next());
        });

        expected.forEach((item, target) ->
                problems.check(plainForms.get(item) == target, item + " becomes " + plainForms.get(item) + ", not " + target));
        plainForms.keySet().forEach(item -> problems.check(expected.containsKey(item), item + " shouldn't be converted"));
        plain.forEach(item -> problems.check(!plainForms.containsKey(item), item + " is plain, but becomes " + plainForms.get(item)));
        ChippedVariants.LOGGER.info("Plain forms: {} of blocks and variants, {} of other items, {} plain items, microseconds for 36 stacks: {}",
                fromFamilies, others.size(), plain.size(), micros);
        problems.finish(helper);
    }

    /** Groups that don't say clearly what plain is. Chipped has no such items, so these recipes are made up. */
    @GameTest(template = "empty")
    public static void plainFormsUnclear(GameTestHelper helper) {
        Problems problems = new Problems();
        Item clear = patterned(0), disagreeing = patterned(1), noPlain = patterned(2), twoPlain = patterned(3);
        RecipeManager recipes = new RecipeManager(helper.getLevel().registryAccess());
        recipes.replaceRecipes(List.of(new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("test", "workbench"), new ChippedRecipe(List.of(
                Ingredient.of(Items.STONE, clear, disagreeing),
                Ingredient.of(Items.DIRT, disagreeing),
                Ingredient.of(clear, noPlain),
                Ingredient.of(Items.STONE, Items.DIRT, twoPlain))))));
        Map<Item, Item> plainForms = PlainForms.find(recipes, Set.of(clear, disagreeing, noPlain, twoPlain));
        problems.check(plainForms.equals(Map.of(clear, Items.STONE)),
                "Only " + clear + " has one clear plain form, but these are converted: " + plainForms);
        problems.finish(helper);
    }

    private static Item patterned(int number) {
        return VariantRegistry.variants().stream().filter(v -> v.entry().parent().getNamespace().equals("chipped"))
                .skip(number).findFirst().orElseThrow().item().get();
    }
}
