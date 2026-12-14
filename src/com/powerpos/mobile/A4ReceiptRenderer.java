package com.powerpos.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A4 invoice-style receipt. Uses 1/100-inch units (827 x 1169) and paginates
 * long bills — the same layout structure as PowerPOS win's A4ReceiptRenderer.
 */
final class A4ReceiptRenderer {
    static final float PAGE_WIDTH = 827f;
    static final float PAGE_HEIGHT = 1169f;

    private static final float LEFT = 55f;
    private static final float WIDTH = PAGE_WIDTH - 110f;
    private static final float TOP = 52f;
    private static final float BOTTOM = PAGE_HEIGHT - 55f;
    private static final float ROW_HEIGHT = 26f;
    private static final float ROW_TOP = TOP + 132f;
    private static final float FOOTER_DIVIDER = BOTTOM - 52f;
    private static final float BAND_BOTTOM = FOOTER_DIVIDER - 12f;
    private static final float QR_SIZE = 110f;
    private static final float QR_LABEL_HEIGHT = 16f;
    private static final float QR_SMALL_LINE = 14f;

    private static final int INK = Color.rgb(17, 17, 17);
    private static final int MUTED = Color.rgb(91, 91, 91);
    private static final int RULE = Color.rgb(200, 200, 200);
    private static final int ROW_RULE = Color.rgb(237, 237, 237);

    private static final int ALIGN_LEFT = 0;
    private static final int ALIGN_CENTER = 1;
    private static final int ALIGN_RIGHT = 2;

    private final SaleResult sale;
    private final Paint regular = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int rowsPerPage;
    private final int pageCount;

    A4ReceiptRenderer(SaleResult sale) {
        this.sale = sale;
        regular.setTypeface(Theme.regular());
        bold.setTypeface(Theme.bold());
        rowsPerPage = Math.max(1, (int) Math.floor((rowLimit() - ROW_TOP) / ROW_HEIGHT));
        int lineCount = sale == null || sale.lineNames == null ? 0 : sale.lineNames.size();
        pageCount = Math.max(1, (int) Math.ceil(lineCount / (double) rowsPerPage));
    }

    int pageCount() { return pageCount; }
    int rowsPerPage() { return rowsPerPage; }

    void drawPage(Canvas canvas, int pageIndex) {
        if (sale == null || canvas == null) return;
        drawHeader(canvas);
        drawTableHeader(canvas);
        int lineCount = sale.lineNames == null ? 0 : sale.lineNames.size();
        int start = pageIndex * rowsPerPage;
        int end = Math.min(lineCount, start + rowsPerPage);
        float y = ROW_TOP;
        for (int i = start; i < end; i++) {
            String name = sale.lineNames.get(i);
            text(canvas, regular, name, 9.5f, INK, LEFT, y, WIDTH - 305f, ROW_HEIGHT, ALIGN_LEFT, true);
            text(canvas, regular, Totals.quantity(sale.lineQtys.get(i)), 9.5f, INK,
                    LEFT + WIDTH - 300f, y, 60f, ROW_HEIGHT, ALIGN_RIGHT, true);
            text(canvas, regular, Totals.money(sale.linePrices.get(i), sale.currencySymbol), 9.5f, INK,
                    LEFT + WIDTH - 235f, y, 115f, ROW_HEIGHT, ALIGN_RIGHT, true);
            text(canvas, bold, Totals.money(sale.lineTotals.get(i), sale.currencySymbol), 9.5f, INK,
                    LEFT + WIDTH - 115f, y, 115f, ROW_HEIGHT, ALIGN_RIGHT, true);
            y += ROW_HEIGHT;
            drawLine(canvas, LEFT, y, LEFT + WIDTH, ROW_RULE, 0.6f);
        }

        if (end < lineCount) {
            text(canvas, regular, "Continued on the next page…", 8.5f, MUTED,
                    LEFT, BAND_BOTTOM - 24f, WIDTH, 16f, ALIGN_CENTER, false);
            return;
        }

        drawTotals(canvas);
        drawLeftBlock(canvas);
        drawFooter(canvas);
    }

