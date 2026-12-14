package com.powerpos.mobile;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ZipExportResult {
    int photos;
    int missing;
    String path = "";
    long sizeBytes;
}

/**
 * Packs every stored product photo into a ZIP using the same folder and file
 * naming convention as the web store:
 * store/&lt;shop&gt;/&lt;category&gt;/&lt;barcode&gt;_&lt;description&gt;_&lt;qty&gt;_&lt;unit&gt;_&lt;p1&gt;_&lt;p2&gt;_&lt;p3&gt;.jpg
 */
final class StoreZipExporter {
    private StoreZipExporter() { }

    static ZipExportResult export(Shop shop, List<Category> categories, List<Product> products,
                                  OutputStream output) throws Exception {
        if (products == null) throw new Exception("No products to export.");
        if (output == null) throw new Exception("Choose where to save the ZIP file.");

        Map<Long, String> slugs = new HashMap<Long, String>();
        if (categories != null) {
            for (Category category : categories) slugs.put(category.id, ImageParser.slugify(category.slug));
        }
        String shopSlug = ImageParser.slugify(shop == null ? "shop" : shop.code);

        ZipExportResult result = new ZipExportResult();
        ZipOutputStream archive = new ZipOutputStream(output);
        try {
            for (Product product : products) {
                if (product == null || product.imagePath == null || product.imagePath.length() == 0) continue;
                File file = new File(product.imagePath);
                if (!file.isFile()) {
                    result.missing++;
                    continue;
                }
                String categorySlug = null;
                if (product.categoryId != null) categorySlug = slugs.get(product.categoryId);
                if (categorySlug == null || categorySlug.length() == 0) categorySlug = "uncategorized";
                String entryName = "store/" + shopSlug + "/" + categorySlug + "/" + WebImageUploader.buildFilename(product);
                archive.putNextEntry(new ZipEntry(entryName));
                InputStream input = new FileInputStream(file);
                try {
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = input.read(chunk)) >= 0) archive.write(chunk, 0, read);
                } finally {
                    input.close();
                }
                archive.closeEntry();
                result.photos++;
            }
        } finally {
            archive.close();
        }
        return result;
    }
}
