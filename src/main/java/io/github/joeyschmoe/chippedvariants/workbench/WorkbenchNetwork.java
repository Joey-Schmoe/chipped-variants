package io.github.joeyschmoe.chippedvariants.workbench;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import earth.terrarium.chipped.common.menus.WorkbenchMenuProvider;
import earth.terrarium.chipped.common.registry.ModRecipeTypes;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.client.workbench.WorkbenchHotkey;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The hotkey's two messages. The client asks the server to open Chipped's workbench for a stack;
 * the server opens it and answers with the slot to select. From there it's Chipped's own menu,
 * which also does the crafting.
 */
public final class WorkbenchNetwork {
    /**
     * Client to server: open the workbench for this stack.
     *
     * @param containerId the menu the player had open
     * @param inInventory true: slot is an inventory slot (0-35). false: it's a slot of the open
     *                    menu, e.g. a chest slot.
     */
    public record Open(int containerId, boolean inInventory, int slot) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(id("open_workbench"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Open::containerId,
                ByteBufCodecs.BOOL, Open::inInventory,
                ByteBufCodecs.VAR_INT, Open::slot,
                Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Server to client: the workbench is open, now select this slot of it. */
    public record Select(int containerId, int menuSlot) implements CustomPacketPayload {
        public static final Type<Select> TYPE = new Type<>(id("select_in_workbench"));
        public static final StreamCodec<ByteBuf, Select> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Select::containerId,
                ByteBufCodecs.VAR_INT, Select::menuSlot,
                Select::new);

        @Override
        public Type<Select> type() {
            return TYPE;
        }
    }

    private WorkbenchNetwork() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Open.TYPE, Open.CODEC, WorkbenchNetwork::open);
        // A lambda, not a method reference: its body is only loaded when it runs, so a dedicated
        // server never loads the client class.
        registrar.playToClient(Select.TYPE, Select.CODEC,
                (message, context) -> WorkbenchHotkey.select(message.containerId(), message.menuSlot()));
    }

    /** True if Chipped's workbench has patterns for this item. Our variants are in its recipes too. */
    public static boolean isSupported(Level level, ItemStack stack) {
        return !stack.isEmpty() && level.getRecipeManager()
                .getRecipeFor(ModRecipeTypes.WORKBENCH.get(), CraftingInput.of(1, 1, List.of(stack)), level)
                .isPresent();
    }

    private static void open(Open message, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        int slot = message.slot();
        if (!message.inInventory()) {
            if (player.containerMenu.containerId != message.containerId()) return;
            List<Integer> landed = moveToInventory(player, slot);
            if (landed.isEmpty()) return;
            slot = landed.getFirst();
        }
        // Main inventory and hotbar only. Chipped's workbench doesn't show armor or the offhand.
        if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) return;
        if (!isSupported(player.level(), player.getInventory().getItem(slot))) return;

        // Close the old menu first, which returns items on the cursor and in the 2x2 grid.
        // openMenu only does that for containers, not for the player's own inventory. Without a
        // close message to the client, its screen switches directly and the mouse stays put.
        player.doCloseContainer();
        player.openMenu(new WorkbenchMenuProvider(Component.translatable("container.chipped_variants.workbench")));
        if (!(player.containerMenu instanceof WorkbenchMenu menu)) return;
        for (Slot menuSlot : menu.slots) {
            if (menuSlot.getContainerSlot() == slot) {
                PacketDistributor.sendToPlayer(player, new Select(menu.containerId, menuSlot.index));
                return;
            }
        }
    }

    /**
     * Brings a stack from the open container into the inventory and returns the slots it landed in,
     * the one that received the most first. Empty if nothing moved. It performs a normal
     * shift-click, so the container's own rules apply.
     */
    public static List<Integer> moveToInventory(Player player, int menuSlot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menuSlot < 0 || menuSlot >= menu.slots.size() || !menu.stillValid(player)) return List.of();
        Slot slot = menu.getSlot(menuSlot);
        ItemStack stack = slot.getItem().copy();
        // mayPlace is false for output slots. Shift-clicking those would craft as much as possible.
        if (!isSupported(player.level(), stack) || !slot.mayPickup(player) || !slot.mayPlace(stack)) return List.of();

        Inventory inventory = player.getInventory();
        int[] before = new int[Inventory.INVENTORY_SIZE];
        for (int i = 0; i < before.length; i++) before[i] = count(inventory.getItem(i), stack);
        menu.clicked(menuSlot, 0, ClickType.QUICK_MOVE, player);

        int[] gained = new int[before.length];
        for (int i = 0; i < before.length; i++) gained[i] = count(inventory.getItem(i), stack) - before[i];
        return IntStream.range(0, gained.length).filter(i -> gained[i] > 0).boxed()
                .sorted(Comparator.comparingInt((Integer i) -> -gained[i])).toList();
    }

    private static int count(ItemStack stack, ItemStack wanted) {
        return ItemStack.isSameItemSameComponents(stack, wanted) ? stack.getCount() : 0;
    }
}
