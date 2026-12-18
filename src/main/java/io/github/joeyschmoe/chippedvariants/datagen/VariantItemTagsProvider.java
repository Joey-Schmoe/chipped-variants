package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Item tags, copied from the block tags: recipes and furnace fuel look at
 * item tags (e.g. #minecraft:wooden_slabs burns as fuel), not block tags.
 */
public class VariantItemTagsProvider extends net.minecraft.data.tags.ItemTagsProvider {
    public VariantItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                   CompletableFuture<TagLookup<Block>> blockTags, ExistingFileHelper files) {
        super(output, lookup, blockTags, ChippedVariants.MOD_ID, files);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        copy(BlockTags.SLABS, ItemTags.SLABS);
        copy(BlockTags.STAIRS, ItemTags.STAIRS);
        copy(BlockTags.WOODEN_SLABS, ItemTags.WOODEN_SLABS);
        copy(BlockTags.WOODEN_STAIRS, ItemTags.WOODEN_STAIRS);
    }
}
