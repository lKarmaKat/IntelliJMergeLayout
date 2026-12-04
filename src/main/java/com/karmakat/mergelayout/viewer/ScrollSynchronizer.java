package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.VisualPosition;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.event.VisibleAreaEvent;
import com.intellij.openapi.editor.event.VisibleAreaListener;
import com.intellij.openapi.util.Disposer;
import com.karmakat.mergelayout.model.LineMapper;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

/**
 * Keeps Left, Result and Right scrolled to facing lines, taking added/removed lines into account (FR-3): scrolling any of the
 * three moves the other two. The mappers are rebuilt when the model changes (resolving a conflict moves the Result's lines).
 */
final class ScrollSynchronizer {
    private static final int LEFT = 0;
    private static final int RESULT = 1;
    private static final int RIGHT = 2;

    private final MergeModel model;
    private final EditorEx[] editors;
    private LineMapper[][] mappers;
    private boolean syncing;
    private boolean active = true;
    private boolean userEnabled = true;

    /** The mode (targeted view) switches the synchronisation off while it scrolls the panes itself. */
    void setActive(boolean value) {
        active = value;
    }

    /** The user's "synchronise scrolling" choice (toolbar toggle). */
    void setUserEnabled(boolean value) {
        userEnabled = value;
    }

    ScrollSynchronizer(@NotNull MergeModel model, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right,
                       @NotNull Disposable parent) {
        this.model = model;
        this.editors = new EditorEx[]{left, result, right};
        for (int i = 0; i < editors.length; i++) {
            editors[i].getScrollingModel().addVisibleAreaListener(new Follow(i), parent);
        }
        Runnable removeListener = model.addChangeListener(() -> mappers = null);
        Disposer.register(parent, removeListener::run);
    }

    @SuppressWarnings("unchecked")
    private @NotNull LineMapper mapper(int from, int to) {
        if (mappers == null) {
            Function<MergeChange, LineRange>[] ranges = new Function[]{
                    (Function<MergeChange, LineRange>) MergeChange::left,
                    (Function<MergeChange, LineRange>) MergeChange::result,
                    (Function<MergeChange, LineRange>) MergeChange::right};
            mappers = new LineMapper[3][3];
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    if (i != j) mappers[i][j] = new LineMapper(model.changes(), ranges[i], ranges[j]);
                }
            }
        }
        return mappers[from][to];
    }

    private final class Follow implements VisibleAreaListener {
        private final int from;

        Follow(int from) {
            this.from = from;
        }

        @Override
        public void visibleAreaChanged(@NotNull VisibleAreaEvent e) {
            if (!active || !userEnabled || syncing || e.getOldRectangle() == null || e.getOldRectangle().y == e.getNewRectangle().y) return;
            syncing = true;
            try {
                EditorEx source = editors[from];
                // The line a third of the way down the pane is the one kept facing its counterpart (as in the native viewer)
                // and the position between two lines moves the other pane smoothly: no jump, no back-and-forth.
                int anchorY = e.getNewRectangle().y + e.getNewRectangle().height / 3;
                int visual = source.yToVisualLine(anchorY);
                int line = source.visualToLogicalPosition(new VisualPosition(visual, 0)).line;
                int nextLine = Math.max(line, source.visualToLogicalPosition(new VisualPosition(visual + 1, 0)).line);
                double fraction = Math.max(0, Math.min(1, (anchorY - source.visualLineToY(visual)) / (double) Math.max(1, source.getLineHeight())));
                for (int to = 0; to < editors.length; to++) {
                    if (to == from) continue;
                    EditorEx target = editors[to];
                    LineMapper mapper = mapper(from, to);
                    int y1 = lineY(target, mapper.map(line));
                    int y2 = lineY(target, mapper.map(nextLine));
                    int top = Math.max(0, y1 + (int) Math.round((y2 - y1) * fraction) - target.getScrollingModel().getVisibleArea().height / 3);
                    var scrolling = target.getScrollingModel();
                    if (top == scrolling.getVerticalScrollOffset()) continue;
                    scrolling.disableAnimation();
                    try {
                        scrolling.scrollVertically(top);
                    }
                    finally {
                        scrolling.enableAnimation();
                    }
                }
            }
            finally {
                syncing = false;
            }
        }

        private int lineY(@NotNull EditorEx editor, int line) {
            int lines = Math.max(1, editor.getDocument().getLineCount());
            return editor.logicalPositionToXY(new LogicalPosition(Math.min(line, lines - 1), 0)).y;
        }
    }
}
