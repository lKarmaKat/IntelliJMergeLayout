package com.karmakat.mergelayout;

import com.intellij.diff.DiffManagerEx;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeRequest;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import com.karmakat.mergelayout.ui.MergeLayoutNotifier;
import com.karmakat.mergelayout.viewer.StackedMergeViewer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.TestOnly;

import java.util.function.Consumer;

/**
 * The plugin's merge tool, registered before the native text merge tool. It handles every text request: with the
 * layout setting "Stacked" it shows our viewer, with "Columns" the native viewer wrapped so that it carries our layout button. If creating our viewer fails, the next tool
 * able to show the request (the native one) is used, so a conflict can always be resolved (FR-12).
 */
public final class StackedMergeTool implements MergeTool {
    private static final Logger LOG = Logger.getInstance(StackedMergeTool.class);

    private static volatile @Nullable Consumer<String> failureInjectorForTests;

    @Override
    public @NotNull MergeViewer createComponent(@NotNull MergeContext context, @NotNull MergeRequest request) {
        try {
            Consumer<String> injector = failureInjectorForTests;
            if (injector != null) injector.accept("create");
            if (MergeLayoutSettings.getInstance().getLayout() == MergeLayoutSettings.Layout.COLUMNS) {
                // the native three-column viewer, with our layout button so that the way back is one click away
                return new NativeColumnsViewer(context, (TextMergeRequest) request, nextTool(context, request).createComponent(context, request));
            }
            return new StackedMergeViewer(context, (TextMergeRequest) request);
        }
        catch (ProcessCanceledException | VirtualMachineError e) {
            throw e;
        }
        catch (Throwable t) {
            LOG.warn("Could not create the stacked merge viewer; using the next merge tool", t);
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
            if (!(tool instanceof StackedMergeTool) && tool.canShow(context, request)) return tool;
        }
        throw new IllegalStateException("No other merge tool can show " + request);
    }

    @TestOnly
    public static void setFailureInjectorForTests(@Nullable Consumer<String> injector) {
        failureInjectorForTests = injector;
    }
}
