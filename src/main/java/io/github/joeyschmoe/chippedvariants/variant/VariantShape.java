package io.github.joeyschmoe.chippedvariants.variant;

import java.util.Locale;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.resources.ResourceLocation;

/**
 * The shapes this mod can make from a parent block.
 *
 * The parent's ID and the suffix decide the registered ID: chipped:cracked_stone + SLAB
 * becomes chipped_variants:chipped_cracked_stone_slab. Registered IDs are permanent in a
 * world, so never change this once a build has been on the server.
 */
public enum VariantShape {
    SLAB("_slab", 2),
    STAIRS("_stairs", 4),
    VERTICAL_SLAB("_vertical_slab", 2);

    /** What a full block is worth, on the same scale as {@link #quarters}. */
    public static final int FULL_BLOCK_QUARTERS = 4;

    private final String suffix;
    private final int quarters;

    VariantShape(String suffix, int quarters) {
        this.suffix = suffix;
        this.quarters = quarters;
    }

    /**
     * What one item is worth in our workbench, in quarters of a block. Stairs cost a whole
     * block, as in the stonecutter. Must divide 4 evenly.
     */
    public int quarters() {
        return quarters;
    }

    /** The name used in variants.json, e.g. "slab". */
    public String jsonName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The registered ID of this shape for a given parent block.
     *
     * It includes the parent's mod ID because some mods compare block names without looking at
     * which mod they're from. Vertical Slabs Everywhere would see our "polished_andesite_vertical_slab"
     * and then skip any other mod's "polished_andesite_slab".
     */
    public ResourceLocation idFor(ResourceLocation parent) {
        return ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID,
                parent.getNamespace() + "_" + parent.getPath() + suffix);
    }

    public static VariantShape fromJsonName(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }
}
