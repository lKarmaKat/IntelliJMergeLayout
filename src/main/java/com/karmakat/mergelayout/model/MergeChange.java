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
    private boolean edited;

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

    /** The side the resolved text came from (FR-9), or null if open or ignored (the base text is kept). */
    public @org.jetbrains.annotations.Nullable Side provenance() {
        return switch (state) {
            case APPLIED_LEFT -> Side.LEFT;
            case APPLIED_RIGHT -> Side.RIGHT;
            case OPEN, IGNORED, AUTO_RESOLVED -> null;
        };
    }

    /** Whether the zone is drawn in the editor of {@code side}: only where that side (or both) changed it. */
    public boolean affects(@NotNull Side side) {
        return switch (type) {
            case CONFLICT, SAME_ON_BOTH -> true;
            case LEFT_ONLY -> side == Side.LEFT;
            case RIGHT_ONLY -> side == Side.RIGHT;
        };
    }

    /** The kind to draw in the editor of {@code side} (see {@link #affects}). */
    public @NotNull ChangeKind kindOn(@NotNull Side side) {
        if (type == ChangeType.CONFLICT) return ChangeKind.CONFLICT;
        LineRange sideRange = side == Side.LEFT ? left : right;
        if (base.isEmpty() && !sideRange.isEmpty()) return ChangeKind.INSERTED;
        if (sideRange.isEmpty() && !base.isEmpty()) return ChangeKind.DELETED;
        return ChangeKind.MODIFIED;
    }

    /** The kind to draw in the Result: the side that changed it, or conflict. */
    public @NotNull ChangeKind resultKind() {
        return type == ChangeType.RIGHT_ONLY ? kindOn(Side.RIGHT) : kindOn(Side.LEFT);
    }

    void setResult(@NotNull LineRange result) {
        this.result = result;
    }

    /** The user typed in this zone while it was open: batch actions leave it alone, like the native ones. */
    public boolean isEdited() {
        return edited;
    }

    void setEdited(boolean edited) {
        this.edited = edited;
    }

    void setState(@NotNull ChangeState state) {
        this.state = state;
    }
}
