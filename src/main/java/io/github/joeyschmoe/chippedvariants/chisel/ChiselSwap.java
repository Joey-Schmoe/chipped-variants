package io.github.joeyschmoe.chippedvariants.chisel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/** Works out what a block becomes when its pattern changes or turns. It changes nothing itself. */
final class ChiselSwap {
    /**
     * Everything a selected block has stored so far, such as its direction. Plain patterns have no direction,
     * so without this, a lying log would stand up again after trying a plain pattern.
     */
    static final class Memory {
        private final Map<Property<?>, Comparable<?>> values = new HashMap<>();
    }

    /** The properties that say where a pattern points. A block has at most one of them. */
    private static final List<Property<?>> PATTERN_DIRECTIONS = List.of(PatternState.AXIS, PatternState.FACING);
    /** The same on full blocks. On stairs, "facing" is the shape's direction, so it only counts for full blocks. */
    private static final List<Property<?>> FULL_BLOCK_DIRECTIONS = List.of(BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_FACING);

    private ChiselSwap() {}

    /**
     * The same block with another pattern. It keeps everything the new block can store: slab type, stair
     * direction, water, and the pattern's direction, also one it had earlier.
     *
     * @param facing for a pattern that faces a direction, when there's nothing to remember
     */
    static BlockState swap(BlockState old, Block pattern, Memory memory, Direction facing) {
        memory.values.putAll(old.getValues());
        BlockState state = pattern.defaultBlockState();
        Property<?> direction = directionOf(state);
        if (direction == PatternState.FACING || direction == BlockStateProperties.HORIZONTAL_FACING) state = with(state, direction, facing);
        for (Map.Entry<Property<?>, Comparable<?>> entry : memory.values.entrySet()) state = with(state, entry.getKey(), entry.getValue());
        return state;
    }

    /** The same block with its pattern turned to the next direction. Unchanged if the pattern can't turn. */
    static BlockState turn(BlockState state) {
        Property<?> direction = directionOf(state);
        return direction == null ? state : state.cycle(direction);
    }

    /** Points the pattern the same way as in the other state, which must be of the same block. */
    static BlockState pointLike(BlockState state, BlockState other) {
        Property<?> direction = directionOf(state);
        return direction == null ? state : with(state, direction, other.getValue(direction));
    }

    @Nullable
    private static Property<?> directionOf(BlockState state) {
        for (Property<?> property : PatternGroups.shapeOf(state.getBlock()) == null ? FULL_BLOCK_DIRECTIONS : PATTERN_DIRECTIONS) {
            if (state.hasProperty(property)) return property;
        }
        return null;
    }

    /** Sets a value whose type the compiler doesn't know. Does nothing if the block doesn't have the property. */
    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, Comparable<?> value) {
        return state.trySetValue(property, (T) value);
    }
}
