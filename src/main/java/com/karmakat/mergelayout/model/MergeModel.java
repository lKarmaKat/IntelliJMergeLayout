package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure model of a three-way merge: zones, their state and the operations that resolve them by editing the
 * Result (no Swing, no editor). Not thread-safe: use it from the EDT.
 *
 * <p>The Result starts equal to the base. Left, base and right texts never change.
 */
public final class MergeModel {
    private final List<String> leftLines;
    private final List<String> baseLines;
    private final List<String> rightLines;
    private final ResultText resultText;
    private final List<MergeChange> changes;
    private final List<Runnable> listeners = new ArrayList<>();
    private boolean applyingOwnEdit;

    public MergeModel(@NotNull List<String> leftLines, @NotNull List<String> baseLines, @NotNull List<String> rightLines,
                      @NotNull List<RawFragment> fragments, @NotNull ResultText resultText) {
        this.leftLines = List.copyOf(leftLines);
        this.baseLines = List.copyOf(baseLines);
        this.rightLines = List.copyOf(rightLines);
        this.resultText = resultText;

        List<MergeChange> built = new ArrayList<>();
        int conflicts = 0;
        for (RawFragment f : fragments) {
            ChangeType type = classify(f);
            if (type == null) continue; // identical on the three sides: nothing to resolve
            int number = type == ChangeType.CONFLICT ? ++conflicts : 0;
            built.add(new MergeChange(built.size(), type, f.left(), f.base(), f.right(), number));
        }
        this.changes = Collections.unmodifiableList(built);
    }

    private @Nullable ChangeType classify(@NotNull RawFragment f) {
        boolean leftChanged = !slice(leftLines, f.left()).equals(slice(baseLines, f.base()));
        boolean rightChanged = !slice(rightLines, f.right()).equals(slice(baseLines, f.base()));
        if (leftChanged && rightChanged) {
            return slice(leftLines, f.left()).equals(slice(rightLines, f.right())) ? ChangeType.SAME_ON_BOTH : ChangeType.CONFLICT;
        }
        if (leftChanged) return ChangeType.LEFT_ONLY;
        if (rightChanged) return ChangeType.RIGHT_ONLY;
        return null;
    }

    private static @NotNull List<String> slice(@NotNull List<String> lines, @NotNull LineRange range) {
        return lines.subList(range.start(), range.end());
    }

    // ---- queries ------------------------------------------------------------------------------

    /** All changes in document order (resolved ones included). */
    public @NotNull List<MergeChange> changes() {
        return changes;
    }

    public @NotNull List<MergeChange> openChanges() {
        return changes.stream().filter(c -> !c.isResolved()).toList();
    }

    public @NotNull List<MergeChange> openConflicts() {
        return changes.stream().filter(c -> c.isConflict() && !c.isResolved()).toList();
    }

    public int openChangeCount() {
        return openChanges().size();
    }

    public int openConflictCount() {
        return openConflicts().size();
    }

