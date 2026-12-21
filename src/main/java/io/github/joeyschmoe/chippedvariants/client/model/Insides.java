package io.github.joeyschmoe.chippedvariants.client.model;

import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

/**
 * What you see where a block was cut: a slab's top, a stair's step. Most blocks look the same inside
 * as outside, so the cut shows the parent's own texture. Logs and mushrooms don't. For those, the cut
 * faces come from a vanilla block that looks like the inside: the stripped log, or a mushroom block
 * without its skin.
 */
public final class Insides {
    private Insides() {}

    /** The vanilla block that looks like this parent's inside, or null if it looks the same as outside. */
    @Nullable
    public static BlockState of(Block parent) {
        String name = BuiltInRegistries.BLOCK.getKey(parent).getPath();
        if (PatternState.isCutLog(parent)) return PatternState.strippedLog(parent).defaultBlockState();
        if (name.endsWith("brown_mushroom_block") || name.endsWith("red_mushroom_block")) {
            // Every side of a vanilla mushroom block can show skin or flesh. Both kinds have the same flesh.
            return Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState()
                    .setValue(HugeMushroomBlock.NORTH, false).setValue(HugeMushroomBlock.EAST, false)
                    .setValue(HugeMushroomBlock.SOUTH, false).setValue(HugeMushroomBlock.WEST, false)
                    .setValue(HugeMushroomBlock.UP, false).setValue(HugeMushroomBlock.DOWN, false);
        }
        return null;
    }

    /**
     * The block to draw on a cut face, or null for the parent itself.
     *
     * @param inside      the answer of {@link #of}
     * @param variant     the variant being drawn, or null for an item
     * @param parentState the parent's state that points the same way
     * @param side        the side the cut face looks toward
     */
    @Nullable
    public static BlockState onCut(@Nullable BlockState inside, @Nullable BlockState variant, BlockState parentState, Direction side) {
        if (inside == null || !inside.hasProperty(BlockStateProperties.AXIS)) return inside;
        if (variant != null && variant.getValue(PatternState.BARK)) return null;
        Direction.Axis grain = parentState.getValue(BlockStateProperties.AXIS);
        // A cut across the grain shows rings. The parent's own ends already have them.
        return side.getAxis() == grain ? null : inside.setValue(BlockStateProperties.AXIS, grain);
    }
}
