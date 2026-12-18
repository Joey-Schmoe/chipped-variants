package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.neoforged.neoforge.common.data.DataMapProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.registries.datamaps.builtin.FurnaceFuel;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/**
 * Makes wooden vertical slabs burn in a furnace, as long as a wooden slab does.
 *
 * Slabs and stairs get this from minecraft:wooden_slabs / wooden_stairs, but vertical slabs
 * aren't in those tags, and Quark only sets fuel values for its own blocks. A "data map" is
 * NeoForge's file format for giving values to items; this one is furnace_fuels.
 *
 * Items are listed one by one. Giving the value to Quark's wooden_vertical_slabs tag would also
 * change Quark's crimson and warped slabs, which shouldn't burn.
 */
public class VariantFuelProvider extends DataMapProvider {
    /** In game ticks (20 per second). The same as a wooden slab. */
    private static final int BURN_TIME = 150;

    private final ParentTags parentBlockTags;
    private final ParentTags parentItemTags;

    public VariantFuelProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
        super(output, lookup);
        this.parentBlockTags = ParentTags.blocks(files);
        this.parentItemTags = ParentTags.items(files);
    }

    @Override
    protected void gather(HolderLookup.Provider provider) {
        var fuels = builder(NeoForgeDataMaps.FURNACE_FUELS);
        int count = 0;
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            if (v.shape() != VariantShape.VERTICAL_SLAB) continue;
            boolean wooden = parentBlockTags.contains(BlockTags.PLANKS.location(), v.entry().parent());
            boolean burns = !parentItemTags.contains(ItemTags.NON_FLAMMABLE_WOOD.location(), v.entry().parent());
            if (wooden && burns) {
                fuels.add(v.item(), new FurnaceFuel(BURN_TIME), false);
                count++;
            }
        }
        ChippedVariants.LOGGER.info("Fuels: {} wooden vertical slabs", count);
    }
}
