package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class CartQuantityDialog {
    interface Callback {
        void onQuantity(double quantity);
    }

    private CartQuantityDialog() { }

    static void show(final Activity activity, String name, double current, String unit,
                     double stock, boolean allowNegative, final Callback callback) {
        final EditText input = Ui.input(activity, "Quantity");
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(Totals.quantity(current));
        input.setSelectAllOnFocus(true);
        input.setSelection(input.getText().length());

        TextView hint = Theme.text(activity,
                allowNegative ? "Enter the new quantity." : "Available: " + Totals.quantityWithUnit(stock, unit),
                9f, Theme.MUTED, false);
        hint.setPadding(Theme.dp(activity, 2), Theme.dp(activity, 8), Theme.dp(activity, 2), 0);

        LinearLayout body = Theme.column(activity);
        body.setPadding(Theme.dp(activity, 20), Theme.dp(activity, 4), Theme.dp(activity, 20), 0);
        body.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46)));
        body.addView(hint);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(name)
                .setView(body)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new android.view.View.OnClickListener() {
                    @Override public void onClick(android.view.View v) {
                        double[] parsed = new double[1];
                        if (!Totals.parseMoney(input.getText().toString().trim(), parsed) || parsed[0] <= 0) {
                            Ui.toast(activity, "Enter a quantity greater than zero.");
                            return;
                        }
                        double quantity = Totals.round3(parsed[0]);
                        if (!allowNegative && quantity > stock) {
                            Ui.toast(activity, "Only " + Totals.quantityWithUnit(stock, unit) + " available.");
                            return;
                        }
                        dialog.dismiss();
                        callback.onQuantity(quantity);
                    }
                });
                input.requestFocus();
            }
        });
        dialog.show();
    }
}
