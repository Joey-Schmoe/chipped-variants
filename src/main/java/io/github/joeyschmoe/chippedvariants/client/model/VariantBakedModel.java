package io.github.joeyschmoe.chippedvariants.client.model;

import java.util.ArrayList;
import java.util.List;

import io.github.joeyschmoe.chippedvariants.variant.FaceHiding;
import io.github.joeyschmoe.chippedvariants.variant.PatternState;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

/**
 * The model of every variant. It has no faces of its own: it asks the parent block's real
 * model for a full cube's faces and cuts them to the variant's shape.
 *
 * The parent model is always asked with the PARENT's block state, the one whose pattern points the
 * same way as ours. Chipped sets render types (solid, translucent...) in code, per block, so asking
 * with our own state wouldn't find them.
 *
 * One model object serves all states of a block; the shape comes from the state being drawn.
 * Chunk-building threads call this at the same time, so it must not store anything that changes.
 */
final class VariantBakedModel implements IDynamicBakedModel {
    /**
     * What our glass has to know about the same glass around it.
     *
     * @param covered for each side (by its ordinal), the quarters that the neighbor covers
     * @param taken   faces of full blocks that we draw a part of
     */
    private record Glass(int[] covered, List<TakenFace> taken) {}

    /**
     * A full block's face that we cover only a part of. The game can't hide a part, so it hides the whole
     * face (FaceHiding.hidesFaceOf) and we draw the rest, from the full block's own model.
     *
     * @param side the side of our block where the full block is
     */
    private record TakenFace(Direction side, List<Octants.Rect> rects, BlockState fullBlock, ModelData data) {}

    private static final ModelProperty<Glass> GLASS = new ModelProperty<>();
    private static final int ALL_QUARTERS = 0b1111;

    private final Block parent;
    @Nullable
    private final BlockState inside;
    private final int itemOctants;
    private final ItemTransforms transforms;

    VariantBakedModel(Block parent, VariantShape shape, ItemTransforms transforms) {
        this.parent = parent;
        this.inside = Insides.of(parent);
        this.itemOctants = Octants.ofItem(shape);
        this.transforms = transforms;
    }

    /** The parent's state that points the same way as ours. An item has no state and gets the default. */
    private BlockState parentState(@Nullable BlockState state) {
        return state == null ? parent.defaultBlockState() : PatternState.parentState(parent, state);
    }

