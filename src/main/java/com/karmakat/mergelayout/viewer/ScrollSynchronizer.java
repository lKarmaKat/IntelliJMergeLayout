package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.event.VisibleAreaEvent;
import com.intellij.openapi.editor.event.VisibleAreaListener;
import com.karmakat.mergelayout.model.LineMapper;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import org.jetbrains.annotations.NotNull;

import java.awt.Point;

/** Keeps Left and Right scrolled to facing lines, taking added/removed lines into account (FR-3). The Result scrolls on its own. */
final class ScrollSynchronizer {
    private final EditorEx left;
    private final EditorEx right;
    private final LineMapper leftToRight;
    private final LineMapper rightToLeft;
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

    ScrollSynchronizer(@NotNull MergeModel model, @NotNull EditorEx left, @NotNull EditorEx right, @NotNull Disposable parent) {
        this.left = left;
        this.right = right;
        leftToRight = new LineMapper(model.changes(), Side.LEFT);
        rightToLeft = new LineMapper(model.changes(), Side.RIGHT);
        left.getScrollingModel().addVisibleAreaListener(new Follow(left, right, leftToRight), parent);
        right.getScrollingModel().addVisibleAreaListener(new Follow(right, left, rightToLeft), parent);
    }

    private final class Follow implements VisibleAreaListener {
        private final EditorEx source;
        private final EditorEx target;
        private final LineMapper mapper;

        Follow(EditorEx source, EditorEx target, LineMapper mapper) {
            this.source = source;
            this.target = target;
            this.mapper = mapper;
        }

        @Override
        public void visibleAreaChanged(@NotNull VisibleAreaEvent e) {
            if (!active || !userEnabled || syncing || e.getOldRectangle() == null || e.getOldRectangle().y == e.getNewRectangle().y) return;
            syncing = true;
            try {
                int y = e.getNewRectangle().y;
                int line = source.xyToLogicalPosition(new Point(0, y)).line;
                int lineY = source.logicalPositionToXY(new LogicalPosition(line, 0)).y;
                int mapped = mapper.map(line);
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
            finally {
                syncing = false;
            }
        }
    }
}
