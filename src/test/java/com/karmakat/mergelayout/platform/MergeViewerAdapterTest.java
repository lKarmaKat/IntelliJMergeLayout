package com.karmakat.mergelayout.platform;

import com.intellij.diff.DiffManagerEx;
import com.intellij.diff.DiffRequestFactory;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.notification.Notification;
import com.intellij.notification.Notifications;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.ui.JBSplitter;
import com.karmakat.mergelayout.StackedMergeTool;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MergeViewerAdapterTest extends BasePlatformTestCase {
    private final List<MergeViewerAdapter> opened = new ArrayList<>();
    private final List<Notification> notifications = new ArrayList<>();

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        getProject().getMessageBus().connect(getTestRootDisposable()).subscribe(Notifications.TOPIC, new Notifications() {
            @Override
            public void notify(@NotNull Notification notification) {
                notifications.add(notification);
            }
        });
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            MergeViewerAdapter.setFailureInjectorForTests(null);
        }
        finally {
            super.tearDown();
        }
    }

    private MergeContext lastContext;

    /** Opens the merge through {@link StackedMergeTool}; the adapter may be absent after a creation failure. */
    private @NotNull MergeTool.MergeViewer openThroughTool() throws Exception {
        var file = myFixture.configureByText("AidCalculator.java", "a\nb\nc\n").getVirtualFile();
        List<byte[]> contents = List.of(bytes("a\nL\nc\n"), bytes("a\nb\nc\n"), bytes("a\nR\nc\n"));
        TextMergeRequest request = DiffRequestFactory.getInstance()
                .createTextMergeRequest(getProject(), file, contents, "Merge", List.of("Left", "Result", "Right"), r -> {});
        MergeContext context = new MergeContext() {
            @Override public @Nullable Project getProject() { return MergeViewerAdapterTest.this.getProject(); }
            @Override public void finishMerge(@NotNull MergeResult result) { }
            @Override public boolean isFocusedInWindow() { return false; }
            @Override public void requestFocusInWindow() { }
        };
        lastContext = context;
        assertTrue(new StackedMergeTool().canShow(context, request));
        MergeTool.MergeViewer viewer = new StackedMergeTool().createComponent(context, request);
        JPanel host = new JPanel(new BorderLayout());
        host.add(viewer.getComponent());
        viewer.init();
        Disposer.register(getTestRootDisposable(), viewer);
        return viewer;
    }

    private @NotNull MergeViewerAdapter openViewer() throws Exception {
        MergeTool.MergeViewer viewer = openThroughTool();
        MergeViewerAdapter adapter = lastContext.getUserData(MergeViewerAdapter.KEY);
        assertNotNull("adapter published in the merge context", adapter);
        assertSame(viewer, adapter.getViewer());
        opened.add(adapter);
        return adapter;
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static @Nullable Container commonAncestor(Component a, Component b) {
        for (Container p = a.getParent(); p != null; p = p.getParent()) {
            if (SwingUtilities.isDescendingFrom(b, p)) return p;
        }
        return null;
    }

    /** Class names only (no sizes), to compare two hierarchies. */
    private static @NotNull String signature(Component c) {
        StringBuilder sb = new StringBuilder(c.getClass().getName());
        if (c instanceof Container container) {
            sb.append('{');
            for (Component child : container.getComponents()) sb.append(signature(child)).append(',');
            sb.append('}');
        }
        return sb.toString();
    }

    public void testStackedToolIsOfferedBeforeTheNativeTextTool() {
        List<MergeTool> tools = DiffManagerEx.getInstance().getMergeTools();
        int stacked = -1;
        int nativeText = -1;
        for (int i = 0; i < tools.size(); i++) {
            if (tools.get(i) instanceof StackedMergeTool) stacked = i;
            if (tools.get(i).getClass().getSimpleName().equals("TextMergeTool")) nativeText = i;
        }
        assertTrue("stacked tool registered: " + tools, stacked >= 0);
        assertTrue("native text tool found: " + tools, nativeText >= 0);
        assertTrue("stacked before native: " + tools, stacked < nativeText);
    }

    public void testStackedLayoutIsApplied() throws Exception {
        MergeViewerAdapter a = openViewer();
        assertTrue(a.isStackedLayoutActive());
        assertTrue(notifications.isEmpty());

        JComponent left = a.leftEditor().getComponent();
        JComponent right = a.rightEditor().getComponent();
        JComponent result = a.resultEditor().getComponent();

        Container leftRight = commonAncestor(left, right);
        assertTrue("Left and Right share a horizontal splitter", leftRight instanceof JBSplitter
                && !((JBSplitter) leftRight).isVertical());
        Container all = commonAncestor(leftRight, result);
        assertTrue("Result sits below in a vertical splitter", all instanceof JBSplitter
                && ((JBSplitter) all).isVertical());
        assertFalse("sync scroll is off for the stacked layout", a.isNativeSyncScrollEnabledForTests());

        java.nio.file.Files.writeString(java.nio.file.Path.of("build", "spike-S1-hierarchy.txt"), a.dumpHierarchy());
    }

    public void testAdapterApiExposesEditorsPanelsAndConflicts() throws Exception {
        MergeViewerAdapter a = openViewer();
        for (MergeViewerAdapter.MergeSide side : MergeViewerAdapter.MergeSide.values()) {
            JComponent panel = a.panel(side);
            assertTrue("panel of " + side + " contains its editor",
                       SwingUtilities.isDescendingFrom(a.editor(side).getComponent(), panel));
        }
        assertNotSame(a.panel(MergeViewerAdapter.MergeSide.LEFT), a.panel(MergeViewerAdapter.MergeSide.RIGHT));

        List<MergeViewerAdapter.Conflict> conflicts = a.conflicts();
        assertEquals(1, conflicts.size());
        MergeViewerAdapter.Conflict c = conflicts.get(0);
        assertFalse(c.resolved());
        assertEquals(1, c.resultStartLine());
        assertEquals(1, c.leftStartLine());
        assertEquals(1, c.rightStartLine());
    }

    public void testFailureAtAnyStageKeepsTheNativeView() throws Exception {
        String reference = null;
        for (String stage : List.of("before-move", "after-top", "after-swap")) {
            notifications.clear();
            MergeViewerAdapter.setFailureInjectorForTests(s -> {
                if (s.equals(stage)) throw new IllegalStateException("injected at " + stage);
            });
            MergeViewerAdapter a = openViewer();
            assertFalse(stage, a.isStackedLayoutActive());
            assertEquals("one discreet notification (" + stage + ")", 1, notifications.size());
            assertEquals("Merge Layout", notifications.get(0).getGroupId());
            assertTrue("native sync scroll kept (" + stage + ")", a.isNativeSyncScrollEnabledForTests());

            Container splitter = commonAncestor(a.leftEditor().getComponent(), a.rightEditor().getComponent());
            assertNotNull(splitter);
            assertTrue(stage, splitter.getClass().getName().endsWith("ThreeDiffSplitter"));
            assertEquals(stage, -1, a.dumpHierarchy().indexOf("JBSplitter"));

            String signature = signature(a.getViewer().getComponent());
            if (reference == null) reference = signature; // nothing was moved at 'before-move': the native layout
            else assertEquals("rollback after " + stage + " equals the untouched native layout", reference, signature);
        }
    }

    public void testAssertionErrorDuringLayoutFallsBackToo() throws Exception {
        // An Error (not only a RuntimeException) during the layout must also fall back.
        MergeViewerAdapter.setFailureInjectorForTests(s -> {
            if (s.equals("after-top")) throw new AssertionError("injected error");
        });
        MergeViewerAdapter a = openViewer();
        assertFalse(a.isStackedLayoutActive());
        assertEquals(1, notifications.size());
    }

    public void testCreationFailureFallsBackToTheNativeMergeTool() throws Exception {
        MergeViewerAdapter.setFailureInjectorForTests(s -> {
            if (s.equals("create")) throw new LinkageError("injected: internal API changed");
        });
        MergeTool.MergeViewer viewer = openThroughTool();
        assertNotNull(viewer.getComponent());
        assertNull("no adapter published after a creation failure", lastContext.getUserData(MergeViewerAdapter.KEY));
        assertEquals("one discreet notification", 1, notifications.size());
        assertTrue("native viewer is used: " + viewer.getClass(), viewer.getClass().getSimpleName().equals("TextMergeViewer"));
    }
}
