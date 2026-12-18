package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.concurrent.CompletableFuture;

import org.jetbrains.annotations.Nullable;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SingleItemRecipeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Recipes for every variant, made from the parent block (vertical slabs also from the slab):
 *  - crafting table: 3 parents in a row -> 6 slabs; 6 parents in a stair shape -> 4 stairs;
 *  - stonecutter, stone-like parents only: 1 parent -> 2 slabs, 1 parent -> 1 stairs
 *    (vanilla ratios). "Stone-like" = the parent is in minecraft:mineable/pickaxe,
 *    so wood, wool and glass aren't cut in a stonecutter, like vanilla.
 *    (Decided Dec 17, 2026; revisit with Phase 4's shapes menu.)
 *  - vertical slabs, the same as Quark's: 3 slabs in a column -> 3 vertical slabs;
 *    1 vertical slab -> 1 slab; stonecutter: 1 parent -> 2 vertical slabs.
 * Only new recipes for our own items; no existing recipe is changed.
 *
 * Recipe IDs (vanilla naming):
 *   chipped_variants:<variant>                                  crafting
 *   chipped_variants:<variant>_from_<parent>_stonecutting       stonecutter
 *   chipped_variants:<vertical slab>_revert                     back to a slab (Quark's naming)
 */
public class VariantRecipeProvider extends RecipeProvider {
    private final ParentTags parentTags;

    public VariantRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                                 ExistingFileHelper files) {
        super(output, registries);
        this.parentTags = ParentTags.blocks(files);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        RecipeOutput out = withoutAdvancements(output);
        int crafting = 0;
        int stonecut = 0;
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            Block parent = ((VariantBlock) block).parent();
            boolean stoneLike = parentTags.contains(BlockTags.MINEABLE_WITH_PICKAXE.location(), v.entry().parent());
            switch (v.shape()) {
                case SLAB -> {
                    slab(out, RecipeCategory.BUILDING_BLOCKS, block, parent);
                    if (stoneLike) stonecutting(out, v, parent, 2);
                }
                case STAIRS -> {
                    stairBuilder(block, Ingredient.of(parent))
                            .unlockedBy(getHasName(parent), has(parent))
                            .save(out);
                    if (stoneLike) stonecutting(out, v, parent, 1);
                }
                case VERTICAL_SLAB -> {
                    ResourceLocation slabId = VariantShape.SLAB.idFor(v.entry().parent());
                    Block slab = BuiltInRegistries.BLOCK.getOptional(slabId).orElseThrow(() ->
                            new IllegalStateException(v.block().getId() + " needs " + slabId + " for its recipes"));
                    ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, block, 3)
                            .pattern("#").pattern("#").pattern("#").define('#', slab)
                            .unlockedBy(getHasName(slab), has(slab))
                            .save(out);
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, slab)
                            .requires(block)
                            .unlockedBy(getHasName(block), has(block))
                            .save(out, v.block().getId().withSuffix("_revert"));
                    crafting++;
                    if (stoneLike) stonecutting(out, v, parent, 2);
                }
            }
            crafting++;
            if (stoneLike) stonecut++;
        }
        ChippedVariants.LOGGER.info("Recipes: {} crafting, {} stonecutter",
                crafting, stonecut);
    }

    /**
     * A stonecutter recipe with an explicit chipped_variants: ID. Vanilla's
     * stonecutterResultFromBase helper saves under a plain string ID, which
     * defaults to the minecraft: namespace (it's written for vanilla's own recipes).
     */
    private static void stonecutting(RecipeOutput out, VariantRegistry.Registered v, Block parent, int count) {
        ResourceLocation id = v.block().getId().withSuffix("_from_" + v.entry().parent().getPath() + "_stonecutting");
        SingleItemRecipeBuilder.stonecutting(Ingredient.of(parent), RecipeCategory.BUILDING_BLOCKS, v.block().get(), count)
                .unlockedBy(getHasName(parent), has(parent))
                .save(out, id);
    }

    /**
     * Vanilla writes a "recipe unlock" advancement next to every recipe, which adds
     * it to the recipe book once you hold the ingredient. For us that would be
     * tens of thousands of advancements, and the game re-checks every locked one whenever a
     * player's inventory changes. That's a real cost on the server for a recipe
     * book the pack barely uses (EMI shows every recipe anyway), so we drop them.
     * The recipes themselves work the same.
     */
    private static RecipeOutput withoutAdvancements(RecipeOutput output) {
        return new RecipeOutput() {
            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, @Nullable AdvancementHolder advancement,
                               ICondition... conditions) {
                output.accept(id, recipe, null, conditions);
            }

            @Override
            public Advancement.Builder advancement() {
                return output.advancement();
            }
        };
    }
}
