package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The Result text as the model edits it. Lines follow the platform convention: the text is split on
 * {@code '\n'} keeping a trailing empty line, so {@code "a\nb\n"} has three lines.
 */
public interface ResultText {
    /** Runs {@code operations} so that they undo as a single step, when the backing store supports it. */
    default void group(@NotNull Runnable operations) {
        operations.run();
    }

    /** Registers a step run after the document edits of the current command are undone (no-op without undo support). */
    default void onUndo(@NotNull Runnable restore) {
    }

    /** Registers a step run after the document edits of the current command are redone (no-op without undo support). */
    default void onRedo(@NotNull Runnable restore) {
    }

    /**
     * Replaces lines {@code [startLine, endLine)} by {@code lines} (which may be empty or longer), as if the
     * list of lines were edited: the text keeps exactly one newline between two consecutive lines.
     *
     * <p>Implementations backed by a document must therefore also add or remove the newline that separates
     * the replaced block from its neighbour when the block touches the end of the text (deleting the last
     * lines removes the newline before them; appending after the last line adds one). To be verified against
     * {@link InMemoryResultText} in the P2 tests.
     */
    void replaceLines(int startLine, int endLine, @NotNull List<String> lines);
}
