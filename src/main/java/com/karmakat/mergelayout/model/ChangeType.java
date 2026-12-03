package com.karmakat.mergelayout.model;

/** What the two sides did to the base text in a zone. */
public enum ChangeType {
    /** Both sides changed the zone, differently. */
    CONFLICT,
    /** Only the left side changed the zone. */
    LEFT_ONLY,
    /** Only the right side changed the zone. */
    RIGHT_ONLY,
    /** Both sides made the same change. */
    SAME_ON_BOTH
}
