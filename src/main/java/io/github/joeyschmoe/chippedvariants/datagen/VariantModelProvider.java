package io.github.joeyschmoe.chippedvariants.datagen;

import com.google.gson.JsonObject;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.client.model.VariantModelLoader;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.CustomLoaderBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Writes three small files per variant: a blockstate that uses one model for every state,
 * that block model, and an item model that points at it.
 *
 * The block model names no textures. It names our model loader and the parent block, and
 * VariantBakedModel takes everything else from the parent's real model while the game runs.
 */
public class VariantModelProvider extends BlockStateProvider {
    public VariantModelProvider(PackOutput output, ExistingFileHelper files) {
        super(output, ChippedVariants.MOD_ID, files);
    }

    @Override
    protected void registerStatesAndModels() {
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            // The vanilla parent model only provides the item's display angles. Stairs have their own.
            String display = switch (v.shape()) {
                case SLAB, VERTICAL_SLAB -> "block/block";
                case STAIRS -> "block/stairs";
            };
            BlockModelBuilder model = models().withExistingParent(v.block().getId().getPath(), mcLoc(display))
                    .customLoader((builder, files) -> new VariantLoaderBuilder(builder, files, (VariantBlock) block))
                    .end();
            simpleBlockWithItem(block, model);
        }
    }

    /** Adds the fields that VariantModelLoader reads. */
    private static class VariantLoaderBuilder extends CustomLoaderBuilder<BlockModelBuilder> {
        private final VariantBlock variant;

        VariantLoaderBuilder(BlockModelBuilder builder, ExistingFileHelper files, VariantBlock variant) {
            super(VariantModelLoader.ID, builder, files, false);
            this.variant = variant;
        }

        @Override
        public JsonObject toJson(JsonObject json) {
            super.toJson(json);
            json.addProperty(VariantModelLoader.PARENT_BLOCK, BuiltInRegistries.BLOCK.getKey(variant.parent()).toString());
            json.addProperty(VariantModelLoader.SHAPE, variant.shape().jsonName());
            return json;
        }
    }
}
