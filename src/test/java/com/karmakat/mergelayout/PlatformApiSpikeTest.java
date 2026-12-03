package com.karmakat.mergelayout;

import com.intellij.diff.DiffRequestFactory;
import com.intellij.diff.comparison.ComparisonManager;
import com.intellij.diff.comparison.ComparisonPolicy;
import com.intellij.diff.contents.DocumentContent;
import com.intellij.diff.fragments.MergeLineFragment;
import com.intellij.diff.merge.MergeResult;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.diff.util.ThreeSide;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.command.undo.UndoManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.progress.EmptyProgressIndicator;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * P0 spike: what the public platform API gives us (three-way computation, editable Result, undo, applyResult).
 * Only classes that are not {@code @ApiStatus.Internal} are used here.
 */
public class PlatformApiSpikeTest extends BasePlatformTestCase {
    private static String fixture(String name) throws IOException {
        return Files.readString(Path.of("src", "test", "resources", "fixtures", "AidCalculator." + name + ".txt"),
                                StandardCharsets.UTF_8);
    }

    public void testThreeWayFragmentsFromPublicApi() throws IOException {
        String left = fixture("left");
        String base = fixture("base");
        String right = fixture("right");

        List<MergeLineFragment> fragments = ComparisonManager.getInstance()
                .mergeLines(left, base, right, ComparisonPolicy.DEFAULT, new EmptyProgressIndicator());

        StringBuilder report = new StringBuilder();
        List<String> kinds = new ArrayList<>();
        for (MergeLineFragment f : fragments) {
            String l = slice(left, f.getStartLine(ThreeSide.LEFT), f.getEndLine(ThreeSide.LEFT));
            String b = slice(base, f.getStartLine(ThreeSide.BASE), f.getEndLine(ThreeSide.BASE));
            String r = slice(right, f.getStartLine(ThreeSide.RIGHT), f.getEndLine(ThreeSide.RIGHT));
            boolean leftChanged = !l.equals(b);
            boolean rightChanged = !r.equals(b);
            String kind = leftChanged && rightChanged ? (l.equals(r) ? "SAME-ON-BOTH" : "CONFLICT")
                    : leftChanged ? "LEFT-ONLY" : rightChanged ? "RIGHT-ONLY" : "NONE";
            kinds.add(kind);
            report.append(kind).append(" L").append(f.getStartLine(ThreeSide.LEFT)).append('-').append(f.getEndLine(ThreeSide.LEFT))
                    .append(" B").append(f.getStartLine(ThreeSide.BASE)).append('-').append(f.getEndLine(ThreeSide.BASE))
                    .append(" R").append(f.getStartLine(ThreeSide.RIGHT)).append('-').append(f.getEndLine(ThreeSide.RIGHT)).append('\n');
        }
        Files.writeString(Path.of("build", "spike-P0-fragments.txt"), report.toString());

        assertEquals(report.toString(), 3, kinds.stream().filter("CONFLICT"::equals).count());
        // describe() added on the left; formatLabel changed and isLegacyEligible deleted on the right
        // (adjacent, so the platform reports them as one right-only fragment).
        assertEquals(report.toString(), 1, kinds.stream().filter("LEFT-ONLY"::equals).count());
        assertEquals(report.toString(), 1, kinds.stream().filter("RIGHT-ONLY"::equals).count());
    }

    /** Lines [start, end) of a text. */
    private static String slice(String text, int start, int end) {
        String[] lines = text.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < end && i < lines.length; i++) sb.append(lines[i]).append('\n');
        return sb.toString();
    }

    public void testResultDocumentIsEditableUndoableAndApplyReachesTheCallback() throws Exception {
        var file = myFixture.configureByText("AidCalculator.java", fixture("base")).getVirtualFile();
        AtomicReference<MergeResult> applied = new AtomicReference<>();
        TextMergeRequest request = DiffRequestFactory.getInstance().createTextMergeRequest(
                getProject(), file,
                List.of(fixture("left").getBytes(StandardCharsets.UTF_8), fixture("base").getBytes(StandardCharsets.UTF_8),
                        fixture("right").getBytes(StandardCharsets.UTF_8)),
                "Merge", List.of("Left", "Result", "Right"), applied::set);

        List<DocumentContent> contents = request.getContents();
        assertEquals(3, contents.size());
        DocumentContent output = request.getOutputContent();
        Document result = output.getDocument();
        assertTrue("Result document is writable", result.isWritable());
        assertFalse("Left document is not the Result", contents.get(0).getDocument() == result);

        // Our own editor on the Result document (public API only).
        Editor editor = EditorFactory.getInstance().createEditor(result, getProject());
        try {
            assertFalse(editor.isViewer());
            String before = result.getText();
            WriteCommandAction.writeCommandAction(getProject()).withName("Test edit")
                    .run(() -> result.insertString(0, "// edited\n"));
            assertTrue(result.getText().startsWith("// edited"));
            UndoManager undo = UndoManager.getInstance(getProject());
            com.intellij.openapi.fileEditor.FileEditor fileEditor =
                    com.intellij.openapi.fileEditor.impl.text.TextEditorProvider.getInstance().getTextEditor(editor);
            boolean undoAvailable = undo.isUndoAvailable(fileEditor);
            Files.writeString(Path.of("build", "spike-P0-undo.txt"), "undoAvailable(textEditor)=" + undoAvailable + "\n");
            assertTrue("undo is available for an editor we created on the Result document", undoAvailable);
            undo.undo(fileEditor);
            assertEquals(before, result.getText());
        }
        finally {
            EditorFactory.getInstance().releaseEditor(editor);
        }

        request.applyResult(MergeResult.RESOLVED);
        assertEquals(MergeResult.RESOLVED, applied.get());
    }
}
