package com.powerpos.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class PreSaleBillRenderer {
    private PreSaleBillRenderer() { }

    static boolean needsQr(Shop shop) {
        return shop != null && PromptPay.parse(shop.promptPayId) != null;
    }

    static float measure(Shop shop, List<CartLine> lines, OrderTotals totals) {
        List<OrderGroup> groups = OrderGroups.group(lines);
        float height = 218f + groups.size() * 42f + 148f;
        if (shop != null && shop.separateOrder) height += groups.size() * 13f;
        if (shop != null && shop.imagePath != null && shop.imagePath.length() > 0 && new java.io.File(shop.imagePath).exists()) height += 16f;
        if (needsQr(shop)) height += 220f;
        return height;
    }

    static void draw(Canvas canvas, Shop shop, User user, List<CartLine> lines,
                     OrderTotals totals, float left, float top, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Theme.regular());
        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        bold.setTypeface(Theme.bold());
        int ink = Color.rgb(17, 17, 17);
        int muted = Color.rgb(102, 102, 102);
        float y = top;

        boolean hasLogo = shop != null && shop.imagePath != null && shop.imagePath.length() > 0
                && new java.io.File(shop.imagePath).exists();
        float logoWidth = hasLogo ? 150f : 30f;
        float logoHeight = hasLogo ? 46f : 30f;
        RectF logoRect = new RectF(left + (width - logoWidth) / 2f, y,
                left + (width + logoWidth) / 2f, y + logoHeight);
        if (!drawShopImage(canvas, logoRect, shop == null ? "" : shop.imagePath)) {
            drawBrandMark(canvas, left + width / 2f - 15f, y, 30f);
            logoHeight = 30f;
        }
        y += logoHeight + 8f;
        text(canvas, safe(shop.name), bold, 12.5f, ink, left, y, width, 22, Align.CENTER);
        y += 22f;
        if (shop.address != null && shop.address.length() > 0) {
            text(canvas, shop.address, paint, 8f, muted, left, y, width, 15, Align.CENTER);
            y += 15f;
        }
        if (shop.phone != null && shop.phone.length() > 0) {
            text(canvas, "Tel " + shop.phone, paint, 8f, muted, left, y, width, 15, Align.CENTER);
            y += 15f;
        }
        y += 3f;
        text(canvas, "PRE-SALE BILL", bold, 11f, Theme.BRAND, left, y, width, 19, Align.CENTER);
        y += 17f;
        text(canvas, "Customer copy  ·  not a receipt", paint, 7.8f, muted, left, y, width, 13, Align.CENTER);
        y += 15f;
        y = dashed(canvas, paint, left, y, width, muted);

        y = meta(canvas, paint, bold, left, y, width, "Date",
                new SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US).format(new Date()), ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Served by", user == null ? "Staff" : user.fullName, ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Price level", "Price " + (user == null ? 1 : user.priceTier), ink, muted);
        y = meta(canvas, paint, bold, left, y, width, "Items", Totals.quantity(itemCount(lines)), ink, muted);
        y += 3f;
        y = dashed(canvas, paint, left, y, width, muted);

        int tier = user == null ? 1 : user.priceTier;
        List<OrderGroup> groups = OrderGroups.group(lines);
        for (int i = 0; i < groups.size(); i++) {
            OrderGroup group = groups.get(i);
            double price = group.product.priceForTier(tier);
            double total = Totals.round2(price * group.qty);
            text(canvas, fit(group.product.description, bold, 9f, width - 92f), bold, 9f, ink,
                    left, y, width - 92f, 18, Align.LEFT);
            text(canvas, Totals.money(total, shop.currencySymbol), bold, 9f, ink,
                    left + width - 92f, y, 92f, 18, Align.RIGHT);
            y += 19f;
            text(canvas, Totals.quantityWithUnit(group.qty, group.product.unit) + " x " + Totals.money(price, shop.currencySymbol),
                    paint, 8f, muted, left, y, width, 15, Align.LEFT);
            y += 22f;
            String times = shop.separateOrder ? OrderGroups.timesLabel(group) : "";
            if (times.length() > 0) {
                text(canvas, "Ordered " + times, paint, 7.5f, muted, left, y, width, 13, Align.LEFT);
                y += 13f;
            }
        }

        y = dashed(canvas, paint, left, y, width, muted);
        y = total(canvas, paint, bold, left, y, width, "Subtotal", Totals.money(totals.subtotal, shop.currencySymbol), ink, muted);
        if (totals.discount > 0) y = total(canvas, paint, bold, left, y, width, "Discount", "-" + Totals.money(totals.discount, shop.currencySymbol), ink, muted);
        if (totals.serviceCharge > 0) y = total(canvas, paint, bold, left, y, width, "Service charge", Totals.money(totals.serviceCharge, shop.currencySymbol), ink, muted);
        if (totals.vatAmount > 0) y = total(canvas, paint, bold, left, y, width, "VAT", Totals.money(totals.vatAmount, shop.currencySymbol), ink, muted);
        y += 3f;
        text(canvas, "TOTAL", bold, 12f, ink, left, y, width / 2f, 24, Align.LEFT);
        text(canvas, Totals.money(totals.total, shop.currencySymbol), bold, 14f, ink,
                left + width / 2f, y, width / 2f, 24, Align.RIGHT);
        y += 28f;
        y = dashed(canvas, paint, left, y, width, muted);
        text(canvas, "Please pay at the counter.", bold, 9f, ink, left, y, width, 18, Align.CENTER);
        y += 17f;
        text(canvas, "Keep this bill for your order.", paint, 8f, muted, left, y, width, 14, Align.CENTER);
        y += 18f;

        if (needsQr(shop)) {
            y = dashed(canvas, paint, left, y, width, muted);
            String payload = PromptPay.buildPayload(shop.promptPayId, totals.total);
            Bitmap qr = payload == null ? null : PromptPay.createQr(payload, 600);
            float size = 132f;
            if (qr != null) {
                canvas.drawBitmap(qr, null, new RectF(left + (width - size) / 2f, y, left + (width + size) / 2f, y + size), null);
                qr.recycle();
                y += size + 5f;
            }
            text(canvas, "PromptPay  ·  scan to pay", bold, 9f, ink, left, y, width, 18, Align.CENTER);
            y += 16f;
            PromptPayAccount account = PromptPay.parse(shop.promptPayId);
            if (account != null) {
                text(canvas, account.display, paint, 8f, muted, left, y, width, 14, Align.CENTER);
                y += 13f;
            }
            if (shop.promptPayName != null && shop.promptPayName.length() > 0) {
                text(canvas, shop.promptPayName, paint, 8f, muted, left, y, width, 14, Align.CENTER);
            }
        }
    }

    private static double itemCount(List<CartLine> lines) {
        double count = 0;
        for (CartLine line : lines) count += line.qty;
        return count;
    }

    private static boolean drawShopImage(Canvas canvas, RectF bounds, String path) {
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

    private static void drawBrandMark(Canvas canvas, float left, float top, float size) {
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

    private static float total(Canvas c, Paint paint, Paint bold, float left, float y, float width,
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
        paint.setTextAlign(align == Align.CENTER ? Paint.Align.CENTER : align == Align.RIGHT ? Paint.Align.RIGHT : Paint.Align.LEFT);
        float x = align == Align.CENTER ? left + width / 2f : align == Align.RIGHT ? left + width : left;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = top + (height - (fm.descent - fm.ascent)) / 2f - fm.ascent;
        c.drawText(value == null ? "" : value, x, baseline, paint);
    }

    private static String fit(String value, Paint paint, float size, float width) {
        String text = value == null ? "" : value;
        paint.setTextSize(size);
        if (paint.measureText(text) <= width) return text;
        String dots = "...";
        while (text.length() > 1 && paint.measureText(text + dots) > width) text = text.substring(0, text.length() - 1);
        return text.trim() + dots;
    }

    private static String safe(String value) { return value == null ? "" : value; }
}
