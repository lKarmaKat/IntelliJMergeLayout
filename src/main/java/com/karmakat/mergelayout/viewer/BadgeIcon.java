package com.karmakat.mergelayout.viewer;

import com.intellij.ui.JBColor;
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

/** A small neutral round badge with a number. Neutral on purpose: no conflict red, no "resolved" green. */
final class BadgeIcon implements Icon {
    private final String text;

    BadgeIcon(int number) {
        this.text = Integer.toString(number);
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
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int size = getIconWidth();
            g2.setColor(JBColor.namedColor("Component.borderColor", JBColor.GRAY));
            g2.fillOval(x, y, size, size);
            g2.setColor(UIUtil.getLabelForeground());
            Font font = g2.getFont().deriveFont(Font.BOLD, JBUIScale.scale(10f));
            g2.setFont(font);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, x + (size - fm.stringWidth(text)) / 2, y + (size - fm.getHeight()) / 2 + fm.getAscent());
        }
        finally {
            g2.dispose();
        }
    }
}
