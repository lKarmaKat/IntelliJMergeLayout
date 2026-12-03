package com.karmakat.mergelayout.platform;

import com.intellij.diff.DiffContext;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeThreesideViewer;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.diff.merge.TextMergeViewer;
import com.intellij.diff.requests.ContentDiffRequest;
import com.intellij.diff.tools.util.SyncScrollSupport;
import com.intellij.diff.util.Range;
import com.intellij.diff.util.Side;
import com.intellij.diff.util.ThreeSide;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.diff.tools.util.side.DiffContentPanel;
import com.intellij.diff.merge.TextMergeChange;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.ui.JBSplitter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.TestOnly;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The only class allowed to touch platform internals (NFR-6): {@code TextMergeViewer},
 * {@code MergeThreesideViewer} and the Swing structure of the native merge viewer.
 * It exposes a stable, internal-free API to the rest of the plugin.
 */
public final class MergeViewerAdapter {
    private static final Logger LOG = Logger.getInstance(MergeViewerAdapter.class);

    /** Where {@link com.karmakat.mergelayout.StackedMergeTool} stores the adapter so the UI layer can find it. */
    public static final Key<MergeViewerAdapter> KEY = Key.create("com.karmakat.mergelayout.MergeViewerAdapter");

    /** The three sides of the merge, without exposing platform types. */
    public enum MergeSide { LEFT, RESULT, RIGHT }

    /** A conflict of the merge, by position in the Result and in each side. Line numbers are 0-based. */
    public record Conflict(int index, boolean resolved, int leftStartLine, int resultStartLine, int resultEndLine,
                           int rightStartLine) {
    }

    /** Called (on the EDT) when the stacked layout could not be applied and the native view was restored. */
    @FunctionalInterface
    public interface FallbackListener {
        void onFallback(@Nullable Project project, @NotNull Throwable cause);
    }

    /**
     * Test seam: called with the stage name ({@code create}, {@code before-move}, {@code after-top}, {@code after-swap})
     * while the layout is applied, so tests can make any stage fail.
     */
    private static volatile Consumer<String> failureInjectorForTests;

    private final StackedTextMergeViewer viewer;

    private MergeViewerAdapter(@NotNull StackedTextMergeViewer viewer) {
        this.viewer = viewer;
    }

    /** Builds the native merge viewer; the stacked layout is applied when the viewer is initialised. */
    public static @NotNull MergeViewerAdapter create(@NotNull MergeContext context,
                                                     @NotNull TextMergeRequest request,
                                                     @NotNull FallbackListener fallbackListener) {
        checkpoint("create");
        return new MergeViewerAdapter(new StackedTextMergeViewer(context, request, fallbackListener));
    }

    public @NotNull MergeTool.MergeViewer getViewer() {
        return viewer;
    }

    public @NotNull EditorEx editor(@NotNull MergeSide side) {
        return viewer.getViewer().getEditor(toThreeSide(side));
    }

    public @NotNull EditorEx leftEditor() {
        return editor(MergeSide.LEFT);
    }

    public @NotNull EditorEx resultEditor() {
        return editor(MergeSide.RESULT);
    }

    public @NotNull EditorEx rightEditor() {
        return editor(MergeSide.RIGHT);
    }

    /** The panel holding the title, the editor and its margins for the given side (moves with the layout). */
    public @NotNull JComponent panel(@NotNull MergeSide side) {
        Component panel = javax.swing.SwingUtilities.getAncestorOfClass(DiffContentPanel.class, editor(side).getComponent());
        if (panel == null) throw new IllegalStateException("No side panel above the " + side + " editor");
        return (JComponent) panel;
    }

    /**
     * Snapshot of the conflicts (not the plain changes) of the merge, resolved ones included. It can be empty
     * until the first diff computation of the viewer has finished.
     */
    public @NotNull List<Conflict> conflicts() {
        List<Conflict> result = new ArrayList<>();
        for (TextMergeChange change : viewer.getViewer().getAllChanges()) {
            if (!change.isConflict()) continue;
            result.add(new Conflict(change.getIndex(), change.isResolved(),
                                    change.getStartLine(ThreeSide.LEFT),
                                    change.getStartLine(ThreeSide.BASE), change.getEndLine(ThreeSide.BASE),
                                    change.getStartLine(ThreeSide.RIGHT)));
        }
        return result;
    }

    /** True once the stacked layout is in place (false after a fallback). */
    public boolean isStackedLayoutActive() {
        return viewer.stackedActive;
    }

    /** Textual dump of the viewer's Swing hierarchy, for diagnostics. */
    public @NotNull String dumpHierarchy() {
        return SwingTreeDump.dump(viewer.getComponent());
    }

