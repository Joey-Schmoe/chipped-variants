package io.github.joeyschmoe.chippedvariants.compat;

import com.simibubi.create.api.schematic.requirement.SchematicRequirementRegistries;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.schematics.requirement.ItemRequirement.ItemUseType;

import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock;
import org.violetmoon.quark.content.building.block.VerticalSlabBlock.VerticalSlabType;

/**
 * The only class that uses Create's code. Create is optional, and Java loads a class when it's first
 * used, so nothing outside may touch this one unless Create is installed.
 */
public final class CreateCompat {
    private CreateCompat() {}

    /**
     * Tells Create what our vertical slabs cost in a schematic. On its own it only counts vanilla's
     * double slabs as two items. A double vertical slab would cost one and drop two, so a
     * Schematicannon could make slabs out of nothing.
     */
    public static void register() {
        for (VariantRegistry.Registered v : VariantRegistry.variants()) {
            if (v.shape() != VariantShape.VERTICAL_SLAB) continue;
            SchematicRequirementRegistries.BLOCKS.register(v.block().get(), (state, blockEntity) -> costOf(state));
        }
    }

    private static ItemRequirement costOf(BlockState state) {
        int count = state.getValue(VerticalSlabBlock.TYPE) == VerticalSlabType.DOUBLE ? 2 : 1;
        return new ItemRequirement(ItemUseType.CONSUME, new ItemStack(state.getBlock(), count));
    }
}
