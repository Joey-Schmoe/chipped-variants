package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;

/**
 * What a variant remembers about its parent's pattern, besides its own shape:
 *  - which way the pattern points, if the parent can be turned (logs, glazed terracotta);
 *  - whether the cut faces of a log show bark instead of wood.
 *
 * Only variants of such parents get these properties, because every property multiplies the
 * number of block states. The three block classes share this code.
 *
 * These names are saved in worlds, so never change them once a build has been on the server.
 */
public final class PatternState {
    /**
     * For parents with an axis, such as logs. Not named "axis" like vanilla's, on purpose: Create
     * handles every block with vanilla's axis as a log, and then doesn't flip our slabs when a
     * contraption turns them upside down.
     */
    public static final EnumProperty<Direction.Axis> AXIS = EnumProperty.create("pattern_axis", Direction.Axis.class);

    /**
     * For parents that face one of four directions. Stairs have {@link #TURN} instead.
     */
    public static final DirectionProperty FACING = DirectionProperty.create("pattern_facing", Direction.Plane.HORIZONTAL);

    /**
     * For stairs of parents that face one of four directions: how many quarter turns to the right, seen
     * from above, the pattern is turned away from its normal direction. Normal (0) is opposite to the
     * stairs' own facing, as if the full block had been placed with the same click.
     *
     * Why not store the direction, like FACING: stairs placed before 1.1.0 stored nothing. They load with
     * the default, and 0 is how they always looked. A stored direction would turn most of them north.
     */
    public static final IntegerProperty TURN = IntegerProperty.create("pattern_turn", 0, 3);

    /** For variants of logs: do the cut faces show bark? */
    public static final BooleanProperty BARK = BooleanProperty.create("bark");

    /**
     * The parent of the block being constructed right now. Minecraft asks a block for its properties
     * from inside the base class's constructor, before our own fields exist, so they can't tell.
     */
    private static final ThreadLocal<Block> CONSTRUCTING = new ThreadLocal<>();

    private PatternState() {}

    // ---- While a block is being constructed, in this order ----

    /** Call this inside super(...), so it runs before the base class's constructor. Returns the properties unchanged. */
    static BlockBehaviour.Properties begin(Block parent, BlockBehaviour.Properties properties) {
        CONSTRUCTING.set(parent);
        return properties;
    }

    /** Call this from createBlockStateDefinition. */
    static void addProperties(StateDefinition.Builder<Block, BlockState> builder, VariantShape shape) {
        Block parent = CONSTRUCTING.get();
        if (parent == null) throw new IllegalStateException("PatternState.begin wasn't called before the block was constructed");
        BlockState parentState = parent.defaultBlockState();
        if (parentState.hasProperty(BlockStateProperties.AXIS)) builder.add(AXIS);
        if (parentState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) builder.add(shape == VariantShape.STAIRS ? TURN : FACING);
        if (isCutLog(parent)) builder.add(BARK);
    }

    /**
     * Call this after super(...). Returns the block's default state: pattern as on the parent's default,
     * and wood on cut faces. Left alone, Minecraft would pick a lying log that shows bark.
     */
    static BlockState finish(Block parent, BlockState state) {
        CONSTRUCTING.remove();
        BlockState parentState = parent.defaultBlockState();
        if (state.hasProperty(AXIS)) state = state.setValue(AXIS, parentState.getValue(BlockStateProperties.AXIS));
        if (state.hasProperty(FACING)) state = state.setValue(FACING, parentState.getValue(BlockStateProperties.HORIZONTAL_FACING));
        if (state.hasProperty(TURN)) state = state.setValue(TURN, 0);
        if (state.hasProperty(BARK)) state = state.setValue(BARK, false);
        return state;
    }

    /**
     * Logs with bark outside and wood inside. Not the patterns made of bundled sticks, which look
     * the same inside, and not mushroom stems.
     */
    public static boolean isCutLog(Block parent) {
        String name = BuiltInRegistries.BLOCK.getKey(parent).getPath();
        return (name.endsWith("_log") || name.endsWith("_stem")) && !name.endsWith("mushroom_stem") && !name.contains("stripped")
                && !name.startsWith("bundled_") && !name.startsWith("firewood_") && !name.startsWith("mixed_");
    }

