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

    /** What a conflict pastille of the bar shows besides its number and line. */
    public enum ChipStyle {
        /** The whole method name. */
        FULL_NAME,
        /** The method name cut to a maximum length (hover shows the whole name). */
        TRUNCATED_NAME,
        /** No name; hover shows the method name. */
        NUMBER_ONLY
    }

    /** How whitespace differences count when the three versions are compared (the native "Do not ignore" menu). */
    public enum IgnorePolicy {
        DEFAULT,
        TRIM_WHITESPACES,
        IGNORE_WHITESPACES;

        public @NotNull com.intellij.diff.comparison.ComparisonPolicy comparisonPolicy() {
            return switch (this) {
                case DEFAULT -> com.intellij.diff.comparison.ComparisonPolicy.DEFAULT;
                case TRIM_WHITESPACES -> com.intellij.diff.comparison.ComparisonPolicy.TRIM_WHITESPACES;
                case IGNORE_WHITESPACES -> com.intellij.diff.comparison.ComparisonPolicy.IGNORE_WHITESPACES;
            };
        }
    }

    /** What is highlighted inside a changed line (the native "Highlight words" menu). */
    public enum HighlightMode {
        BY_LINE,
        BY_WORD
    }

    public static final class State {
        public ChipStyle chipStyle = ChipStyle.TRUNCATED_NAME;
        public int chipNameLength = 15;
        /** Keep resolved conflicts in the bar (dimmed, with a green dot). */
        public boolean showResolved = false;
        public Layout layout = Layout.STACKED;
        public TopMode topMode = TopMode.FULL_FILE;
        /** Targeted mode: keep every change visible (fold only unchanged code) instead of only the selected conflict. */
        public boolean showAllChanges = true;
        public IgnorePolicy ignorePolicy = IgnorePolicy.DEFAULT;
        public HighlightMode highlightMode = HighlightMode.BY_WORD;
        /** Left and Right scroll together. */
        public boolean syncScroll = true;
        /** Fold the code that is not near a change, in the three editors. */
        public boolean collapseUnchanged = false;
        public boolean showWhitespaces = false;
        public boolean showLineNumbers = true;
        public boolean showIndentGuides = false;
        public boolean softWraps = false;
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

    public @NotNull ChipStyle getChipStyle() {
        return state.chipStyle == null ? ChipStyle.TRUNCATED_NAME : state.chipStyle;
    }

    public void setChipStyle(@NotNull ChipStyle style) {
        state.chipStyle = style;
    }

    public int getChipNameLength() {
        return Math.max(4, state.chipNameLength);
    }

    public void setChipNameLength(int length) {
        state.chipNameLength = Math.max(4, length);
    }

    public boolean isShowResolved() {
        return state.showResolved;
    }

    public void setShowResolved(boolean value) {
        state.showResolved = value;
    }

    public boolean isShowAllChanges() {
        return state.showAllChanges;
    }

    public void setShowAllChanges(boolean value) {
        state.showAllChanges = value;
    }

    public @NotNull IgnorePolicy getIgnorePolicy() {
        return state.ignorePolicy == null ? IgnorePolicy.DEFAULT : state.ignorePolicy;
    }

    public void setIgnorePolicy(@NotNull IgnorePolicy value) {
        state.ignorePolicy = value;
    }

    public @NotNull HighlightMode getHighlightMode() {
        return state.highlightMode == null ? HighlightMode.BY_WORD : state.highlightMode;
    }

    public void setHighlightMode(@NotNull HighlightMode value) {
        state.highlightMode = value;
    }

    public boolean isCollapseUnchanged() {
        return state.collapseUnchanged;
    }

    public void setCollapseUnchanged(boolean value) {
        state.collapseUnchanged = value;
    }

    public boolean isSyncScroll() {
        return state.syncScroll;
    }

    public void setSyncScroll(boolean value) {
        state.syncScroll = value;
    }

    public boolean isShowWhitespaces() {
        return state.showWhitespaces;
    }

    public void setShowWhitespaces(boolean value) {
        state.showWhitespaces = value;
    }

    public boolean isShowLineNumbers() {
        return state.showLineNumbers;
    }

    public void setShowLineNumbers(boolean value) {
        state.showLineNumbers = value;
    }

    public boolean isShowIndentGuides() {
        return state.showIndentGuides;
    }

    public void setShowIndentGuides(boolean value) {
        state.showIndentGuides = value;
    }

    public boolean isSoftWraps() {
        return state.softWraps;
    }

    public void setSoftWraps(boolean value) {
        state.softWraps = value;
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
