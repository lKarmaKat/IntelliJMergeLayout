package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Picks the next / previous open change relative to a Result line. Pure logic. */
public final class ChangeNavigation {
    private ChangeNavigation() {
    }

    /** First open change starting after {@code line}, or null at the end. */
    public static @Nullable MergeChange next(@NotNull MergeModel model, int line, boolean conflictsOnly) {
        for (MergeChange c : candidates(model, conflictsOnly)) {
            if (c.result().start() > line) return c;
        }
        return null;
    }

    /** Last open change starting before {@code line}, or null at the start. */
    public static @Nullable MergeChange previous(@NotNull MergeModel model, int line, boolean conflictsOnly) {
        MergeChange found = null;
        for (MergeChange c : candidates(model, conflictsOnly)) {
            if (c.result().start() < line) found = c;
        }
        return found;
    }

    private static @NotNull List<MergeChange> candidates(@NotNull MergeModel model, boolean conflictsOnly) {
        return conflictsOnly ? model.openConflicts() : model.openChanges();
    }
}
