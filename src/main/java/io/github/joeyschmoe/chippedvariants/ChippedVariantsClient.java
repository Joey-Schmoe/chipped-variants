package io.github.joeyschmoe.chippedvariants;

import io.github.joeyschmoe.chippedvariants.client.model.VariantModelLoader;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Client-only entry point. "dist = Dist.CLIENT" means a dedicated server never
 * loads this class, so it's safe to reference rendering and keybind code here.
 * The crafting hotkey (Phase 4) will be registered here too.
 */
@Mod(value = ChippedVariants.MOD_ID, dist = Dist.CLIENT)
public class ChippedVariantsClient {
    public ChippedVariantsClient(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(ChippedVariantsClient::registerModelLoaders);
    }

    private static void registerModelLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(VariantModelLoader.ID, new VariantModelLoader());
    }
}
