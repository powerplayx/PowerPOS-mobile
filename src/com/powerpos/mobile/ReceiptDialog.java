package com.powerpos.mobile;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Locale;

final class ReceiptDialog {
    private ReceiptDialog() { }

    static void show(final Activity activity, final SaleResult sale) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Receipt", sale.receiptNo + "   |   " + Totals.money(sale.total, sale.currencySymbol));

        FrameLayoutCard card = new FrameLayoutCard(activity);
        ReceiptView receipt = new ReceiptView(activity, sale);
        card.addView(receipt, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = Ui.scroll(activity, card);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(scroll, scrollLp);

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        buttonsLp.topMargin = Theme.dp(activity, 10);
        TextView save = Theme.outlineButton(activity, "Save copy");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    File dir = activity.getExternalFilesDir("receipts");
                    if (dir == null) dir = new File(activity.getFilesDir(), "receipts");
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, "receipt-" + sale.receiptNo.replaceAll("[^A-Za-z0-9_-]", "-") + ".txt");
                    OutputStream out = new FileOutputStream(file);
                    try {
                        out.write(ReceiptRenderer.buildText(sale).getBytes("UTF-8"));
                    } finally {
                        out.close();
                    }
                    Ui.toast(activity, "Saved to " + file.getAbsolutePath());
                } catch (Exception ex) {
                    Ui.toast(activity, "Could not save: " + ex.getMessage());
                }
            }
        });
        TextView print = Theme.primaryButton(activity, "Print");
        print.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { print(activity, sale); }
        });
        TextView close = Theme.softButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        buttons.addView(save, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.2f));
        LinearLayout.LayoutParams printLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f);
        printLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(print, printLp);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 0.8f);
        closeLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(close, closeLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }

    private static void print(Activity activity, SaleResult sale) {
        try {
            PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
            if (manager == null) {
                Ui.toast(activity, "Printing is not available on this device.");
                return;
            }
            manager.print("PowerPOS receipt " + sale.receiptNo, new ReceiptPrintAdapter(activity, sale), null);
        } catch (Exception ex) {
            Ui.toast(activity, "Could not print: " + ex.getMessage());
        }
    }

    private static class ReceiptView extends View {
        private final SaleResult sale;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ReceiptView(Context context, SaleResult sale) {
            super(context);
            this.sale = sale;
            setBackgroundColor(Color.WHITE);
            setPadding(Theme.dp(context, 14), Theme.dp(context, 14), Theme.dp(context, 14), Theme.dp(context, 14));
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (width <= 0) width = Theme.dp(getContext(), 320);
            int content = Math.max(1, width - getPaddingLeft() - getPaddingRight());
            float designHeight = ReceiptRenderer.measure(sale);
            int height = Math.round(designHeight * content / 280f) + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(width, height);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int content = getWidth() - getPaddingLeft() - getPaddingRight();
            float scale = content / 280f;
            canvas.save();
            canvas.translate(getPaddingLeft(), getPaddingTop());
            canvas.scale(scale, scale);
            ReceiptRenderer.draw(canvas, 0, 0, 280, sale);
            canvas.restore();
        }
    }

    private static class FrameLayoutCard extends android.widget.FrameLayout {
        FrameLayoutCard(Context context) {
            super(context);
            setBackground(Theme.background(Color.WHITE, 14, context));
            setElevation(Theme.dp(context, 1));
            setPadding(Theme.dp(context, 2), Theme.dp(context, 2), Theme.dp(context, 2), Theme.dp(context, 2));
        }
    }

    private static class ReceiptPrintAdapter extends PrintDocumentAdapter {
        private final Activity activity;
        private final SaleResult sale;
        private PrintAttributes attributes;

        ReceiptPrintAdapter(Activity activity, SaleResult sale) {
            this.activity = activity;
            this.sale = sale;
        }

        @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                       CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
            attributes = newAttributes;
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("PowerPOS-" + sale.receiptNo + ".pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build();
            callback.onLayoutFinished(info, true);
        }

        @Override public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                      CancellationSignal cancellationSignal, WriteResultCallback callback) {
            int width = (int) Math.round(80.0 / 25.4 * 72.0);
            float designHeight = ReceiptRenderer.measure(sale);
            int contentWidth = (int) Math.round(72.0 / 25.4 * 72.0);
            float scale = contentWidth / 280f;
            int height = Math.max(200, Math.round(designHeight * scale + 2 * (4.0f / 25.4f * 72f)));
            PrintedPdfDocument document = new PrintedPdfDocument(activity, attributes == null
                    ? new PrintAttributes.Builder().build() : attributes);
            try {
                PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(width, height, 1).create();
                PdfDocument.Page page = document.startPage(info);
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                canvas.save();
                canvas.translate(4.0f / 25.4f * 72f, 4.0f / 25.4f * 72f);
                canvas.scale(scale, scale);
                ReceiptRenderer.draw(canvas, 0, 0, 280, sale);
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
