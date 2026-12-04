package com.karmakat.mergelayout.viewer;

import com.intellij.diff.comparison.ComparisonManager;
import com.intellij.diff.comparison.DiffTooBigException;
import com.intellij.diff.fragments.DiffFragment;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import com.intellij.diff.util.TextDiffType;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.MarkupModel;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.SeparatorPlacement;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.editor.impl.ContextMenuPopupHandler;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.ChangeKind;
import com.karmakat.mergelayout.model.ChangeState;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Draws the open changes in the three editors with the IDE's diff colours (FR-10), puts Ignore / Accept icons
 * in the gutter of Left and Right (FR-4), and removes all of it for a resolved change (FR-13). Redrawn
 * whenever the model reports a change. EDT only; uses public API only.
 */
final class MergeDecorator implements Disposable {
    private static final int LAYER = HighlighterLayer.SELECTION - 3;
    private static final int MAX_WORD_DIFF_CHARS = 50_000; // beyond this, line colours only

    private final MergeModel model;
    private final EditorEx left;
    private final EditorEx result;
    private final EditorEx right;
    private final List<RangeHighlighter> highlighters = new ArrayList<>();
    private final List<MarkupModel> owners = new ArrayList<>();
    private final Runnable removeListener;
    private final List<ContextMenuPopupHandler> popupHandlers = new ArrayList<>();
    private final List<EditorEx> popupOwners = new ArrayList<>();
    private boolean disposed;

    MergeDecorator(@NotNull MergeModel model, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right) {
        this.model = model;
        this.left = left;
        this.result = result;
        this.right = right;
        installPopup(left, ChangeActions.Where.LEFT);
        installPopup(right, ChangeActions.Where.RIGHT);
        installPopup(result, ChangeActions.Where.RESULT);
        removeListener = model.addChangeListener(this::refresh);
        // the diff colours depend on the colour scheme: redraw when the theme or scheme changes
        com.intellij.openapi.application.ApplicationManager.getApplication().getMessageBus().connect(this)
                .subscribe(com.intellij.openapi.editor.colors.EditorColorsManager.TOPIC,
                           (com.intellij.openapi.editor.colors.EditorColorsListener) scheme -> refresh());
        refresh();
    }

    private void installPopup(@NotNull EditorEx editor, @NotNull ChangeActions.Where where) {
        var handler = new ContextMenuPopupHandler.Simple(ChangeActions.contextMenu(model, editor, where));
        editor.installPopupHandler(handler);
        popupHandlers.add(handler);
        popupOwners.add(editor);
    }

    /** Number of highlighters currently drawn (tests). */
    int highlighterCount() {
        return highlighters.size();
    }

    private int refreshCount;

    int refreshCountForTests() {
        return refreshCount;
    }

    void refresh() {
        if (disposed) return;
        refreshCount++;
        clear();
        for (MergeChange change : model.changes()) {
            if (change.provenance() != null) addProvenance(change, change.provenance());
            // A resolved conflict keeps the mark of the side that was NOT taken (accept arrow only): one side can be
            // taken and pieces of the other still imported afterwards. The taken side and the Result mark go away.
            boolean resolved = change.isResolved();
            boolean keepLeft = !resolved || (change.isConflict() && change.state() == ChangeState.APPLIED_RIGHT);
            boolean keepRight = !resolved || (change.isConflict() && change.state() == ChangeState.APPLIED_LEFT);
            if (change.affects(Side.LEFT) && keepLeft) decorateSide(left, Side.LEFT, change, resolved);
            if (change.affects(Side.RIGHT) && keepRight) decorateSide(right, Side.RIGHT, change, resolved);
            if (resolved) continue;
            draw(result, change.result(), change.resultKind());
            if (change.isConflict()) {
                addBadge(left, change, change.left());
                addBadge(right, change, change.right());
                addBadge(result, change, change.result());
            }
        }
    }

    private void decorateSide(@NotNull EditorEx editor, @NotNull Side side, @NotNull MergeChange change, boolean resolved) {
        LineRange range = side == Side.LEFT ? change.left() : change.right();
        draw(editor, range, change.kindOn(side), false); // same colour: the other side must stay as visible as before
        addWords(editor, side, change, range);
        addIcons(editor, side, change, range, !resolved);
        if (resolved && change.isConflict()) addBadge(editor, change, range);
    }

