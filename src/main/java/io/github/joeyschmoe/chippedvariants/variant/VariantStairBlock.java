package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A vanilla stair that remembers its Chipped parent. Vanilla StairBlock (all
 * 80 states) was chosen after the state-count benchmark: it keeps full vanilla
 * behavior, including corner connections with other mods' stairs.
 * Phase 2 adds getAppearance() here for connected textures.
 */
public class VariantStairBlock extends StairBlock implements VariantBlock {
    private final Block parent;
    private final boolean glass;

    public VariantStairBlock(Block parent, Properties properties, ResourceKey<LootTable> lootTable) {
        // In 1.21.1 StairBlock only uses the "base state" for explosion resistance
        // (checked in the 1.21.1 source), which then matches the parent's.
        super(parent.defaultBlockState(), properties);
        this.parent = parent;
        this.glass = VariantBlock.isGlass(parent);
        // Our own loot table, chipped_variants:blocks/<id>. See VariantRegistry.create().
        this.drops = lootTable;
    }

    @Override
    public Block parent() {
        return parent;
    }

    @Override
    public VariantShape shape() {
        return VariantShape.STAIRS;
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
