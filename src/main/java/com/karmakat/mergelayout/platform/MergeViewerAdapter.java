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
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.ui.JBSplitter;
import com.karmakat.mergelayout.ui.MergeLayoutNotifier;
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

/**
 * The only class allowed to touch platform internals (NFR-6): {@code TextMergeViewer},
 * {@code MergeThreesideViewer} and the Swing structure of the native merge viewer.
 * It exposes a stable, internal-free API to the rest of the plugin.
 */
public final class MergeViewerAdapter {
    private static final Logger LOG = Logger.getInstance(MergeViewerAdapter.class);

    /** Test hook: runs after the components were moved, before the layout is committed. */
    private static volatile Runnable failureInjectorForTests;

    private final StackedTextMergeViewer viewer;

    private MergeViewerAdapter(@NotNull StackedTextMergeViewer viewer) {
        this.viewer = viewer;
    }

    /** Builds the native merge viewer; the stacked layout is applied when the viewer is initialised. */
    public static @NotNull MergeViewerAdapter create(@NotNull MergeContext context, @NotNull TextMergeRequest request) {
        return new MergeViewerAdapter(new StackedTextMergeViewer(context, request));
    }

    public @NotNull MergeTool.MergeViewer getViewer() {
        return viewer;
    }

    public @NotNull EditorEx leftEditor() {
        return viewer.getViewer().getEditor(ThreeSide.LEFT);
    }

    public @NotNull EditorEx resultEditor() {
        return viewer.getViewer().getEditor(ThreeSide.BASE);
    }

    public @NotNull EditorEx rightEditor() {
        return viewer.getViewer().getEditor(ThreeSide.RIGHT);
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
    public static void setFailureInjectorForTests(@Nullable Runnable injector) {
        failureInjectorForTests = injector;
    }

    // ---------------------------------------------------------------------------------------------

    private static final class StackedTextMergeViewer extends TextMergeViewer {
        private final TextMergeRequest request;
        private final MergeContext mergeContext;
        private volatile boolean stackedActive;

        StackedTextMergeViewer(@NotNull MergeContext context, @NotNull TextMergeRequest request) {
            super(context, request);
            this.request = request;
            this.mergeContext = context;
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
            StackedThreesideViewer threeside = (StackedThreesideViewer) getViewer();
            LayoutTransaction transaction = null;
            try {
                transaction = new LayoutTransaction(threeside);
                transaction.apply();
                Runnable injector = failureInjectorForTests;
                if (injector != null) injector.run();
                threeside.getComponent().revalidate();
                threeside.setStackedActive(true);
                stackedActive = true;
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Stacked layout applied:\n" + SwingTreeDump.dump(getComponent()));
                }
            }
            catch (ProcessCanceledException e) {
                rollback(transaction);
                throw e;
            }
            catch (RuntimeException | LinkageError e) {
                rollback(transaction);
                LOG.warn("Could not apply the stacked merge layout; keeping the native view", e);
                MergeLayoutNotifier.notifyFallback(mergeContext.getProject());
            }
        }

        private void rollback(@Nullable LayoutTransaction transaction) {
            StackedThreesideViewer threeside = (StackedThreesideViewer) getViewer();
            threeside.setStackedActive(false);
            stackedActive = false;
            if (transaction != null) {
                try {
                    transaction.rollback();
                }
                catch (RuntimeException e) {
                    LOG.error("Could not restore the native merge layout", e);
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
            JBSplitter top = new JBSplitter(false, 0.5f);
            top.setFirstComponent(left);
            top.setSecondComponent(right);
            JBSplitter stacked = new JBSplitter(true, 0.5f);
            stacked.setFirstComponent(top);
            stacked.setSecondComponent(result);
            root = stacked;

            contentPanel.remove(nativeSplitter);
            contentPanel.add(stacked, nativeConstraint != null ? nativeConstraint : BorderLayout.CENTER, nativeSplitterIndex);
            contentPanel.revalidate();
            contentPanel.repaint();
        }

        void rollback() {
            if (root != null) contentPanel.remove(root);
            slots.sort(Comparator.comparingInt(s -> s.index));
            for (Slot s : slots) {
                s.parent.add(s.component, s.index);
            }
            if (nativeSplitter.getParent() != contentPanel) {
                contentPanel.add(nativeSplitter, nativeConstraint != null ? nativeConstraint : BorderLayout.CENTER,
                                 Math.min(nativeSplitterIndex, contentPanel.getComponentCount()));
            }
            contentPanel.revalidate();
            contentPanel.repaint();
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
