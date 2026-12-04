package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Maps a line of Left to the matching line of Right (and back) for synchronised scrolling. Outside the change zones
 * the two sides differ by a constant offset; inside a zone the position is interpolated between the zone's edges.
 * Built from the ranges of the changes at that moment: a mapper that involves the Result must be rebuilt after the Result changed.
 */
public final class LineMapper {
    private final int[] fromStart;
    private final int[] fromEnd;
    private final int[] toStart;
    private final int[] toEnd;
    private final int count;

    public LineMapper(@NotNull List<MergeChange> changes, @NotNull Side from) {
        this(changes, from == Side.LEFT ? MergeChange::left : MergeChange::right, from == Side.LEFT ? MergeChange::right : MergeChange::left);
    }

    /** Maps the lines selected by {@code from} (for instance the Result's) to the matching ones selected by {@code to}. */
    public LineMapper(@NotNull List<MergeChange> changes, @NotNull java.util.function.Function<MergeChange, LineRange> from,
                      @NotNull java.util.function.Function<MergeChange, LineRange> to) {
        count = changes.size();
        fromStart = new int[count];
        fromEnd = new int[count];
        toStart = new int[count];
        toEnd = new int[count];
        for (int i = 0; i < count; i++) {
            MergeChange c = changes.get(i);
            LineRange f = from.apply(c);
            LineRange t = to.apply(c);
            fromStart[i] = f.start();
            fromEnd[i] = f.end();
            toStart[i] = t.start();
            toEnd[i] = t.end();
        }
    }

    /**
     * The line of the other side that faces {@code line} (never negative), as the native viewer does: inside a change the
     * other side follows line by line from the start of its own block and then stays on its last line (so the shorter
     * block stands still while the longer one scrolls by); past the change the constant offset applies again. The result
     * never goes down when {@code line} goes up.
     */
    public int map(int line) {
        int previousFromEnd = 0;
        int previousToEnd = 0;
        for (int i = 0; i < count; i++) {
            if (line < fromStart[i]) break;
            if (fromStart[i] == fromEnd[i]) { // nothing on this side: the line after the gap faces the end of the other block
                if (line == fromStart[i]) return toEnd[i];
            }
            else if (line < fromEnd[i]) {
                return Math.min(toStart[i] + (line - fromStart[i]), toEnd[i]);
            }
            previousFromEnd = fromEnd[i];
            previousToEnd = toEnd[i];
        }
        return Math.max(0, previousToEnd + (line - previousFromEnd));
    }
}
