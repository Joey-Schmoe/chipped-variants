package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Block tags for the variants:
 *  - minecraft:slabs / minecraft:stairs for every variant (vanilla and other mods
 *    use these to recognize slabs and stairs);
 *  - minecraft:wooden_slabs / wooden_stairs when the parent is in minecraft:planks
 *    (Chipped adds its plank variants there); this gives furnace fuel and
 *    other wood behavior;
 *  - a copy of the parent's tool tags, so the variant needs the same tool and
 *    mines at the same speed.
 */
public class VariantBlockTagsProvider extends BlockTagsProvider {
    /** Tags copied from parent to variant. Only tool-related tags; others (e.g. minecraft:ice) don't fit a slab. */
    private static final List<TagKey<Block>> COPIED = List.of(
            BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.MINEABLE_WITH_AXE,
            BlockTags.MINEABLE_WITH_SHOVEL, BlockTags.MINEABLE_WITH_HOE,
            BlockTags.NEEDS_STONE_TOOL, BlockTags.NEEDS_IRON_TOOL, BlockTags.NEEDS_DIAMOND_TOOL,
            BlockTags.SWORD_EFFICIENT);

    private final ParentTags parentTags;

    public VariantBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                    ExistingFileHelper files) {
        super(output, lookup, ChippedVariants.MOD_ID, files);
        this.parentTags = new ParentTags(files);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        Map<String, Integer> counts = new TreeMap<>();
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            ResourceLocation parent = BuiltInRegistries.BLOCK.getKey(((VariantBlock) block).parent());
            boolean wooden = parentTags.contains(BlockTags.PLANKS.location(), parent);

            switch (v.shape()) {
                case SLAB -> {
                    tag(BlockTags.SLABS).add(block);
                    if (wooden) tag(BlockTags.WOODEN_SLABS).add(block);
                }
                case STAIRS -> {
                    tag(BlockTags.STAIRS).add(block);
                    if (wooden) tag(BlockTags.WOODEN_STAIRS).add(block);
                }
            }

            boolean anyTool = false;
            for (TagKey<Block> copied : COPIED) {
                if (parentTags.contains(copied.location(), parent)) {
                    tag(copied).add(block);
                    counts.merge(copied.location().getPath(), 1, Integer::sum);
                    if (copied.location().getPath().startsWith("mineable/")) anyTool = true;
                }
            }
            if (!anyTool) counts.merge("(no mineable tag)", 1, Integer::sum);
        }
        // Printed for review: every variant should normally have a mineable tag.
        ChippedVariants.LOGGER.info("Tags copied from parents (variant counts): {}", counts);
    }
}
