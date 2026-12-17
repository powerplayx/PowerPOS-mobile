package com.powerpos.mobile;

import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;

class Repo {
    private static final String DB_NAME = "powerpos.db";
    private static final int DB_VERSION = 5;
    private static final String[] TABLES = {
        "order_events", "sale_items", "sales", "stock_movements", "pending_bills", "products",
        "categories", "users", "sale_counters", "app_meta", "shops"
    };

    private final Context context;
    private final DBHelper helper;
    private final SQLiteDatabase db;

    Repo(Context context) {
        this.context = context.getApplicationContext();
        this.helper = new DBHelper(this.context);
        this.db = helper.getWritableDatabase();
    }

    void initialize() {
        Shop shop = getShop();
        if (shop == null) {
            createShop("POWERPOS", "PowerPOS Demo Shop", "128 Sukhumvit Road, Bangkok 10110");
            shop = getShop();
            shop.vatPercent = 7;
            shop.serviceChargePercent = 0;
            shop.currencySymbol = "\u0E3F";
            shop.receiptHeader = "PowerPOS Demo Shop";
            shop.receiptFooter = "Thank you for your visit!";
            shop.dailyBillQuota = 1000;
            saveShop(shop);
        }
        if (countUsers() == 0) {
            createUser("admin", "admin123", "Alex Morgan", "administrator", 1);
            createUser("manager", "manager123", "Morgan Lee", "manager", 1);
            createUser("cashier", "cashier123", "Nina Cash", "cashier", 1);
        }
        if (countProducts(shop.id) == 0) {
            try {
                seedMenu(shop);
            } catch (Exception ignored) { }
        }
    }

    // ---------------------------------------------------------------- shop ---

    Shop getShop() {
        Cursor c = db.rawQuery("SELECT * FROM shops ORDER BY id LIMIT 1", null);
        try {
            return c.moveToFirst() ? mapShop(c) : null;
        } finally {
            c.close();
        }
    }

    private long createShop(String code, String name, String address) {
        String now = now();
        ContentValues v = new ContentValues();
        v.put("code", code);
        v.put("name", name);
        v.put("address", address);
        v.put("receipt_header", name);
        v.put("receipt_footer", "Thank you for your visit!");
        v.put("currency_symbol", "\u0E3F");
        v.put("created_at", now);
        v.put("updated_at", now);
        return db.insert("shops", null, v);
    }

    void saveShop(Shop shop) {
        ContentValues v = new ContentValues();
        v.put("name", shop.name);
        v.put("address", shop.address);
        v.put("phone", shop.phone);
        v.put("email", shop.email);
        v.put("receipt_header", shop.receiptHeader);
        v.put("receipt_footer", shop.receiptFooter);
        v.put("currency_symbol", shop.currencySymbol);
        v.put("allow_negative_stock", shop.allowNegativeStock ? 1 : 0);
        v.put("separate_order", shop.separateOrder ? 1 : 0);
        v.put("vat_percent", shop.vatPercent);
        v.put("service_charge_percent", shop.serviceChargePercent);
        v.put("daily_bill_quota", shop.dailyBillQuota);
        v.put("promptpay_id", shop.promptPayId);
        v.put("promptpay_name", shop.promptPayName);
        v.put("image_path", shop.imagePath);
        v.put("updated_at", now());
        db.update("shops", v, "id = ?", new String[] { String.valueOf(shop.id) });
    }

    // --------------------------------------------------------------- users ---

    int countUsers() {
        return (int) scalar("SELECT COUNT(*) FROM users");
    }

    long createUser(String username, String password, String fullName, String role, int tier) {
        String now = now();
        ContentValues v = new ContentValues();
        v.put("username", username);
        v.put("password_hash", hashPassword(password));
        v.put("full_name", fullName);
        v.put("role", role);
        v.put("price_tier", tier);
        v.put("created_at", now);
        v.put("updated_at", now);
        return db.insert("users", null, v);
    }

    User authenticate(String username, String password) {
        Cursor c = db.rawQuery("SELECT * FROM users WHERE username = ? AND active = 1 LIMIT 1",
                new String[] { username == null ? "" : username.trim() });
        try {
            if (!c.moveToFirst()) return null;
            User user = mapUser(c);
            String hash = str(c, "password_hash");
            if (!verifyPassword(password == null ? "" : password, hash)) return null;
            ContentValues v = new ContentValues();
            v.put("last_login_at", now());
            db.update("users", v, "id = ?", new String[] { String.valueOf(user.id) });
            return user;
        } finally {
            c.close();
        }
    }

    User getUser(long id) {
        Cursor c = db.rawQuery("SELECT * FROM users WHERE id = ?", new String[] { String.valueOf(id) });
        try {
            return c.moveToFirst() ? mapUser(c) : null;
        } finally {
            c.close();
        }
    }

    // ---------------------------------------------------------- categories ---

    List<Category> getCategories(long shopId) {
        List<Category> list = new ArrayList<Category>();
        Cursor c = db.rawQuery(
                "SELECT c.*, (SELECT COUNT(*) FROM products p WHERE p.category_id = c.id AND p.active = 1) AS product_count " +
                "FROM categories c WHERE c.shop_id = ? AND c.active = 1 ORDER BY c.sort_order, c.name",
                new String[] { String.valueOf(shopId) });
        try {
            while (c.moveToNext()) {
                Category cat = new Category();
                cat.id = c.getLong(c.getColumnIndexOrThrow("id"));
                cat.name = str(c, "name");
                cat.slug = str(c, "slug");
                cat.color = str(c, "color");
                cat.sortOrder = (int) num(c, "sort_order");
                cat.productCount = (int) num(c, "product_count");
                list.add(cat);
            }
        } finally {
            c.close();
        }
        return list;
    }

    Category ensureCategory(long shopId, String name, String color) {
        String clean = name == null || name.trim().length() == 0 ? "Imported" : name.trim();
        String slug = ImageParser.slugify(clean);
        Cursor c = db.rawQuery("SELECT * FROM categories WHERE shop_id = ? AND slug = ? LIMIT 1",
                new String[] { String.valueOf(shopId), slug });
        try {
            if (c.moveToFirst()) {
                Category cat = new Category();
                cat.id = c.getLong(c.getColumnIndexOrThrow("id"));
                cat.name = str(c, "name");
                cat.slug = str(c, "slug");
                cat.color = str(c, "color");
                cat.sortOrder = (int) num(c, "sort_order");
                return cat;
            }
        } finally {
            c.close();
        }
        int order = (int) scalar("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM categories WHERE shop_id = " + shopId);
        ContentValues v = new ContentValues();
        v.put("shop_id", shopId);
        v.put("name", clean);
        v.put("slug", slug);
        v.put("color", color == null || color.length() == 0 ? "#FF5A2A" : color);
        v.put("sort_order", order);
        v.put("created_at", now());
        v.put("updated_at", now());
        Category cat = new Category();
        cat.id = db.insert("categories", null, v);
        cat.name = clean;
        cat.slug = slug;
        cat.color = v.getAsString("color");
        cat.sortOrder = order;
        return cat;
    }

    // ------------------------------------------------------------ products ---

    List<Product> getProducts(long shopId) {
        List<Product> list = new ArrayList<Product>();
        Cursor c = db.rawQuery(
                "SELECT p.*, COALESCE(c.name, '') AS category_name FROM products p " +
                "LEFT JOIN categories c ON c.id = p.category_id " +
                "WHERE p.shop_id = ? AND p.active = 1 ORDER BY p.description COLLATE NOCASE",
                new String[] { String.valueOf(shopId) });
        try {
            while (c.moveToNext()) list.add(mapProduct(c));
        } finally {
            c.close();
        }
        return list;
    }

    Product getProduct(long id) {
        Cursor c = db.rawQuery(
                "SELECT p.*, COALESCE(c.name, '') AS category_name FROM products p " +
                "LEFT JOIN categories c ON c.id = p.category_id WHERE p.id = ?",
                new String[] { String.valueOf(id) });
        try {
            return c.moveToFirst() ? mapProduct(c) : null;
        } finally {
            c.close();
        }
    }

    Category getCategory(long id) {
        Cursor c = db.rawQuery("SELECT c.*, (SELECT COUNT(*) FROM products p WHERE p.category_id = c.id AND p.active = 1) AS product_count " +
                "FROM categories c WHERE c.id = ? LIMIT 1", new String[] { String.valueOf(id) });
        try {
            if (!c.moveToFirst()) return null;
            Category cat = new Category();
            cat.id = c.getLong(c.getColumnIndexOrThrow("id"));
            cat.name = str(c, "name");
            cat.slug = str(c, "slug");
            cat.color = str(c, "color");
            cat.sortOrder = (int) num(c, "sort_order");
            cat.productCount = (int) num(c, "product_count");
            return cat;
        } finally {
            c.close();
        }
    }

