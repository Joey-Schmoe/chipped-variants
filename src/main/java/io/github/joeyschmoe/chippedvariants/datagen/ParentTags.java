package io.github.joeyschmoe.chippedvariants.datagen;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Answers "which blocks are in this block tag?" during datagen, by reading the
 * tag files the way the game does.
 *
 * Tags aren't loaded in a data run (they come from data packs when a world
 * loads), so we read the JSON ourselves from every pack datagen can see:
 * vanilla, plus Chipped through "--existing-mod chipped". Like the game we:
 *  - merge all packs' copies of the same tag file, in pack order;
 *  - start over when a file says "replace": true;
 *  - follow "#namespace:tag" references into other tags.
 *
 * Chipped puts its blocks into vanilla tool tags by family, e.g.
 * mineable/pickaxe contains "#chipped:stone", which lists every Chipped stone.
 */
final class ParentTags {
    private final ExistingFileHelper files;
    private final Map<ResourceLocation, Set<ResourceLocation>> cache = new HashMap<>();

    ParentTags(ExistingFileHelper files) {
        this.files = files;
    }

    /** True if the block is in the tag, directly or through nested tags. */
    boolean contains(ResourceLocation tag, ResourceLocation block) {
        return blocks(tag, new HashSet<>()).contains(block);
    }

    private Set<ResourceLocation> blocks(ResourceLocation tag, Set<ResourceLocation> visiting) {
        Set<ResourceLocation> cached = cache.get(tag);
        if (cached != null) return cached;
        if (!visiting.add(tag)) return Set.of(); // a tag that includes itself; the game rejects these anyway

        Set<ResourceLocation> result = new HashSet<>();
        ResourceLocation file = tag.withPath(path -> "tags/block/" + path + ".json");
        for (Resource resource : files.getResourceStack(file, PackType.SERVER_DATA)) {
            JsonObject json = readJson(resource, file);
            if (json.has("replace") && json.get("replace").getAsBoolean()) result.clear();
            for (JsonElement value : json.getAsJsonArray("values")) {
                // An entry is "id" / "#tag", or {"id": "...", "required": false} for optional ones.
                String entry = value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString();
                if (entry.startsWith("#")) {
                    result.addAll(blocks(ResourceLocation.parse(entry.substring(1)), visiting));
                } else {
                    result.add(ResourceLocation.parse(entry)); // "stone" means minecraft:stone
                }
            }
        }
        cache.put(tag, result);
        return result;
    }

    private static JsonObject readJson(Resource resource, ResourceLocation file) {
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Can't read tag file " + file + " from " + resource.sourcePackId(), e);
        }
    }
}
