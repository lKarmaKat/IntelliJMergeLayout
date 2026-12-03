package com.karmakat.mergelayout.viewer;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.karmakat.mergelayout.model.InMemoryResultText;
import com.karmakat.mergelayout.model.Lines;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The document implementation must behave like the reference list-of-lines implementation (P1 review). */
public class DocumentResultTextTest extends BasePlatformTestCase {
    public void testBehavesLikeTheInMemoryReference() {
        Random random = new Random(11);
        for (int round = 0; round < 100; round++) {
            String initial = randomText(random);
            Document document = myFixture.getEditor() != null ? myFixture.getEditor().getDocument()
                    : myFixture.configureByText("A.txt", initial).getViewProvider().getDocument();
            ApplicationManager.getApplication().runWriteAction(() -> document.setText(initial));
            InMemoryResultText reference = new InMemoryResultText(initial);
            DocumentResultText underTest = new DocumentResultText(getProject(), document, "test");

            for (int step = 0; step < 15; step++) {
                int lineCount = reference.lineCount();
                assertEquals("line count", reference.lineCount(), Math.max(1, document.getLineCount()));
                int s = random.nextInt(lineCount + 1);
                int e = Math.min(lineCount, s + random.nextInt(4));
                List<String> lines = new ArrayList<>();
                for (int i = random.nextInt(4); i > 0; i--) lines.add("x" + random.nextInt(100));
                if (s == lineCount && e == lineCount && !lines.isEmpty()) {
                    // insertion after the very last line: only reachable by appending
                }
                reference.replaceLines(s, e, lines);
                underTest.replaceLines(s, e, lines);
                assertEquals("after replace [" + s + "," + e + ") with " + lines, reference.text(), document.getText());
            }
        }
    }

    private static String randomText(Random random) {
        List<String> lines = new ArrayList<>();
        for (int i = random.nextInt(6); i >= 0; i--) lines.add("l" + random.nextInt(50));
        if (random.nextBoolean()) lines.add(""); // text ending with a newline
        return Lines.join(lines);
    }
}
