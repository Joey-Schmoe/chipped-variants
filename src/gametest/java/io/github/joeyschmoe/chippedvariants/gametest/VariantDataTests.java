package io.github.joeyschmoe.chippedvariants.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock.VerticalSlabType;

/** IDs, properties, drops, tags and furnace fuel of every variant, as the running game sees them. */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class VariantDataTests {
    /**
     * Tags of parents that variants leave out on purpose. Every other tag must be shared, so a tag
     * that Chipped or NeoForge adds later fails the test until someone decides about it.
     */
    private static final Set<String> NOT_SHARED = Set.of(
            // What the parent is made of. Vanilla uses these for whole blocks.
            "minecraft:planks", "minecraft:wool", "minecraft:dirt", "minecraft:sand", "minecraft:ice", "minecraft:snow",
            "minecraft:wart_blocks",
            // Only a whole block of wool stops vibrations from passing through.
            "minecraft:occludes_vibration_signals",
            // Soul fire would float above a bottom slab, and slabs would make soul torches and withers at half price.
            "minecraft:soul_fire_base_blocks", "minecraft:wither_summon_base_blocks",
            // Create: wool works as a windmill sail. A slab would be a whole sail for half the wool.
            "create:windmill_sails",
            // Plants that grow on dirt.
            "minecraft:azalea_grows_on", "minecraft:bamboo_plantable_on", "minecraft:big_dripleaf_placeable",
            "minecraft:dead_bush_may_place_on",
            // Blocks that world generation, moss or sculk may replace.
            "minecraft:azalea_root_replaceable", "minecraft:lush_ground_replaceable", "minecraft:moss_replaceable",
            "minecraft:nether_carver_replaceables", "minecraft:overworld_carver_replaceables",
            "minecraft:sculk_replaceable", "minecraft:sculk_replaceable_world_gen", "quark:fallen_log_can_spawn_on",
            // Endermen pick up blocks, bookshelves help enchanting tables, and nether trees finish a tutorial step.
            "minecraft:enderman_holdable", "minecraft:enchantment_power_provider", "minecraft:completes_find_tree_tutorial",

            // The rest only concerns plain vanilla parents (decided Dec 25, 2026).
            // What they're made of. Recipes would count a slab as a whole block: 4 planks from half a log.
            "minecraft:logs", "minecraft:logs_that_burn", "minecraft:oak_logs", "minecraft:spruce_logs", "minecraft:birch_logs",
            "minecraft:jungle_logs", "minecraft:acacia_logs", "minecraft:dark_oak_logs", "minecraft:mangrove_logs",
            "minecraft:cherry_logs", "minecraft:crimson_stems", "minecraft:warped_stems", "c:stripped_logs",
            "minecraft:terracotta", "minecraft:smelts_to_glass", "quark:stone_tool_materials", "create:stone_types/deepslate",
            "c:storage_blocks", "c:glass_blocks", "c:dyed", "c:concretes", "c:glazed_terracottas", "c:obsidians", "c:sands",
            "c:gravels", "c:netherracks", "c:end_stones", "c:stones", "c:ores", "c:ore_rates", "c:ore_bearing_ground",
            "c:pumpkins", "c:crops", "c:bookshelves",
            // Hay: a full meal for half the hay.
            "c:animal_foods", "minecraft:horse_food", "minecraft:llama_food", "minecraft:llama_tempt_items",
            // A whole block's effect for half the material: beacons, heating Create's boilers, hatching sniffer eggs.
            "minecraft:beacon_base_blocks", "create:passive_boiler_heaters", "minecraft:sniffer_egg_hatch_boost",
            // Where mobs spawn in nature.
            "minecraft:armadillo_spawnable_on", "minecraft:axolotls_spawnable_on", "minecraft:foxes_spawnable_on",
            "minecraft:frogs_spawnable_on", "minecraft:goats_spawnable_on", "minecraft:parrots_spawnable_on",
            "minecraft:polar_bears_spawnable_on_alternate", "minecraft:rabbits_spawnable_on", "minecraft:wolves_spawnable_on",
            "quark:crab_spawnable", "quark:foxhound_spawnable", "quark:wraith_spawnable",
            // Plants and snow that would float above a bottom slab, or belong to natural trees and caves.
            "minecraft:small_dripleaf_placeable", "minecraft:snow_layer_can_survive_on",
            "minecraft:mangrove_logs_can_grow_through", "minecraft:mangrove_roots_can_grow_through",
            "quark:glow_shroom_grow_block", "quark:glow_shroom_may_place_on", "create:tree_attachments",
            // Natural terrain.
            "minecraft:ancient_city_replaceable", "minecraft:badlands_terracotta", "minecraft:base_stone_nether",
            "minecraft:base_stone_overworld", "minecraft:deepslate_ore_replaceables", "minecraft:dripstone_replaceable_blocks",
            "minecraft:geode_invalid_blocks", "minecraft:lava_pool_stone_cannot_replace", "minecraft:overworld_natural_logs",
            "minecraft:trail_ruins_replaceable", "quark:underground_biome_replaceable", "minecraft:sniffer_diggable_block",
            "minecraft:convertable_to_mud");

    /** Also covers the finer tags below one that's left out: c:dyed/black belongs to c:dyed. */
    private static boolean isLeftOut(String tag) {
        return NOT_SHARED.contains(tag) || (tag.startsWith("c:") && NOT_SHARED.contains(tag.replaceFirst("/.*", "")));
    }

    /** Tags that say what shape a block is. Parents aren't in these. */
    private static final Set<String> SHAPE_TAGS = Set.of(
            "minecraft:slabs", "minecraft:wooden_slabs", "minecraft:stairs", "minecraft:wooden_stairs",
            "quark:vertical_slab", "quark:vertical_slabs", "quark:wooden_vertical_slabs");

    private static final TagKey<Block> VERTICAL_SLABS = quark("vertical_slab");
    private static final TagKey<Block> WOODEN_VERTICAL_SLABS = quark("wooden_vertical_slabs");

    /** Our own tag, for the weight of wool variants on Sable's ships. */
    private static final TagKey<Block> OUR_WOOL = BlockTags.create(ResourceLocation.parse("chipped_variants:wool"));

    private static TagKey<Block> quark(String name) {
        return BlockTags.create(ResourceLocation.fromNamespaceAndPath("quark", name));
    }

    /**
     * One item of itself, or two from a double slab. If the plain vanilla block never drops anything
     * without Silk Touch (glass, ice), its variants don't either, not even Quark's glass shards.
     * Chipped's glass and ice always drop.
     */
    @GameTest(template = "empty")
    public static void drops(GameTestHelper helper) {
        Problems problems = new Problems();
        ItemStack silkTouch = silkTouch(helper);
        Map<Block, Boolean> dropsNothing = new HashMap<>();
        for (Registered v : VariantRegistry.variants()) {
            boolean onlySilkTouch = !v.entry().parent().getNamespace().equals("chipped") && dropsNothing.computeIfAbsent(parentOf(v),
                    // Mushroom blocks drop nothing most of the time, so once isn't enough. Quark's glass shards
                    // don't count: in vanilla, glass drops nothing.
                    parent -> IntStream.range(0, 200).allMatch(i -> dropsOf(helper, parent.defaultBlockState(), ItemStack.EMPTY).stream()
                            .allMatch(drop -> BuiltInRegistries.ITEM.getKey(drop.getItem()).getNamespace().equals("quark"))));
            BlockState state = v.block().get().defaultBlockState();
            BlockState twice = switch (v.shape()) {
                case SLAB -> state.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
                case VERTICAL_SLAB -> state.setValue(VerticalSlabBlock.TYPE, VerticalSlabType.DOUBLE);
                case STAIRS -> null;
            };
            checkDrop(helper, problems, v, state, ItemStack.EMPTY, onlySilkTouch ? 0 : 1);
            checkDrop(helper, problems, v, state, silkTouch, 1);
            if (twice == null) continue;
            checkDrop(helper, problems, v, twice, ItemStack.EMPTY, onlySilkTouch ? 0 : 2);
            checkDrop(helper, problems, v, twice, silkTouch, 2);
        }
        // 17 kinds of glass, 3 of ice, and mushroom stem.
        long silkTouchOnly = dropsNothing.values().stream().filter(nothing -> nothing).count();
        problems.check(dropsNothing.size() == 159 && silkTouchOnly == 21, "Test setup: " + silkTouchOnly + " of " + dropsNothing.size()
                + " plain blocks need Silk Touch, not 21 of 159");
        problems.finish(helper);
    }

    /** A tool with Silk Touch. */
    static ItemStack silkTouch(GameTestHelper helper) {
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        return tool;
    }

    private static List<ItemStack> dropsOf(GameTestHelper helper, BlockState state, ItemStack tool) {
        return Block.getDrops(state, helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null, null, tool);
    }

    /** Expects this many of the variant itself. */
    private static void checkDrop(GameTestHelper helper, Problems problems, Registered v, BlockState state, ItemStack tool, int count) {
        List<ItemStack> drops = dropsOf(helper, state, tool);
        boolean ok = count == 0 ? drops.isEmpty()
                : drops.size() == 1 && drops.getFirst().is(v.item().get()) && drops.getFirst().getCount() == count;
        problems.check(ok, state + " mined with " + tool + " drops " + drops + ", not " + count);
    }

    @GameTest(template = "empty")
    public static void tags(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Registered v : VariantRegistry.variants()) {
            BlockState state = v.block().get().defaultBlockState();
            BlockState parent = parentOf(v).defaultBlockState();
            checkShared(problems, v.block().getId() + " as a block", state.getTags().map(TagKey::location), parent.getTags().map(TagKey::location));
            checkShared(problems, v.block().getId() + " as an item", new ItemStack(v.item().get()).getTags().map(TagKey::location),
                    new ItemStack(parent.getBlock()).getTags().map(TagKey::location));
            boolean wooden = parent.is(BlockTags.PLANKS);
            checkTag(problems, v, BlockTags.SLABS, v.shape() == VariantShape.SLAB);
            checkTag(problems, v, BlockTags.WOODEN_SLABS, wooden && v.shape() == VariantShape.SLAB);
            checkTag(problems, v, BlockTags.STAIRS, v.shape() == VariantShape.STAIRS);
            checkTag(problems, v, BlockTags.WOODEN_STAIRS, wooden && v.shape() == VariantShape.STAIRS);
            checkTag(problems, v, VERTICAL_SLABS, v.shape() == VariantShape.VERTICAL_SLAB);
            checkTag(problems, v, WOODEN_VERTICAL_SLABS, wooden && v.shape() == VariantShape.VERTICAL_SLAB);
            problems.check(state.is(OUR_WOOL) == parent.is(BlockTags.WOOL), v.block().getId() + " in our wool tag: " + state.is(OUR_WOOL));
        }
        problems.finish(helper);
    }

    private static void checkShared(Problems problems, String name, Stream<ResourceLocation> variantTags, Stream<ResourceLocation> parentTags) {
        // Sable gives every slab and stair its own weight tags. Only there when testing with the pack's mods.
        Set<String> actual = variantTags.map(ResourceLocation::toString).filter(tag -> !tag.startsWith("sable:"))
                .filter(tag -> !SHAPE_TAGS.contains(tag) && !tag.equals("chipped_variants:wool")).collect(Collectors.toCollection(TreeSet::new));
        Set<String> expected = parentTags.map(ResourceLocation::toString).filter(tag -> !tag.startsWith("sable:"))
                .filter(tag -> !isLeftOut(tag) && !tag.startsWith("chipped:")) // Chipped's lists of its own families
                .filter(tag -> !tag.startsWith("create:runtime_generated/")) // made by Create for its own recipes, one per kind of log
                .collect(Collectors.toCollection(TreeSet::new));
        problems.check(actual.equals(expected), name + " has tags " + actual + ", its parent " + expected);
    }

    /** The block tag and the item tag with the same name must both be right. */
    private static void checkTag(Problems problems, Registered v, TagKey<Block> tag, boolean expected) {
        problems.check(v.block().get().defaultBlockState().is(tag) == expected,
                v.block().getId() + " in block tag " + tag.location() + " should be " + expected);
        problems.check(new ItemStack(v.item().get()).is(ItemTags.create(tag.location())) == expected,
                v.block().getId() + " in item tag " + tag.location() + " should be " + expected);
    }

    /** If the planks burn, so do their variants, as long as vanilla's oak slab and stairs. Nothing else burns. */
    @GameTest(template = "empty")
    public static void fuel(GameTestHelper helper) {
        Problems problems = new Problems();
        int slab = new ItemStack(Items.OAK_SLAB).getBurnTime(null);
        int stairs = new ItemStack(Items.OAK_STAIRS).getBurnTime(null);
        problems.check(slab > 0 && stairs > 0, "Test setup: vanilla's oak slab and stairs should burn");
        for (Registered v : VariantRegistry.variants()) {
            Block parent = parentOf(v);
            boolean burns = parent.defaultBlockState().is(BlockTags.PLANKS) && new ItemStack(parent).getBurnTime(null) > 0;
            int expected = !burns ? 0 : v.shape() == VariantShape.STAIRS ? stairs : slab;
            int actual = new ItemStack(v.item().get()).getBurnTime(null);
            problems.check(actual == expected, v.block().getId() + " burns for " + actual + " ticks, not " + expected);
        }
        problems.finish(helper);
    }

    /**
     * Registered IDs are permanent in a world, so the naming scheme is written out here, on
     * purpose, instead of being asked from the code. If this fails after the first server build,
     * the code is wrong, not the test.
     */
    @GameTest(template = "empty")
    public static void registration(GameTestHelper helper) {
        Problems problems = new Problems();
        Set<ResourceLocation> expected = new HashSet<>();
        for (Registered v : VariantRegistry.variants()) {
            ResourceLocation parent = v.entry().parent();
            // Vanilla has a smooth stone slab, and Quark its vertical slab.
            boolean onlyStairs = parent.toString().equals("minecraft:smooth_stone");
            for (String suffix : onlyStairs ? List.of("_stairs") : List.of("_slab", "_stairs", "_vertical_slab")) {
                expected.add(ResourceLocation.parse("chipped_variants:" + parent.getNamespace() + "_" + parent.getPath() + suffix));
            }
            problems.check(BuiltInRegistries.BLOCK.getKey(parentOf(v)).equals(parent), v.block().getId() + " is made from " + parentOf(v));
        }
        problems.check(ours(BuiltInRegistries.BLOCK.keySet()).equals(expected), "Registered blocks don't match the naming scheme");
        problems.check(ours(BuiltInRegistries.ITEM.keySet()).equals(expected), "Registered items don't match the naming scheme");
        problems.finish(helper);
    }

    /**
     * Every block that was ever released must still exist, with the same names for what it stores.
     * Otherwise players lose placed blocks, or their direction. The list is released_ids.txt. New
     * blocks must be added to it: if any are missing, this test writes the lines to add to
     * build/gametest/released_ids_to_add.txt.
     */
    @GameTest(template = "empty")
    public static void releasedBlocksStillExist(GameTestHelper helper) throws IOException {
        Problems problems = new Problems();
        Set<String> released = new TreeSet<>();
        try (InputStream file = VariantDataTests.class.getResourceAsStream("/released_ids.txt")) {
            new String(file.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).forEach(released::add);
        }
        for (String line : released) {
            String[] words = line.split(" ");
            ResourceLocation id = ResourceLocation.parse("chipped_variants:" + words[0]);
            problems.check(BuiltInRegistries.ITEM.containsKey(id), "Released item is gone: " + id);
            problems.check(BuiltInRegistries.BLOCK.containsKey(id), "Released block is gone: " + id);
            if (!BuiltInRegistries.BLOCK.containsKey(id)) continue;
            Set<String> stored = storedNames(BuiltInRegistries.BLOCK.get(id));
            problems.check(stored.containsAll(List.of(words).subList(1, words.length)), line + " was released, but now it stores " + stored);
        }
        List<String> missing = new ArrayList<>();
        for (ResourceLocation id : new TreeSet<>(ours(BuiltInRegistries.BLOCK.keySet()))) {
            String line = id.getPath() + " " + String.join(" ", storedNames(BuiltInRegistries.BLOCK.get(id)));
            problems.check(released.contains(line), "Not in released_ids.txt: " + line);
            if (!released.contains(line)) missing.add(line);
        }
        Path toAdd = Path.of("released_ids_to_add.txt");
        if (missing.isEmpty()) Files.deleteIfExists(toAdd);
        else Files.write(toAdd, missing);
        problems.finish(helper);
    }

    /**
     * The values are saved in worlds too. If a name changes, the block still loads, but with the default
     * instead: a top slab would become a bottom slab. Those of vertical slabs come from Quark, so this
     * also guards against an update of Quark. Written out by hand, like the names.
     */
    @GameTest(template = "empty")
    public static void storedValues(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<String, Set<String>> expected = Map.of(
                "waterlogged", Set.of("true", "false"),
                "bark", Set.of("true", "false"),
                "half", Set.of("top", "bottom"),
                "shape", Set.of("straight", "inner_left", "inner_right", "outer_left", "outer_right"),
                "facing", Set.of("north", "south", "west", "east"),
                "pattern_facing", Set.of("north", "south", "west", "east"),
                "pattern_turn", Set.of("0", "1", "2", "3"),
                "pattern_axis", Set.of("x", "y", "z"));
        for (Registered v : VariantRegistry.variants()) {
            for (Property<?> property : v.block().get().getStateDefinition().getProperties()) {
                Set<String> wanted = !property.getName().equals("type") ? expected.get(property.getName())
                        : v.shape() == VariantShape.VERTICAL_SLAB ? Set.of("north", "south", "west", "east", "double")
                        : Set.of("top", "bottom", "double");
                Set<String> actual = valueNames(property);
                problems.check(actual.equals(wanted), v.block().getId() + " stores " + property.getName() + " as " + actual + ", not " + wanted);
            }
        }
        problems.finish(helper);
    }

    private static <T extends Comparable<T>> Set<String> valueNames(Property<T> property) {
        return property.getPossibleValues().stream().map(property::getName).collect(Collectors.toSet());
    }

    private static Set<String> storedNames(Block block) {
        return block.getStateDefinition().getProperties().stream().map(Property::getName).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<ResourceLocation> ours(Set<ResourceLocation> ids) {
        return ids.stream().filter(id -> id.getNamespace().equals("chipped_variants")).collect(Collectors.toSet());
    }

    /** A variant is as hard, bright, slippery, loud... as its parent, in every state. Lying logs have another map color. */
    @GameTest(template = "empty")
    public static void properties(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Registered v : VariantRegistry.variants()) {
            Map<BlockState, List<Object>> parents = new HashMap<>();
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                List<Object> expected = parents.computeIfAbsent(turnedParent(v, state), VariantDataTests::properties);
                if (showsWoodOnTop(state)) {
                    expected = new ArrayList<>(expected);
                    expected.set(expected.indexOf("map color") + 1, strippedColor(v));
                }
                List<Object> actual = properties(state);
                if (actual.equals(expected)) problems.check(true, "");
                else problems.check(false, state + " has " + actual + ", its parent " + expected);
            }
        }
        problems.finish(helper);
    }

    /** A lying log's bottom slab is cut open on top, so on a map it has the color of the wood. */
    private static boolean showsWoodOnTop(BlockState state) {
        String text = state.toString();
        return text.contains("bark=false") && text.contains("type=bottom") && !text.contains("pattern_axis=y");
    }

    private static int strippedColor(Registered v) {
        Matcher wood = Pattern.compile("((dark_oak|oak|spruce|birch|jungle|acacia|cherry|mangrove)_log|(crimson|warped)_stem)_slab$").matcher(v.block().getId().getPath());
        if (!wood.find()) throw new IllegalStateException("Unknown wood: " + v.block().getId());
        Block stripped = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace("stripped_" + wood.group(1)));
        return stripped.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X).getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).id;
    }

    /** The parent's state that points the same way, read from the property names. */
    private static BlockState turnedParent(Registered v, BlockState state) {
        BlockState parent = parentOf(v).defaultBlockState();
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            if (property.getName().equals("pattern_axis")) parent = parent.setValue(BlockStateProperties.AXIS, (Direction.Axis) value);
            if (property.getName().equals("pattern_facing")) parent = parent.setValue(BlockStateProperties.HORIZONTAL_FACING, (Direction) value);
        }
        return parent;
    }

    private static List<Object> properties(BlockState state) {
        Block block = state.getBlock();
        EmptyBlockGetter nowhere = EmptyBlockGetter.INSTANCE;
        return List.of("hardness", state.getDestroySpeed(nowhere, BlockPos.ZERO), "needs tool", state.requiresCorrectToolForDrops(),
                "blast resistance", block.getExplosionResistance(), "light", state.getLightEmission(nowhere, BlockPos.ZERO),
                "map color", state.getMapColor(nowhere, BlockPos.ZERO).id, "sound", state.getSoundType(),
                "friction", block.getFriction(), "speed", block.getSpeedFactor(), "jump", block.getJumpFactor(),
                "lava ignites", state.ignitedByLava(), "piston", state.getPistonPushReaction(),
                "instrument", state.instrument(), "occludes", state.canOcclude());
    }

    /** A double slab fills the whole block, so light, mobs and redstone must treat it exactly like the parent. */
    @GameTest(template = "empty")
    public static void doubleSlabsActLikeParent(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Registered v : VariantRegistry.variants()) {
            BlockState state = v.block().get().defaultBlockState();
            switch (v.shape()) {
                case SLAB -> state = state.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
                case VERTICAL_SLAB -> state = state.setValue(VerticalSlabBlock.TYPE, VerticalSlabType.DOUBLE);
                case STAIRS -> {
                    continue;
                }
            }
            String expected = fullBlockBehavior(parentOf(v).defaultBlockState()), actual = fullBlockBehavior(state);
            problems.check(actual.equals(expected), state + " has " + actual + ", its parent " + expected);
        }
        problems.finish(helper);
    }

    /**
     * All other variants leave part of the block open. They must act like stone's slab, stairs and
     * vertical slab: not push players out, black out the screen or carry redstone. Mobs may spawn where
     * they can on the stone one, unless the parent forbids it. The blaze is there because of magma,
     * which only allows mobs that fire can't hurt.
     */
    @GameTest(template = "empty")
    public static void partialShapesActLikeStone(GameTestHelper helper) {
        Problems problems = new Problems();
        EmptyBlockGetter level = EmptyBlockGetter.INSTANCE;
        BlockPos pos = BlockPos.ZERO;
        for (Registered v : VariantRegistry.variants()) {
            BlockState parent = parentOf(v).defaultBlockState();
            Block stone = switch (v.shape()) {
                case SLAB -> Blocks.STONE_SLAB;
                case STAIRS -> Blocks.STONE_STAIRS;
                case VERTICAL_SLAB -> BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("quark", "stone_vertical_slab"));
            };
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                BlockState like = stone.withPropertiesOf(state);
                if (like.isCollisionShapeFullBlock(level, pos)) continue; // double slabs: see the test above
                boolean right = state.isSuffocating(level, pos) == like.isSuffocating(level, pos)
                        && state.isViewBlocking(level, pos) == like.isViewBlocking(level, pos)
                        && state.isRedstoneConductor(level, pos) == like.isRedstoneConductor(level, pos);
                for (EntityType<?> mob : List.of(EntityType.ZOMBIE, EntityType.BLAZE)) {
                    right &= state.isValidSpawn(level, pos, mob) == (like.isValidSpawn(level, pos, mob) && parent.isValidSpawn(level, pos, mob));
                }
                if (right) problems.check(true, "");
                else problems.check(false, state + " has " + fullBlockBehavior(state) + ", stone " + fullBlockBehavior(like));
            }
        }
        problems.finish(helper);
    }

    private static String fullBlockBehavior(BlockState state) {
        EmptyBlockGetter level = EmptyBlockGetter.INSTANCE;
        BlockPos pos = BlockPos.ZERO;
        return "skylight passes " + state.propagatesSkylightDown(level, pos) + ", blocks light " + state.getLightBlock(level, pos)
                + ", shade " + state.getShadeBrightness(level, pos)
                + ", blocks camera " + !state.getVisualShape(level, pos, CollisionContext.empty()).isEmpty()
                + ", solid " + state.isSolidRender(level, pos) + ", conducts redstone " + state.isRedstoneConductor(level, pos)
                + ", suffocates " + state.isSuffocating(level, pos) + ", blocks view " + state.isViewBlocking(level, pos)
                + ", mobs spawn " + state.isValidSpawn(level, pos, EntityType.ZOMBIE);
    }

    /** Every tool must mine a variant as fast as its parent. Tools can have rules of their own, as shears do for wool. */
    @GameTest(template = "empty")
    public static void miningSpeed(GameTestHelper helper) {
        Problems problems = new Problems();
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        int woolVariants = 0;
        for (Registered v : VariantRegistry.variants()) {
            BlockState state = v.block().get().defaultBlockState(), parent = parentOf(v).defaultBlockState();
            float byHand = 0, withShears = 0;
            for (Item tool : List.of(Items.AIR, Items.WOODEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE,
                    Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_SWORD, Items.SHEARS)) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                float actual = state.getDestroyProgress(player, helper.getLevel(), pos);
                float expected = parent.getDestroyProgress(player, helper.getLevel(), pos);
                problems.check(actual == expected, v.block().getId() + " with " + tool + ": " + actual + ", its parent " + expected);
                if (tool == Items.AIR) byHand = actual;
                if (tool == Items.SHEARS) withShears = actual;
            }
            if (parent.is(BlockTags.WOOL)) {
                woolVariants++;
                problems.check(withShears > byHand, v.block().getId() + " isn't mined faster with shears");
            }
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        problems.check(woolVariants > 0, "Test setup: there should be wool variants");
        problems.finish(helper);
    }

    /** Falling on hay variants hurts as little as on vanilla's hay, and on all others as much as on stone. */
    @GameTest(template = "empty")
    public static void fallDamage(GameTestHelper helper) {
        Problems problems = new Problems();
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(2, 2, 2));
        float onHay = damageFrom(Blocks.HAY_BLOCK, cow), onStone = damageFrom(Blocks.STONE, cow);
        problems.check(onHay > 0 && onHay < onStone, "Test setup: hay " + onHay + ", stone " + onStone);
        int hayVariants = 0;
        for (Registered v : VariantRegistry.variants()) {
            boolean hay = parentOf(v) instanceof HayBlock;
            if (hay) hayVariants++;
            float actual = damageFrom(v.block().get(), cow), expected = hay ? onHay : onStone;
            problems.check(actual == expected, v.block().getId() + " deals " + actual + " fall damage, not " + expected);
        }
        problems.check(hayVariants > 0, "Test setup: there should be hay variants");
        cow.discard();
        problems.finish(helper);
    }

    private static float damageFrom(Block block, Cow cow) {
        cow.setHealth(cow.getMaxHealth());
        cow.invulnerableTime = 0; // otherwise the second hit in a row does nothing
        block.fallOn(cow.level(), block.defaultBlockState(), cow.blockPosition(), cow, 10);
        return cow.getMaxHealth() - cow.getHealth();
    }

    private static Block parentOf(Registered v) {
        return ((VariantBlock) v.block().get()).parent();
    }
}
