package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.FoldRegion;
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
    private final List<FoldRegion> folds = new ArrayList<>();
    private final List<EditorEx> foldOwners = new ArrayList<>();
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
        synchronizer.setActive(!value);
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
        scrollTopToBottom(left, shown.left());
        scrollTopToBottom(right, shown.right());
        anchorResult(shown.result());
    }

    private void fold(@NotNull EditorEx editor, boolean rightSide) {
        var document = editor.getDocument();
        if (document.getTextLength() == 0 || shown == null) return;
        int total = Math.max(1, document.getLineCount());
        List<LineRange> zones = new ArrayList<>();
        if (showAll) {
            for (MergeChange c : allChanges.get()) zones.add(rightSide ? c.right() : c.left());
        }
        else {
            zones.add(rightSide ? shown.right() : shown.left());
        }
        List<LineRange> windows = merge(zones, total);
        editor.getFoldingModel().runBatchFoldingOperation(() -> {
            int previousEnd = 0; // first line not yet accounted for
            for (LineRange w : windows) {
                if (w.start() > previousEnd) {
                    if (previousEnd == 0) addFold(editor, 0, document.getLineStartOffset(w.start()));
                    else addFold(editor, document.getLineEndOffset(previousEnd - 1), document.getLineEndOffset(w.start() - 1));
                }
                previousEnd = Math.max(previousEnd, w.end());
            }
            if (previousEnd < total) {
                addFold(editor, document.getLineEndOffset(previousEnd - 1), document.getTextLength());
            }
        });
    }

    /** Context windows of the zones, sorted, with overlapping or touching ones joined. */
    private static @NotNull List<LineRange> merge(@NotNull List<LineRange> zones, int total) {
        List<LineRange> windows = new ArrayList<>();
        for (LineRange z : zones) windows.add(ContextWindow.of(z, total, ContextWindow.DEFAULT_CONTEXT));
        windows.sort(java.util.Comparator.comparingInt(LineRange::start));
        List<LineRange> merged = new ArrayList<>();
        for (LineRange w : windows) {
            if (!merged.isEmpty() && w.start() <= merged.get(merged.size() - 1).end()) {
                LineRange last = merged.remove(merged.size() - 1);
                merged.add(new LineRange(last.start(), Math.max(last.end(), w.end())));
            }
            else {
                merged.add(w);
            }
        }
        return merged;
    }

    private void addFold(@NotNull EditorEx editor, int start, int end) {
        if (end <= start) return;
        // "never expands": a caret move, Find or Ctrl+End must not reveal the rest of the file while the mode is on
        var model = (com.intellij.openapi.editor.ex.FoldingModelEx) editor.getFoldingModel();
        FoldRegion region = model.createFoldRegion(start, end, "", null, true);
        if (region == null) return;
        region.setExpanded(false);
        folds.add(region);
        foldOwners.add(editor);
    }

    private void clearFolds() {
        for (int i = 0; i < folds.size(); i++) {
            EditorEx editor = foldOwners.get(i);
            FoldRegion region = folds.get(i);
            if (!editor.isDisposed()) editor.getFoldingModel().runBatchFoldingOperation(() -> editor.getFoldingModel().removeFoldRegion(region));
        }
        folds.clear();
        foldOwners.clear();
    }

    private static void scrollTopToBottom(@NotNull EditorEx editor, @NotNull LineRange zone) {
        int lines = Math.max(1, editor.getDocument().getLineCount());
        editor.getCaretModel().moveToLogicalPosition(new LogicalPosition(Math.min(zone.start(), lines - 1), 0));
        scrollNoAnimation(editor, () -> editor.getScrollingModel().scrollVertically(Integer.MAX_VALUE / 4));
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
