package io.github.joeyschmoe.chippedvariants.datagen;

import io.github.joeyschmoe.chippedvariants.discovery.DiscoveryProvider;
import net.minecraft.data.DataGenerator;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/**
 * Decides which data providers run. NeoForge fires GatherDataEvent once per
 * data run; each provider we add writes some files.
 *
 * Two run configs share this event:
 *  - runDiscover sets the system property below and only scans Chipped,
 *    writing the block list into src/discovery/.
 *  - runData generates models, loot, tags, recipes and
 *    lang for the blocks in that list, into src/generated/resources/.
 */
public final class DataGenerators {
    /** Set by the runDiscover config in build.gradle. */
    public static final String DISCOVER_PROPERTY = "chipped_variants.discover";

    private DataGenerators() {}

    public static void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();

        if (Boolean.getBoolean(DISCOVER_PROPERTY)) {
            generator.addProvider(true, new DiscoveryProvider(generator.getPackOutput()));
            return;
        }
        // Blockstates, block models and item models (assets, so "client" data).
        generator.addProvider(event.includeClient(),
                new VariantModelProvider(generator.getPackOutput(), event.getExistingFileHelper()));
        // English names (assets, so "client" data).
        generator.addProvider(event.includeClient(),
                new VariantLangProvider(generator.getPackOutput(), event.getExistingFileHelper()));
        // Crafting and stonecutter recipes (data, so "server" data).
        generator.addProvider(event.includeServer(),
                new VariantRecipeProvider(generator.getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));

        // Loot tables and tags (data, so "server" data).
        generator.addProvider(event.includeServer(),
                VariantLootProvider.create(generator.getPackOutput(), event.getLookupProvider()));
        VariantBlockTagsProvider blockTags = generator.addProvider(event.includeServer(),
                new VariantBlockTagsProvider(generator.getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
        // Item tags copy from the block tags, so they need the block tag provider's results.
        generator.addProvider(event.includeServer(),
                new VariantItemTagsProvider(generator.getPackOutput(), event.getLookupProvider(),
                        blockTags.contentsGetter(), event.getExistingFileHelper()));
        // Furnace fuel values for wooden vertical slabs (data, so "server" data).
        generator.addProvider(event.includeServer(),
                new VariantFuelProvider(generator.getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
    }
}
