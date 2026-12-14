package com.powerpos.mobile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.json.JSONObject;

class WebUploadResult {
    boolean ok;
    int uploaded;
    int skipped;
    int failed;
    String message = "";
}

/**
 * Uploads product photos to the PHP endpoint in <c>php-server/upload.php</c>.
 * Files keep the PHP app's folder convention:
 * <c>store/&lt;shop&gt;/&lt;category&gt;/&lt;barcode&gt;_&lt;description&gt;_&lt;qty&gt;_&lt;unit&gt;_&lt;p1&gt;_&lt;p2&gt;_&lt;p3&gt;.jpg</c>.
 */
final class WebImageUploader {
    private WebImageUploader() { }

    /** Build the upload filename for a product (underscore separator, spaces inside the description). */
    static String buildFilename(Product product) {
        if (product == null) return "";
        String barcode = cleanField(product.barcode, "0000", false);
        String description = cleanField(product.description, "product", true);
        String qty = Totals.quantity(product.qty);
        String unit = cleanField(product.unit, "", true);
        String price1 = String.format(Locale.US, "%.2f", product.price1);
        String price2 = String.format(Locale.US, "%.2f", product.price2);
        String price3 = String.format(Locale.US, "%.2f", product.price3);
        return barcode + "_" + description + "_" + qty + "_" + unit + "_" + price1 + "_" + price2 + "_" + price3 + ".jpg";
    }

    /** Check the endpoint and token. Throws with a readable message on failure. */
    static String ping(String url, String token) throws Exception {
        String address = appendQuery(url, "ping=1");
        String json = request(address, token, null, null);
        JSONObject map = parseObject(json);
        if (map == null) throw new Exception("The photo upload endpoint did not return JSON. Check the URL.");
        if (!map.optBoolean("ok", false)) {
            String error = map.optString("error", "");
            throw new Exception(error.length() > 0 ? error : "The photo upload endpoint reported that it is not ready.");
        }
        if (!map.optBoolean("writable", false)) {
            throw new Exception("The endpoint answered, but its store folder is not writable. Check config.php and folder permissions.");
        }
        return "Photo upload ready — store: " + map.optString("store_dir", "?");
    }

    static WebUploadResult upload(SyncSettings settings, Shop shop, List<Category> categories,
                                  List<Product> products, SyncListener listener) throws Exception {
        WebUploadResult result = new WebUploadResult();
        if (settings == null) throw new Exception("Connection settings are missing.");
        if (settings.webUploadUrl == null || settings.webUploadUrl.length() == 0) {
            throw new Exception("Enter the photo upload URL (upload.php) first.");
        }
        if (settings.webUploadKey == null || settings.webUploadKey.length() == 0) {
            throw new Exception("Enter the photo upload key from php-server/config.php.");
        }

        Map<Long, String> slugs = new HashMap<Long, String>();
        if (categories != null) {
            for (Category category : categories) slugs.put(category.id, ImageParser.slugify(category.slug));
        }
        String shopSlug = ImageParser.slugify(shop == null ? "shop" : shop.code);

        List<Product> withPhoto = new ArrayList<Product>();
        if (products != null) {
            for (Product product : products) {
                if (product != null && product.imagePath != null && product.imagePath.length() > 0) withPhoto.add(product);
            }
        }
        log(listener, "Photos: " + withPhoto.size() + " product photo(s) to upload");
        if (listener != null) listener.progress(76);

        int done = 0;
        for (Product product : withPhoto) {
            done++;
            File file = new File(product.imagePath);
            if (!file.isFile()) {
                result.failed++;
                log(listener, "Photo missing for \"" + product.description + "\" — skipped");
                continue;
            }
            String categorySlug = null;
            if (product.categoryId != null) categorySlug = slugs.get(product.categoryId);
            if (categorySlug == null || categorySlug.length() == 0) categorySlug = "uncategorized";
            String filename = buildFilename(product);
            String address = settings.webUploadUrl;
            address = appendQuery(address, "shop=" + encode(shopSlug));
            address = appendQuery(address, "category=" + encode(categorySlug));
            address = appendQuery(address, "filename=" + encode(filename));
            try {
                byte[] bytes = readFile(file);
                String json = request(address, settings.webUploadKey, bytes, "image/jpeg");
                JSONObject map = parseObject(json);
                boolean skipped = map != null && map.optBoolean("skipped", false);
                if (skipped) result.skipped++; else result.uploaded++;
                if (listener != null) listener.progress(76 + (int) (23d * done / Math.max(1, withPhoto.size())));
                if (done % 10 == 0 || done == withPhoto.size()) {
                    log(listener, "Photos: " + done + " / " + withPhoto.size() + " (" + result.uploaded +
                            " uploaded, " + result.skipped + " unchanged)");
                }
            } catch (Exception exception) {
                result.failed++;
                log(listener, "Photo failed for \"" + product.description + "\": " + exception.getMessage());
            }
        }

        result.ok = result.failed == 0;
        result.message = "Photos: " + result.uploaded + " uploaded, " + result.skipped + " unchanged" +
                (result.failed > 0 ? ", " + result.failed + " failed" : "") + ".";
        return result;
    }

