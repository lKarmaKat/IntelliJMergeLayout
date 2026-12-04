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
    private final java.util.function.UnaryOperator<List<String>> sameness;
    private @Nullable ConflictResolver autoResolver;
    private int operationDepth;
    private final java.util.Map<MergeChange, List<String>> resolutions = new java.util.IdentityHashMap<>();

    public MergeModel(@NotNull List<String> leftLines, @NotNull List<String> baseLines, @NotNull List<String> rightLines,
                      @NotNull List<RawFragment> fragments, @NotNull ResultText resultText) {
        this(leftLines, baseLines, rightLines, fragments, resultText, lines -> lines);
    }

    /**
     * {@code sameness} maps the lines of a block to what counts as "the same" (the whitespace policy): blocks that are
     * the same once mapped are not a change.
     */
    public MergeModel(@NotNull List<String> leftLines, @NotNull List<String> baseLines, @NotNull List<String> rightLines,
                      @NotNull List<RawFragment> fragments, @NotNull ResultText resultText,
                      @NotNull java.util.function.UnaryOperator<List<String>> sameness) {
        this.sameness = sameness;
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
        List<String> left = sameness.apply(slice(leftLines, f.left()));
        List<String> base = sameness.apply(slice(baseLines, f.base()));
        List<String> right = sameness.apply(slice(rightLines, f.right()));
        boolean leftChanged = !left.equals(base);
        boolean rightChanged = !right.equals(base);
        if (leftChanged && rightChanged) {
            return left.equals(right) ? ChangeType.SAME_ON_BOTH : ChangeType.CONFLICT;
        }
        if (leftChanged) return ChangeType.LEFT_ONLY;
        if (rightChanged) return ChangeType.RIGHT_ONLY;
        return null;
    }

    private static @NotNull List<String> slice(@NotNull List<String> lines, @NotNull LineRange range) {
        return lines.subList(range.start(), range.end());
    }

    // ---- queries ------------------------------------------------------------------------------

    /** The lines of the Left version (never changes). */
    public @NotNull List<String> leftLines() {
        return leftLines;
    }

    /** The lines of the Base version (never changes). */
    public @NotNull List<String> baseLines() {
        return baseLines;
    }

    /** The lines of the Right version (never changes). */
    public @NotNull List<String> rightLines() {
        return rightLines;
    }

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
        if (operationDepth > 0) return; // a batch notifies once, at its end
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
        operate(() -> {
            List<String> source = side == Side.LEFT ? slice(leftLines, change.left()) : slice(rightLines, change.right());
            replaceResult(change, source);
            change.setState(side == Side.LEFT ? ChangeState.APPLIED_LEFT : ChangeState.APPLIED_RIGHT);
            change.setEdited(false);
        });
    }

    /** Keeps the base version in the Result and marks the change resolved (ignored). */
    public void ignore(@NotNull MergeChange change) {
        checkOwned(change);
        operate(() -> {
            replaceResult(change, slice(baseLines, change.base()));
            change.setState(ChangeState.IGNORED);
            change.setEdited(false);
        });
    }

    /** Restores the base version in the Result and re-opens the change. */
    public void reset(@NotNull MergeChange change) {
        checkOwned(change);
        operate(() -> {
            replaceResult(change, slice(baseLines, change.base()));
            change.setState(ChangeState.OPEN);
            change.setEdited(false);
        });
    }

    /**
     * "Apply non-conflicting changes": accepts every open change that does not conflict. {@code side} null means
     * both sides; changes made identically on both sides (see {@link ChangeType#SAME_ON_BOTH}) are taken whatever
     * the side. Undoes as a single step. Returns how many changes were applied.
     */
    public int applyNonConflicting(@Nullable Side side) {
        List<MergeChange> todo = nonConflicting(side);
        applyAll(todo);
        return todo.size();
    }

    /** Whether {@link #applyNonConflicting} would do something: drives the enabled state of the toolbar actions. */
    public boolean canApplyNonConflicting(@Nullable Side side) {
        return !nonConflicting(side).isEmpty();
    }

    private @NotNull List<MergeChange> nonConflicting(@Nullable Side side) {
        List<MergeChange> todo = new ArrayList<>();
        for (MergeChange c : changes) {
            if (c.isResolved() || c.isEdited()) continue; // never overwrite what the user typed
            switch (c.type()) {
                case SAME_ON_BOTH -> todo.add(c);
                case LEFT_ONLY -> { if (side != Side.RIGHT) todo.add(c); }
                case RIGHT_ONLY -> { if (side != Side.LEFT) todo.add(c); }
                case CONFLICT -> { }
            }
        }
        return todo;
    }

    /**
     * "Resolve automatically": the same change made on both sides, and, when a {@link ConflictResolver} is set,
     * the conflicts it can merge. Zones the user edited are skipped. Undoes as a single step; returns the count.
     */
    public int resolveAutomatically() {
        List<MergeChange> same = new ArrayList<>();
        List<MergeChange> merged = new ArrayList<>();
        collectAutomatic(same, merged);
        if (same.isEmpty() && merged.isEmpty()) return 0;
        operate(() -> {
            for (MergeChange c : same) accept(c, Side.LEFT);
            for (MergeChange c : merged) {
                replaceResult(c, autoResolution(c));
                c.setState(ChangeState.AUTO_RESOLVED);
            }
        });
        return same.size() + merged.size();
    }

    /** Whether {@link #resolveAutomatically} would do something: drives the enabled state of the wand. */
    public boolean canResolveAutomatically() {
        List<MergeChange> same = new ArrayList<>();
        List<MergeChange> merged = new ArrayList<>();
        collectAutomatic(same, merged);
        return !same.isEmpty() || !merged.isEmpty();
    }

    private void collectAutomatic(@NotNull List<MergeChange> same, @NotNull List<MergeChange> merged) {
        for (MergeChange c : changes) {
            if (c.isResolved() || c.isEdited()) continue;
            if (c.type() == ChangeType.SAME_ON_BOTH) same.add(c);
            else if (c.type() == ChangeType.CONFLICT && autoResolution(c) != null) merged.add(c);
        }
    }

    /** What the resolver makes of a conflict (null: cannot merge). The three versions never change, so it is computed once. */
    private @Nullable List<String> autoResolution(@NotNull MergeChange c) {
        if (autoResolver == null) return null;
        if (!resolutions.containsKey(c)) {
            resolutions.put(c, autoResolver.tryResolve(slice(leftLines, c.left()), slice(baseLines, c.base()), slice(rightLines, c.right())));
        }
        return resolutions.get(c);
    }

    public void setConflictResolver(@Nullable ConflictResolver resolver) {
        this.autoResolver = resolver;
        resolutions.clear();
    }

    private void applyAll(@NotNull List<MergeChange> todo) {
        if (todo.isEmpty()) return;
        operate(() -> {
            for (MergeChange c : todo) {
                Side from = c.type() == ChangeType.RIGHT_ONLY ? Side.RIGHT : Side.LEFT;
                accept(c, from);
            }
        });
    }

    /**
     * Runs a change of the Result as one undo step, and makes undo/redo restore the model (ranges, states) together
     * with the document: the snapshot before is restored once the document edits are undone, the one after once
     * they are redone. Nested operations join the outermost one.
     */
    private void operate(@NotNull Runnable operation) {
        if (operationDepth > 0) {
            operation.run();
            return;
        }
        operationDepth++;
        try {
            resultText.group(() -> {
                Snapshot before = snapshot();
                resultText.onUndo(() -> restore(before));
                operation.run();
                Snapshot after = snapshot();
                resultText.onRedo(() -> restore(after));
            });
        }
        finally {
            operationDepth--;
        }
        fireChanged(); // once per operation, after the states changed
    }

    private record Snapshot(LineRange[] results, ChangeState[] states, boolean[] edited) {
    }

    private @NotNull Snapshot snapshot() {
        LineRange[] results = new LineRange[changes.size()];
        ChangeState[] states = new ChangeState[changes.size()];
        boolean[] edited = new boolean[changes.size()];
        for (int i = 0; i < results.length; i++) {
            MergeChange c = changes.get(i);
            results[i] = c.result();
            states[i] = c.state();
            edited[i] = c.isEdited();
        }
        return new Snapshot(results, states, edited);
    }

    private void restore(@NotNull Snapshot s) {
        for (int i = 0; i < s.results().length; i++) {
            MergeChange c = changes.get(i);
            c.setResult(s.results()[i]);
            c.setState(s.states()[i]);
            c.setEdited(s.edited()[i]);
        }
        fireChanged();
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
            boolean touches = insertion ? (startLine > r.start() && startLine < r.end())
                                        : (startLine < r.end() && endLine > r.start()) || (r.isEmpty() && startLine <= r.start() && endLine > r.start());
            if (touches && !c.isResolved()) c.setEdited(true);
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
