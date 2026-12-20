package io.github.joeyschmoe.chippedvariants;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import io.github.joeyschmoe.chippedvariants.chisel.ChiselNetwork;
import io.github.joeyschmoe.chippedvariants.chisel.ChiselSelection;
import io.github.joeyschmoe.chippedvariants.compat.CreateCompat;
import io.github.joeyschmoe.chippedvariants.datagen.DataGenerators;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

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
        // Variant blocks, items and the creative tab, from variants.json.
        // runDiscover may run before the list exists, so only it tolerates a missing list.
        VariantRegistry.register(modEventBus, Boolean.getBoolean(DataGenerators.DISCOVER_PROPERTY));

        // The messages behind the hotkey that opens Chipped's workbench.
        modEventBus.addListener(WorkbenchNetwork::register);

        // The chisel: its messages, and forgetting the selection of players who leave.
        modEventBus.addListener(ChiselNetwork::register);
        NeoForge.EVENT_BUS.addListener(ChiselSelection::onLogout);

        // Schematic costs, only if Create is installed. CreateCompat can't even be loaded without it.
        modEventBus.addListener((FMLCommonSetupEvent event) -> {
            if (ModList.get().isLoaded("create")) event.enqueueWork(() -> CreateCompat.register());
        });

        // Data generation (runDiscover / runData only; never fires in a normal game).
        modEventBus.addListener(DataGenerators::gatherData);
        LOGGER.info("Chipped Variants loading");
    }
}
