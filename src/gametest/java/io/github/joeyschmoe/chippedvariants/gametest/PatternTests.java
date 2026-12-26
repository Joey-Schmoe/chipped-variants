package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import earth.terrarium.chipped.common.blocks.DirectionBlock;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.client.model.Insides;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GlazedTerracottaBlock;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Variants of blocks that can be turned must point the same way as the full block would. What's
 * expected comes from placing, turning and mirroring the full block itself.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class PatternTests {
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static Block parentOf(Registered v) {
        return ((VariantBlock) v.block().get()).parent();
    }

    /** The variants of one plain pillar, one hay bale, one concrete, one glazed terracotta, and one log that can show bark or wood. */
    private static List<Registered> samples() {
        List<Registered> samples = new ArrayList<>();
        for (Class<?> kind : List.of(RotatedPillarBlock.class, HayBlock.class, DirectionBlock.class, GlazedTerracottaBlock.class)) {
            // One of Chipped's. The first pillar in the list is a plain acacia log, which can show bark.
            Block parent = VariantRegistry.variants().stream().filter(v -> v.entry().parent().getNamespace().equals("chipped"))
                    .map(PatternTests::parentOf).filter(b -> b.getClass() == kind).findFirst().orElseThrow();
            VariantRegistry.variants().stream().filter(v -> parentOf(v) == parent).forEach(samples::add);
        }
        VariantRegistry.variants().stream().filter(v -> parentOf(v).toString().contains("chipped:nailed_oak_log")).forEach(samples::add);
        if (samples.stream().filter(v -> property(v.block().get().defaultBlockState(), "bark") != null).count() != 3) {
            throw new IllegalStateException("Test setup: the samples need one log with a bark property, in three shapes");
        }
        return samples;
    }

    /** The full block that a variant says it looks like, with its direction. */
    private static BlockState look(GameTestHelper helper, BlockState variant) {
        return variant.getAppearance(helper.getLevel(), helper.absolutePos(BlockPos.ZERO), Direction.UP, null, null);
    }

    private static Property<?> property(BlockState state, String name) {
        return state.getBlock().getStateDefinition().getProperty(name);
    }

    private static String value(BlockState state, String name) {
        Property<?> property = property(state, name);
        return property == null ? "none" : state.getValue(property).toString();
    }

    /**
     * Which properties each variant has, and their defaults. The names are written out on purpose:
     * they're saved in worlds. Vanilla's own "axis" and "facing" would break slabs on Create contraptions.
     */
    @GameTest(template = "empty")
    public static void patternProperties(GameTestHelper helper) {
        Problems problems = new Problems();
        Set<Block> cutLogs = new HashSet<>();
        for (Registered v : VariantRegistry.variants()) {
            BlockState state = v.block().get().defaultBlockState(), parent = parentOf(v).defaultBlockState();
            boolean stairs = v.shape() == VariantShape.STAIRS;
            boolean axis = parent.hasProperty(BlockStateProperties.AXIS);
            boolean facing = parent.hasProperty(BlockStateProperties.HORIZONTAL_FACING);
            boolean bark = property(state, "bark") != null;
            if (bark) cutLogs.add(parentOf(v));

            Set<String> expected = new TreeSet<>(stairs ? List.of("facing", "half", "shape", "waterlogged") : List.of("type", "waterlogged"));
            if (axis) expected.add("pattern_axis");
            if (facing) expected.add(stairs ? "pattern_turn" : "pattern_facing");
            if (bark) expected.add("bark"); // which blocks have it is checked below
            Set<String> actual = new TreeSet<>(state.getProperties().stream().map(Property::getName).toList());
            problems.check(actual.equals(expected), v.block().getId() + " has " + actual + ", not " + expected);

            int states = (stairs ? 80 : v.shape() == VariantShape.SLAB ? 6 : 10) * (axis ? 3 : 1) * (facing ? 4 : 1) * (bark ? 2 : 1);
            int actualStates = state.getBlock().getStateDefinition().getPossibleStates().size();
            problems.check(actualStates == states, v.block().getId() + " has " + actualStates + " states, not " + states);

            if (axis) problems.check(value(state, "pattern_axis").equals("y"), state + " isn't upright");
            if (facing && !stairs) problems.check(value(state, "pattern_facing").equals("north"), state + " doesn't face north");
            if (facing && stairs) problems.check(value(state, "pattern_turn").equals("0"), state + " has a turned pattern");
            if (bark) problems.check(value(state, "bark").equals("false"), state + " shows bark");
        }
        // Ten kinds of logs, without the stripped ones and the bundles of sticks: 83 of Chipped's and the 10 plain ones.
        problems.check(cutLogs.size() == 93, cutLogs.size() + " logs have a bark property, not 93");
        for (Block log : cutLogs) {
            String name = log.toString();
            problems.check((name.contains("_log") || name.contains("_stem")) && !name.contains("stripped") && !name.contains("bundled")
                    && !name.contains("firewood") && !name.contains("mixed") && !name.contains("mushroom"), name + " has a bark property");
        }
        problems.finish(helper);
    }

    /** Vanilla's logs and what they look like inside, written out by hand. */
    private static final Map<Block, Block> STRIPPED = Map.of(
            Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG,
            Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
            Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG,
            Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
            Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG,
            Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
            Blocks.MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_LOG,
            Blocks.CHERRY_LOG, Blocks.STRIPPED_CHERRY_LOG,
            Blocks.CRIMSON_STEM, Blocks.STRIPPED_CRIMSON_STEM,
            Blocks.WARPED_STEM, Blocks.STRIPPED_WARPED_STEM);

    /**
     * Which block the cut faces show, for every Chipped block that has variants and for the vanilla
     * block each family is made from. What's expected comes from the family that Chipped itself sorts
     * a block under, never from our own bark property.
     */
    @GameTest(template = "empty")
    public static void patternInsides(GameTestHelper helper) {
        Problems problems = new Problems();
        Set<Block> parents = new HashSet<>(), families = new HashSet<>();
        int logs = 0, bundles = 0, mushrooms = 0;
        for (Registered v : VariantRegistry.variants()) {
            Block family = BuiltInRegistries.BLOCK.get(v.entry().family());
            if (families.add(family)) checkInside(problems, family, STRIPPED.containsKey(family), insideOf(family));

            Block parent = parentOf(v);
            if (parent == family || !parents.add(parent)) continue;
            String name = v.entry().parent().getPath();
            // Bundles of sticks look the same inside.
            boolean bundle = STRIPPED.containsKey(family) && Stream.of("bundled_", "firewood_", "mixed_").anyMatch(name::startsWith);
            boolean log = STRIPPED.containsKey(family) && !bundle;
            Block inside = bundle ? null : insideOf(family);
            if (bundle) bundles++;
            if (log) logs++;
            if (inside == Blocks.BROWN_MUSHROOM_BLOCK) mushrooms++;
            checkInside(problems, parent, log, inside);
        }
        problems.check(families.containsAll(STRIPPED.keySet()) && families.containsAll(STRIPPED.values())
                && families.containsAll(List.of(Blocks.MUSHROOM_STEM, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK)),
                "Test setup: some logs or mushrooms have no family");
        problems.check(families.size() == 191 && logs == 83 && bundles > 0 && mushrooms == 37, "Test setup: " + families.size()
                + " families, " + logs + " logs, " + bundles + " bundles and " + mushrooms + " mushroom blocks");
        problems.finish(helper);
    }

    @Nullable
    private static Block insideOf(Block family) {
        if (family == Blocks.BROWN_MUSHROOM_BLOCK || family == Blocks.RED_MUSHROOM_BLOCK) return Blocks.BROWN_MUSHROOM_BLOCK;
        return STRIPPED.get(family);
    }

    /** Cuts along a log's grain show stripped wood with the same grain. Cuts across it, and bark=true, show the log itself. */
    @GameTest(template = "empty")
    public static void patternCutGrain(GameTestHelper helper) {
        Problems problems = new Problems();
        int wood = 0;
        for (Registered v : samples()) {
            BlockState inside = Insides.of(parentOf(v));
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                BlockState full = look(helper, state);
                for (Direction side : Direction.values()) {
                    BlockState cut = Insides.onCut(inside, state, full, side);
                    boolean showsWood = value(state, "bark").equals("false") && !value(state, "pattern_axis").equals(side.getAxis().getName());
                    if (showsWood) wood++;
                    problems.check(showsWood ? cut != null && cut.is(Blocks.STRIPPED_OAK_LOG) && value(cut, "axis").equals(value(state, "pattern_axis"))
                            : cut == null, side + " cut of " + state + " shows " + cut);
                }
            }
        }
        // Items have no variant state. Vanilla's own logs, in every direction.
        STRIPPED.forEach((log, stripped) -> {
            for (Direction.Axis grain : Direction.Axis.values()) {
                for (Direction side : Direction.values()) {
                    BlockState cut = Insides.onCut(Insides.of(log), null, log.defaultBlockState().setValue(BlockStateProperties.AXIS, grain), side);
                    BlockState expected = side.getAxis() == grain ? null : stripped.defaultBlockState().setValue(BlockStateProperties.AXIS, grain);
                    problems.check(cut == expected, side + " cut of " + log + " along " + grain + " shows " + cut);
                }
            }
        });
        // One log in three shapes: 6 + 80 + 10 shape states, 3 grains, 4 sides along the grain.
        problems.check(wood == 96 * 3 * 4, "Test setup: " + wood + " cuts show wood");
        problems.finish(helper);
    }

    /** @param inside the block that cut faces should show, or null for the parent's own texture */
    private static void checkInside(Problems problems, Block parent, boolean cutLog, @Nullable Block inside) {
        problems.check(PatternState.isCutLog(parent) == cutLog, parent + (cutLog ? " isn't" : " is") + " treated as a log");
        BlockState actual;
        try {
            actual = Insides.of(parent);
        } catch (RuntimeException e) {
            problems.check(false, parent + ": " + e.getMessage());
            return;
        }
        problems.check(actual == null ? inside == null : actual.is(inside), parent + " shows " + actual + " inside, not " + inside);
        if (actual != null && actual.getBlock() instanceof HugeMushroomBlock) {
            boolean skin = actual.getValues().containsValue(true);
            problems.check(!skin, parent + " shows skin inside: " + actual);
        }
    }

    /** Places the full block and its variants with the same click, on every side and in four viewing directions. */
    @GameTest(template = "empty")
    public static void patternPlacement(GameTestHelper helper) {
        Problems problems = new Problems();
        BlockPos front = helper.absolutePos(new BlockPos(2, 2, 2));
        Set<BlockState> seen = new HashSet<>();
        for (Registered v : samples()) {
            for (Direction face : Direction.values()) {
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    BlockState full = placeAgainstStone(helper, parentOf(v), front, face, yaw);
                    BlockState ours = placeAgainstStone(helper, v.block().get(), front, face, yaw);
                    problems.check(ours.is(v.block().get()) && look(helper, ours) == full,
                            ours + " placed on " + face + " at yaw " + yaw + " looks like " + look(helper, ours) + ", not " + full);
                    problems.check(!value(ours, "bark").equals("true"), ours + " was placed showing bark");
                    seen.add(full);
                }
            }
        }
        // Guards the test itself: 3 directions of a pillar, of hay and of a log, 4 of a concrete and of a glazed terracotta.
        problems.check(seen.size() == 17, "Test setup: the full blocks were placed in " + seen.size() + " ways, not 17");
        problems.finish(helper);
    }

    private static BlockState placeAgainstStone(GameTestHelper helper, Block block, BlockPos pos, Direction face, int yaw) {
        ServerLevel level = helper.getLevel();
        BlockPos stone = pos.relative(face.getOpposite());
        level.setBlock(stone, Blocks.STONE.defaultBlockState(), QUIETLY);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        click(helper, block, stone, face, 0.5, yaw, false);
        BlockState placed = level.getBlockState(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        level.setBlock(stone, Blocks.AIR.defaultBlockState(), QUIETLY);
        return placed;
    }

    /** @param depth where on the block the click lands: 0.5 = its outer side, 0 = halfway in, on a slab's open face */
    private static void click(GameTestHelper helper, Block block, BlockPos clicked, Direction face, double depth, int yaw, boolean sneaking) {
        clickAt(helper, block, clicked, face, Vec3.atCenterOf(clicked).add(Vec3.atLowerCornerOf(face.getNormal()).scale(depth)), yaw, sneaking);
    }

    private static void clickAt(GameTestHelper helper, Block block, BlockPos clicked, Direction face, Vec3 point, int yaw, boolean sneaking) {
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        player.setYRot(yaw);
        player.setShiftKeyDown(sneaking);
        ItemStack stack = new ItemStack(block);
        stack.useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(point, face, clicked, false)));
        player.setShiftKeyDown(false); // other tests use the same player
    }

    /**
     * Placing while sneaking turns only the grain: horizontal, along the piece. Clicked on logs,
     * pillars, stone and grass, because what was clicked must not matter. Placing never sets bark.
     * The expected grains are written out by hand.
     */
    @GameTest(template = "empty")
    public static void patternSneaking(GameTestHelper helper) {
        Problems problems = new Problems();
        BlockPos front = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockState> clickedBlocks = new ArrayList<>(List.of(Blocks.STONE.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState()));
        for (Direction.Axis axis : Direction.Axis.values()) {
            clickedBlocks.add(Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, axis));
            clickedBlocks.add(Blocks.QUARTZ_PILLAR.defaultBlockState().setValue(BlockStateProperties.AXIS, axis));
        }

        int withGrain = 0, withBark = 0;
        for (Registered v : samples()) {
            for (BlockState clicked : clickedBlocks) {
                for (Direction face : Direction.values()) {
                    for (int yaw = 0; yaw < 360; yaw += 90) {
                        BlockState normal = placeOn(helper, v.block().get(), clicked, front, face, yaw, false);
                        BlockState sneaking = placeOn(helper, v.block().get(), clicked, front, face, yaw, true);
                        String what = sneaking + " placed on " + face + " of " + clicked + " at yaw " + yaw;
                        problems.check(normal.is(v.block().get()) && sneaking.is(v.block().get()), what + ": nothing was placed");

                        if (property(sneaking, "pattern_axis") != null) {
                            withGrain++;
                            String grain = switch (v.shape()) {
                                // No length: left to right as the player sees it. Yaw 0 looks south, 180 north.
                                case SLAB -> yaw == 0 || yaw == 180 ? "x" : "z";
                                // Along the step.
                                case STAIRS -> value(sneaking, "facing").equals("north") || value(sneaking, "facing").equals("south") ? "x" : "z";
                                // Along the open face.
                                case VERTICAL_SLAB -> value(sneaking, "type").equals("north") || value(sneaking, "type").equals("south") ? "x" : "z";
                            };
                            problems.check(value(sneaking, "pattern_axis").equals(grain), what + ", not with grain " + grain);
                            problems.check(value(normal, "pattern_axis").equals(face.getAxis().getName()), normal + " without sneaking, on " + face);
                        }
                        if (property(sneaking, "bark") != null) {
                            withBark++;
                            problems.check(value(sneaking, "bark").equals("false") && value(normal, "bark").equals("false"),
                                    what + ": placing set bark (without sneaking: " + normal + ")");
                        }
                        for (Property<?> property : normal.getProperties()) {
                            if (List.of("pattern_axis", "pattern_turn").contains(property.getName())) continue;
                            problems.check(value(sneaking, property.getName()).equals(value(normal, property.getName())),
                                    what + ", but " + property.getName() + " is different without sneaking");
                        }
                    }
                }
            }
        }
        // Guards the test itself: 9 samples have a grain (pillar, hay, log) and 3 have bark, with 24 clicks on each block.
        int clicks = clickedBlocks.size() * 24;
        problems.check(clickedBlocks.size() == 8, "Test setup: " + clickedBlocks.size() + " blocks to click, not 8");
        problems.check(withGrain == 9 * clicks && withBark == 3 * clicks, "Test setup: " + withGrain + " with grain, " + withBark + " with bark");
        problems.finish(helper);
    }

    /**
     * Stairs of glazed terracotta and concrete, placed while sneaking: the pattern looks to the side that was
     * clicked, or away from the player for a click in the middle. The stairs themselves don't change.
     * Left and right are written out by hand for each way of looking.
     */
    @GameTest(template = "empty")
    public static void patternTurnedStairs(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        Map<Direction, Direction> rightWhenLooking = Map.of(Direction.NORTH, Direction.EAST, Direction.EAST, Direction.SOUTH,
                Direction.SOUTH, Direction.WEST, Direction.WEST, Direction.NORTH);
        List<Direction> yaws = List.of(Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST); // yaw 0, 90, 180, 270
        int stairs = 0;
        for (Registered v : samples()) {
            if (v.shape() != VariantShape.STAIRS || !parentOf(v).defaultBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) continue;
            stairs++;
            for (Direction face : Direction.values()) {
                for (Direction looking : yaws) {
                    // On a wall, left and right are those of someone facing the wall.
                    Direction right = rightWhenLooking.get(face.getAxis().isVertical() ? looking : face.getOpposite());
                    Set<Direction> reached = new HashSet<>();
                    for (double sideways : new double[] {-0.45, -0.2, -0.17, 0, 0.17, 0.2, 0.45}) {
                        for (double other : new double[] {-0.4, 0.1, 0.4}) {
                            BlockPos behind = pos.relative(face.getOpposite());
                            Direction across = face.getAxis().isVertical() ? looking : Direction.UP;
                            Vec3 point = Vec3.atCenterOf(behind).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5))
                                    .add(Vec3.atLowerCornerOf(right.getNormal()).scale(sideways)).add(Vec3.atLowerCornerOf(across.getNormal()).scale(other));
                            BlockState[] placed = new BlockState[2];
                            for (int sneaking = 0; sneaking < 2; sneaking++) {
                                level.setBlock(behind, Blocks.STONE.defaultBlockState(), QUIETLY);
                                level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
                                clickAt(helper, v.block().get(), behind, face, point, yaws.indexOf(looking) * 90, sneaking == 1);
                                placed[sneaking] = level.getBlockState(pos);
                                level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
                                level.setBlock(behind, Blocks.AIR.defaultBlockState(), QUIETLY);
                            }
                            String what = v.block().getId() + " placed on " + face + ", looking " + looking + ", " + sideways + " to the right";
                            if (!placed[0].is(v.block().get()) || !placed[1].is(v.block().get())) {
                                problems.check(false, what + ": nothing was placed");
                                continue;
                            }
                            Direction normal = look(helper, placed[0]).getValue(BlockStateProperties.HORIZONTAL_FACING);
                            Direction turned = look(helper, placed[1]).getValue(BlockStateProperties.HORIZONTAL_FACING);
                            // The pattern counts from the player, also if they look along the wall instead of at it.
                            Direction playersRight = rightWhenLooking.get(looking);
                            Direction expected = sideways < -0.18 ? playersRight.getOpposite() : sideways > 0.18 ? playersRight : looking;
                            problems.check(normal == looking.getOpposite(), what + ": without sneaking the pattern looks " + normal);
                            problems.check(turned == expected, what + ": while sneaking the pattern looks " + turned + ", not " + expected);
                            for (String name : List.of("facing", "half", "shape", "waterlogged")) {
                                problems.check(value(placed[0], name).equals(value(placed[1], name)), what + ": sneaking changed " + name);
                            }
                            reached.add(normal);
                            reached.add(turned);
                        }
                    }
                    problems.check(reached.size() == 4, v.block().getId() + " on " + face + ", looking " + looking + ", reaches only " + reached);
                }
            }
        }
        problems.check(stairs == 2, "Test setup: " + stairs + " stairs, not one of concrete and one of glazed terracotta");
        problems.finish(helper);
    }

    /** Stairs saved by 1.0.1, which stored no turn, must look the same as they did: opposite to their own direction. */
    @GameTest(template = "empty")
    public static void patternInOldStairs(GameTestHelper helper) {
        Problems problems = new Problems();
        int stairs = 0;
        for (Registered v : VariantRegistry.variants()) {
            if (v.shape() != VariantShape.STAIRS || !parentOf(v).defaultBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) continue;
            stairs++;
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                CompoundTag saved = new CompoundTag(), properties = new CompoundTag();
                saved.putString("Name", v.block().getId().toString());
                properties.putString("facing", facing.getName());
                properties.putString("half", "top");
                properties.putString("shape", "inner_left");
                properties.putString("waterlogged", "false");
                saved.put("Properties", properties);
                BlockState loaded = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved);
                boolean same = value(loaded, "facing").equals(facing.getName()) && value(loaded, "half").equals("top") && value(loaded, "shape").equals("inner_left");
                problems.check(same && look(helper, loaded).getValue(BlockStateProperties.HORIZONTAL_FACING) == facing.getOpposite(),
                        "Saved " + facing + ", loaded " + loaded + ", looking like " + look(helper, loaded));
            }
        }
        problems.check(stairs == 288, "Test setup: " + stairs + " stairs, not 288 (192 glazed terracotta, 96 concrete)");
        problems.finish(helper);
    }

    /** Clicks a side of a block so that the new one lands at pos. Grass is replaced, so it's put at pos itself. */
    private static BlockState placeOn(GameTestHelper helper, Block block, BlockState clicked, BlockPos pos, Direction face, int yaw, boolean sneaking) {
        ServerLevel level = helper.getLevel();
        BlockPos behind = pos.relative(face.getOpposite());
        boolean replaced = clicked.is(Blocks.SHORT_GRASS);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        level.setBlock(behind, replaced ? Blocks.OAK_LOG.defaultBlockState() : clicked, QUIETLY);
        if (replaced) level.setBlock(pos, clicked, QUIETLY);
        click(helper, block, replaced ? pos : behind, face, 0.5, yaw, sneaking);
        BlockState placed = level.getBlockState(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        level.setBlock(behind, Blocks.AIR.defaultBlockState(), QUIETLY);
        return placed;
    }

    /** The second half of a double slab keeps everything the first half had: direction, and bark or wood. */
    @GameTest(template = "empty")
    public static void patternDoubling(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (Registered v : samples()) {
            if (v.shape() == VariantShape.STAIRS) continue;
            for (BlockState half : v.block().get().getStateDefinition().getPossibleStates()) {
                String type = value(half, "type").toLowerCase(java.util.Locale.ROOT);
                if (type.equals("double") || value(half, "waterlogged").equals("true")) continue;
                // The side that the slab's open face looks toward.
                Direction open = type.equals("bottom") ? Direction.UP : type.equals("top") ? Direction.DOWN : Direction.byName(type);
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    for (boolean sneaking : new boolean[] {false, true}) {
                        level.setBlock(pos, half, QUIETLY);
                        click(helper, v.block().get(), pos, open, 0, yaw, sneaking);
                        BlockState both = level.getBlockState(pos);
                        boolean same = both.is(half.getBlock());
                        for (String name : List.of("pattern_axis", "pattern_facing", "bark")) same &= value(both, name).equals(value(half, name));
                        problems.check(same && value(both, "type").equalsIgnoreCase("double"),
                                half + " doubled at yaw " + yaw + (sneaking ? " while sneaking" : "") + " became " + both);
                    }
                }
            }
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        problems.finish(helper);
    }

    /** Structures, schematics and contraptions turn and mirror blocks. Compares with turning the full block. */
    @GameTest(template = "empty")
    public static void patternTurning(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Registered v : samples()) {
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                BlockState full = look(helper, state);
                for (Rotation rotation : Rotation.values()) {
                    BlockState turned = state.rotate(rotation);
                    problems.check(look(helper, turned) == full.rotate(rotation), state + " turned " + rotation + " became " + turned);
                    problems.check(value(turned, "bark").equals(value(state, "bark")), state + " changed its bark when turned");
                }
                for (Mirror mirror : Mirror.values()) {
                    BlockState mirrored = state.mirror(mirror);
                    problems.check(look(helper, mirrored) == full.mirror(mirror), state + " mirrored " + mirror + " became " + mirrored);
                }
            }
        }
        problems.finish(helper);
    }

    /** Blocks saved before these properties existed must load with the defaults. */
    @GameTest(template = "empty")
    public static void patternInOldSaves(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Registered v : samples()) {
            CompoundTag saved = new CompoundTag();
            saved.putString("Name", v.block().getId().toString());
            CompoundTag properties = new CompoundTag();
            properties.putString("waterlogged", "true");
            saved.put("Properties", properties);
            BlockState loaded = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved);
            BlockState expected = v.block().get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
            problems.check(loaded == expected, v.block().getId() + " loaded as " + loaded);
            // Stairs derive a facing pattern from their own facing: north, so the pattern faces south.
            BlockState look = look(helper, loaded), parent = parentOf(v).defaultBlockState();
            if (v.shape() == VariantShape.STAIRS && parent.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                parent = parent.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            }
            problems.check(look == parent, v.block().getId() + " loaded looking like " + look + ", not " + parent);
        }
        problems.finish(helper);
    }

    /** Athena reads a pillar's axis from the answer it gets about the face in front, so that must have the direction too. */
    @GameTest(template = "empty")
    public static void patternInConnections(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (Registered v : samples()) {
            if (!parentOf(v).defaultBlockState().hasProperty(BlockStateProperties.AXIS)) continue;
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                for (Direction side : Direction.values()) {
                    BlockState answer = state.getAppearance(level, pos, side, Blocks.AIR.defaultBlockState(), pos.relative(side));
                    boolean right = answer.is(parentOf(v)) && value(answer, "axis").equals(value(state, "pattern_axis"));
                    problems.check(right, side + " side of " + state + " answers " + answer);
                }
            }
        }
        problems.finish(helper);
    }
}