    // ------------------------------------------------------------ header ----

    private void drawHeader(Canvas canvas) {
        boolean hasLogo = ReceiptRenderer.drawShopImage(canvas,
                new RectF(LEFT, TOP, LEFT + 130f, TOP + 60f), sale.shopImagePath);
        if (!hasLogo) ReceiptRenderer.drawLogo(canvas, LEFT, TOP + 4f, 40f);
        float shopLeft = hasLogo ? LEFT + 145f : LEFT + 56f;
        float rightBlock = 300f;
        float shopWidth = Math.max(140f, LEFT + WIDTH - rightBlock - 12f - shopLeft);
        text(canvas, bold, sale.shopName, 16f, INK, shopLeft, TOP, shopWidth, 24f, ALIGN_LEFT, true);
        float y = TOP + 26f;
        if (sale.shopAddress != null && sale.shopAddress.length() > 0) {
            text(canvas, regular, sale.shopAddress, 8.5f, MUTED, shopLeft, y, shopWidth, 15f, ALIGN_LEFT, true);
            y += 15f;
        }
        if (sale.shopPhone != null && sale.shopPhone.length() > 0) {
            text(canvas, regular, "Tel " + sale.shopPhone, 8.5f, MUTED, shopLeft, y, shopWidth, 15f, ALIGN_LEFT, true);
            y += 15f;
        }
        text(canvas, bold, "RECEIPT", 20f, INK, LEFT + WIDTH - rightBlock, TOP, rightBlock, 24f, ALIGN_RIGHT, false);
        text(canvas, bold, sale.receiptNo, 10f, INK, LEFT + WIDTH - rightBlock, TOP + 28f, rightBlock, 16f, ALIGN_RIGHT, true);
        text(canvas, regular, formatDate(sale.createdAt), 9f, MUTED,
                LEFT + WIDTH - rightBlock, TOP + 46f, rightBlock, 15f, ALIGN_RIGHT, true);

        float headerBottom = Math.max(y, TOP + 62f) + 10f;
        drawLine(canvas, LEFT, headerBottom, LEFT + WIDTH, RULE, 0.8f);
        float metaY = headerBottom + 14f;
        String crew = sale.cashierName == null || sale.cashierName.length() == 0 ? "Team member" : sale.cashierName;
        String meta = "Served by " + crew + "   ·   Payment " + Totals.paymentLabel(sale.paymentMethod) +
                "   ·   Price level " + sale.priceTier;
        text(canvas, regular, meta, 9f, MUTED, LEFT, metaY, WIDTH, 16f, ALIGN_LEFT, true);
    }

    private void drawTableHeader(Canvas canvas) {
        float y = TOP + 110f;
        text(canvas, bold, "ITEM", 8f, MUTED, LEFT, y, WIDTH - 305f, 14f, ALIGN_LEFT, false);
        text(canvas, bold, "QTY", 8f, MUTED, LEFT + WIDTH - 300f, y, 60f, 14f, ALIGN_RIGHT, false);
        text(canvas, bold, "UNIT PRICE", 8f, MUTED, LEFT + WIDTH - 235f, y, 115f, 14f, ALIGN_RIGHT, false);
        text(canvas, bold, "AMOUNT", 8f, MUTED, LEFT + WIDTH - 115f, y, 115f, 14f, ALIGN_RIGHT, false);
        y += 16f;
        drawLine(canvas, LEFT, y, LEFT + WIDTH, RULE, 0.8f);
    }

    // ------------------------------------------------------------ totals ----

