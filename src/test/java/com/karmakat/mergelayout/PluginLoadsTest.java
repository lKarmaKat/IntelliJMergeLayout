package com.karmakat.mergelayout;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;

/** Smoke test proving the platform test harness works with the plugin on the classpath. */
public class PluginLoadsTest extends BasePlatformTestCase {
    public void testProjectIsAvailable() {
        assertNotNull(getProject());
    }
}
