package com.karmakat.mergelayout.viewer;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.ToggleAction;
import com.intellij.openapi.project.DumbAware;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;
import java.util.function.Supplier;

/** The native ribbon's batch actions (FR-11) and the layout entry of the gear menu (FR-2). */
final class BatchActions {
    private BatchActions() {
    }

    /** "Apply non-conflicting changes": Left / All / Right. */
    static @NotNull AnAction applyNonConflicting(@NotNull Supplier<MergeModel> model) {
        DefaultActionGroup group = new DefaultActionGroup(MergeLayoutBundle.message("action.apply.nonconflicting"), true);
        group.getTemplatePresentation().setIcon(AllIcons.Diff.ApplyNotConflicts);
        group.add(new Apply("action.apply.left", AllIcons.Diff.ApplyNotConflictsLeft, Side.LEFT, model));
        group.add(new Apply("action.apply.all", AllIcons.Diff.ApplyNotConflicts, null, model));
        group.add(new Apply("action.apply.right", AllIcons.Diff.ApplyNotConflictsRight, Side.RIGHT, model));
        return group;
    }

    /** "Resolve automatically": the trivial cases only. */
    static @NotNull AnAction resolveAutomatically(@NotNull Supplier<MergeModel> model) {
        return new Op("action.resolve.auto", AllIcons.Diff.MagicResolve, model) {
            @Override
            void run(MergeModel m) {
                m.resolveAutomatically();
            }

            @Override
            boolean available(MergeModel m) {
                return m.canResolveAutomatically();
            }
        };
    }

    /** Gear menu: which layout the next merge uses (a merge already open keeps its layout). */
    static @NotNull AnAction layoutMenu() {
        DefaultActionGroup group = new DefaultActionGroup(MergeLayoutBundle.message("action.layout"), true);
        group.getTemplatePresentation().setIcon(AllIcons.General.GearPlain);
        group.add(new LayoutChoice("settings.layout.stacked", MergeLayoutSettings.Layout.STACKED));
        group.add(new LayoutChoice("settings.layout.columns", MergeLayoutSettings.Layout.COLUMNS));
        return group;
    }

    /** Menu: what the conflict pastilles show (name cut, whole name, number only); applies at once. */
    static @NotNull AnAction chipStyleMenu(@NotNull Runnable onChange) {
        DefaultActionGroup group = new DefaultActionGroup(MergeLayoutBundle.message("action.chipstyle"), true);
        group.getTemplatePresentation().setIcon(AllIcons.Actions.PreviewDetails);
        for (MergeLayoutSettings.ChipStyle style : MergeLayoutSettings.ChipStyle.values()) {
            group.add(new ChipStyleChoice(style, onChange));
        }
        return group;
    }

    private static final class ChipStyleChoice extends ToggleAction implements DumbAware {
        private final MergeLayoutSettings.ChipStyle style;
        private final Runnable onChange;

        ChipStyleChoice(@NotNull MergeLayoutSettings.ChipStyle style, @NotNull Runnable onChange) {
            super(MergeLayoutBundle.message("settings.chipstyle." + style.name().toLowerCase(java.util.Locale.ROOT)));
            this.style = style;
            this.onChange = onChange;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull AnActionEvent e) {
            return MergeLayoutSettings.getInstance().getChipStyle() == style;
        }

        @Override
        public void setSelected(@NotNull AnActionEvent e, boolean state) {
            if (!state) return;
            MergeLayoutSettings.getInstance().setChipStyle(style);
            onChange.run();
        }
    }

    private static final class LayoutChoice extends ToggleAction implements DumbAware {
        private final MergeLayoutSettings.Layout layout;

        LayoutChoice(@NotNull String key, @NotNull MergeLayoutSettings.Layout layout) {
            super(MergeLayoutBundle.message(key));
            this.layout = layout;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.BGT;
        }

        @Override
        public boolean isSelected(@NotNull AnActionEvent e) {
            return MergeLayoutSettings.getInstance().getLayout() == layout;
        }

        @Override
        public void setSelected(@NotNull AnActionEvent e, boolean state) {
            if (state) MergeLayoutSettings.getInstance().setLayout(layout);
        }
    }

    private static final class Apply extends Op {
        private final @Nullable Side side;

        Apply(@NotNull String key, @NotNull Icon icon, @Nullable Side side, @NotNull Supplier<MergeModel> model) {
            super(key, icon, model);
            this.side = side;
        }

        @Override
        void run(MergeModel m) {
            m.applyNonConflicting(side);
        }

        @Override
        boolean available(MergeModel m) {
            return m.canApplyNonConflicting(side);
        }
    }

    private abstract static class Op extends AnAction implements DumbAware {
        private final Supplier<MergeModel> model;

        Op(@NotNull String key, @NotNull Icon icon, @NotNull Supplier<MergeModel> model) {
            super(MergeLayoutBundle.message(key), null, icon);
            this.model = model;
        }

        abstract void run(MergeModel m);

        abstract boolean available(MergeModel m);

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public void update(@NotNull AnActionEvent e) {
            MergeModel m = model.get();
            e.getPresentation().setEnabled(m != null && available(m));
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent e) {
            MergeModel m = model.get();
            if (m != null && available(m)) run(m);
        }
    }
}
