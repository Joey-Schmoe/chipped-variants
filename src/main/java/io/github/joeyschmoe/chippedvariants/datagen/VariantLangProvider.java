package io.github.joeyschmoe.chippedvariants.datagen;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * English names (en_us). Other languages fall back to English.
 *
 * Each name is built from the parent's English name in Chipped's lang file,
 * following vanilla's naming style:
 *   "Angry Stone Bricks" -> "Angry Stone Brick Slab"   (plural Bricks/Tiles -> singular)
 *   "Basket Woven Oak Planks" -> "Basket Woven Oak Slab" (vanilla: Oak Planks -> Oak Slab)
 *   "Angry Gold Block" -> "Angry Gold Stairs"          (trailing "Block" dropped)
 */
public class VariantLangProvider extends LanguageProvider {
    private final ExistingFileHelper files;

    public VariantLangProvider(PackOutput output, ExistingFileHelper files) {
        super(output, ChippedVariants.MOD_ID, "en_us");
        this.files = files;
    }

    @Override
    protected void addTranslations() {
        add("itemGroup." + ChippedVariants.MOD_ID, "Chipped Variants");
        add("key.categories.chipped_variants", "Chipped Variants");
        add("key.chipped_variants.workbench", "Open Workbench for Hovered Item");
        add("container.chipped_variants.workbench", "Workbench");
        add("shape.chipped_variants.block", "Block");
        for (VariantShape shape : VariantShape.values()) {
            add("shape.chipped_variants." + shape.jsonName(), shapeSuffix(shape).strip());
        }
        add("text.chipped_variants.amounts", "%s \u2192 %s");
        add("text.chipped_variants.pick_pattern", "Pick one");
        add("text.chipped_variants.need", "Need %s");
        add("text.chipped_variants.no_room", "No room");

        JsonObject chippedNames = readChippedLang();
        int fallbacks = 0;

        // Pass 1: the parent's name for every variant, and the vanilla-style name it would get.
        Map<Block, String> parentNames = new LinkedHashMap<>();
        Map<String, Integer> styledCount = new HashMap<>();
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            Block parent = ((VariantBlock) block).parent();
            String parentName;
            if (chippedNames.has(parent.getDescriptionId())) {
                parentName = chippedNames.get(parent.getDescriptionId()).getAsString();
            } else {
                parentName = titleCase(v.entry().parent().getPath());
                fallbacks++;
            }
            parentNames.put(block, parentName);
            styledCount.merge(variantName(parentName, v.shape()), 1, Integer::sum);
        }

        // Pass 2: use the vanilla-style name unless two blocks would share it. Chipped has
        // e.g. both "Black Terracotta Tile" and "Black Terracotta Tiles"; those keep
        // Chipped's exact wording so every name stays unique.
        int kept = 0;
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            String parentName = parentNames.get(block);
            String styled = variantName(parentName, v.shape());
            if (styledCount.get(styled) > 1) {
                add(block, parentName + shapeSuffix(v.shape()));
                kept++;
            } else {
                add(block, styled);
            }
        }
        ChippedVariants.LOGGER.info("Lang: {} names built from Chipped's names, {} from IDs, "
                        + "{} kept Chipped's exact wording to avoid duplicate names",
                VariantRegistry.variants().size() - fallbacks, fallbacks, kept);
    }

    private static String shapeSuffix(VariantShape shape) {
        return switch (shape) {
            case SLAB -> " Slab";
            case STAIRS -> " Stairs";
            case VERTICAL_SLAB -> " Vertical Slab";
        };
    }

    static String variantName(String parentName, VariantShape shape) {
        String base = parentName;
        if (base.endsWith(" Bricks")) base = base.substring(0, base.length() - 1);      // Bricks -> Brick
        else if (base.endsWith(" Tiles")) base = base.substring(0, base.length() - 1);  // Tiles -> Tile
        else if (base.endsWith(" Planks")) base = base.substring(0, base.length() - " Planks".length());
        else if (base.endsWith(" Block")) base = base.substring(0, base.length() - " Block".length());
        return base + shapeSuffix(shape);
    }

    /** "cracked_stone" -> "Cracked Stone", used only if Chipped has no name for a block. */
    private static String titleCase(String path) {
        StringBuilder sb = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return sb.toString();
    }

    private JsonObject readChippedLang() {
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath("chipped", "lang/en_us.json");
        try (Reader reader = files.getResource(file, PackType.CLIENT_RESOURCES).openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Can't read Chipped's lang file " + file, e);
        }
    }
}
