package com.powerpos.mobile;

import android.app.Activity;
import android.text.InputFilter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HoldDialog {
    interface Callback {
        void onHold(String note);
    }

    private HoldDialog() { }

    static void show(final Activity activity, int itemCount, double total, String currency, String initialNote, final Callback callback) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0f);
        Ui.header(activity, sheet.body, "Hold this bill", "Add a short note so you can find it later.");
        TextView summary = Theme.text(activity,
                itemCount + " item" + (itemCount == 1 ? "" : "s") + "   |   " + Totals.money(total, currency),
                12f, Theme.BRAND, true);
        LinearLayout.LayoutParams summaryLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(summary, summaryLp);

        TextView label = Ui.label(activity, "Short note");
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 16);
        sheet.body.addView(label, labelLp);
        final EditText note = Ui.input(activity, "e.g. Table 5, no sugar");
        note.setText(initialNote == null ? "" : initialNote);
        if (note.getText().length() > 0) note.setSelection(note.getText().length());
        note.setFilters(new InputFilter[] { new InputFilter.LengthFilter(80) });
        sheet.body.addView(note, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46)));

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = Theme.dp(activity, 16);
        TextView orderMore = Theme.outlineButton(activity, "Order more");
        orderMore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sheet.dismiss();
                Ui.toast(activity, "Add more products from the register.");
            }
        });
        TextView cancel = Theme.outlineButton(activity, "Cancel");
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirmCancel(activity, "Discard this held-order note?", new Runnable() {
                    @Override public void run() { sheet.dismiss(); }
                });
            }
        });
        TextView hold = Theme.primaryButton(activity, "Hold bill");
        hold.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String value = note.getText().toString().trim();
                sheet.dismiss();
                callback.onHold(value);
            }
        });
        buttons.addView(orderMore, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 0.85f);
        cancelLp.leftMargin = Theme.dp(activity, 7);
        buttons.addView(cancel, cancelLp);
        LinearLayout.LayoutParams holdLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.2f);
        holdLp.leftMargin = Theme.dp(activity, 7);
        buttons.addView(hold, holdLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }
}
