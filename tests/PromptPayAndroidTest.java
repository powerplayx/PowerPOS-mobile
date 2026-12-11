package com.powerpos.mobile;

public class PromptPayAndroidTest {
    public static void main(String[] args) {
        PromptPayAccount phone = PromptPay.parse("0812345678");
        if (phone == null || !phone.display.equals("0812345678") || !phone.subtag.equals("01")) {
            throw new IllegalStateException("phone parse failed");
        }
        if (PromptPay.parse("123") != null) throw new IllegalStateException("invalid accepted");
        String payload = PromptPay.buildPayload("0812345678", 148.73);
        if (payload == null || !payload.startsWith("000201") || !payload.contains("5406148.73")) {
            throw new IllegalStateException("payload failed: " + payload);
        }
        if (!payload.endsWith(PromptPay.crc16(payload.substring(0, payload.length() - 4)))) {
            throw new IllegalStateException("CRC failed");
        }
        System.out.println("PromptPay Android test OK: " + payload);
    }
}
