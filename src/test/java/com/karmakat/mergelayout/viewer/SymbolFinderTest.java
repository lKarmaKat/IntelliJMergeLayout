package com.karmakat.mergelayout.viewer;

import com.intellij.psi.PsiDocumentManager;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

public class SymbolFinderTest extends BasePlatformTestCase {
    private String symbolOnLine(String text, int line) {
        var file = myFixture.configureByText("Demo.java", text);
        var document = PsiDocumentManager.getInstance(getProject()).getDocument(file);
        PsiDocumentManager.getInstance(getProject()).commitAllDocuments();
        return SymbolFinder.symbolAt(getProject(), document, line);
    }

    public void testMethodName() {
        assertEquals("compute", symbolOnLine("class Demo {\n    int compute() {\n        return 1;\n    }\n}\n", 2));
    }

    public void testAnUnnamedDeclarationFallsBackToTheClass() {
        // "short" is a reserved word: the parser cannot name this method
        String name = symbolOnLine("class Demo {\n    public double short(double x) {\n        return x;\n    }\n}\n", 2);
        assertNotNull(name);
        assertFalse("never '<unnamed>': " + name, name.startsWith("<"));
    }
}