    @TestOnly
    boolean isNativeSyncScrollEnabledForTests() {
        return viewer.getViewer().getSyncScrollSupport().getScrollable12().isSyncScrollEnabled();
    }

    @TestOnly
    public static void setFailureInjectorForTests(@Nullable Consumer<String> injector) {
        failureInjectorForTests = injector;
    }

    private static void checkpoint(@NotNull String stage) {
        Consumer<String> injector = failureInjectorForTests;
        if (injector != null) injector.accept(stage);
    }

    private static @NotNull ThreeSide toThreeSide(@NotNull MergeSide side) {
        return switch (side) {
            case LEFT -> ThreeSide.LEFT;
            case RESULT -> ThreeSide.BASE;
            case RIGHT -> ThreeSide.RIGHT;
        };
    }

    // ---------------------------------------------------------------------------------------------

    private static final class StackedTextMergeViewer extends TextMergeViewer {
        private final MergeContext mergeContext;
        private final FallbackListener fallbackListener;
        private volatile boolean stackedActive;

        StackedTextMergeViewer(@NotNull MergeContext context,
                               @NotNull TextMergeRequest request,
                               @NotNull FallbackListener fallbackListener) {
            super(context, request);
            this.mergeContext = context;
            this.fallbackListener = fallbackListener;
        }

        @Override
        protected @NotNull MergeThreesideViewer loadThreeSideViewer(@NotNull DiffContext context,
                                                                    @NotNull ContentDiffRequest diffRequest,
                                                                    @NotNull MergeContext mergeContext,
                                                                    @NotNull TextMergeRequest mergeRequest,
                                                                    @NotNull TextMergeViewer mergeViewer) {
            return new StackedThreesideViewer(context, diffRequest, mergeContext, mergeRequest, mergeViewer);
        }

        @Override
        public @NotNull MergeTool.ToolbarComponents init() {
            MergeTool.ToolbarComponents components = super.init();
            applyStackedLayoutOrFallBack();
            return components;
        }

        private void applyStackedLayoutOrFallBack() {
            LayoutTransaction transaction = null;
            StackedThreesideViewer threeside = null;
            try {
                threeside = (StackedThreesideViewer) getViewer();
                transaction = new LayoutTransaction(threeside);
                transaction.apply();
                threeside.getComponent().revalidate();
                threeside.setStackedActive(true);
                stackedActive = true;
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Stacked layout applied:\n" + SwingTreeDump.dump(getComponent()));
                }
            }
            catch (ProcessCanceledException | VirtualMachineError e) {
                rollback(threeside, transaction);
                throw e;
            }
            catch (Throwable t) {
                rollback(threeside, transaction);
                LOG.warn("Could not apply the stacked merge layout; keeping the native view", t);
                try {
                    fallbackListener.onFallback(mergeContext.getProject(), t);
                }
                catch (Throwable listenerFailure) {
                    LOG.warn("Fallback listener failed", listenerFailure);
                }
            }
        }

