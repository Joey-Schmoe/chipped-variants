package io.github.joeyschmoe.chippedvariants.workbench;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The two messages the client sends: "open the workbench for this stack" and "craft this".
 * NeoForge runs the handlers on the server's main thread, so they can change the inventory.
 */
public final class WorkbenchNetwork {
    /**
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

    public record Craft(int containerId, int slot, Item target, boolean all) implements CustomPacketPayload {
        public static final Type<Craft> TYPE = new Type<>(id("workbench_craft"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Craft> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Craft::containerId,
                ByteBufCodecs.VAR_INT, Craft::slot,
                ByteBufCodecs.registry(Registries.ITEM), Craft::target,
                ByteBufCodecs.BOOL, Craft::all,
                Craft::new);

        @Override
        public Type<Craft> type() {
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
        registrar.playToServer(Craft.TYPE, Craft.CODEC, WorkbenchNetwork::craft);
    }

    private static void open(Open message, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        int slot = message.slot();
        if (!message.inInventory()) {
            if (player.containerMenu.containerId != message.containerId()) return;
            slot = moveToInventory(player, slot);
        }
        if (slot < 0 || slot >= ShapeConversion.INVENTORY_SLOTS) return;
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack.isEmpty() || !ShapeConversion.isSupported(player.level(), stack.getItem())) return;

        // Close the old menu first, which returns items on the cursor and in the 2x2 grid.
        // openMenu only does that for containers, not for the player's own inventory. Without a
        // close message to the client, its screen switches directly and the mouse stays put.
        player.doCloseContainer();
        int selected = slot;
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new VariantWorkbenchMenu(id, inventory, selected),
                Component.translatable("container.chipped_variants.workbench")),
                data -> data.writeVarInt(selected));
    }

    /**
     * Brings a stack from the open container into the inventory and returns the slot it landed
     * in, or -1. It performs a normal shift-click, so the container's own rules apply.
     */
    private static int moveToInventory(Player player, int menuSlot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menuSlot < 0 || menuSlot >= menu.slots.size() || !menu.stillValid(player)) return -1;
        Slot slot = menu.getSlot(menuSlot);
        ItemStack stack = slot.getItem().copy();
        // mayPlace is false for output slots. Shift-clicking those would craft as much as possible.
        if (stack.isEmpty() || !slot.mayPickup(player) || !slot.mayPlace(stack)
                || !ShapeConversion.isSupported(player.level(), stack.getItem())) return -1;

        Inventory inventory = player.getInventory();
        int[] before = new int[ShapeConversion.INVENTORY_SLOTS];
        for (int i = 0; i < before.length; i++) before[i] = count(inventory.getItem(i), stack);
        menu.clicked(menuSlot, 0, ClickType.QUICK_MOVE, player);
        // Tell the client now, so the stack is already there when the workbench opens and selects it.
        menu.broadcastChanges();

        int landed = -1;
        int most = 0;
        for (int i = 0; i < before.length; i++) {
            int gained = count(inventory.getItem(i), stack) - before[i];
            if (gained > most) {
                most = gained;
                landed = i;
            }
        }
        return landed;
    }

    private static int count(ItemStack stack, ItemStack wanted) {
        return ItemStack.isSameItemSameComponents(stack, wanted) ? stack.getCount() : 0;
    }

    private static void craft(Craft message, IPayloadContext context) {
        if (context.player().containerMenu instanceof VariantWorkbenchMenu menu
                && menu.containerId == message.containerId() && !context.player().isSpectator()) {
            menu.craft(message.slot(), message.target(), message.all());
        }
    }
}
