package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * A vanilla stair that remembers its Chipped parent. Vanilla StairBlock (all
 * 80 states) was chosen after the state-count benchmark: it keeps full vanilla
 * behavior, including corner connections with other mods' stairs.
 * Phase 2 adds getAppearance() here for connected textures.
 */
public class VariantStairBlock extends StairBlock implements VariantBlock {
    private final Block parent;

    public VariantStairBlock(Block parent, Properties properties, ResourceKey<LootTable> lootTable) {
        // In 1.21.1 StairBlock only uses the "base state" for explosion resistance,
        // which then matches the parent's.
        super(parent.defaultBlockState(), properties);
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
        return VariantShape.STAIRS;
    }
}
