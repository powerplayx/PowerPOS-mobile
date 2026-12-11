package com.powerpos.mobile;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.List;

final class SalesDialog {
    private SalesDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.92f);
        Ui.header(activity, sheet.body, "Sales", "Today's activity and recent receipts.");
        DayStats stats = repo.getDayStats(shop.id);

        LinearLayout cards = Theme.row(activity);
        cards.addView(stat(activity, "Today's revenue", Totals.money(stats.revenue, shop.currencySymbol), Theme.BRAND, 1f),
                new LinearLayout.LayoutParams(0, Theme.dp(activity, 78), 1f));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, Theme.dp(activity, 78), 1f);
        mid.leftMargin = Theme.dp(activity, 7);
        cards.addView(stat(activity, "Bills today", String.valueOf(stats.bills), Theme.INK, 1f), mid);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, Theme.dp(activity, 78), 1f);
        right.leftMargin = Theme.dp(activity, 7);
        cards.addView(stat(activity, "Held bills", String.valueOf(stats.pendingCount), Theme.AMBER, 1f), right);
        LinearLayout.LayoutParams cardsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardsLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(cards, cardsLp);

        TextView recentTitle = Ui.sectionTitle(activity, "Recent sales");
        sheet.body.addView(recentTitle);
        LinearLayout list = Theme.column(activity);
        ScrollView scroll = Ui.scroll(activity, list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sheet.body.addView(scroll, scrollLp);

        List<SaleSummary> sales = repo.getRecentSales(shop.id, 100);
        if (sales.isEmpty()) {
            TextView empty = Theme.text(activity, "No sales yet.\nComplete a sale from the register and it will appear here.", 12f, Theme.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Theme.dp(activity, 24), 0, 0);
            list.addView(empty);
        } else {
            for (final SaleSummary sale : sales) {
                LinearLayout row = Theme.row(activity);
                row.setPadding(0, Theme.dp(activity, 9), 0, Theme.dp(activity, 9));
                LinearLayout info = Theme.column(activity);
                info.addView(Theme.text(activity, sale.receiptNo, 10.5f, Theme.INK, true));
                info.addView(Theme.text(activity, sale.createdAt + "   |   " + sale.cashierName + "   |   "
                        + Totals.paymentLabel(sale.paymentMethod), 8.5f, Theme.MUTED, false));
                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout math = Theme.column(activity);
                TextView total = Theme.text(activity, Totals.money(sale.total, shop.currencySymbol), 11f, Theme.INK, true);
                total.setGravity(Gravity.RIGHT);
                math.addView(total);
                TextView items = Theme.text(activity, sale.itemCount + " item" + (sale.itemCount == 1 ? "" : "s"), 8.5f, Theme.MUTED, false);
                items.setGravity(Gravity.RIGHT);
                math.addView(items);
                row.addView(math);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        SaleResult full = repo.getSale(sale.id);
                        if (full != null) ReceiptDialog.show(activity, full);
                    }
                });
                list.addView(row);
                list.addView(Theme.divider(activity, Theme.LINE));
            }
        }

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        TextView export = Theme.outlineButton(activity, "Export CSV");
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    File dir = activity.getExternalFilesDir("exports");
                    if (dir == null) dir = new File(activity.getFilesDir(), "exports");
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, "powerpos-sales.csv");
                    OutputStream out = new FileOutputStream(file);
                    try {
                        StringBuilder b = new StringBuilder("Receipt,Date,Items,Subtotal,Discount,Total,Paid,Payment,Cashier,Note\n");
                        for (SaleSummary s : sales) {
                            b.append(csv(s.receiptNo)).append(',').append(csv(s.createdAt)).append(',')
                                    .append(s.itemCount).append(',').append(Totals.plainMoney(s.subtotal)).append(',')
                                    .append(Totals.plainMoney(s.discount)).append(',').append(Totals.plainMoney(s.total)).append(',')
                                    .append(Totals.plainMoney(s.paid)).append(',').append(csv(s.paymentMethod)).append(',')
                                    .append(csv(s.cashierName)).append(',').append(csv(s.note)).append('\n');
                        }
                        out.write(b.toString().getBytes("UTF-8"));
                    } finally {
                        out.close();
                    }
                    Ui.toast(activity, "Saved to " + file.getAbsolutePath());
                } catch (Exception ex) {
                    Ui.toast(activity, "Export failed: " + ex.getMessage());
                }
            }
        });
        TextView close = Theme.primaryButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        buttons.addView(export, new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f);
        closeLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(close, closeLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }

    private static LinearLayout stat(Activity activity, String label, String value, int color, float weight) {
        LinearLayout card = Theme.column(activity);
        card.setBackground(Theme.background(Theme.SURFACE, 12, activity));
        card.setElevation(Theme.dp(activity, 1));
        card.setPadding(Theme.dp(activity, 10), Theme.dp(activity, 9), Theme.dp(activity, 10), Theme.dp(activity, 9));
        TextView name = Theme.text(activity, label, 8f, Theme.MUTED, false);
        TextView number = Theme.text(activity, value, 13f, color, true);
        number.setMaxLines(1);
        card.addView(name);
        card.addView(number);
        return card;
    }

    private static String csv(String value) {
        String text = value == null ? "" : value;
        return '"' + text.replace("\"", "\"\"") + '"';
    }
}
