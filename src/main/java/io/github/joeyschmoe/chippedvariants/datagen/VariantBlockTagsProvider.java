package io.github.joeyschmoe.chippedvariants.datagen;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * Block tags for the variants:
 *  - minecraft:slabs / minecraft:stairs for every variant (vanilla and other mods
 *    use these to recognize slabs and stairs);
 *  - quark:vertical_slab and quark:wooden_vertical_slabs for vertical slabs. Quark's walls and
 *    panes use these to connect to them. Like Quark's own, they're not in minecraft:slabs;
 *  - minecraft:wooden_slabs / wooden_stairs when the parent is in minecraft:planks
 *    (Chipped adds its plank variants there); this gives furnace fuel and
 *    other wood behavior;
 *  - a copy of the parent's tool tags, so the variant needs the same tool and
 *    mines at the same speed;
 *  - a copy of a few behavior tags Chipped uses (see COPIED);
 *  - our own chipped_variants:wool for variants of wool. Only the Sable file
 *    physics_block_properties/wool.json uses it, for their weight on ships.
 */
public class VariantBlockTagsProvider extends BlockTagsProvider {
    /**
     * Tags copied from parent to variant. Tool tags, plus the behavior tags Chipped
     * puts its blocks in that still make sense for a slab or stair:
     *  - dragon_immune (obsidian): the Ender Dragon can't break it;
     *  - infiniburn_overworld (netherrack): fire on top never goes out;
     *  - impermeable (glass): water drips don't pass through;
     *  - dampens_vibrations (wool): sculk sensors don't notice footsteps on it. Vanilla's carpets do this too;
     *  - soul_speed_blocks (soul sand): the Soul Speed enchantment works on it;
     *  - camel_sand_step_sound_blocks (sand): how camels sound walking on it.
     * And the ones only plain vanilla parents have:
     *  - crystal_sound_blocks and vibration_resonators (amethyst): it chimes when walked on, and passes on
     *    what a sculk sensor beside it hears;
     *  - guarded_by_piglins (gold): piglins get angry when it's mined;
     *  - snaps_goat_horn (logs, packed ice): a goat that rams it loses a horn;
     *  - snow_layer_cannot_survive_on (ice): no snow layers on top.
     * Left out on purpose: tags that say what a block is made of, such as minecraft:logs or c:storage_blocks
     * (recipes would count a slab as a whole block: 4 planks from half a log). The whole list, with reasons,
     * is NOT_SHARED in VariantDataTests. Also minecraft:ice (ice-specific mob and melting rules) and
     * minecraft:wool (it would also make thin slabs stop vibrations like a full block of wool),
     * minecraft:sand (recipes would count a slab as a whole block of sand), soul_fire_base_blocks (fire
     * would float above a bottom slab) and wither_summon_base_blocks (half the soul sand for a wither).
     */
    private static final List<TagKey<Block>> COPIED = List.of(
            BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.MINEABLE_WITH_AXE,
            BlockTags.MINEABLE_WITH_SHOVEL, BlockTags.MINEABLE_WITH_HOE,
            BlockTags.NEEDS_STONE_TOOL, BlockTags.NEEDS_IRON_TOOL, BlockTags.NEEDS_DIAMOND_TOOL,
            BlockTags.SWORD_EFFICIENT,
            BlockTags.DRAGON_IMMUNE, BlockTags.INFINIBURN_OVERWORLD, BlockTags.IMPERMEABLE,
            BlockTags.DAMPENS_VIBRATIONS, BlockTags.SOUL_SPEED_BLOCKS, BlockTags.CAMEL_SAND_STEP_SOUND_BLOCKS,
            BlockTags.CRYSTAL_SOUND_BLOCKS, BlockTags.VIBRATION_RESONATORS, BlockTags.GUARDED_BY_PIGLINS,
            BlockTags.SNAPS_GOAT_HORN, BlockTags.SNOW_LAYER_CANNOT_SURVIVE_ON);

    /** Quark's tag for every vertical slab. Its quark:vertical_slabs tag includes this one. */
    static final TagKey<Block> VERTICAL_SLABS = BlockTags.create(ResourceLocation.fromNamespaceAndPath("quark", "vertical_slab"));
    static final TagKey<Block> WOODEN_VERTICAL_SLABS =
            BlockTags.create(ResourceLocation.fromNamespaceAndPath("quark", "wooden_vertical_slabs"));

    /**
     * Sable calls every slab and stair "light", but wool blocks "super light". A wool slab would weigh
     * twice as much as a whole block of wool, so our wool.json gives these variants their own weight.
     */
    private static final TagKey<Block> WOOL = BlockTags.create(ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, "wool"));

    private final ParentTags parentTags;

    public VariantBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                                    ExistingFileHelper files) {
        super(output, lookup, ChippedVariants.MOD_ID, files);
        this.parentTags = ParentTags.blocks(files);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        Map<String, Integer> counts = new TreeMap<>();
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            Block block = v.block().get();
            ResourceLocation parent = BuiltInRegistries.BLOCK.getKey(((VariantBlock) block).parent());
            boolean wooden = parentTags.contains(BlockTags.PLANKS.location(), parent);

            switch (v.shape()) {
                case SLAB -> {
                    tag(BlockTags.SLABS).add(block);
                    if (wooden) tag(BlockTags.WOODEN_SLABS).add(block);
                }
                case STAIRS -> {
                    tag(BlockTags.STAIRS).add(block);
                    if (wooden) tag(BlockTags.WOODEN_STAIRS).add(block);
                }
                case VERTICAL_SLAB -> {
                    tag(VERTICAL_SLABS).add(block);
                    if (wooden) tag(WOODEN_VERTICAL_SLABS).add(block);
                }
            }

            if (parentTags.contains(BlockTags.WOOL.location(), parent)) tag(WOOL).add(block);

            boolean anyTool = false;
            for (TagKey<Block> copied : COPIED) {
                if (parentTags.contains(copied.location(), parent)) {
                    tag(copied).add(block);
                    counts.merge(copied.location().getPath(), 1, Integer::sum);
                    if (copied.location().getPath().startsWith("mineable/")) anyTool = true;
                }
            }
            if (!anyTool) counts.merge("(no mineable tag)", 1, Integer::sum);
        }
        // Printed for review: every variant should normally have a mineable tag.
        ChippedVariants.LOGGER.info("Tags copied from parents (variant counts): {}", counts);
    }
}
