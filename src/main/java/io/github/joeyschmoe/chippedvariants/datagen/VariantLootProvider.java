package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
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
 *  - Variants of plain vanilla glass, ice and mushroom stem need Silk Touch, like the full block.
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
        private static final Set<Block> SILK_TOUCH = Set.of(Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.MUSHROOM_STEM);

        BlockLoot(HolderLookup.Provider registries) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
        }

        @Override
        protected void generate() {
            for (VariantRegistry.Registered v : VariantRegistry.variants()) {
                Block block = v.block().get();
                boolean silkTouch = needsSilkTouch(((VariantBlock) block).parent());
                switch (v.shape()) {
                    case SLAB -> add(block, slabTable(block, silkTouch, StatePropertiesPredicate.Builder.properties()
                            .hasProperty(SlabBlock.TYPE, SlabType.DOUBLE)));
                    case STAIRS -> add(block, silkTouch ? createSilkTouchOnlyTable(block) : createSingleItemTable(block));
                    case VERTICAL_SLAB -> add(block, slabTable(block, silkTouch, StatePropertiesPredicate.Builder.properties()
                            .hasProperty(VerticalSlabBlock.TYPE, VerticalSlabType.DOUBLE)));
                }
            }
        }

        /**
         * Vanilla blocks that drop nothing without Silk Touch: glass, ice and mushroom stem. Blocks that drop
         * something else (glowstone, clay) aren't here: vanilla's stone slab also drops itself, although stone
         * drops cobblestone. Nor are Chipped's glass and ice, which always drop themselves.
         */
        private static boolean needsSilkTouch(Block parent) {
            if (!BuiltInRegistries.BLOCK.getKey(parent).getNamespace().equals("minecraft")) return false;
            return parent instanceof TransparentBlock || SILK_TOUCH.contains(parent);
        }

        /** Vanilla's createSlabItemTable, but for any property that says "double", and optionally with Silk Touch only. */
        private LootTable.Builder slabTable(Block block, boolean silkTouch, StatePropertiesPredicate.Builder isDouble) {
            LootPool.Builder pool = LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                    .add(applyExplosionDecay(block, LootItem.lootTableItem(block)
                            .apply(SetItemCountFunction.setCount(ConstantValue.exactly(2))
                                    .when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block).setProperties(isDouble)))));
            return LootTable.lootTable().withPool(silkTouch ? pool.when(hasSilkTouch()) : pool);
        }

        /** The blocks this provider covers; vanilla checks each one got a loot table. */
        @Override
        protected Iterable<Block> getKnownBlocks() {
            return VariantRegistry.variants().stream().<Block>map(v -> v.block().get()).toList();
        }
    }
}
