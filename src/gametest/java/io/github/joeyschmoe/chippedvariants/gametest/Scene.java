package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * A player on the test server, with an inventory and a chest. Messages go through the game's real
 * network code. Close it after use, or the player stays on the server.
 */
final class Scene {
    /** A player that is connected as far as the server can tell. */
    static final class TestPlayer extends ServerPlayer {
        boolean spectator;

        TestPlayer(GameTestHelper helper, CommonListenerCookie cookie) {
            super(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        }

        @Override
        public boolean isSpectator() {
            return spectator;
        }
    }

    final TestPlayer player;
    /** Stands in for the network. What the server sent to the player stays readable here. */
    final EmbeddedChannel channel;
    boolean chestInReach = true;
    final SimpleContainer chest = new SimpleContainer(27) {
        @Override
        public boolean stillValid(Player player) {
            return chestInReach;
        }
    };

    Scene(GameTestHelper helper) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-player"), false);
        player = new TestPlayer(helper, cookie);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        // When joining, a real client agrees with the server on the messages of every installed mod.
        // This is NeoForge's shortcut for that. Without it, Create's messages crash the server.
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.getInventory().clearContent(); // some mods give items on the first join
    }

    void inventory(int slot, Item item, int count) {
        player.getInventory().setItem(slot, new ItemStack(item, count));
    }

    void fillInventory() {
        for (int slot = 0; slot < 36; slot++) inventory(slot, Items.STICK, 64);
    }

    /** Like {@link #chest}, but not a chest: stands in for a machine or another mod's storage. 9 slots. */
    void dispenser(int slot, Item item, int count) {
        chest.setItem(slot, new ItemStack(item, count));
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new DispenserMenu(id, inventory, chest), Component.literal("Dispenser")));
    }

    /** Opens a chest with this stack in it. */
    void chest(int slot, Item item, int count) {
        chest.setItem(slot, new ItemStack(item, count));
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, chest), Component.literal("Chest")));
    }

    void send(CustomPacketPayload message) {
        player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(message));
    }

    /** Everything that exists: inventory, cursor, 2x2 grid, chest, and what was dropped on the ground. */
    Map<Item, Integer> allItems() {
        Map<Item, Integer> items = new HashMap<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) count(items, player.getInventory().getItem(i));
        player.inventoryMenu.getCraftSlots().getItems().forEach(stack -> count(items, stack));
        count(items, player.inventoryMenu.getCarried());
        if (player.containerMenu != player.inventoryMenu) count(items, player.containerMenu.getCarried());
        chest.getItems().forEach(stack -> count(items, stack));
        dropped().forEach(entity -> count(items, entity.getItem()));
        return items;
    }

    private static void count(Map<Item, Integer> items, ItemStack stack) {
        if (!stack.isEmpty()) items.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }

    List<ItemEntity> dropped() {
        return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4));
    }

    void close() {
        dropped().forEach(ItemEntity::discard);
        player.getServer().getPlayerList().remove(player);
    }
}
