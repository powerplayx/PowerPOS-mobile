package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

final class Ui {
    private Ui() { }

    static final class Sheet {
        final Dialog dialog;
        final LinearLayout body;
        Sheet(Dialog dialog, LinearLayout body) { this.dialog = dialog; this.body = body; }
        void show() { dialog.show(); }
        void dismiss() { dialog.dismiss(); }
    }

    static Sheet sheet(Context context, float heightFraction) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body = Theme.column(context);
        body.setBackground(Theme.background(Theme.SURFACE, 20, context));
        body.setPadding(Theme.dp(context, 20), Theme.dp(context, 18), Theme.dp(context, 20), Theme.dp(context, 16));
        dialog.setContentView(body);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.35f);
            window.setGravity(Gravity.BOTTOM);
            int width = ViewGroup.LayoutParams.MATCH_PARENT;
            int height = heightFraction <= 0 ? ViewGroup.LayoutParams.WRAP_CONTENT
                    : Math.round(context.getResources().getDisplayMetrics().heightPixels * heightFraction);
            window.setLayout(width, height);
        }
        return new Sheet(dialog, body);
    }

    static void header(Context context, LinearLayout body, String title, String subtitle) {
        TextView heading = Theme.text(context, title, 18f, Theme.INK, true);
        body.addView(heading);
        if (subtitle != null && subtitle.length() > 0) {
            TextView sub = Theme.text(context, subtitle, 10f, Theme.MUTED, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Theme.dp(context, 3);
            body.addView(sub, lp);
        }
    }

    static TextView label(Context context, String value) {
        TextView label = Theme.text(context, value, 9f, Theme.MUTED, true);
        return label;
    }

    static EditText input(Context context, String hint) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setTextSize(12f);
        input.setTextColor(Theme.INK);
        input.setHintTextColor(Theme.MUTED_LIGHT);
        input.setTypeface(Theme.regular());
        input.setBackground(Theme.border(Color.rgb(252, 250, 246), Theme.LINE, 10, context));
        input.setPadding(Theme.dp(context, 12), Theme.dp(context, 10), Theme.dp(context, 12), Theme.dp(context, 10));
        input.setSingleLine(true);
        return input;
    }

    static EditText multiline(Context context, String hint) {
        EditText input = input(context, hint);
        input.setSingleLine(false);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(2);
        input.setMaxLines(4);
        input.setGravity(Gravity.TOP | Gravity.LEFT);
        return input;
    }

    static ScrollView scroll(Context context, View content) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    static LinearLayout.LayoutParams top(Context context, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = Theme.dp(context, 10);
        return lp;
    }

    static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    static void closeButton(Context context, LinearLayout body, final Sheet sheet, String text) {
        TextView close = Theme.outlineButton(context, text);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(context, 46));
        lp.topMargin = Theme.dp(context, 10);
        body.addView(close, lp);
    }

    static void confirmCancel(final Activity activity, String message, final Runnable onDiscard) {
        new AlertDialog.Builder(activity)
                .setTitle("Discard changes?")
                .setMessage(message)
                .setNegativeButton("Keep editing", null)
                .setPositiveButton("Discard", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (onDiscard != null) onDiscard.run();
                    }
                })
                .show();
    }

    static TextView sectionTitle(Context context, String text) {
        TextView view = Theme.text(context, text, 11f, Theme.INK, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(context, 14);
        lp.bottomMargin = Theme.dp(context, 6);
        view.setLayoutParams(lp);
        return view;
    }
}
