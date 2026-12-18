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
 *  - runData (Phase 1 step 3 onward) generates models, loot, tags, recipes and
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
    }
}
