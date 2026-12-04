package com.karmakat.mergelayout.viewer;

import com.intellij.diff.DiffRequestFactory;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.notification.Notification;
import com.intellij.notification.Notifications;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TestDialog;
import com.intellij.openapi.ui.TestDialogManager;
import com.intellij.openapi.util.Disposer;
import com.intellij.testFramework.PlatformTestUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.ui.JBSplitter;
import com.karmakat.mergelayout.StackedMergeTool;
import com.karmakat.mergelayout.model.ChangeType;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Action;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class StackedMergeViewerTest extends BasePlatformTestCase {
    private final List<MergeResult> finished = new ArrayList<>();
    private final List<Notification> notifications = new ArrayList<>();
    private MergeContext context;
    private MergeTool.ToolbarComponents lastToolbar;
    private Runnable afterCreate = () -> { };
    private java.util.function.Consumer<com.intellij.openapi.editor.Document> beforeCreate = d -> { };

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        getProject().getMessageBus().connect(getTestRootDisposable()).subscribe(Notifications.TOPIC, new Notifications() {
            @Override
            public void notify(@NotNull Notification notification) {
                notifications.add(notification);
            }
        });
        TestDialogManager.setTestDialog(TestDialog.OK);
        MergeLayoutSettings.getInstance().setHighlightMode(MergeLayoutSettings.HighlightMode.BY_LINE); // line colours only, unless a test asks for words
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            StackedMergeTool.setFailureInjectorForTests(null);
            StackedMergeViewer.setDiffFailureInjectorForTests(null);
            TestDialogManager.setTestDialog(TestDialog.DEFAULT);
            MergeLayoutSettings.getInstance().setLayout(MergeLayoutSettings.Layout.STACKED);
            MergeLayoutSettings.getInstance().setTopMode(MergeLayoutSettings.TopMode.FULL_FILE);
            MergeLayoutSettings.getInstance().setShowResolved(false);
            MergeLayoutSettings.getInstance().loadState(new MergeLayoutSettings.State()); // every toolbar choice back to its default
        }
        finally {
            super.tearDown();
        }
    }

    private static String fixture(String name) throws IOException {
        return Files.readString(Path.of("src", "test", "resources", "fixtures", "AidCalculator." + name + ".txt"), StandardCharsets.UTF_8);
    }

    private @NotNull MergeTool.MergeViewer open() throws Exception {
        return open(fixture("left"), fixture("base"), fixture("right"));
    }

    private @NotNull MergeTool.MergeViewer open(String leftText, String baseText, String rightText) throws Exception {
        var file = myFixture.configureByText("AidCalculator.java", baseText).getVirtualFile();
        TextMergeRequest request = DiffRequestFactory.getInstance().createTextMergeRequest(
                getProject(), file,
                List.of(leftText.getBytes(StandardCharsets.UTF_8), baseText.getBytes(StandardCharsets.UTF_8),
                        rightText.getBytes(StandardCharsets.UTF_8)),
                "Merge", List.of("Changes from left", "Result", "Changes from right"), r -> {});
        context = new MergeContext() {
            @Override public @Nullable Project getProject() { return StackedMergeViewerTest.this.getProject(); }
            @Override public void finishMerge(@NotNull MergeResult result) { finished.add(result); }
            @Override public boolean isFocusedInWindow() { return false; }
            @Override public void requestFocusInWindow() { }
        };
        beforeCreate.accept(request.getOutputContent().getDocument());
        StackedMergeTool tool = new StackedMergeTool();
        assertTrue(tool.canShow(context, request));
        MergeTool.MergeViewer viewer = tool.createComponent(context, request);
        JPanel host = new JPanel(new BorderLayout());
        host.add(viewer.getComponent());
        afterCreate.run();
        lastToolbar = viewer.init();
        Disposer.register(getTestRootDisposable(), viewer);
        return viewer;
    }

    private static void waitForModel(StackedMergeViewer viewer) throws InterruptedException {
        long end = System.currentTimeMillis() + 15_000;
        while (viewer.model() == null && System.currentTimeMillis() < end) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
            Thread.sleep(20);
        }
        assertNotNull("model computed", viewer.model());
    }

    private static @Nullable Container commonAncestor(Component a, Component b) {
        for (Container p = a.getParent(); p != null; p = p.getParent()) {
            if (SwingUtilities.isDescendingFrom(b, p)) return p;
        }
        return null;
    }

    public void testLayoutIsStackedWithTitles() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        Container leftRight = commonAncestor(viewer.leftEditor().getComponent(), viewer.rightEditor().getComponent());
        assertTrue(leftRight instanceof JBSplitter && !((JBSplitter) leftRight).isVertical());
        Container all = commonAncestor(leftRight, viewer.resultEditor().getComponent());
        assertTrue(all instanceof JBSplitter && ((JBSplitter) all).isVertical());
        assertSame(all, viewer.getComponent());
        assertTrue(text(viewer.getComponent()).contains("Changes from left"));
        assertTrue(text(viewer.getComponent()).contains("Changes from right"));
    }

    private static String text(Container c) {
        StringBuilder sb = new StringBuilder();
        for (Component child : c.getComponents()) {
            if (child instanceof javax.swing.JLabel l) sb.append(l.getText()).append('|');
            if (child instanceof Container cc) sb.append(text(cc));
        }
        return sb.toString();
    }

    public void testResultStartsAsBaseAndTheModelFindsTheConflicts() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        assertTrue("result read-only until the diff is ready", viewer.resultEditor().isViewer());
        assertFalse("Apply disabled until the diff is ready", viewer.getResolveAction(MergeResult.RESOLVED).isEnabled());
        assertEquals(fixture("base"), viewer.resultEditor().getDocument().getText());
        assertTrue(viewer.leftEditor().isViewer());
        assertTrue(viewer.rightEditor().isViewer());

        waitForModel(viewer);
        MergeModel model = viewer.model();
        assertEquals(5, model.changes().size());
        assertEquals(3, model.openConflictCount());
        assertFalse(viewer.resultEditor().isViewer());
        assertTrue(viewer.getResolveAction(MergeResult.RESOLVED).isEnabled());
        assertFalse(viewer.isContentModified());
    }

    public void testResolvingThroughTheModelEditsTheResultAndMarksItModified() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        MergeChange conflict = model.changes().stream().filter(c -> c.type() == ChangeType.CONFLICT).findFirst().orElseThrow();
        model.accept(conflict, Side.LEFT);
        assertTrue(viewer.resultEditor().getDocument().getText().contains("boolean single"));
        assertTrue(viewer.isContentModified());
        assertEquals(2, model.openConflictCount());

        // typing in the Result keeps the model's ranges in step with the document
        MergeChange next = model.changes().stream().filter(c -> c.type() == ChangeType.CONFLICT && !c.isResolved()).findFirst().orElseThrow();
        int line = next.result().start();
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(getProject(),
                () -> viewer.resultEditor().getDocument().insertString(0, "// header" + BSn() + "// header2" + BSn()));
        assertEquals(line + 2, next.result().start());
    }

    private static String BSn() {
        return String.valueOf((char) 10);
    }

    public void testApplyLeftRightCancelCallFinishMerge() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        for (MergeResult r : MergeResult.values()) {
            viewer.getResolveAction(r).actionPerformed(new ActionEvent(this, 0, "x"));
        }
        assertEquals(List.of(MergeResult.CANCEL, MergeResult.LEFT, MergeResult.RIGHT, MergeResult.RESOLVED),
                     orderedByEnum(finished));
        assertEquals("Apply", viewer.getResolveAction(MergeResult.RESOLVED).getValue(Action.NAME));
        assertEquals("Accept Left", viewer.getResolveAction(MergeResult.LEFT).getValue(Action.NAME));
    }

    private static List<MergeResult> orderedByEnum(List<MergeResult> results) {
        List<MergeResult> copy = new ArrayList<>(results);
        copy.sort(java.util.Comparator.comparingInt(Enum::ordinal));
        return copy;
    }

    public void testDeclinedConfirmationDoesNotFinish() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        TestDialogManager.setTestDialog(TestDialog.NO);
        viewer.getResolveAction(MergeResult.RESOLVED).actionPerformed(new ActionEvent(this, 0, "x")); // 3 conflicts open
        assertTrue(finished.isEmpty());
        TestDialogManager.setTestDialog(TestDialog.OK);
        viewer.getResolveAction(MergeResult.RESOLVED).actionPerformed(new ActionEvent(this, 0, "x"));
        assertEquals(List.of(MergeResult.RESOLVED), finished);
    }

    public void testColumnsSettingLeavesTheNativeTool() throws Exception {
        var file = myFixture.configureByText("A.java", "a").getVirtualFile();
        TextMergeRequest request = DiffRequestFactory.getInstance().createTextMergeRequest(
                getProject(), file, List.of(new byte[0], new byte[0], new byte[0]), "m", List.of("a", "b", "c"), r -> {});
        MergeContext ctx = new MergeContext() {
            @Override public @Nullable Project getProject() { return StackedMergeViewerTest.this.getProject(); }
            @Override public void finishMerge(@NotNull MergeResult result) { }
            @Override public boolean isFocusedInWindow() { return false; }
            @Override public void requestFocusInWindow() { }
        };
        MergeLayoutSettings.getInstance().setLayout(MergeLayoutSettings.Layout.COLUMNS);
        assertTrue("it shows the native viewer, with the layout button, in the Columns layout", new StackedMergeTool().canShow(ctx, request));
        MergeLayoutSettings.getInstance().setLayout(MergeLayoutSettings.Layout.STACKED);
        assertTrue(new StackedMergeTool().canShow(ctx, request));
    }

    public void testCreationFailureFallsBackToTheNativeTool() throws Exception {
        StackedMergeTool.setFailureInjectorForTests(stage -> { throw new LinkageError("injected: internal API changed"); });
        MergeTool.MergeViewer viewer = open();
        assertEquals("TextMergeViewer", viewer.getClass().getSimpleName());
        assertEquals(1, notifications.size());
        assertEquals("Merge Layout", notifications.get(0).getGroupId());
    }

    public void testDisposeReleasesTheEditors() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        var left = viewer.leftEditor();
        var result = viewer.resultEditor();
        viewer.dispose();
        assertTrue(left.isDisposed());
        assertTrue(result.isDisposed());
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long end = System.currentTimeMillis() + 15_000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < end) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
            Thread.sleep(20);
        }
        assertTrue("condition reached", condition.getAsBoolean());
    }

    public void testDiffTooBigLeavesAnEditableResultAndConfirmsApply() throws Exception {
        StackedMergeViewer.setDiffFailureInjectorForTests(stage -> { throw new com.intellij.diff.comparison.DiffTooBigException(); });
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitUntil(() -> !viewer.resultEditor().isViewer());
        assertNull(viewer.model());
        assertTrue(viewer.getResolveAction(MergeResult.RESOLVED).isEnabled());
        assertEquals(1, notifications.size());

        TestDialogManager.setTestDialog(TestDialog.NO);
        viewer.getResolveAction(MergeResult.RESOLVED).actionPerformed(new ActionEvent(this, 0, "x"));
        assertTrue("applying the unprocessed base needs confirmation", finished.isEmpty());
        TestDialogManager.setTestDialog(TestDialog.OK);
        viewer.getResolveAction(MergeResult.RESOLVED).actionPerformed(new ActionEvent(this, 0, "x"));
        assertEquals(List.of(MergeResult.RESOLVED), finished);
    }

    public void testAnyDiffErrorLeavesAnEditableResult() throws Exception {
        StackedMergeViewer.setDiffFailureInjectorForTests(stage -> { throw new IllegalStateException("boom"); });
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitUntil(() -> !viewer.resultEditor().isViewer());
        assertNull(viewer.model());
        assertEquals(1, notifications.size());
    }

    public void testApplyDoesNothingWhileTheDiffIsRunning() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        viewer.getResolveAction(MergeResult.RESOLVED).actionPerformed(new ActionEvent(this, 0, "x")); // e.g. Ctrl+Enter
        assertTrue(finished.isEmpty());
        waitForModel(viewer);
    }

    public void testDisposeWhileTheDiffIsRunning() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        viewer.dispose();
        viewer.dispose(); // the merge window disposes it too: must be harmless
        for (int i = 0; i < 20; i++) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue();
            Thread.sleep(20);
        }
        assertNull(viewer.model());
        assertTrue(notifications.isEmpty());
    }

    public void testReadOnlyResultFallsBackToTheNativeViewer() throws Exception {
        beforeCreate = document -> {
            // The Result must differ from the base so that the viewer has to write to it, then it is made read-only.
            com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(getProject(), () -> document.setText("changed"));
            document.setReadOnly(true);
            // the native viewer would fail on a read-only Result too: lift it once we know which tool was picked
            afterCreate = () -> document.setReadOnly(false);
        };
        MergeTool.MergeViewer viewer = open();
        assertEquals("TextMergeViewer", viewer.getClass().getSimpleName());
        assertEquals(1, notifications.size());
    }

    public void testStatusCounts() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        javax.swing.JLabel status = (javax.swing.JLabel) lastToolbar.statusPanel;
        assertEquals("5 changes. 3 conflicts.", status.getText());
        MergeModel model = viewer.model();
        for (MergeChange c : model.changes()) model.accept(c, Side.LEFT);
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(getProject(),
                () -> viewer.resultEditor().getDocument().insertString(0, "x")); // triggers the status refresh
        assertEquals("All conflicts resolved", status.getText());
    }

    // ---- P3: highlighting, gutter icons, context menu ----

    public void testHighlightersAndIconsFollowTheModel() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        // per open change: 1 zone in Result + (1 zone + 2 icons) per affected side + 3 badges per conflict; 3 conflicts, 1 left-only, 1 right-only
        assertEquals(3 * 10 + 4 + 4, viewer.highlighterCountForTests());

        MergeChange conflict = model.changes().stream().filter(c -> c.type() == ChangeType.CONFLICT).findFirst().orElseThrow();
        model.accept(conflict, Side.LEFT);
        // the taken side loses its marks; the other side keeps zone, accept arrow and badge (3), plus the provenance mark
        assertEquals(38 - 10 + 1 + 3, viewer.highlighterCountForTests());
        model.reset(conflict);
        assertEquals(38, viewer.highlighterCountForTests());
        model.ignore(conflict);
        assertEquals(38 - 10, viewer.highlighterCountForTests());
    }

    public void testContextMenuActionsActOnTheChangeUnderTheCaret() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        MergeChange conflict = model.changes().stream().filter(c -> c.type() == ChangeType.CONFLICT).findFirst().orElseThrow();
        viewer.resultEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(conflict.result().start(), 0));
        var group = ChangeActions.contextMenu(model, viewer.resultEditor(), ChangeActions.Where.RESULT);
        var actions = group.getChildren(com.intellij.openapi.actionSystem.ActionManager.getInstance());
        assertEquals(4, actions.length);
        var acceptRight = (ChangeActions.Op) actions[1];
        var event = com.intellij.testFramework.TestActionEvent.createTestEvent(acceptRight);
        acceptRight.update(event);
        assertTrue(event.getPresentation().isEnabledAndVisible());
        acceptRight.actionPerformed(event);
        assertTrue(conflict.isResolved());
        var reset = (ChangeActions.Op) actions[3];
        var event2 = com.intellij.testFramework.TestActionEvent.createTestEvent(reset);
        reset.update(event2);
        assertTrue("reset offered on a resolved change", event2.getPresentation().isEnabledAndVisible());
        acceptRight.update(event);
        assertFalse("accept hidden once resolved", event.getPresentation().isEnabledAndVisible());
    }

    public void testKindsOfZones() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        for (MergeChange c : viewer.model().changes()) {
            if (c.type() == ChangeType.CONFLICT) {
                assertEquals(com.karmakat.mergelayout.model.ChangeKind.CONFLICT, c.kindOn(Side.LEFT));
                assertTrue(c.affects(Side.LEFT) && c.affects(Side.RIGHT));
            }
            if (c.type() == ChangeType.LEFT_ONLY) {
                assertTrue(c.affects(Side.LEFT));
                assertFalse(c.affects(Side.RIGHT));
            }
            if (c.type() == ChangeType.RIGHT_ONLY) {
                assertTrue(c.affects(Side.RIGHT));
                assertFalse(c.affects(Side.LEFT));
            }
        }
    }

    public void testHighlightersFollowManualResultEdits() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeChange first = viewer.model().changes().get(0);
        int before = first.result().start();
        var doc = viewer.resultEditor().getDocument();
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(getProject(), () -> doc.insertString(0, "// a" + BSn() + "// b" + BSn()));
        assertEquals(before + 2, first.result().start());
        assertEquals(38, viewer.highlighterCountForTests());
        var zone = java.util.Arrays.stream(viewer.resultEditor().getMarkupModel().getAllHighlighters())
                .filter(h -> h.getTargetArea() == com.intellij.openapi.editor.markup.HighlighterTargetArea.LINES_IN_RANGE && h.getStartOffset() != h.getEndOffset())
                .map(h -> doc.getLineNumber(h.getStartOffset())).toList();
        assertTrue("zone redrawn at shifted line", zone.contains(first.result().start()));
    }

    public void testGutterIconClickResolves() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var icon = java.util.Arrays.stream(viewer.leftEditor().getMarkupModel().getAllHighlighters())
                .map(com.intellij.openapi.editor.markup.RangeHighlighter::getGutterIconRenderer).filter(java.util.Objects::nonNull)
                .findFirst().orElseThrow();
        var action = ((com.intellij.openapi.editor.markup.GutterIconRenderer) icon).getClickAction();
        action.actionPerformed(com.intellij.testFramework.TestActionEvent.createTestEvent(action));
        assertEquals(1, viewer.model().changes().stream().filter(MergeChange::isResolved).count());
    }

    public void testToolbarNavigationVisitsOpenChangesInOrder() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var actions = lastToolbar.toolbarActions;
        assertEquals("previous, next, | compare | label + 3 apply, wand | ignore, highlight, collapse, sync, editor gear | Merge Layout", 19, actions.size());
        var previous = actions.get(0);
        var next = actions.get(1);
        var changes = viewer.model().openChanges();
        for (MergeChange c : changes) {
            var e = com.intellij.testFramework.TestActionEvent.createTestEvent(next);
            next.update(e);
            assertTrue(e.getPresentation().isEnabled());
            next.actionPerformed(e);
            assertEquals(c.result().start(), viewer.resultEditor().getCaretModel().getLogicalPosition().line);
        }
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(next);
        next.update(e);
        assertFalse("no change after the last one", e.getPresentation().isEnabled());
        var p = com.intellij.testFramework.TestActionEvent.createTestEvent(previous);
        previous.update(p);
        assertTrue(p.getPresentation().isEnabled());
    }

    public void testConflictBarHasOneChipPerOpenConflictAndAdvancesAfterAccept() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        ConflictBar bar = viewer.conflictBarForTests();
        assertNotNull(bar);
        assertEquals(3, bar.chipsForTests().getComponentCount());
        var conflicts = viewer.model().openConflicts();
        assertSame(conflicts.get(0), bar.selected());
        assertTrue(((javax.swing.JToggleButton) bar.chipsForTests().getComponent(0)).getText().startsWith("1 "));

        viewer.model().accept(conflicts.get(0), Side.LEFT);
        assertTrue(conflicts.get(0).isResolved());
        assertEquals("resolved conflicts leave the bar by default", 2, bar.chipsForTests().getComponentCount());
        assertSame("selection moves to the next open conflict", conflicts.get(1), bar.selected());
        assertEquals("numbers stay stable", 2, conflicts.get(1).conflictNumber());
        assertTrue(((javax.swing.JToggleButton) bar.chipsForTests().getComponent(0)).getText().startsWith("2 "));

        viewer.model().accept(conflicts.get(1), Side.RIGHT);
        viewer.model().accept(conflicts.get(2), Side.RIGHT);
        assertEquals(0, bar.chipsForTests().getComponentCount());
    }

    public void testShowResolvedKeepsThePastilleSelectableAndResetWorks() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        ConflictBar bar = viewer.conflictBarForTests();
        var conflicts = viewer.model().openConflicts();
        bar.resolvedToggleForTests().doClick(); // the "Resolved" button of the bar
        viewer.model().accept(conflicts.get(0), Side.LEFT);
        assertEquals("the resolved one stays", 3, bar.chipsForTests().getComponentCount());
        assertTrue("and its pastille is redrawn as resolved", bar.isChipResolvedForTests(0));
        assertFalse(bar.isChipResolvedForTests(1));
        bar.select(conflicts.get(0), false);
        assertSame(conflicts.get(0), bar.selected());
        bar.resetForTests().doClick();
        assertFalse("reset re-opens a resolved conflict", conflicts.get(0).isResolved());
    }

    public void testSelectedPastilleFollowsTheCaretInAnyEditor() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        ConflictBar bar = viewer.conflictBarForTests();
        var conflicts = viewer.model().openConflicts();
        viewer.leftEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(conflicts.get(2).left().start(), 0));
        assertSame(conflicts.get(2), bar.selected());
        viewer.rightEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(conflicts.get(1).right().start(), 0));
        assertSame(conflicts.get(1), bar.selected());
        viewer.resultEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(conflicts.get(0).result().start(), 0));
        assertSame(conflicts.get(0), bar.selected());
    }

    public void testChipTextUsesTheEnclosingSymbolOrFallsBackToLines() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        ConflictBar bar = viewer.conflictBarForTests();
        MergeChange first = viewer.model().openConflicts().get(0);
        String plainOrSymbol = bar.chipText(first);
        assertTrue(plainOrSymbol, plainOrSymbol.startsWith("1 \u00b7 "));
        assertTrue(plainOrSymbol, plainOrSymbol.endsWith("lines " + first.result().displayLines()));
        com.intellij.psi.PsiDocumentManager.getInstance(getProject()).commitAllDocuments();
        String committed = bar.chipText(first);
        // with a parsed Java file the name of the enclosing method or class is shown
        assertTrue(committed, committed.matches("1 \u00b7 \\w+ \u00b7 lines .*") || committed.matches("1 \u00b7 lines .*"));
    }

    public void testTypingInTheResultDoesNotRecreateTheChips() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        ConflictBar bar = viewer.conflictBarForTests();
        var chip = bar.chipsForTests().getComponent(1);
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(getProject(),
                () -> viewer.resultEditor().getDocument().insertString(0, "x"));
        assertSame("same chip instances while the text they show is unchanged", chip, bar.chipsForTests().getComponent(1));
    }

    public void testListenersAreReleasedOnDispose() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        Disposer.dispose(viewer);
        // must not touch disposed editors: any model change after dispose is harmless
        MergeChange c = model.openChanges().get(0);
        model.ignore(c);
    }

    public void testTargetedModeFoldsEverythingButTheSelectedConflict() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        TargetedView targeted = viewer.targetedViewForTests();
        ConflictBar bar = viewer.conflictBarForTests();
        assertFalse(targeted.isEnabled());
        assertFalse("band hidden in full-file mode", targeted.band().isVisible());
        assertEquals(0, viewer.leftEditor().getFoldingModel().getAllFoldRegions().length);

        targeted.setEnabled(true);
        assertTrue(targeted.band().isVisible());
        assertTrue("left shows only a window", viewer.leftEditor().getFoldingModel().getAllFoldRegions().length > 0);
        assertTrue(viewer.rightEditor().getFoldingModel().getAllFoldRegions().length > 0);
        var second = viewer.model().openConflicts().get(1);
        bar.select(second, true);
        assertSame(second, targeted.shown());
        int line = second.left().start();
        assertFalse("the conflict itself is never folded", viewer.leftEditor().getFoldingModel().isOffsetCollapsed(
                viewer.leftEditor().getDocument().getLineStartOffset(line)));
        assertTrue("the band names the conflict", targeted.band().getComponent(0) instanceof javax.swing.JLabel l && l.getText().startsWith("2 "));

        viewer.model().accept(second, Side.LEFT);
        assertTrue("band stays on the conflict and is greyed once resolved", targeted.shown().isResolved());
        assertTrue(targeted.isBandResolvedForTests());
        assertTrue(((javax.swing.JLabel) targeted.band().getComponent(0)).getText().contains("resolved"));

        targeted.setEnabled(false);
        assertEquals(0, viewer.leftEditor().getFoldingModel().getAllFoldRegions().length);
        assertEquals(0, viewer.rightEditor().getFoldingModel().getAllFoldRegions().length);
        assertFalse(targeted.band().isVisible());
    }

    public void testTargetedModeFromSettingsStartsEnabled() throws Exception {
        MergeLayoutSettings.getInstance().setTopMode(MergeLayoutSettings.TopMode.TARGETED);
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        assertTrue(viewer.targetedViewForTests().isEnabled());
    }

    public void testNavigatingToANonConflictChangeKeepsTheBandOnAConflict() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        TargetedView targeted = viewer.targetedViewForTests();
        targeted.setEnabled(true);
        MergeChange shown = targeted.shown();
        assertNotNull(shown);
        assertTrue(shown.isConflict());
        var plain = viewer.model().openChanges().stream().filter(c -> !c.isConflict()).findFirst().orElseThrow();
        var next = lastToolbar.toolbarActions.get(1);
        viewer.resultEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(Math.max(0, plain.result().start() - 1), 0));
        next.actionPerformed(com.intellij.testFramework.TestActionEvent.createTestEvent(next));
        assertSame("a blue/green change never takes the red band", shown, targeted.shown());
    }

    public void testShowAllKeepsEveryConflictVisibleInTargetedMode() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        TargetedView targeted = viewer.targetedViewForTests();
        targeted.setEnabled(true);
        var doc = viewer.leftEditor().getDocument();
        var folding = viewer.leftEditor().getFoldingModel();
        targeted.setShowAll(true);
        for (MergeChange c : viewer.model().openConflicts()) {
            assertFalse("conflict " + c.conflictNumber() + " stays visible with its number and arrows",
                        folding.isOffsetCollapsed(doc.getLineStartOffset(c.left().start())));
        }
        targeted.setShowAll(false);
        boolean someHidden = viewer.model().openConflicts().stream()
                .anyMatch(c -> folding.isOffsetCollapsed(doc.getLineStartOffset(c.left().start())));
        assertTrue("only the selected conflict stays visible when the scope is narrowed", someHidden);
    }

    public void testTheToggleWritesTheSetting() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) lastToolbar.toolbarActions.get(12);
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(toggle);
        toggle.setSelected(e, true);
        assertEquals(MergeLayoutSettings.TopMode.TARGETED, MergeLayoutSettings.getInstance().getTopMode());
        assertTrue(viewer.targetedViewForTests().isEnabled());
        toggle.setSelected(e, false);
        assertEquals(MergeLayoutSettings.TopMode.FULL_FILE, MergeLayoutSettings.getInstance().getTopMode());
    }

    private static java.util.List<String> glyphsInResultGutter(StackedMergeViewer viewer) {
        return java.util.Arrays.stream(viewer.resultEditor().getMarkupModel().getAllHighlighters())
                .map(com.intellij.openapi.editor.markup.RangeHighlighter::getGutterIconRenderer)
                .filter(r -> r != null && r.getIcon() instanceof ProvenanceIcon)
                .map(r -> ((ProvenanceIcon) r.getIcon()).glyph()).toList();
    }

    public void testProvenanceMarkerFollowsTheResolution() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        assertTrue("no marker before any resolution", glyphsInResultGutter(viewer).isEmpty());
        var conflicts = model.openConflicts();
        model.accept(conflicts.get(0), Side.LEFT);
        model.accept(conflicts.get(1), Side.RIGHT);
        model.ignore(conflicts.get(2));
        var glyphs = glyphsInResultGutter(viewer);
        assertEquals(2, glyphs.size());
        assertEquals(java.util.Set.of("»", "«"), new java.util.HashSet<>(glyphs));
        model.reset(conflicts.get(0));
        assertEquals(java.util.List.of("«"), glyphsInResultGutter(viewer));
        assertNull(conflicts.get(2).provenance());
    }

    public void testApplyNonConflictingSideVariantsAndSingleUndoStep() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        String before = viewer.resultEditor().getDocument().getText();

        assertEquals(1, model.applyNonConflicting(Side.LEFT));
        assertEquals("only the left-only change was taken", 1, model.changes().stream().filter(c -> c.type() == ChangeType.LEFT_ONLY && c.isResolved()).count());
        assertEquals(3, model.openConflictCount());
        assertEquals(1, model.applyNonConflicting(null));
        assertEquals(0, model.applyNonConflicting(null));
        assertEquals("conflicts are never touched", 3, model.openConflictCount());
        assertEquals(0, model.resolveAutomatically());

        // both changes of one batch undo together
        var fileEditor = com.intellij.openapi.fileEditor.impl.text.TextEditorProvider.getInstance().getTextEditor(viewer.resultEditor());
        var undo = com.intellij.openapi.command.undo.UndoManager.getInstance(getProject());
        assertTrue(undo.isUndoAvailable(fileEditor));
    }

    public void testBatchApplyIsOneUndoStep() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        String before = viewer.resultEditor().getDocument().getText();
        assertEquals(2, model.applyNonConflicting(null));
        assertFalse(before.equals(viewer.resultEditor().getDocument().getText()));
        int linesAfter = viewer.resultEditor().getDocument().getLineCount();
        String applied = viewer.resultEditor().getDocument().getText();
        var fileEditor = com.intellij.openapi.fileEditor.impl.text.TextEditorProvider.getInstance().getTextEditor(viewer.resultEditor());
        com.intellij.openapi.command.undo.UndoManager.getInstance(getProject()).undo(fileEditor);
        assertEquals("one undo reverts the whole batch", before, viewer.resultEditor().getDocument().getText());
        // the batch changes the number of lines: redo, then the ranges must still be right (Reset puts the base back)
        com.intellij.openapi.command.undo.UndoManager.getInstance(getProject()).redo(fileEditor);
        assertEquals(applied, viewer.resultEditor().getDocument().getText());
        assertEquals(linesAfter, viewer.resultEditor().getDocument().getLineCount());
        for (var c : model.changes()) {
            if (c.isResolved()) model.reset(c);
        }
        assertEquals("reset after redo restores exactly the base", before, viewer.resultEditor().getDocument().getText());
    }

    public void testWandAndApplyActionsEnabledStateFollowsTheModel() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var all = lastToolbar.toolbarActions.get(6); // after the label and "from the left"
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(all);
        all.update(e);
        assertTrue(e.getPresentation().isEnabled());
        all.actionPerformed(e);
        var e2 = com.intellij.testFramework.TestActionEvent.createTestEvent(all);
        all.update(e2);
        assertFalse("nothing left to apply", e2.getPresentation().isEnabled());
        var wand = lastToolbar.toolbarActions.get(8);
        var e3 = com.intellij.testFramework.TestActionEvent.createTestEvent(wand);
        wand.update(e3);
        // the fixture has no identical-on-both change; the wand is enabled only if the platform resolver can merge a conflict
        assertEquals(viewer.model().canResolveAutomatically(), e3.getPresentation().isEnabled());
    }

    public void testGearMenuLayoutEntryWritesTheSetting() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var button = (com.intellij.openapi.actionSystem.ToggleAction) lastToolbar.toolbarActions.get(18);
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(button);
        assertTrue("pressed in the stacked layout", button.isSelected(e));
        button.setSelected(e, false); // the test host cannot reopen the window: the choice applies to the next merge
        assertEquals(MergeLayoutSettings.Layout.COLUMNS, MergeLayoutSettings.getInstance().getLayout());
        assertFalse(button.isSelected(e));
    }

    public void testUndoRedoKeepTheModelCoherentWithTheDocument() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        MergeModel model = viewer.model();
        var doc = viewer.resultEditor().getDocument();
        String base = doc.getText();
        var conflict = model.openConflicts().get(0);
        var fileEditor = com.intellij.openapi.fileEditor.impl.text.TextEditorProvider.getInstance().getTextEditor(viewer.resultEditor());
        var undo = com.intellij.openapi.command.undo.UndoManager.getInstance(getProject());

        model.accept(conflict, Side.LEFT);
        String accepted = doc.getText();
        assertEquals(2, model.openConflictCount());
        undo.undo(fileEditor);
        assertEquals(base, doc.getText());
        assertFalse("undo re-opens the conflict", conflict.isResolved());
        assertEquals(3, model.openConflictCount());
        assertEquals("status counter follows the undo", 3, model.openConflicts().size());
        assertTrue(viewer.statusTextForTests().contains("3 conflicts"));

        undo.redo(fileEditor);
        assertEquals(accepted, doc.getText());
        assertTrue(conflict.isResolved());
        assertTrue(viewer.statusTextForTests().contains("2 conflicts"));

        // after undo/redo the ranges are right: Reset restores exactly the base
        model.reset(conflict);
        assertEquals(base, doc.getText());
        model.accept(model.openConflicts().get(2), Side.RIGHT);
        undo.undo(fileEditor);
        assertEquals(base, doc.getText());
    }

    public void testStatusCounterIsNeverOneStepBehind() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        viewer.model().accept(viewer.model().openConflicts().get(0), Side.RIGHT);
        assertTrue(viewer.statusTextForTests(), viewer.statusTextForTests().contains("2 conflicts"));
    }

    // ---- P9: performance on a 10,000-line file (NFR-5) ----

    public void testTenThousandLinesOpenAndResolveQuickly() throws Exception {
        String nl = Character.toString((char) 10);
        StringBuilder base = new StringBuilder();
        StringBuilder left = new StringBuilder();
        StringBuilder right = new StringBuilder();
        for (int i = 0; i < 10_000; i++) {
            String line = "int value" + i + " = " + i + ";";
            base.append(line).append(nl);
            // 50 conflicts (both sides change the same line), 50 left-only and 50 right-only changes
            left.append(i % 200 == 0 || i % 200 == 70 ? "// left " + line : line).append(nl);
            right.append(i % 200 == 0 || i % 200 == 140 ? "// right " + line : line).append(nl);
        }
        long start = System.nanoTime();
        StackedMergeViewer viewer = (StackedMergeViewer) open(left.toString(), base.toString(), right.toString());
        long created = System.nanoTime();
        waitForModel(viewer);
        long ready = System.nanoTime();
        MergeModel model = viewer.model();
        assertEquals(50, model.openConflictCount());
        assertEquals(150, model.openChangeCount());

        long beforeOps = System.nanoTime();
        model.accept(model.openConflicts().get(10), Side.LEFT);
        long oneAccept = System.nanoTime();
        model.applyNonConflicting(null);
        long batch = System.nanoTime();

        long constructionMs = (created - start) / 1_000_000;
        long diffMs = (ready - created) / 1_000_000;
        long acceptMs = (oneAccept - beforeOps) / 1_000_000;
        long batchMs = (batch - oneAccept) / 1_000_000;
        System.out.println("P9 perf: construction=" + constructionMs + "ms diff+model+decorate=" + diffMs
                           + "ms accept=" + acceptMs + "ms batch(100)=" + batchMs + "ms");
        assertTrue("opening the viewer must not block: " + constructionMs + "ms", constructionMs < 5_000);
        assertTrue("diff and model: " + diffMs + "ms", diffMs < 15_000);
        assertTrue("one accept: " + acceptMs + "ms", acceptMs < 2_000);
        assertTrue("batch of 100 changes: " + batchMs + "ms", batchMs < 10_000);
    }

    public void testDecorationsAreRedrawnWhenTheColourSchemeChanges() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        int before = viewer.refreshCountForTests();
        int highlighters = viewer.highlighterCountForTests();
        com.intellij.openapi.application.ApplicationManager.getApplication().getMessageBus()
                .syncPublisher(com.intellij.openapi.editor.colors.EditorColorsManager.TOPIC)
                .globalSchemeChange(com.intellij.openapi.editor.colors.EditorColorsManager.getInstance().getGlobalScheme());
        assertTrue("redrawn after a scheme change", viewer.refreshCountForTests() > before);
        assertEquals(highlighters, viewer.highlighterCountForTests());
    }

    private com.intellij.openapi.actionSystem.AnAction[] choices(int toolbarIndex) {
        var menu = (BatchActions.MenuButton) lastToolbar.toolbarActions.get(toolbarIndex);
        return menu.content().getChildren(com.intellij.openapi.actionSystem.ActionManager.getInstance());
    }

    private static void choose(com.intellij.openapi.actionSystem.AnAction action) {
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) action;
        toggle.setSelected(com.intellij.testFramework.TestActionEvent.createTestEvent(toggle), true);
    }

    public void testCompareMenuListsTheSixPairs() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var compare = (com.intellij.openapi.actionSystem.DefaultActionGroup) lastToolbar.toolbarActions.get(3);
        assertEquals(6, compare.getChildren(com.intellij.openapi.actionSystem.ActionManager.getInstance()).length);
    }

    public void testSyncScrollToggleWritesTheSetting() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) lastToolbar.toolbarActions.get(14);
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(toggle);
        assertTrue("on by default", toggle.isSelected(e));
        toggle.setSelected(e, false);
        assertFalse(MergeLayoutSettings.getInstance().isSyncScroll());
        toggle.setSelected(e, true);
        assertTrue(MergeLayoutSettings.getInstance().isSyncScroll());
    }

    public void testEditorSettingsMenuReachesTheThreeEditors() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var gear = (com.intellij.openapi.actionSystem.DefaultActionGroup) lastToolbar.toolbarActions.get(15);
        var whitespaces = (com.intellij.openapi.actionSystem.ToggleAction) gear.getChildren(com.intellij.openapi.actionSystem.ActionManager.getInstance())[0];
        whitespaces.setSelected(com.intellij.testFramework.TestActionEvent.createTestEvent(whitespaces), true);
        for (var editor : List.of(viewer.leftEditor(), viewer.resultEditor(), viewer.rightEditor())) {
            assertTrue(editor.getSettings().isWhitespacesShown());
        }
    }

    public void testHighlightWordsAddsInnerMarksOnlyInWordMode() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var modes = choices(11); // by line, by word
        choose(modes[0]);
        int byLine = viewer.highlighterCountForTests();
        choose(modes[1]);
        int byWord = viewer.highlighterCountForTests();
        assertTrue("word marks come on top of the line colours (" + byLine + " -> " + byWord + ")", byWord > byLine);
        choose(modes[0]);
        assertEquals(byLine, viewer.highlighterCountForTests());
    }

    public void testIgnoringWhitespacesComputesTheDiffAgain() throws Exception {
        String base = "class A {\n  int x = 1;\n}\n";
        StackedMergeViewer viewer = (StackedMergeViewer) open("class A {\n  int x  =  1;\n}\n", base, base);
        waitForModel(viewer);
        assertEquals("a whitespace-only change is a change by default", 1, viewer.model().changes().size());
        choose(choices(10)[2]); // ignore whitespaces
        waitForModel(viewer);
        assertEquals("nothing differs once whitespaces are ignored", 0, viewer.model().changes().size());
        choose(choices(10)[0]);
        waitForModel(viewer);
        assertEquals(1, viewer.model().changes().size());
    }

    public void testTargetedToggleShowsTheConflictSelectedInThePaneNotTheLastNavigatedOne() throws Exception {
        StackedMergeViewer viewer = (StackedMergeViewer) open();
        waitForModel(viewer);
        var conflicts = viewer.model().openConflicts();
        // the user clicks in Left, inside the last conflict; the bar follows
        viewer.leftEditor().getCaretModel().moveToLogicalPosition(new com.intellij.openapi.editor.LogicalPosition(conflicts.get(2).left().start(), 0));
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) lastToolbar.toolbarActions.get(12);
        toggle.setSelected(com.intellij.testFramework.TestActionEvent.createTestEvent(toggle), true);
        assertSame(conflicts.get(2), viewer.targetedViewForTests().shown());
    }

    public void testCollapseToggleFoldsTheCodeFarFromAnyChange() throws Exception {
        StringBuilder base = new StringBuilder();
        for (int i = 1; i <= 60; i++) base.append("line").append(i).append("\n");
        String left = base.toString().replace("line5\n", "line5 left\n");
        String right = base.toString().replace("line55\n", "line55 right\n");
        StackedMergeViewer viewer = (StackedMergeViewer) open(left, base.toString(), right);
        waitForModel(viewer);
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) lastToolbar.toolbarActions.get(13);
        var e = com.intellij.testFramework.TestActionEvent.createTestEvent(toggle);
        assertEquals("nothing folded before", 0, viewer.collapseViewForTests().foldCountForTests());
        toggle.setSelected(e, true);
        assertTrue("the lines between the two changes are folded away", viewer.collapseViewForTests().foldCountForTests() > 0);
        assertTrue(viewer.leftEditor().getFoldingModel().isOffsetCollapsed(viewer.leftEditor().getDocument().getLineStartOffset(30)));
        toggle.setSelected(e, false);
        assertEquals(0, viewer.collapseViewForTests().foldCountForTests());
    }

    public void testColumnsLayoutShowsTheNativeViewerWithOurLayoutButton() throws Exception {
        MergeLayoutSettings.getInstance().setLayout(MergeLayoutSettings.Layout.COLUMNS);
        MergeTool.MergeViewer viewer = open();
        assertEquals("NativeColumnsViewer", viewer.getClass().getSimpleName());
        var last = lastToolbar.toolbarActions.get(lastToolbar.toolbarActions.size() - 1);
        assertTrue("the same button as in our viewer", last instanceof com.karmakat.mergelayout.ui.LayoutSwitch);
        var toggle = (com.intellij.openapi.actionSystem.ToggleAction) last;
        assertFalse("not pressed: the layout is not stacked", toggle.isSelected(com.intellij.testFramework.TestActionEvent.createTestEvent(toggle)));
    }
}
