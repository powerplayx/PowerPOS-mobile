package com.powerpos.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Remembers the last successful online sync so the main window can show a
 * green check on the top bar, even after a restart.
 */
final class SyncStatus {
    private static final String PREFS = "powerpos_sync_status";
    private static final String KEY_TIME = "last";
    private static final String KEY_MESSAGE = "message";

    private static long lastSuccess;
    private static String message = "";

    private SyncStatus() { }

    /** Read the saved state from disk (safe to call often). */
    static void refresh(Context context) {
        lastSuccess = 0;
        message = "";
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            lastSuccess = prefs.getLong(KEY_TIME, 0);
            message = prefs.getString(KEY_MESSAGE, "");
        } catch (Exception ignored) { }
    }

    static void markSuccess(Context context, String text) {
        lastSuccess = System.currentTimeMillis();
        message = (text == null ? "" : text).replace("\r", " ").replace("\n", " ");
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putLong(KEY_TIME, lastSuccess)
                    .putString(KEY_MESSAGE, message)
                    .apply();
        } catch (Exception ignored) { }
    }

    static void clear(Context context) {
        lastSuccess = 0;
        message = "";
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        } catch (Exception ignored) { }
    }

    static boolean hasSuccess() { return lastSuccess > 0; }
    static long lastSuccess() { return lastSuccess; }
    static String message() { return message; }

    static String label() {
        if (lastSuccess <= 0) return "";
        return "Last sync " + new SimpleDateFormat("MMM d, HH:mm", Locale.US).format(new Date(lastSuccess));
    }
}
