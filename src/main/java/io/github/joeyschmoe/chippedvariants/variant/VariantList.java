package io.github.joeyschmoe.chippedvariants.variant;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.resources.ResourceLocation;

/**
 * Reads variants.json, the block list written by runDiscover, from inside the jar.
 * This file is the single source of truth for which blocks the mod registers.
 */
public final class VariantList {
    private static final String PATH = "/" + ChippedVariants.MOD_ID + "/variants.json";

    /** One parent block and the shapes it gets. Family is Chipped's base block (e.g. minecraft:stone). */
    public record Entry(ResourceLocation family, ResourceLocation parent, List<VariantShape> shapes) {}

    private VariantList() {}

    /**
     * Returns the entries in file order: families sorted by ID, parents sorted
     * within each family. That order is reused for the creative tab.
     *
     * @param allowMissing true only for runDiscover, which must work before the
     *                     list exists. Everywhere else a missing list is a broken
     *                     build, and registering nothing would delete every placed
     *                     variant from a world, so we crash instead.
     */
    public static List<Entry> load(boolean allowMissing) {
        try (InputStream in = VariantList.class.getResourceAsStream(PATH)) {
            if (in == null) {
                if (allowMissing) return List.of();
                throw new IllegalStateException("Missing " + PATH + ". Run runDiscover.");
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            List<Entry> entries = new ArrayList<>();
            for (Map.Entry<String, JsonElement> family : root.getAsJsonObject("families").entrySet()) {
                ResourceLocation familyId = ResourceLocation.parse(family.getKey());
                for (Map.Entry<String, JsonElement> parent : family.getValue().getAsJsonObject().entrySet()) {
                    List<VariantShape> shapes = new ArrayList<>();
                    parent.getValue().getAsJsonArray().forEach(s -> shapes.add(VariantShape.fromJsonName(s.getAsString())));
                    entries.add(new Entry(familyId, ResourceLocation.parse(parent.getKey()), List.copyOf(shapes)));
                }
            }
            return List.copyOf(entries);
        } catch (IOException e) {
            throw new IllegalStateException("Can't read " + PATH, e);
        }
    }
}
