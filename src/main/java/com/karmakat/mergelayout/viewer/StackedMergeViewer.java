package com.karmakat.mergelayout.viewer;

import com.intellij.diff.contents.DocumentContent;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.diff.util.DiffUserDataKeysEx;
import com.intellij.diff.util.DiffUtil;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.command.CommandProcessor;
import com.intellij.openapi.command.UndoConfirmationPolicy;
import com.intellij.openapi.command.undo.DocumentReferenceManager;
import com.intellij.openapi.command.undo.UndoManager;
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
    private final List<Consumer<MergeModel>> modelListeners = new ArrayList<>();

    private @Nullable MergeModel model;
    private boolean disposed;
    private boolean diffStarted;
    private long initialStamp;
    private int editStartLine;
    private int editOldEndLine;

    public StackedMergeViewer(@NotNull MergeContext context, @NotNull TextMergeRequest request) {
        this.context = context;
        this.request = request;
        this.project = context.getProject();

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
        stacked.setSecondComponent(sidePanel(titles.get(1), resultEditor));
        root = stacked;

        cancelAction = resolveAction(MergeResult.CANCEL);
        leftAction = resolveAction(MergeResult.LEFT);
        rightAction = resolveAction(MergeResult.RIGHT);
        applyAction = resolveAction(MergeResult.RESOLVED);
        applyAction.setEnabled(false); // until the diff is computed, like the native viewer

        Disposer.register(this, () -> {
            com.intellij.openapi.editor.EditorFactory factory = com.intellij.openapi.editor.EditorFactory.getInstance();
            factory.releaseEditor(leftEditor);
            factory.releaseEditor(rightEditor);
            factory.releaseEditor(resultEditor);
        });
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
        editor.getSettings().setLineMarkerAreaShown(true);
        return editor;
    }

    private static @NotNull JComponent sidePanel(@NotNull String title, @NotNull EditorEx editor) {
        JPanel panel = new JPanel(new BorderLayout());
        JBLabel label = new JBLabel(title);
        label.setBorder(JBUI.Borders.empty(2, 6));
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
        components.closeHandler = () -> confirmExit(true);
        startInitialDiff();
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
        Disposer.dispose(this);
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

    public boolean isContentModified() {
        return resultDocument.getModificationStamp() != initialStamp;
    }

    // ---- diff and model ---------------------------------------------------------------------------------

    private void startInitialDiff() {
        if (diffStarted) return;
        diffStarted = true;
        String base = baseContent.getDocument().getText();
        setInitialResult(base);
        initialStamp = resultDocument.getModificationStamp();

        String left = leftContent.getDocument().getText();
        String right = rightContent.getDocument().getText();
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<RawFragment> fragments;
            try {
                fragments = ThreeWayDiffer.compute(left, base, right, diffIndicator);
            }
            catch (ProcessCanceledException e) {
                return;
            }
            catch (Throwable t) {
                ApplicationManager.getApplication().invokeLater(() -> diffFailed(t), ModalityState.any());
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
        CommandProcessor.getInstance().executeCommand(project, () -> ApplicationManager.getApplication().runWriteAction(
                () -> resultDocument.setText(base)), MergeLayoutBundle.message("command.init.result"), null,
                                                      UndoConfirmationPolicy.DO_NOT_REQUEST_CONFIRMATION, resultDocument);
        if (project != null) {
            UndoManager.getInstance(project).nonundoableActionPerformed(
                    DocumentReferenceManager.getInstance().create(resultDocument), false);
        }
    }

    private void diffReady(String left, String base, String right, List<RawFragment> fragments) {
        if (disposed) return;
        MergeModel created = new MergeModel(Lines.split(left), Lines.split(base), Lines.split(right), fragments,
                                            new DocumentResultText(project, resultDocument,
                                                                   MergeLayoutBundle.message("command.resolve")));
        resultDocument.addDocumentListener(new ResultTracker(created), this);
        model = created;
        resultEditor.setViewer(false);
        applyAction.setEnabled(true);
        updateStatus();
        for (Consumer<MergeModel> l : List.copyOf(modelListeners)) l.accept(created);
        modelListeners.clear();
    }

    private void diffFailed(Throwable t) {
        if (disposed) return;
        LOG.warn("Could not compute the three-way diff", t);
        resultEditor.setViewer(false);
        applyAction.setEnabled(true);
        MergeLayoutNotifier.notifyFallback(project);
    }

    private void updateStatus() {
        MergeModel m = model;
        statusLabel.setText(m == null ? "" : MergeLayoutBundle.message("status.counts", m.openChangeCount(), m.openConflictCount()));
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
            updateStatus();
        }
    }

    // ---- Apply / Cancel / Accept Left / Accept Right ----------------------------------------------------

    private @NotNull Action resolveAction(@NotNull MergeResult result) {
        return new AbstractAction(caption(result)) {
            @Override
            public void actionPerformed(ActionEvent e) {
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
        if (m == null || (m.openChangeCount() == 0 && m.openConflictCount() == 0)) return true;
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
                .yesNo(actionName, MergeLayoutBundle.message("dialog.discard.message", actionName.toLowerCase()))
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
    @Nullable Project projectForTests() {
        return project;
    }
}
