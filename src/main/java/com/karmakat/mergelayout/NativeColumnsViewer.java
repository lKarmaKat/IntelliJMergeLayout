package com.karmakat.mergelayout;

import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.openapi.actionSystem.AnAction;
import com.karmakat.mergelayout.ui.LayoutSwitch;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Action;
import javax.swing.JComponent;
import java.util.ArrayList;
import java.util.List;

/** The native three-column viewer with our layout button appended to its toolbar; everything else is the native viewer's. */
final class NativeColumnsViewer implements MergeTool.MergeViewer {
    private final MergeContext context;
    private final TextMergeRequest request;
    private final MergeTool.MergeViewer delegate;

    NativeColumnsViewer(@NotNull MergeContext context, @NotNull TextMergeRequest request, @NotNull MergeTool.MergeViewer delegate) {
        this.context = context;
        this.request = request;
        this.delegate = delegate;
    }

    @Override
    public @NotNull JComponent getComponent() {
        return delegate.getComponent();
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
        return delegate.getPreferredFocusedComponent();
    }

    @Override
    public @Nullable Action getResolveAction(@NotNull MergeResult result) {
        return delegate.getResolveAction(result);
    }

    @Override
    public MergeTool.@NotNull ToolbarComponents init() {
        MergeTool.ToolbarComponents components = delegate.init();
        List<AnAction> actions = new ArrayList<>(components.toolbarActions == null ? List.of() : components.toolbarActions);
        actions.add(new LayoutSwitch(context, request, delegate::getComponent));
        components.toolbarActions = actions;
        return components;
    }

    @Override
    public void dispose() {
        delegate.dispose();
    }
}
