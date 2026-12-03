package com.karmakat.mergelayout.viewer;

import com.intellij.diff.comparison.DiffTooBigException;
import com.intellij.diff.contents.DocumentContent;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.diff.util.DiffUserDataKeysEx;
import com.intellij.diff.util.DiffUtil;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.editor.highlighter.EditorHighlighterFactory;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.PlainTextFileType;
import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageDialogBuilder;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.util.Couple;
import com.intellij.openapi.util.Condition;
import com.intellij.ui.JBSplitter;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.Function;
import com.intellij.util.ui.JBUI;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.Lines;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.RawFragment;
import com.karmakat.mergelayout.model.ThreeWayDiffer;
import com.karmakat.mergelayout.ui.MergeLayoutNotifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.TestOnly;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The plugin's own merge viewer: Left and Right side by side on top, Result below (FR-1). All components are
 * built in the constructor, so a failure there makes {@link com.karmakat.mergelayout.StackedMergeTool} fall back
 * to the native viewer. Uses public platform API only. EDT only.
 */
public final class StackedMergeViewer implements MergeTool.MergeViewer {
    private static final Logger LOG = Logger.getInstance(StackedMergeViewer.class);

    private final MergeContext context;
    private final TextMergeRequest request;
    private final @Nullable Project project;
    private final DocumentContent leftContent;
    private final DocumentContent baseContent;
    private final DocumentContent rightContent;
    private final Document resultDocument;
    private final EditorEx leftEditor;
    private final EditorEx resultEditor;
    private final EditorEx rightEditor;
    private final JComponent root;
    private final JBLabel statusLabel = new JBLabel();
    private final Action cancelAction;
    private final Action leftAction;
    private final Action rightAction;
    private final Action applyAction;
    private final EmptyProgressIndicator diffIndicator = new EmptyProgressIndicator();
    private final Disposable disposable = Disposer.newDisposable("StackedMergeViewer");
    private final List<EditorEx> createdEditors = new ArrayList<>();
    private final List<Consumer<MergeModel>> modelListeners = new ArrayList<>();

    private @Nullable MergeModel model;
    private @Nullable MergeDecorator decorators;
    private JPanel resultPanel;
    private @Nullable ConflictBar conflictBar;
    private @Nullable TargetedView targeted;
    private boolean disposed;
    private boolean diffStarted;
    private boolean diffFailed;

    private static volatile @Nullable Consumer<String> diffFailureInjectorForTests;
    private long initialStamp;
    private int editStartLine;
    private int editOldEndLine;

    public StackedMergeViewer(@NotNull MergeContext context, @NotNull TextMergeRequest request) {
        this.context = context;
        this.request = request;
        this.project = context.getProject();

        try {
            List<DocumentContent> contents = request.getContents();
            leftContent = contents.get(0);
            baseContent = contents.get(1);
            rightContent = contents.get(2);
            resultDocument = request.getOutputContent().getDocument();

            List<String> titles = titles(request);
            leftEditor = createEditor(leftContent, true);
            rightEditor = createEditor(rightContent, true);
            resultEditor = createEditor(request.getOutputContent(), false);
            resultEditor.setViewer(true); // read-only until the diff is computed (the model must see every edit)

            JBSplitter top = new JBSplitter(false, 0.5f);
            top.setFirstComponent(sidePanel(titles.get(0), leftEditor));
            top.setSecondComponent(sidePanel(titles.get(2), rightEditor));
            JBSplitter stacked = new JBSplitter(true, 0.5f);
            stacked.setFirstComponent(top);
            resultPanel = new JPanel(new BorderLayout());
            resultPanel.add(sidePanel(titles.get(1), resultEditor), BorderLayout.CENTER);
            stacked.setSecondComponent(resultPanel);
            top.setAndLoadSplitterProportionKey("MergeLayout.topSplitter");
            stacked.setAndLoadSplitterProportionKey("MergeLayout.stackedSplitter");
            root = stacked;
            installUndoRedo(stacked);

            cancelAction = resolveAction(MergeResult.CANCEL);
            leftAction = resolveAction(MergeResult.LEFT);
            rightAction = resolveAction(MergeResult.RIGHT);
            applyAction = resolveAction(MergeResult.RESOLVED);
            applyAction.setEnabled(false); // until the diff is computed, like the native viewer

            Disposer.register(disposable, this::releaseEditors);
            // The base text goes into the Result now: if that fails (read-only Result...), the tool falls back to the native viewer.
            setInitialResult(baseContent.getDocument().getText());
            initialStamp = resultDocument.getModificationStamp();
        }
        catch (Throwable t) {
            releaseEditors(); // nothing else owns the editors yet
            Disposer.dispose(disposable);
            throw t;
        }
    }

