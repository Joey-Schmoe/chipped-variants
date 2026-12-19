package io.github.joeyschmoe.chippedvariants.datagen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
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
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Recipes for every variant, made from the parent block (vertical slabs also from the slab):
 *  - crafting table: 3 parents in a row -> 6 slabs; 6 parents in a stair shape -> 4 stairs;
 *  - stonecutter, stone-like parents only: 1 parent -> 2 slabs, 1 parent -> 1 stairs
 *    (vanilla ratios). "Stone-like" = the parent is in minecraft:mineable/pickaxe,
 *    so wood, wool and glass aren't cut in a stonecutter, like vanilla.
 *    (Decided Dec 17, 2026.)
 *  - vertical slabs, the same as Quark's: 3 slabs in a column -> 3 vertical slabs;
 *    1 vertical slab -> 1 slab; stonecutter: 1 parent -> 2 vertical slabs.
 *  - crafting table: 1 stairs -> 1 parent, so stairs aren't a dead end. It can't create material,
 *    because stairs always cost at least one block. Slabs need no such recipe: Quark's
 *    "Slabs To Blocks" turns 2 of any slab into its block, by reading our slab recipes.
 *  - Chipped's workbench: changing the pattern, always 1:1 and within one shape. One recipe file
 *    per shape, with one group of interchangeable items per Chipped group.
 * Only new recipes; no existing recipe is changed.
 *
 * Recipe IDs (vanilla naming):
 *   chipped_variants:<variant>                                  crafting
 *   chipped_variants:<variant>_from_<parent>_stonecutting       stonecutter
 *   chipped_variants:<vertical slab>_revert                     back to a slab (Quark's naming)
 *   chipped_variants:<stairs>_revert                            back to the parent
 *   chipped_variants:workbench/<shape>                          patterns in Chipped's workbench
 */
public class VariantRecipeProvider extends RecipeProvider {
    private final ParentTags parentTags;
    private final ParentTags parentItemTags;

    public VariantRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                                 ExistingFileHelper files) {
        super(output, registries);
        this.parentTags = ParentTags.blocks(files);
        this.parentItemTags = ParentTags.items(files);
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
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, parent)
                            .requires(block)
                            .unlockedBy(getHasName(block), has(block))
                            .save(out, v.block().getId().withSuffix("_revert"));
                    crafting++;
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
        Set<ResourceLocation> blockGroups = chippedGroups();
        for (VariantShape shape : VariantShape.values()) workbench(output, blockGroups, shape);
    }

    /**
     * Chipped's workbench turns any item of a group into any other of that group. Each group here
     * is one of Chipped's own block groups in one shape, in the same order. A vanilla block in a
     * group (plain stone in the stone group) becomes its plain slab or stairs, if there is one.
     */
    private void workbench(RecipeOutput output, Set<ResourceLocation> blockGroups, VariantShape shape) {
        Map<ResourceLocation, Block> variants = new HashMap<>();
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            if (v.shape() == shape) variants.put(v.entry().parent(), v.block().get());
        }
        List<Ingredient> groups = new ArrayList<>();
        Set<Block> used = new HashSet<>();
        for (ResourceLocation tag : blockGroups) {
            List<Block> group = new ArrayList<>();
            for (ResourceLocation member : parentItemTags.members(tag)) {
                Block block = variants.containsKey(member) ? variants.get(member) : plainShape(member, shape);
                if (block != null) group.add(block);
            }
            // Groups without our shapes (doors, lanterns) end up with at most a vanilla item.
            if (group.size() < 2) continue;
            groups.add(Ingredient.of(group.toArray(ItemLike[]::new)));
            used.addAll(group);
        }
        if (!used.containsAll(variants.values())) {
            throw new IllegalStateException("Some variants (" + shape.jsonName() + ") are in no workbench group");
        }
        output.accept(ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, "workbench/" + shape.jsonName()),
                new ChippedRecipe(groups), null);
        ChippedVariants.LOGGER.info("Workbench patterns, {}: {} groups, {} variants, {} plain items",
                shape.jsonName(), groups.size(), variants.size(), used.size() - variants.size());
    }

    /** The item tags Chipped's workbench recipes use as groups, read from Chipped's jar. */
    private static Set<ResourceLocation> chippedGroups() {
        Set<ResourceLocation> tags = new LinkedHashSet<>(); // a set, because Chipped lists a few twice
        Path folder = ModList.get().getModFileById("chipped").getFile().findResource("data", "chipped", "recipe");
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!recipe.get("type").getAsString().equals("chipped:workbench")) continue;
                for (JsonElement group : recipe.getAsJsonArray("ingredients")) {
                    tags.add(ResourceLocation.parse(group.getAsJsonObject().get("tag").getAsString()));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read Chipped's workbench recipes", e);
        }
        return tags;
    }

    /**
     * The plain slab, stairs or vertical slab of a vanilla block. Vanilla makes most slabs and stairs,
     * Quark adds a few (calcite, dripstone) and all vertical slabs. Null if there is none.
     */
    @Nullable
    private static Block plainShape(ResourceLocation base, VariantShape shape) {
        Block block = BuiltInRegistries.BLOCK.getOptional(base).orElse(null);
        if (block == null) return null;
        // Vanilla's own table of which slab and stairs belong to which block.
        BlockFamily family = BlockFamilies.getAllFamilies()
                .filter(f -> f.getBaseBlock() == block).findFirst().orElse(null);
        if (shape == VariantShape.STAIRS) {
            Block stairs = family == null ? null : family.get(BlockFamily.Variant.STAIRS);
            return stairs != null ? stairs : quarkBlock(base.getPath() + "_stairs");
        }
        // Smooth stone has a slab, but it isn't in that table.
        Block slab = block == Blocks.SMOOTH_STONE ? Blocks.SMOOTH_STONE_SLAB
                : family == null ? null : family.get(BlockFamily.Variant.SLAB);
        if (slab == null) slab = quarkBlock(base.getPath() + "_slab");
        if (shape == VariantShape.SLAB || slab == null) return slab;
        // Quark names them after the slab: stone_slab -> quark:stone_vertical_slab.
        String name = BuiltInRegistries.BLOCK.getKey(slab).getPath().replaceFirst("_slab$", "_vertical_slab");
        return quarkBlock(name);
    }

    @Nullable
    private static Block quarkBlock(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("quark", name)).orElse(null);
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
