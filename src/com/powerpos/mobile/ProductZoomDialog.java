package com.powerpos.mobile;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;

import java.util.EnumMap;
import java.util.Map;

/** Expanded product view with a large picture and readable barcode. */
final class ProductZoomDialog {
    private ProductZoomDialog() { }

    static void show(Activity activity, Product product, int tier) {
        if (activity == null || product == null) return;
        final Ui.Sheet sheet = Ui.sheet(activity, 0.88f);
        Ui.header(activity, sheet.body, product.description,
                Totals.money(product.priceForTier(tier), "\u0E3F") + "   |   "
                        + Totals.quantityWithUnit(product.qty, product.unit));

        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Theme.SURFACE_SOFT);
        Bitmap bitmap = ImageLoader.load(product.imagePath, 1000, 760);
        if (bitmap != null) {
            image.setImageBitmap(bitmap);
        } else {
            TextView empty = Theme.text(activity, "No product picture", 11f, Theme.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            LinearLayout placeholder = Theme.column(activity);
            placeholder.setGravity(Gravity.CENTER);
            placeholder.setBackgroundColor(Theme.SURFACE_SOFT);
            placeholder.addView(empty);
            LinearLayout.LayoutParams placeholderLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 260));
            placeholderLp.topMargin = Theme.dp(activity, 10);
            sheet.body.addView(placeholder, placeholderLp);
        }
        if (bitmap != null) {
            LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 300));
            imageLp.topMargin = Theme.dp(activity, 10);
            sheet.body.addView(image, imageLp);
        }

        TextView barcodeLabel = Ui.label(activity, "Barcode");
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(barcodeLabel, labelLp);

        String code = product.barcode == null ? "" : product.barcode.trim();
        TextView barcode = Theme.text(activity, code.length() == 0 ? "No barcode" : code,
                code.length() == 0 ? 12f : 17f, Theme.INK, true);
        barcode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        barcode.setTextIsSelectable(true);
        barcode.setGravity(Gravity.CENTER);
        barcode.setPadding(Theme.dp(activity, 14), Theme.dp(activity, 12),
                Theme.dp(activity, 14), Theme.dp(activity, 12));
        barcode.setBackground(Theme.border(Theme.SURFACE_SOFT, Theme.LINE, 12, activity));
        LinearLayout.LayoutParams barcodeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barcodeLp.topMargin = Theme.dp(activity, 5);
        sheet.body.addView(barcode, barcodeLp);

        if (code.length() > 0) {
            Bitmap bars = barcodeBitmap(code);
            if (bars != null) {
                ImageView barcodeImage = new ImageView(activity);
                barcodeImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
                barcodeImage.setBackgroundColor(Color.WHITE);
                barcodeImage.setImageBitmap(bars);
                LinearLayout.LayoutParams barsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 86));
                barsLp.topMargin = Theme.dp(activity, 6);
                sheet.body.addView(barcodeImage, barsLp);
            }
        }

        TextView hint = Theme.text(activity, "Tap and hold the barcode to copy it.",
                9f, Theme.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Theme.dp(activity, 5);
        sheet.body.addView(hint, hintLp);

        Ui.closeButton(activity, sheet.body, sheet, "Close");
        sheet.show();
    }

    private static Bitmap barcodeBitmap(String value) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<EncodeHintType, Object>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 8);
            BitMatrix matrix = new Code128Writer().encode(
                    value, BarcodeFormat.CODE_128, 900, 180, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    pixels[row + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        } catch (Exception ex) {
            return null;
        }
    }
}
