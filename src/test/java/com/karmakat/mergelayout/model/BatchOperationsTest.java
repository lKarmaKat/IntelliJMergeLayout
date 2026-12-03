package com.karmakat.mergelayout.model;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BatchOperationsTest {
    private static List<String> l(String... lines) {
        return List.of(lines);
    }

    /** head, conflict, left-only, right-only, same-on-both, conflict(whitespace-like), tail. */
    private static final class Setup {
        final List<String> left = new ArrayList<>();
        final List<String> base = new ArrayList<>();
        final List<String> right = new ArrayList<>();
        final List<RawFragment> fragments = new ArrayList<>();

        void keep(String s) {
            left.add(s);
            base.add(s);
            right.add(s);
        }

        void zone(List<String> lz, List<String> bz, List<String> rz) {
            fragments.add(new RawFragment(add(left, lz), add(base, bz), add(right, rz)));
        }

        private static LineRange add(List<String> target, List<String> lines) {
            int s = target.size();
            target.addAll(lines);
            return new LineRange(s, target.size());
        }

        MergeModel model(RecordingText text) {
            return new MergeModel(left, base, right, fragments, text);
        }
    }

    /** InMemoryResultText that remembers the undo/redo steps registered by the model. */
    private static final class RecordingText implements ResultText {
        final InMemoryResultText inner;
        final List<Runnable> undo = new ArrayList<>();
        final List<Runnable> redo = new ArrayList<>();
        int groups;

        RecordingText(String text) {
            inner = new InMemoryResultText(text);
        }

        @Override
        public void replaceLines(int s, int e, List<String> lines) {
            inner.replaceLines(s, e, lines);
        }

        @Override
        public void group(Runnable operations) {
            groups++;
            operations.run();
        }

        @Override
        public void onUndo(Runnable restore) {
            undo.add(restore);
        }

        @Override
        public void onRedo(Runnable restore) {
            redo.add(restore);
        }
    }

    private static Setup setup() {
        Setup s = new Setup();
        s.keep("head");
        s.zone(l("L1"), l("B1"), l("R1"));            // 0 conflict
        s.keep("m1");
        s.zone(l("L2", "L2b"), l("B2"), l("B2"));     // 1 left only
        s.keep("m2");
        s.zone(l("B3"), l("B3"), l("R3"));            // 2 right only
        s.keep("m3");
        s.zone(l("S4"), l("B4"), l("S4"));            // 3 same on both
        s.keep("m4");
        s.zone(l("L5"), l("B5"), l("R5"));            // 4 conflict the resolver can merge
        s.keep("tail");
        return s;
    }

    private static RecordingText baseText(Setup s) {
        return new RecordingText(Lines.join(s.base));
    }

    @Test
    public void sideVariantsAndAll() {
        Setup s = setup();
        MergeModel m = s.model(baseText(s));
        assertEquals(2, m.applyNonConflicting(Side.LEFT)); // left only + same on both
        assertTrue(m.changes().get(1).isResolved() && m.changes().get(3).isResolved());
        assertFalse(m.changes().get(2).isResolved());
        assertEquals(1, m.applyNonConflicting(null));
        assertEquals(0, m.applyNonConflicting(null));
        assertEquals(2, m.openConflictCount());
    }

    @Test
    public void zonesEditedByTheUserAreSkippedByBatches() {
        Setup s = setup();
        RecordingText text = baseText(s);
        MergeModel m = s.model(text);
        MergeChange leftOnly = m.changes().get(1);
        // the user types inside the open zone (one of its lines is replaced)
        m.onResultLinesReplaced(leftOnly.result().start(), leftOnly.result().start() + 1, 1);
        assertTrue(leftOnly.isEdited());
        assertEquals("the edited zone is left alone", 2, m.applyNonConflicting(null));
        assertFalse(leftOnly.isResolved());
        m.accept(leftOnly, Side.LEFT); // explicit accept still wins, and clears the flag
        assertFalse(leftOnly.isEdited());
    }

    @Test
    public void autoResolveUsesTheResolverOnlyForConflictsItCanMerge() {
        Setup s = setup();
        MergeModel m = s.model(baseText(s));
        m.setConflictResolver((left, base, right) -> left.equals(l("L5")) ? l("MERGED") : null);
        assertEquals(2, m.resolveAutomatically()); // same-on-both + the mergeable conflict
        assertEquals(ChangeState.AUTO_RESOLVED, m.changes().get(4).state());
        assertNull("no side of origin for a merged conflict", m.changes().get(4).provenance());
        assertEquals(ChangeState.OPEN, m.changes().get(0).state());
        assertEquals(1, m.openConflictCount());
    }

    @Test
    public void availabilityQueriesMatchWhatTheOperationsWouldDo() {
        Setup s = setup();
        MergeModel m = s.model(baseText(s));
        assertTrue(m.canResolveAutomatically()); // no resolver yet: the same-on-both change is enough
        m.setConflictResolver((left, base, right) -> left.equals(l("L5")) ? l("MERGED") : null);
        assertTrue(m.canResolveAutomatically());
        assertTrue(m.canApplyNonConflicting(Side.LEFT));
        m.applyNonConflicting(null);
        assertFalse(m.canApplyNonConflicting(null));
        assertTrue("the mergeable conflict is still offered after Apply All", m.canResolveAutomatically());
        m.resolveAutomatically();
        assertFalse(m.canResolveAutomatically());
    }

    @Test
    public void aBatchNotifiesOnceAndRegistersOneUndoStep() {
        Setup s = setup();
        RecordingText text = baseText(s);
        MergeModel m = s.model(text);
        int[] notifications = {0};
        m.addChangeListener(() -> notifications[0]++);
        m.applyNonConflicting(null);
        assertEquals(1, notifications[0]);
        assertEquals(1, text.groups);
        assertEquals(1, text.undo.size());
        assertEquals(1, text.redo.size());
    }

    @Test
    public void undoAndRedoRestoreRangesAndStates() {
        Setup s = setup();
        RecordingText text = baseText(s);
        MergeModel m = s.model(text);
        List<LineRange> before = m.changes().stream().map(MergeChange::result).toList();
        m.accept(m.changes().get(1), Side.LEFT); // grows the Result by one line
        List<LineRange> after = m.changes().stream().map(MergeChange::result).toList();
        assertFalse(before.equals(after));

        // the platform undoes the document, then runs our restore (the model ranges are put back exactly)
        text.undo.get(0).run();
        assertEquals(before, m.changes().stream().map(MergeChange::result).toList());
        assertEquals(ChangeState.OPEN, m.changes().get(1).state());
        assertEquals(5, m.openChangeCount());

        text.redo.get(0).run();
        assertEquals(after, m.changes().stream().map(MergeChange::result).toList());
        assertEquals(ChangeState.APPLIED_LEFT, m.changes().get(1).state());
    }
}
