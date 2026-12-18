package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * A vanilla slab that remembers its Chipped parent. All placement, doubling and
 * waterlogging behavior comes from vanilla SlabBlock unchanged.
 * Phase 2 adds getAppearance() here for connected textures.
 */
public class VariantSlabBlock extends SlabBlock implements VariantBlock {
    private final Block parent;

    public VariantSlabBlock(Block parent, Properties properties, ResourceKey<LootTable> lootTable) {
        super(properties);
        this.parent = parent;
        // Our own loot table, chipped_variants:blocks/<id>. See VariantRegistry.create().
        this.drops = lootTable;
    }

    @Override
    public Block parent() {
        return parent;
    }

    @Override
    public VariantShape shape() {
        return VariantShape.SLAB;
    }
}
