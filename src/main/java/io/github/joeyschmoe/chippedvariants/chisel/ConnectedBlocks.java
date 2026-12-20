package io.github.joeyschmoe.chippedvariants.chisel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * The blocks that hang together with the one aimed at: touching face to face, and the same block.
 * Every pattern and shape is a block of its own, so that means "same pattern, same shape". Direction
 * doesn't matter, and neither does bottom, top or double.
 *
 * @param positions the aimed block first, then the others, nearest first
 * @param limitReached true if there are more connected blocks than the limit allows
 */
public record ConnectedBlocks(List<BlockPos> positions, boolean limitReached) {
    public static final int LIMIT = 256;

    /** Used by the server, and by the client for the outline. Both get the same blocks in the same order. */
    public static ConnectedBlocks find(Level level, BlockPos start) {
        start = start.immutable();
        Block block = level.getBlockState(start).getBlock();
        // Always continue from the nearest block found so far, so a big wall gives a round area. Blocks at the
        // same distance need a fixed order too, or client and server could stop at different ones.
        PriorityQueue<BlockPos> next = new PriorityQueue<>(
                Comparator.<BlockPos>comparingDouble(start::distSqr).thenComparing(Comparator.naturalOrder()));
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> found = new ArrayList<>();
        next.add(start);
        seen.add(start);
        while (!next.isEmpty()) {
            if (found.size() == LIMIT) return new ConnectedBlocks(List.copyOf(found), true);
            BlockPos pos = next.remove();
            found.add(pos);
            for (Direction side : Direction.values()) {
                BlockPos neighbor = pos.relative(side);
                // Asking a server about a block in an unloaded chunk would load that chunk, so check first.
                if (seen.add(neighbor) && level.isLoaded(neighbor) && level.getBlockState(neighbor).is(block)) {
                    next.add(neighbor);
                }
            }
        }
        return new ConnectedBlocks(List.copyOf(found), false);
    }
}
