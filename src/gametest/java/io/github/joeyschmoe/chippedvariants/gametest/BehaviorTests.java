package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Variants must do what the full block they're made from does: magma hurts, redstone gives power,
 * wool burns. Every test does the same thing to the full block and to its variants, and compares.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class BehaviorTests {
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Vanilla blocks that do something, and what the tests must see them do. Guards against comparing nothing with nothing. */
    private static final Map<Block, Map<String, Object>> MUST_DO = Map.of(
            Blocks.MAGMA_BLOCK, Map.of("damage", 1.0F, "bubbles", "down down", "mob on top", PathType.DAMAGE_FIRE, "mob beside", PathType.DANGER_FIRE,
                    "ticks after placing", true, "ticks after water came", true),
            Blocks.SOUL_SAND, Map.of("damage", 0.0F, "bubbles", "up up", "mob beside", PathType.WALKABLE,
                    "ticks after placing", true, "ticks after water came", true),
            Blocks.REDSTONE_BLOCK, Map.of("power beside", 15, "power below", 15, "signal source", true, "burns", 0),
            Blocks.WHITE_WOOL, Map.of("burns", 60, "fire spreads", 30, "fire beside", true, "power beside", 0),
            Blocks.OAK_LOG, Map.of("burns", 5, "fire spreads", 5, "fire beside", true),
            Blocks.HAY_BLOCK, Map.of("burns", 20, "fire spreads", 60, "fire beside", true),
            Blocks.BOOKSHELF, Map.of("burns", 20, "fire spreads", 30, "fire beside", true),
            Blocks.CRIMSON_STEM, Map.of("burns", 0, "fire beside", false),
            Blocks.RED_STAINED_GLASS, Map.of("beacon", net.minecraft.world.item.DyeColor.RED.getTextureDiffuseColor()),
            Blocks.AMETHYST_BLOCK, Map.of("arrow", List.of("minecraft:block.amethyst_block.hit", "minecraft:block.amethyst_block.chime")));

    private static Block parentOf(Registered v) {
        return ((VariantBlock) v.block().get()).parent();
    }

    /** Every variant of the blocks above, plain or patterned, compared with its own full block. */
    @GameTest(template = "empty")
    public static void behavesLikeFullBlock(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<Block, Map<String, Object>> fullBlocks = new LinkedHashMap<>();
        Set<Block> plainSeen = new HashSet<>();
        int patterned = 0;
        for (Registered v : VariantRegistry.variants()) {
            Block family = BuiltInRegistries.BLOCK.get(v.entry().family());
            if (!MUST_DO.containsKey(family)) continue;
            Block parent = parentOf(v);
            Map<String, Object> full = fullBlocks.computeIfAbsent(parent, p -> {
                Map<String, Object> seen = observe(helper, p.defaultBlockState(), true);
                // Chipped's patterned soul sand sets the timer too, but then makes no bubbles: the game only
                // does that for vanilla's. Variants must skip a timer that does nothing.
                if (seen.get("bubbles").equals("none none")) {
                    seen.put("ticks after placing", false);
                    seen.put("ticks after water came", false);
                }
                return seen;
            });
            if (parent == family) {
                if (plainSeen.add(parent)) MUST_DO.get(parent).forEach((what, value) ->
                        problems.check(value.equals(full.get(what)), "Test setup: " + parent + ": " + what + " is " + full.get(what) + ", not " + value));
            } else {
                patterned++;
            }
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                // Direction of the pattern and bark make no difference, and there are many.
                if (state.getValue(BlockStateProperties.WATERLOGGED) || state != plainPattern(state)) continue;
                boolean bottomSlab = state.hasProperty(BlockStateProperties.SLAB_TYPE)
                        && state.getValue(BlockStateProperties.SLAB_TYPE).getSerializedName().equals("bottom");
                Map<String, Object> ours = observe(helper, state, !bottomSlab);
                full.forEach((what, value) -> problems.check(java.util.Objects.equals(value, ours.get(what)),
                        state + ": " + what + " is " + ours.get(what) + ", full block " + value));
            }
        }
        problems.check(plainSeen.equals(MUST_DO.keySet()), "Test setup: plain variants found only for " + plainSeen);
        problems.check(patterned > 0, "Test setup: no patterned variants");
        problems.finish(helper);
    }

    private static BlockState plainPattern(BlockState state) {
        BlockState plain = state, first = state.getBlock().defaultBlockState();
        for (var property : state.getProperties()) {
            if (List.of("pattern_axis", "pattern_facing", "pattern_turn", "bark").contains(property.getName())) plain = copy(plain, first, property);
        }
        return plain;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState to, BlockState from, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    /**
     * Places a block and writes down everything it does.
     *
     * @param reachesUp false for a bottom slab: a mob on it stands inside the slab's own block, not in the one above
     */
    private static Map<String, Object> observe(GameTestHelper helper, BlockState state, boolean reachesUp) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2)), above = pos.above(), beside = pos.east();
        Map<String, Object> seen = new LinkedHashMap<>();
        level.getBlockTicks().clearArea(new BoundingBox(pos));
        level.setBlock(beside.below(), Blocks.STONE.defaultBlockState(), QUIETLY);
        level.setBlock(pos, state, QUIETLY);
        Block block = state.getBlock();

        // A cow comes down on it. The game itself decides which block it steps on.
        Cow cow = EntityType.COW.create(level);
        cow.setPos(pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5);
        float health = cow.getHealth();
        cow.move(MoverType.SELF, new Vec3(0, -0.9, 0));
        seen.put("on ground", cow.onGround());
        seen.put("damage", health - cow.getHealth());

        PathType onTop = WalkNodeEvaluator.getPathTypeStatic(cow, reachesUp ? above : pos);
        // Only whether it hurts. Otherwise the answer depends on the shape, as for vanilla's slabs.
        seen.put("mob on top", onTop == PathType.DAMAGE_FIRE ? onTop : "safe");
        seen.put("mob beside", WalkNodeEvaluator.getPathTypeStatic(cow, beside));

        seen.put("signal source", state.isSignalSource());
        seen.put("power beside", level.getSignal(pos, Direction.WEST));
        seen.put("power below", level.getSignal(pos, Direction.UP));
        seen.put("lamp beside", level.hasNeighborSignal(beside));

        seen.put("burns", state.getFlammability(level, pos, Direction.EAST));
        seen.put("fire spreads", state.getFireSpreadSpeed(level, pos, Direction.EAST));
        seen.put("flammable", state.isFlammable(level, pos, Direction.EAST));
        // Only the block itself can hold this fire: there's nothing under it.
        level.setBlock(beside.below(), Blocks.AIR.defaultBlockState(), QUIETLY);
        seen.put("fire beside", BaseFireBlock.canBePlacedAt(level, beside, Direction.EAST));

        seen.put("beacon", state.getBeaconColorMultiplier(level, pos, pos.below(2)));
        seen.put("arrow", soundsOf(() -> {
            Projectile arrow = EntityType.ARROW.create(level);
            state.onProjectileHit(level, state, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false), arrow);
        }));

        seen.put("ticks after placing", level.getBlockTicks().hasScheduledTick(pos, block));
        level.getBlockTicks().clearArea(new BoundingBox(pos));
        BlockState water = Blocks.WATER.defaultBlockState();
        level.setBlock(above, water, QUIETLY);
        level.setBlock(above.above(), water, QUIETLY);
        state.updateShape(Direction.UP, water, level, pos, above);
        seen.put("ticks after water came", level.getBlockTicks().hasScheduledTick(pos, block));
        state.tick(level, pos, level.random);
        seen.put("bubbles", bubbles(level, above) + " " + bubbles(level, above.above()));
        seen.put("bubbles stay", level.getBlockState(above).canSurvive(level, above));

        for (BlockPos used : List.of(above.above(), above, pos)) level.setBlock(used, Blocks.AIR.defaultBlockState(), QUIETLY);
        level.getBlockTicks().clearArea(new BoundingBox(pos));
        return seen;
    }

    private static String bubbles(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.BUBBLE_COLUMN)) return "none";
        return state.getValue(BlockStateProperties.DRAG) ? "down" : "up";
    }

    /** The names of the sounds the server plays while something happens. */
    private static List<String> soundsOf(Runnable action) {
        List<String> sounds = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getSound() != null) sounds.add(event.getSound().value().getLocation().toString());
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, listener);
        try {
            action.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        return sounds;
    }

    /**
     * Things that can be asked without placing anything, for every variant of every parent. Also:
     * waterlogged variants never burn, like vanilla's. And Chipped's blocks do nothing special today,
     * so blocks already placed in worlds keep doing nothing.
     */
    @GameTest(template = "empty")
    public static void behaviorOfAll(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (Registered v : VariantRegistry.variants()) {
            BlockState dry = v.block().get().defaultBlockState(), full = parentOf(v).defaultBlockState();
            BlockState wet = dry.setValue(BlockStateProperties.WATERLOGGED, true);
            for (Direction side : Direction.values()) {
                List<Object> ours = answers(level, pos, dry, side), expected = answers(level, pos, full, side);
                problems.check(ours.equals(expected), v.block().getId() + " answers " + ours + ", full block " + expected);
                problems.check(!wet.isFlammable(level, pos, side) && wet.getFlammability(level, pos, side) == 0
                        && wet.getFireSpreadSpeed(level, pos, side) == 0, wet + " burns");
                if (v.entry().parent().getNamespace().equals("chipped")) {
                    problems.check(ours.subList(0, 6).equals(List.of(false, 0, "NONE", 0, 0, false)), v.block().getId() + " now does something: " + ours);
                }
            }
        }
        problems.finish(helper);
    }

    private static List<Object> answers(ServerLevel level, BlockPos pos, BlockState state, Direction side) {
        List<Object> answers = new ArrayList<>(List.of(state.isSignalSource(), state.getSignal(level, pos, side),
                state.getBubbleColumnDirection().toString(), state.getFlammability(level, pos, side),
                state.getFireSpreadSpeed(level, pos, side), state.isFlammable(level, pos, side)));
        answers.add(state.getBeaconColorMultiplier(level, pos, pos.below()));
        return answers;
    }
}
