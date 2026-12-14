package com.powerpos.mobile;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pushes the local catalogue and sales to an online MariaDB or PostgreSQL
 * database. Tables are prefixed <c>pp_</c> and keyed by the shop code so one
 * server can hold several shops — the same tables, columns and upsert rules
 * as PowerPOS win.
 */
final class OnlineSync {
    private OnlineSync() { }

    static String describe(SyncSettings settings) throws Exception {
        SyncConnection connection = open(settings);
        try {
            String version = connection.serverVersion();
            return version == null ? "" : version;
        } finally {
            connection.close();
        }
    }

    static SyncResult run(Repo repo, Shop shop, SyncSettings settings, SyncListener listener) throws Exception {
        if (repo == null) throw new Exception("Local database is not available.");
        if (shop == null) throw new Exception("Shop is not loaded.");
        if (settings == null) throw new Exception("Connection settings are missing.");
        if (settings.host == null || settings.host.length() == 0) throw new Exception("Enter the server host.");
        if (settings.database == null || settings.database.length() == 0) throw new Exception("Enter the database name.");
        if (settings.user == null || settings.user.length() == 0) throw new Exception("Enter the database user.");

        SyncResult result = new SyncResult();
        boolean pg = settings.engine == SyncEngine.PostgreSql;
        report(listener, 2);
        List<Category> categories = repo.getCategories(shop.id);
        List<Product> products = repo.getProducts(shop.id);
        List<SaleExport> sales = repo.getSalesForSync(shop.id);

        log(listener, "Connecting to " + settings.host + ":" + settings.effectivePort() + "…");
        SyncConnection connection = open(settings);
        try {
            String version = connection.serverVersion();
            result.serverVersion = version == null ? "" : version;
            report(listener, 8);
            log(listener, "Connected — " + engineName(settings.engine) + " " + result.serverVersion);

            String schema = buildSchema(pg);
            for (String statement : schema.split(";")) {
                String sql = statement.trim();
                if (sql.length() > 0) connection.execute(sql);
            }
            report(listener, 12);
            log(listener, "Online tables are ready (pp_shops, pp_categories, pp_products, pp_sales, pp_sale_items).");

            connection.begin();
            try {
                upsertShop(connection, shop, pg);
                report(listener, 15);
                result.categories = syncCategories(connection, shop, categories, pg);
                report(listener, 20);
                log(listener, "Categories: " + result.categories);
                result.products = syncProducts(connection, shop, products, pg, listener);
                log(listener, "Products: " + result.products);
                result.sales = syncSales(connection, shop, sales, pg, listener, result);
                log(listener, "Sales: " + result.sales + " with " + result.saleItems + " line(s)");
                connection.commit();
            } catch (Exception ex) {
                try { connection.rollback(); } catch (Exception ignored) { }
                throw ex;
            }
        } finally {
            connection.close();
        }
        report(listener, 75);
        result.ok = true;
        result.message = "Synced " + result.products + " products, " + result.categories + " categories, " +
                result.sales + " sales (" + result.saleItems + " lines).";
        return result;
    }

    private static SyncConnection open(SyncSettings settings) throws Exception {
        if (settings.engine == SyncEngine.PostgreSql) return PostgresWire.connect(settings);
        return MySqlWire.connect(settings);
    }

    private static String engineName(SyncEngine engine) {
        return engine == SyncEngine.PostgreSql ? "PostgreSQL" : "MariaDB";
    }

    // ----------------------------------------------------------- schema ----

