package com.powerpos.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

final class LogoStore {
    private LogoStore() { }

    static Bitmap load(String path, int maxSize) {
        if (path == null || path.length() == 0 || !new File(path).exists()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > maxSize * 2 || bounds.outHeight / sample > maxSize * 2) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeFile(path, options);
            if (bitmap == null) return null;
            if (bitmap.getWidth() > maxSize || bitmap.getHeight() > maxSize) {
                float ratio = Math.min((float) maxSize / bitmap.getWidth(), (float) maxSize / bitmap.getHeight());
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

    static String save(Context context, Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream first = context.getContentResolver().openInputStream(uri);
        if (first == null) throw new Exception("The image could not be opened.");
        try { BitmapFactory.decodeStream(first, null, bounds); } finally { first.close(); }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new Exception("Unsupported image.");
        int sample = 1;
        while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        InputStream second = context.getContentResolver().openInputStream(uri);
        if (second == null) throw new Exception("The image could not be opened.");
        Bitmap bitmap;
        try { bitmap = BitmapFactory.decodeStream(second, null, options); }
        finally { second.close(); }
        if (bitmap == null) throw new Exception("Unsupported image.");
        int max = 512;
        if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
            float ratio = Math.min((float) max / bitmap.getWidth(), (float) max / bitmap.getHeight());
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * ratio)),
                    Math.max(1, Math.round(bitmap.getHeight() * ratio)), true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        File target = new File(context.getFilesDir(), "shop-logo.png");
        OutputStream out = new FileOutputStream(target);
        try {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } finally {
            out.close();
            bitmap.recycle();
        }
        return target.getAbsolutePath();
    }
}
