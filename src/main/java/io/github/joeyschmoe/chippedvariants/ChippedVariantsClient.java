package io.github.joeyschmoe.chippedvariants;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Client-only entry point. "dist = Dist.CLIENT" means a dedicated server never
 * loads this class, so it's safe to reference rendering and keybind code here.
 * The model loader (Phase 2) and the crafting hotkey (Phase 4) are registered here.
 */
@Mod(value = ChippedVariants.MOD_ID, dist = Dist.CLIENT)
public class ChippedVariantsClient {
    public ChippedVariantsClient(ModContainer container) {
    }
}
