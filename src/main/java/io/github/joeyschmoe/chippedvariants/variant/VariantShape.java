package io.github.joeyschmoe.chippedvariants.variant;

import java.util.Locale;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.resources.ResourceLocation;

/**
 * The shapes this mod can make from a parent block.
 *
 * The suffix decides the registered ID: chipped:cracked_stone + SLAB becomes
 * chipped_variants:cracked_stone_slab. Registered IDs are permanent in a world,
 * so never change a suffix once a build has been on the server.
 */
public enum VariantShape {
    SLAB("_slab"),
    STAIRS("_stairs");
    // VERTICAL_SLAB("_vertical_slab") arrives in Phase 3.

    private final String suffix;

    VariantShape(String suffix) {
        this.suffix = suffix;
    }

    /** The name used in variants.json, e.g. "slab". */
    public String jsonName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The registered ID of this shape for a given parent block. */
    public ResourceLocation idFor(ResourceLocation parent) {
        return ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, parent.getPath() + suffix);
    }

    public static VariantShape fromJsonName(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }
}
