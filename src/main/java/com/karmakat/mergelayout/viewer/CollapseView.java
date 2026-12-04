package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.ex.EditorEx;
import com.karmakat.mergelayout.model.LineRange;
import com.karmakat.mergelayout.model.MergeChange;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * "Collapse unchanged fragments", as in the native merge toolbar: in all three editors the code that is not near a
 * change is folded. Suspended while the targeted mode runs (it folds the top editors itself).
 */
final class CollapseView implements Disposable {
    static final int CONTEXT = 3;

    private final EditorEx left;
    private final EditorEx result;
    private final EditorEx right;
    private final Supplier<List<MergeChange>> changes;
    private final FoldSet folds = new FoldSet();
    private boolean enabled;
    private boolean suspended;

    CollapseView(@NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right, @NotNull Supplier<List<MergeChange>> changes) {
        this.left = left;
        this.result = result;
        this.right = right;
        this.changes = changes;
    }

    void setEnabled(boolean value) {
        enabled = value;
        refresh();
    }

    /** True while another mode owns the folds of the editors. */
    void setSuspended(boolean value) {
        suspended = value;
        refresh();
    }

    boolean isEnabled() {
        return enabled;
    }

    int foldCountForTests() {
        return folds.size();
    }

    /** Folds again from the current changes: the Result lines move when conflicts are resolved. */
    void refresh() {
        folds.clear();
        if (!enabled || suspended) return;
        List<LineRange> l = new ArrayList<>();
        List<LineRange> r = new ArrayList<>();
        List<LineRange> m = new ArrayList<>();
        for (MergeChange c : changes.get()) {
            l.add(c.left());
            r.add(c.right());
            m.add(c.result());
        }
        folds.foldOutside(left, l, CONTEXT);
        folds.foldOutside(right, r, CONTEXT);
        folds.foldOutside(result, m, CONTEXT);
    }

    @Override
    public void dispose() {
        folds.clear();
    }
}
