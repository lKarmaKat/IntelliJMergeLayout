package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.editor.FoldRegion;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.ex.FoldingModelEx;
import com.karmakat.mergelayout.model.ContextWindow;
import com.karmakat.mergelayout.model.LineRange;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Fold regions this class created, so that they can all be removed again: everything outside the context windows of
 * some zones is folded away (public folding API only; the regions never expand by themselves).
 */
final class FoldSet {
    private final List<FoldRegion> folds = new ArrayList<>();
    private final List<EditorEx> owners = new ArrayList<>();

    /** Folds every line of {@code editor} that is more than {@code context} lines away from all {@code zones}. */
    void foldOutside(@NotNull EditorEx editor, @NotNull List<LineRange> zones, int context) {
        var document = editor.getDocument();
        if (document.getTextLength() == 0) return;
        int total = Math.max(1, document.getLineCount());
        List<LineRange> windows = merge(zones, total, context);
        editor.getFoldingModel().runBatchFoldingOperation(() -> {
            int previousEnd = 0; // first line not yet accounted for
            for (LineRange w : windows) {
                if (w.start() > previousEnd) {
                    if (previousEnd == 0) add(editor, 0, document.getLineStartOffset(w.start()));
                    else add(editor, document.getLineEndOffset(previousEnd - 1), document.getLineEndOffset(w.start() - 1));
                }
                previousEnd = Math.max(previousEnd, w.end());
            }
            if (previousEnd < total) {
                add(editor, document.getLineEndOffset(previousEnd - 1), document.getTextLength());
            }
        });
    }

    /** Context windows of the zones, sorted, with overlapping or touching ones joined. */
    private static @NotNull List<LineRange> merge(@NotNull List<LineRange> zones, int total, int context) {
        List<LineRange> windows = new ArrayList<>();
        for (LineRange z : zones) windows.add(ContextWindow.of(z, total, context));
        windows.sort(Comparator.comparingInt(LineRange::start));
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

    private void add(@NotNull EditorEx editor, int start, int end) {
        if (end <= start) return;
        // "never expands": a caret move, Find or Ctrl+End must not reveal the rest of the file while folded
        FoldRegion region = ((FoldingModelEx) editor.getFoldingModel()).createFoldRegion(start, end, "", null, true);
        if (region == null) return;
        region.setExpanded(false);
        folds.add(region);
        owners.add(editor);
    }

    void clear() {
        for (int i = 0; i < folds.size(); i++) {
            EditorEx editor = owners.get(i);
            FoldRegion region = folds.get(i);
            if (!editor.isDisposed()) editor.getFoldingModel().runBatchFoldingOperation(() -> editor.getFoldingModel().removeFoldRegion(region));
        }
        folds.clear();
        owners.clear();
    }

    int size() {
        return folds.size();
    }
}
