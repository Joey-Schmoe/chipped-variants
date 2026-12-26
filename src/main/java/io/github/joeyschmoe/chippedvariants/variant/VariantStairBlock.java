package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.enums.BubbleColumnDirection;
import org.jetbrains.annotations.Nullable;

/**
 * A vanilla stair that remembers its Chipped parent. Vanilla StairBlock (all
 * 80 states) was chosen after the state-count benchmark: it keeps full vanilla
 * behavior, including corner connections with other mods' stairs.
 */
public class VariantStairBlock extends StairBlock implements VariantBlock {
    private final Block parent;
    private final boolean glass;

    public VariantStairBlock(Block parent, Properties properties, ResourceKey<LootTable> lootTable) {
        // In 1.21.1 StairBlock only uses the "base state" for explosion resistance
        // (checked in the 1.21.1 source), which then matches the parent's.
        super(parent.defaultBlockState(), PatternState.begin(parent, properties));
        this.parent = parent;
        this.glass = VariantBlock.isGlass(parent);
        // Our own loot table, chipped_variants:blocks/<id>. See VariantRegistry.create().
        this.drops = lootTable;
        registerDefaultState(PatternState.finish(parent, defaultBlockState()));
    }

    @Override
    public Block parent() {
        return parent;
    }

    @Override
    public VariantShape shape() {
        return VariantShape.STAIRS;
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
        return PatternState.place(super.getStateForPlacement(context), context);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return PatternState.rotate(super.rotate(state, rotation), rotation);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return PatternState.mirror(super.mirror(state, mirror), mirror);
    }

    /**
     * Mines as fast as the parent with every tool. Some tools look for the parent's own tags: shears
     * are fast on minecraft:wool, which variants aren't in.
     */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return parent.defaultBlockState().getDestroyProgress(player, level, pos);
    }

    /** Landing on a variant hurts as much as landing on the parent. Hay softens falls. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        parent.fallOn(level, parent.defaultBlockState(), pos, entity, fallDistance);
    }

    // ---- What the parent does. See ParentBehavior. ----

    /** Magma hurts. */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        parent.stepOn(level, pos, parent.defaultBlockState(), entity);
    }

    /** Amethyst chimes. */
    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        BlockState full = parent.defaultBlockState();
        full.onProjectileHit(level, full, hit, projectile);
    }

    /** Redstone blocks give power. */
    @Override
    protected boolean isSignalSource(BlockState state) {
        return parent.defaultBlockState().isSignalSource();
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return parent.defaultBlockState().getSignal(level, pos, side);
    }

    /** Wool, logs and hay burn. */
    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return ParentBehavior.isWet(state) ? 0 : parent.defaultBlockState().getFlammability(level, pos, side);
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return ParentBehavior.isWet(state) ? 0 : parent.defaultBlockState().getFireSpreadSpeed(level, pos, side);
    }

    /** Stained glass colors a beacon's beam. */
    @Nullable
    @Override
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beacon) {
        return parent.defaultBlockState().getBeaconColorMultiplier(level, pos, beacon);
    }

    /** Mobs avoid magma. */
    @Nullable
    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return ParentBehavior.pathType(parent);
    }

    // Magma and soul sand make bubble columns.
    @Override
    public BubbleColumnDirection getBubbleColumnDirection(BlockState state) {
        return ParentBehavior.bubbles(parent);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        ParentBehavior.scheduleBubbles(this, parent, level, pos);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        ParentBehavior.scheduleBubbles(this, parent, level, pos, side, neighbor);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        ParentBehavior.makeBubbles(parent, state, level, pos);
    }

    // ---- How the parent looks ----

    /** Makes connected textures treat this block like its parent. The rules are in {@link Appearance}. */
    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side,
                                    @Nullable BlockState queryState, @Nullable BlockPos queryPos) {
        return Appearance.of(parent, state, level, pos, side, queryPos);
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