    /** Called after every operation and every tracked edit of the Result, when ranges or states may have changed. */
    public @NotNull Runnable addChangeListener(@NotNull Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener); // call to unregister (NFR-3)
    }

    private void fireChanged() {
        for (Runnable l : List.copyOf(listeners)) l.run();
    }

    /** The change whose range on {@code side} contains {@code line}, or null. An empty range matches its own line. */
    public @Nullable MergeChange changeAtLine(@NotNull Side side, int line) {
        for (MergeChange c : changes) {
            LineRange r = side == Side.LEFT ? c.left() : c.right();
            if (line >= r.start() && (line < r.end() || (r.isEmpty() && line == r.start()))) return c;
        }
        return null;
    }

    /** The change whose Result range contains {@code line}, or null. An empty range matches its own line. */
    public @Nullable MergeChange changeAtResultLine(int line) {
        for (MergeChange c : changes) {
            LineRange r = c.result();
            if (line >= r.start() && (line < r.end() || (r.isEmpty() && line == r.start()))) return c;
        }
        return null;
    }

    // ---- operations ---------------------------------------------------------------------------

    /** Puts the {@code side} version of the zone in the Result and marks the change resolved. */
    public void accept(@NotNull MergeChange change, @NotNull Side side) {
        checkOwned(change);
        List<String> source = side == Side.LEFT ? slice(leftLines, change.left()) : slice(rightLines, change.right());
        replaceResult(change, source);
        change.setState(side == Side.LEFT ? ChangeState.APPLIED_LEFT : ChangeState.APPLIED_RIGHT);
        fireChanged();
    }

    /** Keeps the base version in the Result and marks the change resolved (ignored). */
    public void ignore(@NotNull MergeChange change) {
        checkOwned(change);
        replaceResult(change, slice(baseLines, change.base()));
        change.setState(ChangeState.IGNORED);
        fireChanged();
    }

    /** Restores the base version in the Result and re-opens the change. */
    public void reset(@NotNull MergeChange change) {
        checkOwned(change);
        replaceResult(change, slice(baseLines, change.base()));
        change.setState(ChangeState.OPEN);
        fireChanged();
    }

    /**
     * "Apply non-conflicting changes": accepts every open change that does not conflict. {@code side} null means
     * both sides; changes made identically on both sides (see {@link ChangeType#SAME_ON_BOTH}) are taken whatever
     * the side. Undoes as a single step. Returns how many changes were applied.
     */
    public int applyNonConflicting(@Nullable Side side) {
        List<MergeChange> todo = new ArrayList<>();
        for (MergeChange c : changes) {
            if (c.isResolved()) continue;
            switch (c.type()) {
                case SAME_ON_BOTH -> todo.add(c);
                case LEFT_ONLY -> { if (side != Side.RIGHT) todo.add(c); }
                case RIGHT_ONLY -> { if (side != Side.LEFT) todo.add(c); }
                case CONFLICT -> { }
            }
        }
        applyAll(todo);
        return todo.size();
    }

    /** "Resolve automatically": only the trivial cases, i.e. the same change made on both sides. Returns the count. */
    public int resolveAutomatically() {
        List<MergeChange> todo = new ArrayList<>();
        for (MergeChange c : changes) {
            if (!c.isResolved() && c.type() == ChangeType.SAME_ON_BOTH) todo.add(c);
        }
        applyAll(todo);
        return todo.size();
    }

    private void applyAll(@NotNull List<MergeChange> todo) {
        if (todo.isEmpty()) return;
        resultText.group(() -> {
            for (MergeChange c : todo) {
                Side from = c.type() == ChangeType.RIGHT_ONLY ? Side.RIGHT : Side.LEFT;
                accept(c, from);
            }
        });
    }

    private void checkOwned(@NotNull MergeChange change) {
        if (change.index() >= changes.size() || changes.get(change.index()) != change) {
            throw new IllegalArgumentException("Change does not belong to this model");
        }
    }

    private void replaceResult(@NotNull MergeChange change, @NotNull List<String> newLines) {
        LineRange old = change.result();
        applyingOwnEdit = true;
        try {
            resultText.replaceLines(old.start(), old.end(), List.copyOf(newLines));
        }
        finally {
            applyingOwnEdit = false;
        }
        int delta = newLines.size() - old.length();
        change.setResult(new LineRange(old.start(), old.start() + newLines.size()));
        if (delta != 0) {
            for (int i = change.index() + 1; i < changes.size(); i++) {
                MergeChange next = changes.get(i);
                next.setResult(next.result().shift(delta));
            }
        }
    }

    // ---- tracking edits of the Result made by the user ---------------------------------------------

    /**
     * To be called when the Result text was edited from outside the model: lines {@code [startLine, endLine)}
     * were replaced by {@code newLineCount} lines. Ranges follow the edit; an edit that touches a change does
     * not resolve it. Edits made by the model itself are ignored.
     */
    public void onResultLinesReplaced(int startLine, int endLine, int newLineCount) {
        if (applyingOwnEdit) return;
        int delta = newLineCount - (endLine - startLine);
        boolean insertion = startLine == endLine;
        int previousEnd = 0;
        for (MergeChange c : changes) {
            LineRange r = c.result();
            int start = mapBoundary(r.start(), startLine, endLine, newLineCount, delta, insertion, true, r.isEmpty());
            int end = mapBoundary(r.end(), startLine, endLine, newLineCount, delta, insertion, false, r.isEmpty());
            // An edit overlapping several changes can map their boundaries onto each other:
            // keep the ranges sorted and disjoint, which every later operation relies on.
            start = Math.max(start, previousEnd);
            end = Math.max(start, end);
            c.setResult(new LineRange(start, end));
            previousEnd = end;
        }
        fireChanged();
    }

    private static int mapBoundary(int pos, int es, int ee, int newCount, int delta, boolean insertion,
                                   boolean isStart, boolean rangeEmpty) {
        if (insertion) {
            // Inserted lines go before a change that starts exactly there, and after one that ends exactly there.
            if (pos > es || (pos == es && (isStart || rangeEmpty))) return pos + delta;
            return pos;
        }
        if (pos <= es) return pos;
        if (pos >= ee) return pos + delta;
        return isStart ? es : es + newCount; // boundary inside the replaced lines
    }
}
