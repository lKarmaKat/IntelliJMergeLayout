package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** A {@link ResultText} backed by a list of lines. Used by tests and as the reference implementation. */
public final class InMemoryResultText implements ResultText {
    private final List<String> lines;

    public InMemoryResultText(@NotNull String text) {
        this.lines = Lines.split(text);
    }

    @Override
    public void replaceLines(int startLine, int endLine, @NotNull List<String> newLines) {
        List<String> window = lines.subList(startLine, endLine);
        window.clear();
        lines.addAll(startLine, new ArrayList<>(newLines));
        if (lines.isEmpty()) lines.add(""); // like a document: an empty text is one empty line
    }

    public @NotNull String text() {
        return Lines.join(lines);
    }

    public int lineCount() {
        return lines.size();
    }
}
