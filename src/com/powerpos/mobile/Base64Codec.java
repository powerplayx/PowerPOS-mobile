package com.powerpos.mobile;

/**
 * Small standards-compliant Base64 codec. It is used instead of
 * android.util.Base64 and java.util.Base64 so the sync classes run on
 * Android 6.0 (API 23) as well as on a plain desktop JVM for tests.
 */
final class Base64Codec {
    private static final char[] ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private Base64Codec() { }

    static String encode(byte[] data) {
        if (data == null) data = new byte[0];
        StringBuilder out = new StringBuilder(((data.length + 2) / 3) * 4);
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xFF;
            int b1 = i + 1 < data.length ? data[i + 1] & 0xFF : 0;
            int b2 = i + 2 < data.length ? data[i + 2] & 0xFF : 0;
            out.append(ALPHABET[b0 >> 2]);
            out.append(ALPHABET[((b0 & 0x03) << 4) | (b1 >> 4)]);
            out.append(i + 1 < data.length ? ALPHABET[((b1 & 0x0F) << 2) | (b2 >> 6)] : '=');
            out.append(i + 2 < data.length ? ALPHABET[b2 & 0x3F] : '=');
        }
        return out.toString();
    }

    static byte[] decode(String text) {
        if (text == null) throw new IllegalArgumentException("Empty base64 value.");
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c > ' ') clean.append(c);
        }
        int length = clean.length();
        if (length == 0) return new byte[0];
        if (length % 4 != 0) throw new IllegalArgumentException("Invalid base64 value.");
        int padding = 0;
        if (clean.charAt(length - 1) == '=') padding++;
        if (length > 1 && clean.charAt(length - 2) == '=') padding++;
        byte[] out = new byte[(length / 4) * 3 - padding];
        int offset = 0;
        for (int i = 0; i < length; i += 4) {
            int c0 = value(clean.charAt(i));
            int c1 = value(clean.charAt(i + 1));
            int c2 = value(clean.charAt(i + 2));
            int c3 = value(clean.charAt(i + 3));
            int combined = (c0 << 18) | (c1 << 12) | (c2 << 6) | c3;
            if (offset < out.length) out[offset++] = (byte) ((combined >> 16) & 0xFF);
            if (offset < out.length) out[offset++] = (byte) ((combined >> 8) & 0xFF);
            if (offset < out.length) out[offset++] = (byte) (combined & 0xFF);
        }
        return out;
    }

    private static int value(char c) {
        if (c >= 'A' && c <= 'Z') return c - 'A';
        if (c >= 'a' && c <= 'z') return 26 + (c - 'a');
        if (c >= '0' && c <= '9') return 52 + (c - '0');
        if (c == '+' || c == '-') return 62;
        if (c == '/' || c == '_') return 63;
        if (c == '=') return 0;
        throw new IllegalArgumentException("Invalid base64 character.");
    }
}
