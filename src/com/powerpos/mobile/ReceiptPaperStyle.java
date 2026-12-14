package com.powerpos.mobile;

import android.content.Context;
import android.content.SharedPreferences;

/** Remembers the receipt paper choice (80 mm thermal or A4). */
final class ReceiptPaperStyle {
    private static final String PREFS = "powerpos_receipt";
    private static final String KEY = "paper";
    private static final String A4 = "a4";
    private static final String THERMAL = "80mm";

    private ReceiptPaperStyle() { }

    static boolean isA4(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return A4.equalsIgnoreCase(prefs.getString(KEY, THERMAL));
        } catch (Exception ex) {
            return false;
        }
    }

    static void setA4(Context context, boolean a4) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY, a4 ? A4 : THERMAL)
                    .apply();
        } catch (Exception ignored) { }
    }
}
