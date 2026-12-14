package com.powerpos.mobile;

/** Desktop checks for the receipt text copies (80 mm and A4 layouts). */
public class ReceiptSelfTest {
    private static int checks;

    public static void main(String[] args) {
        SaleResult sale = new SaleResult();
        sale.shopName = "PowerPOS Demo Shop";
        sale.shopAddress = "128 Sukhumvit Road, Bangkok 10110";
        sale.shopPhone = "02 000 0000";
        sale.receiptNo = "REV-20261214-0001";
        sale.createdAt = "2026-12-14 13:30:00";
        sale.cashierName = "Alex Morgan";
        sale.paymentMethod = "qr";
        sale.priceTier = 2;
        sale.lineNames.add("Pad Thai");
        sale.lineUnits.add("plate");
        sale.lineBarcodes.add("001");
        sale.linePrices.add(89.00);
        sale.lineQtys.add(2.0);
        sale.lineTotals.add(178.00);
        sale.subtotal = 178.00;
        sale.vatAmount = 12.46;
        sale.total = 190.46;
        sale.paid = 190.46;
        sale.change = 0;
        sale.receiptFooter = "Thank you for visiting!";
        sale.note = "Table 5";

        String a4 = ReceiptRenderer.buildTextA4(sale);
        check("A4 text has the shop header", a4.startsWith("=") && a4.contains("POWERPOS DEMO SHOP"));
        check("A4 text uses the wider receipt line", a4.contains("Receipt   REV-20261214-0001") &&
                a4.contains("Date   2026-12-14 13:30"));
        check("A4 text has the item table", a4.contains("Item") && a4.contains("Unit price") &&
                a4.contains("Pad Thai") && a4.contains("178.00") && a4.contains("Price 2"));
        check("A4 text has totals and footer", a4.contains("TOTAL") && a4.contains("190.46") &&
                a4.contains("Thank you for visiting!") && a4.contains("Powered by PowerPOS mobile") &&
                a4.contains("Table 5"));
        int widest = 0;
        for (String line : a4.split("\n")) widest = Math.max(widest, line.length());
        check("A4 text is an 80-column copy", widest <= 80);

        String thermal = ReceiptRenderer.buildText(sale);
        check("80 mm text still works", thermal.contains("TOTAL") && thermal.contains("Powered by PowerPOS mobile"));

        System.out.println("ReceiptSelfTest: " + checks + " checks OK");
    }

    private static void check(String name, boolean value) {
        checks++;
        if (!value) throw new IllegalStateException("FAILED: " + name);
        System.out.println("ok " + name);
    }
}
