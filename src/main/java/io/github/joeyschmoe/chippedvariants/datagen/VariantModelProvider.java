package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.HashSet;
import java.util.Set;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * TEMPORARY (Phase 1): plain slab and stair models that point at the parent's
 * textures by ID, built on vanilla's slab/stairs model templates.
 *
 * Phase 2 replaces these with a custom model loader that wraps the parent's
 * real baked model, which brings back connected textures and anything else
 * these plain models can't show.
 *
 * Per variant this writes: a blockstate, the block models (slab: bottom + top;
 * stairs: straight + inner + outer corner) and an item model. The double slab
 * reuses the parent's own model.
 */
public class VariantModelProvider extends BlockStateProvider {
    private final ParentModels parents;

    public VariantModelProvider(PackOutput output, ExistingFileHelper files) {
        super(output, ChippedVariants.MOD_ID, files);
        this.parents = new ParentModels(files);
    }

    @Override
    protected void registerStatesAndModels() {
        Set<Block> athenaParents = new HashSet<>();
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            Block parent = ((VariantBlock) block).parent();
            ParentModels.Info info = parents.get(parent);
            String name = v.block().getId().getPath();
            if (info.athena()) athenaParents.add(parent);

            switch (v.shape()) {
                case SLAB -> {
                    ModelFile bottom = models().slab(name, info.side(), info.bottom(), info.top());
                    ModelFile top = models().slabTop(name + "_top", info.side(), info.bottom(), info.top());
                    // Unchecked: the parent model lives in Chipped's jar, which we've already read above.
                    ModelFile full = new ModelFile.UncheckedModelFile(info.model());
                    slabBlock((SlabBlock) block, bottom, top, full);
                    simpleBlockItem(block, bottom);
                }
                case STAIRS -> {
                    ModelFile straight = models().stairs(name, info.side(), info.bottom(), info.top());
                    ModelFile inner = models().stairsInner(name + "_inner", info.side(), info.bottom(), info.top());
                    ModelFile outer = models().stairsOuter(name + "_outer", info.side(), info.bottom(), info.top());
                    stairsBlock((StairBlock) block, straight, inner, outer);
                    simpleBlockItem(block, straight);
                }
            }
        }
        ChippedVariants.LOGGER.info("Models: {} parents use Athena connected textures; "
                + "their temporary models use the base texture until Phase 2", athenaParents.size());
    }
}
