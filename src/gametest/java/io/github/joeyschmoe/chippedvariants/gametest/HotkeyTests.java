package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The server's side of the hotkey, which moves players' items around. Every case sends the real
 * message through the game's network code, then checks that no item was lost or duplicated.
 * A modified client can send any numbers it likes, so wrong ones are tested too.
 */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class HotkeyTests {
    private static final int NOTHING_OPENS = -1;

    @GameTest(template = "empty")
    public static void hotkey(GameTestHelper helper) {
        Problems problems = new Problems();
        Item slab = first(VariantShape.SLAB);
        Item vertical = first(VariantShape.VERTICAL_SLAB);

        // From the player's own inventory. The last argument is how many the selected stack must hold.
        for (int slot : new int[] {0, 8, 9, 35}) {
            run(helper, problems, "inventory slot " + slot, s -> s.inventory(slot, slab, 10), s -> press(s, true, slot), 10);
        }
        for (int slot : new int[] {-1, 36, 40, 41, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            run(helper, problems, "wrong inventory slot " + slot, s -> {
                s.inventory(0, slab, 10);
                s.inventory(40, slab, 5); // the offhand, which the workbench can't show
            }, s -> press(s, true, slot), NOTHING_OPENS);
        }
        run(helper, problems, "empty slot", s -> s.inventory(0, slab, 10), s -> press(s, true, 1), NOTHING_OPENS);
        run(helper, problems, "item without patterns", s -> s.inventory(0, Items.STICK, 10), s -> press(s, true, 0), NOTHING_OPENS);
        run(helper, problems, "spectator", s -> {
            s.inventory(0, slab, 10);
            s.player.spectator = true;
        }, s -> press(s, true, 0), NOTHING_OPENS);

        // Items on the cursor or in the 2x2 grid must come back when the old screen closes.
        run(helper, problems, "items on the cursor", s -> {
            s.inventory(0, slab, 10);
            s.player.containerMenu.setCarried(new ItemStack(Items.STICK, 30));
        }, s -> press(s, true, 0), 10);
        run(helper, problems, "items in the 2x2 grid", s -> {
            s.inventory(0, slab, 10);
            s.player.inventoryMenu.getCraftSlots().setItem(2, new ItemStack(Items.STICK, 30));
        }, s -> press(s, true, 0), 10);
        run(helper, problems, "cursor and grid with a full inventory", s -> {
            s.fillInventory();
            s.inventory(0, slab, 10);
            s.player.containerMenu.setCarried(new ItemStack(Items.DIAMOND, 30));
            s.player.inventoryMenu.getCraftSlots().setItem(2, new ItemStack(Items.EMERALD, 30));
        }, s -> press(s, true, 0), 10);
        // The result of a recipe isn't a real stack yet: taking it would craft.
        run(helper, problems, "result of the 2x2 grid", s ->
                s.player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(vertical, 30)), s -> {
            problems.check(!s.player.inventoryMenu.getSlot(0).getItem().isEmpty(), "Test setup: the grid should show a result");
            press(s, false, 0);
        }, NOTHING_OPENS);

        // From a chest.
        run(helper, problems, "chest", s -> s.chest(4, slab, 64), s -> press(s, false, 4), 64);
        run(helper, problems, "chest, with items on the cursor", s -> {
            s.chest(4, slab, 64);
            s.player.containerMenu.setCarried(new ItemStack(Items.DIAMOND, 30));
        }, s -> press(s, false, 4), 64);
        // 24 join the 40 that are there already, and the other 40 become a stack of their own.
        run(helper, problems, "chest, arrives in two stacks", s -> {
            s.chest(4, slab, 64);
            s.inventory(5, slab, 40);
        }, s -> press(s, false, 4), 40);
        run(helper, problems, "chest, only part fits", s -> {
            s.chest(4, slab, 64);
            s.fillInventory();
            s.inventory(5, slab, 40);
        }, s -> {
            press(s, false, 4);
            problems.check(s.chest.getItem(4).getCount() == 40, "40 should stay in the chest, not " + s.chest.getItem(4));
        }, 64);
        run(helper, problems, "chest, inventory full", s -> {
            s.chest(4, slab, 64);
            s.fillInventory();
        }, s -> press(s, false, 4), NOTHING_OPENS);
        run(helper, problems, "chest, item without patterns", s -> s.chest(4, Items.STICK, 64), s -> {
            press(s, false, 4);
            problems.check(s.chest.getItem(4).getCount() == 64, "An item without patterns should stay in the chest");
        }, NOTHING_OPENS);
        run(helper, problems, "chest, too far away", s -> {
            s.chest(4, slab, 64);
            s.chestInReach = false;
        }, s -> {
            press(s, false, 4);
            problems.check(s.chest.getItem(4).getCount() == 64, "Nothing should leave a chest that's out of reach");
        }, NOTHING_OPENS);
        run(helper, problems, "chest, message about an older screen", s -> s.chest(4, slab, 64), s -> {
            s.send(new WorkbenchNetwork.Open(s.player.containerMenu.containerId + 1, false, 4));
            problems.check(s.chest.getItem(4).getCount() == 64, "A message about an older screen should move nothing");
        }, NOTHING_OPENS);
        for (int slot : new int[] {-1, -999, 63, 1000}) {
            run(helper, problems, "wrong chest slot " + slot, s -> s.chest(4, slab, 64), s -> press(s, false, slot), NOTHING_OPENS);
        }
        problems.finish(helper);
    }

    private static Item first(VariantShape shape) {
        return VariantRegistry.variants().stream().filter(v -> v.shape() == shape).findFirst().orElseThrow().item().get();
    }

    private static void press(Scene scene, boolean inInventory, int slot) {
        scene.send(new WorkbenchNetwork.Open(scene.player.containerMenu.containerId, inInventory, slot));
    }

    private static void run(GameTestHelper helper, Problems problems, String name, Consumer<Scene> setup, Consumer<Scene> press, int selected) {
        Scene scene = new Scene(helper);
        try {
            setup.accept(scene);
            Map<Item, Integer> before = scene.allItems();
            AbstractContainerMenu oldMenu = scene.player.containerMenu;
            scene.channel.outboundMessages().clear();
            press.accept(scene);

            Map<Item, Integer> after = scene.allItems();
            problems.check(before.equals(after), name + ": items before " + before + ", after " + after);
            List<WorkbenchNetwork.Select> answers = scene.channel.outboundMessages().stream()
                    .filter(ClientboundCustomPayloadPacket.class::isInstance)
                    .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
                    .filter(WorkbenchNetwork.Select.class::isInstance).map(WorkbenchNetwork.Select.class::cast).toList();
            AbstractContainerMenu menu = scene.player.containerMenu;
            if (selected == NOTHING_OPENS) {
                problems.check(menu == oldMenu && answers.isEmpty(), name + ": nothing should open, but got " + menu + " " + answers);
                return;
            }
            boolean opened = menu instanceof WorkbenchMenu && answers.size() == 1 && answers.getFirst().containerId() == menu.containerId;
            problems.check(opened, name + ": should open the workbench, but got " + menu + " " + answers);
            // Still existing isn't enough: items left behind in the closed screen are out of the player's reach.
            problems.check(scene.player.inventoryMenu.getCraftSlots().isEmpty() && scene.player.inventoryMenu.getCarried().isEmpty()
                    && oldMenu.getCarried().isEmpty(), name + ": items stayed behind on the cursor or in the 2x2 grid");
            if (opened) {
                ItemStack stack = menu.getSlot(answers.getFirst().menuSlot()).getItem();
                problems.check(stack.is(first(VariantShape.SLAB)) && stack.getCount() == selected,
                        name + ": selected " + stack + ", expected " + selected);
            }
        } catch (RuntimeException e) {
            problems.check(false, name + ": " + e);
        } finally {
            scene.close();
        }
    }
}
