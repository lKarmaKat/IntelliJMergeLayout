package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Maps a line of Left to the matching line of Right (and back) for synchronised scrolling. Outside the change zones
 * the two sides differ by a constant offset; inside a zone the position is interpolated between the zone's edges.
 * Built from the fixed Left/Right ranges of the changes, so it does not move when the Result is edited.
 */
public final class LineMapper {
    private final int[] fromStart;
    private final int[] fromEnd;
    private final int[] toStart;
    private final int[] toEnd;
    private final int count;

    public LineMapper(@NotNull List<MergeChange> changes, @NotNull Side from) {
        count = changes.size();
        fromStart = new int[count];
        fromEnd = new int[count];
        toStart = new int[count];
        toEnd = new int[count];
        for (int i = 0; i < count; i++) {
            MergeChange c = changes.get(i);
            LineRange f = from == Side.LEFT ? c.left() : c.right();
            LineRange t = from == Side.LEFT ? c.right() : c.left();
            fromStart[i] = f.start();
            fromEnd[i] = f.end();
            toStart[i] = t.start();
            toEnd[i] = t.end();
        }
    }

    /** The line of the other side that faces {@code line} (never negative). */
    public int map(int line) {
        int previousFromEnd = 0;
        int previousToEnd = 0;
        for (int i = 0; i < count; i++) {
            if (line < fromStart[i]) break;
            if (line < fromEnd[i]) {
                int fromLen = fromEnd[i] - fromStart[i];
                int toLen = toEnd[i] - toStart[i];
                return toStart[i] + (fromLen == 0 ? 0 : (int) ((long) (line - fromStart[i]) * toLen / fromLen));
            }
            previousFromEnd = fromEnd[i];
            previousToEnd = toEnd[i];
        }
        return Math.max(0, previousToEnd + (line - previousFromEnd));
    }
}
