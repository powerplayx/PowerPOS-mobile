package com.powerpos.mobile;

import com.powerpos.mobile.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

public class MobileSelfTest {
    public static void main(String[] args) throws Exception {
        int entries = 0;
        int parsed = 0;
        String first = "";
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream("assets/seed.zip"), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                if (!name.toLowerCase().endsWith(".jpg")) continue;
                entries++;
                String file = name.substring(name.lastIndexOf('/') + 1);
                ParsedImage image = ImageParser.parse(file);
                if (!image.ok) throw new IllegalStateException(file + " -> " + image.error);
                if (entries == 1) first = file;
                parsed++;
            }
        }
        if (entries != 28) throw new IllegalStateException("Expected 28 seed images, got " + entries);
        if (parsed != entries) throw new IllegalStateException("Not all seed filenames parsed");

        ParsedImage sample = ImageParser.parse("885100100009_Thai Iced Tea_42_glass_45.00_50.00_55.00.jpg");
        if (!sample.ok || !sample.description.equals("Thai Iced Tea") || sample.qty != 42
                || !sample.unit.equals("glass") || sample.price1 != 45 || sample.price2 != 50 || sample.price3 != 55) {
            throw new IllegalStateException("6/7-field parser failed");
        }
        ParsedImage six = ImageParser.parse("0029_29 Thai basil_12_139_0_0.jpg");
        if (!six.ok || six.qty != 12 || six.price1 != 139) throw new IllegalStateException("six-field parser failed");

        OrderTotals totals = Totals.compute(417.00, 10.00, 0, 7);
        if (Math.abs(totals.total - 435.49) > 0.01) throw new IllegalStateException("totals failed: " + totals.total);
        System.out.println("MobileSelfTest: 28 seed filenames parsed; parser and totals OK; first=" + first);
    }
}
