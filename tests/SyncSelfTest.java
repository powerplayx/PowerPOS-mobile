package com.powerpos.mobile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Desktop checks for the portable parts of the online sync feature. */
public class SyncSelfTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        byte[] sample = new byte[] { 0, 1, 2, (byte) 0xFF };
        check("base64 round trip", Arrays.equals(sample, Base64Codec.decode(Base64Codec.encode(sample))));
        check("base64 known value", Base64Codec.encode("hi".getBytes("UTF-8")).equals("aGk="));

        SyncSettings settings = new SyncSettings();
        settings.engine = SyncEngine.PostgreSql;
        settings.host = "192.168.1.104";
        settings.port = 5432;
        settings.database = "local_powerpos_ent";
        settings.user = "deck";
        settings.password = "p@ss=word";
        settings.rememberPassword = true;
        settings.webUploadUrl = "https://server/powerpos/php-server/upload.php";
        settings.webUploadKey = "key";
        settings.uploadImages = true;
        String text = SyncConfigFile.build(settings);
        SyncSettings parsed = SyncConfigFile.parse(text);
        check("settings.sync round trip", parsed.engine == SyncEngine.PostgreSql &&
                "192.168.1.104".equals(parsed.host) && parsed.port == 5432 &&
                "local_powerpos_ent".equals(parsed.database) && "deck".equals(parsed.user) &&
                "p@ss=word".equals(parsed.password) && "key".equals(parsed.webUploadKey) &&
                parsed.uploadImages && settings.rememberPassword);
        check("settings.sync default port",
                SyncConfigFile.parse("engine=MariaDb\nhost=10.0.0.5\ndatabase=shop\nuser=pos\n").port == 3306);
        check("settings.sync rejects missing host", throwsOnParse("engine=MariaDb\ndatabase=shop\nuser=pos\n"));

        check("mysql literal quote", OnlineSync.literal("it's", false).equals("'it\\'s'"));
        check("mysql literal backslash", OnlineSync.literal("a\\b", false).equals("'a\\\\b'"));
        check("postgres literal quote", OnlineSync.literal("it's", true).equals("'it''s'"));
        check("postgres keeps backslash", OnlineSync.literal("a\\b", true).equals("'a\\b'"));
        check("number formatting", OnlineSync.number(12.5000).equals("12.5") && OnlineSync.number(2).equals("2"));
        check("schema has same pp tables", OnlineSync.buildSchema(false).contains("pp_sale_items") &&
                OnlineSync.buildSchema(false).contains("pp_shops") && OnlineSync.buildSchema(true).contains("DOUBLE PRECISION"));

        Product product = new Product();
        product.barcode = "ZIP-1";
        product.description = "Zip Dish";
        product.qty = 2;
        product.price1 = 50;
        check("sync filename", WebImageUploader.buildFilename(product)
                .equals("ZIP-1_Zip Dish_2__50.00_0.00_0.00.jpg"));

        File directory = Files.createTempDirectory("powerpos-sync-test").toFile();
        File photo = new File(directory, "photo.jpg");
        Files.write(photo.toPath(), new byte[] { 1, 2, 3, 4 });
        product.categoryId = 7L;
        product.imagePath = photo.getAbsolutePath();
        Category category = new Category();
        category.id = 7;
        category.slug = "Zip Test";
        Shop shop = new Shop();
        shop.code = "POWERPOS";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ZipExportResult result = StoreZipExporter.export(shop, Collections.singletonList(category),
                Collections.singletonList(product), output);
        check("zip export count", result.photos == 1 && result.missing == 0);
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(output.toByteArray()));
        ZipEntry entry = zip.getNextEntry();
        check("zip keeps store layout", entry != null &&
                entry.getName().equals("store/powerpos/zip-test/ZIP-1_Zip Dish_2__50.00_0.00_0.00.jpg"));
        zip.close();

        System.out.println("SyncSelfTest: " + checks + " checks OK");
    }

    private static void check(String name, boolean value) {
        checks++;
        if (!value) throw new IllegalStateException("FAILED: " + name);
        System.out.println("ok " + name);
    }

    private static boolean throwsOnParse(String text) {
        try {
            SyncConfigFile.parse(text);
            return false;
        } catch (IllegalArgumentException ex) {
            return true;
        }
    }
}
