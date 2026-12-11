package com.powerpos.mobile;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

final class ReportsDialog {
    private ReportsDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Reports", "Sales, payment and stock summary for your shop.");
        final String[] labels = { "Today", "Last 7 days", "Last 30 days", "This month" };
        final int[] selected = { 0 };
        final TextView[] chips = new TextView[4];
        final Runnable[] reload = new Runnable[1];
        LinearLayout periods = Theme.row(activity);
        LinearLayout.LayoutParams periodsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        periodsLp.topMargin = Theme.dp(activity, 10);
        for (int i = 0; i < 4; i++) {
            final int index = i;
            chips[i] = Theme.chip(activity, labels[i], i == 0);
            chips[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selected[0] = index;
                    for (int j = 0; j < 4; j++) {
                        chips[j].setBackground(j == index ? Theme.background(Theme.BRAND, 20, activity)
                                : Theme.border(Theme.SURFACE, Theme.LINE, 20, activity));
                        chips[j].setTextColor(j == index ? Color.WHITE : Theme.INK_SOFT);
                    }
                    reload[0].run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Theme.dp(activity, 4);
            periods.addView(chips[i], lp);
        }
        sheet.body.addView(periods, periodsLp);

        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout content = Theme.column(activity);
        content.setPadding(0, Theme.dp(activity, 8), 0, Theme.dp(activity, 10));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        reload[0] = new Runnable() {
            @Override public void run() {
                Calendar calendar = Calendar.getInstance();
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
                calendar.set(Calendar.MILLISECOND, 0);
                Calendar from = (Calendar) calendar.clone();
                Calendar to = (Calendar) calendar.clone();
                to.add(Calendar.DAY_OF_MONTH, 1);
                if (selected[0] == 1) from.add(Calendar.DAY_OF_MONTH, -6);
                else if (selected[0] == 2) from.add(Calendar.DAY_OF_MONTH, -29);
                else if (selected[0] == 3) from.set(Calendar.DAY_OF_MONTH, 1);
                SimpleDateFormat sql = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                SimpleDateFormat display = new SimpleDateFormat("d MMM yyyy", Locale.US);
                ShopReport report = repo.getReport(shop.id, sql.format(from.getTime()), sql.format(to.getTime()));

                content.removeAllViews();
                TextView range = Theme.text(activity, display.format(from.getTime()) + "  –  " +
                        display.format(new Date(to.getTimeInMillis() - 86400000L)), 10f, Theme.MUTED, true);
                content.addView(range);

                LinearLayout first = Theme.row(activity);
                first.setPadding(0, Theme.dp(activity, 8), 0, 0);
                addCard(activity, first, "Revenue", Totals.money(report.total, shop.currencySymbol), Theme.GREEN);
                addCard(activity, first, "Bills", String.valueOf(report.bills), Theme.BRAND);
                content.addView(first);
                LinearLayout second = Theme.row(activity);
                second.setPadding(0, Theme.dp(activity, 8), 0, 0);
                addCard(activity, second, "Items sold", Totals.quantity(report.items), Theme.BLUE);
                addCard(activity, second, "Average bill", Totals.money(report.averageBill, shop.currencySymbol), Theme.AMBER);
                content.addView(second);

                section(activity, content, "Sales totals");
                totalRow(activity, content, "Subtotal", Totals.money(report.subtotal, shop.currencySymbol));
                totalRow(activity, content, "Discounts", "-" + Totals.money(report.discount, shop.currencySymbol));
                totalRow(activity, content, "Service charge", Totals.money(report.serviceCharge, shop.currencySymbol));
                totalRow(activity, content, "VAT", Totals.money(report.vatAmount, shop.currencySymbol));
                totalRow(activity, content, "Total collected", Totals.money(report.total, shop.currencySymbol));
                totalRow(activity, content, "Stock value", Totals.money(report.stockValue, shop.currencySymbol));
                totalRow(activity, content, "Pending bills", String.valueOf(report.pendingCount));
                totalRow(activity, content, "Active products", String.valueOf(report.productCount));

                section(activity, content, "Payment mix");
                if (report.payments.isEmpty()) empty(activity, content);
                for (ReportPayment payment : report.payments)
                    columns(activity, content, paymentLabel(payment.method), payment.bills + " bill(s)", Totals.money(payment.total, shop.currencySymbol));

                section(activity, content, "Top products");
                if (report.topProducts.isEmpty()) empty(activity, content);
                for (ReportProduct product : report.topProducts)
                    columns(activity, content, product.description, Totals.quantity(product.quantity) + " sold", Totals.money(product.revenue, shop.currencySymbol));

                section(activity, content, "Daily sales");
                if (report.days.isEmpty()) empty(activity, content);
                for (ReportDay day : report.days)
                    columns(activity, content, day.day, day.bills + " bill(s)", Totals.money(day.total, shop.currencySymbol));

                section(activity, content, "Low stock");
                if (report.lowStock.isEmpty()) empty(activity, content);
                for (ReportLowStock item : report.lowStock)
                    columns(activity, content, item.description, Totals.quantityWithUnit(item.quantity, item.unit),
                            "Low " + Totals.quantity(item.lowStockLevel));
            }
        };

        TextView close = Theme.outlineButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        closeLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(close, closeLp);
        reload[0].run();
        sheet.show();
    }

