package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock.VerticalSlabType;

/**
 * Quark's vertical slab that remembers its Chipped parent. Rotation, doubling and waterlogging
 * come from Quark's class unchanged. Placement too, except on walls, where the click position
 * can make a fin ({@link WallZones}).
 *
 * Quark's "type" property is the side the open face looks toward: type=north fills the
 * south half of the block.
 */
public class VariantVerticalSlabBlock extends VerticalSlabBlock implements VariantBlock {
    private final boolean glass;

    public VariantVerticalSlabBlock(Block parent, Properties properties, ResourceKey<LootTable> lootTable) {
        // Quark's class stores the parent, as a function that returns it.
        super(() -> parent, PatternState.begin(parent, properties));
        this.glass = VariantBlock.isGlass(parent);
        // Our own loot table, chipped_variants:blocks/<id>. See VariantRegistry.create().
        this.drops = lootTable;
        registerDefaultState(PatternState.finish(parent, defaultBlockState()));
    }

    @Override
    public Block parent() {
        return parent.get();
    }

    @Override
    public VariantShape shape() {
        return VariantShape.VERTICAL_SLAB;
    }

    // The direction of the pattern, and bark or wood on cut faces. See PatternState.
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        PatternState.addProperties(builder, shape());
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState placed = super.getStateForPlacement(context);
        // Quark returns "double" when the click completes a slab. Leave that alone.
        if (placed != null && placed.getValue(TYPE) != VerticalSlabType.DOUBLE && aimedByPerson(context)) {
            Vec3 offset = context.getClickLocation().subtract(Vec3.atCenterOf(context.getClickedPos()));
            Direction open = WallZones.openToward(context.getClickedFace(), offset);
            if (open != null) placed = placed.setValue(TYPE, VerticalSlabType.fromDirection(open));
        }
        // The shape first: sneaking turns the grain along it.
        return PatternState.place(placed, context);
    }

    /**
     * Wall zones follow where a person aims. Automation keeps Quark's placement: a Create deployer
     * on a moving contraption "clicks" wherever it happens to be when it enters a block, which is
     * near an edge, so it made fins by accident (tried in game, Dec 20). Deployers and other mods'
     * machines are NeoForge fake players; some place with no player at all.
     */
    private static boolean aimedByPerson(BlockPlaceContext context) {
        Player player = context.getPlayer();
        return player != null && !(player instanceof FakePlayer);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return PatternState.rotate(super.rotate(state, rotation), rotation);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return PatternState.mirror(super.mirror(state, mirror), mirror);
    }

    /**
     * Mines as fast as the parent with every tool. Some tools look for the parent's own tags: shears
     * are fast on minecraft:wool, which variants aren't in.
     */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return parent().defaultBlockState().getDestroyProgress(player, level, pos);
    }

    /** Landing on a variant hurts as much as landing on the parent. Hay softens falls. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        parent().fallOn(level, parent().defaultBlockState(), pos, entity, fallDistance);
    }

    /** Makes connected textures treat this block like its parent. The rules are in {@link Appearance}. */
    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side,
                                    @Nullable BlockState queryState, @Nullable BlockPos queryPos) {
        return Appearance.of(parent(), state, level, pos, side, queryPos);
    }

    /** Hides our face if a neighbor of the same glass covers it. See {@link FaceHiding}. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighborState, Direction side) {
        return FaceHiding.isHidden(state, neighborState, side) || super.skipRendering(state, neighborState, side);
    }

    /** The same the other way around: hides the neighbor's face, which may belong to Chipped's full block. */
    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighborState, Direction side) {
        return FaceHiding.isHidden(neighborState, state, side.getOpposite());
    }

    // Glass parents only; see VariantBlock.isGlass. A waterlogged variant still
    // blocks skylight, because water does.
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return glass ? state.getFluidState().isEmpty() : super.propagatesSkylightDown(state, level, pos);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return glass ? 1.0F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return glass ? Shapes.empty() : super.getVisualShape(state, level, pos, context);
    }
}
