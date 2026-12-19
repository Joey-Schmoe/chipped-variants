package io.github.joeyschmoe.chippedvariants.discovery;

import java.util.Set;

import earth.terrarium.chipped.common.blocks.DirectionBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.GlazedTerracottaBlock;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.MossBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.SpongeBlock;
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
     * What kind of parent a block is. Blocks without a kind are rejected; which kind it is
     * only matters for the counts in report.txt.
     */
    enum Kind { PLAIN, PILLAR, HORIZONTAL, TRANSPARENT }

    /**
     * Classes with behavior of their own that variants don't get, reviewed and accepted on Dec 19, 2026:
     * they don't fall (sand, gravel), soak up water (sponge), spread with bone meal (moss), make
     * bubble columns (soul sand) or turn into carved pumpkins.
     */
    private static final Set<Class<?>> ACCEPTED_WITHOUT_BEHAVIOR = Set.of(ColoredFallingBlock.class, SpongeBlock.class,
            MossBlock.class, SoulSandBlock.class, PumpkinBlock.class);

    /**
     * Returns the kind for a block class we support, or null if we don't.
     * Exact class checks (==) on purpose: a subclass can add behavior (falling,
     * random ticks, special collision) that a slab copy wouldn't have, so new
     * subclasses must be reviewed and added here by hand.
     */
    static Kind kindOf(Block block) {
        Class<?> c = block.getClass();
        if (c == Block.class || ACCEPTED_WITHOUT_BEHAVIOR.contains(c)) return Kind.PLAIN;
        if (c == RotatedPillarBlock.class || c == HayBlock.class) return Kind.PILLAR;
        if (c == DirectionBlock.class || c == GlazedTerracottaBlock.class) return Kind.HORIZONTAL;
        // Exception to the exact rule: Chipped makes its glass with small anonymous
        // subclasses of TransparentBlock, and vanilla stained/tinted glass extend it too.
        if (block instanceof TransparentBlock) return Kind.TRANSPARENT;
        return null;
    }

    /** Soul sand looks like a full cube, but its collision box is lower, so that things sink in a little. */
    static boolean mayHaveLowCollision(Block block) {
        return block.getClass() == SoulSandBlock.class;
    }

    /** Chipped block paths to skip even if they pass every check. */
    static final Set<String> EXCLUDE = Set.of();

    /**
     * Chipped block paths to accept even though their class isn't supported.
     * They must still be full cubes without a block entity.
     */
    static final Set<String> INCLUDE = Set.of();
}
