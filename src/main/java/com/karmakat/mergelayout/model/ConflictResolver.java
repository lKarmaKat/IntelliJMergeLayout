package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Merges the three versions of a conflicting zone when that is trivially possible (e.g. whitespace-only differences). */
@FunctionalInterface
public interface ConflictResolver {
    /** The merged lines, or null when the conflict cannot be resolved automatically. */
    @Nullable List<String> tryResolve(@NotNull List<String> left, @NotNull List<String> base, @NotNull List<String> right);
}
