package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.diff.util.TextDiffType;
import com.intellij.util.ui.JBUI;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.ContextWindow;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * "Targeted conflict" mode (FR-7, FR-8): Left and Right show only the selected conflict with some context above it
 * (everything else is folded away), the Result scrolls so the conflict sits right under the link band, and the band
 * (conflict colour, greyed once resolved) joins the two. Uses public folding and scrolling API only.
 */
final class TargetedView implements Disposable {
    private final EditorEx left;
    private final EditorEx result;
    private final EditorEx right;
    private final ScrollSynchronizer synchronizer;
    private final Band band = new Band();
    private final FoldSet folds = new FoldSet();
    private boolean enabled;
    private boolean showAll;
    private java.util.function.Supplier<List<MergeChange>> allChanges = List::of;
    private @Nullable MergeChange shown;
    private String bandText = "";

    TargetedView(@NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right, @NotNull ScrollSynchronizer synchronizer) {
        this.left = left;
        this.result = result;
        this.right = right;
        this.synchronizer = synchronizer;
        band.setVisible(false);
    }

    @NotNull JPanel band() {
        return band;
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean value) {
        if (enabled == value) return;
        enabled = value;
        refresh();
    }

    /** Where to read every change from, for the "keep all changes visible" scope. */
    void setChangeSource(@NotNull java.util.function.Supplier<List<MergeChange>> source) {
        allChanges = source;
    }

    boolean isShowAll() {
        return showAll;
    }

    /** true: only the unchanged code between changes is folded, so every conflict keeps its number and arrows. */
    void setShowAll(boolean value) {
        if (showAll == value) return;
        showAll = value;
        refresh();
    }

    /** Shows {@code change} (and what to write on the band); remembered even when the mode is off. */
    void show(@Nullable MergeChange change, @NotNull String text) {
        shown = change;
        bandText = text;
        refresh();
    }

    /** The change shown resolved or moved: update the band colour and text. */
    void update(@NotNull String text) {
        bandText = text;
        band.resolved = shown != null && shown.isResolved();
        band.label.setText(text);
        band.repaint();
    }

    boolean isBandResolvedForTests() {
        return band.resolved;
    }

    @Nullable MergeChange shown() {
        return shown;
    }

    void refresh() {
        clearFolds();
        band.label.setText(bandText);
        band.resolved = shown != null && shown.isResolved();
        band.setVisible(enabled && shown != null); // never an empty band
        band.repaint();
        if (!enabled || shown == null) return;
        fold(left, false);
        fold(right, true);
        // each pane is placed by hand below: the scroll synchroniser must not move the others meanwhile (it works again afterwards)
        synchronizer.setActive(false);
        try {
            scrollTopToBottom(left, shown.left());
            scrollTopToBottom(right, shown.right());
            anchorResult(shown.result());
        }
        finally {
            synchronizer.setActive(true);
        }
    }

    private void fold(@NotNull EditorEx editor, boolean rightSide) {
        if (editor.getDocument().getTextLength() == 0 || shown == null) return;
        List<LineRange> zones = new ArrayList<>();
        if (showAll) {
            for (MergeChange c : allChanges.get()) zones.add(rightSide ? c.right() : c.left());
        }
        else {
            zones.add(rightSide ? shown.right() : shown.left());
        }
        folds.foldOutside(editor, zones, ContextWindow.DEFAULT_CONTEXT);
    }

    private void clearFolds() {
        folds.clear();
    }

    private static void scrollTopToBottom(@NotNull EditorEx editor, @NotNull LineRange zone) {
        int lines = Math.max(1, editor.getDocument().getLineCount());
        editor.getCaretModel().moveToLogicalPosition(new LogicalPosition(Math.min(zone.start(), lines - 1), 0));
        // the bottom of the conflict's context sits at the bottom of the pane (other conflicts may follow it when they all stay visible)
        int lastLine = Math.min(Math.max(zone.end(), zone.start() + 1) + ContextWindow.DEFAULT_CONTEXT, lines) - 1;
        int bottom = editor.logicalPositionToXY(new LogicalPosition(lastLine, 0)).y + editor.getLineHeight();
        int height = editor.getScrollingModel().getVisibleArea().height;
        scrollNoAnimation(editor, () -> editor.getScrollingModel().scrollVertically(Math.max(0, bottom - height)));
    }

    private void anchorResult(@NotNull LineRange zone) {
        int lines = Math.max(1, result.getDocument().getLineCount());
        int y = result.logicalPositionToXY(new LogicalPosition(Math.min(zone.start(), lines - 1), 0)).y;
        result.getCaretModel().moveToLogicalPosition(new LogicalPosition(Math.min(zone.start(), lines - 1), 0));
        scrollNoAnimation(result, () -> result.getScrollingModel().scrollVertically(Math.max(0, y)));
    }

    private static void scrollNoAnimation(@NotNull EditorEx editor, @NotNull Runnable scroll) {
        var model = editor.getScrollingModel();
        model.disableAnimation();
        try {
            scroll.run();
        }
        finally {
            model.enableAnimation();
        }
    }

    @Override
    public void dispose() {
        clearFolds();
    }

    /** The strip between the top editors and the Result: conflict colour, greyed when resolved. */
    private final class Band extends JPanel {
        final JLabel label = new JLabel();
        boolean resolved;

        Band() {
            super(new BorderLayout());
            label.setBorder(JBUI.Borders.empty(2, 8));
            add(label, BorderLayout.CENTER);
            label.getAccessibleContext().setAccessibleName(MergeLayoutBundle.message("band.accessible"));
        }

        @Override
        public Color getBackground() {
            if (result == null) return super.getBackground(); // during construction
            return resolved ? TextDiffType.CONFLICT.getIgnoredColor(result) : TextDiffType.CONFLICT.getColor(result);
        }
    }
}
