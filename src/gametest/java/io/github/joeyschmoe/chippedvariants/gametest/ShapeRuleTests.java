package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock.VerticalSlabType;

/**
 * The rules behind connected textures and hidden faces. They decide what players see, but they
 * run in common code, so a server can test them. What's drawn on screen still needs a look in game.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShapeRuleTests {
    private static Block block(String path) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("chipped", path)).orElseThrow();
    }

    private static Block variant(Block parent, VariantShape shape) {
        return BuiltInRegistries.BLOCK.getOptional(shape.idFor(BuiltInRegistries.BLOCK.getKey(parent))).orElseThrow();
    }

    /** The first block with variants that fits. */
    private static Block parent(Predicate<Block> wanted) {
        return BuiltInRegistries.BLOCK.stream()
                .filter(b -> b instanceof VariantBlock).map(b -> ((VariantBlock) b).parent())
                .filter(wanted).findFirst().orElseThrow();
    }

    // ---- Connected textures ----

    /**
     * Which faces may connect, worked out by hand from how the shapes look. "Connects" means
     * the block answers with its parent, and "doesn't" means it answers with air.
     */
    @GameTest(template = "empty")
    public static void connections(GameTestHelper helper) {
        Problems problems = new Problems();
        Connections c = new Connections(helper, problems);
        Block parent = block("angry_stone");
        BlockState full = parent.defaultBlockState();
        BlockState bottom = slab(parent, SlabType.BOTTOM), top = slab(parent, SlabType.TOP), both = slab(parent, SlabType.DOUBLE);
        // Quark's "north" is the side the open face looks toward: this slab fills the south half.
        BlockState openNorth = vertical(parent, VerticalSlabType.NORTH), openSouth = vertical(parent, VerticalSlabType.SOUTH);
        // Vanilla stairs facing north: full height in the north half, the step in the south half.
        BlockState stairs = variant(parent, VariantShape.STAIRS).defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);

        // A neighbor in front of the face. "Connects" hides the face, so a visible one must never connect.
        c.check("slab top, block above", bottom, full, 0, 1, 0, Direction.UP, false);
        c.check("slab top, same slab above", bottom, bottom, 0, 1, 0, Direction.UP, false);
        c.check("slab underside, block below", bottom, full, 0, -1, 0, Direction.DOWN, true);
        c.check("slab end, block beside", bottom, full, 1, 0, 0, Direction.EAST, false);
        c.check("slab end, top slab beside", bottom, top, 1, 0, 0, Direction.EAST, false);
        c.check("top slab's underside, block below", top, full, 0, -1, 0, Direction.DOWN, false);
        c.check("top slab's top, block above", top, full, 0, 1, 0, Direction.UP, true);
        c.check("double slab, block above", both, full, 0, 1, 0, Direction.UP, true);
        c.check("double slab, block beside", both, full, 1, 0, 0, Direction.EAST, true);
        c.check("stairs' back, block behind", stairs, full, 0, 0, -1, Direction.NORTH, true);
        c.check("stairs' front, block in front", stairs, full, 0, 0, 1, Direction.SOUTH, false);
        c.check("stairs' top, block above", stairs, full, 0, 1, 0, Direction.UP, false);
        c.check("stairs' underside, block below", stairs, full, 0, -1, 0, Direction.DOWN, true);
        c.check("stairs' side, block beside", stairs, full, 1, 0, 0, Direction.EAST, false);
        c.check("vertical slab's back, block behind", openNorth, full, 0, 0, 1, Direction.SOUTH, true);
        c.check("vertical slab's open face, block in front", openNorth, full, 0, 0, -1, Direction.NORTH, false);

        // A neighbor beside the face.
        c.check("slab tops side by side", bottom, bottom, 1, 0, 0, Direction.UP, true);
        c.check("slab tops diagonally", bottom, bottom, 1, 0, 1, Direction.UP, true);
        c.check("slab sides side by side", bottom, bottom, 1, 0, 0, Direction.NORTH, true);
        c.check("slab top beside a block's top", bottom, full, 1, 0, 0, Direction.UP, false);
        c.check("slab side beside a block's side", bottom, full, 1, 0, 0, Direction.NORTH, true);
        c.check("slab top beside a top slab's top", bottom, top, 1, 0, 0, Direction.UP, false);
        c.check("slab underside beside a top slab's", bottom, top, 1, 0, 0, Direction.DOWN, false);
        c.check("slab side, block above", bottom, full, 0, 1, 0, Direction.NORTH, false);
        c.check("slab side, block below", bottom, full, 0, -1, 0, Direction.NORTH, true);
        c.check("slab side, bottom slab below", bottom, bottom, 0, -1, 0, Direction.NORTH, false);
        c.check("slab side, block diagonally above", bottom, full, 1, 1, 0, Direction.NORTH, false);
        c.check("slab side, block diagonally below", bottom, full, 1, -1, 0, Direction.NORTH, true);
        c.check("double slab's top beside a block's", both, full, 1, 0, 0, Direction.UP, true);
        c.check("double slab's top beside a slab's", both, bottom, 1, 0, 0, Direction.UP, false);
        c.check("stairs' back beside a block", stairs, full, 1, 0, 0, Direction.NORTH, true);
        c.check("vertical slabs' open faces side by side", openNorth, openNorth, 1, 0, 0, Direction.NORTH, true);
        c.check("vertical slabs' open faces stacked", openNorth, openNorth, 0, 1, 0, Direction.NORTH, true);
        c.check("vertical slab's open face beside a block", openNorth, full, 1, 0, 0, Direction.NORTH, false);
        c.check("vertical slab's back beside a block", openNorth, full, 1, 0, 0, Direction.SOUTH, true);
        c.check("opposite vertical slabs, open face", openNorth, openSouth, 1, 0, 0, Direction.NORTH, false);
        c.check("opposite vertical slabs, back", openNorth, openSouth, 1, 0, 0, Direction.SOUTH, false);

        // Pillars always answer for the face in front, because Athena reads their axis from it.
        Block pillar = parent(b -> b.getClass() == RotatedPillarBlock.class);
        c.check("pillar slab's top, block above", slab(pillar, SlabType.BOTTOM), pillar.defaultBlockState(), 0, 1, 0, Direction.UP, true);

        BlockState general = bottom.getAppearance(helper.getLevel(), helper.absolutePos(BlockPos.ZERO), Direction.UP, null, null);
        problems.check(general == full, "Without a neighbor, a slab should look like its parent, not " + general);
        problems.finish(helper);
    }

    private record Connections(GameTestHelper helper, Problems problems) {
        void check(String name, BlockState state, BlockState neighbor, int x, int y, int z, Direction side, boolean connects) {
            ServerLevel level = helper.getLevel();
            BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
            BlockPos other = pos.offset(x, y, z);
            int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // don't let the blocks react to each other
            level.setBlock(pos, state, quietly);
            level.setBlock(other, neighbor, quietly);
            BlockState answer = state.getAppearance(level, pos, side, neighbor, other);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), quietly);
            level.setBlock(other, Blocks.AIR.defaultBlockState(), quietly);
            BlockState expected = connects ? ((VariantBlock) state.getBlock()).parent().defaultBlockState() : Blocks.AIR.defaultBlockState();
            problems.check(answer == expected, name + ": " + answer + ", expected " + expected);
        }
    }

    private static BlockState slab(Block parent, SlabType type) {
        return variant(parent, VariantShape.SLAB).defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    private static BlockState vertical(Block parent, VerticalSlabType type) {
        return variant(parent, VariantShape.VERTICAL_SLAB).defaultBlockState().setValue(VerticalSlabBlock.TYPE, type);
    }

    // ---- Hidden faces ----

    /**
     * Asks the game whether to draw the face between two blocks, for every pair of states of a
     * stone, two ice and two glass parents and their variants.
     *
     * A face may only disappear if the neighbor covers all of it, or players see a hole. It should
     * disappear if it's covered by something solid, or by the same glass. Vanilla's ice hides its
     * own faces like glass, but Chipped's patterned ice doesn't, so variants must do the same.
     *
     * One exception: a full block of glass loses its whole face to a variant that covers only a part.
     * The variant's model draws the rest. This test can't see that: docs/drawing-checks/TempGlassCheck.
     */
    @GameTest(template = "empty")
    public static void hiddenFaces(GameTestHelper helper) {
        Problems problems = new Problems();
        Block glass = parent(b -> b instanceof TransparentBlock);
        Block otherGlass = parent(b -> b instanceof TransparentBlock && b != glass);
        Block plainIce = parent(b -> b == Blocks.ICE);
        Block ice = parent(b -> b != plainIce && b.defaultBlockState().is(BlockTags.ICE) && !b.defaultBlockState().canOcclude());
        Block stone = block("angry_stone");

        Map<BlockState, Block> states = new HashMap<>(); // each state and its parent
        for (Block parent : List.of(stone, ice, plainIce, glass, otherGlass)) {
            states.put(parent.defaultBlockState(), parent);
            for (VariantShape shape : VariantShape.values()) {
                for (BlockState state : variant(parent, shape).getStateDefinition().getPossibleStates()) {
                    if (!state.getValue(BlockStateProperties.WATERLOGGED)) states.put(state, parent);
                }
            }
        }
        Map<BlockState, int[]> quarters = new HashMap<>();
        states.keySet().forEach(state -> quarters.put(state, quarters(state)));

        int hidden = 0;
        for (BlockState state : states.keySet()) {
            for (BlockState neighbor : states.keySet()) {
                OneBlockEverywhere world = new OneBlockEverywhere(neighbor);
                for (Direction side : Direction.values()) {
                    int face = quarters.get(state)[side.ordinal()];
                    if (face == 0) continue; // nothing to draw on this side
                    boolean covered = (face & ~quarters.get(neighbor)[side.getOpposite().ordinal()]) == 0;
                    Block parent = states.get(state), neighborParent = states.get(neighbor);
                    boolean sameGlass = parent == neighborParent && (parent == glass || parent == otherGlass || parent == plainIce);
                    boolean touched = (face & quarters.get(neighbor)[side.getOpposite().ordinal()]) != 0;
                    boolean drawnByVariant = sameGlass && touched && state.getBlock() == parent && neighbor.getBlock() != parent;
                    boolean expected = covered && (neighborParent == stone || sameGlass) || drawnByVariant;
                    boolean actual = !Block.shouldRenderFace(state, world, BlockPos.ZERO, side, BlockPos.ZERO.relative(side));
                    problems.check(actual == expected, side + " face of " + state + " beside " + neighbor + " hidden: " + actual);
                    if (expected) hidden++;
                }
            }
        }
        problems.check(hidden > 1000, "Test setup: only " + hidden + " faces were expected to be hidden");
        problems.finish(helper);
    }

    /** For each side, which of the face's four quarters the shape touches, one bit each. */
    private static int[] quarters(BlockState state) {
        List<AABB> boxes = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
        int[] result = new int[6];
        for (Direction side : Direction.values()) {
            double edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0.999 : 0.001;
            for (int quarter = 0; quarter < 4; quarter++) {
                double a = (quarter & 1) == 0 ? 0.25 : 0.75, b = (quarter & 2) == 0 ? 0.25 : 0.75;
                boolean touches = switch (side.getAxis()) {
                    case X -> contains(boxes, edge, a, b);
                    case Y -> contains(boxes, a, edge, b);
                    case Z -> contains(boxes, a, b, edge);
                };
                if (touches) result[side.ordinal()] |= 1 << quarter;
            }
        }
        return result;
    }

    private static boolean contains(List<AABB> boxes, double x, double y, double z) {
        return boxes.stream().anyMatch(box -> box.contains(x, y, z));
    }

    /** A pretend world with the same block at every position. */
    private record OneBlockEverywhere(BlockState state) implements BlockGetter {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return state;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return state.getFluidState();
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public int getMinBuildHeight() {
            return 0;
        }
    }
}
