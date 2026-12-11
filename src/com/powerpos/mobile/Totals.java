package com.powerpos.mobile;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class Totals {
    private Totals() { }

    static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    static String money(double value, String symbol) {
        String prefix = symbol == null || symbol.length() == 0 ? "\u0E3F" : symbol;
        return prefix + String.format(Locale.US, "%,.2f", value);
    }

    static String plainMoney(double value) {
        return String.format(Locale.US, "%,.2f", value);
    }

    static String quantity(double value) {        if (Math.abs(value - Math.round(value)) < 0.0005) {
            return String.format(Locale.US, "%,.0f", value);
        }
        String text = String.format(Locale.US, "%,.3f", value);
        while (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text;
    }

    static String quantityWithUnit(double value, String unit) {
        String text = quantity(value);
        if (unit == null || unit.trim().length() == 0) return text;
        return text + " " + unit.trim();
    }

    static boolean parseMoney(String text, double[] out) {
        if (text == null) return false;
        String clean = text.trim().replace(",", "").replace("\u0E3F", "").replace(" ", "");
        if (clean.length() == 0) { out[0] = 0; return true; }
        try {
            double value = Double.parseDouble(clean);
            if (Double.isNaN(value) || Double.isInfinite(value) || value < 0) return false;
            out[0] = round2(value);
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    static OrderTotals compute(double subtotal, double discount, double servicePercent, double vatPercent) {
        OrderTotals totals = new OrderTotals();
        totals.subtotal = round2(Math.max(0, subtotal));
        totals.discount = round2(Math.min(Math.max(0, discount), totals.subtotal));
        double net = round2(totals.subtotal - totals.discount);
        totals.serviceCharge = round2(net * Math.max(0, servicePercent) / 100.0);
        totals.vatAmount = round2((net + totals.serviceCharge) * Math.max(0, vatPercent) / 100.0);
        totals.total = round2(net + totals.serviceCharge + totals.vatAmount);
        return totals;
    }

    static double subtotal(List<CartLine> lines, int tier) {
        double sum = 0;
        for (CartLine line : lines) sum += line.lineTotal(tier);
        return round2(sum);
    }

    static double itemCount(List<CartLine> lines) {
        double count = 0;
        for (CartLine line : lines) count += line.qty;
        return round3(count);
    }

    static String paymentLabel(String method) {
        if (method == null) return "Cash";
        String value = method.toLowerCase(Locale.US);
        if ("card".equals(value)) return "Card";
        if ("qr".equals(value)) return "QR / transfer";
        if ("transfer".equals(value)) return "Bank transfer";
        if ("other".equals(value)) return "Other";
        return "Cash";
    }
}

class OrderTotals {
    double subtotal;
    double discount;
    double serviceCharge;
    double vatAmount;
    double total;
    double net() { return Totals.round2(subtotal - discount); }
}
