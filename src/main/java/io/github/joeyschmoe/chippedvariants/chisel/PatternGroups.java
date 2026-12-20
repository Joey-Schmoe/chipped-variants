package io.github.joeyschmoe.chippedvariants.chisel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;

/**
 * Which patterns the chisel can change a block into. The answer comes from the loaded workbench
 * recipes, Chipped's and ours, which the server and every client have. So the chisel offers what
 * the workbench offers, for full blocks, slabs, stairs and vertical slabs.
 *
 * Only groups with variants count. Doors, lanterns, carpets and the like have none.
 */
public final class PatternGroups {
    /**
     * One lookup per set of recipes. In singleplayer the client and the server each have a set of their
     * own, in the same program. "Weak" means an entry disappears together with its recipe manager.
     */
    private static final Map<RecipeManager, PatternGroups> CACHE = new WeakHashMap<>();

    private final List<ChippedRecipe> recipes;
    private final Map<Block, List<Block>> patterns = new HashMap<>();

    private PatternGroups(List<ChippedRecipe> recipes) {
        this.recipes = recipes;
        Set<Block> parents = new HashSet<>();
        VariantRegistry.variants().forEach(v -> parents.add(((VariantBlock) v.block().get()).parent()));
        for (ChippedRecipe recipe : recipes) {
            for (Ingredient ingredient : recipe.ingredients()) addGroup(ingredient, parents);
        }
    }

    /**
     * All patterns for this block, itself included, in the workbench's order. Empty if the chisel doesn't
     * support the block. They always have the same shape as the block, so a swap can't create material.
     */
    public static List<Block> patternsFor(Level level, Block block) {
        return of(level.getRecipeManager()).patterns.getOrDefault(block, List.of());
    }

    private static PatternGroups of(RecipeManager manager) {
        List<ChippedRecipe> recipes = manager.getAllRecipesFor(ModRecipeTypes.WORKBENCH.get()).stream()
                .map(holder -> holder.value()).toList();
        synchronized (CACHE) {
            PatternGroups groups = CACHE.get(manager);
            // A client keeps its recipe manager when the server sends new recipes, so check what's in it.
            if (groups == null || !sameObjects(groups.recipes, recipes)) {
                groups = new PatternGroups(recipes);
                CACHE.put(manager, groups);
            }
            return groups;
        }
    }

    /** Like equals(), but without comparing thousands of items: new recipes are always new objects. */
    private static boolean sameObjects(List<?> a, List<?> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) return false;
        }
        return true;
    }

    private void addGroup(Ingredient ingredient, Set<Block> parents) {
        Set<Block> blocks = new LinkedHashSet<>();
        for (ItemStack stack : ingredient.getItems()) {
            if (stack.getItem() instanceof BlockItem item) blocks.add(item.getBlock());
        }
        Block known = blocks.stream().filter(b -> b instanceof VariantBlock || parents.contains(b)).findFirst().orElse(null);
        if (known == null) return;
        VariantShape shape = shapeOf(known);
        // Our recipes and Chipped's never mix shapes, but a data pack's could.
        blocks.removeIf(b -> shapeOf(b) != shape || shape == null && !isPlainCube(b));

        List<Block> group = List.copyOf(blocks);
        for (Block block : group) {
            // Plain bricks are in two groups, "bricks" and "borderless bricks", and get both as one list.
            // Chipped also lists some groups twice, which changes nothing here.
            patterns.merge(block, group, PatternGroups::union);
        }
    }

    private static List<Block> union(List<Block> first, List<Block> second) {
        if (first.equals(second)) return first;
        Set<Block> both = new LinkedHashSet<>(first);
        both.addAll(second);
        return Collections.unmodifiableList(new ArrayList<>(both));
    }

    /** Null for anything that isn't a slab, stairs or a vertical slab. */
    @Nullable
    private static VariantShape shapeOf(Block block) {
        if (block instanceof SlabBlock) return VariantShape.SLAB;
        if (block instanceof StairBlock) return VariantShape.STAIRS;
        return block instanceof VerticalSlabBlock ? VariantShape.VERTICAL_SLAB : null;
    }

    private static boolean isPlainCube(Block block) {
        BlockState state = block.defaultBlockState();
        // The outline, not the collision box, which is a bit low for soul sand and mud.
        return !state.hasBlockEntity() && Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }
}
