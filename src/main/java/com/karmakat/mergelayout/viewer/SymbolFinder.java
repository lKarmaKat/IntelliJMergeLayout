package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiNameIdentifierOwner;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Name of the method/class around a Result line, when the file is parsed; null otherwise (the bar then shows the line range). */
final class SymbolFinder {
    private SymbolFinder() {
    }

    private static boolean usable(@Nullable String name) {
        return name != null && !name.isBlank() && !name.startsWith("<");
    }

    static @Nullable String symbolAt(@Nullable Project project, @NotNull Document document, int line) {
        if (project == null || project.isDisposed()) return null;
        try {
            PsiDocumentManager psi = PsiDocumentManager.getInstance(project);
            if (!psi.isCommitted(document)) return null; // never block on a commit: fall back to lines
            PsiFile file = psi.getCachedPsiFile(document);
            if (file == null || document.getLineCount() == 0) return null;
            int offset = document.getLineStartOffset(Math.min(line, document.getLineCount() - 1));
            PsiElement element = file.findElementAt(offset);
            for (PsiElement e = element; e != null && !(e instanceof PsiFile); e = e.getParent()) {
                // a declaration the parser could not name ("<unnamed>", e.g. a reserved word) is skipped: the variable or the class around it is shown
                if (e instanceof PsiNameIdentifierOwner owner && usable(owner.getName())) return owner.getName();
            }
        }
        catch (RuntimeException ex) {
            // PSI is a best effort here
        }
        return null;
    }
}
