package com.karmakat.mergelayout;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MergeLayoutBundleTest {
    @Test
    public void resolvesPluginName() {
        assertEquals("Merge Layout", MergeLayoutBundle.message("plugin.name"));
    }
}