    private static void addCard(Activity activity, LinearLayout row, String label, String value, int accent) {
        LinearLayout card = Theme.column(activity);
        card.setPadding(Theme.dp(activity, 10), Theme.dp(activity, 8), Theme.dp(activity, 10), Theme.dp(activity, 8));
        card.setBackground(Theme.border(Theme.SURFACE, Theme.LINE, 12, activity));
        TextView title = Theme.text(activity, label, 8.5f, Theme.MUTED, false);
        TextView amount = Theme.text(activity, value, 15f, accent, true);
        card.addView(title);
        card.addView(amount);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 62), 1f);
        if (row.getChildCount() > 0) lp.leftMargin = Theme.dp(activity, 8);
        row.addView(card, lp);
    }

    private static void section(Activity activity, LinearLayout content, String title) {
        TextView header = Theme.text(activity, title, 11.5f, Theme.INK, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(activity, 14);
        lp.bottomMargin = Theme.dp(activity, 4);
        content.addView(header, lp);
    }

    private static void totalRow(Activity activity, LinearLayout content, String label, String value) {
        LinearLayout row = Theme.row(activity);
        row.setPadding(0, Theme.dp(activity, 4), 0, Theme.dp(activity, 4));
        TextView left = Theme.text(activity, label, 9f, Theme.MUTED, false);
        TextView right = Theme.text(activity, value, 9.5f, Theme.INK, true);
        right.setGravity(Gravity.RIGHT);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(row);
    }

    private static void columns(Activity activity, LinearLayout content, String first, String second, String third) {
        LinearLayout row = Theme.row(activity);
        row.setPadding(0, Theme.dp(activity, 5), 0, Theme.dp(activity, 5));
        TextView left = Theme.text(activity, first, 9f, Theme.INK, false);
        TextView middle = Theme.text(activity, second, 8.6f, Theme.MUTED, false);
        TextView right = Theme.text(activity, third, 9f, Theme.INK, true);
        middle.setGravity(Gravity.RIGHT);
        right.setGravity(Gravity.RIGHT);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        row.addView(middle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(row);
    }

    private static void empty(Activity activity, LinearLayout content) {
        content.addView(Theme.text(activity, "No data for this period.", 9f, Theme.MUTED, false));
    }

    private static String paymentLabel(String method) {
        if ("cash".equalsIgnoreCase(method)) return "Cash";
        if ("card".equalsIgnoreCase(method)) return "Card";
        if ("qr".equalsIgnoreCase(method)) return "QR / transfer";
        if ("transfer".equalsIgnoreCase(method)) return "Bank transfer";
        return method == null || method.length() == 0 ? "Other" : method;
    }
}
