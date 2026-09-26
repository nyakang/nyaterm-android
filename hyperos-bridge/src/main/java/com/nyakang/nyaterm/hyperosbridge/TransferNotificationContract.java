package com.nyakang.nyaterm.hyperosbridge;

import android.app.Notification;
import android.os.Bundle;

/**
 * Read-only contract shared with NyaTerm transfer notifications.
 *
 * Keep this parser strict: a privileged bridge must never interpret arbitrary
 * notifications as trusted island payloads.
 */
public final class TransferNotificationContract {
    public static final String SOURCE_PACKAGE = "com.nyakang.nyaterm";
    public static final String SOURCE_CHANNEL = "file_transfers";
    public static final int VERSION = 1;

    private static final String PREFIX = SOURCE_PACKAGE + ".extra.";
    private static final String EXTRA_VERSION = PREFIX + "BRIDGE_VERSION";
    private static final String EXTRA_KIND = PREFIX + "TRANSFER_KIND";
    private static final String EXTRA_TITLE = PREFIX + "TRANSFER_TITLE";
    private static final String EXTRA_PRESENTATION_ID = PREFIX + "TRANSFER_PRESENTATION_ID";
    private static final String EXTRA_FILE_NAME = PREFIX + "TRANSFER_FILE_NAME";
    private static final String EXTRA_DIRECTION = PREFIX + "TRANSFER_DIRECTION";
    private static final String EXTRA_BYTES = PREFIX + "TRANSFER_BYTES";
    private static final String EXTRA_TOTAL_BYTES = PREFIX + "TRANSFER_TOTAL_BYTES";
    private static final String EXTRA_PROGRESS = PREFIX + "TRANSFER_PROGRESS";
    private static final String EXTRA_ACTIVE_COUNT = PREFIX + "TRANSFER_ACTIVE_COUNT";

    private static final String KIND_FILE_TRANSFER = "file_transfer";

    private TransferNotificationContract() {}

    public static TransferSnapshot parse(String packageName, Notification notification) {
        if (!SOURCE_PACKAGE.equals(packageName) || notification == null) return null;

        Bundle extras = notification.extras;
        if (extras == null
                || extras.getInt(EXTRA_VERSION, -1) != VERSION
                || !KIND_FILE_TRANSFER.equals(extras.getString(EXTRA_KIND))) {
            return null;
        }

        if (!SOURCE_CHANNEL.equals(notification.getChannelId())) return null;

        String fileName = extras.getString(EXTRA_FILE_NAME);
        if (fileName == null || fileName.isBlank()) return null;

        String presentationId = extras.getString(EXTRA_PRESENTATION_ID);
        TransferDirection direction = TransferDirection.from(extras.getString(EXTRA_DIRECTION));
        long transferredBytes = Math.max(0L, extras.getLong(EXTRA_BYTES, 0L));
        Long totalBytes = extras.containsKey(EXTRA_TOTAL_BYTES)
                ? Math.max(0L, extras.getLong(EXTRA_TOTAL_BYTES))
                : null;

        CharSequence standardTitle = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence standardText = extras.getCharSequence(Notification.EXTRA_TEXT);

        int progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
        int progressRaw = extras.getInt(Notification.EXTRA_PROGRESS, -1);
        boolean indeterminate = extras.getBoolean(
                Notification.EXTRA_PROGRESS_INDETERMINATE,
                false
        );
        Integer progress = progressMax > 0 && progressRaw >= 0 && !indeterminate
                ? (int) Math.max(0L, Math.min(100L, (progressRaw * 100L) / progressMax))
                : null;

        Notification.Action primaryAction = null;
        if (notification.actions != null && notification.actions.length > 0) {
            primaryAction = notification.actions[0];
        }

        return new TransferSnapshot(
                standardTitle != null
                        ? standardTitle.toString()
                        : extras.getString(EXTRA_TITLE, ""),
                standardText != null ? standardText.toString() : "",
                fileName,
                presentationId,
                direction,
                transferredBytes,
                totalBytes,
                progress,
                Math.max(1, extras.getInt(EXTRA_ACTIVE_COUNT, 1)),
                primaryAction
        );
    }

    public enum TransferDirection {
        UPLOAD,
        DOWNLOAD,
        MIXED,
        UNKNOWN;

        static TransferDirection from(String value) {
            if ("upload".equals(value)) return UPLOAD;
            if ("download".equals(value)) return DOWNLOAD;
            if ("mixed".equals(value)) return MIXED;
            return UNKNOWN;
        }
    }

    public record TransferSnapshot(
            String title,
            String contentText,
            String fileName,
            String presentationId,
            TransferDirection direction,
            long transferredBytes,
            Long totalBytes,
            Integer progressPercent,
            int activeTaskCount,
            Notification.Action primaryAction
    ) {}
}
