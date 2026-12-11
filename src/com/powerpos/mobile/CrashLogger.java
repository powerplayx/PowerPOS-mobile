package com.powerpos.mobile;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class CrashLogger {
    private static final String FILE_NAME = "crash-last.txt";

    private CrashLogger() { }

    static void install(final Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread thread, Throwable error) {
                write(app, thread, error);
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }
            }
        });
    }

    private static void write(Context context, Thread thread, Throwable error) {
        FileOutputStream out = null;
        try {
            StringWriter stack = new StringWriter();
            error.printStackTrace(new PrintWriter(stack));
            String version = "?";
            try {
                PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                version = info.versionName;
            } catch (Exception ignored) { }
            StringBuilder report = new StringBuilder();
            report.append("PowerPOS mobile crash report\n");
            report.append("Time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
            report.append("Version: ").append(version).append('\n');
            report.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
            report.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
            report.append("Thread: ").append(thread == null ? "?" : thread.getName()).append("\n\n");
            report.append(stack.toString());
            out = new FileOutputStream(new File(context.getFilesDir(), FILE_NAME));
            out.write(report.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable ignored) {
            // A crash handler must never throw.
        } finally {
            try { if (out != null) out.close(); } catch (Exception ignored) { }
        }
    }

    static String readLast(Context context) {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) return "";
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
            StringBuilder text = new StringBuilder();
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    text.append(line).append('\n');
                    if (text.length() > 12000) break;
                }
            } finally {
                reader.close();
            }
            return text.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    static void clear(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE_NAME);
            if (file.exists()) file.delete();
        } catch (Exception ignored) { }
    }
}