    // ---- construction helpers ---------------------------------------------------------------------------

    private static @NotNull List<String> titles(@NotNull TextMergeRequest request) {
        List<String> given = request.getContentTitles();
        return List.of(
                title(given, 0, MergeLayoutBundle.message("title.left")),
                title(given, 1, MergeLayoutBundle.message("title.result")),
                title(given, 2, MergeLayoutBundle.message("title.right")));
    }

    private static String title(List<String> titles, int index, String fallback) {
        String t = index < titles.size() ? titles.get(index) : null;
        return t == null || t.isBlank() ? fallback : t;
    }

    private @NotNull EditorEx createEditor(@NotNull DocumentContent content, boolean viewer) {
        com.intellij.openapi.editor.EditorFactory factory = com.intellij.openapi.editor.EditorFactory.getInstance();
        Document document = content.getDocument();
        EditorEx editor = (EditorEx) (viewer ? factory.createViewer(document, project, EditorKind.DIFF)
                                             : factory.createEditor(document, project, EditorKind.DIFF));
        FileType type = content.getContentType();
        editor.setHighlighter(EditorHighlighterFactory.getInstance()
                                      .createEditorHighlighter(project, type != null ? type : PlainTextFileType.INSTANCE));
        editor.getSettings().setLineNumbersShown(true);
        editor.getSettings().setFoldingOutlineShown(false);
        editor.getSettings().setAutoCodeFoldingEnabled(false); // no code folding: every conflict line must stay visible
        editor.getSettings().setLineMarkerAreaShown(true);
        createdEditors.add(editor);
        return editor;
    }

    private static @NotNull JComponent sidePanel(@NotNull String title, @NotNull EditorEx editor) {
        JPanel panel = new JPanel(new BorderLayout());
        JBLabel label = new JBLabel(title);
        label.setBorder(JBUI.Borders.empty(2, 6));
        editor.getContentComponent().getAccessibleContext().setAccessibleName(title); // screen readers: which pane is this
        panel.add(label, BorderLayout.NORTH);
        panel.add(editor.getComponent(), BorderLayout.CENTER);
        return panel;
    }

    // ---- MergeViewer ------------------------------------------------------------------------------------

    @Override
    public @NotNull JComponent getComponent() {
        return root;
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
        return resultEditor.getContentComponent();
    }

    @Override
    public MergeTool.@NotNull ToolbarComponents init() {
        MergeTool.ToolbarComponents components = new MergeTool.ToolbarComponents();
        components.statusPanel = statusLabel;
        var navigation = new java.util.ArrayList<>(NavigationActions.create(this::model, leftEditor, resultEditor, rightEditor, c -> {
            ConflictBar bar = conflictBar;
            if (bar != null && c.isConflict()) bar.select(c, false);
            if (c.isConflict()) showTargeted(c); // the band is only ever about a conflict (red = conflict)
        }));
        navigation.add(new TargetedToggle());
        navigation.add(BatchActions.applyNonConflicting(this::model));
        navigation.add(BatchActions.resolveAutomatically(this::model));
        navigation.add(BatchActions.layoutMenu());
        navigation.add(new ShowAllToggle());
        navigation.add(new ShowResolvedToggle());
        navigation.add(BatchActions.chipStyleMenu(() -> { if (conflictBar != null) conflictBar.restyle(); }));
        components.toolbarActions = navigation;
        components.closeHandler = () -> confirmExit(true);
        try {
            startInitialDiff();
        }
        catch (Throwable t) {
            diffFailed(t);
        }
        return components;
    }

    @Override
    public @Nullable Action getResolveAction(@NotNull MergeResult result) {
        return switch (result) {
            case CANCEL -> cancelAction;
            case LEFT -> leftAction;
            case RIGHT -> rightAction;
            case RESOLVED -> applyAction;
        };
    }

    @Override
    public void dispose() {
        disposed = true;
        diffIndicator.cancel();
        Disposer.dispose(disposable); // idempotent: the merge window may dispose us as well
    }

