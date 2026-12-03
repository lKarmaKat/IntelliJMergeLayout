package com.karmakat.mergelayout.model;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertTrue;

/** The model stays free of UI: no Swing/AWT, and the platform only in the differ that feeds it. */
public class ModelPurityTest {
    private static final Pattern UI_IMPORT = Pattern.compile("^import\\s+(javax\\.swing|java\\.awt)\\..*;", Pattern.MULTILINE);
    private static final Pattern PLATFORM_IMPORT = Pattern.compile("^import\\s+com\\.intellij\\..*;", Pattern.MULTILINE);

    @Test
    public void modelHasNoUiAndOnlyTheDifferTouchesThePlatform() throws IOException {
        Path root = Path.of("src", "main", "java", "com", "karmakat", "mergelayout", "model");
        try (Stream<Path> files = Files.list(root)) {
            List<Path> offenders = files.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                try {
                    String src = Files.readString(p);
                    boolean ui = UI_IMPORT.matcher(src).find();
                    boolean platform = PLATFORM_IMPORT.matcher(src).find() && !p.getFileName().toString().equals("ThreeWayDiffer.java");
                    return ui || platform;
                }
                catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertTrue("Model classes with UI or platform imports: " + offenders, offenders.isEmpty());
        }
    }
}
