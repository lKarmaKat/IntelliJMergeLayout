package com.karmakat.mergelayout;

import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MergeLayoutBundleTest {
    @Test
    public void resolvesPluginName() {
        assertEquals("Merge Layout", MergeLayoutBundle.message("plugin.name"));
    }

    private static Properties load(String name) throws Exception {
        Properties p = new Properties();
        try (InputStream in = MergeLayoutBundleTest.class.getResourceAsStream(name)) {
            assertTrue(name + " exists", in != null);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    public void frenchBundleTranslatesExactlyTheSameKeys() throws Exception {
        Set<String> en = new TreeSet<>(load("/messages/MergeLayoutBundle.properties").stringPropertyNames());
        Properties fr = load("/messages/MergeLayoutBundle_fr.properties");
        assertEquals(en, new TreeSet<>(fr.stringPropertyNames()));
        for (String key : en) {
            assertTrue(key, !fr.getProperty(key).isBlank());
        }
    }

    @Test
    public void messagesWithParametersHaveNoSingleQuote() throws Exception {
        // MessageFormat treats ' as a quote: it would swallow text in a message that has {n} parameters
        for (String name : new String[]{"/messages/MergeLayoutBundle.properties", "/messages/MergeLayoutBundle_fr.properties"}) {
            Properties p = load(name);
            for (String key : p.stringPropertyNames()) {
                String value = p.getProperty(key);
                if (value.contains("{")) assertTrue(name + " " + key, !value.contains("'"));
            }
        }
    }

    @Test
    public void placeholdersMatchBetweenLanguages() throws Exception {
        Properties en = load("/messages/MergeLayoutBundle.properties");
        Properties fr = load("/messages/MergeLayoutBundle_fr.properties");
        for (String key : en.stringPropertyNames()) {
            for (int i = 0; i < 3; i++) {
                String token = "{" + i;
                assertEquals(key + " uses " + token, en.getProperty(key).contains(token), fr.getProperty(key).contains(token));
            }
        }
    }
}
