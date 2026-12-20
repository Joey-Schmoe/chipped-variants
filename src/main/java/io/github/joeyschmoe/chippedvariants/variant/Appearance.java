package io.github.joeyschmoe.chippedvariants.variant;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Answers NeoForge's question "which block do you look like, seen from here?" for variants.
 * Athena asks it about a block and its neighbors, and connects textures if the answers match.
 *
 * We answer with the parent block where our face lines up with the neighbor's, and with air
 * where it doesn't. Athena never connects to air.
 *
 * This is common code: it must not use client classes or Athena.
 */
final class Appearance {
    /**
     * What the rules need to know about a shape, with one array entry per direction.
     *
     * @param full  does the shape cover the whole side of the block?
     * @param depth how far the shape reaches toward that side: 1 = all the way, 0.5 = a bottom slab's top
     */
    private record Faces(boolean[] full, double[] depth) {}

    /** Kept per shape object, which all slabs and stairs share, and not per block state (there are ~680,000). */
    private static final Map<VoxelShape, Faces> FACES = new ConcurrentHashMap<>();

    private Appearance() {}

    /**
     * @param side     the face being asked about
     * @param queryPos the block that wants to know, or null if the caller didn't say
     */
    static BlockState of(Block parent, BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side,
                         @Nullable BlockPos queryPos) {
        BlockState parentState = PatternState.parentState(parent, state);
        if (queryPos == null) return parentState;
        Faces faces = facesOf(state);
        BlockPos offset = queryPos.subtract(pos);

        if (offset.get(side.getAxis()) != 0) {
            // The other block is in front of this face. Athena asks this to skip faces hidden between
            // two matching blocks, so only a face that covers the whole side may match.
            // Pillars are different: Athena never skips their faces, and uses this answer to read
            // the pillar's axis. Air has no axis, and would give the top the side texture.
            boolean matches = faces.full[side.ordinal()] || parentState.hasProperty(BlockStateProperties.AXIS);
            return matches ? parentState : Blocks.AIR.defaultBlockState();
        }

        // The other block is beside this face. Textures connect if both faces are at the same depth
        // and both shapes reach the edge between them.
        BlockState other = level.getBlockState(queryPos);
        Faces otherFaces = other.getBlock() instanceof VariantBlock ? facesOf(other) : null;
        boolean connects = faces.depth[side.ordinal()] == depth(otherFaces, side);
        for (Direction toward : Direction.values()) {
            if (offset.get(toward.getAxis()) == toward.getAxisDirection().getStep()) {
                connects &= faces.depth[toward.ordinal()] == 1 && depth(otherFaces, toward.getOpposite()) == 1;
            }
        }
        return connects ? parentState : Blocks.AIR.defaultBlockState();
    }

    /** Any block that isn't a variant (null) counts as a full cube. */
    private static double depth(@Nullable Faces faces, Direction side) {
        return faces == null ? 1 : faces.depth[side.ordinal()];
    }

    private static Faces facesOf(BlockState state) {
        return FACES.computeIfAbsent(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), Appearance::measure);
    }

    private static Faces measure(VoxelShape shape) {
        Faces faces = new Faces(new boolean[6], new double[6]);
        for (Direction side : Direction.values()) {
            faces.full[side.ordinal()] = Block.isFaceFull(shape, side);
            faces.depth[side.ordinal()] = side.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? shape.max(side.getAxis()) : 1 - shape.min(side.getAxis());
        }
        return faces;
    }
}
