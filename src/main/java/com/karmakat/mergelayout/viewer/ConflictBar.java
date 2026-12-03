package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.editor.event.CaretEvent;
import com.intellij.openapi.editor.event.CaretListener;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.JBUI;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.model.MergeChange;
import com.karmakat.mergelayout.model.LineRange;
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
final class ConflictBar extends JPanel implements Disposable {
    private final MergeModel model;
    private final EditorEx left;
    private final EditorEx result;
    private final EditorEx right;
    private final @Nullable Project project;
    private final JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
    private final JButton reset = new FlatButton(MergeLayoutBundle.message("action.reset"));
    private final FlatButton resolvedToggle = new FlatButton(MergeLayoutBundle.message("bar.resolved"));
    private final Runnable removeListener;
    private @Nullable MergeChange selected;
    private @Nullable java.util.function.Consumer<MergeChange> onReveal;
    private String signature = "";
    private final java.util.Map<MergeChange, String> symbols = new java.util.IdentityHashMap<>();

    ConflictBar(@NotNull MergeModel model, @Nullable Project project, @NotNull EditorEx left, @NotNull EditorEx result, @NotNull EditorEx right) {
        super(new BorderLayout());
        this.model = model;
        this.project = project;
        this.left = left;
        this.result = result;
        this.right = right;
        JBScrollPane scroll = new JBScrollPane(chips, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(JBUI.Borders.empty());
        // The mouse wheel scrolls the pastilles sideways (there is no vertical scrolling here); it works over a pastille too.
        scroll.setWheelScrollingEnabled(false);
        scroll.addMouseWheelListener(e -> {
            var bar = scroll.getHorizontalScrollBar();
            int delta = (int) Math.round(e.getPreciseWheelRotation() * JBUI.scale(40));
            if (delta == 0) delta = e.getWheelRotation() < 0 ? -1 : 1;
            bar.setValue(bar.getValue() + delta);
            e.consume();
        });
        add(scroll, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 2));
        resolvedToggle.setIcon(com.intellij.icons.AllIcons.Actions.Show);
        resolvedToggle.setToolTipText(MergeLayoutBundle.message("action.showresolved.description"));
        for (JButton b : List.of(reset, resolvedToggle)) {
            b.getAccessibleContext().setAccessibleName(b.getText());
            buttons.add(b);
        }
        add(buttons, BorderLayout.EAST);
        setBorder(JBUI.Borders.empty(0, 4));
        resolvedToggle.addActionListener(e -> {
            boolean on = !showResolved;
            com.karmakat.mergelayout.settings.MergeLayoutSettings.getInstance().setShowResolved(on);
            setShowResolved(on);
        });
        reset.addActionListener(e -> {
            MergeChange target = resetTarget();
            if (target != null) model.reset(target);
        });
        removeListener = model.addChangeListener(this::rebuild);
        result.getCaretModel().addCaretListener(new CaretListener() {
            @Override
            public void caretPositionChanged(@NotNull CaretEvent event) {
                followCaret(model.changeAtResultLine(event.getNewPosition().line));
                reset.setEnabled(resetTarget() != null);
            }
        }, this);
        // The selected pastille follows the caret and the clicks in Left and Right too: no need to click it first.
        left.getCaretModel().addCaretListener(new CaretListener() {
            @Override
            public void caretPositionChanged(@NotNull CaretEvent event) {
                followCaret(conflictAt(event.getNewPosition().line, Side.LEFT));
            }
        }, this);
        right.getCaretModel().addCaretListener(new CaretListener() {
            @Override
            public void caretPositionChanged(@NotNull CaretEvent event) {
                followCaret(conflictAt(event.getNewPosition().line, Side.RIGHT));
            }
        }, this);
        rebuild();
    }

    @Override
    public void dispose() {
        removeListener.run();
    }

    void setOnReveal(@NotNull java.util.function.Consumer<MergeChange> listener) {
        onReveal = listener;
    }

    @Nullable MergeChange selected() {
        return selected;
    }

