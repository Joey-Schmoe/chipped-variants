package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock.VerticalSlabType;

/**
 * Loot tables: chipped_variants:blocks/<id>, which every variant points at
 * (see VariantRegistry.create()).
 *  - Slabs use vanilla's slab table: 1 item, 2 when the slab is doubled.
 *  - Vertical slabs do the same, with Quark's "type" property instead of vanilla's.
 *  - Stairs drop themselves.
 * All use vanilla's explosion rules (a block blown up may not drop).
 *
 * Whether a tool is needed is decided by the block (requiresCorrectToolForDrops,
 * copied from the parent) together with the tool tags, not by the loot table.
 */
public final class VariantLootProvider {
    private VariantLootProvider() {}

    public static LootTableProvider create(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        return new LootTableProvider(output, Set.of(),
                List.of(new LootTableProvider.SubProviderEntry(BlockLoot::new, LootContextParamSets.BLOCK)),
                lookup);
    }

    private static class BlockLoot extends BlockLootSubProvider {
        BlockLoot(HolderLookup.Provider registries) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
        }

        @Override
        protected void generate() {
            for (VariantRegistry.Registered v : VariantRegistry.variants()) {
                Block block = v.block().get();
                switch (v.shape()) {
                    case SLAB -> add(block, createSlabItemTable(block));
                    case STAIRS -> dropSelf(block);
                    case VERTICAL_SLAB -> add(block, createVerticalSlabItemTable(block));
                }
            }
        }

        /** Vanilla's createSlabItemTable, but checking Quark's type=double. */
        private LootTable.Builder createVerticalSlabItemTable(Block block) {
            return LootTable.lootTable().withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                    .add(applyExplosionDecay(block, LootItem.lootTableItem(block)
                            .apply(SetItemCountFunction.setCount(ConstantValue.exactly(2))
                                    .when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block)
                                            .setProperties(StatePropertiesPredicate.Builder.properties()
                                                    .hasProperty(VerticalSlabBlock.TYPE, VerticalSlabType.DOUBLE)))))));
        }

        /** The blocks this provider covers; vanilla checks each one got a loot table. */
        @Override
        protected Iterable<Block> getKnownBlocks() {
            return VariantRegistry.variants().stream().<Block>map(v -> v.block().get()).toList();
        }
    }
}
