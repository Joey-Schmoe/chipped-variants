package io.github.joeyschmoe.chippedvariants.client.model;

import java.util.function.Function;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

/**
 * Reads our block model files. "loader": "chipped_variants:variant" in a model file tells
 * NeoForge to hand the file to this class instead of reading it as a normal model:
 *
 * { "loader": "chipped_variants:variant", "parent_block": "chipped:...", "shape": "slab" }
 *
 * The shape is only used to draw the item. A placed block's shape comes from its block state.
 */
public final class VariantModelLoader implements IGeometryLoader<VariantModelLoader.Geometry> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, "variant");
    public static final String PARENT_BLOCK = "parent_block";
    public static final String SHAPE = "shape";

    @Override
    public Geometry read(JsonObject json, JsonDeserializationContext context) throws JsonParseException {
        ResourceLocation parentId = ResourceLocation.parse(GsonHelper.getAsString(json, PARENT_BLOCK));
        Block parent = BuiltInRegistries.BLOCK.getOptional(parentId)
                .orElseThrow(() -> new JsonParseException("Unknown " + PARENT_BLOCK + ": " + parentId));
        return new Geometry(parent, VariantShape.fromJsonName(GsonHelper.getAsString(json, SHAPE)));
    }

    /** A model file that has been read but not yet "baked" into something that can be drawn. */
    public record Geometry(Block parent, VariantShape shape) implements IUnbakedGeometry<Geometry> {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                               ModelState modelState, ItemOverrides overrides) {
            return new VariantBakedModel(parent, shape, context.getTransforms());
        }
    }
}
