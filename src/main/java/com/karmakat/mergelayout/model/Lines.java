package com.karmakat.mergelayout.model;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Line splitting shared by the model and its tests (same convention as the platform documents). Texts must use
 * {@code '\n'} only, as {@code Document.getText()} does; test fixtures are checked out with LF (.gitattributes).
 */
public final class Lines {
    private Lines() {
    }

    public static @NotNull List<String> split(@NotNull String text) {
        return new ArrayList<>(Arrays.asList(text.split("\n", -1)));
    }

    public static @NotNull String join(@NotNull List<String> lines) {
        return String.join("\n", lines);
    }
}
