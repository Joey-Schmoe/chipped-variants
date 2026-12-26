package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;

/** What the crafting table, the stonecutter and Chipped's workbench make, with every loaded mod's recipes. */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class VariantRecipeTests {
    /** Each pattern must match exactly one recipe. A second match means another recipe could win. */
    @GameTest(template = "empty")
    public static void crafting(GameTestHelper helper) {
        Problems problems = new Problems();
        RecipesByItem<CraftingInput, CraftingRecipe> recipes = new RecipesByItem<>(helper, RecipeType.CRAFTING);
        for (Registered v : VariantRegistry.variants()) {
            Block variant = v.block().get();
            Block parent = ((VariantBlock) variant).parent();
            switch (v.shape()) {
                case SLAB -> {
                    if (parent == Blocks.SNOW_BLOCK) {
                        // Three in a row must still make vanilla's snow layers.
                        checkCrafting(helper, problems, recipes, parent, Blocks.SNOW, 6, "###");
                        checkCrafting(helper, problems, recipes, parent, variant, 2, "#");
                    } else {
                        checkCrafting(helper, problems, recipes, parent, variant, 6, "###");
                    }
                    // This one is Quark's, except for snow. It reads our slab recipes.
                    checkCrafting(helper, problems, recipes, variant, parent, 1, "#", "#");
                }
                case STAIRS -> {
                    checkCrafting(helper, problems, recipes, parent, variant, 4, "#  ", "## ", "###");
                    checkCrafting(helper, problems, recipes, variant, parent, 1, "#");
                }
                case VERTICAL_SLAB -> {
                    Block slab = BuiltInRegistries.BLOCK.get(VariantShape.SLAB.idFor(v.entry().parent()));
                    checkCrafting(helper, problems, recipes, slab, variant, 3, "#", "#", "#");
                    checkCrafting(helper, problems, recipes, variant, slab, 1, "#");
                }
            }
        }
        problems.finish(helper);
    }

    private static void checkCrafting(GameTestHelper helper, Problems problems, RecipesByItem<CraftingInput, CraftingRecipe> recipes,
                                      ItemLike ingredient, ItemLike result, int count, String... pattern) {
        CraftingInput input = input(ingredient, pattern);
        List<RecipeHolder<CraftingRecipe>> matches = recipes.matching(input, ingredient.asItem());
        ItemStack made = matches.size() == 1
                ? matches.getFirst().value().assemble(input, helper.getLevel().registryAccess()) : ItemStack.EMPTY;
        problems.check(made.is(result.asItem()) && made.getCount() == count,
                String.join("/", pattern) + " of " + ingredient.asItem() + " makes " + made
                        + " (recipes: " + matches.stream().map(RecipeHolder::id).toList() + ")");
    }

    private static CraftingInput input(ItemLike ingredient, String... pattern) {
        List<ItemStack> grid = new ArrayList<>();
        for (String row : pattern) {
            for (char cell : row.toCharArray()) grid.add(cell == '#' ? new ItemStack(ingredient) : ItemStack.EMPTY);
        }
        return CraftingInput.of(pattern[0].length(), pattern.length, grid);
    }

    /** Parents that need a pickaxe can be cut into every shape, and other parents into none. */
    @GameTest(template = "empty")
    public static void stonecutter(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<Item, Map<Item, List<Integer>>> cuts = new HashMap<>(); // input -> output -> counts, one per recipe
        for (RecipeHolder<StonecutterRecipe> holder : helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING)) {
            ItemStack result = holder.value().getResultItem(helper.getLevel().registryAccess());
            for (ItemStack input : holder.value().getIngredients().getFirst().getItems()) {
                cuts.computeIfAbsent(input.getItem(), i -> new HashMap<>())
                        .computeIfAbsent(result.getItem(), i -> new ArrayList<>()).add(result.getCount());
            }
        }
        for (Registered v : VariantRegistry.variants()) {
            Block parent = ((VariantBlock) v.block().get()).parent();
            List<Integer> expected = !parent.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE) ? List.of()
                    : List.of(v.shape() == VariantShape.STAIRS ? 1 : 2);
            List<Integer> actual = cuts.getOrDefault(parent.asItem(), Map.of()).getOrDefault(v.item().get(), List.of());
            problems.check(actual.equals(expected), v.block().getId() + " is cut " + actual + ", not " + expected);
        }
        problems.finish(helper);
    }

    /**
     * Our workbench groups must be Chipped's groups, with each block replaced by its slab, stairs or
     * vertical slab. The workbench swaps items 1:1, so a full block that slips into a slab group
     * would let players turn slabs into blocks for free. That's why every item is checked.
     */
    @GameTest(template = "empty")
    public static void workbenchGroups(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<Block, Map<VariantShape, Block>> variants = new HashMap<>(); // parent -> its variants
        for (Registered v : VariantRegistry.variants()) {
            variants.computeIfAbsent(((VariantBlock) v.block().get()).parent(), p -> new HashMap<>()).put(v.shape(), v.block().get());
        }
        Set<Set<Block>> chippedGroups = new HashSet<>(); // a set, because Chipped lists a few groups twice
        Map<VariantShape, List<Set<Block>>> ourGroups = new HashMap<>();
        for (RecipeHolder<ChippedRecipe> holder : helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipeTypes.WORKBENCH.get())) {
            for (Ingredient group : holder.value().ingredients()) {
                Set<Block> blocks = new HashSet<>();
                for (ItemStack stack : group.getItems()) blocks.add(Block.byItem(stack.getItem()));
                if (holder.id().getNamespace().equals(ChippedVariants.MOD_ID)) {
                    VariantShape shape = VariantShape.fromJsonName(holder.id().getPath().replace("workbench/", ""));
                    ourGroups.computeIfAbsent(shape, s -> new ArrayList<>()).add(blocks);
                } else if (blocks.stream().anyMatch(variants::containsKey)) {
                    chippedGroups.add(blocks);
                }
            }
        }
        RecipesByItem<CraftingInput, CraftingRecipe> recipes = new RecipesByItem<>(helper, RecipeType.CRAFTING);
        for (VariantShape shape : VariantShape.values()) {
            List<Set<Block>> groups = ourGroups.getOrDefault(shape, List.of());
            problems.check(groups.size() == chippedGroups.size(),
                    shape + " has " + groups.size() + " groups, Chipped has " + chippedGroups.size());
            // Exactly one plain item: vanilla's or Quark's, or our variant of a vanilla block.
            for (Set<Block> group : groups) {
                List<Block> plain = group.stream().filter(b -> !(b instanceof VariantBlock v
                        && BuiltInRegistries.BLOCK.getKey(v.parent()).getNamespace().equals("chipped"))).toList();
                problems.check(plain.size() == 1, shape + " group with " + group.iterator().next() + " has plain items " + plain);
            }
            Set<Block> covered = new HashSet<>();
            for (Set<Block> chippedGroup : chippedGroups) {
                Set<Block> expected = new HashSet<>();
                for (Block block : chippedGroup) {
                    // Smooth stone has our stairs, but vanilla's slab.
                    Block ours = variants.getOrDefault(block, Map.of()).get(shape);
                    Block shaped = ours != null ? ours : vanillaShape(helper, recipes, block, shape);
                    if (shaped != null) expected.add(shaped);
                }
                covered.addAll(expected);
                problems.check(groups.contains(expected), shape + " group: " + difference(expected, groups));
            }
            for (Map<VariantShape, Block> shapes : variants.values()) {
                Block ours = shapes.get(shape);
                problems.check(ours == null || covered.contains(ours), ours + " is in no group");
            }
        }
        problems.finish(helper);
    }

    /** Compares the expected group with the one of ours that has the most in common with it. */
    private static String difference(Set<Block> expected, List<Set<Block>> groups) {
        Set<Block> extra = new HashSet<>(groups.stream()
                .max(Comparator.comparingLong(group -> group.stream().filter(expected::contains).count())).orElse(Set.of()));
        Set<Block> missing = new HashSet<>(expected);
        missing.removeAll(extra);
        extra.removeAll(expected);
        return "missing " + missing + ", shouldn't have " + extra;
    }

    /** The slab, stairs or vertical slab that a vanilla block is crafted into, or null. */
    @Nullable
    private static Block vanillaShape(GameTestHelper helper, RecipesByItem<CraftingInput, CraftingRecipe> recipes, Block block, VariantShape shape) {
        return switch (shape) {
            case SLAB -> crafted(helper, recipes, block, SlabBlock.class, "###");
            case STAIRS -> crafted(helper, recipes, block, StairBlock.class, "#  ", "## ", "###");
            case VERTICAL_SLAB -> {
                Block slab = crafted(helper, recipes, block, SlabBlock.class, "###");
                yield slab == null ? null : crafted(helper, recipes, slab, VerticalSlabBlock.class, "#", "#", "#");
            }
        };
    }

    @Nullable
    private static Block crafted(GameTestHelper helper, RecipesByItem<CraftingInput, CraftingRecipe> recipes, Block ingredient,
                                 Class<? extends Block> wanted, String... pattern) {
        CraftingInput input = input(ingredient, pattern);
        return recipes.matching(input, ingredient.asItem()).stream()
                .map(holder -> Block.byItem(holder.value().assemble(input, helper.getLevel().registryAccess()).getItem()))
                .filter(wanted::isInstance).findFirst().orElse(null);
    }

    /**
     * All recipes of one type, sorted by the items they use. The game tries every recipe in turn;
     * for tens of thousands of patterns and recipes that would take far too long.
     */
    private static final class RecipesByItem<I extends RecipeInput, R extends Recipe<I>> {
        private final GameTestHelper helper;
        private final Map<Item, Set<RecipeHolder<R>>> byItem = new HashMap<>();
        /** Recipes written in code, like Quark's slab recipe, don't always list their items. Always try these. */
        private final List<RecipeHolder<R>> unlisted = new ArrayList<>();

        RecipesByItem(GameTestHelper helper, RecipeType<R> type) {
            this.helper = helper;
            for (RecipeHolder<R> holder : helper.getLevel().getRecipeManager().getAllRecipesFor(type)) {
                List<Ingredient> ingredients = holder.value().getIngredients().stream().filter(i -> !i.isEmpty()).toList();
                if (holder.value().isSpecial() || ingredients.isEmpty()) {
                    unlisted.add(holder);
                    continue;
                }
                for (Ingredient ingredient : ingredients) {
                    Arrays.stream(ingredient.getItems()).forEach(stack ->
                            byItem.computeIfAbsent(stack.getItem(), i -> new HashSet<>()).add(holder));
                }
            }
        }

        List<RecipeHolder<R>> matching(I input, Item item) {
            List<RecipeHolder<R>> candidates = new ArrayList<>(unlisted);
            candidates.addAll(byItem.getOrDefault(item, Set.of()));
            candidates.removeIf(holder -> !holder.value().matches(input, helper.getLevel()));
            return candidates;
        }
    }
}
