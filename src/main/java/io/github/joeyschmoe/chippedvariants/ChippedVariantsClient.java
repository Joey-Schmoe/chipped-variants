package io.github.joeyschmoe.chippedvariants;

import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;

/**
 * Client-only entry point. "dist = Dist.CLIENT" means a dedicated server never
 * loads this class, so it's safe to reference rendering and keybind code here.
 * The model loader (Phase 2) and the crafting hotkey (Phase 4) are registered here.
 */
@Mod(value = ChippedVariants.MOD_ID, dist = Dist.CLIENT)
public class ChippedVariantsClient {
    public ChippedVariantsClient(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(ChippedVariantsClient::copyRenderTypes);
    }

    /**
     * TEMPORARY (Phase 1): give each variant its parent's render type, so glass
     * and ice variants are see-through like their parents.
     *
     * Chipped sets render types in code, per family (glass, stained glass and ice
     * are translucent), not in its model files, so our generated models can't
     * know them. We copy them at runtime instead. FMLLoadCompleteEvent fires after
     * every mod's client setup, so Chipped's values are in place by then.
     * Phase 2's wrapper model takes over render types from the parent's model.
     */
    @SuppressWarnings("deprecation") // NeoForge prefers render types in model JSON; see above for why we can't.
    private static void copyRenderTypes(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            int copied = 0;
            for (VariantRegistry.Registered v : VariantRegistry.variants()) {
                Block block = v.block().get();
                // getRenderLayers reads NeoForge's map, which is where Chipped's setRenderLayer
                // calls write. (Vanilla's getChunkRenderType reads a different, vanilla-only map.)
                ChunkRenderTypeSet layers = ItemBlockRenderTypes.getRenderLayers(((VariantBlock) block).parent().defaultBlockState());
                boolean solidOnly = layers.asList().size() == 1 && layers.contains(RenderType.solid());
                if (!solidOnly) {
                    ItemBlockRenderTypes.setRenderLayer(block, layers);
                    copied++;
                }
            }
            ChippedVariants.LOGGER.info("Copied non-solid render types to {} variants", copied);
        });
    }
}
