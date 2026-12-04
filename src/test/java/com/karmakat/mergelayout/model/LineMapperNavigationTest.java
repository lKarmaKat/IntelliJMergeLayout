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
