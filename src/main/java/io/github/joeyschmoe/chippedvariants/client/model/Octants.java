package io.github.joeyschmoe.chippedvariants.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Describes a block shape as eight "octants": the 0.5 x 0.5 x 0.5 cubes you get by
 * cutting a block in half along x, y and z. Every variant is a set of filled octants.
 *
 * A set is stored in one int, one bit per octant (a "bit mask"). The octant at
 * (x, y, z), each 0 for the low half or 1 for the high half, is bit number x + 2y + 4z.
 */
final class Octants {
    /** A rectangle on a block face, in block units (0 to 1), along the face's two axes. */
    record Rect(float minA, float minB, float maxA, float maxB) {}

    /**
     * The same few VoxelShape objects are shared by every vanilla slab and stair, so this
     * holds a few dozen entries, not one per block state (there are about 680,000 of those).
     * VoxelShape has no equals(), so the map compares by object. Chunk-building threads
     * all use it, hence ConcurrentHashMap.
     */
    private static final Map<VoxelShape, Integer> BY_SHAPE = new ConcurrentHashMap<>();

    /** Rectangles for each possible set of quarters on a face; see {@link #mergeQuarters}. */
    private static final List<List<Rect>> RECTS = new ArrayList<>();
    static {
        for (int quarters = 0; quarters < 16; quarters++) RECTS.add(mergeQuarters(quarters));
    }

    private Octants() {}

    /** The filled octants of a block state. */
    static int of(BlockState state) {
        return BY_SHAPE.computeIfAbsent(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), Octants::measure);
    }

    /**
     * The filled octants to draw for an item, which has no block state. Vanilla's stair item
     * shows the stair that rises toward east (+x), and its display angles are made for that.
     * Quark's vertical slab item fills the south half (+z).
     */
    static int ofItem(VariantShape shape) {
        int filled = 0;
        for (int octant = 0; octant < 8; octant++) {
            boolean lowerHalf = (octant & 2) == 0;
            boolean eastHalf = (octant & 1) != 0;
            boolean southHalf = (octant & 4) != 0;
            boolean isFilled = switch (shape) {
                case SLAB -> lowerHalf;
                case STAIRS -> lowerHalf || eastHalf;
                case VERTICAL_SLAB -> southHalf;
            };
            if (isFilled) filled |= 1 << octant;
        }
        return filled;
    }

    /** An octant is filled if the shape contains its center point. */
    private static int measure(VoxelShape shape) {
        List<AABB> boxes = shape.toAabbs();
        int filled = 0;
        for (int octant = 0; octant < 8; octant++) {
            double x = (octant & 1) == 0 ? 0.25 : 0.75;
            double y = (octant & 2) == 0 ? 0.25 : 0.75;
            double z = (octant & 4) == 0 ? 0.25 : 0.75;
            if (boxes.stream().anyMatch(box -> box.contains(x, y, z))) filled |= 1 << octant;
        }
        return filled;
    }

    /** The quarters of this side that the shape touches, one bit each. Opposite sides use the same bits. */
    static int outerQuarters(int filled, Direction side) {
        return quarters(filled, side, true);
    }

    /** The rectangles that make up a set of quarters. */
    static List<Rect> rects(int quarters) {
        return RECTS.get(quarters);
    }

    /** The visible parts of the faces inside the block that look toward this side, e.g. a bottom slab's top. */
    static List<Rect> innerFaces(int filled, Direction side) {
        return RECTS.get(quarters(filled, side, false));
    }

    private static int quarters(int filled, Direction side, boolean outer) {
        int axis = side.getAxis().ordinal();
        int a = firstAxis(side), b = secondAxis(side);
        int outerHalf = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        int quarters = 0;
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                int column = (i << a) | (j << b);
                boolean outerFilled = (filled >> (column | outerHalf << axis) & 1) != 0;
                boolean innerFilled = (filled >> (column | (1 - outerHalf) << axis) & 1) != 0;
                // An inner face only shows if the octant in front of it is empty.
                if (outer ? outerFilled : innerFilled && !outerFilled) quarters |= 1 << (i + 2 * j);
            }
        }
        return quarters;
    }

    /** The two axes a face spans, as Direction.Axis ordinals (x = 0, y = 1, z = 2). */
    static int firstAxis(Direction side) {
        return (side.getAxis().ordinal() + 1) % 3;
    }

    static int secondAxis(Direction side) {
        return (side.getAxis().ordinal() + 2) % 3;
    }

    /** Joins neighboring quarters into bigger rectangles, so a slab's side is one piece and not two. */
    private static List<Rect> mergeQuarters(int quarters) {
        if (quarters == 0b1111) return List.of(new Rect(0, 0, 1, 1));
        List<Rect> rects = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            int both = 0b0101 << i;
            if ((quarters & both) == both) {
                rects.add(new Rect(i * 0.5F, 0, i * 0.5F + 0.5F, 1));
                quarters &= ~both;
            }
        }
        for (int j = 0; j < 2; j++) {
            int both = 0b0011 << (2 * j);
            if ((quarters & both) == both) {
                rects.add(new Rect(0, j * 0.5F, 1, j * 0.5F + 0.5F));
                quarters &= ~both;
            }
        }
        for (int q = 0; q < 4; q++) {
            if ((quarters >> q & 1) != 0) {
                float minA = (q & 1) * 0.5F, minB = (q >> 1) * 0.5F;
                rects.add(new Rect(minA, minB, minA + 0.5F, minB + 0.5F));
            }
        }
        return List.copyOf(rects);
    }
}
