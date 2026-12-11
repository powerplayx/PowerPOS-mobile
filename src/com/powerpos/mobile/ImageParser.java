package com.powerpos.mobile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class ParsedImage {
    boolean ok;
    String error = "";
    String filename = "";
    String barcode = "";
    String description = "";
    double qty;
    String unit = "";
    double price1;
    double price2;
    double price3;
    String base = "";
}

final class ImageParser {
    private static final Pattern EXTENSION = Pattern.compile("^(.+)\\.(jpe?g)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARCODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9.\\-]{0,63}$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private ImageParser() { }

    static ParsedImage parse(String filename) {
        ParsedImage result = new ParsedImage();
        result.filename = filename == null ? "" : filename;
        if (filename == null || filename.length() == 0) {
            result.error = "The filename is empty.";
            return result;
        }
        String cleaned = filename.trim().replace('\\', '/');
        int slash = cleaned.lastIndexOf('/');
        if (slash >= 0) cleaned = cleaned.substring(slash + 1);
        if (cleaned.length() == 0 || cleaned.charAt(0) == '.') {
            result.error = "The filename is empty or starts with a dot.";
            return result;
        }
        Matcher extension = EXTENSION.matcher(cleaned);
        if (!extension.matches()) {
            result.error = "Only .jpg or .jpeg files are accepted.";
            return result;
        }
        String baseName = extension.group(1).trim();
        String[] parts = baseName.split("_", -1);
        if (parts.length != 6 && parts.length != 7) {
            result.error = "Use barcode_description_qty_[unit_]price1_price2_price3.jpg (6 or 7 fields).";
            return result;
        }
        String barcode = parts[0].trim();
        String description = WHITESPACE.matcher(parts[1]).replaceAll(" ").trim();
        String unit = "";
        String p1;
        String p2;
        String p3;
        if (parts.length == 6) {
            p1 = parts[3];
            p2 = parts[4];
            p3 = parts[5];
        } else {
            unit = parts[3].trim();
            p1 = parts[4];
            p2 = parts[5];
            p3 = parts[6];
        }
        if (!BARCODE.matcher(barcode).matches()) {
            result.error = "The barcode must be 1-64 letters, numbers, dots or dashes.";
            return result;
        }
        if (description.length() == 0) {
            result.error = "The description part of the filename is empty.";
            return result;
        }
        if (description.length() > 190) {
            result.error = "The description is longer than 190 characters.";
            return result;
        }
        if (unit.length() > 32) {
            result.error = "The unit part must be 32 characters or fewer.";
            return result;
        }
        double qty;
        try {
            qty = parseNumber(parts[2]);
        } catch (NumberFormatException ex) {
            result.error = "Quantity must be a number.";
            return result;
        }
        if (qty < -99999999d || qty > 99999999d) {
            result.error = "Quantity is out of range.";
            return result;
        }
        double price1 = parsePrice(p1);
        double price2 = parsePrice(p2);
        double price3 = parsePrice(p3);
        if (price1 < 0 || price2 < 0 || price3 < 0) {
            result.error = "Prices must be non-negative numbers.";
            return result;
        }
        result.ok = true;
        result.barcode = barcode;
        result.description = description;
        result.qty = Totals.round3(qty);
        result.unit = unit;
        result.price1 = Totals.round2(price1);
        result.price2 = Totals.round2(price2);
        result.price3 = Totals.round2(price3);
        result.base = baseName;
        return result;
    }

    private static double parsePrice(String raw) {
        try {
            double price = parseNumber(raw);
            if (price < 0 || price > 99999999.99d) return -1;
            return Totals.round2(price);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static double parseNumber(String raw) {
        String clean = raw == null ? "" : raw.trim().replace(",", "").replace(" ", "");
        if (clean.length() == 0) throw new NumberFormatException("empty");
        return Double.parseDouble(clean);
    }

    static String canonicalFilename(String description) {
        String safe = description == null ? "" : description.trim();
        for (char c : new char[] { '\\', '/', ':', '*', '?', '"', '<', '>', '|' }) safe = safe.replace(c, ' ');
        safe = WHITESPACE.matcher(safe).replaceAll(" ").trim();
        while (safe.endsWith(".")) safe = safe.substring(0, safe.length() - 1);
        if (safe.length() == 0) safe = "product";
        if (safe.length() > 120) safe = safe.substring(0, 120).trim();
        return safe + ".jpg";
    }

    static String slugify(String value) {
        String input = value == null ? "" : value.trim().toLowerCase(Locale.US);
        if (input.length() == 0) return "item";
        StringBuilder builder = new StringBuilder();
        boolean dash = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                builder.append(c);
                dash = false;
            } else if (!dash && builder.length() > 0) {
                builder.append('-');
                dash = true;
            }
        }
        String slug = builder.toString();
        while (slug.startsWith("-")) slug = slug.substring(1);
        while (slug.endsWith("-")) slug = slug.substring(0, slug.length() - 1);
        if (slug.length() == 0) slug = "item";
        if (slug.length() > 60) slug = slug.substring(0, 60);
        return slug;
    }
}
