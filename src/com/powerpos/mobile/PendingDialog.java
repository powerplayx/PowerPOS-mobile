package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

final class PendingDialog {
    interface Callback {
        void onResume(PendingBill bill);
        void onChanged();
    }

    private PendingDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user,
                     final Callback callback) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.92f);
        Ui.header(activity, sheet.body, "Pending bills", "Held orders waiting to resume.");
        final LinearLayout list = Theme.column(activity);
        ScrollView scroll = Ui.scroll(activity, list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(scroll, scrollLp);

        final Runnable[] refreshRef = new Runnable[1];
        final Runnable refresh = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                List<PendingBill> bills = repo.getPendingBills(shop.id);
                if (bills.isEmpty()) {
                    TextView empty = Theme.text(activity, "No held bills.\nHold an order from the register and it will appear here.", 12f, Theme.MUTED, false);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, Theme.dp(activity, 30), 0, 0);
                    list.addView(empty);
                    return;
                }
                for (final PendingBill bill : bills) {
                    LinearLayout card = Theme.card(activity);
                    LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cardLp.bottomMargin = Theme.dp(activity, 8);
                    card.setLayoutParams(cardLp);

                    LinearLayout top = Theme.row(activity);
                    TextView note = Theme.text(activity, bill.note == null || bill.note.length() == 0 ? "No note" : bill.note,
                            12f, Theme.INK, true);
                    note.setMaxLines(2);
                    top.addView(note, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    TextView total = Theme.text(activity, Totals.money(bill.total, shop.currencySymbol), 13f, Theme.BRAND, true);
                    top.addView(total);
                    card.addView(top);

                    TextView meta = Theme.text(activity,
                            Totals.quantity(bill.itemCount) + " items   |   "
                                    + (orderTime(bill).length() == 0 ? bill.createdAt : "Order " + orderTime(bill)) + "   |   "
                                    + (bill.cashierName == null || bill.cashierName.length() == 0 ? "Staff" : bill.cashierName),
                            8.5f, Theme.MUTED, false);
                    LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    metaLp.topMargin = Theme.dp(activity, 4);
                    card.addView(meta, metaLp);
                    String items = itemSummary(repo, bill);
                    if (items.length() > 0) {
                        TextView itemLines = Theme.text(activity, items, 8.5f, Theme.INK_SOFT, false);
                        itemLines.setMaxLines(3);
                        LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        itemLp.topMargin = Theme.dp(activity, 5);
                        card.addView(itemLines, itemLp);
                    }

                    LinearLayout actions = Theme.row(activity);
                    LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 38));
                    actionsLp.topMargin = Theme.dp(activity, 9);
                    TextView delete = Theme.outlineButton(activity, "Delete");
                    delete.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            new AlertDialog.Builder(activity)
                                    .setTitle("Delete held bill?")
                                    .setMessage("This removes the held bill and its note.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int which) {
                                            try {
                                                repo.deletePending(shop.id, bill.id);
                                                refreshRef[0].run();
                                                callback.onChanged();
                                            } catch (Exception ex) {
                                                Ui.toast(activity, ex.getMessage());
                                            }
                                        }
                                    }).show();
                        }
                    });
                    TextView resume = Theme.primaryButton(activity, "Resume");
                    resume.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            sheet.dismiss();
                            callback.onResume(bill);
                        }
                    });
                    actions.addView(delete, new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 1f));
                    LinearLayout.LayoutParams resumeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 1.4f);
                    resumeLp.leftMargin = Theme.dp(activity, 8);
                    actions.addView(resume, resumeLp);
                    card.addView(actions, actionsLp);
                    list.addView(card);
                }
            }
        };
        refreshRef[0] = refresh;
        refresh.run();
        Ui.closeButton(activity, sheet.body, sheet, "Close");
        sheet.show();
    }

    private static String orderTime(PendingBill bill) {
        long earliest = 0;
        for (PendingItem item : bill.items) {
            if (item.orderedAt > 0 && (earliest == 0 || item.orderedAt < earliest)) earliest = item.orderedAt;
        }
        return OrderGroups.dateTimeLabel(earliest);
    }

    private static String itemSummary(Repo repo, PendingBill bill) {
        java.util.LinkedHashMap<Long, Double> quantities = new java.util.LinkedHashMap<Long, Double>();
        for (PendingItem item : bill.items) {
            Double current = quantities.get(item.productId);
            quantities.put(item.productId, (current == null ? 0 : current.doubleValue()) + item.qty);
        }
        StringBuilder text = new StringBuilder();
        int shown = 0;
        for (java.util.Map.Entry<Long, Double> entry : quantities.entrySet()) {
            if (shown >= 4) { text.append("  ·  …"); break; }
            Product product = repo.getProduct(entry.getKey().longValue());
            if (product == null) continue;
            if (text.length() > 0) text.append("  ·  ");
            text.append(Totals.quantity(entry.getValue().doubleValue())).append(" × ").append(product.description);
            shown++;
        }
        return text.toString();
    }
}
