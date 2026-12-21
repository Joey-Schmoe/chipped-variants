package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Our blocks must do the same as the real thing: vanilla's slab and stairs, and Quark's vertical
 * slab. All of ours of one shape share a class, so one of each is enough.
 *
 * The comparisons click with a fake player, as Create's deployers do, and then ours must match
 * everywhere. One planned difference, for people only: a vertical slab placed near the left or
 * right edge of a wall becomes a fin on that side (docs/placement-design.md). verticalSlabZones
 * and verticalSlabDoubling check that with a stand-in for a real player.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class PlacementTests {
    /** Change the blocks without telling their neighbors, so no water flows during a test. */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final double[] HITS = {-0.4, -0.1, 0.1, 0.4};

    /** One whose parent can't be turned, so it has the same properties as the original. PatternTests has the others. */
    private static Block ours(VariantShape shape) {
        return VariantRegistry.variants().stream().filter(v -> v.shape() == shape)
                .filter(v -> ((VariantBlock) v.block().get()).parent().defaultBlockState().getProperties().isEmpty()).findFirst().orElseThrow().block().get();
    }

    private static Block original(VariantShape shape) {
        return switch (shape) {
            case SLAB -> Blocks.STONE_SLAB;
            case STAIRS -> Blocks.STONE_STAIRS;
            case VERTICAL_SLAB -> BuiltInRegistries.BLOCK.getOptional(
                    ResourceLocation.fromNamespaceAndPath("quark", "stone_vertical_slab")).orElseThrow();
        };
    }

    @GameTest(template = "empty")
    public static void placeSlab(GameTestHelper helper) {
        comparePlacement(helper, VariantShape.SLAB);
    }

    @GameTest(template = "empty")
    public static void placeStairs(GameTestHelper helper) {
        comparePlacement(helper, VariantShape.STAIRS);
    }

    @GameTest(template = "empty")
    public static void placeVerticalSlab(GameTestHelper helper) {
        comparePlacement(helper, VariantShape.VERTICAL_SLAB);
    }

    /**
     * What the clicked block and the space in front of it hold before the click. If a number isn't
     * -1, it means that state of the tested block instead (both blocks list theirs in the same order).
     */
    private record Scene(BlockState clicked, BlockState front, int clickedOwn, int frontOwn) {}

    /** Clicks with both blocks in every scene: all sides, many points on each, and four viewing directions. */
    private static void comparePlacement(GameTestHelper helper, VariantShape shape) {
        Block ours = ours(shape), original = original(shape);
        BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        List<Scene> scenes = new ArrayList<>();
        scenes.add(new Scene(stone, air, -1, -1));
        scenes.add(new Scene(stone, Blocks.WATER.defaultBlockState(), -1, -1));
        scenes.add(new Scene(Blocks.OAK_STAIRS.defaultBlockState(), air, -1, -1)); // stairs form corners with other stairs
        for (int i = 0; i < ours.getStateDefinition().getPossibleStates().size(); i++) {
            scenes.add(new Scene(stone, air, i, -1));
            scenes.add(new Scene(stone, air, -1, i));
        }
        Problems problems = new Problems();
        Set<String> placed = new HashSet<>();
        for (Scene scene : scenes) {
            for (Direction face : Direction.values()) {
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    for (double depth : new double[] {0.5, 0}) { // the block's outer face, or a slab's face halfway in
                        for (double a : HITS) {
                            for (double b : HITS) {
                                List<String> our = click(helper, ours, scene, face, yaw, depth, a, b);
                                List<String> their = click(helper, original, scene, face, yaw, depth, a, b);
                                problems.check(our.equals(their), scene + " " + face + " yaw " + yaw + " at " + depth + "," + a + "," + b
                                        + ": ours " + our + ", original " + their);
                                if (scene.clickedOwn < 0 && scene.frontOwn < 0) placed.add(our.get(1));
                            }
                        }
                    }
                }
            }
        }
        // Guards the test itself: the clicks must really have placed blocks, dry and in water.
        problems.check(placed.stream().anyMatch(p -> p.startsWith("own") && p.contains("waterlogged=false")), "Nothing was placed");
        problems.check(placed.stream().anyMatch(p -> p.startsWith("own") && p.contains("waterlogged=true")), "Nothing was placed in water");
        problems.finish(helper);
    }

    /** Sets up the scene, clicks once, and describes what happened: both blocks, and how many items are left of 2. */
    private static List<String> click(GameTestHelper helper, Block block, Scene scene, Direction face, int yaw,
                                      double depth, double a, double b) {
        ServerLevel level = helper.getLevel();
        BlockPos clicked = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos front = clicked.relative(face);
        List<BlockState> own = block.getStateDefinition().getPossibleStates();
        level.setBlock(clicked, scene.clickedOwn < 0 ? scene.clicked : own.get(scene.clickedOwn), QUIETLY);
        level.setBlock(front, scene.frontOwn < 0 ? scene.front : own.get(scene.frontOwn), QUIETLY);

        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setYRot(yaw);
        Vec3 point = Vec3.atCenterOf(clicked).add(Vec3.atLowerCornerOf(face.getNormal()).scale(depth));
        point = switch (face.getAxis()) {
            case X -> point.add(0, a, b);
            case Y -> point.add(a, 0, b);
            case Z -> point.add(a, b, 0);
        };
        ItemStack stack = new ItemStack(block, 2);
        stack.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(point, face, clicked, false)));

        List<String> result = List.of(describe(level.getBlockState(clicked), block), describe(level.getBlockState(front), block),
                stack.getCount() + " left");
        level.setBlock(clicked, Blocks.AIR.defaultBlockState(), QUIETLY);
        level.setBlock(front, Blocks.AIR.defaultBlockState(), QUIETLY);
        return result;
    }

    /**
     * Clicking a wall, by a person: near its left or right edge a vertical slab becomes a fin on that
     * side, in the middle it lies flat against the wall. Height, viewing direction, sneaking and water
     * don't matter. A fake player (a Create deployer) always gets Quark's result, flat against the
     * wall, wherever its click lands. The expected sides are written out by hand.
     */
    @GameTest(template = "empty")
    public static void verticalSlabZones(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        Block ours = ours(VariantShape.VERTICAL_SLAB);
        BlockPos stone = helper.absolutePos(new BlockPos(2, 2, 2));
        Player person = helper.makeMockPlayer(GameType.SURVIVAL);
        FakePlayer machine = FakePlayerFactory.getMinecraft(level);
        int checks = 0;
        for (Player player : List.of(person, machine)) {
            boolean isPerson = player == person;
            for (Direction face : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
                BlockPos front = stone.relative(face);
                // On a north or south face "sideways" is east-west (x), on an east or west face north-south (z).
                boolean alongX = face.getAxis() == Direction.Axis.Z;
                // Fins start 3/16 (0.1875) from the middle: 0.15 must stay flat, 0.22 must make a fin.
                for (double sideways : new double[] {0, 0.15, -0.15, 0.22, -0.22, 0.3, -0.3, 0.45, -0.45}) {
                    // Type is the side the open face looks toward: a slab in the east half has type=west.
                    String expected = !isPerson ? face.getName()
                            : sideways > 0.2 ? (alongX ? "west" : "north")
                            : sideways < -0.2 ? (alongX ? "east" : "south")
                            : face.getName();
                    for (double height : new double[] {-0.4, 0, 0.4}) {
                        for (int yaw = 0; yaw < 360; yaw += 90) {
                            for (boolean sneaking : new boolean[] {false, true}) {
                                for (boolean water : new boolean[] {false, true}) {
                                    level.setBlock(stone, Blocks.STONE.defaultBlockState(), QUIETLY);
                                    level.setBlock(front, water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), QUIETLY);
                                    player.setYRot(yaw);
                                    player.setShiftKeyDown(sneaking);
                                    Vec3 point = Vec3.atCenterOf(stone).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5))
                                            .add(alongX ? sideways : 0, height, alongX ? 0 : sideways);
                                    ItemStack stack = new ItemStack(ours);
                                    stack.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(point, face, stone, false)));
                                    player.setShiftKeyDown(false);
                                    BlockState placed = level.getBlockState(front);
                                    String text = placed.toString();
                                    problems.check(placed.is(ours) && text.contains("type=" + expected) && text.contains("waterlogged=" + water),
                                            (isPerson ? "A person" : "A fake player") + " clicked " + face + " at " + sideways + " sideways, "
                                                    + height + " up, yaw " + yaw + (sneaking ? ", sneaking" : "") + ": " + text + ", not type=" + expected);
                                    checks++;
                                }
                            }
                        }
                    }
                }
            }
        }
        level.setBlock(stone, Blocks.AIR.defaultBlockState(), QUIETLY);
        problems.check(checks == 2 * 4 * 9 * 3 * 4 * 2 * 2, "Test setup: " + checks + " clicks");
        problems.finish(helper);
    }

    /**
     * Clicking the open face of a single vertical slab completes it, also near the face's edges,
     * where a click on a wall would make a fin. Checked for a person and a fake player.
     */
    @GameTest(template = "empty")
    public static void verticalSlabDoubling(GameTestHelper helper) {
        Problems problems = new Problems();
        ServerLevel level = helper.getLevel();
        Block ours = ours(VariantShape.VERTICAL_SLAB);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        Player person = helper.makeMockPlayer(GameType.SURVIVAL);
        FakePlayer machine = FakePlayerFactory.getMinecraft(level);
        int checks = 0;
        for (Player player : List.of(person, machine)) {
            for (Direction open : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
                BlockState single = ours.getStateDefinition().getPossibleStates().stream()
                        .filter(s -> s.toString().contains("type=" + open.getName() + ",") && s.toString().contains("waterlogged=false"))
                        .findFirst().orElseThrow();
                boolean alongX = open.getAxis() == Direction.Axis.Z;
                for (double sideways : new double[] {0, 0.15, -0.15, 0.3, -0.3, 0.45, -0.45}) {
                    for (double height : new double[] {-0.4, 0, 0.4}) {
                        level.setBlock(pos, single, QUIETLY);
                        // The open face is the middle of the block.
                        Vec3 point = Vec3.atCenterOf(pos).add(alongX ? sideways : 0, height, alongX ? 0 : sideways);
                        ItemStack stack = new ItemStack(ours);
                        stack.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(point, open, pos, false)));
                        BlockState both = level.getBlockState(pos);
                        problems.check(both.is(ours) && both.toString().contains("type=double"),
                                (player == person ? "A person" : "A fake player") + " clicked " + single + " at " + sideways
                                        + " sideways, " + height + " up: became " + both);
                        checks++;
                    }
                }
            }
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
        problems.check(checks == 2 * 4 * 7 * 3, "Test setup: " + checks + " clicks");
        problems.finish(helper);
    }

    /** The same text for our block and the original, if they're in the same state. */
    private static String describe(BlockState state, Block tested) {
        String text = state.toString();
        return state.is(tested) ? "own" + text.substring(text.indexOf('[')) : text;
    }

    /** Shape, rotating, mirroring, and adding water, for every state of every shape. */
    @GameTest(template = "empty")
    public static void states(GameTestHelper helper) {
        Problems problems = new Problems();
        EmptyBlockGetter nowhere = EmptyBlockGetter.INSTANCE;
        for (VariantShape shape : VariantShape.values()) {
            Block ours = ours(shape), original = original(shape);
            List<BlockState> ourStates = ours.getStateDefinition().getPossibleStates();
            List<BlockState> theirStates = original.getStateDefinition().getPossibleStates();
            problems.check(ourStates.size() == theirStates.size(), shape + " has a different number of states");
            for (int i = 0; i < Math.min(ourStates.size(), theirStates.size()); i++) {
                BlockState our = ourStates.get(i), their = theirStates.get(i);
                problems.check(describe(our, ours).equals(describe(their, original)), our + " is listed beside " + their);
                problems.check(our.getShape(nowhere, BlockPos.ZERO) == their.getShape(nowhere, BlockPos.ZERO)
                        && our.getCollisionShape(nowhere, BlockPos.ZERO) == their.getCollisionShape(nowhere, BlockPos.ZERO), "Different shape: " + our);
                for (Rotation rotation : Rotation.values()) {
                    problems.check(describe(our.rotate(rotation), ours).equals(describe(their.rotate(rotation), original)), our + " rotated " + rotation);
                }
                for (Mirror mirror : Mirror.values()) {
                    problems.check(describe(our.mirror(mirror), ours).equals(describe(their.mirror(mirror), original)), our + " mirrored " + mirror);
                }
                problems.check(takesWater(our) == takesWater(their), our + " takes water: " + takesWater(our));
                problems.check(our.getFluidState().equals(their.getFluidState()), "Different water in " + our);
            }
        }
        problems.finish(helper);
    }

    private static boolean takesWater(BlockState state) {
        return ((SimpleWaterloggedBlock) state.getBlock()).canPlaceLiquid(null, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, state, Fluids.WATER);
    }
}
