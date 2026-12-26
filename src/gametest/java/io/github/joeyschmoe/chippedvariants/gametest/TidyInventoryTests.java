package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import earth.terrarium.chipped.common.menus.WorkbenchMenuProvider;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.tidy.Tidy;
import io.github.joeyschmoe.chippedvariants.tidy.TidyNetwork;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The tidy keys change players' items, so each case says exactly what must be in which slot afterwards.
 * Every other slot, the cursor, the 2x2 grid, the chest and the ground must stay as they were. All
 * messages go through the game's real network code. The expected items are written out by hand here,
 * not looked up with the code being tested.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class TidyInventoryTests {
    private static final String ANGRY_SLAB = "chipped_variants:chipped_angry_stone_slab";
    private static final String CARVED_SLAB = "chipped_variants:chipped_carved_stone_slab";
    private static final String AMETHYST_SLAB = "chipped_variants:chipped_amethyst_block_bricks_slab";
    private static final String PLAIN_AMETHYST_SLAB = "chipped_variants:minecraft_amethyst_block_slab";
    private static final String SLAB = "minecraft:stone_slab";

    /** Patterned item -> plain item, one or two of every kind. */
    private static final Map<String, String> PAIRS = new TreeMap<>(Map.of(
            ANGRY_SLAB, SLAB,
            CARVED_SLAB, SLAB,
            "chipped_variants:chipped_angry_stone_stairs", "minecraft:stone_stairs",
            "chipped_variants:chipped_angry_stone_vertical_slab", "quark:stone_vertical_slab",
            "chipped:angry_stone", "minecraft:stone",
            AMETHYST_SLAB, PLAIN_AMETHYST_SLAB,
            "chipped:barred_oak_door", "minecraft:oak_door",
            "chipped:acacia_barrel", "minecraft:barrel",
            "chipped:big_lantern", "minecraft:lantern"));

    /** Shift+V. */
    @GameTest(template = "empty")
    public static void tidyStack(GameTestHelper helper) {
        Problems problems = new Problems();
        for (int slot : new int[] {0, 8, 9, 35}) {
            run(helper, problems, "slot " + slot, s -> {
                put(s, slot, 40, ANGRY_SLAB);
                put(s, 20, 30, CARVED_SLAB); // only the chosen stack changes
            }, s -> one(s, true, slot), 1, Map.of("slot " + slot, "40 " + SLAB));
        }
        run(helper, problems, "stays in its slot, next to plain stacks", s -> {
            put(s, 0, 10, ANGRY_SLAB);
            put(s, 9, 10, ANGRY_SLAB);
            put(s, 1, 30, SLAB);
        }, s -> {
            one(s, true, 9);
            s.channel.outboundMessages().clear();
            one(s, true, 0);
        }, 1, Map.of("slot 0", "10 " + SLAB, "slot 9", "10 " + SLAB));
        run(helper, problems, "chest open, slot of the inventory", s -> {
            put(s, 0, 10, ANGRY_SLAB);
            s.chest(4, item(ANGRY_SLAB), 64);
        }, s -> one(s, true, 0), 1, Map.of("slot 0", "10 " + SLAB));

        // From a chest: a normal shift-click, which fills the hotbar from the right.
        run(helper, problems, "chest", s -> s.chest(4, item(ANGRY_SLAB), 64), s -> one(s, false, 4), 1,
                Map.of("chest 4", "", "slot 8", "64 " + SLAB));
        run(helper, problems, "chest, arrives in two stacks", s -> {
            put(s, 5, 40, ANGRY_SLAB);
            s.chest(4, item(ANGRY_SLAB), 64);
        }, s -> one(s, false, 4), 2, Map.of("chest 4", "", "slot 5", "64 " + SLAB, "slot 8", "40 " + SLAB));
        run(helper, problems, "chest, only part fits", s -> {
            s.fillInventory();
            put(s, 5, 40, ANGRY_SLAB);
            s.chest(4, item(ANGRY_SLAB), 64);
        }, s -> one(s, false, 4), 1, Map.of("chest 4", "40 " + ANGRY_SLAB, "slot 5", "64 " + SLAB));
        problems.finish(helper);
    }

    /** Alt+V. */
    @GameTest(template = "empty")
    public static void tidyEverything(GameTestHelper helper) {
        Problems problems = new Problems();
        Map<String, String> everyKind = new HashMap<>();
        run(helper, problems, "one of each kind", s -> {
            int slot = 0;
            for (Map.Entry<String, String> pair : PAIRS.entrySet()) {
                if (pair.getKey().equals(CARVED_SLAB)) continue;
                put(s, slot, slot + 1, pair.getKey());
                everyKind.put("slot " + slot, (slot + 1) + " " + pair.getValue());
                slot++;
            }
        }, TidyInventoryTests::all, PAIRS.size() - 1, everyKind);
        run(helper, problems, "two patterns, over 64", s -> {
            put(s, 3, 40, ANGRY_SLAB);
            put(s, 30, 40, CARVED_SLAB);
        }, TidyInventoryTests::all, 2, Map.of("slot 3", "64 " + SLAB, "slot 30", "16 " + SLAB));
        run(helper, problems, "four stacks into one", s -> {
            for (int slot : new int[] {2, 9, 17, 35}) put(s, slot, 16, slot == 9 ? CARVED_SLAB : ANGRY_SLAB);
        }, TidyInventoryTests::all, 4, Map.of("slot 2", "64 " + SLAB, "slot 9", "", "slot 17", "", "slot 35", ""));
        run(helper, problems, "plain stacks are filled but don't move", s -> {
            put(s, 5, 10, ANGRY_SLAB);
            put(s, 1, 20, SLAB);
            put(s, 20, 60, SLAB);
            put(s, 21, 5, PLAIN_AMETHYST_SLAB);
            put(s, 22, 5, PLAIN_AMETHYST_SLAB);
        }, TidyInventoryTests::all, 1, Map.of("slot 5", "", "slot 1", "30 " + SLAB));
        run(helper, problems, "the held stack stays and is filled first", s -> {
            s.player.getInventory().selected = 3;
            put(s, 1, 20, SLAB);
            put(s, 2, 5, CARVED_SLAB);
            put(s, 3, 10, ANGRY_SLAB);
            put(s, 20, 30, CARVED_SLAB);
        }, TidyInventoryTests::all, 3, Map.of("slot 2", "", "slot 3", "45 " + SLAB, "slot 20", ""));
        run(helper, problems, "a held plain stack is filled, the rest goes on", s -> {
            s.player.getInventory().selected = 8;
            put(s, 1, 20, SLAB);
            put(s, 4, 20, ANGRY_SLAB);
            put(s, 8, 50, SLAB);
        }, TidyInventoryTests::all, 1, Map.of("slot 1", "26 " + SLAB, "slot 4", "", "slot 8", "64 " + SLAB));
        Map<String, String> full = new HashMap<>();
        run(helper, problems, "full inventory", s -> {
            for (int slot = 0; slot < 36; slot++) {
                put(s, slot, 64, slot % 2 == 0 ? ANGRY_SLAB : AMETHYST_SLAB);
                full.put("slot " + slot, "64 " + (slot % 2 == 0 ? SLAB : PLAIN_AMETHYST_SLAB));
            }
        }, TidyInventoryTests::all, 36, full);
        run(helper, problems, "extra data", s -> {
            put(s, 0, 10, ANGRY_SLAB);
            s.player.getInventory().getItem(0).set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
            put(s, 1, 1, "chipped:acacia_barrel");
            s.player.getInventory().getItem(1).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 7))));
            put(s, 2, 10, ANGRY_SLAB);
            put(s, 3, 10, SLAB);
            s.player.getInventory().getItem(3).set(DataComponents.CUSTOM_NAME, Component.literal("Also mine"));
        }, TidyInventoryTests::all, 1, Map.of("slot 2", "10 " + SLAB));
        run(helper, problems, "armor, offhand, cursor and grid", s -> {
            for (int slot = 0; slot < 41; slot++) if (slot == 0 || slot >= 36) put(s, slot, 10, ANGRY_SLAB);
            s.player.containerMenu.setCarried(new ItemStack(item(ANGRY_SLAB), 10));
            s.player.inventoryMenu.getCraftSlots().setItem(2, new ItemStack(item(CARVED_SLAB), 10));
        }, TidyInventoryTests::all, 1, Map.of("slot 0", "10 " + SLAB));
        run(helper, problems, "open chest", s -> {
            put(s, 0, 10, ANGRY_SLAB);
            s.chest(4, item(ANGRY_SLAB), 10);
        }, TidyInventoryTests::all, 1, Map.of("slot 0", "10 " + SLAB));
        problems.finish(helper);
    }

    /**
     * In Chipped's workbench the selected stack must stay as it is, or the screen shows the wrong thing.
     * Crafting afterwards must still change that stack, and only that one.
     */
    @GameTest(template = "empty")
    public static void tidyWorkbench(GameTestHelper helper) {
        Problems problems = new Problems();
        Consumer<Scene> stacks = s -> {
            put(s, 1, 10, ANGRY_SLAB);
            put(s, 9, 20, ANGRY_SLAB);
            put(s, 10, 5, CARVED_SLAB);
        };
        run(helper, problems, "nothing selected", stacks.andThen(s -> workbench(s, -1)), TidyInventoryTests::all, 3,
                Map.of("slot 1", "35 " + SLAB, "slot 9", "", "slot 10", ""));
        run(helper, problems, "selected, everything", stacks.andThen(s -> workbench(s, 1)), s -> {
            all(s);
            craft(problems, s, ANGRY_SLAB, CARVED_SLAB);
        }, 2, Map.of("slot 1", "10 " + CARVED_SLAB, "slot 9", "25 " + SLAB, "slot 10", ""));
        nothing(helper, problems, "selected, that stack", stacks.andThen(s -> workbench(s, 1)), s -> one(s, true, 1));
        run(helper, problems, "selected, another stack", stacks.andThen(s -> workbench(s, 1)), s -> {
            one(s, true, 9);
            craft(problems, s, ANGRY_SLAB, CARVED_SLAB);
        }, 1, Map.of("slot 1", "10 " + CARVED_SLAB, "slot 9", "20 " + SLAB));
        run(helper, problems, "a plain stack is selected and filled", s -> {
            put(s, 1, 10, SLAB);
            put(s, 9, 20, ANGRY_SLAB);
            workbench(s, 1);
        }, s -> {
            all(s);
            craft(problems, s, SLAB, CARVED_SLAB);
        }, 1, Map.of("slot 1", "30 " + CARVED_SLAB, "slot 9", ""));
        problems.finish(helper);
    }

    /** Opens Chipped's workbench and clicks the stack in this inventory slot, unless it's -1. */
    private static void workbench(Scene scene, int slot) {
        scene.player.openMenu(new WorkbenchMenuProvider(Component.literal("Workbench")));
        if (!(scene.player.containerMenu instanceof WorkbenchMenu menu)) throw new IllegalStateException("The workbench should be open");
        if (slot < 0) return;
        int menuSlot = menu.slots.stream().filter(s -> s.getContainerSlot() == slot).findFirst().orElseThrow().index;
        menu.clicked(menuSlot, 0, ClickType.PICKUP, scene.player);
    }

    /** Checks that this item is still selected, then crafts the other one, as the button in the workbench does. */
    private static void craft(Problems problems, Scene scene, String selected, String result) {
        WorkbenchMenu menu = (WorkbenchMenu) scene.player.containerMenu;
        problems.check(id(menu.selectedStack()).equals(selected), "Selected in the workbench: " + menu.selectedStack() + ", not " + selected);
        menu.craft(new ItemStack(item(result)), false);
    }

    /** In creative mode the client must be told about every slot directly: see TidyNetwork.convert. */
    @GameTest(template = "empty")
    public static void tidyCreative(GameTestHelper helper) {
        Problems problems = new Problems();
        Scene scene = new Scene(helper);
        try {
            scene.player.setGameMode(GameType.CREATIVE);
            put(scene, 0, 40, ANGRY_SLAB);
            put(scene, 20, 40, CARVED_SLAB);
            put(scene, 30, 40, AMETHYST_SLAB);
            Map<Integer, String> client = new TreeMap<>(Map.of(0, "40 " + ANGRY_SLAB, 20, "40 " + CARVED_SLAB, 30, "40 " + AMETHYST_SLAB));
            scene.channel.outboundMessages().clear();
            all(scene);
            for (Object packet : scene.channel.outboundMessages()) {
                // -2 = a slot of the player's inventory, whatever screen is open.
                if (!(packet instanceof ClientboundContainerSetSlotPacket slot) || slot.getContainerId() != -2) continue;
                if (slot.getItem().isEmpty()) client.remove(slot.getSlot());
                else client.put(slot.getSlot(), slot.getItem().getCount() + " " + id(slot.getItem()));
            }
            problems.check(client.equals(Map.of(0, "64 " + SLAB, 20, "16 " + SLAB, 30, "40 " + PLAIN_AMETHYST_SLAB)),
                    "The client's inventory afterwards: " + client);
        } finally {
            scene.close();
        }
        problems.finish(helper);
    }

    /** Everything that must do nothing at all. A modified client can send any numbers it likes. */
    @GameTest(template = "empty")
    public static void tidyRefused(GameTestHelper helper) {
        Problems problems = new Problems();
        Consumer<Scene> slabs = s -> {
            for (int slot : new int[] {0, 36, 40}) put(s, slot, 10, ANGRY_SLAB);
        };
        for (int slot : new int[] {-1, 36, 40, 41, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            nothing(helper, problems, "wrong slot " + slot, slabs, s -> one(s, true, slot));
        }
        for (int slot : new int[] {-1, -999, 63, 1000}) {
            nothing(helper, problems, "wrong chest slot " + slot, slabs.andThen(s -> s.chest(4, item(ANGRY_SLAB), 10)), s -> one(s, false, slot));
        }
        nothing(helper, problems, "empty slot", slabs, s -> one(s, true, 1));
        nothing(helper, problems, "nothing to convert", s -> {
            put(s, 0, 10, SLAB);
            put(s, 1, 10, SLAB);
            put(s, 2, 10, "minecraft:stick");
            put(s, 3, 10, PLAIN_AMETHYST_SLAB);
        }, TidyInventoryTests::all);
        for (boolean everything : new boolean[] {false, true}) {
            Consumer<Scene> press = everything ? TidyInventoryTests::all : s -> one(s, true, 0);
            String key = everything ? ", everything" : ", one stack";
            nothing(helper, problems, "spectator" + key, slabs.andThen(s -> s.player.spectator = true), press);
            nothing(helper, problems, "message about an older screen" + key, slabs, s -> {
                int old = s.player.containerMenu.containerId + 1;
                s.send(everything ? new TidyNetwork.All(old) : new TidyNetwork.One(old, true, 0));
            });
        }

        // Nothing may leave the chest unless it can be converted.
        nothing(helper, problems, "chest, plain item", s -> s.chest(4, item(SLAB), 10), s -> one(s, false, 4));
        nothing(helper, problems, "chest, other item", s -> s.chest(4, Items.STICK, 10), s -> one(s, false, 4));
        nothing(helper, problems, "chest, renamed", s -> {
            s.chest(4, item(ANGRY_SLAB), 10);
            s.chest.getItem(4).set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
        }, s -> one(s, false, 4));
        nothing(helper, problems, "chest, inventory full", s -> {
            s.chest(4, item(ANGRY_SLAB), 10);
            s.fillInventory();
        }, s -> one(s, false, 4));
        nothing(helper, problems, "chest, too far away", s -> {
            s.chest(4, item(ANGRY_SLAB), 10);
            s.chestInReach = false;
        }, s -> one(s, false, 4));
        // The result of a recipe isn't a real stack yet: taking it would craft.
        nothing(helper, problems, "result of the 2x2 grid", s ->
                s.player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(item("chipped_variants:chipped_angry_stone_vertical_slab"), 30)), s -> {
            problems.check(s.player.inventoryMenu.getSlot(0).getItem().is(item(ANGRY_SLAB)), "Test setup: the grid should show a slab");
            one(s, false, 0);
        });

        // No Chipped item has a plain form with smaller stacks, so this one is made up.
        run(helper, problems, "plain form with smaller stacks", s -> {
            put(s, 0, 17, ANGRY_SLAB);
            put(s, 1, 16, ANGRY_SLAB);
        }, s -> Tidy.convert(s.player.getInventory(), List.of(0, 1), Map.of(item(ANGRY_SLAB), Items.ENDER_PEARL)), 0,
                Map.of("slot 1", "16 minecraft:ender_pearl"));
        problems.finish(helper);
    }

    /** Hundreds of random inventories, for combinations nobody thought of. The seed is fixed, so a failure can be repeated. */
    @GameTest(template = "empty")
    public static void tidyRandom(GameTestHelper helper) {
        Problems problems = new Problems();
        RandomSource random = RandomSource.create(20261226);
        List<String> patterned = List.copyOf(PAIRS.keySet());
        Scene scene = new Scene(helper);
        try {
            for (int round = 0; round < 500; round++) {
                Inventory inventory = scene.player.getInventory();
                inventory.clearContent();
                inventory.selected = random.nextInt(9);
                int kinds = 1 + random.nextInt(patterned.size()); // few kinds: many stacks that can join
                boolean[] stays = new boolean[36];
                for (int slot = 0; slot < 36; slot++) {
                    if (random.nextInt(5) == 0) continue;
                    String id = patterned.get(random.nextInt(kinds));
                    boolean plain = random.nextInt(3) == 0;
                    put(scene, slot, random.nextInt(3) == 0 ? 64 : 1 + random.nextInt(64), plain ? PAIRS.get(id) : id);
                    boolean named = random.nextInt(8) == 0;
                    if (named) inventory.getItem(slot).set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
                    stays[slot] = plain || named;
                }
                List<ItemStack> before = inventory.items.stream().map(ItemStack::copy).toList();
                all(scene);
                List<ItemStack> after = inventory.items;

                String name = "Round " + round;
                problems.check(plainTotals(before).equals(plainTotals(after)), name + ": items before " + before + ", after " + after);
                Map<Item, Integer> notFull = new HashMap<>(); // stacks that could still be joined, per item
                Map<Item, Integer> leftOver = new HashMap<>(); // the converted ones among them
                for (int slot = 0; slot < 36; slot++) {
                    ItemStack was = before.get(slot), is = after.get(slot);
                    String change = name + ", slot " + slot + ": " + was + " became " + is;
                    problems.check(is.getCount() <= is.getMaxStackSize(), change + ", more than fits");
                    if (stays[slot]) {
                        boolean named = was.has(DataComponents.CUSTOM_NAME);
                        problems.check(ItemStack.isSameItemSameComponents(was, is)
                                && (named ? is.getCount() == was.getCount() : is.getCount() >= was.getCount()), change + ", but should stay");
                    } else {
                        problems.check(!PAIRS.containsKey(id(is)), change + ", still patterned");
                        problems.check(!was.isEmpty() || is.isEmpty(), change + ", in an empty slot");
                        problems.check(slot != inventory.selected || is.getCount() >= was.getCount(), change + ", but the player holds it");
                    }
                    if (is.isEmpty() || !is.isComponentsPatchEmpty() || is.getCount() == is.getMaxStackSize()) continue;
                    notFull.merge(is.getItem(), 1, Integer::sum);
                    if (!stays[slot] && slot != inventory.selected) leftOver.merge(is.getItem(), 1, Integer::sum);
                }
                leftOver.forEach((item, count) -> problems.check(notFull.get(item) == 1, name + ": " + item + " could be joined further: " + after));
            }
        } finally {
            scene.close();
        }
        problems.finish(helper);
    }

    /** What the player owns, counting patterned items as their plain form. Named items count separately. */
    private static Map<String, Integer> plainTotals(List<ItemStack> stacks) {
        Map<String, Integer> totals = new TreeMap<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            String key = stack.has(DataComponents.CUSTOM_NAME) ? "named " + id(stack) : PAIRS.getOrDefault(id(stack), id(stack));
            totals.merge(key, stack.getCount(), Integer::sum);
        }
        return totals;
    }

    private static void nothing(GameTestHelper helper, Problems problems, String name, Consumer<Scene> setup, Consumer<Scene> press) {
        run(helper, problems, name, setup, press, 0, Map.of());
    }

    /**
     * @param converted the number of stacks the player must be told about; 0 means no message at all
     * @param changes   what the changed places must contain afterwards; "" means empty
     */
    private static void run(GameTestHelper helper, Problems problems, String name, Consumer<Scene> setup, Consumer<Scene> press,
                            int converted, Map<String, String> changes) {
        Scene scene = new Scene(helper);
        try {
            setup.accept(scene);
            Map<String, String> expected = contents(scene);
            scene.channel.outboundMessages().clear();
            press.accept(scene);
            changes.forEach((place, stack) -> {
                if (stack.isEmpty()) expected.remove(place);
                else expected.put(place, stack);
            });
            Map<String, String> actual = contents(scene);
            problems.check(actual.equals(expected), name + ": expected " + expected + ", but got " + actual);

            List<Component> messages = scene.channel.outboundMessages().stream()
                    .filter(ClientboundSystemChatPacket.class::isInstance).map(packet -> ((ClientboundSystemChatPacket) packet).content()).toList();
            boolean told = converted == 0 ? messages.isEmpty() : messages.size() == 1
                    && messages.getFirst().getContents() instanceof TranslatableContents text
                    && (converted == 1 ? text.getKey().equals("message.chipped_variants.tidied_one")
                    : text.getKey().equals("message.chipped_variants.tidied") && List.of(text.getArgs()).equals(List.of(converted)));
            problems.check(told, name + ": should report " + converted + " stacks, but said " + messages);
        } catch (RuntimeException e) {
            problems.check(false, name + ": " + e);
        } finally {
            scene.close();
        }
    }

    /** Everything that exists and where it is, e.g. "slot 3" -> "40 minecraft:stone_slab". Empty places are left out. */
    private static Map<String, String> contents(Scene scene) {
        Map<String, String> contents = new LinkedHashMap<>();
        Inventory inventory = scene.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) add(contents, "slot " + i, inventory.getItem(i));
        for (int i = 0; i < 27; i++) add(contents, "chest " + i, scene.chest.getItem(i));
        for (int i = 0; i < 4; i++) add(contents, "grid " + i, scene.player.inventoryMenu.getCraftSlots().getItem(i));
        add(contents, "cursor", scene.player.containerMenu.getCarried());
        List<ItemStack> ground = scene.dropped().stream().map(entity -> entity.getItem()).toList();
        for (int i = 0; i < ground.size(); i++) add(contents, "ground " + i, ground.get(i));
        return contents;
    }

    private static void add(Map<String, String> contents, String place, ItemStack stack) {
        if (stack.isEmpty()) return;
        contents.put(place, stack.getCount() + " " + id(stack) + (stack.isComponentsPatchEmpty() ? "" : " " + stack.getComponentsPatch()));
    }

    private static void one(Scene scene, boolean inInventory, int slot) {
        scene.send(new TidyNetwork.One(scene.player.containerMenu.containerId, inInventory, slot));
    }

    private static void all(Scene scene) {
        scene.send(new TidyNetwork.All(scene.player.containerMenu.containerId));
    }

    private static void put(Scene scene, int slot, int count, String id) {
        scene.inventory(slot, item(id), count);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("No item " + id));
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
