package com.powerpos.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

final class ProductImageStore {
    private ProductImageStore() { }

    static Bitmap loadPreview(Context context, Uri uri, int max) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream first = context.getContentResolver().openInputStream(uri);
            if (first == null) return null;
            try { BitmapFactory.decodeStream(first, null, bounds); } finally { first.close(); }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > max * 2 || bounds.outHeight / sample > max * 2) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            InputStream input = context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            Bitmap bitmap;
            try { bitmap = BitmapFactory.decodeStream(input, null, options); }
            finally { input.close(); }
            if (bitmap == null) return null;
            if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
                float ratio = Math.min((float) max / bitmap.getWidth(), (float) max / bitmap.getHeight());
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * ratio)),
                        Math.max(1, Math.round(bitmap.getHeight() * ratio)), true);
                if (scaled != bitmap) bitmap.recycle();
                bitmap = scaled;
            }
            return bitmap;
        } catch (Exception ex) {
            return null;
        }
    }

    static String save(Context context, Uri uri, String description, String barcode) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream first = context.getContentResolver().openInputStream(uri);
        if (first == null) throw new Exception("The image could not be opened.");
        try { BitmapFactory.decodeStream(first, null, bounds); } finally { first.close(); }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new Exception("Unsupported image.");
        int sample = 1;
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        InputStream second = context.getContentResolver().openInputStream(uri);
        if (second == null) throw new Exception("The image could not be opened.");
        Bitmap bitmap;
        try { bitmap = BitmapFactory.decodeStream(second, null, options); }
        finally { second.close(); }
        if (bitmap == null) throw new Exception("Unsupported image.");
        int max = 1200;
        if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
            float ratio = Math.min((float) max / bitmap.getWidth(), (float) max / bitmap.getHeight());
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * ratio)),
                    Math.max(1, Math.round(bitmap.getHeight() * ratio)), true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        File directory = new File(context.getFilesDir(), "products");
        if (!directory.exists() && !directory.mkdirs()) throw new Exception("The product image folder could not be created.");
        String slug = ImageParser.slugify(description == null ? "product" : description);
        String code = ImageParser.slugify(barcode == null ? "item" : barcode);
        File target = new File(directory, "product-" + slug + "-" + code + "-" + System.currentTimeMillis() + ".jpg");
        OutputStream out = new FileOutputStream(target);
        try {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
        } finally {
            out.close();
            bitmap.recycle();
        }
        return target.getAbsolutePath();
    }
}
