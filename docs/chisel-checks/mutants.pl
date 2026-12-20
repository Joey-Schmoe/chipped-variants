use strict;
# Usage: perl mutants.pl list | perl mutants.pl <name> <main package folder>. One planted bug each.
my ($sel, $swap, $net, $item, $con, $grp, $wb) = ('chisel/ChiselSelection.java', 'chisel/ChiselSwap.java', 'chisel/ChiselNetwork.java',
    'chisel/ChiselItem.java', 'chisel/ConnectedBlocks.java', 'chisel/PatternGroups.java', 'workbench/WorkbenchNetwork.java');
my @m = (
    ['forgets-direction', $swap, 'memory.values.putAll(', 'memory.values.clear(); memory.values.putAll('],
    ['facing-default', $swap, 'state = with(state, direction, facing);', 'state = state;'],
    ['facing-reversed', $sel, 'player.getDirection().getOpposite()', 'player.getDirection()'],
    ['turns-steps-of-stairs', $swap, 'PatternGroups.shapeOf(state.getBlock()) == null ? FULL_BLOCK_DIRECTIONS : PATTERN_DIRECTIONS', 'FULL_BLOCK_DIRECTIONS'],
    ['never-turns', $swap, 'state.cycle(direction)', 'state'],
    ['turns-each-on-its-own', $sel, 'ChiselSwap.pointLike(state, next)', 'ChiselSwap.turn(state)'],
    ['turns-if-any-has-it', $sel, '.allMatch(', '.anyMatch('],
    ['old-selection-number', $sel, 'selection == null || selection.number != number', 'selection == null'],
    ['survives-respawn', $sel, 'player == this.player &&', 'player.equals(this.player) &&'],
    ['dead', $sel, '&& player.isAlive() ', ''],
    ['spectator', $sel, '&& !player.isSpectator() ', ''],
    ['other-dimension', $sel, '&& player.serverLevel() == level', ''],
    ['no-chisel', $sel, '&& !heldChisel().isEmpty()', ''],
    ['only-main-hand', $sel, 'InteractionHand.values()', 'new InteractionHand[] {InteractionHand.MAIN_HAND}'],
    ['any-distance', $sel, '&& player.canInteractWithBlock(blocks.getFirst().pos, 4)', ''],
    ['reach-too-short', $sel, 'blocks.getFirst().pos, 4)', 'blocks.getFirst().pos, 2)'],
    ['reach-too-long', $sel, 'blocks.getFirst().pos, 4)', 'blocks.getFirst().pos, 6)'],
    ['any-pattern', $sel, 'if (!patterns.contains(pattern)) return;', ''],
    ['patterns-looked-up-again', $sel, 'if (!patterns.contains(pattern)) return;',
        'if (!PatternGroups.patternsFor(level, level.getBlockState(blocks.getFirst().pos).getBlock()).contains(pattern)) return;'],
    ['always-connected', $sel, '(connected ? blocks : blocks.subList(0, 1))', 'blocks'],
    ['never-connected', $sel, '(connected ? blocks : blocks.subList(0, 1))', 'blocks.subList(0, 1)'],
    ['bark-only-aimed', $sel, 'change(unchanged(connected), (target, state) ->', 'change(unchanged(false), (target, state) ->'],
    ['bark-on-anything', $sel, 'state.hasProperty(PatternState.BARK) ? state.setValue(PatternState.BARK, bark) : state', 'state.setValue(PatternState.BARK, bark)'],
    ['bark-always-on', $sel, 'state.setValue(PatternState.BARK, bark)', 'state.setValue(PatternState.BARK, true)'],
    ['replaced-earlier', $sel, '&& level.getBlockState(target.pos).is(target.block)', '', $sel, 'if (!before.is(target.block)) continue;', ''],
    ['replaced-meanwhile', $sel, 'if (!before.is(target.block)) continue;', ''],
    ['forgets-what-it-placed', $sel, ') target.block = after.getBlock();', ') continue;'],
    ['world-border', $sel, 'level.mayInteract(player, pos) && ', ''],
    ['adventure', $sel, ' && player.mayUseItemAt(pos.above(), Direction.UP, chisel)', ''],
    ['event-ignored', $sel, 'if (EventHooks.onBlockPlace(player, old, Direction.UP)) {', 'if (false) {'],
    ['refused-stays', $sel, 'setSilently(pos, old.getState());', ''],
    ['refused-not-silent', $sel, 'setSilently(pos, old.getState());', 'level.setBlock(pos, old.getState(), FLAGS);'],
    ['not-silent', $sel, 'level.captureBlockSnapshots = true;', ''],
    ['stays-silent', $sel, 'level.captureBlockSnapshots = false;', ''],
    ['snapshots-left', $sel, 'level.capturedBlockSnapshots.clear();', ''],
    ['clients-not-told', $sel, 'level.markAndNotifyBlock(pos, level.getChunkAt(pos), old.getState(), state, FLAGS, Block.UPDATE_LIMIT);', ''],
    ['neighbors-told-1', $sel, 'Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE', 'Block.UPDATE_CLIENTS'],
    ['neighbors-told-2', $sel, 'Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE', 'Block.UPDATE_ALL'],
    ['close-ignored', $net, 'ChiselSelection::forget', 's -> {}'],
    ['client-not-told-it-ended', $sel, 'PacketDistributor.sendToPlayer(player, new ChiselNetwork.Ended(number));', ''],
    ['limit-not-reported', $sel, 'connected.limitReached()));', 'false));'],
    ['loads-chunks-on-choose', $sel, 'level.isLoaded(target.pos) && ', ''],
    ['logout-ignored', $sel, 'SELECTIONS.remove(event.getEntity().getUUID());', ''],
    ['connected-loads-chunks', $con, ' && level.isLoaded(neighbor)', ''],
    ['connected-not-nearest', $con, 'Comparator.<BlockPos>comparingDouble(start::distSqr).thenComparing(Comparator.naturalOrder())', 'Comparator.<BlockPos>naturalOrder()'],
    ['connected-limit-off-by-one', $con, 'found.size() == LIMIT)', 'found.size() == LIMIT - 1)'],
    ['connected-other-patterns', $con, 'level.getBlockState(neighbor).is(block)', 'level.getBlockState(neighbor).getBlock().getClass() == block.getClass()'],
    ['groups-mix-shapes', $grp, 'shapeOf(b) != shape || ', ''],
    ['groups-any-block', $grp, ' || shape == null && !isPlainCube(b)', ''],
    ['groups-containers', $grp, '!state.hasBlockEntity() && ', ''],
    ['groups-one-brick-list', $grp, 'PatternGroups::union', '(a, b) -> a'],
    ['groups-outdated', $grp, 'a.get(i) != b.get(i)', 'a.get(i) == null'],
    ['groups-without-variants', $grp, 'if (known == null) return;', 'if (known == null) known = blocks.stream().findFirst().orElse(null); if (known == null) return;'],
    ['hotkey-leaves-items', $wb, 'player.doCloseContainer();', ''],
    ['hotkey-crafts', $wb, ' || !slot.mayPlace(stack)', ''],
    ['hotkey-any-distance', $wb, ' || !menu.stillValid(player)', ''],
    ['hotkey-old-screen', $wb, 'if (player.containerMenu.containerId != message.containerId()) return;', ''],
);
my ($name, $dir) = @ARGV;
if ($name eq 'list') { print "$_->[0]\n" for @m; exit; }
my ($found) = grep { $_->[0] eq $name } @m or die "no such bug\n";
my (undef, @edits) = @$found;
while (my ($file, $from, $to) = splice(@edits, 0, 3)) {
    open(my $h, '<:raw', "$dir/$file") or die $!; local $/; my $t = <$h>; close $h; $t =~ s/\r\n/\n/g;
    my $i = index($t, $from); die "no match for $name: $from\n" if $i < 0;
    substr($t, $i, length $from) = $to;
    open($h, '>:raw', "$dir/$file") or die $!; print $h $t; close $h;
}