    static String buildSchema(boolean pg) {
        String number = pg ? "DOUBLE PRECISION" : "DOUBLE";
        StringBuilder sql = new StringBuilder();
        sql.append("CREATE TABLE IF NOT EXISTS pp_shops (\n");
        sql.append("  code VARCHAR(64) NOT NULL PRIMARY KEY,\n");
        sql.append("  name VARCHAR(190) NOT NULL,\n");
        sql.append("  address VARCHAR(255) NOT NULL DEFAULT '',\n");
        sql.append("  phone VARCHAR(64) NOT NULL DEFAULT '',\n");
        sql.append("  currency VARCHAR(8) NOT NULL DEFAULT '',\n");
        sql.append("  vat ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  service_charge ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  synced_at VARCHAR(26) NOT NULL\n");
        sql.append(");\n");
        sql.append("CREATE TABLE IF NOT EXISTS pp_categories (\n");
        sql.append("  shop_code VARCHAR(64) NOT NULL,\n");
        sql.append("  name VARCHAR(190) NOT NULL,\n");
        sql.append("  color VARCHAR(16) NOT NULL DEFAULT '',\n");
        sql.append("  sort_order INTEGER NOT NULL DEFAULT 0,\n");
        sql.append("  PRIMARY KEY (shop_code, name)\n");
        sql.append(");\n");
        sql.append("CREATE TABLE IF NOT EXISTS pp_products (\n");
        sql.append("  shop_code VARCHAR(64) NOT NULL,\n");
        sql.append("  barcode VARCHAR(64) NOT NULL DEFAULT '',\n");
        sql.append("  description VARCHAR(190) NOT NULL,\n");
        sql.append("  unit VARCHAR(32) NOT NULL DEFAULT '',\n");
        sql.append("  qty ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  low_stock_level ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  price1 ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  price2 ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  price3 ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  cost ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  category_name VARCHAR(190) NOT NULL DEFAULT '',\n");
        sql.append("  image_filename VARCHAR(255) NOT NULL DEFAULT '',\n");
        sql.append("  active INTEGER NOT NULL DEFAULT 1,\n");
        sql.append("  updated_at VARCHAR(26) NOT NULL DEFAULT '',\n");
        sql.append("  PRIMARY KEY (shop_code, barcode, description)\n");
        sql.append(");\n");
        sql.append("CREATE TABLE IF NOT EXISTS pp_sales (\n");
        sql.append("  shop_code VARCHAR(64) NOT NULL,\n");
        sql.append("  receipt_no VARCHAR(64) NOT NULL,\n");
        sql.append("  created_at VARCHAR(26) NOT NULL DEFAULT '',\n");
        sql.append("  price_tier INTEGER NOT NULL DEFAULT 1,\n");
        sql.append("  subtotal ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  discount ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  service_charge ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  vat_amount ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  total ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  paid ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  change_amount ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  payment_method VARCHAR(32) NOT NULL DEFAULT '',\n");
        sql.append("  note VARCHAR(255) NOT NULL DEFAULT '',\n");
        sql.append("  cashier_name VARCHAR(190) NOT NULL DEFAULT '',\n");
        sql.append("  PRIMARY KEY (shop_code, receipt_no)\n");
        sql.append(");\n");
        sql.append("CREATE TABLE IF NOT EXISTS pp_sale_items (\n");
        sql.append("  shop_code VARCHAR(64) NOT NULL,\n");
        sql.append("  receipt_no VARCHAR(64) NOT NULL,\n");
        sql.append("  line_no INTEGER NOT NULL,\n");
        sql.append("  barcode VARCHAR(64) NOT NULL DEFAULT '',\n");
        sql.append("  description VARCHAR(190) NOT NULL DEFAULT '',\n");
        sql.append("  unit VARCHAR(32) NOT NULL DEFAULT '',\n");
        sql.append("  qty ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  unit_price ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  line_total ").append(number).append(" NOT NULL DEFAULT 0,\n");
        sql.append("  PRIMARY KEY (shop_code, receipt_no, line_no)\n");
        sql.append(");\n");
        return sql.toString();
    }

    // ------------------------------------------------------------- data ----

    private static void upsertShop(SyncConnection connection, Shop shop, boolean pg) throws Exception {
        String sql = "INSERT INTO pp_shops (code, name, address, phone, currency, vat, service_charge, synced_at) VALUES (" +
                literal(shop.code, pg) + ", " + literal(shop.name, pg) + ", " + literal(shop.address, pg) + ", " +
                literal(shop.phone, pg) + ", " + literal(shop.currencySymbol, pg) + ", " + number(shop.vatPercent) + ", " +
                number(shop.serviceChargePercent) + ", " + literal(now(), pg) + ")";
        sql += pg
                ? " ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name, address = EXCLUDED.address, phone = EXCLUDED.phone, currency = EXCLUDED.currency, vat = EXCLUDED.vat, service_charge = EXCLUDED.service_charge, synced_at = EXCLUDED.synced_at"
                : " ON DUPLICATE KEY UPDATE name = VALUES(name), address = VALUES(address), phone = VALUES(phone), currency = VALUES(currency), vat = VALUES(vat), service_charge = VALUES(service_charge), synced_at = VALUES(synced_at)";
        connection.execute(sql);
    }

