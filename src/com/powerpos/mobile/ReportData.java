package com.powerpos.mobile;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Pure data helpers behind the report charts. */
final class ReportData {
    static final String[] WEEKDAY_NAMES = {
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };
    static final String[] WEEKDAY_SHORT = { "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun" };
    static final int[] WEEKDAY_COLORS = {
            0xFFD4A017, 0xFFD4548C, 0xFF16A34A, 0xFFFF5A2A, 0xFF3B82F6, 0xFFC026D3, 0xFFC73F44
    };
    static final int[] RING_COLORS = {
            0xFFFF5A2A, 0xFF2D62B7, 0xFF12856F, 0xFF7C5CD6, 0xFFB97808
    };
    static final int RING_OTHER_COLOR = 0xFFC7C1B5;

    private ReportData() { }

    static final class WeekdayTotals {
        final double[] totals = new double[7];
        final int[] bills = new int[7];

        double max() {
            double max = 0;
            for (double total : totals) max = Math.max(max, total);
            return max;
        }
    }

    static final class FamousSlice {
        final String name;
        final double revenue;
        final double quantity;
        final int color;
        final boolean other;

        FamousSlice(String name, double revenue, double quantity, int color, boolean other) {
            this.name = name == null ? "" : name;
            this.revenue = Math.max(0, revenue);
            this.quantity = Math.max(0, quantity);
            this.color = color;
            this.other = other;
        }
    }

    /** Folds the selected period's daily rows into Monday..Sunday buckets. */
    static WeekdayTotals byWeekday(List<ReportDay> days) {
        WeekdayTotals result = new WeekdayTotals();
        if (days == null) return result;
        for (ReportDay day : days) {
            if (day == null) continue;
            int index = weekdayIndex(day.day);
            if (index < 0) continue;
            result.totals[index] += Math.max(0, day.total);
            result.bills[index] += Math.max(0, day.bills);
        }
        return result;
    }

    /**
     * The five best-selling products by revenue plus one aggregate slice for
     * everything else, matching the PowerPOS online report's famous-items ring.
     */
    static List<FamousSlice> famousSlices(ShopReport report) {
        List<FamousSlice> slices = new ArrayList<FamousSlice>();
        if (report == null) return slices;
        int count = Math.min(5, report.topProducts.size());
        double coveredRevenue = 0;
        double coveredQuantity = 0;
        for (int i = 0; i < count; i++) {
            ReportProduct product = report.topProducts.get(i);
            if (product == null) continue;
            slices.add(new FamousSlice(product.description, product.revenue, product.quantity,
                    RING_COLORS[i % RING_COLORS.length], false));
            coveredRevenue += Math.max(0, product.revenue);
            coveredQuantity += Math.max(0, product.quantity);
        }
        double otherRevenue = Math.max(0, report.productRevenue - coveredRevenue);
        double otherQuantity = Math.max(0, report.items - coveredQuantity);
        if (otherRevenue > 0.005) {
            slices.add(new FamousSlice("Other items", otherRevenue, otherQuantity, RING_OTHER_COLOR, true));
        }
        return slices;
    }

    static double famousTotal(ShopReport report, List<FamousSlice> slices) {
        double total = 0;
        if (slices != null) {
            for (FamousSlice slice : slices) total += slice.revenue;
        }
        return Math.max(total, report == null ? 0 : report.productRevenue);
    }

    /** Short currency text for chart labels, e.g. ฿1.2K or ฿3.4M. */
    static String shortMoney(double value, String symbol) {
        String prefix = symbol == null || symbol.length() == 0 ? "\u0E3F" : symbol;
        double absolute = Math.abs(value);
        if (absolute >= 1000000) return prefix + String.format(Locale.US, "%,.1fM", value / 1000000.0);
        if (absolute >= 1000) return prefix + String.format(Locale.US, "%,.1fK", value / 1000.0);
        return prefix + String.format(Locale.US, "%,.0f", value);
    }

    static int weekdayIndex(String day) {
        if (day == null || day.length() < 10) return -1;
        try {
            int year = Integer.parseInt(day.substring(0, 4));
            int month = Integer.parseInt(day.substring(5, 7));
            int date = Integer.parseInt(day.substring(8, 10));
            Calendar calendar = Calendar.getInstance(Locale.US);
            calendar.clear();
            calendar.set(year, month - 1, date);
            int value = calendar.get(Calendar.DAY_OF_WEEK);
            return value == Calendar.SUNDAY ? 6 : value - Calendar.MONDAY;
        } catch (Exception ex) {
            return -1;
        }
    }
}
