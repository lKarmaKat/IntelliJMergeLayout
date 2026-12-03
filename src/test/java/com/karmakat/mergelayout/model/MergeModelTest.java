package com.karmakat.mergelayout.model;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class MergeModelTest {
    /** A zone of the merge for tests: the three versions of the lines. */
    private record Zone(List<String> left, List<String> base, List<String> right) {
    }

    private static List<String> l(String... lines) {
        return List.of(lines);
    }

    /** Text made of "keep" separators between zones, with its fragments. */
    private static final class Fixture {
        final List<String> left = new ArrayList<>();
        final List<String> base = new ArrayList<>();
        final List<String> right = new ArrayList<>();
        final List<RawFragment> fragments = new ArrayList<>();
        int separators;

        Fixture keep(String line) {
            left.add(line);
            base.add(line);
            right.add(line);
            return this;
        }

        Fixture zone(Zone z) {
            fragments.add(new RawFragment(range(left, z.left()), range(base, z.base()), range(right, z.right())));
            return this;
        }

        private static LineRange range(List<String> target, List<String> add) {
            int s = target.size();
            target.addAll(add);
            return new LineRange(s, target.size());
        }

        MergeModel model(InMemoryResultText result) {
            return new MergeModel(left, base, right, fragments, result);
        }

        InMemoryResultText baseResult() {
            return new InMemoryResultText(Lines.join(base));
        }
    }

    private static Fixture threeConflicts() {
        return new Fixture()
                .keep("head")
                .zone(new Zone(l("L1", "L1b"), l("B1"), l("R1")))
                .keep("mid1")
                .zone(new Zone(l("L2"), l("B2", "B2b"), l("R2")))
                .keep("mid2")
                .zone(new Zone(l("L3"), l("B3"), l("R3", "R3b", "R3c")))
                .keep("tail");
    }

    @Test
    public void classifiesZones() {
        Fixture f = new Fixture().keep("a")
                .zone(new Zone(l("L"), l("B"), l("R")))          // conflict
                .keep("b")
                .zone(new Zone(l("L", "L2"), l("B"), l("B")))    // left only
                .keep("c")
                .zone(new Zone(l("B"), l("B"), l("R")))          // right only
                .keep("d")
                .zone(new Zone(l("S"), l("B"), l("S")))          // same on both
                .keep("e")
                .zone(new Zone(l("B"), l("B"), l("B")))          // identical: dropped
                .keep("f");
        MergeModel m = f.model(f.baseResult());
        assertEquals(List.of(ChangeType.CONFLICT, ChangeType.LEFT_ONLY, ChangeType.RIGHT_ONLY, ChangeType.SAME_ON_BOTH),
                     m.changes().stream().map(MergeChange::type).toList());
        assertEquals(4, m.openChangeCount());
        assertEquals(1, m.openConflictCount());
    }

    @Test
    public void acceptReplacesTheZoneAndShiftsTheFollowingOnes() {
        Fixture f = threeConflicts();
        InMemoryResultText result = f.baseResult();
        MergeModel m = f.model(result);
        MergeChange c1 = m.changes().get(0);
        MergeChange c2 = m.changes().get(1);

        m.accept(c1, Side.LEFT); // 1 line -> 2 lines
        assertEquals("head\nL1\nL1b\nmid1\nB2\nB2b\nmid2\nB3\ntail", result.text());
        assertEquals(new LineRange(1, 3), c1.result());
        assertEquals(new LineRange(4, 6), c2.result());
        assertEquals(ChangeState.APPLIED_LEFT, c1.state());
        assertTrue(c1.isResolved());

        m.accept(c2, Side.RIGHT); // 2 lines -> 1 line
        assertEquals("head\nL1\nL1b\nmid1\nR2\nmid2\nB3\ntail", result.text());
        assertEquals(new LineRange(6, 7), m.changes().get(2).result());
    }

    @Test
    public void ignoreAndResetRestoreTheBase() {
        Fixture f = threeConflicts();
        InMemoryResultText result = f.baseResult();
        String original = result.text();
        MergeModel m = f.model(result);
        MergeChange c = m.changes().get(2);

        m.accept(c, Side.RIGHT);
        assertEquals(ChangeState.APPLIED_RIGHT, c.state());
        m.ignore(c);
        assertEquals(original, result.text());
        assertEquals(ChangeState.IGNORED, c.state());
        assertTrue(c.isResolved());

        m.accept(c, Side.LEFT);
        m.reset(c);
        assertEquals(original, result.text());
        assertEquals(ChangeState.OPEN, c.state());
        assertFalse(c.isResolved());
    }

    @Test
    public void conflictNumbersAreStableAndOnlyOpenConflictsAreDisplayed() {
        Fixture f = threeConflicts();
        MergeModel m = f.model(f.baseResult());
        List<MergeChange> c = m.changes();
        assertEquals(List.of(1, 2, 3), c.stream().map(MergeChange::displayedNumber).toList());

        m.accept(c.get(1), Side.LEFT);
        assertEquals(List.of(1, 0, 3), c.stream().map(MergeChange::displayedNumber).toList());
        assertEquals(2, m.openConflictCount());
        assertEquals(2, c.get(1).conflictNumber()); // still known, just not displayed

        m.reset(c.get(1));
        assertEquals(List.of(1, 2, 3), c.stream().map(MergeChange::displayedNumber).toList());
    }

    @Test
    public void nonConflictsAreNeverNumbered() {
        Fixture f = new Fixture().keep("a").zone(new Zone(l("L"), l("B"), l("B"))).keep("b")
                .zone(new Zone(l("L"), l("B"), l("R"))).keep("c");
        MergeModel m = f.model(f.baseResult());
        assertEquals(0, m.changes().get(0).displayedNumber());
        assertEquals(1, m.changes().get(1).displayedNumber());
    }

    @Test
    public void pureAdditionAndPureDeletion() {
        Fixture f = new Fixture().keep("a")
                .zone(new Zone(l("added1", "added2"), l(), l()))   // added on the left, empty in base
                .keep("b")
                .zone(new Zone(l("X"), l("X"), l()))               // deleted on the right
                .keep("c");
        InMemoryResultText result = f.baseResult();
        MergeModel m = f.model(result);
        assertEquals(ChangeType.LEFT_ONLY, m.changes().get(0).type());
        assertEquals(ChangeType.RIGHT_ONLY, m.changes().get(1).type());
        assertTrue(m.changes().get(0).result().isEmpty());

        m.accept(m.changes().get(0), Side.LEFT);
        m.accept(m.changes().get(1), Side.RIGHT);
        assertEquals("a\nadded1\nadded2\nb\nc", result.text());
        assertEquals(new LineRange(1, 3), m.changes().get(0).result());
        assertTrue(m.changes().get(1).result().isEmpty());
    }

    @Test
    public void zoneAtTheEndOfTheFile() {
        Fixture f = new Fixture().keep("a").zone(new Zone(l("L", ""), l("B", ""), l("R", "")));
        InMemoryResultText result = f.baseResult();
        MergeModel m = f.model(result);
        m.accept(m.changes().get(0), Side.RIGHT);
        assertEquals("a\nR\n", result.text());
    }

    @Test
    public void changeAtResultLine() {
        Fixture f = threeConflicts();
        MergeModel m = f.model(f.baseResult());
        assertNull(m.changeAtResultLine(0));
        assertSame(m.changes().get(0), m.changeAtResultLine(1));
        assertSame(m.changes().get(1), m.changeAtResultLine(3));
        assertSame(m.changes().get(1), m.changeAtResultLine(4));
    }

    @Test
    public void userEditsMoveTheRangesWithoutResolvingAnything() {
        Fixture f = threeConflicts();
        MergeModel m = f.model(f.baseResult());
        MergeChange c1 = m.changes().get(0); // result [1,2)
        MergeChange c2 = m.changes().get(1); // result [3,5)

        m.onResultLinesReplaced(0, 0, 2);    // 2 lines inserted before everything
        assertEquals(new LineRange(3, 4), c1.result());
        assertEquals(new LineRange(5, 7), c2.result());

        m.onResultLinesReplaced(7, 7, 1);    // inserted right after the end of c2 (between c2 and mid2)
        assertEquals(new LineRange(5, 7), c2.result());

        m.onResultLinesReplaced(5, 5, 1);    // inserted exactly at the start of c2: goes before it
        assertEquals(new LineRange(6, 8), c2.result());

        m.onResultLinesReplaced(7, 8, 3);    // edit inside c2 (one of its lines becomes 3)
        assertEquals(new LineRange(6, 10), c2.result());

        assertFalse(c1.isResolved());
        assertFalse(c2.isResolved());
    }

    @Test
    public void anEditSwallowingAChangeMakesItsRangeCoverTheReplacement() {
        Fixture f = threeConflicts();
        MergeModel m = f.model(f.baseResult());
        MergeChange c2 = m.changes().get(1); // result [3,5)
        m.onResultLinesReplaced(0, 3, 1); // lines [0,3) (head, first zone, mid1) become one line
        assertEquals("the swallowed change covers what replaced it", new LineRange(0, 1), m.changes().get(0).result());
        assertEquals(new LineRange(1, 3), c2.result()); // the next one just moves up by two lines
    }

    @Test
    public void anEditOverlappingSeveralChangesKeepsTheRangesSortedAndDisjoint() {
        Fixture f = threeConflicts(); // results: [1,2) [3,5) [6,7)
        MergeModel m = f.model(f.baseResult());
        m.onResultLinesReplaced(1, 4, 1); // covers the end of change 0 and the start of change 1
        assertSortedAndDisjoint(m, 6);

        Fixture g = threeConflicts();
        MergeModel n = g.model(g.baseResult());
        n.onResultLinesReplaced(1, 7, 2); // covers all three changes
        assertSortedAndDisjoint(n, 5);
    }

    @Test
    public void adjacentZonesWithoutSeparator() {
        Fixture f = new Fixture().keep("a")
                .zone(new Zone(l("L1"), l("B1"), l("R1")))
                .zone(new Zone(l("L2", "L2b"), l("B2"), l("R2")))
                .keep("z");
        InMemoryResultText result = f.baseResult();
        MergeModel m = f.model(result);
        assertEquals(new LineRange(1, 2), m.changes().get(0).result());
        assertEquals(new LineRange(2, 3), m.changes().get(1).result());

        m.accept(m.changes().get(1), Side.LEFT);
        m.accept(m.changes().get(0), Side.RIGHT);
        assertEquals("a\nR1\nL2\nL2b\nz", result.text());
        assertSortedAndDisjoint(m, 5);
    }

    @Test
    public void emptyTextsAndEmptyResultRanges() {
        // An empty file is one empty line (platform convention); the left side wrote "L" into it.
        Fixture f = new Fixture().zone(new Zone(l("L"), l(""), l("")));
        InMemoryResultText result = new InMemoryResultText("");
        MergeModel m = f.model(result);
        assertEquals(1, m.changes().get(0).result().length());
        m.accept(m.changes().get(0), Side.LEFT);
        assertEquals("L", result.text());
        m.reset(m.changes().get(0));
        assertEquals("", result.text());

        // an empty result range next to another change
        Fixture g = new Fixture().keep("a")
                .zone(new Zone(l("added"), l(), l()))
                .zone(new Zone(l("L"), l("B"), l("R")))
                .keep("b");
        InMemoryResultText r2 = g.baseResult();
        MergeModel m2 = g.model(r2);
        m2.accept(m2.changes().get(0), Side.LEFT);
        m2.accept(m2.changes().get(1), Side.RIGHT);
        assertEquals("a\nadded\nR\nb", r2.text());
    }

    @Test
    public void editsMadeByTheModelAreNotCountedTwice() {
        Fixture f = threeConflicts();
        InMemoryResultText inner = f.baseResult();
        MergeModel[] holder = new MergeModel[1];
        // A ResultText that, like a document listener, reports every edit back to the model.
        ResultText reporting = (s, e, lines) -> {
            inner.replaceLines(s, e, lines);
            holder[0].onResultLinesReplaced(s, e, lines.size());
        };
        holder[0] = new MergeModel(f.left, f.base, f.right, f.fragments, reporting);
        holder[0].accept(holder[0].changes().get(0), Side.LEFT);
        assertEquals(new LineRange(1, 3), holder[0].changes().get(0).result());
        assertEquals(new LineRange(4, 6), holder[0].changes().get(1).result());
    }

    @Test
    public void randomOperationsKeepTheResultConsistentWithTheChosenVersions() {
        Random random = new Random(42);
        for (int round = 0; round < 200; round++) {
            Fixture f = new Fixture().keep("start");
            int zones = 1 + random.nextInt(6);
            for (int z = 0; z < zones; z++) {
                f.zone(new Zone(randomLines(random, "L" + z), randomLines(random, "B" + z), randomLines(random, "R" + z)));
                f.keep("sep" + z);
            }
            InMemoryResultText result = f.baseResult();
            MergeModel m = f.model(result);
            if (m.changes().isEmpty()) continue;

            for (int step = 0; step < 25; step++) {
                MergeChange c = m.changes().get(random.nextInt(m.changes().size()));
                switch (random.nextInt(4)) {
                    case 0 -> m.accept(c, Side.LEFT);
                    case 1 -> m.accept(c, Side.RIGHT);
                    case 2 -> m.ignore(c);
                    default -> m.reset(c);
                }
                assertConsistent(f, m, result);
            }
        }
    }

    @Test
    public void randomUserEditsAndOperationsNeverCorruptTheRanges() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            Fixture f = new Fixture().keep("start");
            int zones = 1 + random.nextInt(5);
            for (int z = 0; z < zones; z++) {
                f.zone(new Zone(randomLines(random, "L" + z), randomLines(random, "B" + z), randomLines(random, "R" + z)));
                if (random.nextBoolean()) f.keep("sep" + z); // zones may be adjacent
            }
            InMemoryResultText result = f.baseResult();
            MergeModel[] holder = new MergeModel[1];
            ResultText reporting = (s, e, lines) -> {
                result.replaceLines(s, e, lines);
                holder[0].onResultLinesReplaced(s, e, lines.size());
            };
            MergeModel m = new MergeModel(f.left, f.base, f.right, f.fragments, reporting);
            holder[0] = m;
            if (m.changes().isEmpty()) continue;

            for (int step = 0; step < 30; step++) {
                if (random.nextInt(3) == 0) {
                    int s = random.nextInt(result.lineCount() + 1);
                    int e = Math.min(result.lineCount(), s + random.nextInt(4));
                    List<String> typed = randomLines(random, "typed");
                    // a user edit: the document changes, then the model is told
                    result.replaceLines(s, e, typed);
                    m.onResultLinesReplaced(s, e, typed.size());
                }
                else {
                    MergeChange c = m.changes().get(random.nextInt(m.changes().size()));
                    switch (random.nextInt(4)) {
                        case 0 -> m.accept(c, Side.LEFT);
                        case 1 -> m.accept(c, Side.RIGHT);
                        case 2 -> m.ignore(c);
                        default -> m.reset(c);
                    }
                }
                assertSortedAndDisjoint(m, result.lineCount());
            }
        }
    }

    private static void assertSortedAndDisjoint(MergeModel m, int lineCount) {
        int previousEnd = 0;
        for (MergeChange c : m.changes()) {
            LineRange r = c.result();
            assertTrue("change " + c.index() + " " + r + " starts before " + previousEnd, r.start() >= previousEnd);
            assertTrue("change " + c.index() + " " + r + " ends after the text (" + lineCount + " lines)", r.end() <= lineCount);
            previousEnd = r.end();
        }
    }

    private static List<String> randomLines(Random random, String prefix) {
        int n = random.nextInt(4); // 0..3, so additions and deletions are covered
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) lines.add(prefix + "_" + i + "_" + random.nextInt(3));
        return lines;
    }

    /** Result must be the base text where each change shows the version its state says. */
    private static void assertConsistent(Fixture f, MergeModel m, InMemoryResultText result) {
        List<String> expected = new ArrayList<>();
        int cursor = 0;
        for (MergeChange c : m.changes()) {
            expected.addAll(f.base.subList(cursor, c.base().start()));
            List<String> version = switch (c.state()) {
                case APPLIED_LEFT -> f.left.subList(c.left().start(), c.left().end());
                case APPLIED_RIGHT -> f.right.subList(c.right().start(), c.right().end());
                default -> f.base.subList(c.base().start(), c.base().end());
            };
            assertEquals("range start of change " + c.index(), expected.size(), c.result().start());
            expected.addAll(version);
            assertEquals("range end of change " + c.index(), expected.size(), c.result().end());
            cursor = c.base().end();
        }
        expected.addAll(f.base.subList(cursor, f.base.size()));
        assertEquals(Lines.join(expected), result.text());
    }
}