    /** The text of the chip of a conflict. */
    @NotNull String chipText(@NotNull MergeChange c) {
        String lines = c.result().displayLines();
        // While the document is not committed the lookup answers null: keep the last known name instead of flickering.
        String found = SymbolFinder.symbolAt(project, result.getDocument(), c.result().start());
        if (found != null) symbols.put(c, found);
        else if (project != null && !symbols.containsKey(c)) rebuildWhenParsed();
        String symbol = symbols.get(c);
        return symbol == null
               ? MergeLayoutBundle.message("bar.chip.plain", c.conflictNumber(), lines)
               : MergeLayoutBundle.message("bar.chip.symbol", c.conflictNumber(), symbol, lines);
    }

    /** The pastille style setting changed: redraw the pastilles. */
    void restyle() {
        signature = "";
        rebuild();
    }

    private boolean rebuildScheduled;

    /** The PSI is not committed yet: show the names as soon as it is, instead of on the next click. */
    private void rebuildWhenParsed() {
        if (rebuildScheduled || project == null || project.isDisposed()) return;
        if (com.intellij.psi.PsiDocumentManager.getInstance(project).isCommitted(result.getDocument())) return; // nothing to wait for
        rebuildScheduled = true;
        com.intellij.psi.PsiDocumentManager.getInstance(project).performLaterWhenAllCommitted(() -> {
            rebuildScheduled = false;
            if (!project.isDisposed()) rebuild();
        });
    }

    void select(@Nullable MergeChange change, boolean reveal) {
        selected = change;
        rebuild();
        if (change != null && reveal) {
            NavigationActions.show(change, left, result, right);
            if (onReveal != null) onReveal.accept(change);
        }
    }

    private @Nullable MergeChange conflictAt(int line, @NotNull Side side) {
        for (MergeChange c : model.changes()) {
            if (!c.isConflict()) continue;
            LineRange r = side == Side.LEFT ? c.left() : c.right();
            if (line >= r.start() && line < Math.max(r.end(), r.start() + 1)) return c;
        }
        return null;
    }

    private void followCaret(@Nullable MergeChange change) {
        if (change == null || !change.isConflict() || change == selected) return;
        if (!showResolved && change.isResolved()) return; // no pastille for it
        selected = change;
        rebuild();
    }

    private boolean showResolved;

    /** Whether resolved conflicts stay in the bar (dimmed, with a green dot) so that they can be selected and reset. */
    void setShowResolved(boolean value) {
        if (showResolved == value) return;
        showResolved = value;
        resolvedToggle.setOn(value);
        signature = "";
        rebuild();
    }

    /** The first pastille after {@code old} (by position), else the first one: where the selection goes when its pastille leaves. */
    private static @Nullable MergeChange nextAfter(@Nullable MergeChange old, @NotNull List<MergeChange> shown) {
        if (shown.isEmpty()) return null;
        if (old != null) {
            for (MergeChange c : shown) if (c.index() > old.index() && !c.isResolved()) return c;
        }
        for (MergeChange c : shown) if (!c.isResolved()) return c;
        return shown.get(0);
    }

    private @Nullable MergeChange resetTarget() {
        if (selected != null) return selected;
        return model.changeAtResultLine(result.getCaretModel().getLogicalPosition().line);
    }

    private void rebuild() {
        List<MergeChange> open = new java.util.ArrayList<>();
        for (MergeChange c : model.changes()) {
            if (c.isConflict() && (showResolved || !c.isResolved())) open.add(c);
        }
        if (selected == null || !open.contains(selected)) selected = nextAfter(selected, open);
        // Rebuild the chips only when what they show changed: typing in the Result must not recreate buttons (focus, cost).
        StringBuilder sig = new StringBuilder();
        List<String> texts = new java.util.ArrayList<>();
        for (MergeChange c : open) {
            String text = chipText(c);
            texts.add(text);
            sig.append(text).append(c.isResolved() ? 'R' : 'o').append(c == selected ? '*' : '|'); // resolved state changes the look
        }
        if (!sig.toString().equals(signature)) {
            signature = sig.toString();
            chips.removeAll();
            for (int i = 0; i < open.size(); i++) {
                MergeChange c = open.get(i);
                JToggleButton chip = new Chip(texts.get(i), c, c == selected);
                chip.getAccessibleContext().setAccessibleName(MergeLayoutBundle.message("bar.chip.accessible", texts.get(i)));
                chip.addActionListener(e -> select(c, true));
                chips.add(chip);
            }
            chips.revalidate();
            chips.repaint();
        }
        reset.setEnabled(resetTarget() != null);
    }

