package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

/** The lines shown in a top editor in "targeted conflict" mode: the zone plus some context above it. Pure logic. */
public final class ContextWindow {
    public static final int DEFAULT_CONTEXT = 6;

    private ContextWindow() {
    }

    /**
     * @param zone       the conflict's range on this side (may be empty)
     * @param totalLines number of lines of the document (at least 1)
     * @param context    lines of context above the zone
     * @return a non-empty range inside {@code [0, totalLines)}: it ends with the zone (or the line where an empty zone sits)
     */
    public static @NotNull LineRange of(@NotNull LineRange zone, int totalLines, int context) {
        int total = Math.max(1, totalLines);
        int start = Math.min(zone.start(), total - 1);
        int end = Math.min(total, Math.max(zone.end(), start + 1));
        return new LineRange(Math.max(0, start - Math.max(0, context)), end);
    }
}
