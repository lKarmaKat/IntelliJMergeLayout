package com.karmakat.mergelayout;

import com.intellij.DynamicBundle;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.PropertyKey;

/** Access to the plugin's UI strings (NFR-8). */
public final class MergeLayoutBundle extends DynamicBundle {
    @NonNls
    public static final String BUNDLE = "messages.MergeLayoutBundle";
    private static final MergeLayoutBundle INSTANCE = new MergeLayoutBundle();

    private MergeLayoutBundle() {
        super(BUNDLE);
    }

    public static @Nls String message(@PropertyKey(resourceBundle = BUNDLE) String key, Object... params) {
        return INSTANCE.getMessage(key, params);
    }
}