    /** The method name of a conflict, when known. */
    private @Nullable String symbolOf(@NotNull MergeChange c) {
        return symbols.get(c);
    }

    /**
     * A conflict pastille: round number, then (depending on the style) the method name, then a small tinted pill with a
     * "lines" icon and the first line. Painted here so the colours follow the theme. The text of the button is the plain
     * description (accessibility, tests).
     */
    private final class Chip extends JToggleButton {
        private final int number;
        private final @Nullable String shownName;
        private final String line;
        final boolean done;

        Chip(String description, MergeChange c, boolean selected) {
            super(description, selected);
            var settings = com.karmakat.mergelayout.settings.MergeLayoutSettings.getInstance();
            var style = settings.getChipStyle();
            String name = symbolOf(c);
            number = c.conflictNumber();
            done = c.isResolved();
            line = Integer.toString(c.result().start() + 1);
            if (name == null || style == com.karmakat.mergelayout.settings.MergeLayoutSettings.ChipStyle.NUMBER_ONLY) shownName = null;
            else if (style == com.karmakat.mergelayout.settings.MergeLayoutSettings.ChipStyle.TRUNCATED_NAME && name.length() > settings.getChipNameLength()) {
                shownName = name.substring(0, settings.getChipNameLength() - 1) + "\u2026";
            }
            else shownName = name;
            // the hover shows the method name only: the number and the line are already on the pastille
            if (name != null) {
                // quick tooltip: the default delay of the IDE for a plain tooltip feels very long on a small target
                new com.intellij.ide.HelpTooltip().setTitle(name).setInitialDelay(150).setHideDelay(0).installOn(this);
            }
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
        }

        private java.awt.Font small() {
            return getFont().deriveFont(Math.max(9f, getFont().getSize2D() - 2f));
        }

        @Override
        public java.awt.Dimension getPreferredSize() {
            var fm = getFontMetrics(getFont());
            var sm = getFontMetrics(small().deriveFont(java.awt.Font.BOLD));
            int w = JBUI.scale(4) + badgeSize() + JBUI.scale(6);
            if (shownName != null) w += fm.stringWidth(shownName) + JBUI.scale(6);
            w += pillWidth(sm) + JBUI.scale(5);
            return new java.awt.Dimension(w, JBUI.scale(26));
        }

        private int badgeSize() {
            return JBUI.scale(18);
        }

        private int pillWidth(java.awt.FontMetrics sm) {
            return JBUI.scale(5) + JBUI.scale(11) + JBUI.scale(3) + sm.stringWidth(line) + JBUI.scale(7);
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            try {
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int h = getHeight();
                int arc = h - 1;
                if (done && !isSelected()) g2.setComposite(java.awt.AlphaComposite.SrcOver.derive(0.6f)); // resolved: dimmed
                java.awt.Color accent = com.intellij.util.ui.JBUI.CurrentTheme.Focus.focusColor();
                java.awt.Color fg = com.intellij.util.ui.UIUtil.getLabelForeground();
                boolean sel = isSelected();
                if (sel) g2.setColor(com.intellij.ui.ColorUtil.withAlpha(accent, 0.22));
                else if (getModel().isRollover()) g2.setColor(com.intellij.util.ui.JBUI.CurrentTheme.ActionButton.hoverBackground());
                boolean filled = sel || getModel().isRollover();
                if (filled) g2.fillRoundRect(0, 0, getWidth() - 1, h - 1, arc, arc);
                g2.setColor(sel ? accent : com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY));
                g2.drawRoundRect(0, 0, getWidth() - 1, h - 1, arc, arc);

                int x = JBUI.scale(4);
                int b = badgeSize();
                g2.setColor(sel ? accent : com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY));
                g2.fillOval(x, (h - b) / 2, b, b);
                g2.setFont(getFont().deriveFont(java.awt.Font.BOLD, Math.max(9f, getFont().getSize2D() - 2f)));
                var bfm = g2.getFontMetrics();
                String n = Integer.toString(number);
                g2.setColor(sel ? com.intellij.ui.JBColor.WHITE : fg);
                g2.drawString(n, x + (b - bfm.stringWidth(n)) / 2, (h - bfm.getHeight()) / 2 + bfm.getAscent());
                if (done) {
                    // small green dot on the corner of the number (the only green in the plugin: "resolved")
                    java.awt.Composite dimmed = g2.getComposite();
                    g2.setComposite(java.awt.AlphaComposite.SrcOver);
                    int d = JBUI.scale(8);
                    int dx = x + b - d + JBUI.scale(3);
                    int dy = (h - b) / 2 + b - d + JBUI.scale(3);
                    java.awt.Color ring = getParent() != null ? getParent().getBackground() : com.intellij.util.ui.UIUtil.getPanelBackground();
                    g2.setColor(ring);
                    g2.fillOval(dx - 1, dy - 1, d + 2, d + 2);
                    g2.setColor(new com.intellij.ui.JBColor(0x369650, 0x5FB865));
                    g2.fillOval(dx, dy, d, d);
                    g2.setComposite(dimmed);
                }
                x += b + JBUI.scale(6);

