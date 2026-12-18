package io.github.joeyschmoe.chippedvariants.datagen;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Reads a Chipped parent's blockstate and model JSON (from Chipped's jar, made
 * visible to datagen by "--existing-mod chipped") and works out which textures
 * a slab or stair of it should use. We only read IDs; nothing is copied.
 *
 * Chipped's accepted parents use four vanilla model types:
 *   cube_all (all), cube_column (end + side), cube_bottom_top, dried_kelp_block (up/down/north...).
 * Connected-texture (Athena) parents put their Athena setup in the blockstate
 * and still use a plain model underneath, so we get their base texture here.
 */
final class ParentModels {
    /** What a variant needs from its parent: the parent's model, and slab/stair textures. */
    record Info(ResourceLocation model, ResourceLocation side, ResourceLocation top, ResourceLocation bottom,
                boolean athena) {}

    private final ExistingFileHelper files;
    private final Map<Block, Info> cache = new HashMap<>();

    ParentModels(ExistingFileHelper files) {
        this.files = files;
    }

    Info get(Block parent) {
        return cache.computeIfAbsent(parent, this::read);
    }

    private Info read(Block parent) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(parent);
        JsonObject blockstate = readJson(id, "blockstates");
        boolean athena = blockstate.has("athena:loader");

        ResourceLocation model = ResourceLocation.parse(
                pickVariant(blockstate, parent.defaultBlockState(), id).get("model").getAsString());
        JsonObject modelJson = readJson(model, "models");
        Map<String, String> textures = resolveTextures(modelJson, model);

        ResourceLocation side = first(textures, model, "side", "all", "north");
        ResourceLocation top = first(textures, model, "top", "end", "up", "all");
        ResourceLocation bottom = first(textures, model, "bottom", "end", "down", "all");
        return new Info(model, side, top, bottom, athena);
    }

    /**
     * Picks the blockstate variant that matches the parent's default state, e.g.
     * "axis=y" for a log, so pillar slabs use the upright texture layout.
     * A variant key is a comma-separated list of property=value; "" matches every state.
     */
    private static JsonObject pickVariant(JsonObject blockstate, BlockState state, ResourceLocation id) {
        if (!blockstate.has("variants")) {
            throw new IllegalStateException(id + ": blockstate has no \"variants\" (multipart isn't supported)");
        }
        for (Map.Entry<String, JsonElement> variant : blockstate.getAsJsonObject("variants").entrySet()) {
            if (matches(variant.getKey(), state)) {
                JsonElement value = variant.getValue();
                // A variant can be a list of random alternatives; the first one is fine here.
                return value.isJsonArray() ? value.getAsJsonArray().get(0).getAsJsonObject() : value.getAsJsonObject();
            }
        }
        throw new IllegalStateException(id + ": no blockstate variant matches " + state);
    }

    private static boolean matches(String key, BlockState state) {
        if (key.isEmpty()) return true;
        for (String condition : key.split(",")) {
            String[] parts = condition.split("=", 2);
            Property<?> property = state.getBlock().getStateDefinition().getProperty(parts[0]);
            if (property == null || !valueName(state, property).equals(parts[1])) return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** The model's "textures" map with "#key" references followed to real texture IDs. */
    private static Map<String, String> resolveTextures(JsonObject modelJson, ResourceLocation model) {
        Map<String, String> raw = new HashMap<>();
        if (modelJson.has("textures")) {
            modelJson.getAsJsonObject("textures").entrySet().forEach(e -> raw.put(e.getKey(), e.getValue().getAsString()));
        }
        Map<String, String> resolved = new HashMap<>();
        for (String key : raw.keySet()) {
            String value = raw.get(key);
            for (int hops = 0; value != null && value.startsWith("#") && hops < 10; hops++) {
                value = raw.get(value.substring(1));
            }
            if (value != null && !value.startsWith("#")) resolved.put(key, value);
        }
        return resolved;
    }

    private static ResourceLocation first(Map<String, String> textures, ResourceLocation model, String... keys) {
        for (String key : keys) {
            if (textures.containsKey(key)) return ResourceLocation.parse(textures.get(key));
        }
        throw new IllegalStateException(model + ": none of the texture keys " + String.join(", ", keys) + " found");
    }

    /** Reads assets/<namespace>/<folder>/<path>.json from the resources datagen can see. */
    private JsonObject readJson(ResourceLocation id, String folder) {
        try (Reader reader = files.getResource(id, PackType.CLIENT_RESOURCES, ".json", folder).openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Can't read " + folder + " for " + id
                    + " (is \"--existing-mod chipped\" set on the data run?)", e);
        }
    }
}
