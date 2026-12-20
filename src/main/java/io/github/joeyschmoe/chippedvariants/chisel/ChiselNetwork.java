package io.github.joeyschmoe.chippedvariants.chisel;

import java.util.List;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The chisel's messages. There is none for opening the palette: right-clicking with an item already
 * tells the server. Every message has the selection's number, so a late one can't change the next selection.
 */
public final class ChiselNetwork {
    /** Server to client: these blocks are selected, the aimed one first. Open the palette. */
    public record Opened(int selection, List<BlockPos> blocks, boolean limitReached) implements CustomPacketPayload {
        public static final Type<Opened> TYPE = new Type<>(id("chisel_opened"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Opened> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Opened::selection,
                BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(ConnectedBlocks.LIMIT)), Opened::blocks,
                ByteBufCodecs.BOOL, Opened::limitReached,
                Opened::new);

        @Override
        public Type<Opened> type() {
            return TYPE;
        }
    }

    /** Server to client: the selection is gone, for example because the player is too far away. Close the palette. */
    public record Ended(int selection) implements CustomPacketPayload {
        public static final Type<Ended> TYPE = new Type<>(id("chisel_ended"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ended> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Ended::selection, Ended::new);

        @Override
        public Type<Ended> type() {
            return TYPE;
        }
    }

    /** Client to server: give the aimed block this pattern, or all connected ones. If they have it already, turn it. */
    public record Choose(int selection, Block pattern, boolean connected) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(id("chisel_choose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Choose::selection,
                ByteBufCodecs.registry(Registries.BLOCK), Choose::pattern,
                ByteBufCodecs.BOOL, Choose::connected,
                Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    /** Client to server: show bark or wood on the cut faces of log variants. */
    public record CutFaces(int selection, boolean bark, boolean connected) implements CustomPacketPayload {
        public static final Type<CutFaces> TYPE = new Type<>(id("chisel_cut_faces"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CutFaces> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CutFaces::selection,
                ByteBufCodecs.BOOL, CutFaces::bark,
                ByteBufCodecs.BOOL, CutFaces::connected,
                CutFaces::new);

        @Override
        public Type<CutFaces> type() {
            return TYPE;
        }
    }

    /** Client to server: the player closed the palette. */
    public record Close(int selection) implements CustomPacketPayload {
        public static final Type<Close> TYPE = new Type<>(id("chisel_close"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Close::selection, Close::new);

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    /** What the server does with a message, once it has found the selection the message is about. */
    private interface Action {
        void run(ChiselSelection selection);
    }

    private ChiselNetwork() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ChippedVariants.MOD_ID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Choose.TYPE, Choose.CODEC, (message, context) ->
                handle(context, message.selection(), s -> s.choose(message.pattern(), message.connected())));
        registrar.playToServer(CutFaces.TYPE, CutFaces.CODEC, (message, context) ->
                handle(context, message.selection(), s -> s.cutFaces(message.bark(), message.connected())));
        registrar.playToServer(Close.TYPE, Close.CODEC, (message, context) ->
                handle(context, message.selection(), ChiselSelection::forget));
        // The palette comes in the next step. Until then, the client ignores these.
        registrar.playToClient(Opened.TYPE, Opened.CODEC, (message, context) -> {});
        registrar.playToClient(Ended.TYPE, Ended.CODEC, (message, context) -> {});
    }

    private static void handle(IPayloadContext context, int selection, Action action) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        ChiselSelection current = ChiselSelection.of(player, selection);
        if (current != null) action.run(current);
    }
}
