package com.karmakat.mergelayout;

import com.intellij.diff.DiffManagerEx;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeRequest;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.karmakat.mergelayout.platform.MergeViewerAdapter;
import com.karmakat.mergelayout.ui.MergeLayoutNotifier;
import org.jetbrains.annotations.NotNull;

/**
 * Registered before the native text merge tool. It takes the same requests (text, three sides) and
 * returns the native viewer rearranged in a stacked layout. If anything fails, the next tool able to
 * show the request (the native one) is used, so a conflict can always be resolved (FR-12).
 * Only public API here; everything internal lives in {@link MergeViewerAdapter}.
 */
public final class StackedMergeTool implements MergeTool {
    private static final Logger LOG = Logger.getInstance(StackedMergeTool.class);

    @Override
    public @NotNull MergeViewer createComponent(@NotNull MergeContext context, @NotNull MergeRequest request) {
        try {
            MergeViewerAdapter adapter = MergeViewerAdapter.create(
                    context, (TextMergeRequest) request,
                    (project, cause) -> MergeLayoutNotifier.notifyFallback(project));
            context.putUserData(MergeViewerAdapter.KEY, adapter);
            return adapter.getViewer();
        }
        catch (ProcessCanceledException | VirtualMachineError e) {
            throw e;
        }
        catch (Throwable t) {
            LOG.warn("Could not create the stacked merge viewer; using the next merge tool", t);
            context.putUserData(MergeViewerAdapter.KEY, null);
            MergeLayoutNotifier.notifyFallback(context.getProject());
            return nextTool(context, request).createComponent(context, request);
        }
    }

    @Override
    public boolean canShow(@NotNull MergeContext context, @NotNull MergeRequest request) {
        return request instanceof TextMergeRequest;
    }

    private @NotNull MergeTool nextTool(@NotNull MergeContext context, @NotNull MergeRequest request) {
        // The native TextMergeTool is not an extension: getMergeTools() appends it after the extensions.
        for (MergeTool tool : DiffManagerEx.getInstance().getMergeTools()) {
            if (tool != this && !(tool instanceof StackedMergeTool) && tool.canShow(context, request)) return tool;
        }
        throw new IllegalStateException("No other merge tool can show " + request);
    }
}
