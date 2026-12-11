package com.powerpos.mobile;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;

import java.nio.charset.Charset;
import java.util.Locale;

class PromptPayAccount {
    String type = "";
    String subtag = "";
    String value = "";
    String display = "";
}

final class PromptPay {
    private PromptPay() { }

    static PromptPayAccount parse(String raw) {
        StringBuilder digits = new StringBuilder();
        if (raw != null) {
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (Character.isDigit(c)) digits.append(c);
            }
        }
        String value = digits.toString();
        if (value.length() == 0) return null;
        if (value.length() == 13 && value.startsWith("0066")) {
            return account("phone", "01", value, "0" + value.substring(4));
        }
        if (value.length() == 10 && value.charAt(0) == '0') {
            return account("phone", "01", "0066" + value.substring(1), value);
        }
        if (value.length() == 11 && value.startsWith("66")) {
            return account("phone", "01", "00" + value, "0" + value.substring(2));
        }
        if (value.length() == 13) return account("national_id", "02", value, value);
        if (value.length() == 15) return account("e_wallet", "03", value, value);
        return null;
    }

    private static PromptPayAccount account(String type, String subtag, String value, String display) {
        PromptPayAccount account = new PromptPayAccount();
        account.type = type;
        account.subtag = subtag;
        account.value = value;
        account.display = display;
        return account;
    }

    static String buildPayload(String rawAccount, double amount) {
        PromptPayAccount account = parse(rawAccount);
        amount = Totals.round2(amount);
        if (account == null || amount <= 0 || amount > 9999999.99) return null;
        String merchant = tlv("00", "A000000677010111") + tlv(account.subtag, account.value);
        String payload = tlv("00", "01")
                + tlv("01", "11")
                + tlv("29", merchant)
                + tlv("53", "764")
                + tlv("54", String.format(Locale.US, "%.2f", amount))
                + tlv("58", "TH");
        return payload + "6304" + crc16(payload + "6304");
    }

    static Bitmap createQr(String payload, int size) {
        if (payload == null || payload.length() == 0) return null;
        try {
            com.google.zxing.common.BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size);
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[y * width + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            return bitmap;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String tlv(String tag, String value) {
        String text = value == null ? "" : value;
        return tag + String.format(Locale.US, "%02d", text.length()) + text;
    }

    static String crc16(String value) {
        int crc = 0xFFFF;
        byte[] bytes = value.getBytes(Charset.forName("UTF-8"));
        for (int i = 0; i < bytes.length; i++) {
            crc ^= (bytes[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) : (crc << 1);
                crc &= 0xFFFF;
            }
        }
        return String.format(Locale.US, "%04X", crc);
    }
}
