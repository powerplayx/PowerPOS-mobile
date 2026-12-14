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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

final class ReceiptDialog {
    private ReceiptDialog() { }

    static void show(final Activity activity, final SaleResult sale) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Receipt", sale.receiptNo + "   |   " + Totals.money(sale.total, sale.currencySymbol));
        TextView hint = Theme.text(activity,
                "Print on an 80 mm thermal printer or as an A4 sheet · save a text copy",
                8.5f, Theme.MUTED, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Theme.dp(activity, 4);
        sheet.body.addView(hint, hintLp);

        final boolean[] a4Choice = { ReceiptPaperStyle.isA4(activity) };

        LinearLayout paperRow = Theme.row(activity);
        paperRow.setPadding(0, Theme.dp(activity, 8), 0, 0);
        TextView paperLabel = Ui.label(activity, "Paper");
        paperRow.addView(paperLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.32f));
        RadioGroup paperGroup = new RadioGroup(activity);
        paperGroup.setOrientation(RadioGroup.HORIZONTAL);
        final RadioButton thermalChoice = new RadioButton(activity);
        thermalChoice.setId(View.generateViewId());
        thermalChoice.setText("80 mm thermal");
        thermalChoice.setTextSize(10f);
        thermalChoice.setTextColor(Theme.INK_SOFT);
        final RadioButton a4ChoiceButton = new RadioButton(activity);
        a4ChoiceButton.setId(View.generateViewId());
        a4ChoiceButton.setText("A4 sheet");
        a4ChoiceButton.setTextSize(10f);
        a4ChoiceButton.setTextColor(Theme.INK_SOFT);
        paperGroup.addView(thermalChoice);
        paperGroup.addView(a4ChoiceButton);
        paperRow.addView(paperGroup, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.body.addView(paperRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (a4Choice[0]) a4ChoiceButton.setChecked(true); else thermalChoice.setChecked(true);

        FrameLayoutCard card = new FrameLayoutCard(activity);
        final ReceiptView receipt = new ReceiptView(activity, sale);
        receipt.setA4(a4Choice[0]);
        card.addView(receipt, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ScrollView scroll = Ui.scroll(activity, card);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(scroll, scrollLp);

        paperGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                boolean isA4 = checkedId == a4ChoiceButton.getId();
                a4Choice[0] = isA4;
                ReceiptPaperStyle.setA4(activity, isA4);
                receipt.setA4(isA4);
                receipt.requestLayout();
                scroll.post(new Runnable() {
                    @Override public void run() { scroll.scrollTo(0, 0); }
                });
            }
        });

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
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
                        String text = a4Choice[0]
                                ? ReceiptRenderer.buildTextA4(sale)
                                : ReceiptRenderer.buildText(sale);
                        out.write(text.getBytes("UTF-8"));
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
            @Override public void onClick(View v) { print(activity, sale, a4Choice[0]); }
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

    private static void print(Activity activity, SaleResult sale, boolean a4) {
        try {
            PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
            if (manager == null) {
                Ui.toast(activity, "Printing is not available on this device.");
                return;
            }
            PrintAttributes attributes = null;
            if (a4) {
                attributes = new PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setResolution(new PrintAttributes.Resolution("300dpi", "300 dpi", 300, 300))
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build();
            }
            String jobName = "PowerPOS receipt " + sale.receiptNo + (a4 ? " (A4)" : " (80 mm)");
            manager.print(jobName, new ReceiptPrintAdapter(activity, sale, a4), attributes);
        } catch (Exception ex) {
            Ui.toast(activity, "Could not print: " + ex.getMessage());
        }
    }

    private static class ReceiptView extends View {
        private final SaleResult sale;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final A4ReceiptRenderer a4Renderer;
        private boolean a4;

        ReceiptView(Context context, SaleResult sale) {
            super(context);
            this.sale = sale;
            this.a4Renderer = new A4ReceiptRenderer(sale);
            setBackgroundColor(Color.WHITE);
            setPadding(Theme.dp(context, 14), Theme.dp(context, 14), Theme.dp(context, 14), Theme.dp(context, 14));
        }

        void setA4(boolean value) {
            if (a4 == value) return;
            a4 = value;
            requestLayout();
            invalidate();
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (width <= 0) width = Theme.dp(getContext(), 320);
            int content = Math.max(1, width - getPaddingLeft() - getPaddingRight());
            if (a4) {
                int height = Math.round(content * A4ReceiptRenderer.PAGE_HEIGHT / A4ReceiptRenderer.PAGE_WIDTH)
                        + getPaddingTop() + getPaddingBottom();
                setMeasuredDimension(width, height);
                return;
            }
            float designHeight = ReceiptRenderer.measure(sale);
            int height = Math.round(designHeight * content / 280f) + getPaddingTop() + getPaddingBottom();
            setMeasuredDimension(width, height);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int content = getWidth() - getPaddingLeft() - getPaddingRight();
            if (a4) {
                float scale = content / A4ReceiptRenderer.PAGE_WIDTH;
                canvas.save();
                canvas.translate(getPaddingLeft(), getPaddingTop());
                canvas.scale(scale, scale);
                a4Renderer.drawPage(canvas, 0);
                canvas.restore();
                return;
            }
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
        private final boolean a4;
        private PrintAttributes attributes;

        ReceiptPrintAdapter(Activity activity, SaleResult sale, boolean a4) {
            this.activity = activity;
            this.sale = sale;
            this.a4 = a4;
        }

        @Override public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                       CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
            attributes = newAttributes;
            if (cancellationSignal.isCanceled()) {
                callback.onLayoutCancelled();
                return;
            }
            int pages = a4 ? new A4ReceiptRenderer(sale).pageCount() : 1;
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("PowerPOS-" + sale.receiptNo + (a4 ? "-A4.pdf" : ".pdf"))
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pages)
                    .build();
            callback.onLayoutFinished(info, true);
        }

        @Override public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                      CancellationSignal cancellationSignal, WriteResultCallback callback) {
            if (a4) {
                writeA4(destination, callback);
                return;
            }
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

        private void writeA4(ParcelFileDescriptor destination, WriteResultCallback callback) {
            PdfDocument document = new PdfDocument();
            try {
                A4ReceiptRenderer renderer = new A4ReceiptRenderer(sale);
                int pages = renderer.pageCount();
                float scale = Math.min(595f / A4ReceiptRenderer.PAGE_WIDTH, 842f / A4ReceiptRenderer.PAGE_HEIGHT);
                for (int i = 0; i < pages; i++) {
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(595, 842, i + 1).create();
                    PdfDocument.Page page = document.startPage(info);
                    Canvas canvas = page.getCanvas();
                    canvas.drawColor(Color.WHITE);
                    canvas.save();
                    canvas.translate((595f - A4ReceiptRenderer.PAGE_WIDTH * scale) / 2f,
                            (842f - A4ReceiptRenderer.PAGE_HEIGHT * scale) / 2f);
                    canvas.scale(scale, scale);
                    renderer.drawPage(canvas, i);
                    canvas.restore();
                    document.finishPage(page);
                }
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
