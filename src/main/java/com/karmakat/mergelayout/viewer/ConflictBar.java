package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.JBUI;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.MergeModel;
import com.karmakat.mergelayout.model.Side;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.ScrollPaneConstants;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;

/**
 * One chip per open conflict (number, symbol or line range, lines), plus Accept Left / Accept Right / Reset for the
 * selected one (FR-6). Real buttons with accessible names (NFR-7). A resolved conflict leaves the bar (FR-13).
 */
final class ConflictBar extends JPanel {
    private final MergeModel model;
    private final EditorEx left;
    private final EditorEx result;
    private final EditorEx right;
    private final @Nullable Project project;
    private final JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
    private final JButton acceptLeft = new JButton(MergeLayoutBundle.message("action.accept.left"));
    private final JButton acceptRight = new JButton(MergeLayoutBundle.message("action.accept.right"));
    private final JButton reset = new JButton(MergeLayoutBundle.message("action.reset"));
    private @Nullable MergeChange selected;

    ConflictBar(@NotNull MergeModel model, @Nullable Project project, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right) {
        super(new BorderLayout());
        this.model = model;
        this.project = project;
        this.left = left;
        this.result = result;
        this.right = right;
        JBScrollPane scroll = new JBScrollPane(chips, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(JBUI.Borders.empty());
        add(scroll, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 2));
        for (JButton b : List.of(acceptLeft, acceptRight, reset)) {
            b.getAccessibleContext().setAccessibleName(b.getText());
            buttons.add(b);
        }
        add(buttons, BorderLayout.EAST);
        setBorder(JBUI.Borders.empty(0, 4));
        acceptLeft.addActionListener(e -> accept(Side.LEFT));
        acceptRight.addActionListener(e -> accept(Side.RIGHT));
        reset.addActionListener(e -> {
            MergeChange target = resetTarget();
            if (target != null) model.reset(target);
        });
        model.addChangeListener(this::rebuild);
        rebuild();
    }

    @Nullable MergeChange selected() {
        return selected;
    }

    /** The text of the chip of a conflict. */
    @NotNull String chipText(@NotNull MergeChange c) {
        String lines = c.result().displayLines();
        String symbol = SymbolFinder.symbolAt(project, result.getDocument(), c.result().start());
        return symbol == null
               ? MergeLayoutBundle.message("bar.chip.plain", c.conflictNumber(), lines)
               : MergeLayoutBundle.message("bar.chip.symbol", c.conflictNumber(), symbol, lines);
    }

    void select(@Nullable MergeChange change, boolean reveal) {
        selected = change;
        rebuild();
        if (change != null && reveal) NavigationActions.show(change, left, result, right);
    }

    private void accept(@NotNull Side side) {
        MergeChange target = selected;
        if (target == null || target.isResolved()) return;
        model.accept(target, side);
        List<MergeChange> open = model.openConflicts();
        MergeChange next = null;
        for (MergeChange c : open) {
            if (c.index() > target.index()) { next = c; break; }
        }
        if (next == null && !open.isEmpty()) next = open.get(0);
        select(next, next != null);
    }

    private @Nullable MergeChange resetTarget() {
        MergeChange atCaret = model.changeAtResultLine(result.getCaretModel().getLogicalPosition().line);
        return atCaret != null ? atCaret : selected;
    }

    private void rebuild() {
        List<MergeChange> open = model.openConflicts();
        if (selected == null || selected.isResolved()) selected = open.isEmpty() ? null : open.get(0);
        chips.removeAll();
        for (MergeChange c : open) {
            JToggleButton chip = new JToggleButton(chipText(c), c == selected);
            chip.getAccessibleContext().setAccessibleName(chip.getText());
            chip.addActionListener(e -> select(c, true));
            chips.add(chip);
        }
        boolean any = selected != null;
        acceptLeft.setEnabled(any);
        acceptRight.setEnabled(any);
        reset.setEnabled(resetTarget() != null);
        setVisible(true);
        chips.revalidate();
        chips.repaint();
    }

    @NotNull JComponent chipsForTests() {
        return chips;
    }

    @NotNull JButton acceptLeftForTests() {
        return acceptLeft;
    }

    @NotNull JButton acceptRightForTests() {
        return acceptRight;
    }
}
