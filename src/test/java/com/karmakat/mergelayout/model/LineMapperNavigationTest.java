package com.karmakat.mergelayout.model;

import junit.framework.TestCase;

import java.util.List;

public class LineMapperNavigationTest extends TestCase {
    private static MergeModel model() {
        // base: a b c d e f ; left inserts 2 lines after a ; right changes e
        List<String> base = List.of("a", "b", "c", "d", "e", "f", "");
        List<String> left = List.of("a", "x", "y", "b", "c", "d", "e", "f", "");
        List<String> right = List.of("a", "b", "c", "d", "E", "f", "");
        return new MergeModel(left, base, right, List.of(
                new RawFragment(new LineRange(1, 3), new LineRange(1, 1), new LineRange(1, 1)),
                new RawFragment(new LineRange(6, 7), new LineRange(4, 5), new LineRange(4, 5))),
                new InMemoryResultText(String.join(Character.toString((char) 10), base)));
    }

    public void testMapsWithConstantOffsetOutsideChanges() {
        MergeModel m = model();
        LineMapper l2r = new LineMapper(m.changes(), Side.LEFT);
        assertEquals(0, l2r.map(0));
        assertEquals(1, l2r.map(1)); // inside the left-only insertion: right edge
        assertEquals(1, l2r.map(3)); // "b"
        assertEquals(4, l2r.map(6)); // changed line
        assertEquals(5, l2r.map(7)); // "f"
        LineMapper r2l = new LineMapper(m.changes(), Side.RIGHT);
        assertEquals(3, r2l.map(1)); // "b"
        assertEquals(7, r2l.map(5)); // "f"
    }

    public void testMapsBetweenLeftAndTheResultAndBack() {
        MergeModel m = model(); // the Result starts as the base
        LineMapper l2m = new LineMapper(m.changes(), MergeChange::left, MergeChange::result);
        assertEquals(0, l2m.map(0));
        assertEquals(1, l2m.map(3)); // left "b" faces result "b"
        assertEquals(5, l2m.map(7)); // "f"
        LineMapper m2l = new LineMapper(m.changes(), MergeChange::result, MergeChange::left);
        assertEquals(3, m2l.map(1));
        assertEquals(7, m2l.map(5));
    }

    public void testTheShorterBlockStandsStillWhileTheLongerOneScrollsBy() {
        // left: 15 lines (5..20) against right: 2 lines (5..7) -- the right side must not move back and forth
        java.util.List<String> base = new java.util.ArrayList<>();
        java.util.List<String> left = new java.util.ArrayList<>();
        java.util.List<String> right = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) { base.add("c" + i); left.add("c" + i); right.add("c" + i); }
        for (int i = 0; i < 5; i++) base.add("b" + i);
        for (int i = 0; i < 15; i++) left.add("L" + i);
        for (int i = 0; i < 2; i++) right.add("R" + i);
        for (int i = 0; i < 20; i++) { base.add("t" + i); left.add("t" + i); right.add("t" + i); }
        MergeModel m = new MergeModel(left, base, right,
                java.util.List.of(new RawFragment(new LineRange(5, 20), new LineRange(5, 10), new LineRange(5, 7))),
                new InMemoryResultText(String.join(Character.toString((char) 10), base)));
        LineMapper l2r = new LineMapper(m.changes(), Side.LEFT);
        int previous = -1;
        for (int line = 0; line < 40; line++) {
            int mapped = l2r.map(line);
            assertTrue("never goes up when the line goes down (line " + line + ")", mapped >= previous);
            previous = mapped;
        }
        assertEquals(5, l2r.map(5));
        assertEquals(6, l2r.map(6));
        assertEquals("then the short block stands still", 7, l2r.map(7));
        assertEquals(7, l2r.map(19));
        assertEquals("and the lines after the block face each other again", 7, l2r.map(20));
        assertEquals(8, l2r.map(21));
    }

    public void testNavigationFollowsResultLines() {
        MergeModel m = model();
        MergeChange first = m.changes().get(0);
        MergeChange second = m.changes().get(1);
        assertSame(first, ChangeNavigation.next(m, 0, false));
        assertSame(second, ChangeNavigation.next(m, first.result().start(), false));
        assertNull(ChangeNavigation.next(m, second.result().start(), false));
        assertSame(first, ChangeNavigation.previous(m, second.result().start(), false));
        assertNull(ChangeNavigation.previous(m, first.result().start(), false));
        m.ignore(first);
        assertNull(ChangeNavigation.previous(m, second.result().start(), false));
    }

    public void testDisplayLinesIsOneBasedAndInclusive() {
        assertEquals("1–3", new LineRange(0, 3).displayLines());
        assertEquals("5", new LineRange(4, 5).displayLines());
        assertEquals("5", new LineRange(4, 4).displayLines());
    }
}
