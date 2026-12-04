package com.karmakat.mergelayout.ui;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.project.Project;
import com.karmakat.mergelayout.MergeLayoutBundle;
import org.jetbrains.annotations.Nullable;

/** Discreet notification shown when the stacked layout falls back to the native view (FR-12). */
public final class MergeLayoutNotifier {
    private static final String GROUP_ID = "Merge Layout";

    private MergeLayoutNotifier() {
    }

    public static void notifyDiffFailed(@Nullable Project project) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup(GROUP_ID)
                .createNotification(
                        MergeLayoutBundle.message("notification.fallback.title"),
                        MergeLayoutBundle.message("notification.diff.failed"),
                        NotificationType.WARNING)
                .notify(project);
    }

    public static void notifyBlameFailed(@Nullable Project project, @Nullable String reason) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup(GROUP_ID)
                .createNotification(
                        MergeLayoutBundle.message("notification.fallback.title"),
                        MergeLayoutBundle.message("notification.blame.failed", reason == null ? "" : reason),
                        NotificationType.WARNING)
                .notify(project);
    }

    public static void notifyFallback(@Nullable Project project) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup(GROUP_ID)
                .createNotification(
                        MergeLayoutBundle.message("notification.fallback.title"),
                        MergeLayoutBundle.message("notification.fallback.content"),
                        NotificationType.INFORMATION)
                .notify(project);
    }
}
