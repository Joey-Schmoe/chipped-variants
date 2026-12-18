package io.github.joeyschmoe.chippedvariants;

import io.github.joeyschmoe.chippedvariants.client.model.VariantModelLoader;
import io.github.joeyschmoe.chippedvariants.client.workbench.VariantWorkbenchScreen;
import io.github.joeyschmoe.chippedvariants.client.workbench.WorkbenchHotkey;
import io.github.joeyschmoe.chippedvariants.workbench.VariantWorkbenchMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entry point. "dist = Dist.CLIENT" means a dedicated server never
 * loads this class, so it's safe to reference rendering and keybind code here.
 */
@Mod(value = ChippedVariants.MOD_ID, dist = Dist.CLIENT)
public class ChippedVariantsClient {
    public ChippedVariantsClient(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(ChippedVariantsClient::registerModelLoaders);
        modEventBus.addListener(ChippedVariantsClient::registerKeys);
        modEventBus.addListener(ChippedVariantsClient::registerScreens);
        // Key presses happen while playing, so they're on NeoForge's game bus, not our mod bus.
        NeoForge.EVENT_BUS.addListener(WorkbenchHotkey::onKey);
        NeoForge.EVENT_BUS.addListener(WorkbenchHotkey::onMouse);
    }

    private static void registerModelLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(VariantModelLoader.ID, new VariantModelLoader());
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(WorkbenchHotkey.KEY);
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(VariantWorkbenchMenu.TYPE.get(), VariantWorkbenchScreen::new);
    }
}
