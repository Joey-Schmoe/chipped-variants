package io.github.joeyschmoe.chippedvariants.discovery;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import earth.terrarium.chipped.common.registry.ModBlocks;
import earth.terrarium.chipped.common.registry.base.ChippedPaletteRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Scans Chipped's blocks and decides which ones get variants.
 *
 * Chipped groups its blocks into "palettes": one public static
 * ChippedPaletteRegistry field per family on ModBlocks (STONE, OAK_PLANKS, ...),
 * each knowing its base block and its entries. We find those fields with
 * reflection, so new families are picked up without a hand-written list.
 * We only call Chipped's public API; no Chipped code is copied.
 *
 * The base block of a family (plain amethyst, white wool) gets variants too, but only if the family
 * has some, and only the shapes that neither vanilla nor Quark has.
 */
final class ChippedDiscovery {
    private ChippedDiscovery() {}

    /** One accepted parent block and the shapes it gets. */
    record Accepted(ResourceLocation id, DiscoveryRules.Kind kind, List<VariantShape> shapes) {}

    /** One rejected block and why. */
    record Rejected(ResourceLocation id, String family, String reason) {}

    /** Everything the provider needs to write the list and the report. */
    record Result(
            Map<String, List<Accepted>> acceptedByFamily, // family (base block ID) -> accepted parents
            Map<String, Accepted> plainByFamily,          // family -> its base block, if that lacks a shape
            Map<String, Integer> totalByFamily,           // family -> all Chipped blocks in it
            List<Rejected> rejected) {}

    static Result run() {
        Map<String, List<Accepted>> accepted = new TreeMap<>();
        Map<String, Integer> totals = new TreeMap<>();
        List<Rejected> rejected = new ArrayList<>();
        Set<ResourceLocation> seen = new HashSet<>();

        for (ChippedPaletteRegistry<?> palette : findPalettes()) {
            String family = BuiltInRegistries.BLOCK.getKey((Block) palette.getBase()).toString();
            accepted.computeIfAbsent(family, f -> new ArrayList<>());

            for (var entry : palette.getEntries()) {
                Block block = (Block) entry.get();
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                if (!seen.add(id)) continue; // a block listed by two palettes counts once
                totals.merge(family, 1, Integer::sum);

                String reason = rejectReason(id, block);
                if (reason == null) {
                    DiscoveryRules.Kind kind = DiscoveryRules.kindOf(block);
                    // An INCLUDE override has no supported class; treat it as a plain block.
                    accepted.get(family).add(new Accepted(id, kind != null ? kind : DiscoveryRules.Kind.PLAIN,
                            List.of(VariantShape.values())));
                } else {
                    rejected.add(new Rejected(id, family, reason));
                }
            }
        }

        // Cross-check: any chipped:* block that no palette mentions (workbenches,
        // torches, ...) is listed in the report so nothing is skipped silently.
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals("chipped") && !seen.contains(id)) {
                rejected.add(new Rejected(id, "(none)", "not in a Chipped palette"));
            }
        }

        Map<String, Accepted> plain = findPlain(accepted, rejected);
        accepted.values().forEach(list -> list.sort((a, b) -> a.id().compareTo(b.id())));
        rejected.sort((a, b) -> a.id().compareTo(b.id()));
        return new Result(accepted, plain, totals, rejected);
    }

    /** The base blocks that need variants of their own. A base block we can't wrap is reported like any other. */
    private static Map<String, Accepted> findPlain(Map<String, List<Accepted>> accepted, List<Rejected> rejected) {
        Map<String, Accepted> plain = new TreeMap<>();
        accepted.forEach((family, parents) -> {
            if (parents.isEmpty()) return;
            ResourceLocation id = ResourceLocation.parse(family);
            List<VariantShape> missing = Arrays.stream(VariantShape.values())
                    .filter(shape -> PlainShapes.find(id, shape) == null).toList();
            if (missing.isEmpty()) return;
            Block block = BuiltInRegistries.BLOCK.get(id);
            String reason = rejectReason(id, block);
            if (reason == null) plain.put(family, new Accepted(id, DiscoveryRules.kindOf(block), missing));
            else rejected.add(new Rejected(id, family, "base block: " + reason));
        });
        return plain;
    }

    /** Returns null if the block is accepted, otherwise a short reason. */
    private static String rejectReason(ResourceLocation id, Block block) {
        String path = id.getPath();
        if (DiscoveryRules.EXCLUDE.contains(path)) return "explicit exclude";

        // Block entities (chests, signs, ...) have behavior a slab can't copy.
        if (block instanceof EntityBlock) return "has a block entity";

        BlockState state = block.defaultBlockState();
        // Only normal JSON-model blocks; skips invisible or entity-rendered blocks.
        if (state.getRenderShape() != RenderShape.MODEL) return "render shape " + state.getRenderShape();
        // Full-cube check, both for the outline and the collision box. This rules out
        // plants, carpets, lanterns, bars, panes and anything already slab- or stair-shaped.
        // EmptyBlockGetter is a fake empty world, so shapes that depend on neighbors use defaults.
        if (!Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
                || (!DiscoveryRules.mayHaveLowCollision(block)
                        && !Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)))) {
            return "not a full cube";
        }

        if (DiscoveryRules.kindOf(block) == null && !DiscoveryRules.INCLUDE.contains(path)) {
            return "unsupported class " + block.getClass().getName();
        }
        return null;
    }

    /** Every public static ChippedPaletteRegistry field on Chipped's ModBlocks. */
    private static List<ChippedPaletteRegistry<?>> findPalettes() {
        List<ChippedPaletteRegistry<?>> palettes = new ArrayList<>();
        for (Field field : ModBlocks.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    && ChippedPaletteRegistry.class.isAssignableFrom(field.getType())) {
                try {
                    palettes.add((ChippedPaletteRegistry<?>) field.get(null));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Can't read Chipped palette " + field.getName(), e);
                }
            }
        }
        if (palettes.isEmpty()) {
            // Fail loudly: an empty list would mean "delete every variant" if shipped.
            throw new IllegalStateException("Found no Chipped palettes; did Chipped's API change?");
        }
        return palettes;
    }

    /** Counts Chipped's accepted parents by kind, for the report. */
    static Map<DiscoveryRules.Kind, Integer> countKinds(Result result) {
        Map<DiscoveryRules.Kind, Integer> counts = new EnumMap<>(DiscoveryRules.Kind.class);
        result.acceptedByFamily().values().forEach(list ->
                list.forEach(a -> counts.merge(a.kind(), 1, Integer::sum)));
        return counts;
    }
}