    // ---------------------------------------------------------- helpers ----

    private static JSONObject parseObject(String json) {
        try { return new JSONObject(json); } catch (Exception ex) { return null; }
    }

    private static void log(SyncListener listener, String message) {
        if (listener != null) listener.log(message);
    }

    private static String appendQuery(String url, String pair) throws Exception {
        String text = (url == null ? "" : url).trim();
        if (text.length() == 0) throw new Exception("Enter the photo upload URL (upload.php) first.");
        return text + (text.indexOf('?') >= 0 ? "&" : "?") + pair;
    }

    private static String encode(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8").replace("+", "%20");
    }

    private static String request(String address, String token, byte[] body, String contentType) throws Exception {
        HttpURLConnection connection = null;
        int code;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod(body == null ? "GET" : "POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(body == null ? 15000 : 60000);
            connection.setUseCaches(false);
            connection.setRequestProperty("X-PowerPOS-Key", token == null ? "" : token);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", contentType == null ? "application/octet-stream" : contentType);
                connection.setFixedLengthStreamingMode(body.length);
                OutputStream output = connection.getOutputStream();
                try { output.write(body); } finally { output.close(); }
            }
            code = connection.getResponseCode();
        } catch (Exception exception) {
            if (connection != null) connection.disconnect();
            String message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            throw new Exception("Web upload failed: " + message);
        }
        try {
            InputStream input = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = "";
            if (input != null) {
                try {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[4096];
                    int read;
                    while ((read = input.read(chunk)) >= 0) buffer.write(chunk, 0, read);
                    text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                } finally {
                    input.close();
                }
            }
            if (code >= 400) {
                String message = "HTTP " + code;
                JSONObject map = parseObject(text);
                if (map != null) {
                    String error = map.optString("error", "");
                    if (error.length() > 0) message = error;
                }
                throw new Exception("Web upload failed: " + message);
            }
            return text;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static byte[] readFile(File file) throws Exception {
        FileInputStream input = new FileInputStream(file);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = input.read(chunk)) >= 0) buffer.write(chunk, 0, read);
            return buffer.toByteArray();
        } finally {
            input.close();
        }
    }

    /** Sanitise one filename field: no path characters, no underscores in the description. */
    private static String cleanField(String value, String fallback, boolean keepSpaces) {
        String text = (value == null ? "" : value).trim();
        if (keepSpaces) text = text.replace('_', ' ');
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (Character.isISOControl(character) || "/\\:*?\"<>|".indexOf(character) >= 0) builder.append(' ');
            else builder.append(character);
        }
        text = builder.toString();
        if (keepSpaces) {
            text = text.replaceAll("\\s+", " ");
            text = text.trim();
        }
        text = trimChars(text, " .");
        if (text.length() > 120) text = text.substring(0, 120).trim();
        return text.length() == 0 ? fallback : text;
    }

    private static String trimChars(String value, String chars) {
        int start = 0;
        int end = value.length();
        while (start < end && chars.indexOf(value.charAt(start)) >= 0) start++;
        while (end > start && chars.indexOf(value.charAt(end - 1)) >= 0) end--;
        return value.substring(start, end);
    }
}
