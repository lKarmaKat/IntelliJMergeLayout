package com.karmakat.mergelayout.platform;

import org.jetbrains.annotations.NotNull;

import java.awt.Component;
import java.awt.Container;

/** Debug helper: textual dump of a Swing hierarchy (S1-4). */
final class SwingTreeDump {
    private SwingTreeDump() {
    }

    static @NotNull String dump(@NotNull Component root) {
        StringBuilder sb = new StringBuilder();
        append(sb, root, 0);
        return sb.toString();
    }

    private static void append(StringBuilder sb, Component c, int depth) {
        sb.append("  ".repeat(depth)).append(c.getClass().getName())
                .append(" [").append(c.getWidth()).append('x').append(c.getHeight()).append(']')
                .append(c.isVisible() ? "" : " (hidden)")
                .append('\n');
        if (c instanceof Container container) {
            for (Component child : container.getComponents()) {
                append(sb, child, depth + 1);
            }
        }
    }
}
