package com.karmakat.mergelayout;

import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeRequest;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.karmakat.mergelayout.platform.MergeViewerAdapter;
import org.jetbrains.annotations.NotNull;

/**
 * Registered before the native text merge tool. It takes the same requests (text, three sides) and
 * returns the native viewer rearranged in a stacked layout, or the untouched native viewer on failure.
 * Only public API here; everything internal lives in {@link MergeViewerAdapter}.
 */
public final class StackedMergeTool implements MergeTool {
    @Override
    public @NotNull MergeViewer createComponent(@NotNull MergeContext context, @NotNull MergeRequest request) {
        return MergeViewerAdapter.create(context, (TextMergeRequest) request).getViewer();
    }

    @Override
    public boolean canShow(@NotNull MergeContext context, @NotNull MergeRequest request) {
        return request instanceof TextMergeRequest;
    }
}
