package com.karmakat.mergelayout.model;

import junit.framework.TestCase;

public class ContextWindowTest extends TestCase {
    public void testZoneWithContextAbove() {
        assertEquals(new LineRange(14, 26), ContextWindow.of(new LineRange(20, 26), 100, 6));
    }

    public void testContextIsClampedAtTheStart() {
        assertEquals(new LineRange(0, 4), ContextWindow.of(new LineRange(2, 4), 100, 6));
    }

    public void testEmptyZoneStillShowsItsLine() {
        assertEquals(new LineRange(14, 21), ContextWindow.of(new LineRange(20, 20), 100, 6));
    }

    public void testZoneAtTheEndAndEmptyDocument() {
        assertEquals(new LineRange(93, 100), ContextWindow.of(new LineRange(99, 100), 100, 6));
        assertEquals(new LineRange(0, 1), ContextWindow.of(new LineRange(0, 0), 0, 6));
        assertEquals(new LineRange(93, 100), ContextWindow.of(new LineRange(100, 100), 100, 6));
    }

    public void testNegativeContextIsTreatedAsZero() {
        assertEquals(new LineRange(5, 8), ContextWindow.of(new LineRange(5, 8), 20, -3));
    }
}