        private void rollback(@Nullable StackedThreesideViewer threeside, @Nullable LayoutTransaction transaction) {
            if (threeside != null) threeside.setStackedActive(false);
            stackedActive = false;
            if (transaction != null) {
                try {
                    transaction.rollback();
                }
                catch (Throwable t) {
                    LOG.error("Could not restore the native merge layout", t);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------

    private static final class StackedThreesideViewer extends MergeThreesideViewer {
        private volatile boolean stackedActive;

        StackedThreesideViewer(@NotNull DiffContext context,
                               @NotNull ContentDiffRequest request,
                               @NotNull MergeContext mergeContext,
                               @NotNull TextMergeRequest mergeRequest,
                               @NotNull TextMergeViewer mergeViewer) {
            super(context, request, mergeContext, mergeRequest, mergeViewer);
        }

        void setStackedActive(boolean active) {
            stackedActive = active;
        }

        @NotNull JComponent contentPanel() {
            return myContentPanel;
        }

        /**
         * Left/Result/Right scroll synchronisation assumes side-by-side columns: it is switched off for this
         * viewer only (not through the global diff setting) once the stacked layout is active.
         */
        @Override
        protected @NotNull SyncScrollSupport.SyncScrollable getSyncScrollable(@NotNull Side side) {
            SyncScrollSupport.SyncScrollable delegate = super.getSyncScrollable(side);
            return new SyncScrollSupport.SyncScrollable() {
                @Override
                public boolean isSyncScrollEnabled() {
                    return !stackedActive && delegate.isSyncScrollEnabled();
                }

                @Override
                public boolean forceSyncVerticalScroll() {
                    return !stackedActive && delegate.forceSyncVerticalScroll();
                }

                @Override
                public int transfer(@NotNull Side baseSide, int line) {
                    return delegate.transfer(baseSide, line);
                }

                @Override
                public @NotNull Range getRange(@NotNull Side baseSide, int line) {
                    return delegate.getRange(baseSide, line);
                }
            };
        }
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Moves the three side panels (editor + title) into a vertical splitter and swaps it for the native
     * three-column splitter. Everything is looked up and validated before the first move; the original
     * parents and indexes are remembered so that {@link #rollback()} restores the native layout.
     */
    private static final class LayoutTransaction {
        private final Container contentPanel;
        private final Component nativeSplitter;
        private final Object nativeConstraint;
        private final int nativeSplitterIndex;
        private final List<Slot> slots = new ArrayList<>();
        private final JComponent left;
        private final JComponent result;
        private final JComponent right;
        private JBSplitter root;

        LayoutTransaction(@NotNull StackedThreesideViewer viewer) {
            contentPanel = viewer.contentPanel();
            Component[] chains = new Component[3];
            Component splitter = null;
            for (ThreeSide side : ThreeSide.values()) {
                Component[] path = pathUnder(contentPanel, viewer.getEditor(side).getComponent());
                if (splitter == null) splitter = path[0];
                else if (splitter != path[0]) throw new IllegalStateException("Side panels do not share one splitter");
                chains[side.getIndex()] = path[1];
            }
            nativeSplitter = splitter;
            for (Component c : chains) {
                if (!(c instanceof JComponent)) throw new IllegalStateException("Unexpected side panel: " + c);
            }
            if (chains[0] == chains[1] || chains[1] == chains[2] || chains[0] == chains[2]) {
                throw new IllegalStateException("Side panels are not distinct");
            }
            left = (JComponent) chains[ThreeSide.LEFT.getIndex()];
            result = (JComponent) chains[ThreeSide.BASE.getIndex()];
            right = (JComponent) chains[ThreeSide.RIGHT.getIndex()];

            nativeSplitterIndex = indexOf(contentPanel, nativeSplitter);
            nativeConstraint = contentPanel.getLayout() instanceof BorderLayout bl
                    ? bl.getConstraints(nativeSplitter) : null;
            for (Component c : chains) {
                Container parent = c.getParent();
                slots.add(new Slot(c, parent, indexOf(parent, c)));
            }
        }

        void apply() {
            checkpoint("before-move");
            JBSplitter top = new JBSplitter(false, 0.5f);
            top.setFirstComponent(left);
            top.setSecondComponent(right);
            checkpoint("after-top");
            JBSplitter stacked = new JBSplitter(true, 0.5f);
            stacked.setFirstComponent(top);
            stacked.setSecondComponent(result);
            root = stacked;

            contentPanel.remove(nativeSplitter);
            contentPanel.add(stacked, nativeConstraint != null ? nativeConstraint : BorderLayout.CENTER, nativeSplitterIndex);
            contentPanel.revalidate();
            contentPanel.repaint();
            checkpoint("after-swap");
        }

        void rollback() {
            try {
                if (root != null) contentPanel.remove(root);
                slots.sort(Comparator.comparingInt(Slot::index));
                for (Slot slot : slots) {
                    try {
                        slot.parent().add(slot.component(), slot.index());
                    }
                    catch (RuntimeException e) {
                        LOG.error("Could not restore " + slot.component().getClass().getName(), e);
                    }
                }
            }
            finally {
                // Whatever happened above, never leave the content panel without its native splitter.
                if (nativeSplitter.getParent() != contentPanel) {
                    contentPanel.add(nativeSplitter, nativeConstraint != null ? nativeConstraint : BorderLayout.CENTER,
                                     Math.min(nativeSplitterIndex, contentPanel.getComponentCount()));
                }
                contentPanel.revalidate();
                contentPanel.repaint();
            }
        }

        /** Returns {child of ancestor on the path, grandchild on the path} from {@code ancestor} down to {@code leaf}. */
        private static Component @NotNull [] pathUnder(@NotNull Container ancestor, @NotNull Component leaf) {
            List<Component> chain = new ArrayList<>();
            for (Component c = leaf; c != null && c != ancestor; c = c.getParent()) {
                chain.add(c);
            }
            if (chain.isEmpty() || chain.get(chain.size() - 1).getParent() != ancestor || chain.size() < 2) {
                throw new IllegalStateException("Editor is not nested in the merge content panel");
            }
            // chain = [leaf, ..., grandchild, child]
            return new Component[]{chain.get(chain.size() - 1), chain.get(chain.size() - 2)};
        }

        private static int indexOf(@NotNull Container parent, @NotNull Component child) {
            int index = Arrays.asList(parent.getComponents()).indexOf(child);
            if (index < 0) throw new IllegalStateException("Component not found in its parent");
            return index;
        }

        private record Slot(Component component, Container parent, int index) {
        }
    }
}
