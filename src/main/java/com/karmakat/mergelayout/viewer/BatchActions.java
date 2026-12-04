package com.karmakat.mergelayout.viewer;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.Separator;
import com.intellij.openapi.actionSystem.ToggleAction;
import com.intellij.openapi.project.DumbAware;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;
import java.util.List;
import java.util.function.Supplier;

/** The native ribbon's batch actions (FR-11) and the layout entry of the gear menu (FR-2). */
final class BatchActions {
    private BatchActions() {
    }

    /** "Apply non-conflicting changes:" label then Left / All / Right as flat buttons, like the native toolbar. */
    static @NotNull List<AnAction> applyNonConflicting(@NotNull Supplier<MergeModel> model) {
        return List.of(
                new Separator(MergeLayoutBundle.message("toolbar.apply.label")),
                new Apply("action.apply.left", AllIcons.Diff.ApplyNotConflictsLeft, Side.LEFT, model),
                new Apply("action.apply.all", AllIcons.Diff.ApplyNotConflicts, null, model),
                new Apply("action.apply.right", AllIcons.Diff.ApplyNotConflictsRight, Side.RIGHT, model));
    }

    /** "Resolve automatically": the trivial cases only. */
    static @NotNull AnAction resolveAutomatically(@NotNull Supplier<MergeModel> model) {
        return new Op("action.resolve.auto", AllIcons.Diff.MagicResolveToolbar, model) {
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

    /**
     * The "Merge Layout" drop-down: everything that belongs to this plugin and not to the native toolbar (layout of the
     * next merge, display mode, conflict pastille style). {@code targeted} and {@code showAll} are the viewer's own toggles.
     */
    static @NotNull AnAction mergeLayoutMenu(@NotNull AnAction targeted, @NotNull AnAction showAll, @NotNull Runnable onChipChange) {
        return new MenuButton("action.mergelayout", "action.mergelayout.description") {
            @Override
            DefaultActionGroup content() {
                DefaultActionGroup group = new DefaultActionGroup();
                group.add(new Separator(MergeLayoutBundle.message("menu.section.layout")));
                group.add(new LayoutChoice("settings.layout.stacked", MergeLayoutSettings.Layout.STACKED));
                group.add(new LayoutChoice("settings.layout.columns", MergeLayoutSettings.Layout.COLUMNS));
                group.add(new Separator(MergeLayoutBundle.message("menu.section.view")));
                group.add(targeted);
                group.add(showAll);
                group.add(new Separator(MergeLayoutBundle.message("menu.section.pastille")));
                for (MergeLayoutSettings.ChipStyle style : MergeLayoutSettings.ChipStyle.values()) {
                    group.add(new ChipStyleChoice(style, onChipChange));
                }
                return group;
            }
        };
    }

    /** A toolbar drop-down (label and chevron, like the native "Highlight words") whose popup is {@link #content()}. */
    abstract static class MenuButton extends com.intellij.openapi.actionSystem.ex.ComboBoxAction implements DumbAware {
        private final String textKey;

        MenuButton(@NotNull String textKey, @Nullable String descriptionKey) {
            this.textKey = textKey;
            getTemplatePresentation().setDescription(descriptionKey == null ? null : MergeLayoutBundle.message(descriptionKey));
        }

        abstract @NotNull DefaultActionGroup content();

        @NotNull String text() {
            return MergeLayoutBundle.message(textKey);
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public void update(@NotNull AnActionEvent e) {
            e.getPresentation().setText(text(), false);
        }

        @Override
        protected @NotNull DefaultActionGroup createPopupActionGroup(@NotNull javax.swing.JComponent button,
                                                                     @NotNull com.intellij.openapi.actionSystem.DataContext context) {
            return content();
        }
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
