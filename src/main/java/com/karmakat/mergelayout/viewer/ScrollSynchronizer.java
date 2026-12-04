package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.event.VisibleAreaEvent;
import com.intellij.openapi.editor.event.VisibleAreaListener;
import com.intellij.openapi.util.Disposer;
import com.karmakat.mergelayout.model.LineMapper;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import org.jetbrains.annotations.NotNull;

import java.awt.Point;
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
                int y = e.getNewRectangle().y;
                int line = source.xyToLogicalPosition(new Point(0, y)).line;
                int lineY = source.logicalPositionToXY(new LogicalPosition(line, 0)).y;
                for (int to = 0; to < editors.length; to++) {
                    if (to == from) continue;
                    EditorEx target = editors[to];
                    int mapped = mapper(from, to).map(line);
                    int targetLines = Math.max(1, target.getDocument().getLineCount());
                    int targetY = target.logicalPositionToXY(new LogicalPosition(Math.min(mapped, targetLines - 1), 0)).y + (y - lineY);
                    target.getScrollingModel().disableAnimation();
                    try {
                        target.getScrollingModel().scrollVertically(Math.max(0, targetY));
                    }
                    finally {
                        target.getScrollingModel().enableAnimation();
                    }
                }
            }
            finally {
                syncing = false;
            }
        }
    }
}