    private static int syncCategories(SyncConnection connection, Shop shop, List<Category> categories, boolean pg) throws Exception {
        int count = 0;
        for (Category category : categories) {
            String sql = "INSERT INTO pp_categories (shop_code, name, color, sort_order) VALUES (" +
                    literal(shop.code, pg) + ", " + literal(category.name, pg) + ", " + literal(category.color, pg) + ", " +
                    category.sortOrder + ")";
            sql += pg
                    ? " ON CONFLICT (shop_code, name) DO UPDATE SET color = EXCLUDED.color, sort_order = EXCLUDED.sort_order"
                    : " ON DUPLICATE KEY UPDATE color = VALUES(color), sort_order = VALUES(sort_order)";
            connection.execute(sql);
            count++;
        }
        return count;
    }

    private static int syncProducts(SyncConnection connection, Shop shop, List<Product> products, boolean pg,
                                    SyncListener listener) throws Exception {
        int count = 0;
        for (Product product : products) {
            String sql = "INSERT INTO pp_products (shop_code, barcode, description, unit, qty, low_stock_level, price1, price2, price3, cost, category_name, image_filename, active, updated_at) VALUES (" +
                    literal(shop.code, pg) + ", " + literal(product.barcode, pg) + ", " + literal(product.description, pg) + ", " +
                    literal(product.unit, pg) + ", " + number(product.qty) + ", " + number(product.lowStockLevel) + ", " +
                    number(product.price1) + ", " + number(product.price2) + ", " + number(product.price3) + ", " +
                    number(product.cost) + ", " + literal(product.categoryName, pg) + ", " + literal(product.imageFilename, pg) + ", " +
                    (product.active ? "1" : "0") + ", " + literal(now(), pg) + ")";
            sql += pg
                    ? " ON CONFLICT (shop_code, barcode, description) DO UPDATE SET unit = EXCLUDED.unit, qty = EXCLUDED.qty, low_stock_level = EXCLUDED.low_stock_level, price1 = EXCLUDED.price1, price2 = EXCLUDED.price2, price3 = EXCLUDED.price3, cost = EXCLUDED.cost, category_name = EXCLUDED.category_name, image_filename = EXCLUDED.image_filename, active = EXCLUDED.active, updated_at = EXCLUDED.updated_at"
                    : " ON DUPLICATE KEY UPDATE unit = VALUES(unit), qty = VALUES(qty), low_stock_level = VALUES(low_stock_level), price1 = VALUES(price1), price2 = VALUES(price2), price3 = VALUES(price3), cost = VALUES(cost), category_name = VALUES(category_name), image_filename = VALUES(image_filename), active = VALUES(active), updated_at = VALUES(updated_at)";
            connection.execute(sql);
            count++;
            if (count % 25 == 0) log(listener, "Products: " + count + " / " + products.size());
            report(listener, 20 + (int) (35d * count / Math.max(1, products.size())));
        }
        return count;
    }

