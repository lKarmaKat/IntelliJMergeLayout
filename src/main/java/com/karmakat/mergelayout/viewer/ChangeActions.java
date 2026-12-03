package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.DumbAware;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Accept / ignore / reset a change, from the gutter icons and from the editors' context menu (FR-4). */
final class ChangeActions {
    private ChangeActions() {
    }

    /** Which editor an action works in, to find "the change under the caret". */
    enum Where { LEFT, RESULT, RIGHT }

    static @NotNull DefaultActionGroup contextMenu(@NotNull MergeModel model, @NotNull Editor editor, @NotNull Where where) {
        Function<Editor, MergeChange> find = e -> changeAtCaret(model, e, where);
        DefaultActionGroup group = new DefaultActionGroup();
        group.add(new Op(MergeLayoutBundle.message("action.accept.left"), find, editor, true, c -> model.accept(c, Side.LEFT)));
        group.add(new Op(MergeLayoutBundle.message("action.accept.right"), find, editor, true, c -> model.accept(c, Side.RIGHT)));
        group.add(new Op(MergeLayoutBundle.message("action.ignore"), find, editor, true, model::ignore));
        group.add(new Op(MergeLayoutBundle.message("action.reset"), find, editor, false, model::reset));
        return group;
    }

    static @Nullable MergeChange changeAtCaret(@NotNull MergeModel model, @NotNull Editor editor, @NotNull Where where) {
        int line = editor.getCaretModel().getLogicalPosition().line;
        return switch (where) {
            case LEFT -> model.changeAtLine(Side.LEFT, line);
            case RIGHT -> model.changeAtLine(Side.RIGHT, line);
            case RESULT -> model.changeAtResultLine(line);
        };
    }

    /** An action on the change under the caret, visible only when it applies (open changes, or resolved ones for reset). */
    static final class Op extends AnAction implements DumbAware {
        private final Function<Editor, MergeChange> find;
        private final Editor editor;
        private final boolean forOpen;
        private final java.util.function.Consumer<MergeChange> operation;

        Op(@NotNull String text, @NotNull Function<Editor, MergeChange> find, @NotNull Editor editor, boolean forOpen,
           @NotNull java.util.function.Consumer<MergeChange> operation) {
            super(text);
            this.find = find;
            this.editor = editor;
            this.forOpen = forOpen;
            this.operation = operation;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public void update(@NotNull AnActionEvent e) {
            MergeChange change = find.apply(editor);
            e.getPresentation().setEnabledAndVisible(change != null && change.isResolved() != forOpen);
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent e) {
            MergeChange change = find.apply(editor);
            if (change != null && change.isResolved() != forOpen) operation.accept(change);
        }
    }
}
