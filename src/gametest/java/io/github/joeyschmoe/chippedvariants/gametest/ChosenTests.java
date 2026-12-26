package io.github.joeyschmoe.chippedvariants.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import io.github.joeyschmoe.chippedvariants.ChippedVariants;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/**
 * Runs only some of the tests, to save time while working on something:
 *
 *   ./gradlew runGameTestServer -Ptests=drops,tags
 *
 * For a commit, all tests must run: leave the option out. NeoForge finds the tests by itself. With the
 * option, build.gradle gives it a namespace that doesn't exist, so it finds none, and this class adds
 * the chosen ones.
 */
@EventBusSubscriber(modid = ChippedVariants.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class ChosenTests {
    private static final List<Class<?>> CLASSES = List.of(BehaviorTests.class, CreateTests.class, HotkeyTests.class, PatternTests.class,
            PlacementTests.class, ShapeRuleTests.class, TidyInventoryTests.class, TidyTests.class,
            VariantDataTests.class, VariantRecipeTests.class);

    @SubscribeEvent
    @SuppressWarnings("deprecation") // the event itself would drop them again, because of the namespace
    static void register(RegisterGameTestsEvent event) {
        String option = System.getProperty("chipped_variants.tests");
        if (option == null) return;
        List<String> wanted = new ArrayList<>(List.of(option.split(",")));
        int chosen = 0, all = 0;
        for (Class<?> tests : CLASSES) {
            for (Method test : tests.getDeclaredMethods()) {
                if (!test.isAnnotationPresent(GameTest.class)) continue;
                all++;
                if (!wanted.contains(test.getName())) continue;
                GameTestRegistry.register(test, Set.of());
                chosen++;
            }
        }
        if (chosen != wanted.size()) throw new IllegalArgumentException("Unknown test, or one named twice: " + option);
        ChippedVariants.LOGGER.warn("NOT A FULL TEST RUN: only {} of {} tests", chosen, all);
    }
}
