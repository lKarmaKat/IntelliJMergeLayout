package com.karmakat.mergelayout.model;

import com.intellij.diff.comparison.ComparisonManager;
import com.intellij.diff.comparison.ComparisonPolicy;
import com.intellij.diff.fragments.MergeLineFragment;
import com.intellij.diff.util.ThreeSide;
import com.intellij.openapi.progress.ProgressIndicator;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** Feeds the model with the platform's public three-way line comparison (spike P0). */
public final class ThreeWayDiffer {
    private ThreeWayDiffer() {
    }

    /** The platform's public automatic conflict resolver ({@code MergeResolveUtil}), as used by the native "Resolve automatically". */
    public static @NotNull ConflictResolver platformResolver() {
        return (left, base, right) -> {
            String nl = Character.toString((char) 10);
            CharSequence merged = com.intellij.diff.comparison.MergeResolveUtil.tryResolve(
                    String.join(nl, left), String.join(nl, base), String.join(nl, right));
            return merged == null ? null : Lines.split(merged.toString());
        };
    }

    /** What "the same" means for a whitespace policy: lines are trimmed / stripped of whitespace before they are compared. */
    public static @NotNull java.util.function.UnaryOperator<List<String>> sameness(@NotNull ComparisonPolicy policy) {
        return switch (policy) {
            case TRIM_WHITESPACES -> lines -> lines.stream().map(String::strip).toList();
            case IGNORE_WHITESPACES -> lines -> lines.stream().map(l -> l.replaceAll("\\s+", "")).filter(l -> !l.isEmpty()).toList();
            default -> lines -> lines;
        };
    }

    public static @NotNull List<RawFragment> compute(@NotNull String left, @NotNull String base, @NotNull String right,
                                                     @NotNull ProgressIndicator indicator) {
        return compute(left, base, right, ComparisonPolicy.DEFAULT, indicator);
    }

    public static @NotNull List<RawFragment> compute(@NotNull String left, @NotNull String base, @NotNull String right,
                                                     @NotNull ComparisonPolicy policy, @NotNull ProgressIndicator indicator) {
        List<MergeLineFragment> fragments = ComparisonManager.getInstance()
                .mergeLines(left, base, right, policy, indicator);
        List<RawFragment> result = new ArrayList<>(fragments.size());
        for (MergeLineFragment f : fragments) {
            result.add(new RawFragment(
                    new LineRange(f.getStartLine(ThreeSide.LEFT), f.getEndLine(ThreeSide.LEFT)),
                    new LineRange(f.getStartLine(ThreeSide.BASE), f.getEndLine(ThreeSide.BASE)),
                    new LineRange(f.getStartLine(ThreeSide.RIGHT), f.getEndLine(ThreeSide.RIGHT))));
        }
        return result;
    }
}
