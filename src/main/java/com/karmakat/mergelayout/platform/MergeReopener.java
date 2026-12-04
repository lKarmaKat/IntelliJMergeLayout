package com.karmakat.mergelayout.platform;

import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeContextEx;
import com.intellij.diff.merge.MergeTool;
import org.jetbrains.annotations.NotNull;

/**
 * The only place that uses the platform's internal {@code MergeContextEx} (NFR-6; decision in docs/QUESTIONS.md): the merge
 * window reopens the current request in another merge tool, in place, without closing the window. Without it (an unknown
 * host) the layout choice simply applies to the next merge.
 */
public final class MergeReopener {
    private MergeReopener() {
    }

    public static boolean canReopen(@NotNull MergeContext context) {
        return context instanceof MergeContextEx;
    }

    public static void reopen(@NotNull MergeContext context, @NotNull MergeTool tool) {
        ((MergeContextEx) context).reopenWithTool(tool);
    }
}
