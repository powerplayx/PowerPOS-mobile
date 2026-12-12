package com.powerpos.mobile;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

final class CartDialog {
    interface Callback {
        void onHold(List<CartLine> lines, double discount);
        void onCheckout(List<CartLine> lines, double discount);
        void onChanged();
    }

    private CartDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user,
                     final List<CartLine> cart, final double initialDiscount, final long highlightProductId, final Callback callback) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.92f);
        final Runnable[] rebuildRef = new Runnable[1];
        Ui.header(activity, sheet.body, "Current order", "Price " + user.priceTier + "   |   " + shop.name);

        final LinearLayout list = Theme.column(activity);
        final ScrollView scroll = Ui.scroll(activity, list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(scroll, scrollLp);

        final TextView clearBill = Theme.text(activity, "Clear bill", 9f, Theme.RED, true);
        clearBill.setGravity(Gravity.RIGHT);
        clearBill.setPadding(0, Theme.dp(activity, 4), 0, Theme.dp(activity, 2));
        clearBill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (cart.isEmpty()) return;
                new AlertDialog.Builder(activity)
                        .setTitle("Clear this bill?")
                        .setMessage("Remove all items from this order? The deletion is written to the order log.")
                        .setNegativeButton("Keep bill", null)
                        .setPositiveButton("Clear bill", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                try {
                                    for (CartLine item : cart) repo.logOrderEvent(shop.id, user.id, item, "bill_cleared");
                                } catch (Exception ex) {
                                    Ui.toast(activity, "Could not write delete log: " + ex.getMessage());
                                    return;
                                }
                                cart.clear();
                                rebuildRef[0].run();
                                callback.onChanged();
                            }
                        })
                        .show();
            }
        });
        sheet.body.addView(clearBill);

        final TextView subtotalValue = Theme.text(activity, "", 10f, Theme.INK, true);
        final TextView discountValue = Theme.text(activity, "", 10f, Theme.INK, true);
        final TextView serviceValue = Theme.text(activity, "", 10f, Theme.INK, true);
        final TextView vatValue = Theme.text(activity, "", 10f, Theme.INK, true);
        final TextView totalValue = Theme.text(activity, "", 19f, Theme.INK, true);
        final EditText discountInput = Ui.input(activity, "0.00");
        discountInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        discountInput.setTextSize(11f);
        if (initialDiscount > 0) discountInput.setText(Totals.plainMoney(initialDiscount));

        final Runnable recalc = new Runnable() {
            @Override public void run() {
                int count = 0;
                for (CartLine line : cart) count += (int) Math.ceil(line.qty);
                double subtotal = Totals.subtotal(cart, user.priceTier);
                double discount = 0;
                double[] parsed = new double[1];
                if (Totals.parseMoney(discountInput.getText().toString(), parsed)) discount = parsed[0];
                discount = Math.min(discount, subtotal);
                OrderTotals totals = Totals.compute(subtotal, discount, shop.serviceChargePercent, shop.vatPercent);
                subtotalValue.setText(Totals.money(totals.subtotal, shop.currencySymbol));
                discountValue.setText("-" + Totals.money(totals.discount, shop.currencySymbol));
                serviceValue.setText(Totals.money(totals.serviceCharge, shop.currencySymbol));
                vatValue.setText(Totals.money(totals.vatAmount, shop.currencySymbol));
                totalValue.setText(Totals.money(totals.total, shop.currencySymbol));

            }
        };

        final boolean[] blinked = { false };
        final Runnable rebuild = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                clearBill.setVisibility(cart.isEmpty() ? View.GONE : View.VISIBLE);
                if (cart.isEmpty()) {
                    TextView empty = Theme.text(activity, "Your order is empty.\nAdd a product from the register.", 12f, Theme.MUTED, false);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, Theme.dp(activity, 30), 0, 0);
                    list.addView(empty);
                    recalc.run();
                    return;
                }
                for (int i = 0; i < cart.size(); i++) {
                    final CartLine line = cart.get(i);
                    final int index = i;
                    LinearLayout row = Theme.row(activity);
                    row.setPadding(0, Theme.dp(activity, 7), 0, Theme.dp(activity, 7));

                    LinearLayout info = Theme.column(activity);
                    TextView name = Theme.text(activity, line.product.description, 11f, Theme.INK, true);
                    name.setMaxLines(2);
                    TextView detail = Theme.text(activity,
                            Totals.quantityWithUnit(line.qty, line.product.unit) + " x "
                                    + Totals.money(line.product.priceForTier(user.priceTier), shop.currencySymbol),
                            9f, Theme.MUTED, false);
                    info.addView(name);
                    info.addView(detail);
                    String orderedLabel = OrderGroups.dateTimeLabel(line.orderedAt);
                    if (orderedLabel.length() > 0) {
                        TextView ordered = Theme.text(activity, "Ordered " + orderedLabel, 8f, Theme.MUTED, false);
                        info.addView(ordered);
                    }
                    if (!line.locked && shop.separateOrder && line.qty > 1) {
                        TextView split = Theme.text(activity, "Split quantity", 8.5f, Theme.BRAND, true);
                        split.setPadding(0, Theme.dp(activity, 3), 0, 0);
                        split.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                final EditText amount = Ui.input(activity, "Quantity to split");
                                amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                                amount.setText("1");
                                new AlertDialog.Builder(activity)
                                        .setTitle("Split quantity")
                                        .setMessage("Move part of this order line into a new line with its own order time.")
                                        .setView(amount)
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Split", new DialogInterface.OnClickListener() {
                                            @Override public void onClick(DialogInterface dialog, int which) {
                                                double[] parsed = new double[1];
                                                if (!Totals.parseMoney(amount.getText().toString(), parsed)
                                                        || parsed[0] <= 0 || parsed[0] >= line.qty) {
                                                    Ui.toast(activity, "Enter a quantity smaller than this line.");
                                                    return;
                                                }
                                                double moved = Totals.round3(parsed[0]);
                                                line.qty = Totals.round3(line.qty - moved);
                                                CartLine separated = new CartLine(line.product, moved);
                                                separated.orderedAt = System.currentTimeMillis();
                                                cart.add(index + 1, separated);
                                                rebuildRef[0].run();
                                            }
                                        })
                                        .show();
                            }
                        });
                        info.addView(split);
                    }
                    row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView qty = Theme.text(activity, Totals.quantity(line.qty), 11f, Theme.INK, true);
                    qty.setGravity(Gravity.CENTER);
                    qty.setLayoutParams(new LinearLayout.LayoutParams(Theme.dp(activity, 30), Theme.dp(activity, 34)));
                    if (!line.locked) {
                        qty.setTextColor(Theme.BRAND);
                        qty.setBackground(Theme.background(Theme.SURFACE_SOFT, 8, activity));
                        qty.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                CartQuantityDialog.show(activity, line.product.description, line.qty,
                                        line.product.unit, line.product.qty, shop.allowNegativeStock,
                                        new CartQuantityDialog.Callback() {
                                            @Override public void onQuantity(double quantity) {
                                                line.qty = quantity;
                                                callback.onChanged();
                                                rebuildRef[0].run();
                                            }
                                        });
                            }
                        });
                    }
                    LinearLayout controls = Theme.row(activity);
                    if (line.locked) {
                        TextView fixed = Theme.text(activity, "fixed", 8f, Theme.MUTED, false);
                        fixed.setGravity(Gravity.CENTER);
                        controls.addView(qty);
                        controls.addView(fixed, new LinearLayout.LayoutParams(Theme.dp(activity, 34), Theme.dp(activity, 34)));
                    } else {
                        TextView minus = Theme.softButton(activity, "-");
                        minus.setLayoutParams(new LinearLayout.LayoutParams(Theme.dp(activity, 34), Theme.dp(activity, 34)));
                        minus.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                if (line.qty <= 1d) {
                                    try { repo.logOrderEvent(shop.id, user.id, line, "item_removed"); }
                                    catch (Exception ex) { Ui.toast(activity, "Could not write delete log: " + ex.getMessage()); return; }
                                    cart.remove(index);
                                } else {
                                    line.qty = Totals.round3(line.qty - 1);
                                }
                                rebuildRef[0].run();
                            }
                        });
                        TextView plus = Theme.softButton(activity, "+");
                        plus.setLayoutParams(new LinearLayout.LayoutParams(Theme.dp(activity, 34), Theme.dp(activity, 34)));
                        plus.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                line.qty = Totals.round3(line.qty + 1);
                                rebuildRef[0].run();
                            }
                        });
                        controls.addView(minus);
                        controls.addView(qty);
                        controls.addView(plus);
                    }
                    row.addView(controls);

                    TextView lineTotal = Theme.text(activity,
                            Totals.money(line.lineTotal(user.priceTier), shop.currencySymbol), 10.5f, Theme.INK, true);
                    lineTotal.setGravity(Gravity.RIGHT);
                    LinearLayout.LayoutParams totalLp = new LinearLayout.LayoutParams(Theme.dp(activity, 70), ViewGroup.LayoutParams.WRAP_CONTENT);
                    totalLp.leftMargin = Theme.dp(activity, 6);
                    row.addView(lineTotal, totalLp);

                    TextView remove = Theme.text(activity, "x", 11f, Theme.MUTED, false);
                    remove.setGravity(Gravity.CENTER);
                    remove.setLayoutParams(new LinearLayout.LayoutParams(Theme.dp(activity, 24), Theme.dp(activity, 34)));
                    remove.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            try { repo.logOrderEvent(shop.id, user.id, line, "item_removed"); }
                            catch (Exception ex) { Ui.toast(activity, "Could not write delete log: " + ex.getMessage()); return; }
                            cart.remove(index);
                            rebuildRef[0].run();
                        }
                    });
                    row.addView(remove);
                    list.addView(row);
                    if (!blinked[0] && line.product.id == highlightProductId) {
                        blinked[0] = true;
                        blinkRow(row);
                        scroll.post(new Runnable() {
                            @Override public void run() { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
                        });
                    }
                    list.addView(Theme.divider(activity, Theme.LINE));
                }
                recalc.run();
            }
        };

        rebuildRef[0] = rebuild;
        rebuild.run();
        discountInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { recalc.run(); }
        });

        LinearLayout discountRow = Theme.row(activity);
        TextView discountLabel = Theme.text(activity, "Discount", 10f, Theme.MUTED, false);
        discountRow.addView(discountLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        discountRow.addView(discountInput, new LinearLayout.LayoutParams(Theme.dp(activity, 100), Theme.dp(activity, 40)));
        LinearLayout.LayoutParams discountLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        discountLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(discountRow, discountLp);

        LinearLayout totals = Theme.column(activity);
        totals.setPadding(0, Theme.dp(activity, 8), 0, 0);
        addTotalRow(activity, totals, "Subtotal", subtotalValue);
        addTotalRow(activity, totals, "Discount", discountValue);
        addTotalRow(activity, totals, "Service charge", serviceValue);
        addTotalRow(activity, totals, "VAT", vatValue);
        LinearLayout totalRow = Theme.row(activity);
        TextView totalLabel = Theme.text(activity, "Total", 14f, Theme.INK, true);
        totalRow.addView(totalLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalRow.addView(totalValue);
        LinearLayout.LayoutParams totalRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totalRowLp.topMargin = Theme.dp(activity, 5);
        totals.addView(totalRow, totalRowLp);
        sheet.body.addView(totals);

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        buttonsLp.topMargin = Theme.dp(activity, 12);
        TextView orderMore = Theme.infoButton(activity, "Order more");
        orderMore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sheet.dismiss();
                Ui.toast(activity, "Add more products from the register.");
            }
        });
        TextView hold = Theme.infoButton(activity, "Hold");
        hold.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double[] parsed = new double[1];
                double discount = 0;
                if (Totals.parseMoney(discountInput.getText().toString(), parsed)) discount = parsed[0];
                sheet.dismiss();
                callback.onHold(cart, discount);
            }
        });
        TextView charge = Theme.primaryButton(activity, "Charge");
        charge.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double[] parsed = new double[1];
                double discount = 0;
                if (Totals.parseMoney(discountInput.getText().toString(), parsed)) discount = parsed[0];
                sheet.dismiss();
                callback.onCheckout(cart, discount);
            }
        });
        buttons.addView(orderMore, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 0.95f));
        LinearLayout.LayoutParams holdLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 0.85f);
        holdLp.leftMargin = Theme.dp(activity, 7);
        buttons.addView(hold, holdLp);
        LinearLayout.LayoutParams chargeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.35f);
        chargeLp.leftMargin = Theme.dp(activity, 7);
        buttons.addView(charge, chargeLp);
        sheet.body.addView(buttons, buttonsLp);

        sheet.dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface dialog) { callback.onChanged(); }
        });
        sheet.show();
    }

    private static void blinkRow(final LinearLayout row) {
        final GradientDrawable background = new GradientDrawable();
        background.setColor(Color.TRANSPARENT);
        row.setBackground(background);
        ValueAnimator animator = ValueAnimator.ofArgb(Color.argb(0, 255, 90, 42), Color.argb(70, 255, 90, 42), Color.argb(0, 255, 90, 42));
        animator.setDuration(260);
        animator.setRepeatCount(2);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                background.setColor((Integer) animation.getAnimatedValue());
            }
        });
        animator.start();
    }
    private static double parse(String value) {
        double[] parsed = new double[1];
        return Totals.parseMoney(value, parsed) ? parsed[0] : 0;
    }

    private static void addTotalRow(Activity activity, LinearLayout parent, String label, TextView value) {
        LinearLayout row = Theme.row(activity);
        TextView text = Theme.text(activity, label, 10f, Theme.MUTED, false);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(value);
        parent.addView(row);
    }
}