    /**
     * nailed_dark_oak_log and dark_oak_log -> minecraft:stripped_dark_oak_log. Tries the longest name
     * first, starting with the whole one, so dark oak isn't taken for oak.
     */
    public static Block strippedLog(Block cutLog) {
        // The extra _ makes a plain name look like a pattern's, with an empty pattern word in front.
        String name = "_" + BuiltInRegistries.BLOCK.getKey(cutLog).getPath();
        for (int i = 0; i >= 0; i = name.indexOf('_', i + 1)) {
            var stripped = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.withDefaultNamespace("stripped" + name.substring(i)));
            if (stripped.isPresent()) return stripped.get();
        }
        throw new IllegalStateException("No stripped log found for " + cutLog);
    }

    // ---- For finished blocks ----

    /** The parent's state whose pattern points the same way as this variant's. */
    public static BlockState parentState(Block parent, BlockState variant) {
        BlockState state = parent.defaultBlockState();
        if (variant.hasProperty(AXIS)) return state.setValue(BlockStateProperties.AXIS, variant.getValue(AXIS));
        if (variant.hasProperty(FACING)) return state.setValue(BlockStateProperties.HORIZONTAL_FACING, variant.getValue(FACING));
        if (variant.hasProperty(TURN)) {
            Direction direction = variant.getValue(StairBlock.FACING).getOpposite();
            for (int turn = variant.getValue(TURN); turn > 0; turn--) direction = direction.getClockWise();
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
        }
        return state;
    }

    /**
     * The block whose color this variant has on a map. Maps look from above, so it's usually the parent.
     * But a lying log's bottom slab is cut open on top, and shows the wood inside.
     */
    public static BlockState seenFromAbove(Block parent, BlockState variant) {
        BlockState state = parentState(parent, variant);
        boolean woodOnTop = variant.hasProperty(BARK) && !variant.getValue(BARK) && variant.getValue(AXIS) != Direction.Axis.Y
                && variant.hasProperty(SlabBlock.TYPE) && variant.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
        return woodOnTop ? strippedLog(parent).defaultBlockState().setValue(BlockStateProperties.AXIS, variant.getValue(AXIS)) : state;
    }

    /**
     * Points the pattern when a variant is placed. The shape is already decided.
     *  - Normal click: the way the full block would point with the same click.
     *  - Sneaking, for parents with an axis: the grain runs lengthwise, see {@link #lengthwise}.
     *  - Sneaking, for stairs of parents that face a direction: where you click turns the pattern, see {@link #turn}.
     *    Slabs don't need it: their shape doesn't depend on where the player looks.
     * Cut logs always show wood: placing never sets bark (docs/placement-design.md).
     */
    @Nullable
    static BlockState place(@Nullable BlockState placed, BlockPlaceContext context) {
        if (placed == null) return null;
        BlockPos pos = context.getClickedPos();
        // The second half of a double slab. The first half decides.
        if (context.getLevel().getBlockState(pos).is(placed.getBlock())) return placed;
        if (placed.hasProperty(AXIS)) {
            placed = placed.setValue(AXIS, context.isSecondaryUseActive() ? lengthwise(placed, context) : context.getClickedFace().getAxis());
        }
        if (placed.hasProperty(BARK)) placed = placed.setValue(BARK, false);
        if (placed.hasProperty(FACING)) placed = placed.setValue(FACING, context.getHorizontalDirection().getOpposite());
        if (placed.hasProperty(TURN)) placed = placed.setValue(TURN, context.isSecondaryUseActive() ? turn(context) : 0);
        return placed;
    }

    /**
     * Stairs placed while sneaking: near the left or right edge of the clicked face the pattern looks to
     * that side, and in the middle away from the player. Together with a normal click, which makes it look
     * toward the player, that's all four directions. The zones are as wide as those of vertical slabs.
     */
    private static int turn(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        // The player's right: on a wall as seen when facing the wall, on a floor or ceiling the way they look.
        Direction ahead = face.getAxis().isHorizontal() ? face.getOpposite() : context.getHorizontalDirection();
        Direction right = ahead.getClockWise();
        Vec3 offset = context.getClickLocation().subtract(Vec3.atCenterOf(context.getClickedPos()));
        double distance = offset.get(right.getAxis()) * right.getAxisDirection().getStep();
        // Normally the pattern looks toward the player. Turned right once, seen from above, it looks to their left.
        if (distance <= -WallZones.FIN_FROM) return 1;
        if (distance >= WallZones.FIN_FROM) return 3;
        return 2;
    }

    /**
     * The grain of a piece placed while sneaking: horizontal, along the piece's length.
     *  - Vertical slab: along its open face. Flat against a wall that's along the wall; for a fin it's
     *    out of the wall, the same as a normal click.
     *  - Stairs: along the step.
     *  - Flat slab: it has no length, so left to right as the player sees it.
     */
    private static Direction.Axis lengthwise(BlockState placed, BlockPlaceContext context) {
        if (placed.hasProperty(StairBlock.FACING)) return placed.getValue(StairBlock.FACING).getClockWise().getAxis();
        if (placed.hasProperty(VerticalSlabBlock.TYPE)) {
            Direction open = placed.getValue(VerticalSlabBlock.TYPE).direction;
            if (open != null) return open.getClockWise().getAxis();
        }
        return context.getHorizontalDirection().getClockWise().getAxis();
    }

    /** Turns only the pattern. The block classes turn the shape. */
    static BlockState rotate(BlockState state, Rotation rotation) {
        if (state.hasProperty(AXIS) && (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90)) {
            state = state.setValue(AXIS, switch (state.getValue(AXIS)) {
                case X -> Direction.Axis.Z;
                case Y -> Direction.Axis.Y;
                case Z -> Direction.Axis.X;
            });
        }
        if (state.hasProperty(FACING)) state = state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        return state;
    }

    /**
     * Mirrors only the pattern. An axis looks the same in a mirror. A turn counts from the stairs' own
     * direction, so turning the stairs doesn't change it, but in a mirror right becomes left.
     */
    static BlockState mirror(BlockState state, Mirror mirror) {
        if (state.hasProperty(TURN) && mirror != Mirror.NONE) return state.setValue(TURN, (4 - state.getValue(TURN)) % 4);
        return state.hasProperty(FACING) ? state.setValue(FACING, mirror.mirror(state.getValue(FACING))) : state;
    }
}
