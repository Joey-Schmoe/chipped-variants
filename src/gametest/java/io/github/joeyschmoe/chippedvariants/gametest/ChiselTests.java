package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import earth.terrarium.chipped.common.recipes.ChippedRecipe;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.chisel.ConnectedBlocks;
import io.github.joeyschmoe.chippedvariants.chisel.PatternGroups;
import io.github.joeyschmoe.chippedvariants.gametest.VariantRecipeTests.RecipesByItem;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Chipped Chisel: which patterns a block can get, and which blocks belong together. */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class ChiselTests {
    /** Change the blocks without telling their neighbors, so nothing falls or turns into something else. */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /**
     * Checks every block in the game. What's expected is worked out from Chipped's own recipes only: a
     * block's group, with every member in the block's shape. Our workbench recipes, which the chisel
     * reads for slabs and stairs, aren't used for it.
     */
    @GameTest(template = "empty")
    public static void chiselPatterns(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<Block, Map<VariantShape, Block>> variants = new HashMap<>(); // parent -> its variants
        for (Registered v : VariantRegistry.variants()) {
            variants.computeIfAbsent(((VariantBlock) v.block().get()).parent(), p -> new HashMap<>()).put(v.shape(), v.block().get());
        }
        RecipesByItem<CraftingInput, CraftingRecipe> recipes = new RecipesByItem<>(helper, RecipeType.CRAFTING);
        Map<Block, Set<Block>> expected = new HashMap<>();
        for (RecipeHolder<ChippedRecipe> holder : helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipeTypes.WORKBENCH.get())) {
            if (!holder.id().getNamespace().equals("chipped")) continue;
            for (Ingredient ingredient : holder.value().ingredients()) {
                Set<Block> full = new LinkedHashSet<>();
                for (ItemStack stack : ingredient.getItems()) full.add(Block.byItem(stack.getItem()));
                if (full.stream().noneMatch(variants::containsKey)) continue;
                expect(expected, full);
                for (VariantShape shape : VariantShape.values()) {
                    Set<Block> shaped = new LinkedHashSet<>();
                    for (Block block : full) {
                        Block variant = variants.containsKey(block) ? variants.get(block).get(shape)
                                : VariantRecipeTests.vanillaShape(helper, recipes, block, shape);
                        if (variant != null) shaped.add(variant);
                    }
                    expect(expected, shaped);
                }
            }
        }
        int supported = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            List<Block> patterns = PatternGroups.patternsFor(helper.getLevel(), block);
            Set<Block> wanted = expected.getOrDefault(block, Set.of());
            problems.check(new HashSet<>(patterns).equals(wanted), block + " has " + patterns.size() + " patterns, not " + wanted.size());
            problems.check(new HashSet<>(patterns).size() == patterns.size(), block + " lists a pattern twice");
            if (!patterns.isEmpty()) supported++;
        }
        // Every parent in four shapes, so an empty "expected" can't make this test pass.
        problems.check(supported > 4 * variants.size() && variants.size() > 5000, "Only " + supported + " supported blocks");
        for (Block block : List.of(Blocks.STONE, Blocks.STONE_SLAB, Blocks.STONE_STAIRS, Blocks.OAK_LOG, Blocks.SOUL_SAND, chipped("angry_stone"))) {
            problems.check(PatternGroups.patternsFor(helper.getLevel(), block).size() > 5, block + " should have patterns");
        }
        for (Block block : List.of(Blocks.AIR, Blocks.OAK_DOOR, Blocks.LANTERN, Blocks.GLASS_PANE, Blocks.WHITE_CARPET, Blocks.BARREL, Blocks.CHEST, Blocks.BEDROCK)) {
            problems.check(PatternGroups.patternsFor(helper.getLevel(), block).isEmpty(), block + " should have no patterns");
        }
        problems.check(PatternGroups.patternsFor(helper.getLevel(), Blocks.BRICKS).size() == 131, "Plain bricks should have both lists, 131 patterns");
        problems.finish(helper);
    }

    private static void expect(Map<Block, Set<Block>> expected, Set<Block> group) {
        for (Block block : group) expected.computeIfAbsent(block, b -> new HashSet<>()).addAll(group);
    }

    /** A client keeps its recipe manager when new recipes arrive (joining, /reload). Old answers must not stay. */
    @GameTest(template = "empty")
    public static void chiselFollowsNewRecipes(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        RecipeManager manager = level.getRecipeManager();
        List<RecipeHolder<?>> all = List.copyOf(manager.getRecipes());
        int before = PatternGroups.patternsFor(level, Blocks.STONE).size();
        try {
            ChippedRecipe two = new ChippedRecipe(List.of(Ingredient.of(Blocks.STONE, chipped("angry_stone"))));
            manager.replaceRecipes(List.of(new RecipeHolder<>(ResourceLocation.parse("test:two"), two)));
            problems.check(PatternGroups.patternsFor(level, Blocks.STONE).equals(List.of(Blocks.STONE, chipped("angry_stone"))),
                    "New recipes were ignored: " + PatternGroups.patternsFor(level, Blocks.STONE).size() + " patterns");
            // Same recipe ID, other contents: Minecraft calls those two recipes equal.
            // It also mixes shapes and has a block with contents, as a data pack's recipe might.
            ChippedRecipe mixed = new ChippedRecipe(List.of(Ingredient.of(chipped("angry_stone"), Blocks.STONE_SLAB, Blocks.DIAMOND_BLOCK,
                    Blocks.BARREL, Blocks.TORCH)));
            manager.replaceRecipes(List.of(new RecipeHolder<>(ResourceLocation.parse("test:two"), mixed)));
            problems.check(PatternGroups.patternsFor(level, chipped("angry_stone")).equals(List.of(chipped("angry_stone"), Blocks.DIAMOND_BLOCK)),
                    "Mixed shapes: " + PatternGroups.patternsFor(level, chipped("angry_stone")));
            problems.check(PatternGroups.patternsFor(level, Blocks.STONE_SLAB).isEmpty(), "A slab must not become a full block");
        } finally {
            manager.replaceRecipes(all);
        }
        problems.check(PatternGroups.patternsFor(level, Blocks.STONE).size() == before, "The old recipes didn't come back");
        problems.finish(helper);
    }

    @GameTest(template = "empty")
    public static void chiselConnectedBlocks(GameTestHelper helper) {
        Problems problems = new Problems();
        Block stone = chipped("angry_stone");
        BlockState full = stone.defaultBlockState();
        BlockState slab = variant(stone, VariantShape.SLAB).defaultBlockState();
        BlockState stairs = variant(stone, VariantShape.STAIRS).defaultBlockState();
        BlockPos o = BlockPos.ZERO;

        // First what's built around the aimed block, then which of those belong to it.
        connected(helper, problems, "alone", Map.of(o, full), Set.of(o));
        connected(helper, problems, "every side", Map.of(o, full, o.above(), full, o.below(), full, o.north(), full, o.south(), full,
                o.east(), full, o.west(), full), Set.of(o, o.above(), o.below(), o.north(), o.south(), o.east(), o.west()));
        connected(helper, problems, "only an edge or a corner touches", Map.of(o, full, o.east().above(), full, o.south().east().below(), full), Set.of(o));
        connected(helper, problems, "around a corner", Map.of(o, full, o.east(), full, o.east().above(), full), Set.of(o, o.east(), o.east().above()));
        connected(helper, problems, "behind another pattern", Map.of(o, full, o.east(), Blocks.STONE.defaultBlockState(), o.east(2), full), Set.of(o));
        connected(helper, problems, "another shape", Map.of(o, full, o.east(), slab, o.above(), stairs), Set.of(o));
        connected(helper, problems, "bottom, top and double slabs", Map.of(o, slab, o.east(), slab.setValue(SlabBlock.TYPE, SlabType.TOP),
                o.east(2), slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE)), Set.of(o, o.east(), o.east(2)));
        connected(helper, problems, "stairs turned differently", Map.of(o, stairs, o.east(), stairs.setValue(StairBlock.FACING, Direction.SOUTH),
                o.above(), stairs.setValue(StairBlock.HALF, Half.TOP)), Set.of(o, o.east(), o.above()));

        // Exactly the limit, and one more.
        for (int extra = 0; extra <= 1; extra++) {
            Map<BlockPos, BlockState> line = new HashMap<>();
            for (int i = 0; i < 256 + extra; i++) line.put(new BlockPos(i % 16, i / 16 % 16, i / 256), full);
            ConnectedBlocks found = find(helper, line);
            problems.check(found.positions().size() == 256 && found.limitReached() == (extra == 1),
                    (256 + extra) + " blocks: found " + found.positions().size() + ", limit reached: " + found.limitReached());
        }
        // A wall that's too big: the chosen blocks must be the nearest ones, sorted by distance.
        Map<BlockPos, BlockState> wall = new HashMap<>();
        for (int x = -12; x <= 12; x++) {
            for (int y = -12; y <= 12; y++) wall.put(new BlockPos(x, y, 0), full);
        }
        ConnectedBlocks found = find(helper, wall);
        List<Double> distances = found.positions().stream().map(o::distSqr).toList();
        problems.check(distances.equals(wall.keySet().stream().map(o::distSqr).sorted().limit(256).toList()), "Wall: not the nearest blocks: " + distances);
        problems.check(found.limitReached(), "Wall: the limit should be reached");
        problems.finish(helper);
    }

    /** Blocks may continue into a chunk that isn't loaded. Looking there would load it, and maybe generate it. */
    @GameTest(template = "empty")
    public static void chiselLoadsNoChunks(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        int chunkX = SectionPos.blockToSectionCoord(helper.absolutePos(BlockPos.ZERO).getX()) + 200, chunkZ = 200;
        level.getChunk(chunkX, chunkZ);
        BlockPos edge = new BlockPos(chunkX * 16 + 15, 100, chunkZ * 16 + 5); // the next block east is in another chunk
        BlockState stone = chipped("angry_stone").defaultBlockState();
        level.setBlock(edge, stone, QUIETLY);
        level.setBlock(edge.west(), stone, QUIETLY);
        problems.check(!level.isLoaded(edge.east()), "Test setup: the next chunk is already loaded");
        problems.check(ConnectedBlocks.find(level, edge).positions().equals(List.of(edge, edge.west())), "Should find the two blocks");
        problems.check(!level.isLoaded(edge.east()), "The search loaded a chunk");
        problems.finish(helper);
    }

    private static void connected(GameTestHelper helper, Problems problems, String name, Map<BlockPos, BlockState> blocks, Set<BlockPos> expected) {
        ConnectedBlocks found = find(helper, blocks);
        problems.check(found.positions().size() == expected.size() && expected.equals(Set.copyOf(found.positions())) && !found.limitReached()
                && found.positions().getFirst().equals(BlockPos.ZERO), name + ": found " + found + ", expected " + expected);
    }

    /** Builds the blocks high above the tests, searches from the block at 0,0,0, and clears them again. */
    private static ConnectedBlocks find(GameTestHelper helper, Map<BlockPos, BlockState> blocks) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).above(150);
        blocks.forEach((pos, state) -> level.setBlock(origin.offset(pos), state, QUIETLY));
        ConnectedBlocks found = ConnectedBlocks.find(level, origin);
        blocks.keySet().forEach(pos -> level.setBlock(origin.offset(pos), Blocks.AIR.defaultBlockState(), QUIETLY));
        List<BlockPos> relative = new ArrayList<>();
        found.positions().forEach(pos -> relative.add(pos.subtract(origin)));
        return new ConnectedBlocks(relative, found.limitReached());
    }

    private static Block chipped(String path) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("chipped", path)).orElseThrow();
    }

    private static Block variant(Block parent, VariantShape shape) {
        return BuiltInRegistries.BLOCK.getOptional(shape.idFor(BuiltInRegistries.BLOCK.getKey(parent))).orElseThrow();
    }
}
