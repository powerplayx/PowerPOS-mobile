package com.powerpos.mobile;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.DatePicker;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

final class ReportsDialog {
    private ReportsDialog() { }

    private interface DatePicked {
        void onPicked(Calendar date);
    }

    static void show(final Activity activity, final Repo repo, final Shop shop) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Reports", "Sales, payment and stock summary for your shop.");
        final String[] labels = { "Today", "Last 7 days", "Last 30 days", "This month" };
        final int[] selected = { 0 };
        final TextView[] chips = new TextView[4];
        final Runnable[] reload = new Runnable[1];
        final Calendar[] fromDate = new Calendar[1];
        final Calendar[] toDate = new Calendar[1];
        final TextView[] dateValues = new TextView[2];
        setPeriodRange(0, fromDate, toDate);
        LinearLayout periods = Theme.row(activity);
        LinearLayout.LayoutParams periodsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        periodsLp.topMargin = Theme.dp(activity, 10);
        for (int i = 0; i < 4; i++) {
            final int index = i;
            chips[i] = Theme.chip(activity, labels[i], i == 0);
            chips[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selected[0] = index;
                    styleChips(activity, chips, index);
                    setPeriodRange(index, fromDate, toDate);
                    refreshDateValues(dateValues, fromDate[0], toDate[0]);
                    reload[0].run();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = Theme.dp(activity, 4);
            periods.addView(chips[i], lp);
        }
        sheet.body.addView(periods, periodsLp);

        LinearLayout dateRow = Theme.row(activity);
        LinearLayout.LayoutParams dateRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        dateRowLp.topMargin = Theme.dp(activity, 7);
        LinearLayout fromField = dateField(activity, "FROM DATE", dateValues, 0);
        fromField.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showDatePicker(activity, fromDate[0], 0, toDate[0].getTimeInMillis(),
                        new DatePicked() {
                            @Override public void onPicked(Calendar date) {
                                fromDate[0] = date;
                                selected[0] = -1;
                                styleChips(activity, chips, -1);
                                refreshDateValues(dateValues, fromDate[0], toDate[0]);
                                reload[0].run();
                            }
                        });
            }
        });
        LinearLayout toField = dateField(activity, "TO DATE", dateValues, 1);
        toField.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showDatePicker(activity, toDate[0], fromDate[0].getTimeInMillis(), System.currentTimeMillis(),
                        new DatePicked() {
                            @Override public void onPicked(Calendar date) {
                                toDate[0] = date;
                                selected[0] = -1;
                                styleChips(activity, chips, -1);
                                refreshDateValues(dateValues, fromDate[0], toDate[0]);
                                reload[0].run();
                            }
                        });
            }
        });
        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dateRow.addView(fromField, fieldLp);
        LinearLayout.LayoutParams toLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toLp.leftMargin = Theme.dp(activity, 8);
        dateRow.addView(toField, toLp);
        sheet.body.addView(dateRow, dateRowLp);
        refreshDateValues(dateValues, fromDate[0], toDate[0]);

        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout content = Theme.column(activity);
        content.setPadding(0, Theme.dp(activity, 8), 0, Theme.dp(activity, 10));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        reload[0] = new Runnable() {
            @Override public void run() {
                SimpleDateFormat sql = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
                Calendar endDate = (Calendar) toDate[0].clone();
                endDate.add(Calendar.DAY_OF_MONTH, 1);
                ShopReport report = repo.getReport(shop.id, sql.format(fromDate[0].getTime()), sql.format(endDate.getTime()));

                content.removeAllViews();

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

                String periodLabel = selected[0] >= 0 ? labels[selected[0]] : "Custom range";
                ReportData.WeekdayTotals weekdays = ReportData.byWeekday(report.days);
                chartHeader(activity, content, "Sales by day of week",
                        "Monday to Sunday  \u00B7  " + periodLabel,
                        Totals.money(report.total, shop.currencySymbol),
                        report.bills + (report.bills == 1 ? " bill" : " bills"));
                addChart(activity, content, new ReportCharts.WeekdayView(activity, weekdays, shop.currencySymbol));

                List<ReportData.FamousSlice> famous = ReportData.famousSlices(report);
                double famousTotal = ReportData.famousTotal(report, famous);
                chartHeader(activity, content, "Famous items",
                        "Top products by revenue  \u00B7  " + periodLabel,
                        Totals.money(report.productRevenue, shop.currencySymbol),
                        Totals.quantity(report.items) + (Math.abs(report.items - 1) > 0.0005 ? " items sold" : " item sold"));
                if (famous.isEmpty() || report.productRevenue <= 0.004) {
                    empty(activity, content);
                } else {
                    addFamousItems(activity, content, famous, famousTotal, shop.currencySymbol);
                }

                double monthlyTotal = 0;
                double monthlyMax = 0;
                int monthlyBills = 0;
                for (ReportMonth month : report.months) {
                    monthlyTotal += month.total;
                    monthlyMax = Math.max(monthlyMax, month.total);
                    monthlyBills += month.bills;
                }
                String monthlyRange = report.months.isEmpty() ? ""
                        : "Last 12 months  \u00B7  " + report.months.get(0).label + " to "
                        + report.months.get(report.months.size() - 1).label;
                chartHeader(activity, content, "Monthly comparison", monthlyRange,
                        Totals.money(monthlyTotal, shop.currencySymbol),
                        monthlyBills + (monthlyBills == 1 ? " bill" : " bills"));
                if (report.months.isEmpty() || monthlyMax <= 0) {
                    empty(activity, content);
                } else {
                    addChart(activity, content,
                            new ReportCharts.MonthlyView(activity, report.months, shop.currencySymbol));
                }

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

    private static Calendar startOfDay(Calendar source) {
        Calendar date = (Calendar) source.clone();
        date.set(Calendar.HOUR_OF_DAY, 0);
        date.set(Calendar.MINUTE, 0);
        date.set(Calendar.SECOND, 0);
        date.set(Calendar.MILLISECOND, 0);
        return date;
    }

    private static void setPeriodRange(int period, Calendar[] fromDate, Calendar[] toDate) {
        Calendar today = startOfDay(Calendar.getInstance());
        Calendar from = (Calendar) today.clone();
        if (period == 1) from.add(Calendar.DAY_OF_MONTH, -6);
        else if (period == 2) from.add(Calendar.DAY_OF_MONTH, -29);
        else if (period == 3) from.set(Calendar.DAY_OF_MONTH, 1);
        fromDate[0] = from;
        toDate[0] = today;
    }

    private static void styleChips(Activity activity, TextView[] chips, int selected) {
        for (int j = 0; j < chips.length; j++) {
            chips[j].setBackground(j == selected ? Theme.background(Theme.BRAND, 20, activity)
                    : Theme.border(Theme.SURFACE, Theme.LINE, 20, activity));
            chips[j].setTextColor(j == selected ? Color.WHITE : Theme.INK_SOFT);
        }
    }

    private static void refreshDateValues(TextView[] values, Calendar from, Calendar to) {
        SimpleDateFormat display = new SimpleDateFormat("d MMM yyyy", Locale.US);
        if (values[0] != null) values[0].setText(display.format(from.getTime()));
        if (values[1] != null) values[1].setText(display.format(to.getTime()));
    }

    private static LinearLayout dateField(Activity activity, String label, TextView[] values, int index) {
        LinearLayout field = Theme.column(activity);
        field.setGravity(Gravity.CENTER_HORIZONTAL);
        field.setClickable(true);
        field.setFocusable(true);
        field.setPadding(Theme.dp(activity, 10), Theme.dp(activity, 7), Theme.dp(activity, 10), Theme.dp(activity, 7));
        field.setBackground(Theme.border(Theme.SURFACE_SOFT, Theme.LINE, 10, activity));
        TextView caption = Theme.text(activity, label, 7.5f, Theme.MUTED, true);
        caption.setSingleLine(true);
        TextView value = Theme.text(activity, "", 10f, Theme.INK, true);
        value.setSingleLine(true);
        field.addView(caption);
        field.addView(value);
        values[index] = value;
        return field;
    }

    private static void showDatePicker(Activity activity, Calendar initial, long minMillis, long maxMillis,
                                       final DatePicked callback) {
        Calendar value = initial == null ? Calendar.getInstance() : initial;
        DatePickerDialog dialog = new DatePickerDialog(activity, new DatePickerDialog.OnDateSetListener() {
            @Override public void onDateSet(DatePicker view, int year, int monthOfYear, int dayOfMonth) {
                Calendar picked = Calendar.getInstance();
                picked.clear();
                picked.set(year, monthOfYear, dayOfMonth);
                callback.onPicked(picked);
            }
        }, value.get(Calendar.YEAR), value.get(Calendar.MONTH), value.get(Calendar.DAY_OF_MONTH));
        if (minMillis > 0) dialog.getDatePicker().setMinDate(minMillis);
        if (maxMillis > 0) dialog.getDatePicker().setMaxDate(maxMillis);
        dialog.show();
    }

    private static void chartHeader(Activity activity, LinearLayout content, String title, String subtitle,
                                    String total, String hint) {
        section(activity, content, title);
        LinearLayout line = Theme.row(activity);
        line.setGravity(Gravity.TOP);
        TextView caption = Theme.text(activity, subtitle, 8.5f, Theme.MUTED, false);
        line.addView(caption, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout totals = Theme.column(activity);
        totals.setGravity(Gravity.RIGHT);
        TextView totalView = Theme.text(activity, total, 10.5f, Theme.INK, true);
        totalView.setGravity(Gravity.RIGHT);
        TextView hintView = Theme.text(activity, hint, 8f, Theme.MUTED, false);
        hintView.setGravity(Gravity.RIGHT);
        totals.addView(totalView);
        totals.addView(hintView);
        LinearLayout.LayoutParams totalsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        totalsLp.leftMargin = Theme.dp(activity, 10);
        line.addView(totals, totalsLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Theme.dp(activity, 6);
        content.addView(line, lp);
    }

    private static void addChart(Activity activity, LinearLayout content, View chart) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Theme.dp(activity, 4);
        content.addView(chart, lp);
    }

    private static void addFamousItems(Activity activity, LinearLayout content,
                                       List<ReportData.FamousSlice> slices, double total, String symbol) {
        boolean wide = activity.getResources().getConfiguration().screenWidthDp >= 600;
        LinearLayout holder;
        if (wide) {
            holder = Theme.row(activity);
            holder.setGravity(Gravity.CENTER_VERTICAL);
            View ring = new ReportCharts.RingView(activity, slices, total, symbol);
            int size = Theme.dp(activity, 168);
            LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(size, size);
            ringLp.rightMargin = Theme.dp(activity, 18);
            holder.addView(ring, ringLp);
            holder.addView(famousLegend(activity, slices, total, symbol),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            holder = Theme.column(activity);
            holder.setGravity(Gravity.CENTER_HORIZONTAL);
            View ring = new ReportCharts.RingView(activity, slices, total, symbol);
            int size = Theme.dp(activity, 156);
            LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(size, size);
            ringLp.gravity = Gravity.CENTER_HORIZONTAL;
            ringLp.bottomMargin = Theme.dp(activity, 8);
            holder.addView(ring, ringLp);
            holder.addView(famousLegend(activity, slices, total, symbol),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Theme.dp(activity, 4);
        content.addView(holder, lp);
    }

    private static LinearLayout famousLegend(Activity activity, List<ReportData.FamousSlice> slices,
                                             double total, String symbol) {
        LinearLayout legend = Theme.column(activity);
        for (ReportData.FamousSlice slice : slices) {
            LinearLayout row = Theme.row(activity);
            row.setPadding(0, Theme.dp(activity, 5), 0, Theme.dp(activity, 5));
            View dot = new View(activity);
            dot.setBackground(Theme.background(slice.color, 5, activity));
            row.addView(dot, new LinearLayout.LayoutParams(Theme.dp(activity, 10), Theme.dp(activity, 10)));

            LinearLayout text = Theme.column(activity);
            TextView name = Theme.text(activity, slice.name, 9.5f, Theme.INK, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            double percent = total > 0 ? slice.revenue / total * 100.0 : 0;
            String meta = slice.other
                    ? "Other products  \u00B7  " + String.format(Locale.US, "%.1f%%", percent)
                    : Totals.quantity(slice.quantity) + " sold  \u00B7  " + String.format(Locale.US, "%.1f%%", percent);
            TextView metaView = Theme.text(activity, meta, 8f, Theme.MUTED, false);
            metaView.setSingleLine(true);
            metaView.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(name);
            text.addView(metaView);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textLp.leftMargin = Theme.dp(activity, 9);
            row.addView(text, textLp);

            TextView value = Theme.text(activity, Totals.money(slice.revenue, symbol), 9f, Theme.INK, true);
            value.setGravity(Gravity.RIGHT);
            value.setSingleLine(true);
            LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            valueLp.leftMargin = Theme.dp(activity, 8);
            row.addView(value, valueLp);
            legend.addView(row);
        }
        return legend;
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
