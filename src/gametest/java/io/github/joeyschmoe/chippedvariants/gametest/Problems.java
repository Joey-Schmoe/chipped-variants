package io.github.joeyschmoe.chippedvariants.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Collects everything a test finds wrong. A test looks at thousands of blocks, and "812 wrong,
 * for example these" says much more than only the first one.
 */
final class Problems {
    private final List<String> found = new ArrayList<>();
    private int checks;

    /** Counts one check, and remembers the message if it failed. */
    void check(boolean ok, String message) {
        checks++;
        if (!ok) found.add(message);
    }

    /** Ends the test. Having checked nothing also fails, since that means the test itself is broken. */
    void finish(GameTestHelper helper) {
        if (checks == 0) helper.fail("Nothing was checked");
        if (!found.isEmpty()) {
            // Examples from all over the list. The first few are often all the same problem.
            int examples = Math.min(8, found.size());
            List<String> spread = IntStream.range(0, examples).mapToObj(i -> found.get(i * found.size() / examples)).toList();
            helper.fail(found.size() + " of " + checks + " checks failed, e.g. " + spread);
        }
        helper.succeed();
    }
}
