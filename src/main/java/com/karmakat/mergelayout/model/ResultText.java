package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The Result text as the model edits it. Lines follow the platform convention: the text is split on
 * {@code '\n'} keeping a trailing empty line, so {@code "a\nb\n"} has three lines.
 */
public interface ResultText {
    /** Replaces lines {@code [startLine, endLine)} by {@code lines} (which may be empty or longer). */
    void replaceLines(int startLine, int endLine, @NotNull List<String> lines);
}
