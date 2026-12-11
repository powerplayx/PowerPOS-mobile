package com.powerpos.mobile;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.pdf.PrintedPdfDocument;

import java.io.OutputStream;
import java.util.List;

final class PreSaleBillPrinter {
    private PreSaleBillPrinter() { }

    static void print(Activity activity, Shop shop, User user, List<CartLine> lines, double discount) {
        if (lines == null || lines.isEmpty()) {
            Ui.toast(activity, "Add at least one product before printing a bill.");
            return;
        }
        OrderTotals totals = Totals.compute(Totals.subtotal(lines, user == null ? 1 : user.priceTier), discount,
                shop.serviceChargePercent, shop.vatPercent);
        try {
            PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
            if (manager == null) {
                Ui.toast(activity, "Printing is not available on this device.");
                return;
            }
            manager.print("PowerPOS pre-sale bill", new Adapter(activity, shop, user, lines, totals), null);
        } catch (Exception ex) {
            Ui.toast(activity, "Could not print: " + ex.getMessage());
        }
    }

    private static class Adapter extends PrintDocumentAdapter {
        private final Activity activity;
        private final Shop shop;
        private final User user;
        private final List<CartLine> lines;
        private final OrderTotals totals;
        private PrintAttributes attributes;

        Adapter(Activity activity, Shop shop, User user, List<CartLine> lines, OrderTotals totals) {
            this.activity = activity;
            this.shop = shop;
            this.user = user;
            this.lines = lines;
            this.totals = totals;
        }

        @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                       CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
            attributes = newAttributes;
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("PowerPOS-pre-sale-bill.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build();
            callback.onLayoutFinished(info, true);
        }

        @Override public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                      CancellationSignal cancellationSignal, WriteResultCallback callback) {
            int width = (int) Math.round(80.0 / 25.4 * 72);
            float designHeight = PreSaleBillRenderer.measure(shop, lines, totals);
            int contentWidth = (int) Math.round(72.0 / 25.4 * 72);
            float scale = contentWidth / 280f;
            int height = Math.max(220, Math.round(designHeight * scale + 2 * (4f / 25.4f * 72f)));
            PrintedPdfDocument document = new PrintedPdfDocument(activity, attributes == null
                    ? new PrintAttributes.Builder().build() : attributes);
            try {
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(width, height, 1).create();
                PdfDocument.Page page = document.startPage(pageInfo);
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                canvas.save();
                canvas.translate(4f / 25.4f * 72f, 4f / 25.4f * 72f);
                canvas.scale(scale, scale);
                PreSaleBillRenderer.draw(canvas, shop, user, lines, totals, 0, 0, 280);
                canvas.restore();
                document.finishPage(page);
                OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(destination);
                try {
                    document.writeTo(out);
                } finally {
                    out.close();
                }
                callback.onWriteFinished(new PageRange[] { PageRange.ALL_PAGES });
            } catch (Exception ex) {
                callback.onWriteFailed(ex.getMessage());
            } finally {
                document.close();
            }
        }
    }
}
