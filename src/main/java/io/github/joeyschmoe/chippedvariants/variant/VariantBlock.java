package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.world.level.block.Block;

/**
 * Shared by every variant block class, so other code (datagen, the creative
 * tab, later the model loader) can ask any variant what it was made from.
 */
public interface VariantBlock {
    /** The Chipped block this variant copies. */
    Block parent();

    VariantShape shape();
}
