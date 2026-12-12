package com.powerpos.mobile;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Built-in camera scanner for product barcodes and QR codes. */
public final class ScanActivity extends Activity implements SurfaceHolder.Callback {
    public static final String EXTRA_BARCODE = "barcode";
    private static final int REQ_CAMERA = 91;

    private SurfaceView preview;
    private Camera camera;
    private MultiFormatReader reader;
    private volatile boolean decoding;
    private long lastDecodeAt;
    private TextView status;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        preview = new SurfaceView(this);
        preview.getHolder().addCallback(this);
        root.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = Theme.text(this, "Scan barcode or QR", 15f, Color.WHITE, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(Theme.dp(this, 18), 0, 0, 0);
        FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 56));
        titleLp.gravity = Gravity.TOP;
        root.addView(title, titleLp);

        TextView close = Theme.text(this, "\u00D7", 26f, Color.WHITE, false);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(
                Theme.dp(this, 56), Theme.dp(this, 56));
        closeLp.gravity = Gravity.TOP | Gravity.RIGHT;
        root.addView(close, closeLp);

        status = Theme.text(this, "Point the camera at the product barcode or QR code.",
                10f, Color.WHITE, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(Theme.dp(this, 20), 0, Theme.dp(this, 20), 0);
        FrameLayout.LayoutParams statusLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 54));
        statusLp.gravity = Gravity.BOTTOM;
        root.addView(status, statusLp);
        setContentView(root);

        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { android.Manifest.permission.CAMERA }, REQ_CAMERA);
        } else {
            reader = createReader();
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_CAMERA) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            reader = createReader();
            if (preview.getHolder().getSurface().isValid()) openCamera();
        } else {
            Ui.toast(this, "Camera permission is needed to scan barcodes.");
            finish();
        }
    }

    private MultiFormatReader createReader() {
        MultiFormatReader value = new MultiFormatReader();
        Map<DecodeHintType, Object> hints = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
        List<BarcodeFormat> formats = new ArrayList<BarcodeFormat>();
        formats.add(BarcodeFormat.QR_CODE);
        formats.add(BarcodeFormat.DATA_MATRIX);
        formats.add(BarcodeFormat.CODE_128);
        formats.add(BarcodeFormat.CODE_39);
        formats.add(BarcodeFormat.CODE_93);
        formats.add(BarcodeFormat.CODABAR);
        formats.add(BarcodeFormat.EAN_13);
        formats.add(BarcodeFormat.EAN_8);
        formats.add(BarcodeFormat.UPC_A);
        formats.add(BarcodeFormat.UPC_E);
        formats.add(BarcodeFormat.ITF);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, formats);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        value.setHints(hints);
        return value;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        if (reader != null) openCamera();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (camera == null && reader != null) openCamera();
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        releaseCamera();
    }

    private void openCamera() {
        if (camera != null || checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            camera = Camera.open();
            Camera.Parameters parameters = camera.getParameters();
            Camera.Size size = choosePreviewSize(parameters.getSupportedPreviewSizes());
            if (size != null) parameters.setPreviewSize(size.width, size.height);
            parameters.setPreviewFormat(ImageFormat.NV21);
            List<String> focusModes = parameters.getSupportedFocusModes();
            if (focusModes != null && focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            } else if (focusModes != null && focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            }
            camera.setParameters(parameters);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(preview.getHolder());
            camera.setPreviewCallback(new Camera.PreviewCallback() {
                @Override public void onPreviewFrame(byte[] data, Camera source) {
                    decodeFrame(data, source);
                }
            });
            camera.startPreview();
            if (Camera.Parameters.FOCUS_MODE_AUTO.equals(camera.getParameters().getFocusMode())) {
                try { camera.autoFocus(null); } catch (Exception ignored) { }
            }
        } catch (Exception ex) {
            releaseCamera();
            Ui.toast(this, "The camera could not be started.");
            finish();
        }
    }

    private static Camera.Size choosePreviewSize(List<Camera.Size> sizes) {
        Camera.Size best = null;
        long bestArea = 0;
        if (sizes == null) return null;
        for (Camera.Size size : sizes) {
            long area = (long) size.width * size.height;
            if (area <= 1280L * 720L && area > bestArea) {
                best = size;
                bestArea = area;
            }
        }
        if (best == null) {
            for (Camera.Size size : sizes) {
                long area = (long) size.width * size.height;
                if (area > bestArea) {
                    best = size;
                    bestArea = area;
                }
            }
        }
        return best;
    }

    private void decodeFrame(final byte[] data, Camera source) {
        if (decoding || reader == null || data == null) return;
        long now = System.currentTimeMillis();
        if (now - lastDecodeAt < 180) return;
        lastDecodeAt = now;
        decoding = true;
        final Camera.Size size = source.getParameters().getPreviewSize();
        final byte[] frame = data.clone();
        new Thread(new Runnable() {
            @Override public void run() {
                Result result = null;
                try {
                    int[] rotations = { 90, 270, 0, 180 };
                    for (int rotation : rotations) {
                        result = decodeLuminance(frame, size.width, size.height, rotation);
                        if (result != null) break;
                    }
                } catch (Exception ignored) { }
                final Result found = result;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        decoding = false;
                        if (found == null) return;
                        releaseCamera();
                        Intent resultIntent = new Intent();
                        resultIntent.putExtra(EXTRA_BARCODE, found.getText());
                        setResult(RESULT_OK, resultIntent);
                        finish();
                    }
                });
            }
        }).start();
    }

    private Result decodeLuminance(byte[] frame, int width, int height, int rotation) {
        byte[] data = frame;
        int sourceWidth = width;
        int sourceHeight = height;
        for (int turn = 0; turn < rotation / 90; turn++) {
            data = rotate90(data, sourceWidth, sourceHeight);
            int swap = sourceWidth;
            sourceWidth = sourceHeight;
            sourceHeight = swap;
        }
        PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(
                data, sourceWidth, sourceHeight, 0, 0, sourceWidth, sourceHeight, false);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
        try {
            return reader.decodeWithState(bitmap);
        } catch (Exception ex) {
            return null;
        } finally {
            reader.reset();
        }
    }

    private static byte[] rotate90(byte[] source, int width, int height) {
        byte[] result = new byte[width * height];
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                result[x * height + (height - 1 - y)] = source[row + x];
            }
        }
        return result;
    }

    private void releaseCamera() {
        if (camera == null) return;
        try { camera.setPreviewCallback(null); } catch (Exception ignored) { }
        try { camera.stopPreview(); } catch (Exception ignored) { }
        try { camera.release(); } catch (Exception ignored) { }
        camera = null;
    }

    @Override protected void onPause() {
        releaseCamera();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (reader != null && preview.getHolder().getSurface().isValid()) openCamera();
    }

    @Override protected void onDestroy() {
        releaseCamera();
        super.onDestroy();
    }
}
