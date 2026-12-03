package com.karmakat.mergelayout.platform;

import com.intellij.diff.DiffRequestFactory;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.ui.JBSplitter;
import com.karmakat.mergelayout.StackedMergeTool;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Container;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class MergeViewerAdapterTest extends BasePlatformTestCase {
    private MergeViewerAdapter adapter;

    @Override
    protected void tearDown() throws Exception {
        try {
            MergeViewerAdapter.setFailureInjectorForTests(null);
            if (adapter != null) Disposer.dispose((Disposable) adapter.getViewer());
        }
        finally {
            super.tearDown();
        }
    }

    private @NotNull MergeViewerAdapter openViewer() throws Exception {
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
        assertTrue(new StackedMergeTool().canShow(context, request));
        adapter = MergeViewerAdapter.create(context, request);
        JPanel host = new JPanel(new java.awt.BorderLayout());
        host.add(adapter.getViewer().getComponent());
        adapter.getViewer().init();
        return adapter;
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static @Nullable Container commonAncestor(Component a, Component b) {
        for (Container p = a.getParent(); p != null; p = p.getParent()) {
            if (SwingUtilitiesHolder.isDescendant(b, p)) return p;
        }
        return null;
    }

    private static final class SwingUtilitiesHolder {
        static boolean isDescendant(Component c, Container ancestor) {
            return javax.swing.SwingUtilities.isDescendingFrom(c, ancestor);
        }
    }

    public void testStackedToolIsOfferedBeforeTheNativeTextTool() {
        List<MergeTool> tools = com.intellij.diff.DiffManagerEx.getInstance().getMergeTools();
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

        JComponent left = a.leftEditor().getComponent();
        JComponent right = a.rightEditor().getComponent();
        JComponent result = a.resultEditor().getComponent();

        Container leftRight = commonAncestor(left, right);
        assertTrue("Left and Right share a horizontal splitter", leftRight instanceof JBSplitter
                && !((JBSplitter) leftRight).isVertical());
        Container all = commonAncestor(leftRight, result);
        assertTrue("Result sits below in a vertical splitter", all instanceof JBSplitter
                && ((JBSplitter) all).isVertical());
        assertTrue(a.dumpHierarchy().contains("JBSplitter"));
        java.nio.file.Files.writeString(java.nio.file.Path.of("build", "spike-S1-hierarchy.txt"), a.dumpHierarchy());
    }

    public void testFailureDuringLayoutKeepsTheNativeView() throws Exception {
        MergeViewerAdapter.setFailureInjectorForTests(() -> { throw new IllegalStateException("injected"); });
        MergeViewerAdapter a = openViewer();
        assertFalse(a.isStackedLayoutActive());

        JComponent left = a.leftEditor().getComponent();
        JComponent right = a.rightEditor().getComponent();
        JComponent result = a.resultEditor().getComponent();
        Container splitter = commonAncestor(left, right);
        assertNotNull(splitter);
        assertFalse("native splitter restored", splitter instanceof JBSplitter);
        assertTrue("native splitter holds all three sides", javax.swing.SwingUtilities.isDescendingFrom(result, splitter));
        assertTrue(splitter.getClass().getName().endsWith("ThreeDiffSplitter"));
        assertEquals("no leftover stacked splitter", -1, a.dumpHierarchy().indexOf("JBSplitter"));
    }
}
