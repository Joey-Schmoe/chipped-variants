package io.github.joeyschmoe.chippedvariants.chisel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;

import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The blocks one player has selected with the chisel, from opening the palette until closing it. Only the
 * server has this. The client asks for changes, and everything it asks for is checked here.
 */
public final class ChiselSelection {
    /** Tell players about the change, but not the neighboring blocks, so torches stay and no water flows. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Every player's current selection. Only used by the server thread. */
    private static final Map<UUID, ChiselSelection> SELECTIONS = new HashMap<>();
    private static int lastNumber;

    /** One selected block: what it should still be, and the directions it had. */
    private static final class Selected {
        final BlockPos pos;
        final ChiselSwap.Memory memory = new ChiselSwap.Memory();
        Block block;

        Selected(BlockPos pos, Block block) {
            this.pos = pos;
            this.block = block;
        }
    }

    private final int number;
    private final ServerPlayer player;
    private final ServerLevel level;
    /** The aimed block is the first. The list never changes, so trying a pattern can't add a neighboring wall. */
    private final List<Selected> blocks;
    /**
     * What the palette offered when it opened. Not looked up again later: plain bricks have two lists of
     * patterns, but the brick pattern chosen first is only in one of them.
     */
    private final List<Block> patterns;

    private ChiselSelection(ServerPlayer player, List<BlockPos> positions, Block block, List<Block> patterns) {
        this.number = ++lastNumber;
        this.player = player;
        this.level = player.serverLevel();
        this.blocks = positions.stream().map(pos -> new Selected(pos, block)).toList();
        this.patterns = patterns;
    }

    /** Selects the block the player clicked, and all connected ones, and tells the client to open the palette. */
    static void open(ServerPlayer player, BlockPos pos) {
        Block block = player.serverLevel().getBlockState(pos).getBlock();
        List<Block> patterns = PatternGroups.patternsFor(player.serverLevel(), block);
        if (patterns.isEmpty()) return;
        ConnectedBlocks connected = ConnectedBlocks.find(player.serverLevel(), pos);
        ChiselSelection selection = new ChiselSelection(player, connected.positions(), block, patterns);
        SELECTIONS.put(player.getUUID(), selection);
        PacketDistributor.sendToPlayer(player,
                new ChiselNetwork.Opened(selection.number, connected.positions(), connected.limitReached()));
    }

    /** The player's selection, if it's the one with this number and the player may still use it. */
    @Nullable
    static ChiselSelection of(ServerPlayer player, int number) {
        ChiselSelection selection = SELECTIONS.get(player.getUUID());
        if (selection == null || selection.number != number) return null;
        if (selection.isValid(player)) return selection;
        selection.forget();
        PacketDistributor.sendToPlayer(player, new ChiselNetwork.Ended(number));
        return null;
    }

    private boolean isValid(ServerPlayer player) {
        // "==", because dying makes a new player object, which equals() says is the same.
        return player == this.player && player.isAlive() && !player.isSpectator() && player.serverLevel() == level
                && !heldChisel().isEmpty()
                // As far as for a chest that's already open. Sable replaces this method, so it also works on ships.
                && player.canInteractWithBlock(blocks.getFirst().pos, 4);
    }

    private ItemStack heldChisel() {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof ChiselItem) return player.getItemInHand(hand);
        }
        return ItemStack.EMPTY;
    }

    void forget() {
        SELECTIONS.remove(player.getUUID(), this);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SELECTIONS.remove(event.getEntity().getUUID());
    }

    /**
     * Changes the aimed block, or all connected ones, to this pattern. If all of them have it already, this
     * turns them instead: all the same way, the next one after the aimed block's.
     */
    void choose(Block pattern, boolean connected) {
        if (!patterns.contains(pattern)) return;
        List<Selected> targets = unchanged(connected);
        if (targets.stream().allMatch(target -> target.block == pattern)) {
            // Follow the aimed block, unless someone else replaced it.
            if (targets.isEmpty()) return;
            BlockState next = ChiselSwap.turn(level.getBlockState(targets.getFirst().pos));
            change(targets, (target, state) -> ChiselSwap.pointLike(state, next));
        } else {
            Direction facing = player.getDirection().getOpposite();
            change(targets, (target, state) -> target.block == pattern ? state : ChiselSwap.swap(state, pattern, target.memory, facing));
        }
    }

    /** Shows bark or wood on cut faces. Does nothing to blocks that aren't variants of logs. */
    void cutFaces(boolean bark, boolean connected) {
        change(unchanged(connected), (target, state) ->
                state.hasProperty(PatternState.BARK) ? state.setValue(PatternState.BARK, bark) : state);
    }

    /** The blocks to change, without those that someone else replaced, and without unloaded ones. */
    private List<Selected> unchanged(boolean connected) {
        return (connected ? blocks : blocks.subList(0, 1)).stream()
                .filter(target -> level.isLoaded(target.pos) && level.getBlockState(target.pos).is(target.block)).toList();
    }

    private void change(List<Selected> targets, BiFunction<Selected, BlockState, BlockState> change) {
        ItemStack chisel = heldChisel();
        for (Selected target : targets) {
            // Read it again: a protection mod may have done anything while we changed the block before this one.
            BlockState before = level.getBlockState(target.pos);
            if (!before.is(target.block)) continue;
            BlockState after = change.apply(target, before);
            if (after != before && mayChange(target.pos, chisel) && place(target.pos, after)) target.block = after.getBlock();
        }
    }

    /** Spawn protection, the world border and adventure mode. Connected blocks can reach into any of them. */
    private boolean mayChange(BlockPos pos, ItemStack chisel) {
        // mayUseItemAt is about the block that was clicked: the one below, when clicking on its top.
        return level.mayInteract(player, pos) && player.mayUseItemAt(pos.above(), Direction.UP, chisel);
    }

    /**
     * Places the block the way NeoForge does for a player: change it silently, ask protection mods, then
     * either tell everyone or put the old block back. "Capturing" makes it silent. It also skips what a
     * block does when placed, so gravel doesn't fall and sponge doesn't soak up water.
     */
    private boolean place(BlockPos pos, BlockState state) {
        BlockSnapshot old = BlockSnapshot.create(level.dimension(), level, pos, FLAGS);
        setSilently(pos, state);
        if (EventHooks.onBlockPlace(player, old, Direction.UP)) {
            setSilently(pos, old.getState());
            return false;
        }
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), old.getState(), state, FLAGS, Block.UPDATE_LIMIT);
        return true;
    }

    private void setSilently(BlockPos pos, BlockState state) {
        level.captureBlockSnapshots = true;
        try {
            level.setBlock(pos, state, FLAGS);
        } finally {
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
        }
    }
}
