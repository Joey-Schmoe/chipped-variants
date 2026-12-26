package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.neoforge.common.enums.BubbleColumnDirection;
import org.jetbrains.annotations.Nullable;

/**
 * What a variant does, as opposed to how it looks: it behaves like the full block it's made from.
 * A magma slab hurts because magma does. A slab of Chipped's patterned magma doesn't, because
 * Chipped's full block doesn't either. The code only asks the parent, so there's no list of
 * special blocks. Reasons, and what's left out: docs/plain-variants-design.md.
 *
 * The three block classes pass simple questions on to the parent themselves. This class has the
 * ones that need more than that.
 */
final class ParentBehavior {
    /** The same delay as vanilla's magma and soul sand. */
    private static final int BUBBLE_DELAY = 20;

    private ParentBehavior() {}

    /** Magma pulls down, soul sand pushes up. Asked with the parent's state, because NeoForge checks for those two blocks. */
    static BubbleColumnDirection bubbles(Block parent) {
        return parent.defaultBlockState().getBubbleColumnDirection();
    }

    /** Call when a variant is placed: soon looks for water above it. */
    static void scheduleBubbles(Block variant, Block parent, LevelAccessor level, BlockPos pos) {
        if (bubbles(parent) != BubbleColumnDirection.NONE) level.scheduleTick(pos, variant, BUBBLE_DELAY);
    }

    /** Call when a neighbor changes: the same, if water appeared above. */
    static void scheduleBubbles(Block variant, Block parent, LevelAccessor level, BlockPos pos, Direction side, BlockState neighbor) {
        if (side == Direction.UP && neighbor.is(Blocks.WATER)) scheduleBubbles(variant, parent, level, pos);
    }

    /** Turns the water above into a bubble column. It starts in the block above, also over a bottom slab. */
    static void makeBubbles(Block parent, BlockState variant, ServerLevel level, BlockPos pos) {
        if (bubbles(parent) != BubbleColumnDirection.NONE) BubbleColumnBlock.updateColumn(level, pos.above(), variant);
    }

    /** Mobs walk around magma. Null means "decide by shape", as for any other block. */
    @Nullable
    static PathType pathType(Block parent) {
        return NodeEvaluator.isBurningBlock(parent.defaultBlockState()) ? PathType.DAMAGE_FIRE : null;
    }

    /** Like vanilla's own slabs and stairs, waterlogged pieces don't burn. The parent can't know about the water. */
    static boolean isWet(BlockState variant) {
        return variant.getValue(BlockStateProperties.WATERLOGGED);
    }
}
