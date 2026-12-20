package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.chisel.ChiselNetwork;
import io.github.joeyschmoe.chippedvariants.chisel.PatternGroups;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The server's side of the Chipped Chisel, the only part of the mod that changes placed blocks. Every case
 * clicks and sends messages as a client would, then looks at the blocks in the world. A modified client can
 * send anything, so wrong messages are tested too.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class ChiselSwapTests {
    /** All positions count from the aimed block. */
    private static final BlockPos AIMED = BlockPos.ZERO, EAST = AIMED.east(), EAST2 = AIMED.east(2), ABOVE = AIMED.above();

    /** Three patterns of one group. */
    private static Block stone() {
        return chipped("angry_stone");
    }

    private static Block otherStone() {
        return member(Blocks.STONE, b -> b != stone() && b.defaultBlockState().getProperties().isEmpty());
    }

    private static final Block PLAIN_STONE = Blocks.STONE;

    /**
     * From every state of a block to the other patterns of its group: whatever both blocks can store must
     * stay the same, compared by name. What only the new block can store must have its starting value.
     */
    @GameTest(template = "empty")
    public static void chiselKeepsProperties(GameTestHelper helper) {
        Problems problems = new Problems();
        Set<String> kept = new HashSet<>(), started = new HashSet<>();
        run(helper, problems, "keeps properties", s -> {
            s.player.setYRot(90); // looking west, so a pattern that faces the player faces east
            for (Block family : List.of(Blocks.STONE, Blocks.OAK_LOG, Blocks.WHITE_CONCRETE, Blocks.WHITE_GLAZED_TERRACOTTA, Blocks.BONE_BLOCK)) {
                List<Block> fullBlocks = PatternGroups.patternsFor(s.level, family);
                for (VariantShape shape : new VariantShape[] {null, VariantShape.SLAB, VariantShape.STAIRS, VariantShape.VERTICAL_SLAB}) {
                    Block any = shape == null ? family : shaped(member(family, b -> true), shape);
                    // Two blocks for each set of properties, so that each set is also swapped with itself.
                    Map<Set<String>, List<Block>> kinds = new LinkedHashMap<>();
                    for (Block pattern : PatternGroups.patternsFor(s.level, any)) {
                        List<Block> kind = kinds.computeIfAbsent(names(pattern), n -> new ArrayList<>());
                        if (kind.size() < 2) kind.add(pattern);
                    }
                    List<Block> blocks = kinds.values().stream().flatMap(List::stream).toList();
                    problems.check(blocks.size() > 1 && fullBlocks.size() > 5, "Too few blocks to test: " + blocks);
                    for (Block from : blocks) {
                        for (BlockState before : from.getStateDefinition().getPossibleStates()) {
                            for (Block to : blocks) {
                                if (to != from) keepsProperties(s, before, to, kept, started);
                            }
                        }
                    }
                }
            }
        });
        problems.check(kept.equals(Set.of("axis", "facing", "type", "waterlogged", "half", "shape", "pattern_axis", "pattern_facing", "bark")),
                "Tested as kept: " + kept);
        problems.check(started.equals(Set.of("axis", "facing", "pattern_axis", "pattern_facing", "bark")), "Tested as starting value: " + started);
        finish(helper, problems);
    }

    private static void keepsProperties(Scene s, BlockState before, Block to, Set<String> kept, Set<String> started) {
        s.set(AIMED, before);
        s.click();
        s.choose(to, false);
        BlockState after = s.get(AIMED);
        s.is(AIMED, to);
        for (String name : names(after.getBlock())) {
            String expected = value(before, name);
            if (expected != null) {
                kept.add(name);
            } else {
                started.add(name);
                expected = switch (name) {
                    case "axis", "pattern_axis" -> "y";
                    case "facing", "pattern_facing" -> "east";
                    case "bark" -> "false";
                    default -> "known from the old block";
                };
            }
            s.problems.check(expected.equals(value(after, name)), before + " became " + after + ": " + name + " should be " + expected);
        }
    }

    @GameTest(template = "empty")
    public static void chiselRotation(GameTestHelper helper) {
        Problems problems = new Problems();
        Block pillar = member(Blocks.STONE, b -> names(b).contains("axis")), plain = stone();
        Block facing = member(Blocks.WHITE_CONCRETE, b -> names(b).contains("facing"));
        Block plainConcrete = member(Blocks.WHITE_CONCRETE, b -> names(b).isEmpty());

        // rotated -> plain -> rotatable remembers the direction, but only while the palette is open.
        for (VariantShape shape : new VariantShape[] {null, VariantShape.SLAB, VariantShape.STAIRS, VariantShape.VERTICAL_SLAB}) {
            Block from = shaped(pillar, shape), between = shaped(plain, shape);
            String axis = shape == null ? "axis" : "pattern_axis";
            run(helper, problems, "detour, " + from, s -> {
                s.set(AIMED, with(from.defaultBlockState(), axis, "z"));
                s.click();
                s.choose(between, false);
                s.is(AIMED, between);
                s.choose(from, false);
                s.has(AIMED, axis, "z");
                s.choose(between, false);
                s.click(); // a new palette knows nothing about it
                s.choose(from, false);
                s.has(AIMED, axis, "y");
            });
        }
        run(helper, problems, "detour, facing", s -> {
            s.player.setYRot(90);
            s.set(AIMED, with(facing.defaultBlockState(), "facing", "north"));
            s.click();
            s.choose(plainConcrete, false);
            s.choose(facing, false);
            s.has(AIMED, "facing", "north");
        });
        run(helper, problems, "detour, connected blocks with directions of their own", s -> {
            s.set(AIMED, with(pillar.defaultBlockState(), "axis", "x"));
            s.set(ABOVE, with(pillar.defaultBlockState(), "axis", "z"));
            s.click();
            s.choose(plain, true);
            s.choose(pillar, true);
            s.has(AIMED, "axis", "x");
            s.has(ABOVE, "axis", "z");
        });

        for (VariantShape shape : new VariantShape[] {null, VariantShape.SLAB, VariantShape.VERTICAL_SLAB}) {
            Block to = shaped(facing, shape);
            run(helper, problems, "faces the player like a placed " + to, s -> {
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    s.player.setYRot(yaw);
                    s.set(AIMED, shaped(plainConcrete, shape));
                    s.click();
                    s.choose(to, false);
                    String property = shape == null ? "facing" : "pattern_facing";
                    BlockState placed = to.getStateForPlacement(new BlockPlaceContext(s.player, InteractionHand.MAIN_HAND, new ItemStack(to),
                            s.hit(AIMED.above(5))));
                    s.has(AIMED, property, value(placed, property));
                }
            });
        }

        // Choosing the same pattern again turns it.
        turns(helper, problems, pillar, "axis", 3);
        turns(helper, problems, shaped(pillar, VariantShape.SLAB), "pattern_axis", 3);
        turns(helper, problems, shaped(pillar, VariantShape.STAIRS), "pattern_axis", 3);
        turns(helper, problems, facing, "facing", 4);
        turns(helper, problems, shaped(facing, VariantShape.SLAB), "pattern_facing", 4);
        turns(helper, problems, shaped(facing, VariantShape.VERTICAL_SLAB), "pattern_facing", 4);
        // These have nothing to turn. The steps of stairs must not turn with the pattern.
        turns(helper, problems, plain, null, 1);
        turns(helper, problems, shaped(facing, VariantShape.STAIRS), null, 1);
        turns(helper, problems, Blocks.STONE_STAIRS, null, 1);
        turns(helper, problems, Blocks.STONE_SLAB, null, 1);

        run(helper, problems, "turning connected blocks", s -> {
            BlockState stairs = shaped(pillar, VariantShape.STAIRS).defaultBlockState();
            s.set(AIMED, with(stairs, "pattern_axis", "x"));
            s.set(ABOVE, with(stairs.setValue(StairBlock.FACING, Direction.WEST), "pattern_axis", "z"));
            s.click();
            s.choose(stairs.getBlock(), true);
            problems.check(!"x".equals(value(s.get(AIMED), "pattern_axis")), "The aimed block should turn");
            s.has(ABOVE, "pattern_axis", value(s.get(AIMED), "pattern_axis"));
            s.has(ABOVE, "facing", "west");
        });
        run(helper, problems, "some have the pattern already", s -> {
            s.set(AIMED, with(pillar.defaultBlockState(), "axis", "x"));
            s.set(ABOVE, with(pillar.defaultBlockState(), "axis", "x"));
            s.click();
            s.choose(plain, false);
            s.choose(pillar, true); // the aimed block gets it back, and the other one must not turn
            s.has(AIMED, "axis", "x");
            s.has(ABOVE, "axis", "x");
        });

        Block log = shaped(chipped("nailed_oak_log"), VariantShape.SLAB);
        run(helper, problems, "bark", s -> {
            s.set(AIMED, with(log.defaultBlockState(), "pattern_axis", "x"));
            s.set(ABOVE, log);
            s.click();
            s.player.send(new ChiselNetwork.CutFaces(s.selection(), true, false));
            s.has(AIMED, "bark", "true");
            s.has(AIMED, "pattern_axis", "x");
            s.has(ABOVE, "bark", "false");
            s.player.send(new ChiselNetwork.CutFaces(s.selection(), true, true));
            s.has(ABOVE, "bark", "true");
            s.player.send(new ChiselNetwork.CutFaces(s.selection(), false, true));
            s.has(AIMED, "bark", "false");
            s.has(ABOVE, "bark", "false");
        });
        run(helper, problems, "bark on stone", s -> {
            s.set(AIMED, stone());
            s.click();
            s.player.send(new ChiselNetwork.CutFaces(s.selection(), true, true));
            s.is(AIMED, stone());
        });
        finish(helper, problems);
    }

    /** Chooses the block's own pattern again and again. Only this property may change, through all its values. */
    private static void turns(GameTestHelper helper, Problems problems, Block block, String property, int directions) {
        run(helper, problems, "turns " + block, s -> {
            BlockState start = block.defaultBlockState();
            s.set(AIMED, start);
            s.click();
            Set<BlockState> seen = new HashSet<>();
            for (int i = 0; i < directions; i++) {
                s.choose(block, false);
                seen.add(s.get(AIMED));
                for (String name : names(block)) {
                    if (!name.equals(property)) s.has(AIMED, name, value(start, name));
                }
            }
            problems.check(seen.size() == directions && s.get(AIMED) == start, block + " should have " + directions + " directions, not " + seen);
        });
    }

    @GameTest(template = "empty")
    public static void chiselSelection(GameTestHelper helper) {
        Problems problems = new Problems();
        run(helper, problems, "one block", s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            problems.check(s.opened().blocks().stream().map(s::relative).toList().equals(List.of(AIMED, EAST)) && !s.opened().limitReached(),
                    "The client should get the selected blocks: " + s.opened());
            s.choose(PLAIN_STONE, false);
            s.is(AIMED, PLAIN_STONE);
            s.is(EAST, stone());
        });
        run(helper, problems, "connected, after changing only the aimed block", s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            s.choose(PLAIN_STONE, false);
            s.choose(otherStone(), true);
            s.is(AIMED, otherStone());
            s.is(EAST, otherStone());
        });
        run(helper, problems, "trying the pattern of the wall next to it", s -> {
            s.fill(stone(), AIMED, EAST);
            s.fill(PLAIN_STONE, EAST2);
            s.click();
            s.choose(PLAIN_STONE, true);
            s.is(EAST, PLAIN_STONE);
            s.choose(otherStone(), true);
            s.is(AIMED, otherStone());
            s.is(EAST, otherStone());
            s.is(EAST2, PLAIN_STONE);
        });
        run(helper, problems, "bricks: patterns of both lists, one after the other", s -> {
            List<Block> all = PatternGroups.patternsFor(s.level, Blocks.BRICKS);
            Block first = all.stream().filter(b -> b != Blocks.BRICKS).findFirst().orElseThrow();
            Block second = all.stream().filter(b -> !PatternGroups.patternsFor(s.level, first).contains(b)).findFirst().orElseThrow();
            s.set(AIMED, Blocks.BRICKS);
            s.click();
            s.choose(first, false);
            s.is(AIMED, first);
            s.choose(second, false);
            s.is(AIMED, second);
        });
        run(helper, problems, "the limit", s -> {
            List<BlockPos> many = new ArrayList<>();
            for (int i = 0; i < 300; i++) many.add(new BlockPos(i % 10, i / 10 % 10, -(i / 100)));
            many.forEach(pos -> s.set(pos, stone()));
            s.click();
            problems.check(s.opened().blocks().size() == 256 && s.opened().limitReached(), "Should select 256 blocks and say there are more");
            s.choose(PLAIN_STONE, true);
            long changed = many.stream().filter(pos -> s.get(pos).is(PLAIN_STONE)).count();
            problems.check(changed == 256, "Changed " + changed + " blocks, not 256");
        });

        // Another player changes blocks while the palette is open.
        run(helper, problems, "someone replaced a connected block", s -> {
            s.fill(stone(), AIMED, EAST, EAST2);
            s.click();
            s.set(EAST, Blocks.CHEST);
            s.choose(PLAIN_STONE, true);
            s.is(AIMED, PLAIN_STONE);
            s.is(EAST, Blocks.CHEST);
            s.is(EAST2, PLAIN_STONE);
        });
        run(helper, problems, "someone else chose another pattern", s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            s.set(EAST, otherStone());
            s.choose(PLAIN_STONE, true);
            s.is(AIMED, PLAIN_STONE);
            s.is(EAST, otherStone());
        });
        run(helper, problems, "someone broke the aimed block", s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            s.set(AIMED, Blocks.AIR);
            s.choose(PLAIN_STONE, false);
            s.is(AIMED, Blocks.AIR);
            s.choose(PLAIN_STONE, true);
            s.is(AIMED, Blocks.AIR);
            s.is(EAST, PLAIN_STONE);
        });
        finish(helper, problems);
    }

    /** What the player isn't allowed to do, and messages that make no sense. */
    @GameTest(template = "empty")
    public static void chiselRefuses(GameTestHelper helper) {
        Problems problems = new Problems();
        for (Block block : List.of(Blocks.CHEST, Blocks.OAK_FENCE, Blocks.BEDROCK)) {
            run(helper, problems, "clicking " + block, s -> {
                s.set(AIMED, block);
                s.use(AIMED);
                problems.check(s.player.received(ChiselNetwork.Opened.class).isEmpty(), "The palette opened for " + block);
            });
        }
        refused(helper, problems, "a block that isn't a pattern", false, s -> s.choose(Blocks.DIAMOND_BLOCK, true));
        refused(helper, problems, "air", false, s -> s.choose(Blocks.AIR, true));
        refused(helper, problems, "another shape", false, s -> s.choose(shaped(stone(), VariantShape.SLAB), true));
        refused(helper, problems, "an older selection", false, s -> s.player.send(new ChiselNetwork.Choose(s.selection() - 1, PLAIN_STONE, true)));
        refused(helper, problems, "a closed palette", false, s -> {
            s.player.send(new ChiselNetwork.Close(s.selection()));
            s.choose(PLAIN_STONE, true);
        });
        refused(helper, problems, "spectator", true, s -> {
            s.player.spectator = true;
            s.choose(PLAIN_STONE, true);
        });
        refused(helper, problems, "no chisel in hand", true, s -> {
            s.player.getInventory().clearContent();
            s.choose(PLAIN_STONE, true);
        });
        refused(helper, problems, "too far away", true, s -> {
            s.player.moveTo(s.player.getX() + 20, s.player.getY(), s.player.getZ());
            s.choose(PLAIN_STONE, true);
        });
        // Reach is 4.5 blocks, and 4 more while the palette is open. Measured from the eyes to the block's side.
        refused(helper, problems, "just too far away", true, s -> {
            s.player.moveTo(Vec3.atBottomCenterOf(s.origin.south(10)));
            s.choose(PLAIN_STONE, true);
        });
        run(helper, problems, "just close enough", s -> {
            s.set(AIMED, stone());
            s.click();
            s.player.moveTo(Vec3.atBottomCenterOf(s.origin.south(8)));
            s.choose(PLAIN_STONE, false);
            s.is(AIMED, PLAIN_STONE);
        });
        run(helper, problems, "chisel in the other hand", s -> {
            s.player.setItemInHand(InteractionHand.OFF_HAND, s.player.getMainHandItem());
            s.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.set(AIMED, stone());
            s.player.clearReceived();
            s.player.gameMode.useItemOn(s.player, s.level, s.player.getOffhandItem(), InteractionHand.OFF_HAND, s.hit(AIMED));
            s.choose(PLAIN_STONE, false);
            s.is(AIMED, PLAIN_STONE);
        });
        refused(helper, problems, "in another dimension, at the same coordinates", true, s -> {
            s.player.setServerLevel(s.level.getServer().getLevel(Level.NETHER));
            s.choose(PLAIN_STONE, true);
            s.player.setServerLevel(s.level);
        });
        refused(helper, problems, "dead", true, s -> {
            s.player.setHealth(0);
            s.choose(PLAIN_STONE, true);
        });
        refused(helper, problems, "adventure mode", false, s -> {
            s.player.getAbilities().mayBuild = false;
            s.choose(PLAIN_STONE, true);
        });
        refused(helper, problems, "outside the world border", false, s -> {
            WorldBorder border = s.level.getWorldBorder();
            double size = border.getSize(), x = border.getCenterX(), z = border.getCenterZ();
            border.setCenter(s.origin.getX() + 1000, s.origin.getZ());
            border.setSize(10);
            s.choose(PLAIN_STONE, true);
            border.setCenter(x, z);
            border.setSize(size);
        });
        refused(helper, problems, "after respawning", true, s -> {
            // The message behind the Respawn button. It gives the connection a new player object with the old
            // one's ID, and Minecraft calls the two equal.
            s.player.setHealth(0);
            s.player.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            ServerPlayer again = s.player.connection.player;
            problems.check(again != s.player && again.equals(s.player) && again.isAlive() && again.serverLevel() == s.level,
                    "Test setup: should be another living player object that is equal");
            again.moveTo(Vec3.atBottomCenterOf(s.origin.south(2))); // back from the spawn point, or they'd be too far away
            again.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VariantRegistry.CHISEL.get()));
            s.choose(PLAIN_STONE, true);
        });

        // A mod protects one of the blocks. The others still change.
        run(helper, problems, "protected block", s -> {
            s.fill(stone(), AIMED, EAST, EAST2);
            s.click();
            List<BlockPos> asked = new ArrayList<>();
            whileListening(event -> {
                asked.add(s.relative(event.getPos()));
                problems.check(event.getEntity() == s.player && event.getBlockSnapshot().getState().is(stone()) && event.getPlacedBlock().is(PLAIN_STONE),
                        "The event should say who changes what: " + event.getEntity() + " " + event.getBlockSnapshot() + " " + event.getPlacedBlock());
                if (s.relative(event.getPos()).equals(EAST)) event.setCanceled(true);
            }, () -> s.choose(PLAIN_STONE, true));
            problems.check(asked.equals(List.of(AIMED, EAST, EAST2)), "Should ask once per block, not " + asked);
            s.is(AIMED, PLAIN_STONE);
            s.is(EAST, stone());
            s.is(EAST2, PLAIN_STONE);
            s.choose(PLAIN_STONE, true); // no longer protected
            s.is(EAST, PLAIN_STONE);
        });
        run(helper, problems, "replaced in the middle of a change", s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            whileListening(event -> {
                if (s.relative(event.getPos()).equals(AIMED)) s.set(EAST, Blocks.CHEST);
            }, () -> s.choose(PLAIN_STONE, true));
            s.is(AIMED, PLAIN_STONE);
            s.is(EAST, Blocks.CHEST);
        });
        finish(helper, problems);
    }

    /** Two connected blocks, which must not change. "ends": the client must hear that the selection is gone. */
    private static void refused(GameTestHelper helper, Problems problems, String name, boolean ends, Consumer<Scene> action) {
        run(helper, problems, name, s -> {
            s.fill(stone(), AIMED, EAST);
            s.click();
            int selection = s.selection();
            action.accept(s);
            s.is(AIMED, stone());
            s.is(EAST, stone());
            List<ChiselNetwork.Ended> ended = s.player.received(ChiselNetwork.Ended.class);
            problems.check(ended.equals(ends ? List.of(new ChiselNetwork.Ended(selection)) : List.of()), name + ": the client heard " + ended);
        });
    }

    private static void whileListening(Consumer<EntityPlaceEvent> listener, Runnable action) {
        NeoForge.EVENT_BUS.addListener(EntityPlaceEvent.class, listener);
        try {
            action.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    /**
     * Swapping must not set anything in motion, and players nearby must hear about it. This takes time:
     * first until the player's client has the area, then two seconds in which things could fall or flow.
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void chiselDisturbsNothing(GameTestHelper helper) {
        Problems problems = new Problems();
        // Higher than the other tests, which run and clean up while this one waits.
        Scene s = new Scene(helper, problems, "disturbs nothing", 240, TestPlayer.join(helper, Vec3.ZERO));
        s.level.getChunkSource().move(s.player);
        // Gravel that floats only because nobody told it to fall. Any message from a neighbor makes it fall.
        BlockPos neighbor = AIMED.north(), gravel = new BlockPos(3, 0, 0), sponge = new BlockPos(0, 5, 0), protectedSponge = new BlockPos(3, 5, 0);
        Block chippedGravel = member(Blocks.GRAVEL, b -> true), chippedSponge = member(Blocks.SPONGE, b -> true);
        s.set(AIMED, stone());
        s.set(neighbor, Blocks.GRAVEL);
        s.set(gravel, chippedGravel);
        s.set(sponge, chippedSponge);
        s.set(sponge.above(), Blocks.WATER);
        s.set(protectedSponge, Blocks.SPONGE);
        s.set(protectedSponge.above(), Blocks.WATER);

        helper.runAfterDelay(40, () -> {
            s.is(neighbor, Blocks.GRAVEL); // otherwise the setup is wrong, not the chisel
            s.clickAndChoose(AIMED, PLAIN_STONE);
            s.clickAndChoose(gravel, Blocks.GRAVEL);
            s.clickAndChoose(sponge, Blocks.SPONGE);
            // A refused change puts the vanilla sponge back, which must not start soaking either.
            whileListening(event -> event.setCanceled(true), () -> s.clickAndChoose(protectedSponge, chippedSponge));
            problems.check(!s.level.captureBlockSnapshots && s.level.capturedBlockSnapshots.isEmpty(), "Later block changes would be silent too");
        });
        helper.runAfterDelay(80, () -> {
            s.is(AIMED, PLAIN_STONE);
            s.is(neighbor, Blocks.GRAVEL);
            s.is(gravel, Blocks.GRAVEL);
            problems.check(s.level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(s.origin).inflate(8, 250, 8)).isEmpty(), "Something fell");
            s.is(sponge, Blocks.SPONGE);
            s.is(sponge.above(), Blocks.WATER);
            s.is(protectedSponge, Blocks.SPONGE);
            s.is(protectedSponge.above(), Blocks.WATER);
            for (BlockPos pos : List.of(AIMED, gravel, sponge)) {
                problems.check(s.get(pos).equals(s.player.lastUpdate(s.origin.offset(pos))),
                        "The client was told that " + pos.toShortString() + " is " + s.player.lastUpdate(s.origin.offset(pos)));
            }
            s.clear();
            s.player.leave();
            problems.finish(helper);
        });
    }

    // ---- Helpers ----

    /**
     * Used by all cases of a test, one after the other. Joining takes over a second, because the server
     * sends every recipe.
     */
    private static TestPlayer shared;

    private static void run(GameTestHelper helper, Problems problems, String name, Consumer<Scene> steps) {
        if (shared == null) shared = TestPlayer.join(helper, Vec3.ZERO);
        Scene scene = new Scene(helper, problems, name, 200, shared);
        try {
            steps.accept(scene);
        } catch (RuntimeException e) {
            problems.check(false, name + ": " + e);
        } finally {
            scene.clear();
            // After respawning, this object is no longer the player.
            if (shared.connection.player != shared) removeShared();
        }
    }

    private static void finish(GameTestHelper helper, Problems problems) {
        removeShared();
        problems.finish(helper);
    }

    private static void removeShared() {
        if (shared != null) shared.leave();
        shared = null;
    }

    /** A player with a chisel in hand, two blocks south of the aimed block. */
    private static final class Scene {
        final Problems problems;
        final String name;
        final ServerLevel level;
        final TestPlayer player;
        final BlockPos origin;
        private final Set<BlockPos> used = new HashSet<>();

        Scene(GameTestHelper helper, Problems problems, String name, int height, TestPlayer player) {
            this.problems = problems;
            this.name = name;
            this.level = helper.getLevel();
            this.origin = helper.absolutePos(BlockPos.ZERO).above(height);
            this.player = player;
            // Undo what the case before this one did to the player.
            Vec3 pos = Vec3.atBottomCenterOf(origin.south(2));
            player.moveTo(pos.x, pos.y, pos.z, 0, 0);
            player.spectator = false;
            player.getAbilities().mayBuild = true;
            player.setHealth(player.getMaxHealth());
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VariantRegistry.CHISEL.get()));
        }

        /** "Capturing" keeps blocks from reacting to being placed. Otherwise gravel falls during the setup. */
        void set(BlockPos pos, BlockState state) {
            used.add(pos);
            level.captureBlockSnapshots = true;
            level.setBlock(origin.offset(pos), state, Block.UPDATE_CLIENTS);
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
        }

        void set(BlockPos pos, Block block) {
            set(pos, block.defaultBlockState());
        }

        void fill(Block block, BlockPos... positions) {
            for (BlockPos pos : positions) set(pos, block);
        }

        BlockState get(BlockPos pos) {
            return level.getBlockState(origin.offset(pos));
        }

        BlockPos relative(BlockPos pos) {
            return pos.subtract(origin);
        }

        void is(BlockPos pos, Block block) {
            problems.check(get(pos).is(block), name + ": " + pos.toShortString() + " is " + get(pos) + ", not " + block);
        }

        void has(BlockPos pos, String property, String value) {
            problems.check(value.equals(value(get(pos), property)), name + ": " + pos.toShortString() + " is " + get(pos) + ", not " + property + "=" + value);
        }

        /** Right-clicks a block, as the server does when a client's click arrives. */
        void use(BlockPos pos) {
            player.clearReceived();
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit(pos));
        }

        BlockHitResult hit(BlockPos pos) {
            BlockPos clicked = origin.offset(pos);
            return new BlockHitResult(Vec3.atCenterOf(clicked), Direction.SOUTH, clicked, false);
        }

        void click() {
            use(AIMED);
            problems.check(player.received(ChiselNetwork.Opened.class).size() == 1, name + ": the palette didn't open for " + get(AIMED));
        }

        void clickAndChoose(BlockPos pos, Block pattern) {
            use(pos);
            choose(pattern, false);
        }

        ChiselNetwork.Opened opened() {
            return player.received(ChiselNetwork.Opened.class).getFirst();
        }

        int selection() {
            return opened().selection();
        }

        void choose(Block pattern, boolean connected) {
            CustomPacketPayload message = new ChiselNetwork.Choose(selection(), pattern, connected);
            player.send(message);
        }

        void clear() {
            used.forEach(pos -> set(pos, Blocks.AIR));
        }
    }

    private static Block chipped(String path) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("chipped", path)).orElseThrow();
    }

    /** Null means the full block itself. */
    private static Block shaped(Block parent, VariantShape shape) {
        return shape == null ? parent : BuiltInRegistries.BLOCK.getOptional(shape.idFor(BuiltInRegistries.BLOCK.getKey(parent))).orElseThrow();
    }

    /** The first fitting Chipped block of a vanilla block's family. */
    private static Block member(Block family, Predicate<Block> wanted) {
        return VariantRegistry.variants().stream().filter(v -> v.entry().family().equals(BuiltInRegistries.BLOCK.getKey(family)))
                .map(v -> BuiltInRegistries.BLOCK.get(v.entry().parent())).filter(wanted).findFirst().orElseThrow();
    }

    private static Set<String> names(Block block) {
        Set<String> names = new HashSet<>();
        block.defaultBlockState().getProperties().forEach(property -> names.add(property.getName()));
        return names;
    }

    /** A property's value as text, or null if the block doesn't have it. */
    private static String value(BlockState state, String name) {
        return state.getProperties().stream().filter(p -> p.getName().equals(name))
                .map(p -> state.getValue(p).toString()).findFirst().orElse(null);
    }

    private static BlockState with(BlockState state, String name, String value) {
        return with(state, state.getProperties().stream().filter(p -> p.getName().equals(name)).findFirst().orElseThrow(), value);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }
}
