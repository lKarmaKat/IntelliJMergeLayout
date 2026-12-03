package com.karmakat.mergelayout.model;

import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The model fed by the platform's real three-way diff on the generated test repository's texts. */
public class ModelWithPlatformDiffTest extends BasePlatformTestCase {
    private static String fixture(String name) throws IOException {
        return Files.readString(Path.of("src", "test", "resources", "fixtures", "AidCalculator." + name + ".txt"),
                                StandardCharsets.UTF_8);
    }

    public void testConflictsAreFoundAndResolveAsExpected() throws IOException {
        String left = fixture("left");
        String base = fixture("base");
        String right = fixture("right");
        List<RawFragment> fragments = ThreeWayDiffer.compute(left, base, right, new EmptyProgressIndicator());
        InMemoryResultText result = new InMemoryResultText(base);
        MergeModel model = new MergeModel(Lines.split(left), Lines.split(base), Lines.split(right), fragments, result);

        assertEquals(5, model.changes().size());
        assertEquals(3, model.openConflictCount());
        assertEquals(List.of(1, 2, 3), model.changes().stream().filter(MergeChange::isConflict)
                .map(MergeChange::displayedNumber).toList());

        // Take the left side everywhere it changed, the right side elsewhere.
        for (MergeChange c : model.changes()) {
            model.accept(c, c.type() == ChangeType.RIGHT_ONLY ? Side.RIGHT : Side.LEFT);
        }
        assertEquals(0, model.openChangeCount());
        assertEquals(0, model.openConflictCount());

        String merged = result.text();
        assertTrue(merged.contains("computeAid(double income, int children, boolean single)")); // conflict 1, left
        assertTrue(merged.contains("amount > 6000"));                                          // conflict 2, left
        assertTrue(merged.contains("Math.floor(amount)"));                                      // conflict 3, left
        assertTrue(merged.contains("describe()"));                                              // left-only addition
        assertTrue(merged.contains("\"Aid amount: \""));                                        // right-only change
        assertFalse(merged.contains("isLegacyEligible"));                                       // right-only deletion

        // Reset everything: back to the base text.
        for (MergeChange c : model.changes()) model.reset(c);
        assertEquals(base, result.text());
        assertEquals(3, model.openConflictCount());
    }
}
