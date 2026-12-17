package com.powerpos.mobile;

import java.util.ArrayList;
import java.util.List;

class Shop {
    long id;
    String code = "";
    String name = "";
    String address = "";
    String phone = "";
    String email = "";
    String receiptHeader = "";
    String receiptFooter = "";
    String currencySymbol = "\u0E3F";
    boolean allowNegativeStock;
    boolean separateOrder;
    double vatPercent;
    double serviceChargePercent;
    int dailyBillQuota = 1000;
    String promptPayId = "";
    String promptPayName = "";
    String imagePath = "";
}

class User {
    long id;
    String username = "";
    String fullName = "";
    String role = "cashier";
    int priceTier = 1;
    String initials() {
        String source = fullName == null ? "" : fullName.trim();
        if (source.length() == 0) return "?";
        String[] parts = source.split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, 1).toUpperCase();
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
    String roleLabel() {
        if ("administrator".equalsIgnoreCase(role)) return "Administrator";
        if ("manager".equalsIgnoreCase(role)) return "Manager";
        if ("order".equalsIgnoreCase(role)) return "Order taker";
        return "Cashier";
    }
    boolean canManage() { return "administrator".equalsIgnoreCase(role) || "manager".equalsIgnoreCase(role); }
    boolean canImport() { return canManage(); }
    boolean canDiscount() { return canManage(); }
    boolean isAdmin() { return "administrator".equalsIgnoreCase(role); }
}

class Category {
    long id;
    String name = "";
    String slug = "";
    String color = "#FF5A2A";
    int sortOrder;
    int productCount;
}

class Product {
    long id;
    long shopId;
    Long categoryId;
    String barcode = "";
    String description = "";
    double qty;
    String unit = "";
    double lowStockLevel = 5;
    double price1;
    double price2;
    double price3;
    double cost;
    String imagePath = "";
    String imageFilename = "";
    String categoryName = "";
    boolean active = true;

    double priceForTier(int tier) {
        if (tier == 2) return price2 > 0 ? price2 : price1;
        if (tier == 3) return price3 > 0 ? price3 : price1;
        return price1;
    }
}

class CategoryDeleteResult {
    int productsMoved;
    int imagesDeleted;
    long bytesFreed;
    int imagesKeptShared;
}

class ProductDeleteResult {
    int productsDeleted;
    int imagesDeleted;
    long bytesFreed;
    int imagesKeptShared;
}

class ReportPayment {
    String method = "";
    int bills;
    double total;
}

class ReportProduct {
    String description = "";
    double quantity;
    double revenue;
}

class ReportDay {
    String day = "";
    int bills;
    double total;
}

class ReportMonth {
    String month = "";
    String label = "";
    int bills;
    double total;
    boolean current;
}

class ReportLowStock {
    String description = "";
    String unit = "";
    double quantity;
    double lowStockLevel;
}

class ShopReport {
    String from = "";
    String to = "";
    int bills;
    double items;
    double subtotal;
    double discount;
    double serviceCharge;
    double vatAmount;
    double total;
    double averageBill;
    double stockValue;
    double productRevenue;
    int productCount;
    int pendingCount;
    final List<ReportPayment> payments = new ArrayList<ReportPayment>();
    final List<ReportProduct> topProducts = new ArrayList<ReportProduct>();
    final List<ReportDay> days = new ArrayList<ReportDay>();
    final List<ReportMonth> months = new ArrayList<ReportMonth>();
    final List<ReportLowStock> lowStock = new ArrayList<ReportLowStock>();
}

class CartLine {
    Product product;
    double qty;
    long orderedAt;
    boolean locked;
    CartLine(Product product, double qty) {
        this.product = product;
        this.qty = qty;
        this.orderedAt = System.currentTimeMillis();
    }
    double lineTotal(int tier) { return Totals.round2(product.priceForTier(tier) * qty); }
}

class OrderGroup {
    Product product;
    double qty;
    final List<Long> orderedAt = new ArrayList<Long>();
}

class PendingItem {
    long productId;
    double qty;
    long orderedAt;
}

class PendingBill {
    long id;
    long userId;
    String cashierName = "";
    String note = "";
    double itemCount;
    double total;
    int priceTier = 1;
    double discount;
    String createdAt = "";
    String orderStartedAt = "";
    final List<PendingItem> items = new ArrayList<PendingItem>();
}

class SaleResult {
    long saleId;
    String receiptNo = "";
    double subtotal;
    double discount;
    double serviceCharge;
    double vatAmount;
    double total;
    double paid;
    double change;
    String paymentMethod = "cash";
    int priceTier = 1;
    String note = "";
    String createdAt = "";
    String cashierName = "";
    String shopName = "";
    String shopAddress = "";
    String shopPhone = "";
    String receiptHeader = "";
    String receiptFooter = "";
    String promptPayId = "";
    String promptPayName = "";
    String shopImagePath = "";
    String currencySymbol = "\u0E3F";
    final List<String> lineNames = new ArrayList<String>();
    final List<String> lineUnits = new ArrayList<String>();
    final List<String> lineBarcodes = new ArrayList<String>();
    final List<Double> linePrices = new ArrayList<Double>();
    final List<Double> lineQtys = new ArrayList<Double>();
    final List<Double> lineTotals = new ArrayList<Double>();
}

class SaleSummary {
    long id;
    String receiptNo = "";
    String createdAt = "";
    double subtotal;
    double discount;
    double total;
    double paid;
    String paymentMethod = "cash";
    String status = "completed";
    String note = "";
    String cashierName = "";
    int itemCount;
}

class DayStats {
    int bills;
    double revenue;
    int pendingCount;
}

class ImportOutcome {
    boolean ok;
    boolean updated;
    String filename = "";
    String message = "";
}

class OrderEvent {
    long id;
    String cashierName = "";
    String productName = "";
    double qty;
    String action = "";
    String orderStartedAt = "";
    String createdAt = "";
}

enum SyncEngine {
    MariaDb,
    PostgreSql
}

/** Connection details for the online database used by the Upgrade sync. */
class SyncSettings {
    SyncEngine engine = SyncEngine.MariaDb;
    String host = "";
    int port;
    String database = "";
    String user = "";
    String password = "";
    boolean rememberPassword;
    String webUploadUrl = "";
    String webUploadKey = "";
    boolean uploadImages;

    int defaultPort() { return engine == SyncEngine.PostgreSql ? 5432 : 3306; }
    int effectivePort() { return port > 0 ? port : defaultPort(); }

    SyncSettings copy() {
        SyncSettings copy = new SyncSettings();
        copy.engine = engine;
        copy.host = host;
        copy.port = port;
        copy.database = database;
        copy.user = user;
        copy.password = password;
        copy.rememberPassword = rememberPassword;
        copy.webUploadUrl = webUploadUrl;
        copy.webUploadKey = webUploadKey;
        copy.uploadImages = uploadImages;
        return copy;
    }
}

class SyncResult {
    boolean ok;
    String message = "";
    String serverVersion = "";
    int products;
    int categories;
    int sales;
    int saleItems;
}

class SaleExport {
    String receiptNo = "";
    String createdAt = "";
    int priceTier = 1;
    double subtotal;
    double discount;
    double serviceCharge;
    double vatAmount;
    double total;
    double paid;
    double change;
    String paymentMethod = "cash";
    String note = "";
    String cashierName = "";
    final List<SaleLineExport> lines = new ArrayList<SaleLineExport>();
}

class SaleLineExport {
    String barcode = "";
    String description = "";
    String unit = "";
    double qty;
    double unitPrice;
    double lineTotal;
}
