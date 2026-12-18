package io.github.joeyschmoe.chippedvariants.discovery;

import java.util.Set;

import earth.terrarium.chipped.common.blocks.DirectionBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.TransparentBlock;

/**
 * The hand-editable part of discovery: which block classes we know how to
 * wrap, plus explicit per-block overrides for edge cases.
 *
 * After changing anything here: run runDiscover and diff variants.json.
 * A removed line means those blocks disappear from every world that has them.
 */
final class DiscoveryRules {
    private DiscoveryRules() {}

    /**
     * What kind of parent a block is. Later phases need this: a pillar's slab
     * may need its axis handled, and transparent parents need a cutout or
     * translucent render type.
     */
    enum Kind { PLAIN, PILLAR, HORIZONTAL, TRANSPARENT }

    /**
     * Returns the kind for a block class we support, or null if we don't.
     * Exact class checks (==) on purpose: a subclass can add behavior (falling,
     * random ticks, special collision) that a slab copy wouldn't have, so new
     * subclasses must be reviewed and added here by hand.
     */
    static Kind kindOf(Block block) {
        Class<?> c = block.getClass();
        if (c == Block.class) return Kind.PLAIN;
        if (c == RotatedPillarBlock.class) return Kind.PILLAR;
        if (c == DirectionBlock.class) return Kind.HORIZONTAL;
        // Exception to the exact rule: Chipped makes its glass with small anonymous
        // subclasses of TransparentBlock, and vanilla stained/tinted glass extend it too.
        if (block instanceof TransparentBlock) return Kind.TRANSPARENT;
        return null;
    }

    /** Chipped block paths to skip even if they pass every check. */
    static final Set<String> EXCLUDE = Set.of();

    /**
     * Chipped block paths to accept even though their class isn't supported.
     * They must still be full cubes without a block entity.
     */
    static final Set<String> INCLUDE = Set.of();
}
