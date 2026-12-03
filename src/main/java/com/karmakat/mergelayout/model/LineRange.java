package com.karmakat.mergelayout.model;

/** Half-open range of 0-based lines {@code [start, end)}. */
public record LineRange(int start, int end) {
    public LineRange {
        if (start < 0 || end < start) throw new IllegalArgumentException("Invalid range [" + start + ", " + end + ")");
    }

    public int length() {
        return end - start;
    }

    public boolean isEmpty() {
        return start == end;
    }

    /** 1-based, inclusive text for display: "12–18", or "12" for one line or an insertion point. */
    public String displayLines() {
        int first = start + 1;
        int last = Math.max(first, end);
        return first == last ? Integer.toString(first) : first + "\u2013" + last;
    }

    public LineRange shift(int delta) {
        return new LineRange(start + delta, end + delta);
    }
}
