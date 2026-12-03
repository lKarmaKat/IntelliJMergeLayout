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

    public LineRange shift(int delta) {
        return new LineRange(start + delta, end + delta);
    }
}
