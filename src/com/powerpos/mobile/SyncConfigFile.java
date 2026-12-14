package com.powerpos.mobile;

import java.util.Locale;

/**
 * Reads and writes the portable <c>settings.sync</c> file used to hand the
 * online database configuration to a customer without retyping it. The keys
 * and defaults are identical to PowerPOS win.
 */
final class SyncConfigFile {
    static final String DEFAULT_FILE_NAME = "settings.sync";

    private SyncConfigFile() { }

    static String build(SyncSettings settings) {
        if (settings == null) throw new IllegalArgumentException("No settings to save.");
        StringBuilder builder = new StringBuilder();
        builder.append("# PowerPOS mobile - online sync settings\n");
        builder.append("# Load this file in Upgrade > Config > Load settings.\n");
        builder.append("# It contains the database password and photo upload key: share it privately.\n");
        builder.append("version=1\n");
        builder.append("engine=").append(settings.engine == SyncEngine.PostgreSql ? "PostgreSql" : "MariaDb").append('\n');
        builder.append("host=").append(settings.host == null ? "" : settings.host).append('\n');
        builder.append("port=").append(settings.port > 0 ? String.valueOf(settings.port) : "").append('\n');
        builder.append("database=").append(settings.database == null ? "" : settings.database).append('\n');
        builder.append("user=").append(settings.user == null ? "" : settings.user).append('\n');
        builder.append("password=").append(settings.password == null ? "" : settings.password).append('\n');
        builder.append("web_url=").append(settings.webUploadUrl == null ? "" : settings.webUploadUrl).append('\n');
        builder.append("web_key=").append(settings.webUploadKey == null ? "" : settings.webUploadKey).append('\n');
        builder.append("upload_images=").append(settings.uploadImages ? "1" : "0").append('\n');
        return builder.toString();
    }

    static SyncSettings parse(String text) {
        SyncSettings settings = new SyncSettings();
        if (text == null || text.length() == 0) throw new IllegalArgumentException("The settings file is empty.");
        boolean hasEngine = false;
        boolean hasHost = false;
        boolean hasDatabase = false;
        boolean hasUser = false;
        for (String rawLine : text.replace("\r\n", "\n").replace('\r', '\n').split("\n")) {
            String line = rawLine.trim();
            if (line.length() == 0 || line.startsWith("#")) continue;
            int split = line.indexOf('=');
            if (split <= 0) continue;
            String key = line.substring(0, split).trim().toLowerCase(Locale.US);
            String value = line.substring(split + 1).trim();
            if ("engine".equals(key)) {
                hasEngine = true;
                settings.engine = value.equalsIgnoreCase("PostgreSql") || value.equalsIgnoreCase("PostgreSQL")
                        ? SyncEngine.PostgreSql : SyncEngine.MariaDb;
            } else if ("host".equals(key)) {
                settings.host = value;
                hasHost = value.length() > 0;
            } else if ("port".equals(key)) {
                try {
                    int port = Integer.parseInt(value);
                    if (port > 0 && port < 65536) settings.port = port;
                } catch (NumberFormatException ignored) { }
            } else if ("database".equals(key)) {
                settings.database = value;
                hasDatabase = value.length() > 0;
            } else if ("user".equals(key)) {
                settings.user = value;
                hasUser = value.length() > 0;
            } else if ("password".equals(key)) {
                settings.password = value;
            } else if ("web_url".equals(key)) {
                settings.webUploadUrl = value;
            } else if ("web_key".equals(key)) {
                settings.webUploadKey = value;
            } else if ("upload_images".equals(key)) {
                settings.uploadImages = value.equals("1") || value.equalsIgnoreCase("true");
            }
        }
        if (!hasHost) throw new IllegalArgumentException("The settings file has no host.");
        if (!hasDatabase) throw new IllegalArgumentException("The settings file has no database name.");
        if (!hasUser) throw new IllegalArgumentException("The settings file has no database user.");
        if (!hasEngine) settings.engine = SyncEngine.MariaDb;
        if (settings.port <= 0) settings.port = settings.engine == SyncEngine.PostgreSql ? 5432 : 3306;
        if (settings.webUploadUrl == null || settings.webUploadUrl.length() == 0) settings.uploadImages = false;
        return settings;
    }
}