    /** "Highlight words": marks, inside the changed lines of a side, the words that differ from the base. */
    private void addWords(@NotNull EditorEx editor, @NotNull Side side, @NotNull MergeChange change, @NotNull LineRange range) {
        MergeLayoutSettings settings = MergeLayoutSettings.getInstance();
        if (settings.getHighlightMode() != MergeLayoutSettings.HighlightMode.BY_WORD) return;
        LineRange base = change.base();
        if (range.isEmpty() || base.isEmpty()) return; // whole lines added or removed: the line colour says it all
        List<String> sideLines = side == Side.LEFT ? model.leftLines() : model.rightLines();
        String sideText = String.join("\n", sideLines.subList(range.start(), range.end()));
        String baseText = String.join("\n", model.baseLines().subList(base.start(), base.end()));
        if (sideText.length() > MAX_WORD_DIFF_CHARS || baseText.length() > MAX_WORD_DIFF_CHARS) return;
        List<DiffFragment> fragments;
        try {
            fragments = ComparisonManager.getInstance().compareWords(baseText, sideText, settings.getIgnorePolicy().comparisonPolicy(),
                                                                     new EmptyProgressIndicator());
        }
        catch (DiffTooBigException e) {
            return; // plain line colours only
        }
        Document document = editor.getDocument();
        if (document.getTextLength() == 0 || range.start() >= document.getLineCount()) return;
        int offset = document.getLineStartOffset(range.start());
        TextDiffType type = diffType(change.kindOn(side));
        for (DiffFragment f : fragments) {
            int start = offset + f.getStartOffset2();
            int end = offset + f.getEndOffset2();
            if (end <= start || end > document.getTextLength()) continue;
            // the diff colour of the marker stripe, translucent so that the text stays readable
            TextAttributes attributes = new TextAttributes(null, com.intellij.ui.ColorUtil.withAlpha(type.getMarkerColor(editor), 0.5), null, null, java.awt.Font.PLAIN);
            track(editor.getMarkupModel(), editor.getMarkupModel().addRangeHighlighter(start, end, LAYER + 1, attributes, HighlighterTargetArea.EXACT_RANGE));
        }
    }

    private void draw(@NotNull EditorEx editor, @NotNull LineRange range, @NotNull ChangeKind kind) {
        draw(editor, range, kind, false);
    }

    private void draw(@NotNull EditorEx editor, @NotNull LineRange range, @NotNull ChangeKind kind, boolean dimmed) {
        Document document = editor.getDocument();
        MarkupModel markup = editor.getMarkupModel();
        TextDiffType type = diffType(kind);
        int lineCount = Math.max(1, document.getLineCount());
        if (range.isEmpty()) {
            // Nothing to colour: a separator line shows where lines were added or removed on the other side.
            boolean atEnd = range.start() >= lineCount;
            int line = Math.min(range.start(), lineCount - 1);
            int offset = document.getTextLength() == 0 ? 0 : document.getLineStartOffset(line);
            RangeHighlighter h = markup.addRangeHighlighter(offset, offset, LAYER, null, HighlighterTargetArea.LINES_IN_RANGE);
            h.setLineSeparatorColor(dimmed ? type.getIgnoredColor(editor) : type.getColor(editor));
            h.setLineSeparatorPlacement(atEnd ? SeparatorPlacement.BOTTOM : SeparatorPlacement.TOP);
            track(markup, h);
            return;
        }
        int start = document.getLineStartOffset(Math.min(range.start(), lineCount - 1));
        int end = document.getLineEndOffset(Math.min(range.end(), lineCount) - 1);
        TextAttributes attributes = new TextAttributes(null, dimmed ? type.getIgnoredColor(editor) : type.getColor(editor), null, null, java.awt.Font.PLAIN);
        attributes.setErrorStripeColor(dimmed ? type.getIgnoredColor(editor) : type.getMarkerColor(editor));
        track(markup, markup.addRangeHighlighter(start, end, LAYER, attributes, HighlighterTargetArea.LINES_IN_RANGE));
    }

    private static @NotNull TextDiffType diffType(@NotNull ChangeKind kind) {
        return switch (kind) {
            case INSERTED -> TextDiffType.INSERTED;
            case DELETED -> TextDiffType.DELETED;
            case MODIFIED -> TextDiffType.MODIFIED;
            case CONFLICT -> TextDiffType.CONFLICT;
        };
    }

    private void addIcons(@NotNull EditorEx editor, @NotNull Side side, @NotNull MergeChange change, @NotNull LineRange range, boolean withIgnore) {
        Document document = editor.getDocument();
        int lineCount = Math.max(1, document.getLineCount());
        int line = Math.min(range.start(), lineCount - 1);
        int offset = document.getTextLength() == 0 ? 0 : document.getLineStartOffset(line);
        Icon accept = side == Side.LEFT ? AllIcons.Diff.ArrowRight : AllIcons.Diff.Arrow; // flat, as in the native viewer
        String acceptTip = MergeLayoutBundle.message(side == Side.LEFT ? "tooltip.accept.left" : "tooltip.accept.right");
        addIcon(editor, offset, new IconRenderer(accept, acceptTip, () -> model.accept(change, side)));
        if (withIgnore) addIcon(editor, offset, new IconRenderer(AllIcons.Diff.Remove, MergeLayoutBundle.message("tooltip.ignore"), () -> model.ignore(change)));
    }

