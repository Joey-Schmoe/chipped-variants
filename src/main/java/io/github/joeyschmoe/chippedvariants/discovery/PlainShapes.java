package io.github.joeyschmoe.chippedvariants.discovery;

import org.jetbrains.annotations.Nullable;

import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Finds the slab, stairs or vertical slab that vanilla or Quark already has for a vanilla block.
 * Discovery uses it to add only the shapes that are missing, and the workbench recipes use it to
 * put the existing ones in their group. Both must agree, so the rule is here once.
 */
public final class PlainShapes {
    private PlainShapes() {}

    /**
     * The plain slab, stairs or vertical slab of a vanilla block. Vanilla makes most slabs and stairs,
     * Quark adds a few (calcite, dripstone) and all vertical slabs. Null if there is none.
     */
    @Nullable
    public static Block find(ResourceLocation base, VariantShape shape) {
        Block block = BuiltInRegistries.BLOCK.getOptional(base).orElse(null);
        if (block == null) return null;
        // Vanilla's own table of which slab and stairs belong to which block.
        BlockFamily family = BlockFamilies.getAllFamilies()
                .filter(f -> f.getBaseBlock() == block).findFirst().orElse(null);
        if (shape == VariantShape.STAIRS) {
            Block stairs = family == null ? null : family.get(BlockFamily.Variant.STAIRS);
            return stairs != null ? stairs : quarkBlock(base.getPath() + "_stairs");
        }
        // Smooth stone has a slab, but it isn't in that table.
        Block slab = block == Blocks.SMOOTH_STONE ? Blocks.SMOOTH_STONE_SLAB
                : family == null ? null : family.get(BlockFamily.Variant.SLAB);
        if (slab == null) slab = quarkBlock(base.getPath() + "_slab");
        if (shape == VariantShape.SLAB || slab == null) return slab;
        // Quark names them after the slab: stone_slab -> quark:stone_vertical_slab.
        String name = BuiltInRegistries.BLOCK.getKey(slab).getPath().replaceFirst("_slab$", "_vertical_slab");
        return quarkBlock(name);
    }

    @Nullable
    private static Block quarkBlock(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("quark", name)).orElse(null);
    }
}
