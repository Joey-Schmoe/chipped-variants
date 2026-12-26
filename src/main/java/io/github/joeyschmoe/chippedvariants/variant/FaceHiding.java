package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Hides the faces between touching glass variants, as vanilla does between two glass blocks.
 *
 * Normally a block hides its neighbor's face only if you can't see through it. Glass has an
 * extra rule: two of the same glass hide the faces between them, so a glass wall looks like
 * one pane. That rule only knows full blocks; this one also looks at the shapes.
 *
 * The game can only hide a face completely or not at all. If the neighbor covers just a part (a slab
 * beside a full block), the covered part is cut away by our model instead: see VariantBakedModel.
 */
public final class FaceHiding {
    private FaceHiding() {}

    /**
     * Should this block's face on this side be hidden by the neighbor there? Only if both come
     * from the same parent, that parent hides faces between two of itself (glass does, stone
     * doesn't), and the neighbor covers all of our face. A bottom slab beside a top slab
     * covers nothing, so both faces stay.
     */
    static boolean isHidden(BlockState state, BlockState neighbor, Direction side) {
        if (!isSameGlass(state, neighbor, side)) return false;
        // ONLY_FIRST = the part of the first shape that the second doesn't cover.
        return !Shapes.joinIsNotEmpty(face(state, side), face(neighbor, side.getOpposite()), BooleanOp.ONLY_FIRST);
    }

    /**
     * Should the game hide the whole face of a full block beside this variant? Also if the variant covers
     * only a part of it: we can't cut another block's face, so our model draws the uncovered part for it.
     */
    static boolean hidesFaceOf(BlockState neighbor, BlockState variant, Direction neighborSide) {
        if (isHidden(neighbor, variant, neighborSide)) return true;
        return isFullBlock(neighbor) && isSameGlass(neighbor, variant, neighborSide)
                && Shapes.joinIsNotEmpty(face(neighbor, neighborSide), face(variant, neighborSide.getOpposite()), BooleanOp.AND);
    }

    /** Do both come from the same parent, and does that parent hide faces between two of itself? */
    public static boolean isSameGlass(BlockState state, BlockState neighbor, Direction side) {
        Block parent = parentOf(state);
        if (parent != parentOf(neighbor)) return false;
        BlockState parentState = parent.defaultBlockState();
        return parentState.skipRendering(parentState, side);
    }

    /** Of two blocks of the same glass: is this one the parent itself, and not a variant? */
    public static boolean isFullBlock(BlockState state) {
        return !(state.getBlock() instanceof VariantBlock);
    }

    private static Block parentOf(BlockState state) {
        return state.getBlock() instanceof VariantBlock variant ? variant.parent() : state.getBlock();
    }

    /** The part of a side that the block's shape touches. */
    private static VoxelShape face(BlockState state, Direction side) {
        return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).getFaceShape(side);
    }
}
