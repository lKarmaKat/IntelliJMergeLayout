package com.karmakat.mergelayout.model;

/** Where a change stands. Everything but {@link #OPEN} counts as resolved (FR-13). */
public enum ChangeState {
    OPEN, APPLIED_LEFT, APPLIED_RIGHT, IGNORED,
    /** Merged by the automatic resolver (both sides combined): resolved, with no single side of origin. */
    AUTO_RESOLVED;

    public boolean isResolved() {
        return this != OPEN;
    }
}