    private void drawTotals(Canvas canvas) {
        float tw = 320f;
        float tx = LEFT + WIDTH - tw;
        float y = BAND_BOTTOM - totalsHeight();
        y = totalRow(canvas, tx, y, tw, "Subtotal", Totals.money(sale.subtotal, sale.currencySymbol));
        if (sale.discount > 0) {
            y = totalRow(canvas, tx, y, tw, "Discount", "-" + Totals.money(sale.discount, sale.currencySymbol));
        }
        if (sale.serviceCharge > 0) {
            y = totalRow(canvas, tx, y, tw, "Service charge", Totals.money(sale.serviceCharge, sale.currencySymbol));
        }
        if (sale.vatAmount > 0) {
            y = totalRow(canvas, tx, y, tw, "VAT", Totals.money(sale.vatAmount, sale.currencySymbol));
        }
        y += 4f;
        drawLine(canvas, tx, y, tx + tw, RULE, 0.8f);
        y += 8f;
        text(canvas, bold, "TOTAL", 12f, INK, tx, y, tw / 2f, 26f, ALIGN_LEFT, false);
        text(canvas, bold, Totals.money(sale.total, sale.currencySymbol), 14f, INK,
                tx + tw / 2f, y, tw / 2f, 26f, ALIGN_RIGHT, true);
        y += 30f;
        y = totalRow(canvas, tx, y, tw, "Paid (" + Totals.paymentLabel(sale.paymentMethod) + ")",
                Totals.money(sale.paid, sale.currencySymbol));
        totalRow(canvas, tx, y, tw, "Change", Totals.money(sale.change, sale.currencySymbol));
    }

    private float totalRow(Canvas canvas, float left, float y, float width, String label, String value) {
        text(canvas, regular, label, 9.5f, MUTED, left, y, width * 0.6f, 18f, ALIGN_LEFT, true);
        text(canvas, bold, value, 9.5f, INK, left + width * 0.6f, y, width * 0.4f, 18f, ALIGN_RIGHT, true);
        return y + 20f;
    }

    private float totalsHeight() {
        int normalRows = 1;
        if (sale.discount > 0) normalRows++;
        if (sale.serviceCharge > 0) normalRows++;
        if (sale.vatAmount > 0) normalRows++;
        return normalRows * 20f + 4f + 8f + 30f + 20f + 20f;
    }

    // --------------------------------------------------------- left block ----

    private void drawLeftBlock(Canvas canvas) {
        float tw = 320f;
        float leftWidth = WIDTH - tw - 20f;
        boolean hasNote = sale.note != null && sale.note.length() > 0;
        boolean hasQr = ReceiptRenderer.needsQr(sale);
        float qrTop = -1f;
        float noteTop = -1f;
        if (hasQr) {
            qrTop = BAND_BOTTOM - qrBlockHeight();
            if (hasNote) noteTop = qrTop - 8f - noteHeight();
        } else if (hasNote) {
            noteTop = BAND_BOTTOM - noteHeight();
        }
        if (hasNote) {
            text(canvas, regular, "Note: " + sale.note, 8.5f, MUTED, LEFT, noteTop, leftWidth, noteHeight(), ALIGN_LEFT, true);
        }
        if (!hasQr) return;
        String payload = PromptPay.buildPayload(sale.promptPayId, sale.total);
        Bitmap qr = payload == null ? null : PromptPay.createQr(payload, 400);
        float qrLeft = LEFT + (leftWidth - QR_SIZE) / 2f;
        if (qr != null) {
            canvas.drawBitmap(qr, null, new RectF(qrLeft, qrTop, qrLeft + QR_SIZE, qrTop + QR_SIZE), null);
            qr.recycle();
        }
        float labelY = qrTop + QR_SIZE + 2f;
        text(canvas, bold, "PromptPay  ·  scan to pay", 9f, INK, LEFT, labelY, leftWidth, QR_LABEL_HEIGHT, ALIGN_CENTER, false);
        labelY += QR_LABEL_HEIGHT;
        PromptPayAccount account = PromptPay.parse(sale.promptPayId);
        if (account != null) {
            text(canvas, regular, account.display, 8f, MUTED, LEFT, labelY, leftWidth, QR_SMALL_LINE, ALIGN_CENTER, false);
            labelY += QR_SMALL_LINE;
        }
        if (sale.promptPayName != null && sale.promptPayName.length() > 0) {
            text(canvas, regular, sale.promptPayName, 8f, MUTED, LEFT, labelY, leftWidth, QR_SMALL_LINE, ALIGN_CENTER, true);
        }
    }

