package com.karmakat.mergelayout;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertTrue;

/** NFR-6, plan B: the plugin uses no platform-internal merge/diff classes at all. */
public class PlatformInternalsTest {
    private static final Pattern INTERNAL_IMPORT = Pattern.compile(
            "^import\\s+com\\.intellij\\.diff\\.(merge\\.(TextMergeViewer|TextMergeTool|TextMergeChange|MergeThreesideViewer|MergeModelBase|MergeUtil|MergeContextEx)"
            + "|tools\\.|util\\.DiffDrawUtil).*;", Pattern.MULTILINE);

    @Test
    public void noInternalPlatformClassIsImported() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src", "main", "java"))) {
            List<Path> offenders = files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.getParent().endsWith("platform")) // the adapter is the one place allowed to use an internal class
                    .filter(p -> {
                try {
                    return INTERNAL_IMPORT.matcher(Files.readString(p)).find();
                }
                catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertTrue("Internal platform imports: " + offenders, offenders.isEmpty());
        }
    }
}
