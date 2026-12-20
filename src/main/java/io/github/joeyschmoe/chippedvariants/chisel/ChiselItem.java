package io.github.joeyschmoe.chippedvariants.chisel;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** The Chipped Chisel: right-click a block to choose another pattern for it. */
public class ChiselItem extends Item {
    public ChiselItem(Properties properties) {
        super(properties);
    }

    /**
     * Runs on the client and on the server. Before the server gets here, Minecraft and NeoForge have
     * checked the distance, spawn protection, adventure mode and what protection mods say about the click.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (PatternGroups.patternsFor(context.getLevel(), context.getLevel().getBlockState(context.getClickedPos()).getBlock()).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() instanceof ServerPlayer player) ChiselSelection.open(player, context.getClickedPos());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }
}
