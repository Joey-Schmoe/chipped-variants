package io.github.joeyschmoe.chippedvariants.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.chisel.ChiselItem;
import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import io.github.joeyschmoe.chippedvariants.variant.VariantList;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import io.github.joeyschmoe.chippedvariants.variant.VariantSlabBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantStairBlock;
import io.github.joeyschmoe.chippedvariants.variant.VariantVerticalSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers every variant block, its item, and the creative tab.
 *
 * How DeferredRegister works: register(...) here only records a name and a
 * "supplier" (a function that builds the block later). NeoForge calls the
 * suppliers during its registry event. Our mod loads AFTER Chipped
 * (neoforge.mods.toml), so by then every Chipped parent block exists.
 */
public final class VariantRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ChippedVariants.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ChippedVariants.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ChippedVariants.MOD_ID);

    /** One registered variant: where it came from, its shape, and handles to its block and item. */
    public record Registered(VariantList.Entry entry, VariantShape shape,
                             DeferredBlock<Block> block, DeferredItem<BlockItem> item) {}

    /** The Chipped Chisel. Like the block IDs, its ID is permanent once a build has been on the server. */
    public static final DeferredItem<ChiselItem> CHISEL =
            ITEMS.registerItem("chipped_chisel", ChiselItem::new, new Item.Properties().stacksTo(1));

    private static final List<Registered> VARIANTS = new ArrayList<>();

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("variants",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + ChippedVariants.MOD_ID))
                    .icon(() -> VARIANTS.isEmpty()
                            ? new ItemStack(Items.STONE_SLAB)
                            : new ItemStack(VARIANTS.getFirst().item().get()))
                    // List order: families by ID, parents by ID, then slab, stairs, vertical slab.
                    // So the tab is grouped by base block, as planned.
                    // PARENT_TAB_ONLY: shown in our tab but left out of the creative search
                    // tab, so thousands of variants don't flood every creative search.
                    .displayItems((params, output) -> VARIANTS.forEach(v ->
                            output.accept(v.item().get(), CreativeModeTab.TabVisibility.PARENT_TAB_ONLY)))
                    .build());

    private VariantRegistry() {}

    /** Every registered variant, in list order. */
    public static List<Registered> variants() {
        return Collections.unmodifiableList(VARIANTS);
    }

    public static void register(IEventBus modBus, boolean allowMissingList) {
        for (VariantList.Entry entry : VariantList.load(allowMissingList)) {
            for (VariantShape shape : entry.shapes()) {
                ResourceLocation id = shape.idFor(entry.parent());
                DeferredBlock<Block> block = BLOCKS.register(id.getPath(), () -> create(id, entry.parent(), shape));
                DeferredItem<BlockItem> item = ITEMS.registerSimpleBlockItem(block);
                VARIANTS.add(new Registered(entry, shape, block, item));
            }
        }
        ChippedVariants.LOGGER.info("Registering {} variant blocks", VARIANTS.size());

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(VariantRegistry::checkLootTables);
        // ServerStartedEvent fires on NeoForge's game bus, not our mod bus.
        NeoForge.EVENT_BUS.addListener(VariantRegistry::checkLootTablesLoaded);
    }

    /** Builds one variant block. Runs inside NeoForge's block registry event. */
    private static Block create(ResourceLocation id, ResourceLocation parentId, VariantShape shape) {
        Block parent = BuiltInRegistries.BLOCK.getOptional(parentId).orElseThrow(() ->
                new IllegalStateException("Parent block " + parentId + " doesn't exist. Did Chipped change? Rerun runDiscover."));

        // Copy everything from the parent: hardness, blast resistance, sound, light,
        // map color, tool requirement, transparency flags.
        BlockBehaviour.Properties props = BlockBehaviour.Properties.ofFullCopy(parent);

        // ofFullCopy also copies the parent's loot-table override, and every Chipped
        // block uses noLootTable() (Chipped makes its blocks drop themselves with a
        // mixin that only covers the "chipped" namespace). Copied as-is, our variants
        // would drop nothing. Properties has no public way to clear it in 1.21.1,
        // so the block classes set their own table, chipped_variants:blocks/<id>.
        ResourceKey<LootTable> lootTable = ResourceKey.create(Registries.LOOT_TABLE, id.withPrefix("blocks/"));

        // Map color and light level are functions of the block state, and Minecraft
        // runs them while building each of our states. A parent's function can read
        // its own properties: logs pick their map color from "axis". Our blocks don't have
        // those, so the copied function would crash. Ask the parent instead, with its
        // state that points the same way. (These run while our block is still being
        // constructed, so they must not use its fields.)
        props.mapColor(state -> PatternState.seenFromAbove(parent, state).getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        props.lightLevel(state -> PatternState.parentState(parent, state).getLightEmission());
        copyFullBlockRules(props, parent);

        return switch (shape) {
            case SLAB -> new VariantSlabBlock(parent, props, lootTable);
            case STAIRS -> new VariantStairBlock(parent, props, lootTable);
            case VERTICAL_SLAB -> new VariantVerticalSlabBlock(parent, props, lootTable);
        };
    }

    /**
     * Four rules that only make sense for a block that fills its whole space. Mud and soul sand answer
     * "always yes", because their collision box is a bit low. Copied as-is, their slabs and stairs
     * pushed players around and turned the screen black for anyone standing next to them.
     *
     * So: variants that fill the block (double slabs) follow the parent, all others say no. Mobs may
     * also spawn on top slabs and the like, as on vanilla's, if the parent allows it.
     */
    private static void copyFullBlockRules(BlockBehaviour.Properties props, Block parent) {
        props.isSuffocating((state, level, pos) -> state.isCollisionShapeFullBlock(level, pos)
                && PatternState.parentState(parent, state).isSuffocating(level, pos));
        props.isViewBlocking((state, level, pos) -> state.isCollisionShapeFullBlock(level, pos)
                && PatternState.parentState(parent, state).isViewBlocking(level, pos));
        props.isRedstoneConductor((state, level, pos) -> state.isCollisionShapeFullBlock(level, pos)
                && PatternState.parentState(parent, state).isRedstoneConductor(level, pos));
        props.isValidSpawn((state, level, pos, mob) -> state.isFaceSturdy(level, pos, Direction.UP)
                && PatternState.parentState(parent, state).isValidSpawn(level, pos, mob));
    }

    /**
     * Safety check: every variant must use its own loot table
     * (chipped_variants:blocks/<id>). The first test run without the fix in
     * create() failed here for all 10,682 variants, so this guards a real trap:
     * we find out at startup instead of from players losing blocks.
     */
    private static void checkLootTables(FMLCommonSetupEvent event) {
        List<String> wrong = new ArrayList<>();
        for (Registered v : VARIANTS) {
            ResourceLocation expected = v.block().getId().withPrefix("blocks/");
            ResourceLocation actual = v.block().get().getLootTable().location();
            if (!actual.equals(expected)) wrong.add(v.block().getId() + " -> " + actual);
        }
        if (!wrong.isEmpty()) {
            throw new IllegalStateException(wrong.size() + " variants inherited a parent's loot table, e.g. "
                    + wrong.subList(0, Math.min(5, wrong.size())));
        }
    }

    /**
     * Second safety check, once the server has loaded its data: every variant's
     * loot table file must actually exist. checkLootTables() only checks the
     * name a block points at. If runDiscover added blocks and runData wasn't
     * rerun, those blocks would have no loot file and silently drop nothing.
     *
     * This logs an error instead of crashing: the cause could also be a data
     * pack, and a server that won't start is worse than a loud log line.
     * Runs on dedicated servers and in singleplayer (which has a built-in server).
     */
    private static void checkLootTablesLoaded(ServerStartedEvent event) {
        Set<ResourceLocation> loaded = new HashSet<>(
                event.getServer().reloadableRegistries().getKeys(Registries.LOOT_TABLE));
        List<ResourceLocation> missing = new ArrayList<>();
        for (Registered v : VARIANTS) {
            ResourceLocation table = v.block().get().getLootTable().location();
            if (!loaded.contains(table)) missing.add(table);
        }
        if (missing.isEmpty()) {
            ChippedVariants.LOGGER.info("All {} variant loot tables are loaded", VARIANTS.size());
        } else {
            ChippedVariants.LOGGER.error("{} variants have no loot table and will drop nothing when broken, e.g. {}. "
                    + "Rerun runData after runDiscover.", missing.size(), missing.subList(0, Math.min(5, missing.size())));
        }
    }
}