    /** "»" (from Left) or "«" (from Right) on the first line of a resolved block in the Result (FR-9). */
    private void addProvenance(@NotNull MergeChange change, @NotNull Side side) {
        Document document = result.getDocument();
        int lineCount = Math.max(1, document.getLineCount());
        int line = Math.min(change.result().start(), lineCount - 1);
        int offset = document.getTextLength() == 0 ? 0 : document.getLineStartOffset(line);
        String tip = MergeLayoutBundle.message(side == Side.LEFT ? "tooltip.provenance.left" : "tooltip.provenance.right");
        GutterIconRenderer renderer = new BadgeRenderer(new ProvenanceIcon(side == Side.LEFT ? "»" : "«"), tip);
        addIcon(result, offset, renderer);
    }

    /** Neutral numbered badge (conflicts only, FR-5): the number stays the same when another conflict is resolved. */
    private void addBadge(@NotNull EditorEx editor, @NotNull MergeChange change, @NotNull LineRange range) {
        Document document = editor.getDocument();
        int lineCount = Math.max(1, document.getLineCount());
        int line = Math.min(range.start(), lineCount - 1);
        int offset = document.getTextLength() == 0 ? 0 : document.getLineStartOffset(line);
        addIcon(editor, offset, new BadgeRenderer(change.conflictNumber(), MergeLayoutBundle.message("tooltip.conflict", change.conflictNumber())));
    }

    private void addIcon(@NotNull EditorEx editor, int offset, @NotNull GutterIconRenderer renderer) {
        RangeHighlighter h = editor.getMarkupModel().addRangeHighlighter(offset, offset, LAYER, null, HighlighterTargetArea.EXACT_RANGE);
        h.setGutterIconRenderer(renderer);
        track(editor.getMarkupModel(), h);
    }

    private void track(@NotNull MarkupModel markup, @NotNull RangeHighlighter h) {
        highlighters.add(h);
        owners.add(markup);
    }

    private void clear() {
        for (int i = 0; i < highlighters.size(); i++) {
            owners.get(i).removeHighlighter(highlighters.get(i));
        }
        highlighters.clear();
        owners.clear();
    }

    @Override
    public void dispose() {
        disposed = true;
        removeListener.run();
        clear();
        for (int i = 0; i < popupHandlers.size(); i++) {
            if (!popupOwners.get(i).isDisposed()) popupOwners.get(i).uninstallPopupHandler(popupHandlers.get(i));
        }
        popupHandlers.clear();
        popupOwners.clear();
    }

    /** The numbered round badge; colours come from the UI theme (no hard-coded colour). */
    private static final class BadgeRenderer extends GutterIconRenderer {
        private final Icon icon;
        private final String tooltip;

        BadgeRenderer(int number, @NotNull String tooltip) {
            this(new BadgeIcon(number), tooltip);
        }

        BadgeRenderer(@NotNull Icon icon, @NotNull String tooltip) {
            this.icon = icon;
            this.tooltip = tooltip;
        }

        @Override public @NotNull Icon getIcon() { return icon; }
        @Override public @Nullable String getTooltipText() { return tooltip; }
        @Override public @NotNull Alignment getAlignment() { return Alignment.LEFT; }
        @Override public boolean equals(Object o) { return this == o; }
        @Override public int hashCode() { return System.identityHashCode(this); }
    }

    /** A gutter icon whose click runs {@code action}. */
    private static final class IconRenderer extends GutterIconRenderer {
        private final Icon icon;
        private final String tooltip;
        private final Runnable action;

        IconRenderer(@NotNull Icon icon, @NotNull String tooltip, @NotNull Runnable action) {
            this.icon = icon;
            this.tooltip = tooltip;
            this.action = action;
        }

        @Override
        public @NotNull Icon getIcon() {
            return icon;
        }

        @Override
        public @Nullable String getTooltipText() {
            return tooltip;
        }

        @Override
        public boolean isNavigateAction() {
            return true;
        }

        @Override
        public @Nullable AnAction getClickAction() {
            return new AnAction() {
                @Override
                public void actionPerformed(@NotNull AnActionEvent e) {
                    action.run();
                }
            };
        }

        @Override
        public @NotNull Alignment getAlignment() {
            return Alignment.RIGHT;
        }

        @Override
        public boolean equals(Object o) {
            return this == o;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }
}