    private float qrBlockHeight() {
        return QR_SIZE + 2f + QR_LABEL_HEIGHT + qrLineCount() * QR_SMALL_LINE;
    }

    private int qrLineCount() {
        int count = 0;
        PromptPayAccount account = PromptPay.parse(sale.promptPayId);
        if (account != null) count++;
        if (sale.promptPayName != null && sale.promptPayName.length() > 0) count++;
        return count;
    }

    private float noteHeight() {
        return sale.note != null && sale.note.length() > 0 ? 20f : 0f;
    }

    private float bandHeight() {
        float totals = totalsHeight();
        float leftHeight = 0f;
        if (ReceiptRenderer.needsQr(sale)) leftHeight += qrBlockHeight();
        if (noteHeight() > 0f) {
            if (leftHeight > 0f) leftHeight += 8f;
            leftHeight += noteHeight();
        }
        return Math.max(totals, leftHeight);
    }

    private float rowLimit() {
        return BAND_BOTTOM - bandHeight() - 12f;
    }

    private void drawFooter(Canvas canvas) {
        drawLine(canvas, LEFT, FOOTER_DIVIDER, LEFT + WIDTH, RULE, 0.8f);
        String footer = sale.receiptFooter == null || sale.receiptFooter.length() == 0
                ? "Thank you for shopping with us." : sale.receiptFooter;
        text(canvas, bold, footer, 9.5f, INK, LEFT, FOOTER_DIVIDER + 8f, WIDTH, 18f, ALIGN_CENTER, true);
        text(canvas, regular, "Powered by PowerPOS mobile", 8f, MUTED,
                LEFT, FOOTER_DIVIDER + 28f, WIDTH, 14f, ALIGN_CENTER, false);
    }

    // ----------------------------------------------------------- helpers ----

    private void drawLine(Canvas canvas, float left, float y, float right, int color, float width) {
        line.setStyle(Paint.Style.STROKE);
        line.setColor(color);
        line.setStrokeWidth(width);
        canvas.drawLine(left, y, right, y, line);
    }

    private static void text(Canvas canvas, Paint paint, String value, float pointSize, int color,
                             float left, float top, float width, float height, int align, boolean ellipsis) {
        if (width <= 0.5f || height <= 0.5f) return;
        paint.setTextSize(pointSize * 100f / 72f);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(align == ALIGN_CENTER ? Paint.Align.CENTER
                : align == ALIGN_RIGHT ? Paint.Align.RIGHT : Paint.Align.LEFT);
        String shown = value == null ? "" : value;
        if (ellipsis) shown = fit(shown, paint, width);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float baseline = top + (height - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent;
        float x = align == ALIGN_CENTER ? left + width / 2f : align == ALIGN_RIGHT ? left + width : left;
        canvas.drawText(shown, x, baseline, paint);
    }

    private static String fit(String value, Paint paint, float width) {
        if (paint.measureText(value) <= width) return value;
        String ellipsis = "…";
        String text = value;
        while (text.length() > 1 && paint.measureText(text + ellipsis) > width) {
            text = text.substring(0, text.length() - 1);
        }
        return text.trim() + ellipsis;
    }

    private static String formatDate(String raw) {
        String value = raw == null ? "" : raw.trim();
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(value);
            if (date != null) return new SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US).format(date);
        } catch (Exception ignored) { }
        return value;
    }
}
