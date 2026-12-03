package com.karmakat.mergelayout.viewer;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.ScrollType;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.DumbAware;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.ChangeNavigation;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Supplier;

/** Previous / next change in the toolbar (FR-3): selects the change in the three editors and centres it. */
final class NavigationActions {
    private NavigationActions() {
    }

    static @NotNull List<AnAction> create(@NotNull Supplier<MergeModel> model, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right,
                                          @NotNull java.util.function.Consumer<MergeChange> onShown) {
        return List.of(new Step(false, model, left, result, right, onShown), new Step(true, model, left, result, right, onShown));
    }

    /** Moves to {@code change} in the three editors. */
    static void show(@NotNull MergeChange change, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right) {
        center(result, change.result());
        if (change.affects(com.karmakat.mergelayout.model.Side.LEFT)) center(left, change.left());
        if (change.affects(com.karmakat.mergelayout.model.Side.RIGHT)) center(right, change.right());
    }

    private static void center(@NotNull EditorEx editor, @NotNull LineRange range) {
        int lines = Math.max(1, editor.getDocument().getLineCount());
        editor.getCaretModel().moveToLogicalPosition(new LogicalPosition(Math.min(range.start(), lines - 1), 0));
        var scrolling = editor.getScrollingModel();
        scrolling.disableAnimation(); // an animated jump would fight the Left/Right scroll synchroniser
        try {
            scrolling.scrollToCaret(ScrollType.CENTER);
        }
        finally {
            scrolling.enableAnimation();
        }
    }

    private static final class Step extends AnAction implements DumbAware {
        private final boolean forward;
        private final Supplier<MergeModel> model;
        private final EditorEx left;
        private final EditorEx result;
        private final EditorEx right;
        private final java.util.function.Consumer<MergeChange> onShown;

        Step(boolean forward, Supplier<MergeModel> model, EditorEx left, EditorEx result, EditorEx right,
             java.util.function.Consumer<MergeChange> onShown) {
            super(MergeLayoutBundle.message(forward ? "action.next.change" : "action.previous.change"), null,
                  forward ? AllIcons.Actions.NextOccurence : AllIcons.Actions.PreviousOccurence);
            this.onShown = onShown;
            this.forward = forward;
            this.model = model;
            this.left = left;
            this.result = result;
            this.right = right;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        private MergeChange target() {
            MergeModel m = model.get();
            if (m == null) return null;
            int line = result.getCaretModel().getLogicalPosition().line;
            return forward ? ChangeNavigation.next(m, line, false) : ChangeNavigation.previous(m, line, false);
        }

        @Override
        public void update(@NotNull AnActionEvent e) {
            e.getPresentation().setEnabled(target() != null);
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent e) {
            MergeChange c = target();
            if (c != null) {
                show(c, left, result, right);
                onShown.accept(c);
            }
        }
    }
}
