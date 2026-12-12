package com.powerpos.mobile;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.LruCache;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;

import java.util.EnumMap;
import java.util.Map;

/** Renders product barcodes as crisp Code 128 graphics. */
final class BarcodeRenderer {
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>(12 * 1024 * 1024) {
                @Override protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private BarcodeRenderer() { }

    static Bitmap code128(String value, int width, int height) {
        if (value == null || value.trim().length() == 0) return null;
        String key = value + ":" + width + "x" + height;
        Bitmap cached = CACHE.get(key);
        if (cached != null) return cached;
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<EncodeHintType, Object>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 10);
            hints.put(EncodeHintType.CODE128_COMPACT, Boolean.FALSE);
            BitMatrix matrix = new Code128Writer().encode(
                    value, BarcodeFormat.CODE_128, width, height, hints);
            int matrixWidth = matrix.getWidth();
            int matrixHeight = matrix.getHeight();
            int[] pixels = new int[matrixWidth * matrixHeight];
            for (int y = 0; y < matrixHeight; y++) {
                int row = y * matrixWidth;
                for (int x = 0; x < matrixWidth; x++) {
                    pixels[row + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            Bitmap bitmap = Bitmap.createBitmap(pixels, matrixWidth, matrixHeight, Bitmap.Config.ARGB_8888);
            CACHE.put(key, bitmap);
            return bitmap;
        } catch (Exception ex) {
            return null;
        }
    }
}