    /** Every sale with its lines, for the online sync (same shape as the desktop export). */
    List<SaleExport> getSalesForSync(long shopId) {
        List<SaleExport> sales = new ArrayList<SaleExport>();
        Map<Long, SaleExport> byId = new HashMap<Long, SaleExport>();
        Cursor c = db.rawQuery(
                "SELECT s.*, COALESCE(u.full_name, '') AS cashier_name FROM sales s " +
                "LEFT JOIN users u ON u.id = s.user_id WHERE s.shop_id = ? ORDER BY s.id",
                new String[] { String.valueOf(shopId) });
        try {
            while (c.moveToNext()) {
                SaleExport sale = new SaleExport();
                sale.receiptNo = str(c, "receipt_no");
                sale.createdAt = str(c, "created_at");
                sale.priceTier = (int) num(c, "price_tier");
                sale.subtotal = num(c, "subtotal");
                sale.discount = num(c, "discount");
                sale.serviceCharge = num(c, "service_charge");
                sale.vatAmount = num(c, "vat_amount");
                sale.total = num(c, "total");
                sale.paid = num(c, "paid");
                sale.change = num(c, "change_amount");
                sale.paymentMethod = str(c, "payment_method");
                sale.note = str(c, "note");
                sale.cashierName = str(c, "cashier_name");
                sales.add(sale);
                byId.put(c.getLong(c.getColumnIndexOrThrow("id")), sale);
            }
        } finally {
            c.close();
        }
        Cursor lines = db.rawQuery(
                "SELECT si.sale_id, si.barcode, si.description, si.unit, si.qty, si.unit_price, si.line_total " +
                "FROM sale_items si JOIN sales s ON s.id = si.sale_id WHERE s.shop_id = ? ORDER BY si.sale_id, si.id",
                new String[] { String.valueOf(shopId) });
        try {
            while (lines.moveToNext()) {
                SaleExport sale = byId.get(lines.getLong(lines.getColumnIndexOrThrow("sale_id")));
                if (sale == null) continue;
                SaleLineExport line = new SaleLineExport();
                line.barcode = str(lines, "barcode");
                line.description = str(lines, "description");
                line.unit = str(lines, "unit");
                line.qty = num(lines, "qty");
                line.unitPrice = num(lines, "unit_price");
                line.lineTotal = num(lines, "line_total");
                sale.lines.add(line);
            }
        } finally {
            lines.close();
        }
        return sales;
    }

    Category saveCategory(long shopId, long categoryId, String name, String color) {
        String clean = name == null ? "" : name.trim();
        if (clean.length() == 0) throw new IllegalArgumentException("Category name is required.");
        String slug = ImageParser.slugify(clean);
        Cursor c = db.rawQuery("SELECT id FROM categories WHERE shop_id = ? AND (lower(name) = lower(?) OR slug = ?) AND id <> ? LIMIT 1",
                new String[] { String.valueOf(shopId), clean, slug, String.valueOf(categoryId) });
        try {
            if (c.moveToFirst()) throw new IllegalArgumentException("Another category already uses this name.");
        } finally {
            c.close();
        }
        ContentValues v = new ContentValues();
        v.put("name", clean);
        v.put("color", color == null || color.length() == 0 ? "#FF5A2A" : color);
        v.put("updated_at", now());
        if (categoryId == 0) {
            v.put("shop_id", shopId);
            v.put("slug", slug);
            v.put("sort_order", (int) scalar("SELECT COALESCE(MAX(sort_order), 0) + 10 FROM categories WHERE shop_id = " + shopId));
            v.put("active", 1);
            v.put("created_at", now());
            categoryId = db.insert("categories", null, v);
            if (categoryId < 0) throw new IllegalStateException("The category could not be saved.");
        } else {
            db.update("categories", v, "id = ? AND shop_id = ?", new String[] { String.valueOf(categoryId), String.valueOf(shopId) });
        }
        return getCategory(categoryId);
    }

    CategoryDeleteResult deleteCategory(long shopId, long categoryId) {
        Category category = getCategory(categoryId);
        if (category == null) throw new IllegalArgumentException("Category not found.");
        CategoryDeleteResult result = new CategoryDeleteResult();
        Cursor c = db.rawQuery("SELECT id, image_path FROM products WHERE shop_id = ? AND category_id = ?",
                new String[] { String.valueOf(shopId), String.valueOf(categoryId) });
        List<Long> ids = new ArrayList<Long>();
        List<String> paths = new ArrayList<String>();
        try {
            while (c.moveToNext()) {
                ids.add(c.getLong(0));
                paths.add(str(c, "image_path"));
            }
        } finally {
            c.close();
        }
        String root = context.getFilesDir().getAbsolutePath() + File.separator;
        String now = now();
        for (int i = 0; i < ids.size(); i++) {
            long productId = ids.get(i);
            String path = paths.get(i);
            if (path != null && path.length() > 0) {
                File file = new File(path);
                String absolute = file.getAbsolutePath();
                if (absolute.startsWith(root) && file.exists()) {
                    Cursor shared = db.rawQuery("SELECT COUNT(*) FROM products WHERE image_path = ? AND id <> ? AND (category_id IS NULL OR category_id <> ?)",
                            new String[] { path, String.valueOf(productId), String.valueOf(categoryId) });
                    long count;
                    try { count = shared.moveToFirst() ? shared.getLong(0) : 0; } finally { shared.close(); }
                    if (count == 0) {
                        long length = file.length();
                        if (file.delete()) { result.imagesDeleted++; result.bytesFreed += length; }
                    } else result.imagesKeptShared++;
                }
            }
            ContentValues v = new ContentValues();
            v.putNull("category_id");
            v.put("image_path", "");
            v.put("image_filename", "");
            v.put("updated_at", now);
            db.update("products", v, "id = ? AND shop_id = ?", new String[] { String.valueOf(productId), String.valueOf(shopId) });
            result.productsMoved++;
        }
        db.delete("categories", "id = ? AND shop_id = ?", new String[] { String.valueOf(categoryId), String.valueOf(shopId) });
        return result;
    }

