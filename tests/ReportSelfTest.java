package com.powerpos.mobile;

import java.util.List;

/** Desktop checks for the report chart data. */
public class ReportSelfTest {
    private static int checks;

    public static void main(String[] args) {
        ReportData.WeekdayTotals weekdays = ReportData.byWeekday(weekdays());
        check("Monday first", Math.abs(weekdays.totals[0] - 150) < 0.001 && weekdays.bills[0] == 3);
        check("Tuesday second", Math.abs(weekdays.totals[1] - 60) < 0.001 && weekdays.bills[1] == 1);
        check("Wednesday through Saturday empty",
                weekdays.totals[2] == 0 && weekdays.totals[3] == 0 && weekdays.totals[4] == 0
                        && weekdays.totals[5] == 0);
        check("Sunday last", Math.abs(weekdays.totals[6] - 200) < 0.001 && weekdays.bills[6] == 1);
        check("Monday..Sunday colours",
                ReportData.WEEKDAY_COLORS[0] == 0xFFD4A017 && ReportData.WEEKDAY_COLORS[1] == 0xFFD4548C
                        && ReportData.WEEKDAY_COLORS[2] == 0xFF16A34A && ReportData.WEEKDAY_COLORS[3] == 0xFFFF5A2A
                        && ReportData.WEEKDAY_COLORS[4] == 0xFF3B82F6 && ReportData.WEEKDAY_COLORS[5] == 0xFFC026D3
                        && ReportData.WEEKDAY_COLORS[6] == 0xFFC73F44);

        ShopReport report = new ShopReport();
        report.productRevenue = 1000;
        report.items = 50;
        addProduct(report, "Pad Thai", 10, 300);
        addProduct(report, "Fried Rice", 8, 250);
        addProduct(report, "Thai Tea", 6, 150);
        addProduct(report, "Green Curry", 4, 100);
        addProduct(report, "Spring Rolls", 2, 50);
        addProduct(report, "Mango Sticky Rice", 20, 150);

        List<ReportData.FamousSlice> slices = ReportData.famousSlices(report);
        check("Five famous items plus other", slices.size() == 6);
        check("Top item and colour", slices.get(0).name.equals("Pad Thai") && slices.get(0).color == 0xFFFF5A2A);
        check("Other slice collects the remainder",
                slices.get(5).name.equals("Other items") && slices.get(5).other
                        && Math.abs(slices.get(5).revenue - 150) < 0.001
                        && Math.abs(slices.get(5).quantity - 20) < 0.001);
        check("Famous total", Math.abs(ReportData.famousTotal(report, slices) - 1000) < 0.001);
        check("Short chart money", ReportData.shortMoney(850, "\u0E3F").equals("\u0E3F850")
                && ReportData.shortMoney(1500, "\u0E3F").equals("\u0E3F1.5K")
                && ReportData.shortMoney(1000000, "\u0E3F").equals("\u0E3F1.0M"));

        System.out.println("ReportSelfTest: " + checks + " checks OK");
    }

    private static void addProduct(ShopReport report, String name, double quantity, double revenue) {
        ReportProduct product = new ReportProduct();
        product.description = name;
        product.quantity = quantity;
        product.revenue = revenue;
        report.topProducts.add(product);
    }

    private static List<ReportDay> weekdays() {
        List<ReportDay> days = new java.util.ArrayList<ReportDay>();
        days.add(day("2026-12-14", 2, 120)); // Monday
        days.add(day("2026-12-21", 1, 30));  // Monday
        days.add(day("2026-12-15", 1, 60));  // Tuesday
        days.add(day("2026-12-20", 1, 200)); // Sunday
        days.add(day("not-a-day", 1, 999));
        return days;
    }

    private static ReportDay day(String date, int bills, double total) {
        ReportDay day = new ReportDay();
        day.day = date;
        day.bills = bills;
        day.total = total;
        return day;
    }

    private static void check(String name, boolean value) {
        checks++;
        if (!value) throw new IllegalStateException("FAILED: " + name);
        System.out.println("ok " + name);
    }
}
