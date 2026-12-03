package com.karmakat.mergelayout.platform;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertTrue;

/** NFR-6: platform-internal merge/diff classes may only be imported by the adapter package. */
public class AdapterIsolationTest {
    private static final Pattern INTERNAL_IMPORT = Pattern.compile(
            "^import\\s+com\\.intellij\\.diff\\.(merge\\.(TextMergeViewer|TextMergeTool|TextMergeChange|MergeThreesideViewer|MergeModelBase)|tools\\.).*;", Pattern.MULTILINE);

    @Test
    public void internalMergeClassesAreOnlyImportedByTheAdapterPackage() throws IOException {
        Path root = Path.of("src", "main", "java");
        Path allowed = root.resolve(Path.of("com", "karmakat", "mergelayout", "platform"));
        try (Stream<Path> files = Files.walk(root)) {
            List<Path> offenders = files
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.startsWith(allowed))
                    .filter(p -> {
                        try {
                            return INTERNAL_IMPORT.matcher(Files.readString(p)).find();
                        }
                        catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .toList();
            assertTrue("Internal platform imports outside the adapter: " + offenders, offenders.isEmpty());
        }
    }
}