    private void releaseEditors() {
        com.intellij.openapi.editor.EditorFactory factory = com.intellij.openapi.editor.EditorFactory.getInstance();
        for (EditorEx editor : createdEditors) {
            if (!editor.isDisposed()) factory.releaseEditor(editor);
        }
    }

    // ---- accessors for the layers built on top ----------------------------------------------------------

    public @NotNull EditorEx leftEditor() {
        return leftEditor;
    }

    public @NotNull EditorEx resultEditor() {
        return resultEditor;
    }

    public @NotNull EditorEx rightEditor() {
        return rightEditor;
    }

    /** The model, once the three-way diff is computed; null before (and if the diff failed). */
    public @Nullable MergeModel model() {
        return model;
    }

    /** Calls {@code listener} when the model is ready (immediately if it already is). */
    public void whenModelReady(@NotNull Consumer<MergeModel> listener) {
        if (model != null) listener.accept(model);
        else modelListeners.add(listener);
    }

    /**
     * Undo / Redo from anywhere in the viewer. The Left and Right editors show other documents, so the platform's own
     * Ctrl+Z would look for undo steps there (and find none) after an accept arrow was clicked in one of them; this
     * routes the keys to the Result's history, where every accept / ignore / reset is recorded. The shortcuts come from
     * the user's keymap.
     */
    private void installUndoRedo(@NotNull JComponent target) {
        var actions = com.intellij.openapi.actionSystem.ActionManager.getInstance();
        for (boolean undo : new boolean[]{true, false}) {
            var original = actions.getAction(undo ? com.intellij.openapi.actionSystem.IdeActions.ACTION_UNDO
                                                  : com.intellij.openapi.actionSystem.IdeActions.ACTION_REDO);
            if (original == null) continue;
            new com.intellij.openapi.project.DumbAwareAction() {
                @Override
                public @NotNull com.intellij.openapi.actionSystem.ActionUpdateThread getActionUpdateThread() {
                    return com.intellij.openapi.actionSystem.ActionUpdateThread.EDT;
                }

                @Override
                public void update(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e) {
                    var manager = undoManager();
                    var fileEditor = resultFileEditor();
                    e.getPresentation().setEnabled(manager != null && fileEditor != null
                                                   && (undo ? manager.isUndoAvailable(fileEditor) : manager.isRedoAvailable(fileEditor)));
                }

                @Override
                public void actionPerformed(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e) {
                    var manager = undoManager();
                    var fileEditor = resultFileEditor();
                    if (manager == null || fileEditor == null) return;
                    if (undo) manager.undo(fileEditor);
                    else manager.redo(fileEditor);
                }
            }.registerCustomShortcutSet(com.intellij.openapi.keymap.KeymapUtil.getActiveKeymapShortcuts(
                    undo ? com.intellij.openapi.actionSystem.IdeActions.ACTION_UNDO : com.intellij.openapi.actionSystem.IdeActions.ACTION_REDO),
                                        target, disposable);
        }
    }

    private @Nullable com.intellij.openapi.command.undo.UndoManager undoManager() {
        return project == null ? com.intellij.openapi.command.undo.UndoManager.getGlobalInstance()
                               : com.intellij.openapi.command.undo.UndoManager.getInstance(project);
    }

    private @Nullable com.intellij.openapi.fileEditor.FileEditor resultFileEditor() {
        return resultEditor.isDisposed() ? null : com.intellij.openapi.fileEditor.impl.text.TextEditorProvider.getInstance().getTextEditor(resultEditor);
    }

    private void showTargeted(@NotNull MergeChange change) {
        TargetedView view = targeted;
        ConflictBar bar = conflictBar;
        if (view != null && bar != null && change.isConflict()) view.show(change, bandText(bar, change));
    }

    private static @NotNull String bandText(@NotNull ConflictBar bar, @NotNull MergeChange change) {
        String text = bar.chipText(change);
        return change.isResolved() ? MergeLayoutBundle.message("band.resolved", text) : text;
    }

    /** Toolbar toggle: Left/Right show only the selected conflict (FR-7). The choice is remembered. */
    private final class TargetedToggle extends com.intellij.openapi.actionSystem.ToggleAction implements com.intellij.openapi.project.DumbAware {
        TargetedToggle() {
            super(MergeLayoutBundle.message("action.targeted"), null, com.intellij.icons.AllIcons.Actions.Collapseall);
        }

