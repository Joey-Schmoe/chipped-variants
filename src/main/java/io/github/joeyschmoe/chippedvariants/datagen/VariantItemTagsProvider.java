package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Item tags. Most are copied from the block tags: recipes and furnace fuel look
 * at item tags (e.g. #minecraft:wooden_slabs burns as fuel), not block tags.
 *
 * minecraft:non_flammable_wood is item-only, so it's copied from the parent's
 * item instead. Chipped puts its crimson and warped planks in it, and NeoForge's
 * furnace fuel list removes everything in it; without it our crimson and warped
 * slabs and stairs would burn as fuel (they're in wooden_slabs / wooden_stairs).
 */
public class VariantItemTagsProvider extends net.minecraft.data.tags.ItemTagsProvider {
    private final ParentTags parentItemTags;

    public VariantItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                   CompletableFuture<TagLookup<Block>> blockTags, ExistingFileHelper files) {
        super(output, lookup, blockTags, ChippedVariants.MOD_ID, files);
        this.parentItemTags = ParentTags.items(files);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        copy(BlockTags.SLABS, ItemTags.SLABS);
        copy(BlockTags.STAIRS, ItemTags.STAIRS);
        copy(BlockTags.WOODEN_SLABS, ItemTags.WOODEN_SLABS);
        copy(BlockTags.WOODEN_STAIRS, ItemTags.WOODEN_STAIRS);
        // Sculk sensors don't notice these items being dropped, as with wool.
        copy(BlockTags.DAMPENS_VIBRATIONS, ItemTags.DAMPENS_VIBRATIONS);
        // Quark's item tags have the same names as its block tags.
        copy(VariantBlockTagsProvider.VERTICAL_SLABS, ItemTags.create(VariantBlockTagsProvider.VERTICAL_SLABS.location()));
        copy(VariantBlockTagsProvider.WOODEN_VERTICAL_SLABS,
                ItemTags.create(VariantBlockTagsProvider.WOODEN_VERTICAL_SLABS.location()));

        copyFromParentItem(ItemTags.NON_FLAMMABLE_WOOD);
        // Piglins pick up plain gold, raw gold and gilded blackstone.
        copyFromParentItem(ItemTags.PIGLIN_LOVED);
    }

    /** For tags that only exist for items: a variant gets it if its parent's item has it. */
    private void copyFromParentItem(TagKey<Item> tag) {
        int count = 0;
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            // A block's item has the same ID as the block, so the parent's block ID works here.
            if (parentItemTags.contains(tag.location(), v.entry().parent())) {
                tag(tag).add(v.item().get());
                count++;
            }
        }
        ChippedVariants.LOGGER.info("Item tags: {} variants in {}", count, tag.location());
    }
}
