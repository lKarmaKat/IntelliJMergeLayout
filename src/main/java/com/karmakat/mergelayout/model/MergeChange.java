package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

/** One zone of the merge. Left, base and right ranges never change; the Result range and the state do. */
public final class MergeChange {
    private final int index;
    private final ChangeType type;
    private final LineRange left;
    private final LineRange base;
    private final LineRange right;
    private final int conflictNumber;
    private LineRange result;
    private ChangeState state = ChangeState.OPEN;

    MergeChange(int index, @NotNull ChangeType type, @NotNull LineRange left, @NotNull LineRange base,
                @NotNull LineRange right, int conflictNumber) {
        this.index = index;
        this.type = type;
        this.left = left;
        this.base = base;
        this.right = right;
        this.conflictNumber = conflictNumber;
        this.result = base;
    }

    /** Position among all changes, 0-based, fixed for the life of the model. */
    public int index() {
        return index;
    }

    public @NotNull ChangeType type() {
        return type;
    }

    public @NotNull LineRange left() {
        return left;
    }

    public @NotNull LineRange base() {
        return base;
    }

    public @NotNull LineRange right() {
        return right;
    }

    public @NotNull LineRange result() {
        return result;
    }

    public @NotNull ChangeState state() {
        return state;
    }

    public boolean isConflict() {
        return type == ChangeType.CONFLICT;
    }

    public boolean isResolved() {
        return state.isResolved();
    }

    /**
     * 1-based number of this conflict among all conflicts, fixed at construction, so it does not change when
     * another conflict is resolved (FR-5). 0 for a change that is not a conflict.
     */
    public int conflictNumber() {
        return conflictNumber;
    }

    /** The number to display: only open conflicts are numbered (FR-5, FR-13). 0 means "no badge". */
    public int displayedNumber() {
        return isConflict() && !isResolved() ? conflictNumber : 0;
    }

    void setResult(@NotNull LineRange result) {
        this.result = result;
    }

    void setState(@NotNull ChangeState state) {
        this.state = state;
    }
}
