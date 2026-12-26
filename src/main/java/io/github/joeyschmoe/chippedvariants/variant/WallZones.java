package io.github.joeyschmoe.chippedvariants.variant;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Where a vertical slab goes when a wall is clicked: near the left or right edge of the face it
 * becomes a fin on that side, in the middle it lies flat against the wall (Quark's own result).
 * Quark looks at the click position only on floors and ceilings.
 *
 * There is a copy of this class in Vertical Slab Zones, our separate mod for Quark's own vertical
 * slabs (docs/placement-design.md, section 9). Both must give the same answers, or slabs of the same
 * shape place differently: a change to the zones here has to be made there too. That's also why this
 * class doesn't use our blocks or Quark's classes. Applying the rule to a slab that already follows
 * it changes nothing.
 */
public final class WallZones {
    /**
     * How far from the middle of the face, in blocks, a click must land to make a fin. The edge is
     * 0.5, so each edge zone is 5 of the face's 16 pixels wide and the middle 6. Started at 4 pixels;
     * widened after the first in-game test (Dec 20) found the edge zones a little small.
     */
    public static final double FIN_FROM = 3.0 / 16;

    private WallZones() {}

    /**
     * The direction the slab's open face should look toward, or null to keep Quark's result
     * (a floor or ceiling click, or the middle of a wall).
     *
     * @param clickedFace the clicked face of the block that was clicked
     * @param offset      the click position minus the center of the space the slab goes into
     */
    @Nullable
    public static Direction openToward(Direction clickedFace, Vec3 offset) {
        if (!clickedFace.getAxis().isHorizontal()) return null;
        // The horizontal direction that lies in the clicked face.
        Direction along = clickedFace.getClockWise();
        double distance = along.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? offset.get(along.getAxis()) : -offset.get(along.getAxis());
        // A click on the "along" side puts the slab in that half, so its open face looks back the other way.
        if (distance >= FIN_FROM) return along.getOpposite();
        if (distance <= -FIN_FROM) return along;
        return null;
    }
}
