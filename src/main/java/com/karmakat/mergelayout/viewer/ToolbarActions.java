package com.karmakat.mergelayout.viewer;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.ToggleAction;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.DumbAware;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The toolbar items that mirror the native merge toolbar (compare menu, whitespace and highlight menus, scroll
 * synchronisation, editor settings). Every choice is stored in {@link MergeLayoutSettings}, not in the IDE's diff settings.
 */
final class ToolbarActions {
    private ToolbarActions() {
    }

    /** The three versions and the Result, as the "compare contents" menu names them. */
    enum Pane {
        LEFT("title.left"), RESULT("title.result"), RIGHT("title.right"), BASE("pane.base");

        private final String key;

        Pane(String key) {
            this.key = key;
        }

        @NotNull String label() {
            return MergeLayoutBundle.message(key);
        }
    }

    /** Menu "compare contents": opens the platform's diff window on two of the four texts. */
    static @NotNull AnAction compareMenu(@NotNull BiConsumer<Pane, Pane> show) {
        DefaultActionGroup group = new DefaultActionGroup(MergeLayoutBundle.message("action.compare"), true);
        group.getTemplatePresentation().setIcon(AllIcons.Actions.Diff);
        group.add(new Compare(Pane.LEFT, Pane.RESULT, AllIcons.Diff.Compare4LeftMiddle, show));
        group.add(new Compare(Pane.RESULT, Pane.RIGHT, AllIcons.Diff.Compare4MiddleRight, show));
        group.add(new Compare(Pane.LEFT, Pane.RIGHT, AllIcons.Diff.Compare4LeftRight, show));
        group.add(new Compare(Pane.LEFT, Pane.BASE, AllIcons.Diff.Compare4LeftBottom, show));
        group.add(new Compare(Pane.RESULT, Pane.BASE, AllIcons.Diff.Compare4MiddleBottom, show));
        group.add(new Compare(Pane.RIGHT, Pane.BASE, AllIcons.Diff.Compare4RightBottom, show));
        return group;
    }

    private static final class Compare extends AnAction implements DumbAware {
        private final Pane first;
        private final Pane second;
        private final BiConsumer<Pane, Pane> show;

        Compare(Pane first, Pane second, Icon icon, BiConsumer<Pane, Pane> show) {
            super(MergeLayoutBundle.message("compare.pair", first.label(), second.label()), null, icon);
            this.first = first;
            this.second = second;
            this.show = show;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.BGT;
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent e) {
            show.accept(first, second);
        }
    }

    /** A drop-down listing {@code values}; the current one is the button's label. */
    static <T> @NotNull AnAction choiceMenu(@NotNull String descriptionKey, @NotNull List<T> values, @NotNull Supplier<T> current,
                                            @NotNull Consumer<T> choose, @NotNull Function<T, String> label) {
        return new BatchActions.MenuButton("action.ignore.default", descriptionKey) {
            @Override
            @NotNull String text() {
                return label.apply(current.get());
            }

            @Override
            @NotNull DefaultActionGroup content() {
                DefaultActionGroup group = new DefaultActionGroup();
                for (T value : values) group.add(new Choice<>(value, label.apply(value), current, choose));
                return group;
            }
        };
    }

    private static final class Choice<T> extends ToggleAction implements DumbAware {
        private final T value;
        private final Supplier<T> current;
        private final Consumer<T> choose;

        Choice(T value, String text, Supplier<T> current, Consumer<T> choose) {
            super(text);
            this.value = value;
            this.current = current;
            this.choose = choose;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull AnActionEvent e) {
            return current.get() == value;
        }

        @Override
        public void setSelected(@NotNull AnActionEvent e, boolean state) {
            if (state) choose.accept(value);
        }
    }

    static @NotNull String ignoreLabel(@NotNull MergeLayoutSettings.IgnorePolicy policy) {
        return MergeLayoutBundle.message(switch (policy) {
            case DEFAULT -> "action.ignore.default";
            case TRIM_WHITESPACES -> "action.ignore.trim";
            case IGNORE_WHITESPACES -> "action.ignore.all";
        });
    }

    static @NotNull String highlightLabel(@NotNull MergeLayoutSettings.HighlightMode mode) {
        return MergeLayoutBundle.message(mode == MergeLayoutSettings.HighlightMode.BY_WORD ? "action.highlight.word" : "action.highlight.line");
    }

    /** Toggle "synchronize scrolling" (Left and Right follow each other). */
    static @NotNull AnAction syncScrollToggle(@NotNull Consumer<Boolean> onChange) {
        return new ToggleAction(MergeLayoutBundle.message("action.syncscroll"), null, AllIcons.Actions.SynchronizeScrolling) {
            @Override
            public @NotNull ActionUpdateThread getActionUpdateThread() {
                return ActionUpdateThread.EDT;
            }

            @Override
            public boolean isSelected(@NotNull AnActionEvent e) {
                return MergeLayoutSettings.getInstance().isSyncScroll();
            }

            @Override
            public void setSelected(@NotNull AnActionEvent e, boolean state) {
                MergeLayoutSettings.getInstance().setSyncScroll(state);
                onChange.accept(state);
            }
        };
    }

    /** Gear menu: whitespace, line numbers, indent guides and soft wraps of the three editors. */
    static @NotNull AnAction editorSettingsMenu(@NotNull Supplier<List<EditorEx>> editors) {
        DefaultActionGroup group = new DefaultActionGroup(MergeLayoutBundle.message("action.editorsettings"), true);
        group.getTemplatePresentation().setIcon(AllIcons.General.GearPlain);
        MergeLayoutSettings s = MergeLayoutSettings.getInstance();
        group.add(new EditorFlag("action.editor.whitespaces", s::isShowWhitespaces, s::setShowWhitespaces, editors));
        group.add(new EditorFlag("action.editor.linenumbers", s::isShowLineNumbers, s::setShowLineNumbers, editors));
        group.add(new EditorFlag("action.editor.indent", s::isShowIndentGuides, s::setShowIndentGuides, editors));
        group.add(new EditorFlag("action.editor.softwrap", s::isSoftWraps, s::setSoftWraps, editors));
        return group;
    }

    /** Applies the stored editor settings to {@code editor}. */
    static void applyEditorSettings(@NotNull EditorEx editor) {
        MergeLayoutSettings s = MergeLayoutSettings.getInstance();
        var settings = editor.getSettings();
        settings.setWhitespacesShown(s.isShowWhitespaces());
        settings.setLineNumbersShown(s.isShowLineNumbers());
        settings.setIndentGuidesShown(s.isShowIndentGuides());
        settings.setUseSoftWraps(s.isSoftWraps());
    }

    private static final class EditorFlag extends ToggleAction implements DumbAware {
        private final Supplier<Boolean> get;
        private final Consumer<Boolean> set;
        private final Supplier<List<EditorEx>> editors;

        EditorFlag(String key, Supplier<Boolean> get, Consumer<Boolean> set, Supplier<List<EditorEx>> editors) {
            super(MergeLayoutBundle.message(key));
            this.get = get;
            this.set = set;
            this.editors = editors;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull AnActionEvent e) {
            return get.get();
        }

        @Override
        public void setSelected(@NotNull AnActionEvent e, boolean state) {
            set.accept(state);
            for (EditorEx editor : editors.get()) {
                if (!editor.isDisposed()) applyEditorSettings(editor);
            }
        }
    }
}
