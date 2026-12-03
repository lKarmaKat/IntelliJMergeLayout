package com.karmakat.mergelayout.model;

/** A zone where the three texts are not all equal, as computed by the three-way diff. */
public record RawFragment(LineRange left, LineRange base, LineRange right) {
}