    /**
     * Every direction has its own model. Looked up on every use (it's only a map lookup).
     * The parent's model may not exist yet when ours is created, and remembering it too early
     * would remember the "missing" model.
     */
    private static BakedModel modelOf(BlockState parentState) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(parentState);
    }

    /**
     * The parent's item model, for drawing our item. For connected-texture parents it's a separate,
     * plain model. Their block model is no use here: without a world, it puts a pillar's side
     * texture on its top.
     */
    private BakedModel parentItemModel() {
        return Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(parent.asItem());
    }

    /**
     * Called before getQuads when a chunk is built. Athena looks at the neighbors here, picks the
     * connected textures, and stores them in the data that getQuads receives.
     *
     * Unlike everywhere else, this passes OUR state: Athena asks it getAppearance(), and only
     * our own block can answer for faces that aren't a full block face.
     */
    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData parentData = modelOf(parentState(state)).getModelData(level, pos, state, data);
        Glass glass = lookAround(level, pos, state);
        return glass == null ? parentData : parentData.derive().with(GLASS, glass).build();
    }

    /** Returns null if there's nothing to cut: no neighbor of the same glass, or the parent isn't glass. */
    @Nullable
    private static Glass lookAround(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        Glass glass = null;
        for (Direction side : Direction.values()) {
            // For all but glass and ice this is false for every neighbor, so it costs little.
            if (!FaceHiding.isSameGlass(state, state, side)) continue;
            BlockPos neighborPos = pos.relative(side);
            BlockState neighbor = level.getBlockState(neighborPos);
            if (!FaceHiding.isSameGlass(state, neighbor, side)) continue;
            if (glass == null) glass = new Glass(new int[6], new ArrayList<>());
            glass.covered[side.ordinal()] = Octants.outerQuarters(Octants.of(neighbor), side.getOpposite());

            int ours = Octants.outerQuarters(Octants.of(state), side);
            // The game never hides faces of solid blocks this way, such as blue ice. It draws those itself.
            boolean gameHidesIt = FaceHiding.isFullBlock(neighbor) && neighbor.supportsExternalFaceHiding();
            if (gameHidesIt && ours != 0 && ours != ALL_QUARTERS) {
                ModelData neighborData = modelOf(neighbor).getModelData(level, neighborPos, neighbor, ModelData.EMPTY);
                glass.taken.add(new TakenFace(side, Octants.rects(ALL_QUARTERS & ~ours), neighbor, neighborData));
            }
        }
        return glass;
    }

    /**
     * The game asks once per side, for faces on the block's outer surface that a neighbor can
     * hide, and once with side == null, for faces that are always drawn. A null state means an item.
     */
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData data, @Nullable RenderType renderType) {
        int filled = state == null ? itemOctants : Octants.of(state);
        BlockState parentState = parentState(state);
        BakedModel model = state == null ? parentItemModel() : modelOf(parentState);
        List<BakedQuad> result = new ArrayList<>();
        Glass glass = data.get(GLASS);
        if (side != null) {
            int quarters = Octants.outerQuarters(filled, side);
            if (glass != null) quarters &= ~glass.covered[side.ordinal()];
            addFaces(result, model, parentState, side, Octants.rects(quarters), 0, rand, data, renderType);
        } else {
            for (Direction direction : Direction.values()) {
                List<Octants.Rect> rects = Octants.innerFaces(filled, direction);
                BlockState cut = Insides.onCut(inside, state, parentState, direction);
                if (cut == null) {
                    addFaces(result, model, parentState, direction, rects, 0.5F, rand, data, renderType);
                } else {
                    // A plain vanilla model. It doesn't need the parent's data, which is about connected
                    // textures. Without a render type it returns its faces in whichever layer the parent
                    // is drawn in (these parents all have exactly one).
                    addFaces(result, modelOf(cut), cut, direction, rects, 0.5F, rand, ModelData.EMPTY, null);
                }
            }
            if (glass != null) {
                for (TakenFace face : glass.taken) {
                    // The face looks toward us and lies on the far side of our block: a whole block "inward".
                    addFaces(result, modelOf(face.fullBlock), face.fullBlock, face.side.getOpposite(), face.rects, 1, rand, face.data, renderType);
                }
            }
        }
        return result;
    }

    private static void addFaces(List<BakedQuad> result, BakedModel model, BlockState modelState, Direction side,
                                 List<Octants.Rect> rects, float inward, RandomSource rand, ModelData data, @Nullable RenderType renderType) {
        if (rects.isEmpty()) return;
        for (BakedQuad quad : model.getQuads(modelState, side, rand, data, renderType)) {
            // Asked without world data, Athena's pillar and giant models return all six sides at once.
            if (quad.getDirection() != side) continue;
            for (Octants.Rect rect : rects) {
                BakedQuad piece = QuadClipper.clip(quad, side, rect, inward);
                if (piece != null) result.add(piece);
            }
        }
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        BlockState parentState = parentState(state);
        return modelOf(parentState).getRenderTypes(parentState, rand, data);
    }

    /** For items. Without this, glass variants would be opaque in the inventory. */
    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return parentItemModel().getRenderTypes(new ItemStack(parent), fabulous);
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        BlockState parentState = parentState(state);
        return modelOf(parentState).useAmbientOcclusion(parentState, data, renderType);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return modelOf(parent.defaultBlockState()).useAmbientOcclusion();
    }

    /** The texture of break and footstep particles. */
    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        return modelOf(parent.defaultBlockState()).getParticleIcon(data);
    }

    @Override
    @SuppressWarnings("deprecation") // Older callers still use the version without model data.
    public TextureAtlasSprite getParticleIcon() {
        return modelOf(parent.defaultBlockState()).getParticleIcon();
    }

    /** How the item is turned and scaled in the inventory, in hand, on the ground... */
    @Override
    @SuppressWarnings("deprecation")
    public ItemTransforms getTransforms() {
        return transforms;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