    Product createProduct(Product product, long userId) {
        String description = product.description == null ? "" : product.description.trim();
        if (description.length() == 0) throw new IllegalArgumentException("Product description is required.");
        String barcode = product.barcode == null ? "" : product.barcode.trim();
        if (barcode.length() > 0) {
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM products WHERE shop_id = ? AND barcode = ? AND active = 1",
                    new String[] { String.valueOf(product.shopId), barcode });
            try {
                if (c.moveToFirst() && c.getLong(0) > 0) throw new IllegalArgumentException("Another product already uses this barcode.");
            } finally {
                c.close();
            }
        }
        String now = now();
        ContentValues v = new ContentValues();
        v.put("shop_id", product.shopId);
        if (product.categoryId == null) v.putNull("category_id"); else v.put("category_id", product.categoryId);
        v.put("barcode", barcode);
        v.put("description", description);
        v.put("qty", Totals.round3(product.qty));
        v.put("unit", product.unit == null ? "" : product.unit.trim());
        v.put("low_stock_level", Math.max(0, Totals.round3(product.lowStockLevel)));
        v.put("price1", Math.max(0, Totals.round2(product.price1)));
        v.put("price2", Math.max(0, Totals.round2(product.price2)));
        v.put("price3", Math.max(0, Totals.round2(product.price3)));
        v.put("cost", Math.max(0, Totals.round2(product.cost)));
        v.put("image_path", product.imagePath == null ? "" : product.imagePath);
        v.put("image_filename", product.imageFilename == null ? "" : product.imageFilename);
        v.put("active", 1);
        v.put("created_at", now);
        v.put("updated_at", now);
        long id = db.insert("products", null, v);
        if (id < 0) throw new IllegalStateException("The product could not be saved.");
        if (Math.abs(product.qty) > 0.0005)
            addMovement(product.shopId, id, userId, "opening", product.qty, product.qty, barcode, "Manual product", now);
        return getProduct(id);
    }

    Product updateProduct(Product product, boolean allowNegativeStock, long userId) {
        Product existing = getProduct(product.id);
        if (existing == null) throw new IllegalArgumentException("Product not found.");
        String description = product.description == null ? "" : product.description.trim();
        if (description.length() == 0) throw new IllegalArgumentException("Product description is required.");
        String barcode = product.barcode == null ? "" : product.barcode.trim();
        if (barcode.length() > 0) {
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM products WHERE shop_id = ? AND barcode = ? AND id <> ? AND active = 1",
                    new String[] { String.valueOf(product.shopId), barcode, String.valueOf(product.id) });
            try {
                if (c.moveToFirst() && c.getLong(0) > 0) throw new IllegalArgumentException("Another product already uses this barcode.");
            } finally {
                c.close();
            }
        }
        double qty = Totals.round3(product.qty);
        if (!allowNegativeStock && qty < 0) throw new IllegalArgumentException("Stock cannot be negative for this shop.");
        String now = now();
        ContentValues v = new ContentValues();
        if (product.categoryId == null) v.putNull("category_id"); else v.put("category_id", product.categoryId);
        v.put("barcode", barcode);
        v.put("description", description);
        v.put("qty", qty);
        v.put("unit", product.unit == null ? "" : product.unit.trim());
        v.put("low_stock_level", Math.max(0, Totals.round3(product.lowStockLevel)));
        v.put("price1", Math.max(0, Totals.round2(product.price1)));
        v.put("price2", Math.max(0, Totals.round2(product.price2)));
        v.put("price3", Math.max(0, Totals.round2(product.price3)));
        v.put("cost", Math.max(0, Totals.round2(product.cost)));
        String newImage = product.imagePath == null ? "" : product.imagePath;
        v.put("image_path", newImage);
        v.put("image_filename", product.imageFilename == null ? "" : product.imageFilename);
        v.put("updated_at", now);
        db.update("products", v, "id = ? AND shop_id = ?", new String[] { String.valueOf(product.id), String.valueOf(product.shopId) });
        if (!newImage.equals(existing.imagePath == null ? "" : existing.imagePath)) {
            deleteReplacedImage(existing.imagePath, product.id);
        }
        if (Math.abs(qty - existing.qty) > 0.0005)
            addMovement(product.shopId, product.id, userId, "adjustment", qty - existing.qty, qty, barcode, "Product editor", now);
        return getProduct(product.id);
    }

    private void deleteReplacedImage(String oldPath, long productId) {
        if (oldPath == null || oldPath.length() == 0) return;
        File old = new File(oldPath);
        String root = context.getFilesDir().getAbsolutePath() + File.separator;
        if (!old.getAbsolutePath().startsWith(root) || !old.exists()) return;
        Cursor shared = db.rawQuery("SELECT COUNT(*) FROM products WHERE image_path = ? AND id <> ? AND active = 1",
                new String[] { oldPath, String.valueOf(productId) });
        long count;
        try { count = shared.moveToFirst() ? shared.getLong(0) : 0; } finally { shared.close(); }
        if (count == 0) old.delete();
    }

    ProductDeleteResult deleteProducts(long shopId, List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) throw new IllegalArgumentException("Select at least one product.");
        ProductDeleteResult result = new ProductDeleteResult();
        String root = context.getFilesDir().getAbsolutePath() + File.separator;
        String now = now();
        for (Long idValue : productIds) {
            long id = idValue.longValue();
            Product product = getProduct(id);
            if (product == null || product.shopId != shopId) continue;
            String path = product.imagePath;
            if (path != null && path.length() > 0) {
                File file = new File(path);
                String absolute = file.getAbsolutePath();
                if (absolute.startsWith(root) && file.exists()) {
                    Cursor shared = db.rawQuery("SELECT COUNT(*) FROM products WHERE image_path = ? AND id <> ? AND active = 1",
                            new String[] { path, String.valueOf(id) });
                    long count;
                    try { count = shared.moveToFirst() ? shared.getLong(0) : 0; } finally { shared.close(); }
                    if (count == 0) {
                        long length = file.length();
                        if (file.delete()) { result.imagesDeleted++; result.bytesFreed += length; }
                    } else result.imagesKeptShared++;
                }
            }
            ContentValues v = new ContentValues();
            v.put("active", 0);
            v.put("image_path", "");
            v.put("image_filename", "");
            v.put("updated_at", now);
            db.update("products", v, "id = ? AND shop_id = ?", new String[] { String.valueOf(id), String.valueOf(shopId) });
            if (Math.abs(product.qty) > 0.0005)
                addMovement(shopId, id, -1, "adjustment", -product.qty, 0, product.barcode, "Product deleted", now);
            result.productsDeleted++;
        }
        if (result.productsDeleted == 0) throw new IllegalArgumentException("No matching products were found.");
        return result;
    }

    ShopReport getReport(long shopId, String start, String end) {
        ShopReport report = new ShopReport();
        report.from = start;
        report.to = end;
        Cursor c = db.rawQuery("SELECT COUNT(*) AS bills, COALESCE(SUM(subtotal),0) AS subtotal, COALESCE(SUM(discount),0) AS discount, " +
                "COALESCE(SUM(service_charge),0) AS service, COALESCE(SUM(vat_amount),0) AS vat, COALESCE(SUM(total),0) AS total " +
                "FROM sales WHERE shop_id = ? AND status = 'completed' AND created_at >= ? AND created_at < ?",
                new String[] { String.valueOf(shopId), start, end });
        try {
            if (c.moveToFirst()) {
                report.bills = (int) num(c, "bills");
                report.subtotal = num(c, "subtotal");
                report.discount = num(c, "discount");
                report.serviceCharge = num(c, "service");
                report.vatAmount = num(c, "vat");
                report.total = num(c, "total");
                report.averageBill = report.bills == 0 ? 0 : report.total / report.bills;
            }
        } finally {
            c.close();
        }
        report.items = scalar("SELECT COALESCE(SUM(si.qty),0) FROM sale_items si JOIN sales s ON s.id = si.sale_id " +
                "WHERE s.shop_id = " + shopId + " AND s.status = 'completed' AND s.created_at >= '" + start + "' AND s.created_at < '" + end + "'");
        report.productRevenue = scalar("SELECT COALESCE(SUM(si.line_total),0) FROM sale_items si JOIN sales s ON s.id = si.sale_id " +
                "WHERE s.shop_id = " + shopId + " AND s.status = 'completed' AND s.created_at >= '" + start + "' AND s.created_at < '" + end + "'");
        report.productCount = countProducts(shopId);
        report.pendingCount = countPending(shopId);
        report.stockValue = scalar("SELECT COALESCE(SUM(qty * cost),0) FROM products WHERE shop_id = " + shopId + " AND active = 1");
        c = db.rawQuery("SELECT payment_method, COUNT(*) AS bills, COALESCE(SUM(total),0) AS total FROM sales " +
                "WHERE shop_id = ? AND status = 'completed' AND created_at >= ? AND created_at < ? GROUP BY payment_method ORDER BY total DESC",
                new String[] { String.valueOf(shopId), start, end });
        try {
            while (c.moveToNext()) {
                ReportPayment p = new ReportPayment();
                p.method = str(c, "payment_method");
                p.bills = (int) num(c, "bills");
                p.total = num(c, "total");
                report.payments.add(p);
            }
        } finally {
            c.close();
        }
        c = db.rawQuery("SELECT si.description, COALESCE(SUM(si.qty),0) AS qty, COALESCE(SUM(si.line_total),0) AS revenue " +
                "FROM sale_items si JOIN sales s ON s.id = si.sale_id WHERE s.shop_id = ? AND s.status = 'completed' " +
                "AND s.created_at >= ? AND s.created_at < ? GROUP BY si.description ORDER BY revenue DESC LIMIT 10",
                new String[] { String.valueOf(shopId), start, end });
        try {
            while (c.moveToNext()) {
                ReportProduct p = new ReportProduct();
                p.description = str(c, "description");
                p.quantity = num(c, "qty");
                p.revenue = num(c, "revenue");
                report.topProducts.add(p);
            }
        } finally {
            c.close();
        }
        c = db.rawQuery("SELECT substr(created_at,1,10) AS day, COUNT(*) AS bills, COALESCE(SUM(total),0) AS total " +
                "FROM sales WHERE shop_id = ? AND status = 'completed' AND created_at >= ? AND created_at < ? " +
                "GROUP BY day ORDER BY day ASC", new String[] { String.valueOf(shopId), start, end });
        try {
            while (c.moveToNext()) {
                ReportDay d = new ReportDay();
                d.day = str(c, "day");
                d.bills = (int) num(c, "bills");
                d.total = num(c, "total");
                report.days.add(d);
            }
        } finally {
            c.close();
        }
        Calendar monthStart = Calendar.getInstance();
        monthStart.set(Calendar.DAY_OF_MONTH, 1);
        monthStart.set(Calendar.HOUR_OF_DAY, 0);
        monthStart.set(Calendar.MINUTE, 0);
        monthStart.set(Calendar.SECOND, 0);
        monthStart.set(Calendar.MILLISECOND, 0);
        monthStart.add(Calendar.MONTH, -11);
        Calendar monthEnd = (Calendar) monthStart.clone();
        monthEnd.add(Calendar.MONTH, 12);
        SimpleDateFormat stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat monthKey = new SimpleDateFormat("yyyy-MM", Locale.US);
        SimpleDateFormat monthLabel = new SimpleDateFormat("MMM yyyy", Locale.US);
        Map<String, ReportMonth> monthly = new HashMap<String, ReportMonth>();
        c = db.rawQuery("SELECT substr(created_at,1,7) AS sale_month, COUNT(*) AS bills, COALESCE(SUM(total),0) AS total " +
                "FROM sales WHERE shop_id = ? AND status = 'completed' AND created_at >= ? AND created_at < ? " +
                "GROUP BY sale_month ORDER BY sale_month ASC",
                new String[] { String.valueOf(shopId), stamp.format(monthStart.getTime()), stamp.format(monthEnd.getTime()) });
        try {
            while (c.moveToNext()) {
                ReportMonth month = new ReportMonth();
                month.month = str(c, "sale_month");
                month.bills = (int) num(c, "bills");
                month.total = num(c, "total");
                monthly.put(month.month, month);
            }
        } finally {
            c.close();
        }
        for (int i = 0; i < 12; i++) {
            Calendar month = (Calendar) monthStart.clone();
            month.add(Calendar.MONTH, i);
            String key = monthKey.format(month.getTime());
            ReportMonth row = monthly.get(key);
            if (row == null) row = new ReportMonth();
            row.month = key;
            row.label = monthLabel.format(month.getTime());
            row.current = i == 11;
            report.months.add(row);
        }
        c = db.rawQuery("SELECT description, unit, qty, low_stock_level FROM products WHERE shop_id = ? AND active = 1 " +
                "AND qty <= low_stock_level ORDER BY qty ASC, description COLLATE NOCASE ASC LIMIT 20",
                new String[] { String.valueOf(shopId) });
        try {
            while (c.moveToNext()) {
                ReportLowStock l = new ReportLowStock();
                l.description = str(c, "description");
                l.unit = str(c, "unit");
                l.quantity = num(c, "qty");
                l.lowStockLevel = num(c, "low_stock_level");
                report.lowStock.add(l);
            }
        } finally {
            c.close();
        }
        return report;
    }

    int countProducts(long shopId) {
        return (int) scalar("SELECT COUNT(*) FROM products WHERE shop_id = " + shopId + " AND active = 1");
    }

    int countPending(long shopId) {
        return (int) scalar("SELECT COUNT(*) FROM pending_bills WHERE shop_id = " + shopId);
    }

    // ---------------------------------------------------------------- hold ---

    PendingBill holdBill(long shopId, long userId, int tier, List<CartLine> lines, double discount, String note) {
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("Add at least one product before holding.");
        if (lines.size() > 100) throw new IllegalArgumentException("A bill can hold at most 100 lines.");
        if (countPending(shopId) >= 50) throw new IllegalArgumentException("You have 50 pending bills. Resume or delete one first.");

        double subtotal = 0;
        double itemCount = 0;
        long orderStartedAt = 0;
        JSONArray items = new JSONArray();
        for (CartLine line : lines) {
            if (line.qty == 0) continue;
            Product product = getProduct(line.product.id);
            if (product == null) throw new IllegalArgumentException("One of the products is no longer available.");
            double price = product.priceForTier(tier);
            subtotal += price * line.qty;
            itemCount += line.qty;
            long orderedAt = line.orderedAt > 0 ? line.orderedAt : System.currentTimeMillis();
            if (orderStartedAt == 0 || orderedAt < orderStartedAt) orderStartedAt = orderedAt;
            try {
                JSONObject item = new JSONObject();
                item.put("product_id", product.id);
                item.put("qty", Totals.round3(line.qty));
                item.put("ordered_at", orderedAt);
                items.put(item);
            } catch (Exception ignored) { }
        }
        if (items.length() == 0) throw new IllegalArgumentException("The bill does not contain any valid products.");
        subtotal = Totals.round2(subtotal);
        double appliedDiscount = Totals.round2(Math.min(Math.max(0, discount), subtotal));
        String shortNote = note == null ? "" : note.trim();
        if (shortNote.length() > 80) shortNote = shortNote.substring(0, 80);
        String now = now();
        String orderStarted = orderStartedAt > 0
                ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(orderStartedAt))
                : now;

        ContentValues v = new ContentValues();
        v.put("shop_id", shopId);
        v.put("user_id", userId);
        v.put("order_started_at", orderStarted);
        v.put("price_tier", tier);
        v.put("discount", appliedDiscount);
        v.put("note", shortNote);
        v.put("customer_email", "");
        v.put("item_count", itemCount);
        v.put("total", Totals.round2(subtotal - appliedDiscount));
        v.put("items_json", items.toString());
        v.put("created_at", now);
        v.put("updated_at", now);
        long id = db.insert("pending_bills", null, v);
        if (id < 0) throw new IllegalStateException("The bill could not be held.");

        PendingBill bill = new PendingBill();
        bill.id = id;
        bill.userId = userId;
        bill.note = shortNote;
        bill.itemCount = itemCount;
        bill.total = Totals.round2(subtotal - appliedDiscount);
        bill.priceTier = tier;
        bill.discount = appliedDiscount;
        bill.createdAt = now;
        bill.orderStartedAt = now;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            PendingItem item = new PendingItem();
            item.productId = o.optLong("product_id");
            item.qty = o.optDouble("qty", 0);
            bill.items.add(item);
        }
        return bill;
    }

    List<PendingBill> getPendingBills(long shopId) {
        List<PendingBill> list = new ArrayList<PendingBill>();
        Cursor c = db.rawQuery(
                "SELECT pb.*, u.full_name AS cashier_name FROM pending_bills pb " +
                "LEFT JOIN users u ON u.id = pb.user_id WHERE pb.shop_id = ? " +
                "ORDER BY pb.created_at DESC, pb.id DESC", new String[] { String.valueOf(shopId) });
        try {
            while (c.moveToNext()) list.add(mapPending(c));
        } finally {
            c.close();
        }
        return list;
    }

    PendingBill takePending(long shopId, long id) {
        db.beginTransaction();
        try {
            PendingBill bill = null;
            Cursor c = db.rawQuery(
                    "SELECT pb.*, u.full_name AS cashier_name FROM pending_bills pb " +
                    "LEFT JOIN users u ON u.id = pb.user_id WHERE pb.id = ? AND pb.shop_id = ?",
                    new String[] { String.valueOf(id), String.valueOf(shopId) });
            try {
                if (c.moveToFirst()) bill = mapPending(c);
            } finally {
                c.close();
            }
            if (bill == null) throw new IllegalArgumentException("That pending bill was not found.");
            db.delete("pending_bills", "id = ? AND shop_id = ?", new String[] { String.valueOf(id), String.valueOf(shopId) });
            db.setTransactionSuccessful();
            return bill;
        } finally {
            db.endTransaction();
        }
    }

    void deletePending(long shopId, long id) {
        int changed = db.delete("pending_bills", "id = ? AND shop_id = ?", new String[] { String.valueOf(id), String.valueOf(shopId) });
        if (changed < 1) throw new IllegalArgumentException("That pending bill was not found.");
    }

    // ------------------------------------------------------------ checkout ---

    SaleResult checkout(long userId, int tier, List<CartLine> lines, double discount, String method, double paid, String note) {
        Shop shop = getShop();
        if (shop == null) throw new IllegalArgumentException("This shop is not available.");
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("Add at least one product to the order.");
        if (lines.size() > 100) throw new IllegalArgumentException("A sale can contain at most 100 lines.");
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int billsToday = (int) scalar("SELECT COUNT(*) FROM sales WHERE shop_id = " + shop.id + " AND substr(created_at, 1, 10) = '" + today + "'");
        if (shop.dailyBillQuota > 0 && billsToday >= shop.dailyBillQuota) {
            throw new IllegalArgumentException("The daily bill quota for this shop has been reached.");
        }
        if (tier < 1 || tier > 3) tier = 1;
        String payMethod = method == null ? "cash" : method.trim().toLowerCase(Locale.US);
        if (!payMethod.equals("cash") && !payMethod.equals("card") && !payMethod.equals("qr")
                && !payMethod.equals("transfer") && !payMethod.equals("other")) {
            throw new IllegalArgumentException("Choose a valid payment method.");
        }

        List<Product> products = new ArrayList<Product>();
        List<Double> quantities = new ArrayList<Double>();
        List<Double> prices = new ArrayList<Double>();
        double subtotal = 0;
        for (CartLine line : lines) {
            double qty = Totals.round3(line.qty);
            if (qty <= 0) throw new IllegalArgumentException("A quantity must be greater than zero.");
            Product product = getProduct(line.product.id);
            if (product == null) throw new IllegalArgumentException("One of the products is no longer available.");
            if (!shop.allowNegativeStock && qty > product.qty + 0.0005) {
                throw new IllegalArgumentException("Only " + Totals.quantityWithUnit(product.qty, product.unit)
                        + " of \"" + product.description + "\" remain in stock.");
            }
            double price = Totals.round2(product.priceForTier(tier));
            subtotal += Totals.round2(price * qty);
            products.add(product);
            quantities.add(qty);
            prices.add(price);
        }
        subtotal = Totals.round2(subtotal);
        double appliedDiscount = Totals.round2(Math.max(0, discount));
        if (appliedDiscount > subtotal) throw new IllegalArgumentException("The discount cannot be greater than the subtotal.");
        OrderTotals totals = Totals.compute(subtotal, appliedDiscount, shop.serviceChargePercent, shop.vatPercent);
        double paidCash = "cash".equals(payMethod) ? Totals.round2(Math.max(0, paid)) : totals.total;
        if (paidCash < totals.total) throw new IllegalArgumentException("The amount received is less than the total due.");
        String shortNote = note == null ? "" : note.trim();
        if (shortNote.length() > 255) shortNote = shortNote.substring(0, 255);

        SaleResult result = new SaleResult();
        db.beginTransaction();
        try {
            String now = now();
            String prefix = receiptPrefix(shop.code);
            String datePart = new SimpleDateFormat("yyMMdd", Locale.US).format(new Date());
            long sequence = scalar("SELECT COALESCE(last_number, 0) + 1 FROM sale_counters WHERE shop_id = " + shop.id
                    + " AND sale_date = '" + today + "'");
            if (sequence <= 0) sequence = 1;
            ContentValues counter = new ContentValues();
            counter.put("shop_id", shop.id);
            counter.put("sale_date", today);
            counter.put("last_number", sequence);
            db.insertWithOnConflict("sale_counters", null, counter, SQLiteDatabase.CONFLICT_REPLACE);
            String receiptNo = prefix + "-" + datePart + "-" + String.format(Locale.US, "%04d", sequence);

            ContentValues sale = new ContentValues();
            sale.put("shop_id", shop.id);
            sale.put("user_id", userId);
            sale.put("receipt_no", receiptNo);
            sale.put("price_tier", tier);
            sale.put("subtotal", totals.subtotal);
            sale.put("discount", totals.discount);
            sale.put("service_charge", totals.serviceCharge);
            sale.put("vat_amount", totals.vatAmount);
            sale.put("service_charge_percent", shop.serviceChargePercent);
            sale.put("vat_percent", shop.vatPercent);
            sale.put("total", totals.total);
            sale.put("paid", paidCash);
            sale.put("change_amount", Totals.round2(paidCash - totals.total));
            sale.put("payment_method", payMethod);
            sale.put("status", "completed");
            sale.put("note", shortNote);
            sale.put("customer_email", "");
            sale.put("created_at", now);
            long saleId = db.insert("sales", null, sale);
            if (saleId < 0) throw new IllegalStateException("The sale could not be saved.");

            for (int i = 0; i < products.size(); i++) {
                Product product = products.get(i);
                double qty = quantities.get(i);
                double price = prices.get(i);
                double lineTotal = Totals.round2(price * qty);
                ContentValues item = new ContentValues();
                item.put("sale_id", saleId);
                item.put("product_id", product.id);
                item.put("barcode", product.barcode);
                item.put("description", product.description);
                item.put("unit", product.unit);
                item.put("qty", qty);
                item.put("unit_price", price);
                item.put("line_total", lineTotal);
                db.insert("sale_items", null, item);

                double newQty = Totals.round3(product.qty - qty);
                ContentValues update = new ContentValues();
                update.put("qty", newQty);
                update.put("updated_at", now);
                db.update("products", update, "id = ?", new String[] { String.valueOf(product.id) });
                ContentValues movement = new ContentValues();
                movement.put("shop_id", shop.id);
                movement.put("product_id", product.id);
                movement.put("user_id", userId);
                movement.put("type", "sale");
                movement.put("qty_change", -qty);
                movement.put("qty_after", newQty);
                movement.put("reference", receiptNo);
                movement.put("note", "Sold at Price " + tier);
                movement.put("created_at", now);
                db.insert("stock_movements", null, movement);

                result.lineNames.add(product.description);
                result.lineUnits.add(product.unit);
                result.lineBarcodes.add(product.barcode);
                result.linePrices.add(price);
                result.lineQtys.add(qty);
                result.lineTotals.add(lineTotal);
            }
            compactReceiptLines(result);
            db.setTransactionSuccessful();

            result.saleId = saleId;
            result.receiptNo = receiptNo;
            result.subtotal = totals.subtotal;
            result.discount = totals.discount;
            result.serviceCharge = totals.serviceCharge;
            result.vatAmount = totals.vatAmount;
            result.total = totals.total;
            result.paid = paidCash;
            result.change = Totals.round2(paidCash - totals.total);
            result.paymentMethod = payMethod;
            result.priceTier = tier;
            result.note = shortNote;
            result.createdAt = now;
        } finally {
            db.endTransaction();
        }
        User cashier = getUser(userId);
        result.cashierName = cashier == null ? "Staff" : cashier.fullName;
        result.shopName = shop.name;
        result.shopAddress = shop.address;
        result.shopPhone = shop.phone;
        result.receiptHeader = shop.receiptHeader;
        result.receiptFooter = shop.receiptFooter;
        result.promptPayId = shop.promptPayId;
        result.promptPayName = shop.promptPayName;
        result.shopImagePath = shop.imagePath;
        result.currencySymbol = shop.currencySymbol;
        return result;
    }

    SaleResult getSale(long saleId) {
        Cursor c = db.rawQuery("SELECT s.*, u.full_name AS cashier_name FROM sales s LEFT JOIN users u ON u.id = s.user_id WHERE s.id = ?",
                new String[] { String.valueOf(saleId) });
        try {
            if (!c.moveToFirst()) return null;
            SaleResult r = new SaleResult();
            r.saleId = c.getLong(c.getColumnIndexOrThrow("id"));
            r.receiptNo = str(c, "receipt_no");
            r.subtotal = num(c, "subtotal");
            r.discount = num(c, "discount");
            r.serviceCharge = num(c, "service_charge");
            r.vatAmount = num(c, "vat_amount");
            r.total = num(c, "total");
            r.paid = num(c, "paid");
            r.change = num(c, "change_amount");
            r.paymentMethod = str(c, "payment_method");
            r.priceTier = (int) num(c, "price_tier");
            r.note = str(c, "note");
            r.createdAt = str(c, "created_at");
            r.cashierName = str(c, "cashier_name");
            Shop shop = getShop();
            if (shop != null) {
                r.shopName = shop.name;
                r.shopAddress = shop.address;
                r.shopPhone = shop.phone;
                r.receiptHeader = shop.receiptHeader;
                r.receiptFooter = shop.receiptFooter;
                r.promptPayId = shop.promptPayId;
                r.promptPayName = shop.promptPayName;
                r.shopImagePath = shop.imagePath;
                r.currencySymbol = shop.currencySymbol;
            }
            Cursor items = db.rawQuery("SELECT * FROM sale_items WHERE sale_id = ? ORDER BY id", new String[] { String.valueOf(saleId) });
            try {
                while (items.moveToNext()) {
                    r.lineNames.add(str(items, "description"));
                    r.lineUnits.add(str(items, "unit"));
                    r.linePrices.add(num(items, "unit_price"));
                    r.lineQtys.add(num(items, "qty"));
                    r.lineTotals.add(num(items, "line_total"));
                    r.lineBarcodes.add(str(items, "barcode"));
                }
            } finally {
                items.close();
            }
            compactReceiptLines(r);
            return r;
        } finally {
            c.close();
        }
    }

    List<SaleSummary> getRecentSales(long shopId, int limit) {
        List<SaleSummary> list = new ArrayList<SaleSummary>();
        Cursor c = db.rawQuery(
                "SELECT s.*, u.full_name AS cashier_name, " +
                "(SELECT COALESCE(SUM(si.qty), 0) FROM sale_items si WHERE si.sale_id = s.id) AS item_count " +
                "FROM sales s LEFT JOIN users u ON u.id = s.user_id WHERE s.shop_id = ? ORDER BY s.id DESC LIMIT ?",
                new String[] { String.valueOf(shopId), String.valueOf(limit) });
        try {
            while (c.moveToNext()) {
                SaleSummary s = new SaleSummary();
                s.id = c.getLong(c.getColumnIndexOrThrow("id"));
                s.receiptNo = str(c, "receipt_no");
                s.createdAt = str(c, "created_at");
                s.subtotal = num(c, "subtotal");
                s.discount = num(c, "discount");
                s.total = num(c, "total");
                s.paid = num(c, "paid");
                s.paymentMethod = str(c, "payment_method");
                s.status = str(c, "status");
                s.note = str(c, "note");
                s.cashierName = str(c, "cashier_name");
                s.itemCount = (int) num(c, "item_count");
                list.add(s);
            }
        } finally {
            c.close();
        }
        return list;
    }

    long nextBillNumber(long shopId) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        long sequence = scalar("SELECT COALESCE(last_number, 0) + 1 FROM sale_counters WHERE shop_id = "
                + shopId + " AND sale_date = '" + today + "'");
        return sequence <= 0 ? 1 : sequence;
    }

    DayStats getDayStats(long shopId) {
        DayStats stats = new DayStats();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        Cursor c = db.rawQuery("SELECT COUNT(*) AS bills, COALESCE(SUM(total), 0) AS revenue FROM sales " +
                "WHERE shop_id = ? AND substr(created_at, 1, 10) = ?", new String[] { String.valueOf(shopId), today });
        try {
            if (c.moveToFirst()) {
                stats.bills = (int) num(c, "bills");
                stats.revenue = num(c, "revenue");
            }
        } finally {
            c.close();
        }
        stats.pendingCount = countPending(shopId);
        return stats;
    }

    // -------------------------------------------------------------- import ---

    ImportOutcome importPhoto(String filename, InputStream input, Category category, boolean updateStock,
                              long userId, boolean reencode) {
        ImportOutcome outcome = new ImportOutcome();
        outcome.filename = filename == null ? "" : filename;
        ParsedImage parsed = ImageParser.parse(filename);
        if (!parsed.ok) {
            outcome.ok = false;
            outcome.message = parsed.error;
            return outcome;
        }
        File dir = new File(context.getFilesDir(), "products");
        if (!dir.exists() && !dir.mkdirs()) {
            outcome.message = "The product image folder could not be created.";
            return outcome;
        }
        String safeName = ImageParser.slugify(parsed.description) + "-" + ImageParser.slugify(parsed.barcode) + ".jpg";
        File target = new File(dir, safeName);
        try {
            saveImage(input, target, reencode);
        } catch (Exception ex) {
            outcome.message = "The image could not be read: " + ex.getMessage();
            return outcome;
        }

        Product existing = null;
        Cursor c = db.rawQuery("SELECT * FROM products WHERE shop_id = (SELECT id FROM shops ORDER BY id LIMIT 1) " +
                "AND barcode = ? AND description = ? LIMIT 1", new String[] { parsed.barcode, parsed.description });
        try {
            if (c.moveToFirst()) existing = mapProduct(c);
        } finally {
            c.close();
        }
        if (existing == null) existing = getProductByBarcode(parsed.barcode);

        String now = now();
        try {
            if (existing != null) {
                double newQty = updateStock ? parsed.qty : existing.qty;
                ContentValues v = new ContentValues();
                v.put("category_id", category == null ? null : category.id);
                v.put("description", parsed.description);
                v.put("qty", newQty);
                v.put("unit", parsed.unit);
                v.put("price1", parsed.price1);
                v.put("price2", parsed.price2);
                v.put("price3", parsed.price3);
                v.put("image_path", target.getAbsolutePath());
                v.put("image_filename", target.getName());
                v.put("active", 1);
                v.put("updated_at", now);
                db.update("products", v, "id = ?", new String[] { String.valueOf(existing.id) });
                if (Math.abs(newQty - existing.qty) > 0.0005) {
                    addMovement(existing.shopId, existing.id, userId, "import", newQty - existing.qty, newQty,
                            parsed.barcode, "Stock set from imported filename", now);
                }
                outcome.ok = true;
                outcome.updated = true;
                outcome.message = "Updated " + parsed.description;
            } else {
                Shop shop = getShop();
                ContentValues v = new ContentValues();
                v.put("shop_id", shop == null ? 1 : shop.id);
                if (category != null) v.put("category_id", category.id);
                v.put("barcode", parsed.barcode);
                v.put("description", parsed.description);
                v.put("qty", parsed.qty);
                v.put("unit", parsed.unit);
                v.put("low_stock_level", 5);
                v.put("price1", parsed.price1);
                v.put("price2", parsed.price2);
                v.put("price3", parsed.price3);
                v.put("cost", 0);
                v.put("image_path", target.getAbsolutePath());
                v.put("image_filename", target.getName());
                v.put("active", 1);
                v.put("created_at", now);
                v.put("updated_at", now);
                long id = db.insert("products", null, v);
                if (id < 0) throw new IllegalStateException("The product could not be saved.");
                addMovement(shop == null ? 1 : shop.id, id, userId, "import", parsed.qty, parsed.qty,
                        parsed.barcode, "Created from imported filename", now);
                outcome.ok = true;
                outcome.updated = false;
                outcome.message = "Added " + parsed.description;
            }
        } catch (Exception ex) {
            outcome.ok = false;
            outcome.message = "The product could not be saved: " + ex.getMessage();
        }
        return outcome;
    }

    private Product getProductByBarcode(String barcode) {
        Shop shop = getShop();
        if (shop == null) return null;
        Cursor c = db.rawQuery("SELECT * FROM products WHERE shop_id = ? AND barcode = ? LIMIT 1",
                new String[] { String.valueOf(shop.id), barcode });
        try {
            return c.moveToFirst() ? mapProduct(c) : null;
        } finally {
            c.close();
        }
    }

    void setStock(long shopId, long productId, double qty, long userId, String note) {
        Product product = getProduct(productId);
        if (product == null) throw new IllegalArgumentException("Product not found.");
        double next = Totals.round3(qty);
        String now = now();
        ContentValues v = new ContentValues();
        v.put("qty", next);
        v.put("updated_at", now);
        db.update("products", v, "id = ?", new String[] { String.valueOf(productId) });
        addMovement(shopId, productId, userId, "adjustment", next - product.qty, next, product.barcode,
                note == null ? "Stock adjustment" : note, now);
    }

    private static void compactReceiptLines(SaleResult result) {
        List<String> names = new ArrayList<String>();
        List<String> units = new ArrayList<String>();
        List<String> barcodes = new ArrayList<String>();
        List<Double> prices = new ArrayList<Double>();
        List<Double> quantities = new ArrayList<Double>();
        List<Double> totals = new ArrayList<Double>();
        for (int i = 0; i < result.lineNames.size(); i++) {
            String key = result.lineNames.get(i) + "\u0000" + result.lineUnits.get(i) + "\u0000"
                    + result.lineBarcodes.get(i) + "\u0000" + result.linePrices.get(i);
            int found = -1;
            for (int j = 0; j < names.size(); j++) {
                String candidate = names.get(j) + "\u0000" + units.get(j) + "\u0000"
                        + barcodes.get(j) + "\u0000" + prices.get(j);
                if (candidate.equals(key)) { found = j; break; }
            }
            if (found < 0) {
                names.add(result.lineNames.get(i));
                units.add(result.lineUnits.get(i));
                barcodes.add(result.lineBarcodes.get(i));
                prices.add(result.linePrices.get(i));
                quantities.add(result.lineQtys.get(i));
                totals.add(result.lineTotals.get(i));
            } else {
                quantities.set(found, Totals.round3(quantities.get(found) + result.lineQtys.get(i)));
                totals.set(found, Totals.round2(totals.get(found) + result.lineTotals.get(i)));
            }
        }
        result.lineNames.clear(); result.lineNames.addAll(names);
        result.lineUnits.clear(); result.lineUnits.addAll(units);
        result.lineBarcodes.clear(); result.lineBarcodes.addAll(barcodes);
        result.linePrices.clear(); result.linePrices.addAll(prices);
        result.lineQtys.clear(); result.lineQtys.addAll(quantities);
        result.lineTotals.clear(); result.lineTotals.addAll(totals);
    }

    List<OrderEvent> getOrderEvents(long shopId, int limit) {
        List<OrderEvent> events = new ArrayList<OrderEvent>();
        Cursor c = db.rawQuery(
                "SELECT oe.*, u.full_name AS cashier_name FROM order_events oe " +
                "LEFT JOIN users u ON u.id = oe.user_id WHERE oe.shop_id = ? " +
                "ORDER BY oe.created_at DESC, oe.id DESC LIMIT ?",
                new String[] { String.valueOf(shopId), String.valueOf(limit) });
        try {
            while (c.moveToNext()) {
                OrderEvent event = new OrderEvent();
                event.id = c.getLong(c.getColumnIndexOrThrow("id"));
                event.cashierName = str(c, "cashier_name");
                event.productName = str(c, "product_name");
                event.qty = num(c, "qty");
                event.action = str(c, "action");
                event.orderStartedAt = str(c, "order_started_at");
                event.createdAt = str(c, "created_at");
                events.add(event);
            }
        } finally {
            c.close();
        }
        return events;
    }

    void logOrderEvent(long shopId, long userId, CartLine line, String action) {
        if (line == null || line.product == null) return;
        String started = line.orderedAt > 0
                ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(line.orderedAt))
                : now();
        ContentValues v = new ContentValues();
        v.put("shop_id", shopId);
        v.put("user_id", userId);
        v.put("product_id", line.product.id);
        v.put("product_name", line.product.description == null ? "" : line.product.description);
        v.put("qty", line.qty);
        v.put("action", action == null ? "" : action);
        v.put("order_started_at", started);
        v.put("created_at", now());
        db.insert("order_events", null, v);
    }

    private void addMovement(long shopId, long productId, long userId, String type, double change, double after,
                             String reference, String note, String createdAt) {
        ContentValues v = new ContentValues();
        v.put("shop_id", shopId);
        v.put("product_id", productId);
        v.put("user_id", userId);
        v.put("type", type);
        v.put("qty_change", change);
        v.put("qty_after", after);
        v.put("reference", reference == null ? "" : reference);
        v.put("note", note == null ? "" : note);
        v.put("created_at", createdAt);
        db.insert("stock_movements", null, v);
    }

    private void saveImage(InputStream input, File target, boolean reencode) throws IOException {
        if (!reencode) {
            OutputStream out = new FileOutputStream(target);
            try {
                copy(input, out);
            } finally {
                try { out.close(); } catch (Exception ignored) { }
            }
            return;
        }
        Bitmap bitmap = BitmapFactory.decodeStream(input);
        if (bitmap == null) throw new IOException("Unsupported image.");
        int max = 1200;
        if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
            float ratio = Math.min((float) max / bitmap.getWidth(), (float) max / bitmap.getHeight());
            int w = Math.max(1, Math.round(bitmap.getWidth() * ratio));
            int h = Math.max(1, Math.round(bitmap.getHeight() * ratio));
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, w, h, true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        OutputStream out = new FileOutputStream(target);
        try {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
        } finally {
            try { out.close(); } catch (Exception ignored) { }
            bitmap.recycle();
        }
    }

    private static void copy(InputStream input, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) > 0) out.write(buffer, 0, read);
    }

    // ---------------------------------------------------------------- seed ---

    private void seedMenu(Shop shop) throws IOException {
        AssetManager assets = context.getAssets();
        ZipInputStream zip = new ZipInputStream(assets.open("seed.zip"));
        String[] colors = { "#FF5A2A", "#B97808", "#2D62B7", "#12856F", "#C73F44", "#7B4FB0", "#9AA0A8" };
        Map<String, Category> categoryMap = new HashMap<String, Category>();
        int colorIndex = 0;
        User admin = getUser(1);
        long userId = admin == null ? 1 : admin.id;
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                if (!name.toLowerCase(Locale.US).endsWith(".jpg")) continue;
                String[] parts = name.split("/");
                String folder = parts.length >= 2 ? parts[0] : "";
                String display = seedName(folder);
                Category category = categoryMap.get(folder);
                if (category == null) {
                    category = ensureCategory(shop.id, display, colors[colorIndex % colors.length]);
                    colorIndex++;
                    categoryMap.put(folder, category);
                }
                String filename = parts[parts.length - 1];
                try {
                    importPhoto(filename, zip, category, true, userId, false);
                } catch (Exception ignored) { }
            }
        } finally {
            try { zip.close(); } catch (Exception ignored) { }
        }
        List<Product> products = getProducts(shop.id);
        for (int i = 0; i < products.size(); i++) {
            Product product = products.get(i);
            if (product.qty <= 0) {
                double stock = 12 + (i * 7) % 28;
                setStock(shop.id, product.id, stock, userId, "Demo starting stock");
            }
        }
    }
    private static String seedName(String folder) {
        if ("1-dish".equals(folder)) return "Dish";
        if ("desserts".equals(folder)) return "Desserts";
        if ("drinks".equals(folder)) return "Drinks";
        if ("noodles".equals(folder)) return "Noodles";
        if ("rice-curry".equals(folder)) return "Rice & Curry";
        if ("specials".equals(folder)) return "Specials";
        if ("uncategorized".equals(folder)) return "Uncategorised";
        String text = folder.replace('-', ' ').replace('_', ' ').trim();
        if (text.length() == 0) return "Items";
        StringBuilder builder = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (word.length() == 0) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return builder.toString();
    }

    // ------------------------------------------------------------- mapping ---

    private Shop mapShop(Cursor c) {
        Shop s = new Shop();
        s.id = c.getLong(c.getColumnIndexOrThrow("id"));
        s.code = str(c, "code");
        s.name = str(c, "name");
        s.address = str(c, "address");
        s.phone = str(c, "phone");
        s.email = str(c, "email");
        s.receiptHeader = str(c, "receipt_header");
        s.receiptFooter = str(c, "receipt_footer");
        s.currencySymbol = str(c, "currency_symbol");
        s.allowNegativeStock = num(c, "allow_negative_stock") != 0;
        s.separateOrder = num(c, "separate_order") != 0;
        s.vatPercent = num(c, "vat_percent");
        s.serviceChargePercent = num(c, "service_charge_percent");
        s.dailyBillQuota = (int) num(c, "daily_bill_quota");
        s.promptPayId = str(c, "promptpay_id");
        s.promptPayName = str(c, "promptpay_name");
        s.imagePath = str(c, "image_path");
        return s;
    }

    private User mapUser(Cursor c) {
        User u = new User();
        u.id = c.getLong(c.getColumnIndexOrThrow("id"));
        u.username = str(c, "username");
        u.fullName = str(c, "full_name");
        u.role = str(c, "role");
        u.priceTier = (int) num(c, "price_tier");
        return u;
    }

    private Product mapProduct(Cursor c) {
        Product p = new Product();
        p.id = c.getLong(c.getColumnIndexOrThrow("id"));
        p.shopId = c.getLong(c.getColumnIndexOrThrow("shop_id"));
        int ci = c.getColumnIndex("category_id");
        p.categoryId = ci < 0 || c.isNull(ci) ? null : c.getLong(ci);
        p.barcode = str(c, "barcode");
        p.description = str(c, "description");
        p.qty = num(c, "qty");
        p.unit = str(c, "unit");
        p.lowStockLevel = num(c, "low_stock_level");
        p.price1 = num(c, "price1");
        p.price2 = num(c, "price2");
        p.price3 = num(c, "price3");
        p.cost = num(c, "cost");
        p.imagePath = str(c, "image_path");
        p.imageFilename = str(c, "image_filename");
        p.categoryName = str(c, "category_name");
        int activeIndex = c.getColumnIndex("active");
        p.active = activeIndex < 0 || c.isNull(activeIndex) || c.getInt(activeIndex) != 0;
        return p;
    }

    private PendingBill mapPending(Cursor c) {
        PendingBill b = new PendingBill();
        b.id = c.getLong(c.getColumnIndexOrThrow("id"));
        b.userId = c.getLong(c.getColumnIndexOrThrow("user_id"));
        b.cashierName = str(c, "cashier_name");
        b.note = str(c, "note");
        b.itemCount = num(c, "item_count");
        b.total = num(c, "total");
        b.priceTier = (int) num(c, "price_tier");
        b.discount = num(c, "discount");
        b.createdAt = str(c, "created_at");
        b.orderStartedAt = str(c, "order_started_at");
        try {
            JSONArray arr = new JSONArray(str(c, "items_json"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                PendingItem item = new PendingItem();
                item.productId = o.optLong("product_id");
                item.qty = o.optDouble("qty", 0);
                item.orderedAt = o.optLong("ordered_at", 0);
                b.items.add(item);
            }
        } catch (Exception ignored) { }
        return b;
    }

    // ------------------------------------------------------------- helpers ---

    private long scalar(String sql) {
        Cursor c = db.rawQuery(sql, null);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } finally {
            c.close();
        }
    }

    static String str(Cursor c, String name) {
        int i = c.getColumnIndex(name);
        if (i < 0 || c.isNull(i)) return "";
        String value = c.getString(i);
        return value == null ? "" : value;
    }

    static double num(Cursor c, String name) {
        int i = c.getColumnIndex(name);
        return i < 0 || c.isNull(i) ? 0 : c.getDouble(i);
    }

    static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }

    static String receiptPrefix(String code) {
        StringBuilder b = new StringBuilder();
        String upper = code == null ? "" : code.toUpperCase(Locale.US);
        for (int i = 0; i < upper.length(); i++) {
            char c = upper.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-') b.append(c);
        }
        String prefix = b.toString();
        while (prefix.startsWith("-")) prefix = prefix.substring(1);
        while (prefix.endsWith("-")) prefix = prefix.substring(0, prefix.length() - 1);
        if (prefix.length() > 24) prefix = prefix.substring(0, 24);
        return prefix.length() == 0 ? "SHOP" : prefix;
    }

    static boolean isEmail(String value) {
        if (value == null || value.length() == 0) return false;
        return value.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    }

    static String hashPassword(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = digest(password, salt, 12000);
        return "pbkdf2$12000$" + Base64.encodeToString(salt, Base64.NO_WRAP) + "$"
                + Base64.encodeToString(hash, Base64.NO_WRAP);
    }

    private static boolean verifyPassword(String password, String stored) {
        try {
            String[] parts = stored.split("\\$");
            if (parts.length != 4) return false;
            int iterations = Integer.parseInt(parts[1]);
            byte[] salt = Base64.decode(parts[2], Base64.NO_WRAP);
            byte[] expected = Base64.decode(parts[3], Base64.NO_WRAP);
            byte[] actual = digest(password, salt, iterations);
            if (actual.length != expected.length) return false;
            int diff = 0;
            for (int i = 0; i < actual.length; i++) diff |= actual[i] ^ expected[i];
            return diff == 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private static byte[] digest(String password, byte[] salt, int iterations) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] data = new byte[salt.length + password.getBytes("UTF-8").length];
            System.arraycopy(salt, 0, data, 0, salt.length);
            System.arraycopy(password.getBytes("UTF-8"), 0, data, salt.length, password.getBytes("UTF-8").length);
            for (int i = 0; i < iterations; i++) {
                md.update(data);
                md.update(salt);
                data = md.digest();
            }
            return data;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static class DBHelper extends SQLiteOpenHelper {
        DBHelper(Context context) { super(context, DB_NAME, null, DB_VERSION); }

        @Override public void onConfigure(SQLiteDatabase db) {
            super.onConfigure(db);
            db.setForeignKeyConstraintsEnabled(true);
        }

        @Override public void onCreate(SQLiteDatabase db) {
            String schema =
                "CREATE TABLE IF NOT EXISTS shops (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT NOT NULL UNIQUE, name TEXT NOT NULL, " +
                "address TEXT NOT NULL DEFAULT '', phone TEXT NOT NULL DEFAULT '', email TEXT NOT NULL DEFAULT '', " +
                "receipt_header TEXT NOT NULL DEFAULT '', receipt_footer TEXT NOT NULL DEFAULT '', " +
                "currency_symbol TEXT NOT NULL DEFAULT '\u0E3F', active INTEGER NOT NULL DEFAULT 1, " +
                "allow_negative_stock INTEGER NOT NULL DEFAULT 0, separate_order INTEGER NOT NULL DEFAULT 0, vat_percent REAL NOT NULL DEFAULT 0, " +
                "service_charge_percent REAL NOT NULL DEFAULT 0, daily_bill_quota INTEGER NOT NULL DEFAULT 1000, " +
                "promptpay_id TEXT NOT NULL DEFAULT '', promptpay_name TEXT NOT NULL DEFAULT '', " +
                "image_path TEXT NOT NULL DEFAULT '', " +
                "created_at TEXT NOT NULL, updated_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS categories (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL REFERENCES shops(id) ON DELETE CASCADE, " +
                "name TEXT NOT NULL, slug TEXT NOT NULL, color TEXT NOT NULL DEFAULT '#FF5A2A', " +
                "sort_order INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL DEFAULT 1, " +
                "created_at TEXT NOT NULL, updated_at TEXT NOT NULL, UNIQUE(shop_id, slug));" +
                "CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL UNIQUE, password_hash TEXT NOT NULL, " +
                "full_name TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'cashier', price_tier INTEGER NOT NULL DEFAULT 1, " +
                "active INTEGER NOT NULL DEFAULT 1, last_login_at TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS products (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL REFERENCES shops(id) ON DELETE CASCADE, " +
                "category_id INTEGER REFERENCES categories(id) ON DELETE SET NULL, barcode TEXT NOT NULL, " +
                "description TEXT NOT NULL, qty REAL NOT NULL DEFAULT 0, unit TEXT NOT NULL DEFAULT '', " +
                "low_stock_level REAL NOT NULL DEFAULT 5, price1 REAL NOT NULL DEFAULT 0, price2 REAL NOT NULL DEFAULT 0, " +
                "price3 REAL NOT NULL DEFAULT 0, cost REAL NOT NULL DEFAULT 0, image_path TEXT NOT NULL DEFAULT '', " +
                "image_filename TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1, " +
                "created_at TEXT NOT NULL, updated_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS sales (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL REFERENCES shops(id), " +
                "user_id INTEGER REFERENCES users(id) ON DELETE SET NULL, receipt_no TEXT NOT NULL UNIQUE, " +
                "price_tier INTEGER NOT NULL DEFAULT 1, subtotal REAL NOT NULL DEFAULT 0, discount REAL NOT NULL DEFAULT 0, " +
                "service_charge REAL NOT NULL DEFAULT 0, vat_amount REAL NOT NULL DEFAULT 0, " +
                "service_charge_percent REAL NOT NULL DEFAULT 0, vat_percent REAL NOT NULL DEFAULT 0, " +
                "total REAL NOT NULL DEFAULT 0, paid REAL NOT NULL DEFAULT 0, change_amount REAL NOT NULL DEFAULT 0, " +
                "payment_method TEXT NOT NULL DEFAULT 'cash', status TEXT NOT NULL DEFAULT 'completed', " +
                "note TEXT NOT NULL DEFAULT '', customer_email TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS sale_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, sale_id INTEGER NOT NULL REFERENCES sales(id) ON DELETE CASCADE, " +
                "product_id INTEGER, barcode TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', " +
                "unit TEXT NOT NULL DEFAULT '', qty REAL NOT NULL DEFAULT 0, unit_price REAL NOT NULL DEFAULT 0, " +
                "line_total REAL NOT NULL DEFAULT 0);" +
                "CREATE TABLE IF NOT EXISTS stock_movements (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL, product_id INTEGER NOT NULL, " +
                "user_id INTEGER, type TEXT NOT NULL, qty_change REAL NOT NULL, qty_after REAL NOT NULL, " +
                "reference TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS sale_counters (shop_id INTEGER NOT NULL, sale_date TEXT NOT NULL, " +
                "last_number INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (shop_id, sale_date));" +
                "CREATE TABLE IF NOT EXISTS pending_bills (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL REFERENCES shops(id) ON DELETE CASCADE, " +
                "user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, order_started_at TEXT NOT NULL, " +
                "price_tier INTEGER NOT NULL DEFAULT 1, discount REAL NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '', " +
                "customer_email TEXT NOT NULL DEFAULT '', item_count REAL NOT NULL DEFAULT 0, total REAL NOT NULL DEFAULT 0, " +
                "items_json TEXT NOT NULL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS app_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);" +
                "CREATE TABLE IF NOT EXISTS order_events (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL, user_id INTEGER, " +
                "product_id INTEGER, product_name TEXT NOT NULL DEFAULT '', qty REAL NOT NULL DEFAULT 0, " +
                "action TEXT NOT NULL, order_started_at TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL);" +
                "CREATE INDEX IF NOT EXISTS idx_products_shop_barcode ON products(shop_id, barcode);" +
                "CREATE INDEX IF NOT EXISTS idx_products_shop_category ON products(shop_id, category_id);" +
                "CREATE INDEX IF NOT EXISTS idx_sales_shop_date ON sales(shop_id, created_at);" +
                "CREATE INDEX IF NOT EXISTS idx_sale_items_sale ON sale_items(sale_id);" +
                "CREATE INDEX IF NOT EXISTS idx_pending_shop ON pending_bills(shop_id, created_at);" +
                "CREATE INDEX IF NOT EXISTS idx_stock_product ON stock_movements(product_id, created_at);" +
                "CREATE INDEX IF NOT EXISTS idx_order_events_shop ON order_events(shop_id, created_at);";
            for (String sql : schema.split(";")) {
                String statement = sql.trim();
                if (statement.length() > 0) db.execSQL(statement);
            }
            db.execSQL("INSERT OR IGNORE INTO app_meta (key, value) VALUES ('schema_version', '1')");
        }

        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE shops ADD COLUMN promptpay_id TEXT NOT NULL DEFAULT ''");
                db.execSQL("ALTER TABLE shops ADD COLUMN promptpay_name TEXT NOT NULL DEFAULT ''");
            }
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE shops ADD COLUMN image_path TEXT NOT NULL DEFAULT ''");
            }
            if (oldVersion < 4) {
                db.execSQL("ALTER TABLE shops ADD COLUMN separate_order INTEGER NOT NULL DEFAULT 0");
            }
            if (oldVersion < 5) {
                db.execSQL("CREATE TABLE IF NOT EXISTS order_events (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, shop_id INTEGER NOT NULL, user_id INTEGER, " +
                        "product_id INTEGER, product_name TEXT NOT NULL DEFAULT '', qty REAL NOT NULL DEFAULT 0, " +
                        "action TEXT NOT NULL, order_started_at TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL)");
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_order_events_shop ON order_events(shop_id, created_at)");
            }
        }
    }
}