        @Override
        public @NotNull com.intellij.openapi.actionSystem.ActionUpdateThread getActionUpdateThread() {
            return com.intellij.openapi.actionSystem.ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e) {
            return targeted != null && targeted.isEnabled();
        }

        @Override
        public void setSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e, boolean state) {
            if (targeted == null) return;
            MergeLayoutSettings.getInstance().setTopMode(state ? MergeLayoutSettings.TopMode.TARGETED : MergeLayoutSettings.TopMode.FULL_FILE);
            targeted.setEnabled(state);
        }
    }

    /** Toolbar toggle (targeted mode): keep every conflict visible, with its number and arrows; only unchanged code is folded. */
    private final class ShowAllToggle extends com.intellij.openapi.actionSystem.ToggleAction implements com.intellij.openapi.project.DumbAware {
        ShowAllToggle() {
            super(MergeLayoutBundle.message("action.showall"), MergeLayoutBundle.message("action.showall.description"),
                  com.intellij.icons.AllIcons.Actions.Expandall);
        }

        @Override
        public @NotNull com.intellij.openapi.actionSystem.ActionUpdateThread getActionUpdateThread() {
            return com.intellij.openapi.actionSystem.ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e) {
            return MergeLayoutSettings.getInstance().isShowAllChanges();
        }

        @Override
        public void setSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e, boolean state) {
            MergeLayoutSettings.getInstance().setShowAllChanges(state);
            if (targeted != null) targeted.setShowAll(state);
        }
    }

    /** Toolbar toggle: keep resolved conflicts in the bar (dimmed, with a green dot) so they can be selected and reset. */
    private final class ShowResolvedToggle extends com.intellij.openapi.actionSystem.ToggleAction implements com.intellij.openapi.project.DumbAware {
        ShowResolvedToggle() {
            super(MergeLayoutBundle.message("action.showresolved"), MergeLayoutBundle.message("action.showresolved.description"),
                  com.intellij.icons.AllIcons.Actions.Show);
        }

        @Override
        public @NotNull com.intellij.openapi.actionSystem.ActionUpdateThread getActionUpdateThread() {
            return com.intellij.openapi.actionSystem.ActionUpdateThread.EDT;
        }

        @Override
        public boolean isSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e) {
            return MergeLayoutSettings.getInstance().isShowResolved();
        }

        @Override
        public void setSelected(@NotNull com.intellij.openapi.actionSystem.AnActionEvent e, boolean state) {
            MergeLayoutSettings.getInstance().setShowResolved(state);
            if (conflictBar != null) conflictBar.setShowResolved(state);
        }
    }

    @TestOnly
    @NotNull String statusTextForTests() {
        return statusLabel.getText();
    }

    @TestOnly
    @Nullable TargetedView targetedViewForTests() {
        return targeted;
    }

    @TestOnly
    @Nullable ConflictBar conflictBarForTests() {
        return conflictBar;
    }

    @TestOnly
    int refreshCountForTests() {
        return decorators == null ? 0 : decorators.refreshCountForTests();
    }

    @TestOnly
    int highlighterCountForTests() {
        return decorators == null ? 0 : decorators.highlighterCount();
    }

    public boolean isContentModified() {
        return resultDocument.getModificationStamp() != initialStamp;
    }

    // ---- diff and model ---------------------------------------------------------------------------------

    private void startInitialDiff() {
        if (diffStarted) return;
        diffStarted = true;
        String base = baseContent.getDocument().getText();
        String left = leftContent.getDocument().getText();
        String right = rightContent.getDocument().getText();
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<RawFragment> fragments;
            try {
                Consumer<String> injector = diffFailureInjectorForTests;
                if (injector != null) injector.accept("diff");
                fragments = ThreeWayDiffer.compute(left, base, right, diffIndicator);
            }
            catch (DiffTooBigException t) { // a ProcessCanceledException too: it is a failure, not a cancellation
                ApplicationManager.getApplication().invokeLater(() -> diffFailed(t), ModalityState.any(), o -> disposed);
                return;
            }
            catch (ProcessCanceledException t) {
                if (diffIndicator.isCanceled()) return; // we were disposed
                ApplicationManager.getApplication().invokeLater(() -> diffFailed(t), ModalityState.any(), o -> disposed);
                return;
            }
            catch (Throwable t) {
                ApplicationManager.getApplication().invokeLater(() -> diffFailed(t), ModalityState.any(), o -> disposed);
                return;
            }
            List<RawFragment> result = fragments;
            ApplicationManager.getApplication().invokeLater(() -> diffReady(left, base, right, result), ModalityState.any(),
                                                            o -> disposed);
        });
    }

    /** Puts the base text in the Result, without an undo step (like the native viewer). */
    private void setInitialResult(@NotNull String base) {
        if (resultDocument.getText().equals(base)) return;
        boolean done = DiffUtil.executeWriteCommand(resultDocument, project, MergeLayoutBundle.message("command.init.result"), () -> {
            resultDocument.setText(base);
            DiffUtil.putNonundoableOperation(project, resultDocument);
        });
        if (!done) throw new IllegalStateException("The Result document cannot be written");
    }

    private void diffReady(String left, String base, String right, List<RawFragment> fragments) {
        if (disposed) return;
        try {
            MergeModel created = new MergeModel(Lines.split(left), Lines.split(base), Lines.split(right), fragments,
                                                new DocumentResultText(project, resultDocument,
                                                                       MergeLayoutBundle.message("command.resolve")));
            created.setConflictResolver(com.karmakat.mergelayout.model.ThreeWayDiffer.platformResolver());
            resultDocument.addDocumentListener(new ResultTracker(created), disposable);
            Runnable removeStatusListener = created.addChangeListener(this::updateStatus); // after the state changed, not before
            Disposer.register(disposable, removeStatusListener::run);
            MergeDecorator decorator = new MergeDecorator(created, leftEditor, resultEditor, rightEditor);
            Disposer.register(disposable, decorator);
            decorators = decorator;
            ScrollSynchronizer synchronizer = new ScrollSynchronizer(created, leftEditor, rightEditor, disposable);
            ConflictBar bar = new ConflictBar(created, project, leftEditor, resultEditor, rightEditor);
            conflictBar = bar;
            bar.setShowResolved(MergeLayoutSettings.getInstance().isShowResolved());
            Disposer.register(disposable, bar);
            TargetedView view = new TargetedView(leftEditor, resultEditor, rightEditor, synchronizer);
            Disposer.register(disposable, view);
            view.setChangeSource(created::changes);
            view.setShowAll(MergeLayoutSettings.getInstance().isShowAllChanges());
            targeted = view;
            bar.setOnReveal(this::showTargeted);
            Runnable removeTargetedListener = created.addChangeListener(() -> {
                MergeChange shown = view.shown();
                if (shown != null) view.update(bandText(bar, shown));
            });
            Disposer.register(disposable, removeTargetedListener::run);
            JPanel header = new JPanel();
            header.setLayout(new javax.swing.BoxLayout(header, javax.swing.BoxLayout.Y_AXIS));
            header.add(bar);
            header.add(view.band());
            resultPanel.add(header, BorderLayout.NORTH);
            resultPanel.revalidate();
            MergeChange first = bar.selected();
            if (first != null) view.show(first, bandText(bar, first));
            if (MergeLayoutSettings.getInstance().getTopMode() == MergeLayoutSettings.TopMode.TARGETED) view.setEnabled(true);
            model = created;
        }
        catch (Throwable t) {
            diffFailed(t);
            return;
        }
        resultEditor.setViewer(false);
        applyAction.setEnabled(true);
        updateStatus();
        for (Consumer<MergeModel> l : List.copyOf(modelListeners)) l.accept(model);
        modelListeners.clear();
    }

    /**
     * The three-way diff failed (too big, error): the Result stays a plain editable copy of the base. Applying it
     * asks for confirmation, and Accept Left / Accept Right still work (the request does the work).
     */
    private void diffFailed(Throwable t) {
        if (disposed) return;
        LOG.warn("Could not compute the three-way diff", t);
        diffFailed = true;
        resultEditor.setViewer(false);
        applyAction.setEnabled(true);
        statusLabel.setText(MergeLayoutBundle.message("status.diff.failed"));
        MergeLayoutNotifier.notifyDiffFailed(project);
    }

    private void updateStatus() {
        MergeModel m = model;
        if (m == null) return;
        statusLabel.setText(m.openChangeCount() == 0 && m.openConflictCount() == 0
                            ? MergeLayoutBundle.message("status.all.processed")
                            : MergeLayoutBundle.message("status.counts", m.openChangeCount(), m.openConflictCount()));
    }

    /** Reports edits of the Result document to the model, as replaced line ranges. */
    private final class ResultTracker implements DocumentListener {
        private final MergeModel tracked;

        ResultTracker(MergeModel tracked) {
            this.tracked = tracked;
        }

        @Override
        public void beforeDocumentChange(@NotNull DocumentEvent event) {
            editStartLine = resultDocument.getLineNumber(event.getOffset());
            editOldEndLine = resultDocument.getLineNumber(event.getOffset() + event.getOldLength());
        }

        @Override
        public void documentChanged(@NotNull DocumentEvent event) {
            int newEndLine = resultDocument.getLineNumber(event.getOffset() + event.getNewLength());
            tracked.onResultLinesReplaced(editStartLine, editOldEndLine + 1, newEndLine - editStartLine + 1);
        }
    }

    // ---- Apply / Cancel / Accept Left / Accept Right ----------------------------------------------------

    private @NotNull Action resolveAction(@NotNull MergeResult result) {
        return new AbstractAction(caption(result)) {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!isEnabled()) return; // e.g. Ctrl+Enter while the diff is still being computed
                if ((result == MergeResult.LEFT || result == MergeResult.RIGHT)
                    && !confirmDiscard(caption(result), isContentModified())) {
                    return;
                }
                if (result == MergeResult.RESOLVED && !confirmPartialApply()) return;
                if (result == MergeResult.CANCEL && !confirmExit(false)) return;
                context.finishMerge(result);
            }
        };
    }

    /** The button label: the caller's captions (Git sets its own) or ours. */
    private @NotNull String caption(@NotNull MergeResult result) {
        Function<MergeResult, String> custom = DiffUtil.getUserData(request, context, DiffUserDataKeysEx.MERGE_ACTION_CAPTIONS);
        String text = custom != null ? custom.fun(result) : null;
        if (text != null) return text;
        return switch (result) {
            case CANCEL -> MergeLayoutBundle.message("button.cancel");
            case LEFT -> MergeLayoutBundle.message("button.accept.left");
            case RIGHT -> MergeLayoutBundle.message("button.accept.right");
            case RESOLVED -> MergeLayoutBundle.message("button.apply");
        };
    }

    private boolean confirmPartialApply() {
        MergeModel m = model;
        if (m == null) {
            if (!diffFailed) return true;
            return MessageDialogBuilder
                    .yesNo(MergeLayoutBundle.message("dialog.partial.title"), MergeLayoutBundle.message("dialog.nodiff.message"))
                    .yesText(MergeLayoutBundle.message("dialog.partial.apply"))
                    .noText(MergeLayoutBundle.message("dialog.continue"))
                    .ask(root);
        }
        if (m.openChangeCount() == 0 && m.openConflictCount() == 0) return true;
        return MessageDialogBuilder
                .yesNo(MergeLayoutBundle.message("dialog.partial.title"),
                       MergeLayoutBundle.message("dialog.partial.message", m.openChangeCount(), m.openConflictCount()))
                .yesText(MergeLayoutBundle.message("dialog.partial.apply"))
                .noText(MergeLayoutBundle.message("dialog.continue"))
                .ask(root);
    }

    private boolean confirmDiscard(@NotNull String actionName, boolean modified) {
        if (!modified) return true;
        return MessageDialogBuilder
                .yesNo(actionName, MergeLayoutBundle.message("dialog.discard.message", actionName.toLowerCase(java.util.Locale.getDefault())))
                .yesText(MergeLayoutBundle.message("dialog.discard.yes", actionName))
                .noText(MergeLayoutBundle.message("dialog.continue"))
                .ask(root);
    }

    /** Whether the merge window may close: honours the caller's own cancel handler and message. */
    private boolean confirmExit(boolean fromCloseHandler) {
        Condition<MergeTool.MergeViewer> handler = DiffUtil.getUserData(request, context, DiffUserDataKeysEx.MERGE_CANCEL_HANDLER);
        if (handler != null) return handler.value(this);
        if (!isContentModified()) return true;
        Couple<String> custom = DiffUtil.getUserData(request, context, DiffUserDataKeysEx.MERGE_CANCEL_MESSAGE);
        if (custom != null) return MessageDialogBuilder.yesNo(custom.first, custom.second).ask(root);
        return confirmDiscard(MergeLayoutBundle.message("button.cancel"), true);
    }

    @TestOnly
    public static void setDiffFailureInjectorForTests(@Nullable Consumer<String> injector) {
        diffFailureInjectorForTests = injector;
    }
}
