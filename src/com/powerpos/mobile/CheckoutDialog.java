package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

final class CheckoutDialog {
    interface Callback {
        void onSale(SaleResult sale);
    }

    private CheckoutDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user,
                     final List<CartLine> cart, final double discount, final double total,
                     final String currency, final Callback callback) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0f);
        Ui.header(activity, sheet.body, "Take payment", cart.size() + " line" + (cart.size() == 1 ? "" : "s") + "   |   " + Totals.money(total, currency));

        TextView printBill = Theme.softButton(activity, "Print bill for customer");
        printBill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                PreSaleBillPrinter.print(activity, shop, user, cart, discount);
            }
        });
        TextView orderMore = Theme.outlineButton(activity, "Order more");
        orderMore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sheet.dismiss();
                Ui.toast(activity, "Add more products from the register.");
            }
        });
        LinearLayout topActions = Theme.row(activity);
        topActions.addView(printBill, new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 1.35f));
        LinearLayout.LayoutParams orderMoreLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 1f);
        orderMoreLp.leftMargin = Theme.dp(activity, 8);
        topActions.addView(orderMore, orderMoreLp);
        LinearLayout.LayoutParams topPrintLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 38));
        topPrintLp.topMargin = Theme.dp(activity, 6);
        sheet.body.addView(topActions, topPrintLp);

        final String[] method = { "cash" };
        final EditText[] paidRef = new EditText[1];
        LinearLayout methods = Theme.row(activity);
        final TextView[] chips = new TextView[3];
        final String[] keys = { "cash", "card", "qr" };
        final String[] labels = { "Cash", "Card", "QR / transfer" };
        for (int i = 0; i < 3; i++) {
            final int index = i;
            chips[i] = Theme.chip(activity, labels[i], i == 0);
            chips[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    method[0] = keys[index];
                    for (int j = 0; j < chips.length; j++) {
                        chips[j].setBackground(j == index ? Theme.background(Theme.BRAND, 20, activity)
                                : Theme.border(Theme.SURFACE, Theme.LINE, 20, activity));
                        chips[j].setTextColor(j == index ? Color.WHITE : Theme.INK_SOFT);
                    }
                    if (!"cash".equals(method[0]) && paidRef[0] != null) paidRef[0].setText(Totals.plainMoney(total));
                    if ("qr".equals(keys[index])) PromptPayQrDialog.show(activity, shop, total);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Theme.dp(activity, 6);
            methods.addView(chips[i], lp);
        }
        LinearLayout.LayoutParams methodsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        methodsLp.topMargin = Theme.dp(activity, 14);
        sheet.body.addView(methods, methodsLp);

        TextView paidLabel = Ui.label(activity, "Amount received");
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 16);
        sheet.body.addView(paidLabel, labelLp);
        final EditText paid = Ui.input(activity, "0.00");
        paid.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        paid.setText(Totals.plainMoney(total));
        paid.setTextSize(16f);
        paidRef[0] = paid;
        sheet.body.addView(paid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 52)));

        final TextView change = Theme.text(activity, "Change  " + Totals.money(0, currency), 11f, Theme.MUTED, true);
        LinearLayout.LayoutParams changeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        changeLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(change, changeLp);

        final EditText note = Ui.input(activity, "Receipt note (optional)");
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        noteLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(note, noteLp);

        final TextView error = Theme.text(activity, "", 10f, Theme.BRAND, true);
        error.setVisibility(View.GONE);
        sheet.body.addView(error);

        paid.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                double[] parsed = new double[1];
                double value = Totals.parseMoney(s.toString(), parsed) ? parsed[0] : 0;
                double diff = value - total;
                change.setText((diff >= 0 ? "Change  " : "Short  ") + Totals.money(Math.abs(diff), currency));
                change.setTextColor(diff >= 0 ? Theme.GREEN : Theme.BRAND);
            }
        });

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        TextView cancel = Theme.outlineButton(activity, "Cancel");
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmCancel(activity, sheet); }
        });
        TextView complete = Theme.primaryButton(activity, "Complete sale");
        complete.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double[] parsed = new double[1];
                if (!Totals.parseMoney(paid.getText().toString(), parsed)) {
                    error.setText("Enter a valid amount received.");
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                if ("cash".equals(method[0]) && parsed[0] < total) {
                    error.setText("The amount received is less than the total due.");
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                try {
                    SaleResult sale = repo.checkout(user.id, user.priceTier, cart, discount, method[0], parsed[0], note.getText().toString());
                    sheet.dismiss();
                    callback.onSale(sale);
                } catch (Exception ex) {
                    error.setText(ex.getMessage());
                    error.setVisibility(View.VISIBLE);
                }
            }
        });
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f));
        LinearLayout.LayoutParams completeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.6f);
        completeLp.leftMargin = Theme.dp(activity, 10);
        buttons.addView(complete, completeLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.dialog.setCanceledOnTouchOutside(false);
        sheet.dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface dialog, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    confirmCancel(activity, sheet);
                    return true;
                }
                return false;
            }
        });
        sheet.show();
    }

    private static void confirmCancel(final Activity activity, final Ui.Sheet sheet) {
        new AlertDialog.Builder(activity)
                .setTitle("Cancel this sale?")
                .setMessage("The current order will stay in the cart.")
                .setNegativeButton("Keep paying", null)
                .setPositiveButton("Cancel sale", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        sheet.dismiss();
                    }
                })
                .show();
    }
}

