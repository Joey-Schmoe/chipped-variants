package io.github.joeyschmoe.chippedvariants.tidy;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.stream.IntStream;

import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The two messages of the tidy keys. The client only says which key was pressed and where; the server
 * checks everything and does the converting.
 */
public final class TidyNetwork {
    /**
     * Client to server: convert this stack. The numbers mean the same as in {@link WorkbenchNetwork.Open}.
     */
    public record One(int containerId, boolean inInventory, int slot) implements CustomPacketPayload {
        public static final Type<One> TYPE = new Type<>(id("tidy_stack"));
        public static final StreamCodec<ByteBuf, One> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, One::containerId,
                ByteBufCodecs.BOOL, One::inInventory,
                ByteBufCodecs.VAR_INT, One::slot,
                One::new);

        @Override
        public Type<One> type() {
            return TYPE;
        }
    }

    /** Client to server: convert everything in the main inventory and hotbar. */
    public record All(int containerId) implements CustomPacketPayload {
        public static final Type<All> TYPE = new Type<>(id("tidy_inventory"));
        public static final StreamCodec<ByteBuf, All> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, All::containerId,
                All::new);

        @Override
        public Type<All> type() {
            return TYPE;
        }
    }

    private TidyNetwork() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(One.TYPE, One.CODEC, TidyNetwork::one);
        registrar.playToServer(All.TYPE, All.CODEC, TidyNetwork::all);
    }

    private static void one(One message, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !isAllowed(player, message.containerId())) return;
        if (message.inInventory()) {
            convert(player, List.of(message.slot()), false);
            return;
        }
        // From a chest: only bring over what can really be converted, so nothing moves for no reason.
        AbstractContainerMenu menu = player.containerMenu;
        if (message.slot() < 0 || message.slot() >= menu.slots.size()) return;
        ItemStack stack = menu.getSlot(message.slot()).getItem();
        if (!Tidy.canConvert(stack, plainForms(player, List.of(stack)))) return;
        // It may have been spread over several stacks of the same item. Convert all of those.
        convert(player, WorkbenchNetwork.moveToInventory(player, message.slot()), false);
    }

    private static void all(All message, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !isAllowed(player, message.containerId())) return;
        convert(player, IntStream.range(0, Inventory.INVENTORY_SIZE).boxed().toList(), true);
    }

    private static boolean isAllowed(Player player, int containerId) {
        return !player.isSpectator() && player.containerMenu.containerId == containerId;
    }

    /**
     * The inventory slot of the stack that is selected in Chipped's workbench, or -1. The keys leave it
     * alone: the workbench's screen would go on showing the old item and its patterns.
     */
    private static int selectedInWorkbench(Player player) {
        if (!(player.containerMenu instanceof WorkbenchMenu menu) || menu.selectedStack().isEmpty()) return -1;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (player.getInventory().getItem(slot) == menu.selectedStack()) return slot;
        }
        return -1;
    }

    /** @param join true: the converted stacks also join others. false: every stack stays in its slot. */
    private static void convert(ServerPlayer player, Collection<Integer> slots, boolean join) {
        Inventory inventory = player.getInventory();
        int selected = selectedInWorkbench(player);
        List<Integer> free = slots.stream().filter(slot -> slot != selected).toList();
        SortedSet<Integer> slotsConverted = Tidy.convert(inventory, free, plainForms(player, inventory.items));
        int converted = slotsConverted.size();
        if (converted == 0) return;
        if (join) Tidy.join(inventory, slotsConverted, inventory.selected);
        // In creative mode, a client that has one of the item tabs open ignores the normal updates for the
        // main inventory. It would keep showing the old stacks, and could send them back to the server.
        if (player.isCreative()) {
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                player.connection.send(new ClientboundContainerSetSlotPacket(
                        ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, slot, inventory.getItem(slot)));
            }
        }
        player.displayClientMessage(converted == 1 ? Component.translatable("message.chipped_variants.tidied_one")
                : Component.translatable("message.chipped_variants.tidied", converted), true);
        player.playNotifySound(SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    private static Map<Item, Item> plainForms(Player player, Collection<ItemStack> stacks) {
        Set<Item> items = new HashSet<>();
        for (ItemStack stack : stacks) items.add(stack.getItem());
        return PlainForms.find(player.level().getRecipeManager(), items);
    }
}
