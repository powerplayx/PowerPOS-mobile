package com.powerpos.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import java.io.File;
import java.util.Locale;

final class ReceiptRenderer {
    private ReceiptRenderer() { }

    static float measure(SaleResult sale) {
        float height = 236f;
        height += sale.lineNames.size() * 42f;
        height += 140f;
        if (sale.note != null && sale.note.length() > 0) height += 34f;
        height += 76f;
        if (sale.shopImagePath != null && sale.shopImagePath.length() > 0 && new File(sale.shopImagePath).exists()) height += 6f;
        if (needsQr(sale)) height += 220f;
        return height;
    }

    static boolean needsQr(SaleResult sale) {
        if (sale == null || sale.total <= 0) return false;
        String method = sale.paymentMethod == null ? "" : sale.paymentMethod.toLowerCase(Locale.US);
        if (!"qr".equals(method) && !"transfer".equals(method)) return false;
        return PromptPay.parse(sale.promptPayId) != null;
    }

    static float draw(Canvas canvas, float left, float top, float width, SaleResult sale) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Theme.regular());
        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        bold.setTypeface(Theme.bold());
        int ink = Color.rgb(17, 17, 17);
        int muted = Color.rgb(102, 102, 102);
        float y = top;

        float logo = 30f;
        boolean hasShopLogo = sale.shopImagePath != null && sale.shopImagePath.length() > 0 && new File(sale.shopImagePath).exists();
        float logoWidth = hasShopLogo ? 120f : logo;
        float logoHeight = hasShopLogo ? 36f : logo;
        RectF logoRect = new RectF(left + (width - logoWidth) / 2f, y, left + (width + logoWidth) / 2f, y + logoHeight);
        if (!drawShopImage(canvas, logoRect, sale.shopImagePath)) {
            drawLogo(canvas, left + width / 2f - logo / 2f, y, logo);
        }
        y += logoHeight + 8f;

        text(canvas, safe(sale.shopName), bold, 12.5f, ink, left, y, width, 22, Align.CENTER);
        y += 22f;
        if (sale.receiptHeader != null && sale.receiptHeader.length() > 0 && !sale.receiptHeader.equals(sale.shopName)) {
            text(canvas, sale.receiptHeader, paint, 8.5f, ink, left, y, width, 16, Align.CENTER);
            y += 16f;
        }
        if (sale.shopAddress != null && sale.shopAddress.length() > 0) {
            text(canvas, sale.shopAddress, paint, 8f, muted, left, y, width, 16, Align.CENTER);
            y += 15f;
        }
        if (sale.shopPhone != null && sale.shopPhone.length() > 0) {
            text(canvas, "Tel " + sale.shopPhone, paint, 8f, muted, left, y, width, 16, Align.CENTER);
            y += 15f;
        }
        y += 6f;
        y = dashed(canvas, paint, left, y, width, muted);

        y = meta(canvas, paint, bold, left, y, width, "Receipt", safe(sale.receiptNo), ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Date", safe(sale.createdAt), ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Served by", safe(sale.cashierName).length() == 0 ? "Team member" : sale.cashierName, ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Payment", Totals.paymentLabel(sale.paymentMethod), ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Price level", "Price " + sale.priceTier, ink, muted);
        y += 4f;
        y = dashed(canvas, paint, left, y, width, muted);

        for (int i = 0; i < sale.lineNames.size(); i++) {
            String name = safe(sale.lineNames.get(i));
            String total = Totals.money(sale.lineTotals.get(i), sale.currencySymbol);
            text(canvas, fit(name, bold, 9f, width - 92f), bold, 9f, ink, left, y, width - 92f, 18, Align.LEFT);
            text(canvas, total, bold, 9f, ink, left + width - 92f, y, 92f, 18, Align.RIGHT);
            y += 19f;
            String detail = Totals.quantityWithUnit(sale.lineQtys.get(i), sale.lineUnits.get(i))
                    + " x " + Totals.money(sale.linePrices.get(i), sale.currencySymbol);
            text(canvas, detail, paint, 8f, muted, left, y, width, 15, Align.LEFT);
            y += 22f;
        }

        y = dashed(canvas, paint, left, y, width, muted);
        y = totalRow(canvas, paint, bold, left, y, width, "Subtotal", Totals.money(sale.subtotal, sale.currencySymbol), ink, muted);
        if (sale.discount > 0) y = totalRow(canvas, paint, bold, left, y, width, "Discount", "-" + Totals.money(sale.discount, sale.currencySymbol), ink, muted);
        if (sale.serviceCharge > 0) y = totalRow(canvas, paint, bold, left, y, width, "Service charge", Totals.money(sale.serviceCharge, sale.currencySymbol), ink, muted);
        if (sale.vatAmount > 0) y = totalRow(canvas, paint, bold, left, y, width, "VAT", Totals.money(sale.vatAmount, sale.currencySymbol), ink, muted);
        y += 3f;
        text(canvas, "Total", bold, 12f, ink, left, y, width / 2f, 24, Align.LEFT);
        text(canvas, Totals.money(sale.total, sale.currencySymbol), bold, 13f, ink, left + width / 2f, y, width / 2f, 24, Align.RIGHT);
        y += 28f;
        y = totalRow(canvas, paint, bold, left, y, width, "Paid (" + Totals.paymentLabel(sale.paymentMethod) + ")", Totals.money(sale.paid, sale.currencySymbol), ink, muted);
        y = totalRow(canvas, paint, bold, left, y, width, "Change", Totals.money(sale.change, sale.currencySymbol), ink, muted);
        if (sale.note != null && sale.note.length() > 0) {
            y += 4f;
            text(canvas, fit("Note: " + sale.note, paint, 8.5f, width), paint, 8.5f, muted, left, y, width, 18, Align.LEFT);
            y += 22f;
        }
        y += 8f;
        y = dashed(canvas, paint, left, y, width, muted);
        String footer = sale.receiptFooter == null || sale.receiptFooter.length() == 0
                ? "Thank you for shopping with us." : sale.receiptFooter;
        text(canvas, fit(footer, bold, 9f, width), bold, 9f, ink, left, y, width, 18, Align.CENTER);
        y += 20f;
        text(canvas, "Powered by PowerPOS mobile", paint, 7.5f, muted, left, y, width, 14, Align.CENTER);
        y += 14f;

        if (needsQr(sale)) {
            y += 4f;
            y = dashed(canvas, paint, left, y, width, muted);
            String payload = PromptPay.buildPayload(sale.promptPayId, sale.total);
            Bitmap qr = payload == null ? null : PromptPay.createQr(payload, 600);
            float size = 132f;
            if (qr != null) {
                canvas.drawBitmap(qr, null, new RectF(left + (width - size) / 2f, y,
                        left + (width + size) / 2f, y + size), null);
                qr.recycle();
                y += size + 5f;
            }
            text(canvas, "PromptPay  ·  scan to pay", bold, 9f, ink, left, y, width, 18, Align.CENTER);
            y += 16f;
            PromptPayAccount account = PromptPay.parse(sale.promptPayId);
            if (account != null) {
                text(canvas, account.display, paint, 8f, muted, left, y, width, 14, Align.CENTER);
                y += 13f;
            }
            if (sale.promptPayName != null && sale.promptPayName.length() > 0) {
                text(canvas, sale.promptPayName, paint, 8f, muted, left, y, width, 14, Align.CENTER);
            }
        }
        return y + 14f;
    }

    static boolean drawShopImage(Canvas canvas, RectF bounds, String path) {
        Bitmap logo = LogoStore.load(path, 320);
        if (logo == null) return false;
        float scale = Math.min(bounds.width() / logo.getWidth(), bounds.height() / logo.getHeight());
        float width = logo.getWidth() * scale;
        float height = logo.getHeight() * scale;
        RectF target = new RectF(bounds.centerX() - width / 2f, bounds.centerY() - height / 2f,
                bounds.centerX() + width / 2f, bounds.centerY() + height / 2f);
        canvas.drawBitmap(logo, null, target, null);
        logo.recycle();
        return true;
    }

    static void drawLogo(Canvas canvas, float left, float top, float size) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Theme.BRAND);
        canvas.drawRoundRect(new RectF(left, top, left + size, top + size), size * 0.29f, size * 0.29f, paint);
        paint.setColor(Color.WHITE);
        Path path = new Path();
        path.moveTo(left + size * 0.57f, top + size * 0.16f);
        path.lineTo(left + size * 0.30f, top + size * 0.58f);
        path.lineTo(left + size * 0.48f, top + size * 0.58f);
        path.lineTo(left + size * 0.41f, top + size * 0.84f);
        path.lineTo(left + size * 0.72f, top + size * 0.43f);
        path.lineTo(left + size * 0.53f, top + size * 0.43f);
        path.close();
        canvas.drawPath(path, paint);
    }

    private static float meta(Canvas c, Paint paint, Paint bold, float left, float y, float width,
                              String label, String value, int ink, int muted) {
        text(c, label, paint, 8.2f, muted, left, y, width * 0.34f, 16, Align.LEFT);
        text(c, value, bold, 8.2f, ink, left + width * 0.34f, y, width * 0.66f, 16, Align.RIGHT);
        return y + 18f;
    }

    private static float totalRow(Canvas c, Paint paint, Paint bold, float left, float y, float width,
                                  String label, String value, int ink, int muted) {
        text(c, label, paint, 8.7f, muted, left, y, width * 0.6f, 17, Align.LEFT);
        text(c, value, bold, 8.7f, ink, left + width * 0.6f, y, width * 0.4f, 17, Align.RIGHT);
        return y + 19f;
    }

    private static float dashed(Canvas canvas, Paint paint, float left, float y, float width, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(color);
        paint.setPathEffect(new DashPathEffect(new float[] { 2f, 2f }, 0));
        canvas.drawLine(left, y, left + width, y, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        return y + 10f;
    }

    private enum Align { LEFT, CENTER, RIGHT }

    private static void text(Canvas c, String value, Paint paint, float size, int color,
                             float left, float top, float width, float height, Align align) {
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        Paint.Align pa = align == Align.CENTER ? Paint.Align.CENTER : align == Align.RIGHT ? Paint.Align.RIGHT : Paint.Align.LEFT;
        paint.setTextAlign(pa);
        float x = align == Align.CENTER ? left + width / 2f : align == Align.RIGHT ? left + width : left;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = top + (height - (fm.descent - fm.ascent)) / 2f - fm.ascent;
        c.drawText(value == null ? "" : value, x, baseline, paint);
    }

    private static String fit(String value, Paint paint, float size, float width) {
        String text = value == null ? "" : value;
        paint.setTextSize(size);
        if (paint.measureText(text) <= width) return text;
        String ellipsis = "...";
        while (text.length() > 1 && paint.measureText(text + ellipsis) > width) {
            text = text.substring(0, text.length() - 1);
        }
        return text.trim() + ellipsis;
    }

    private static String safe(String value) { return value == null ? "" : value; }

    static String buildText(SaleResult sale) {
        StringBuilder b = new StringBuilder();
        b.append("==============================\n");
        b.append(center(sale.shopName, 30)).append('\n');
        if (sale.shopAddress != null && sale.shopAddress.length() > 0) b.append(center(sale.shopAddress, 30)).append('\n');
        if (sale.shopPhone != null && sale.shopPhone.length() > 0) b.append(center("Tel " + sale.shopPhone, 30)).append('\n');
        b.append("------------------------------\n");
        b.append("Receipt   ").append(sale.receiptNo).append('\n');
        b.append("Date      ").append(sale.createdAt).append('\n');
        b.append("Served by ").append(sale.cashierName).append('\n');
        b.append("Payment   ").append(Totals.paymentLabel(sale.paymentMethod)).append('\n');
        b.append("------------------------------\n");
        for (int i = 0; i < sale.lineNames.size(); i++) {
            b.append(sale.lineNames.get(i)).append('\n');
            b.append("  ").append(Totals.quantityWithUnit(sale.lineQtys.get(i), sale.lineUnits.get(i)))
                    .append(" x ").append(Totals.money(sale.linePrices.get(i), sale.currencySymbol))
                    .append("   ").append(Totals.money(sale.lineTotals.get(i), sale.currencySymbol)).append('\n');
        }
        b.append("------------------------------\n");
        b.append(pad("Subtotal", Totals.money(sale.subtotal, sale.currencySymbol), 30)).append('\n');
        if (sale.discount > 0) b.append(pad("Discount", "-" + Totals.money(sale.discount, sale.currencySymbol), 30)).append('\n');
        if (sale.serviceCharge > 0) b.append(pad("Service", Totals.money(sale.serviceCharge, sale.currencySymbol), 30)).append('\n');
        if (sale.vatAmount > 0) b.append(pad("VAT", Totals.money(sale.vatAmount, sale.currencySymbol), 30)).append('\n');
        b.append(pad("TOTAL", Totals.money(sale.total, sale.currencySymbol), 30)).append('\n');
        b.append(pad("Paid", Totals.money(sale.paid, sale.currencySymbol), 30)).append('\n');
        b.append(pad("Change", Totals.money(sale.change, sale.currencySymbol), 30)).append('\n');
        if (sale.note != null && sale.note.length() > 0) b.append("Note: ").append(sale.note).append('\n');
        b.append("------------------------------\n");
        b.append(center(sale.receiptFooter, 30)).append('\n');
        b.append(center("Powered by PowerPOS mobile", 30)).append('\n');
        return b.toString();
    }

    /** Wider plain-text copy that matches the A4 layout. */
    static String buildTextA4(SaleResult sale) {
        final int width = 80;
        StringBuilder b = new StringBuilder();
        b.append("=").append(repeat('=', width - 1)).append('\n');
        b.append(center(sale.shopName == null ? "" : sale.shopName.toUpperCase(Locale.US), width)).append('\n');
        if (sale.shopAddress != null && sale.shopAddress.length() > 0) b.append(center(sale.shopAddress, width)).append('\n');
        if (sale.shopPhone != null && sale.shopPhone.length() > 0) b.append(center("Tel " + sale.shopPhone, width)).append('\n');
        b.append(repeat('-', width)).append('\n');
        twoColumns(b, "Receipt   " + sale.receiptNo, "Date   " + shortDate(sale.createdAt));
        twoColumns(b, "Served by " + (sale.cashierName == null || sale.cashierName.length() == 0 ? "Team member" : sale.cashierName),
                "Payment   " + Totals.paymentLabel(sale.paymentMethod) + "   Price " + sale.priceTier);
        b.append(repeat('-', width)).append('\n');
        b.append("Item").append(padRight("", 36)).append(padLeft("Qty", 8)).append(padLeft("Unit price", 14))
                .append(padLeft("Amount", 18)).append('\n');
        b.append(repeat('-', width)).append('\n');
        for (int i = 0; i < sale.lineNames.size(); i++) {
            String name = sale.lineNames.get(i) == null ? "" : sale.lineNames.get(i);
            if (name.length() > 38) name = name.substring(0, 38);
            b.append(padRight(name, 40))
                    .append(padLeft(Totals.quantity(sale.lineQtys.get(i)), 8))
                    .append(padLeft(Totals.money(sale.linePrices.get(i), sale.currencySymbol), 14))
                    .append(padLeft(Totals.money(sale.lineTotals.get(i), sale.currencySymbol), 18))
                    .append('\n');
        }
        b.append(repeat('-', width)).append('\n');
        b.append(pad("Subtotal", Totals.money(sale.subtotal, sale.currencySymbol), width)).append('\n');
        if (sale.discount > 0) b.append(pad("Discount", "-" + Totals.money(sale.discount, sale.currencySymbol), width)).append('\n');
        if (sale.serviceCharge > 0) b.append(pad("Service charge", Totals.money(sale.serviceCharge, sale.currencySymbol), width)).append('\n');
        if (sale.vatAmount > 0) b.append(pad("VAT", Totals.money(sale.vatAmount, sale.currencySymbol), width)).append('\n');
        b.append(pad("TOTAL", Totals.money(sale.total, sale.currencySymbol), width)).append('\n');
        b.append(pad("Paid", Totals.money(sale.paid, sale.currencySymbol), width)).append('\n');
        b.append(pad("Change", Totals.money(sale.change, sale.currencySymbol), width)).append('\n');
        if (sale.note != null && sale.note.length() > 0) b.append("Note: ").append(sale.note).append('\n');
        b.append(repeat('-', width)).append('\n');
        String footer = sale.receiptFooter == null || sale.receiptFooter.length() == 0
                ? "Thank you for shopping with us." : sale.receiptFooter;
        b.append(center(footer, width)).append('\n');
        b.append(center("Powered by PowerPOS mobile", width)).append('\n');
        b.append(repeat('=', width)).append('\n');
        return b.toString();
    }

    private static void twoColumns(StringBuilder b, String left, String right) {
        String first = left == null ? "" : left;
        if (first.length() > 39) first = first.substring(0, 39);
        b.append(padRight(first, 40)).append(right == null ? "" : right).append('\n');
    }

    private static String padRight(String value, int width) {
        String text = value == null ? "" : value;
        StringBuilder b = new StringBuilder(text);
        while (b.length() < width) b.append(' ');
        return b.toString();
    }

    private static String padLeft(String value, int width) {
        String text = value == null ? "" : value;
        StringBuilder b = new StringBuilder();
        for (int i = text.length(); i < width; i++) b.append(' ');
        b.append(text);
        return b.toString();
    }

    private static String repeat(char c, int count) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < count; i++) b.append(c);
        return b.toString();
    }

    private static String shortDate(String value) {
        String text = value == null ? "" : value.trim();
        try {
            java.util.Date date = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(text);
            if (date != null) return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(date);
        } catch (Exception ignored) { }
        return text;
    }

    private static String center(String value, int width) {
        String text = value == null ? "" : value;
        if (text.length() >= width) return text;
        int left = (width - text.length()) / 2;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < left; i++) b.append(' ');
        b.append(text);
        return b.toString();
    }

    private static String pad(String left, String right, int width) {
        String l = left == null ? "" : left;
        String r = right == null ? "" : right;
        int spaces = width - l.length() - r.length();
        if (spaces < 1) spaces = 1;
        StringBuilder b = new StringBuilder(l);
        for (int i = 0; i < spaces; i++) b.append(' ');
        b.append(r);
        return b.toString();
    }
}
