package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.List;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry;
import io.github.joeyschmoe.chippedvariants.registry.VariantRegistry.Registered;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The test server has Create. With -PwithoutCreate it doesn't, to check that our mod works without it. */
@GameTestHolder(ChippedVariants.MOD_ID)
@PrefixGameTestTemplate(false)
public class CreateTests {
    /** A schematic must ask for exactly what breaking the block gives back, or a Schematicannon could copy items. */
    @GameTest(template = "empty")
    public static void schematicCost(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            ChippedVariants.LOGGER.info("schematicCost: skipped, Create isn't installed");
            helper.succeed();
            return;
        }
        Problems problems = new Problems();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        ItemStack silkTouch = VariantDataTests.silkTouch(helper);
        int doubles = 0;
        for (Registered v : VariantRegistry.variants()) {
            for (BlockState state : v.block().get().getStateDefinition().getPossibleStates()) {
                // The same for every direction, so one is enough. Stairs always are one item.
                String text = state.toString();
                if (text.contains("waterlogged=true") || text.contains("pattern_axis=x") || text.contains("pattern_axis=z")
                        || text.contains("bark=true") || (text.contains("pattern_facing=") && !text.contains("pattern_facing=north"))
                        || (text.contains("shape=") && state != v.block().get().defaultBlockState())) continue;
                // With Silk Touch, because plain glass and ice give nothing back without it.
                List<String> drops = Block.getDrops(state, helper.getLevel(), pos, null, null, silkTouch).stream().map(Object::toString).toList();
                List<String> cost = Schematics.costOf(state);
                if (text.contains("type=double")) {
                    doubles++;
                    problems.check(drops.size() == 1 && drops.getFirst().startsWith("2 "), "Test setup: " + state + " drops " + drops);
                }
                problems.check(cost.equals(drops), state + " costs " + cost + " in a schematic, but drops " + drops);
            }
        }
        long slabs = VariantRegistry.variants().stream().filter(v -> v.shape() != VariantShape.STAIRS).count();
        problems.check(doubles == slabs, "Test setup: checked " + doubles + " double slabs of " + slabs);
        problems.finish(helper);
    }

    /**
     * Everything that uses Create's code. NeoForge lists the methods of the class above to find its tests,
     * which would fail without Create if one of them, even a lambda, had a Create type in its signature.
     */
    private static final class Schematics {
        static List<String> costOf(BlockState state) {
            return ItemRequirement.of(state, null).getRequiredItems().stream().map(required -> required.stack.toString()).toList();
        }
    }
}
