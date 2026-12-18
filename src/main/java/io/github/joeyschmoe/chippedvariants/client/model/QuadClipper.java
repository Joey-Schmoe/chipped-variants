package io.github.joeyschmoe.chippedvariants.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * Cuts a quad (one flat rectangle of a model) down to part of a block face, and can move
 * it into the block. The texture is cut, not squeezed: what remains looks exactly as before.
 *
 * The idea of building shapes by cropping and moving a full block's quads comes from
 * Create's copycat models (BakedModelHelper.cropAndMove, MIT). The math here is our own.
 *
 * A quad's data is an int array holding 4 corners ("vertices") one after the other. Each
 * corner is x, y, z, color, u, v, light, normal. Positions and u/v (the point on the
 * texture) are floats stored as raw int bits.
 */
final class QuadClipper {
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
    private static final int U = 4;
    private static final int V = 5;
    private static final float EPSILON = 1.0E-4F;

    private QuadClipper() {}

    /**
     * @param side   the side the quad faces
     * @param rect   the part of that side to keep
     * @param inward how far to move the result into the block, away from {@code side}
     * @return the cut quad, the same quad if nothing changes, or null if it's entirely outside the rectangle
     */
    @Nullable
    static BakedQuad clip(BakedQuad quad, Direction side, Octants.Rect rect, float inward) {
        int[] in = quad.getVertices();
        int a = Octants.firstAxis(side), b = Octants.secondAxis(side);

        float minA = Float.MAX_VALUE, minB = Float.MAX_VALUE, maxA = -Float.MAX_VALUE, maxB = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < 4; vertex++) {
            minA = Math.min(minA, get(in, vertex, a));
            maxA = Math.max(maxA, get(in, vertex, a));
            minB = Math.min(minB, get(in, vertex, b));
            maxB = Math.max(maxB, get(in, vertex, b));
        }
        boolean outside = Math.min(maxA, rect.maxA()) - Math.max(minA, rect.minA()) < EPSILON
                || Math.min(maxB, rect.maxB()) - Math.max(minB, rect.minB()) < EPSILON;
        if (outside) return null;
        boolean fits = minA >= rect.minA() - EPSILON && maxA <= rect.maxA() + EPSILON
                && minB >= rect.minB() - EPSILON && maxB <= rect.maxB() + EPSILON;
        if (fits && inward == 0) return quad;

        int[] out = in.clone();
        int depthAxis = side.getAxis().ordinal();
        float move = -inward * side.getAxisDirection().getStep();
        for (int vertex = 0; vertex < 4; vertex++) {
            if (!fits) {
                float newA = Math.clamp(get(in, vertex, a), rect.minA(), rect.maxA());
                float newB = Math.clamp(get(in, vertex, b), rect.minB(), rect.maxB());
                set(out, vertex, a, newA);
                set(out, vertex, b, newB);
                moveTexturePoint(in, out, vertex, a, b, newA, newB);
            }
            set(out, vertex, depthAxis, get(in, vertex, depthAxis) + move);
        }
        return new BakedQuad(out, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /**
     * Finds which texture point the original quad shows at the corner's new position.
     * s and t say how far that position is along the edges from corner 0 to 1 and from
     * corner 0 to 3, from 0 to 1; the texture point is the same mix of the corners' points.
     * This works for rotated and mirrored textures too.
     */
    private static void moveTexturePoint(int[] in, int[] out, int vertex, int a, int b, float newA, float newB) {
        float a0 = get(in, 0, a), b0 = get(in, 0, b);
        float s = along(get(in, 1, a) - a0, get(in, 1, b) - b0, newA - a0, newB - b0);
        float t = along(get(in, 3, a) - a0, get(in, 3, b) - b0, newA - a0, newB - b0);
        for (int field = U; field <= V; field++) {
            float start = get(in, 0, field);
            set(out, vertex, field, start + s * (get(in, 1, field) - start) + t * (get(in, 3, field) - start));
        }
    }

    /** How far the point (a, b) lies along an edge, as a fraction of the edge's length. */
    private static float along(float edgeA, float edgeB, float a, float b) {
        return (edgeA * a + edgeB * b) / (edgeA * edgeA + edgeB * edgeB);
    }

    private static float get(int[] data, int vertex, int field) {
        return Float.intBitsToFloat(data[vertex * STRIDE + field]);
    }

    private static void set(int[] data, int vertex, int field, float value) {
        data[vertex * STRIDE + field] = Float.floatToRawIntBits(value);
    }
}
