package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.CommandProcessor;
import com.intellij.openapi.command.UndoConfirmationPolicy;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.karmakat.mergelayout.model.Lines;
import com.karmakat.mergelayout.model.ResultText;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * {@link ResultText} on the Result {@link Document}. Line convention of the model: a text has one more
 * line than it has newlines, and consecutive lines are separated by exactly one newline.
 */
public final class DocumentResultText implements ResultText {
    private final Project project;
    private final Document document;
    private final String commandName;

    public DocumentResultText(@Nullable Project project, @NotNull Document document, @NotNull String commandName) {
        this.project = project;
        this.document = document;
        this.commandName = commandName;
    }

    @Override
    public void onUndo(@NotNull Runnable restore) {
        register(restore, null);
    }

    @Override
    public void onRedo(@NotNull Runnable restore) {
        register(null, restore);
    }

    private void register(@Nullable Runnable onUndo, @Nullable Runnable onRedo) {
        var manager = project == null ? com.intellij.openapi.command.undo.UndoManager.getGlobalInstance()
                                      : com.intellij.openapi.command.undo.UndoManager.getInstance(project);
        var reference = com.intellij.openapi.command.undo.DocumentReferenceManager.getInstance().create(document);
        manager.undoableActionPerformed(new com.intellij.openapi.command.undo.BasicUndoableAction(reference) {
            @Override
            public void undo() {
                if (onUndo != null) onUndo.run();
            }

            @Override
            public void redo() {
                if (onRedo != null) onRedo.run();
            }
        });
    }

    @Override
    public void group(@NotNull Runnable operations) {
        // Nested commands join the outer one: the whole batch becomes one undo step.
        com.intellij.openapi.command.CommandProcessor.getInstance().executeCommand(project, operations, commandName, null);
    }

    @Override
    public void replaceLines(int startLine, int endLine, @NotNull List<String> lines) {
        CommandProcessor.getInstance().executeCommand(
                project,
                () -> ApplicationManager.getApplication().runWriteAction(() -> edit(startLine, endLine, lines)),
                commandName, null, UndoConfirmationPolicy.DO_NOT_REQUEST_CONFIRMATION, document);
    }

    /** An empty document reports no line; by the model's convention it has one empty line. */
    private int lineCount() {
        return Math.max(1, document.getLineCount());
    }

    private int lineStart(int line) {
        return document.getTextLength() == 0 ? 0 : document.getLineStartOffset(line);
    }

    private int lineEnd(int line) {
        return document.getTextLength() == 0 ? 0 : document.getLineEndOffset(line);
    }

    private void edit(int s, int e, List<String> lines) {
        int lineCount = lineCount();
        String text = Lines.join(lines);
        if (e > s) {
            int start = lineStart(s);
            int end = lineEnd(e - 1);
            if (!lines.isEmpty()) {
                document.replaceString(start, end, text);
            }
            else if (e < lineCount) {
                document.deleteString(start, lineStart(e)); // the block and its newline
            }
            else if (s > 0) {
                document.deleteString(lineEnd(s - 1), end); // the newline before the block too
            }
            else {
                document.deleteString(0, end); // everything: one empty line remains
            }
        }
        else if (!lines.isEmpty()) {
            if (s < lineCount) {
                document.insertString(lineStart(s), text + "\n");
            }
            else {
                document.insertString(document.getTextLength(), "\n" + text);
            }
        }
    }
}