    private static int syncSales(SyncConnection connection, Shop shop, List<SaleExport> sales, boolean pg,
                                 SyncListener listener, SyncResult result) throws Exception {
        int count = 0;
        result.saleItems = 0;
        for (SaleExport sale : sales) {
            String sql = "INSERT INTO pp_sales (shop_code, receipt_no, created_at, price_tier, subtotal, discount, service_charge, vat_amount, total, paid, change_amount, payment_method, note, cashier_name) VALUES (" +
                    literal(shop.code, pg) + ", " + literal(sale.receiptNo, pg) + ", " + literal(sale.createdAt, pg) + ", " +
                    sale.priceTier + ", " + number(sale.subtotal) + ", " + number(sale.discount) + ", " +
                    number(sale.serviceCharge) + ", " + number(sale.vatAmount) + ", " + number(sale.total) + ", " +
                    number(sale.paid) + ", " + number(sale.change) + ", " + literal(sale.paymentMethod, pg) + ", " +
                    literal(sale.note, pg) + ", " + literal(sale.cashierName, pg) + ")";
            sql += pg
                    ? " ON CONFLICT (shop_code, receipt_no) DO UPDATE SET created_at = EXCLUDED.created_at, price_tier = EXCLUDED.price_tier, subtotal = EXCLUDED.subtotal, discount = EXCLUDED.discount, service_charge = EXCLUDED.service_charge, vat_amount = EXCLUDED.vat_amount, total = EXCLUDED.total, paid = EXCLUDED.paid, change_amount = EXCLUDED.change_amount, payment_method = EXCLUDED.payment_method, note = EXCLUDED.note, cashier_name = EXCLUDED.cashier_name"
                    : " ON DUPLICATE KEY UPDATE created_at = VALUES(created_at), price_tier = VALUES(price_tier), subtotal = VALUES(subtotal), discount = VALUES(discount), service_charge = VALUES(service_charge), vat_amount = VALUES(vat_amount), total = VALUES(total), paid = VALUES(paid), change_amount = VALUES(change_amount), payment_method = VALUES(payment_method), note = VALUES(note), cashier_name = VALUES(cashier_name)";
            connection.execute(sql);

            connection.execute("DELETE FROM pp_sale_items WHERE shop_code = " + literal(shop.code, pg) +
                    " AND receipt_no = " + literal(sale.receiptNo, pg));
            int lineNo = 0;
            for (SaleLineExport line : sale.lines) {
                lineNo++;
                connection.execute("INSERT INTO pp_sale_items (shop_code, receipt_no, line_no, barcode, description, unit, qty, unit_price, line_total) VALUES (" +
                        literal(shop.code, pg) + ", " + literal(sale.receiptNo, pg) + ", " + lineNo + ", " +
                        literal(line.barcode, pg) + ", " + literal(line.description, pg) + ", " + literal(line.unit, pg) + ", " +
                        number(line.qty) + ", " + number(line.unitPrice) + ", " + number(line.lineTotal) + ")");
                result.saleItems++;
            }
            count++;
            if (count % 25 == 0) log(listener, "Sales: " + count + " / " + sales.size());
            report(listener, 55 + (int) (20d * count / Math.max(1, sales.size())));
        }
        return count;
    }

    // ---------------------------------------------------------- helpers ----

    private static void report(SyncListener listener, int value) {
        if (listener == null) return;
        int clamped = Math.max(0, Math.min(100, value));
        listener.progress(clamped);
    }

    private static void log(SyncListener listener, String message) {
        if (listener != null) listener.log(message);
    }

    static String number(double value) {
        String text = String.format(Locale.US, "%.4f", value);
        while (text.indexOf('.') >= 0 && text.endsWith("0")) text = text.substring(0, text.length() - 1);
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        if ("-0".equals(text)) text = "0";
        return text;
    }

    /**
     * Quote a text value for the target engine. PostgreSQL runs with
     * standard_conforming_strings on, so backslashes stay literal; MySQL
     * needs them escaped. This matches PowerPOS win's OnlineSync.Lit.
     */
    static String literal(String value, boolean postgres) {
        String text = value == null ? "" : value;
        if (postgres) return "'" + text.replace("'", "''") + "'";
        StringBuilder builder = new StringBuilder("'");
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            switch (character) {
                case '\0': builder.append("\\0"); break;
                case '\n': builder.append("\\n"); break;
                case '\r': builder.append("\\r"); break;
                case '\\': builder.append("\\\\"); break;
                case '\'': builder.append("\\'"); break;
                case '"': builder.append("\\\""); break;
                case '\u001a': builder.append("\\Z"); break;
                default: builder.append(character); break;
            }
        }
        builder.append("'");
        return builder.toString();
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }
}
