package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;

/**
 * Shared by every variant block class, so other code (datagen, the creative
 * tab, later the model loader) can ask any variant what it was made from.
 */
public interface VariantBlock {
    /** The Chipped block this variant copies. */
    Block parent();

    VariantShape shape();

    /**
     * True if the parent is glass. Glass behavior lives in vanilla's TransparentBlock
     * class, not in the block properties we copy, so each variant class repeats its
     * three overrides when this is true:
     *  - propagatesSkylightDown: skylight passes through without dimming;
     *  - getShadeBrightness: no ambient-occlusion darkening;
     *  - getVisualShape: empty, so it doesn't count as blocking the view.
     * Without them a double glass slab dims the light under it like a solid block.
     * (Hiding the faces between neighboring glass variants is in {@link FaceHiding}.)
     */
    static boolean isGlass(Block parent) {
        return parent instanceof TransparentBlock;
    }
}
