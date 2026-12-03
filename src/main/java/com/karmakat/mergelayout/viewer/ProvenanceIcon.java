package com.karmakat.mergelayout.viewer;

import com.intellij.ui.scale.JBUIScale;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;

import javax.swing.Icon;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** A "»" / "«" glyph drawn in the theme's label colour (neutral, never the "resolved = green" mistake). */
final class ProvenanceIcon implements Icon {
    private final String glyph;

    ProvenanceIcon(String glyph) {
        this.glyph = glyph;
    }

    String glyph() {
        return glyph;
    }

    @Override
    public int getIconWidth() {
        return JBUI.scale(16);
    }

    @Override
    public int getIconHeight() {
        return JBUI.scale(16);
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(UIUtil.getLabelForeground());
            g2.setFont(g2.getFont().deriveFont(Font.BOLD, JBUIScale.scale(13f)));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(glyph, x + (getIconWidth() - fm.stringWidth(glyph)) / 2, y + (getIconHeight() - fm.getHeight()) / 2 + fm.getAscent());
        }
        finally {
            g2.dispose();
        }
    }
}
