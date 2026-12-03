package com.karmakat.mergelayout.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

/** Persistent plugin settings (FR-2). */
@Service(Service.Level.APP)
@State(name = "MergeLayoutSettings", storages = @Storage("mergeLayout.xml"))
public final class MergeLayoutSettings implements PersistentStateComponent<MergeLayoutSettings.State> {
    public enum Layout {
        /** Left and Right side by side on top, Result below. */
        STACKED,
        /** The standard three-column merge of the IDE. */
        COLUMNS
    }

    public enum TopMode {
        /** Left and Right show the whole file. */
        FULL_FILE,
        /** Left and Right show only the selected conflict with a few lines of context. */
        TARGETED
    }

    public static final class State {
        public Layout layout = Layout.STACKED;
        public TopMode topMode = TopMode.FULL_FILE;
        /** Targeted mode: keep every change visible (fold only unchanged code) instead of only the selected conflict. */
        public boolean showAllChanges = true;
    }

    private State state = new State();

    public static @NotNull MergeLayoutSettings getInstance() {
        return ApplicationManager.getApplication().getService(MergeLayoutSettings.class);
    }

    public @NotNull Layout getLayout() {
        return state.layout == null ? Layout.STACKED : state.layout;
    }

    public @NotNull TopMode getTopMode() {
        return state.topMode == null ? TopMode.FULL_FILE : state.topMode;
    }

    public boolean isShowAllChanges() {
        return state.showAllChanges;
    }

    public void setShowAllChanges(boolean value) {
        state.showAllChanges = value;
    }

    public void setTopMode(@NotNull TopMode mode) {
        state.topMode = mode;
    }

    public void setLayout(@NotNull Layout layout) {
        state.layout = layout;
    }

    @Override
    public @NotNull State getState() {
        return state;
    }

    @Override
    public void loadState(@NotNull State loaded) {
        state = loaded;
    }
}