                g2.setFont(getFont());
                var fm = g2.getFontMetrics();
                if (shownName != null) {
                    g2.setColor(fg);
                    g2.drawString(shownName, x, (h - fm.getHeight()) / 2 + fm.getAscent());
                    x += fm.stringWidth(shownName) + JBUI.scale(6);
                }

                var sm = getFontMetrics(small().deriveFont(java.awt.Font.BOLD));
                int pw = pillWidth(sm);
                int ph = JBUI.scale(18);
                int py = (h - ph) / 2;
                g2.setColor(sel ? accent : com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY)); // same colours as the number
                g2.fillRoundRect(x, py, pw, ph, ph, ph);
                // the "lines" icon: three short strokes
                g2.setColor(sel ? com.intellij.ui.JBColor.WHITE : fg);
                g2.setStroke(new java.awt.BasicStroke(com.intellij.ui.scale.JBUIScale.scale(1.3f), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                int ix = x + JBUI.scale(5);
                int iy = h / 2 - JBUI.scale(3);
                g2.drawLine(ix, iy, ix + JBUI.scale(10), iy);
                g2.drawLine(ix, iy + JBUI.scale(3), ix + JBUI.scale(10), iy + JBUI.scale(3));
                g2.drawLine(ix, iy + JBUI.scale(6), ix + JBUI.scale(6), iy + JBUI.scale(6));
                g2.setFont(small().deriveFont(java.awt.Font.BOLD));
                var sfm = g2.getFontMetrics();
                g2.drawString(line, ix + JBUI.scale(14), (h - sfm.getHeight()) / 2 + sfm.getAscent());
            }
            finally {
                g2.dispose();
            }
        }
    }

    /** Flat button with the same hover and pressed feedback as the toolbar buttons. */
    private static final class FlatButton extends JButton {
        private boolean hovered;
        private boolean on;

        void setOn(boolean value) {
            on = value;
            repaint();
        }

        FlatButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setOpaque(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setBorder(JBUI.Borders.empty(3, 10));
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            if (!on) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                try {
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(com.intellij.ui.JBColor.namedColor("Component.borderColor", com.intellij.ui.JBColor.GRAY));
                    int arc = JBUI.scale(6);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                } finally {
                    g2.dispose();
                }
            }
            if (on) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                try {
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    java.awt.Color accent = com.intellij.util.ui.JBUI.CurrentTheme.Focus.focusColor();
                    int arc = JBUI.scale(6);
                    g2.setColor(com.intellij.ui.ColorUtil.withAlpha(accent, 0.22));
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                    g2.setColor(accent);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                } finally {
                    g2.dispose();
                }
            }
            if (isEnabled() && (hovered || getModel().isPressed())) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                try {
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(getModel().isPressed()
                                ? com.intellij.util.ui.JBUI.CurrentTheme.ActionButton.pressedBackground()
                                : com.intellij.util.ui.JBUI.CurrentTheme.ActionButton.hoverBackground());
                    int arc = JBUI.scale(6);
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
                } finally {
                    g2.dispose();
                }
            }
            super.paintComponent(g);
        }
    }

    boolean isChipResolvedForTests(int index) {
        return ((Chip) chips.getComponent(index)).done;
    }

    @NotNull JButton resolvedToggleForTests() {
        return resolvedToggle;
    }

    @NotNull JButton resetForTests() {
        return reset;
    }

    @NotNull JComponent chipsForTests() {
        return chips;
    }

}
