package io.github.joeyschmoe.chippedvariants;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import io.github.joeyschmoe.chippedvariants.datagen.DataGenerators;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Main entry point. NeoForge finds this class through the @Mod annotation and
 * calls the constructor once while the game loads, on both client and server.
 */
@Mod(ChippedVariants.MOD_ID)
public class ChippedVariants {
    /** Must match mod_id in gradle.properties. Never change it once blocks exist in a world. */
    public static final String MOD_ID = "chipped_variants";

    public static final Logger LOGGER = LogUtils.getLogger();

    public ChippedVariants(IEventBus modEventBus, ModContainer modContainer) {
        // Block, item and creative-tab registration is added here in Phase 1.

        // Data generation (runDiscover / runData only; never fires in a normal game).
        modEventBus.addListener(DataGenerators::gatherData);
        LOGGER.info("Chipped Variants loading");
    }
}
