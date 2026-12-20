package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.List;
import java.util.Queue;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

/** A player that is connected as far as the server can tell. */
final class TestPlayer extends ServerPlayer {
    boolean spectator;
    /** Stands in for the network. What the server sent to the player stays readable here. */
    private EmbeddedChannel channel;

    private TestPlayer(GameTestHelper helper, CommonListenerCookie cookie) {
        super(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
    }

    static TestPlayer join(GameTestHelper helper, Vec3 pos) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-player"), false);
        TestPlayer player = new TestPlayer(helper, cookie);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        player.channel = new EmbeddedChannel(connection);
        // When joining, a real client agrees with the server on the messages of every installed mod.
        // This is NeoForge's shortcut for that. Without it, Create's messages crash the server.
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.moveTo(pos.x, pos.y, pos.z);
        player.getInventory().clearContent(); // some mods give items on the first join
        return player;
    }

    /** After respawning, the connection belongs to a new player object, so that's the one to remove. */
    void leave() {
        getServer().getPlayerList().remove(connection.player);
    }

    /** Sends a message to the server, through the game's network code. */
    void send(CustomPacketPayload message) {
        connection.handleCustomPayload(new ServerboundCustomPayloadPacket(message));
    }

    /** During a tick, Minecraft holds messages back and sends them together at the end. Don't wait for that. */
    private Queue<Object> sent() {
        channel.flushOutbound();
        return channel.outboundMessages();
    }

    void clearReceived() {
        sent().clear();
    }

    /** The server's messages of this kind since clearReceived(). */
    <M extends CustomPacketPayload> List<M> received(Class<M> kind) {
        return sent().stream()
                .filter(ClientboundCustomPayloadPacket.class::isInstance)
                .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
                .filter(kind::isInstance).map(kind::cast).toList();
    }

    /** What the client was last told about this block, or null if it heard nothing since clearReceived(). */
    @Nullable
    BlockState lastUpdate(BlockPos pos) {
        BlockState[] last = new BlockState[1];
        for (Object packet : sent()) {
            if (packet instanceof ClientboundBlockUpdatePacket update && update.getPos().equals(pos)) last[0] = update.getBlockState();
            if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
                section.runUpdates((changed, state) -> {
                    if (changed.equals(pos)) last[0] = state;
                });
            }
        }
        return last[0];
    }

    @Override
    public boolean isSpectator() {
        return spectator;
    }
}
