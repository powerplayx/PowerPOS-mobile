package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * "Upgrade" screen: copies the local shop database to an online MariaDB or
 * PostgreSQL database. Connection details are remembered on this device.
 * It mirrors PowerPOS win's SyncDialog, including the optional photo upload,
 * Config load/save for settings.sync and Export to ZIP after a sync.
 */
final class SyncDialog {
    private static final String PREFS = "powerpos_sync";

    private interface Work {
        String run() throws Exception;
    }

    private final Activity activity;
    private final Repo repo;
    private final Shop shop;
    private final User user;
    private final Runnable onClosed;
    private final Ui.Sheet sheet;

    private final RadioButton mariaButton;
    private final RadioButton postgresButton;
    private final EditText hostField;
    private final EditText portField;
    private final EditText databaseField;
    private final EditText userField;
    private final EditText passwordField;
    private final CheckBox rememberPassword;
    private final EditText webUrlField;
    private final EditText webKeyField;
    private final CheckBox uploadImages;
    private final TextView logBox;
    private final ScrollView logScroll;
    private final ProgressBar progressView;
    private final TextView testButton;
    private final TextView webTestButton;
    private final TextView syncButton;
    private final TextView configButton;
    private final TextView exportButton;
    private final TextView closeButton;
    private final boolean[] busy = { false };
    private final SyncListener listener;

    static void show(Activity activity, Repo repo, Shop shop, User user, Runnable onClosed) {
        new SyncDialog(activity, repo, shop, user, onClosed).open();
    }

    private SyncDialog(Activity activity, Repo repo, Shop shop, User user, Runnable onClosed) {
        this.activity = activity;
        this.repo = repo;
        this.shop = shop;
        this.user = user;
        this.onClosed = onClosed;
        this.sheet = Ui.sheet(activity, 0.94f);

        Ui.header(activity, sheet.body, "Upgrade - sync to online database",
                "Copy products, categories, sales and sale lines, and optionally upload product photos.");

        LinearLayout form = Theme.column(activity);
        TextView engineLabel = Ui.label(activity, "Engine");
        LinearLayout.LayoutParams engineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        engineLp.topMargin = Theme.dp(activity, 9);
        form.addView(engineLabel, engineLp);
        RadioGroup engineGroup = new RadioGroup(activity);
        engineGroup.setOrientation(RadioGroup.HORIZONTAL);
        mariaButton = new RadioButton(activity);
        mariaButton.setId(View.generateViewId());
        mariaButton.setText("MariaDB");
        mariaButton.setTextSize(10f);
        mariaButton.setTextColor(Theme.INK_SOFT);
        postgresButton = new RadioButton(activity);
        postgresButton.setId(View.generateViewId());
        postgresButton.setText("PostgreSQL");
        postgresButton.setTextSize(10f);
        postgresButton.setTextColor(Theme.INK_SOFT);
        engineGroup.addView(mariaButton);
        engineGroup.addView(postgresButton);
        form.addView(engineGroup, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        hostField = field(activity, form, "Host / IP address", "", false);
        portField = field(activity, form, "Port", "", true);
        databaseField = field(activity, form, "Database name", "", false);
        userField = field(activity, form, "Database user", "", false);
        passwordField = field(activity, form, "Password", "", false);
        passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        rememberPassword = checkBox(activity, "Remember password on this device");
        form.addView(rememberPassword, checkBoxLp(activity, 8));

        TextView hint = Theme.text(activity,
                "MariaDB default port 3306 · PostgreSQL default port 5432. " +
                        "Tables are created as pp_*; photos go to store/<shop>/<category>/.",
                8.2f, Theme.MUTED, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Theme.dp(activity, 10);
        form.addView(hint, hintLp);

        TextView webSection = Theme.text(activity, "Product photos (optional) - upload to the web server",
                9.5f, Theme.MUTED, true);
        LinearLayout.LayoutParams sectionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sectionLp.topMargin = Theme.dp(activity, 14);
        form.addView(webSection, sectionLp);
        webUrlField = field(activity, form, "Photo upload URL (php-server/upload.php)", "", false);
        webKeyField = field(activity, form, "Photo upload key", "", false);
        webKeyField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        uploadImages = checkBox(activity, "Upload product photos when syncing");
        uploadImages.setChecked(true);
        form.addView(uploadImages, checkBoxLp(activity, 8));

        ScrollView formScroll = Ui.scroll(activity, form);
        LinearLayout.LayoutParams formLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        formLp.topMargin = Theme.dp(activity, 6);
        sheet.body.addView(formScroll, formLp);

        logBox = Theme.text(activity, "Fill in the server details, then test the connection.", 8.5f,
                Theme.INK_SOFT, false);
        logBox.setTypeface(Typeface.MONOSPACE);
        logBox.setLineSpacing(Theme.dp(activity, 1), 1f);
        logBox.setPadding(Theme.dp(activity, 8), Theme.dp(activity, 6), Theme.dp(activity, 8), Theme.dp(activity, 6));
        logBox.setBackground(Theme.border(Theme.SURFACE_SOFT, Theme.LINE, 8, activity));
        logBox.setTextIsSelectable(true);
        logScroll = new ScrollView(activity);
        logScroll.addView(logBox, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 92));
        logLp.topMargin = Theme.dp(activity, 6);
        sheet.body.addView(logScroll, logLp);

        progressView = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progressView.setMax(100);
        progressView.setProgress(0);
        progressView.setVisibility(View.GONE);
        progressView.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.BRAND));
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 8));
        progressLp.topMargin = Theme.dp(activity, 5);
        sheet.body.addView(progressView, progressLp);

        testButton = Theme.outlineButton(activity, "Test connection");
        webTestButton = Theme.outlineButton(activity, "Test web");
        syncButton = Theme.primaryButton(activity, "Sync now");
        configButton = Theme.outlineButton(activity, "Config");
        exportButton = Theme.outlineButton(activity, "Export to ZIP");
        closeButton = Theme.outlineButton(activity, "Close");
        addButtonRow(new TextView[] { testButton, webTestButton }, 4);
        addButtonRow(new TextView[] { syncButton, configButton }, 6);
        exportButton.setVisibility(View.GONE);
        addButtonRow(new TextView[] { exportButton, closeButton }, 6);

        testButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { testConnection(); }
        });
        webTestButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { testWebUpload(); }
        });
        syncButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runSync(); }
        });
        configButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showConfigMenu(); }
        });
        exportButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportZip(); }
        });
        closeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });

        engineGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                portField.setText(defaultPortText());
            }
        });

        applySettings(loadSettings());

        listener = new SyncListener() {
            @Override public void log(final String message) {
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        appendLog(message);
                    }
                });
            }
            @Override public void progress(final int percent) {
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        progressView.setProgress(Math.max(0, Math.min(100, percent)));
                    }
                });
            }
        };

        sheet.dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (onClosed != null) onClosed.run();
            }
        });
    }

    private void open() {
        sheet.show();
        closeButton.requestFocus();
    }

    // --------------------------------------------------------------- UI ----

    private void addButtonRow(TextView[] buttons, int topMargin) {
        LinearLayout row = Theme.row(activity);
        for (int i = 0; i < buttons.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f);
            if (i > 0) lp.leftMargin = Theme.dp(activity, 8);
            row.addView(buttons[i], lp);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        rowLp.topMargin = Theme.dp(activity, topMargin);
        sheet.body.addView(row, rowLp);
    }

    private static EditText field(Activity activity, LinearLayout parent, String label, String value, boolean number) {
        TextView title = Ui.label(activity, label);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 9);
        parent.addView(title, labelLp);
        EditText input = Ui.input(activity, label);
        input.setText(value == null ? "" : value);
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        parent.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 42)));
        return input;
    }

    private static CheckBox checkBox(Activity activity, String text) {
        CheckBox box = new CheckBox(activity);
        box.setText(text);
        box.setTextSize(10f);
        box.setTextColor(Theme.INK_SOFT);
        return box;
    }

    private static LinearLayout.LayoutParams checkBoxLp(Activity activity, int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(activity, topMargin);
        return lp;
    }

    private void appendLog(String message) {
        if (message == null || message.length() == 0) return;
        logBox.append("\n" + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + message);
        logScroll.post(new Runnable() {
            @Override public void run() { logScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void showAlert(String title, String message) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    // --------------------------------------------------------- operations ---

    private String defaultPortText() {
        return postgresButton.isChecked() ? "5432" : "3306";
    }

    private void applySettings(SyncSettings settings) {
        if (settings == null) return;
        if (settings.engine == SyncEngine.PostgreSql) postgresButton.setChecked(true);
        else mariaButton.setChecked(true);
        hostField.setText(settings.host == null ? "" : settings.host);
        portField.setText(settings.port > 0 ? String.valueOf(settings.port) : defaultPortText());
        databaseField.setText(settings.database == null ? "" : settings.database);
        userField.setText(settings.user == null ? "" : settings.user);
        passwordField.setText(settings.password == null ? "" : settings.password);
        rememberPassword.setChecked(settings.rememberPassword && settings.password != null && settings.password.length() > 0);
        webUrlField.setText(settings.webUploadUrl == null ? "" : settings.webUploadUrl);
        webKeyField.setText(settings.webUploadKey == null ? "" : settings.webUploadKey);
        uploadImages.setChecked(settings.uploadImages && settings.webUploadUrl != null && settings.webUploadUrl.length() > 0);
    }

    private SyncSettings readSettings() {
        SyncSettings settings = new SyncSettings();
        settings.engine = postgresButton.isChecked() ? SyncEngine.PostgreSql : SyncEngine.MariaDb;
        settings.host = hostField.getText().toString().trim();
        settings.database = databaseField.getText().toString().trim();
        settings.user = userField.getText().toString().trim();
        settings.password = passwordField.getText().toString();
        settings.rememberPassword = rememberPassword.isChecked();
        settings.webUploadUrl = webUrlField.getText().toString().trim();
        settings.webUploadKey = webKeyField.getText().toString();
        settings.uploadImages = uploadImages.isChecked();
        try {
            int port = Integer.parseInt(portField.getText().toString().trim());
            if (port > 0 && port < 65536) settings.port = port;
        } catch (NumberFormatException ignored) { }
        return settings;
    }

    private boolean warn(String message, EditText field) {
        appendLog("Warning: " + message);
        if (field != null) field.requestFocus();
        showAlert("Upgrade", message);
        return false;
    }

    private boolean validateDatabase() {
        if (hostField.getText().toString().trim().length() == 0) {
            return warn("Enter the server host (IP address or name).", hostField);
        }
        String portText = portField.getText().toString().trim();
        if (portText.length() > 0) {
            try {
                int port = Integer.parseInt(portText);
                if (port < 1 || port > 65535) return warn("The port must be a number between 1 and 65535.", portField);
            } catch (NumberFormatException ex) {
                return warn("The port must be a number between 1 and 65535.", portField);
            }
        }
        if (databaseField.getText().toString().trim().length() == 0) {
            return warn("Enter the database name.", databaseField);
        }
        if (userField.getText().toString().trim().length() == 0) {
            return warn("Enter the database user.", userField);
        }
        return true;
    }

    private boolean validateWebUpload() {
        String url = webUrlField.getText().toString().trim();
        if (url.length() == 0) {
            return warn("Enter the photo upload URL (…/php-server/upload.php).", webUrlField);
        }
        if (!url.regionMatches(true, 0, "http", 0, 4)) {
            return warn("The photo upload URL must start with http:// or https://.", webUrlField);
        }
        if (webKeyField.getText().toString().length() == 0) {
            return warn("Enter the photo upload key from php-server/config.php.", webKeyField);
        }
        return true;
    }

    private void testConnection() {
        if (busy[0]) return;
        if (!validateDatabase()) return;
        final SyncSettings settings = readSettings();
        startWork("Testing connection…", new Work() {
            @Override public String run() throws Exception {
                String version = OnlineSync.describe(settings);
                return version == null || version.length() == 0
                        ? "Connection succeeded."
                        : "Connection succeeded — server version " + version + ".";
            }
        }, false);
    }

    private void testWebUpload() {
        if (busy[0]) return;
        if (!validateWebUpload()) return;
        final SyncSettings settings = readSettings();
        startWork("Testing photo upload…", new Work() {
            @Override public String run() throws Exception {
                return WebImageUploader.ping(settings.webUploadUrl, settings.webUploadKey);
            }
        }, false);
    }

    private void runSync() {
        if (busy[0]) return;
        if (!validateDatabase()) return;
        if (uploadImages.isChecked() && !validateWebUpload()) return;
        final SyncSettings settings = readSettings();
        saveSettings(settings);
        startWork("Syncing…", new Work() {
            @Override public String run() throws Exception {
                SyncResult result = OnlineSync.run(repo, shop, settings, listener);
                String message = result.message;
                if (settings.uploadImages && settings.webUploadUrl.length() > 0) {
                    listener.log("Uploading product photos…");
                    WebUploadResult upload = WebImageUploader.upload(settings, shop,
                            repo.getCategories(shop.id), repo.getProducts(shop.id), listener);
                    message = message + " " + upload.message;
                }
                SyncStatus.markSuccess(activity, message);
                listener.progress(100);
                return message;
            }
        }, true);
    }

    private void startWork(final String label, final Work work, final boolean sync) {
        busy[0] = true;
        testButton.setEnabled(false);
        webTestButton.setEnabled(false);
        syncButton.setEnabled(false);
        progressView.setVisibility(View.VISIBLE);
        progressView.setProgress(0);
        appendLog(label);
        Thread worker = new Thread(new Runnable() {
            @Override public void run() {
                String message = null;
                Exception failure = null;
                try {
                    message = work.run();
                } catch (Exception ex) {
                    failure = ex;
                }
                final String finalMessage = message;
                final Exception finalFailure = failure;
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        busy[0] = false;
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        testButton.setEnabled(true);
                        webTestButton.setEnabled(true);
                        syncButton.setEnabled(true);
                        progressView.setVisibility(View.GONE);
                        if (finalFailure != null) {
                            String text = finalFailure.getMessage() == null ? finalFailure.toString() : finalFailure.getMessage();
                            appendLog("Failed: " + text);
                            return;
                        }
                        appendLog(finalMessage == null || finalMessage.length() == 0 ? "Done." : finalMessage);
                        if (sync && finalMessage != null && finalMessage.startsWith("Synced")) {
                            exportButton.setVisibility(View.VISIBLE);
                            appendLog("Upgrade finished. The online database now holds this shop's data.");
                        }
                    }
                });
            }
        }, "PowerPOS-sync");
        worker.start();
    }

    // ----------------------------------------------------------- settings ----

    private SyncSettings loadSettings() {
        SyncSettings settings = new SyncSettings();
        settings.uploadImages = true;
        try {
            SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String engine = prefs.getString("engine", "MariaDb");
            settings.engine = "PostgreSql".equalsIgnoreCase(engine) ? SyncEngine.PostgreSql : SyncEngine.MariaDb;
            settings.host = prefs.getString("host", "");
            settings.port = prefs.getInt("port", 0);
            settings.database = prefs.getString("database", "");
            settings.user = prefs.getString("user", "");
            settings.rememberPassword = prefs.getBoolean("remember", false);
            if (settings.rememberPassword) settings.password = prefs.getString("password", "");
            settings.webUploadUrl = prefs.getString("web_url", "");
            settings.webUploadKey = prefs.getString("web_key", "");
            settings.uploadImages = prefs.getBoolean("upload_images", true);
        } catch (Exception ignored) { }
        return settings;
    }

    private void saveSettings(SyncSettings settings) {
        try {
            SharedPreferences.Editor editor = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            editor.putString("engine", settings.engine == SyncEngine.PostgreSql ? "PostgreSql" : "MariaDb");
            editor.putString("host", settings.host);
            editor.putInt("port", settings.port);
            editor.putString("database", settings.database);
            editor.putString("user", settings.user);
            editor.putBoolean("remember", settings.rememberPassword);
            if (settings.rememberPassword && settings.password != null && settings.password.length() > 0) {
                editor.putString("password", settings.password);
            } else {
                editor.remove("password");
            }
            editor.putString("web_url", settings.webUploadUrl);
            if (settings.webUploadKey != null && settings.webUploadKey.length() > 0) {
                editor.putString("web_key", settings.webUploadKey);
            } else {
                editor.remove("web_key");
            }
            editor.putBoolean("upload_images", settings.uploadImages);
            editor.apply();
        } catch (Exception ignored) { }
    }

    private void showConfigMenu() {
        if (busy[0]) return;
        new AlertDialog.Builder(activity)
                .setTitle("PowerPOS sync settings")
                .setItems(new String[] { "Load settings…", "Save settings…" },
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                if (which == 0) loadConfigFile(); else saveConfigFile();
                            }
                        })
                .show();
    }

    private void loadConfigFile() {
        if (busy[0]) return;
        ((MainActivity) activity).pickSyncSettings(new MainActivity.SyncFileConsumer() {
            @Override public void accept(final Uri uri) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        String text = null;
                        String readError = null;
                        try {
                            text = readText(uri);
                        } catch (Exception ex) {
                            readError = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                        }
                        final String finalText = text;
                        final String finalReadError = readError;
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (finalReadError != null) {
                                    appendLog("Load failed: " + finalReadError);
                                    showAlert("Upgrade", "The settings file could not be read: " + finalReadError);
                                    return;
                                }
                                try {
                                    SyncSettings settings = SyncConfigFile.parse(finalText);
                                    applySettings(settings);
                                    saveSettings(readSettings());
                                    appendLog("Loaded settings from " + displayName(uri) +
                                            " — review the values, then Sync now.");
                                } catch (Exception ex) {
                                    appendLog("Load failed: " + ex.getMessage());
                                    showAlert("Upgrade", "This is not a valid settings.sync file.\n\n" + ex.getMessage());
                                }
                            }
                        });
                    }
                }, "PowerPOS-sync-config").start();
            }
        });
    }

    private void saveConfigFile() {
        if (busy[0]) return;
        final SyncSettings settings = readSettings();
        new AlertDialog.Builder(activity)
                .setTitle("Save settings")
                .setMessage("settings.sync contains the database password and the photo upload key in plain text.\n\n" +
                        "Save it and send it to the customer only over a trusted channel.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        ((MainActivity) activity).createSyncDocument(SyncConfigFile.DEFAULT_FILE_NAME, "text/plain",
                                new MainActivity.SyncFileConsumer() {
                                    @Override public void accept(final Uri uri) { writeSettingsDocument(uri, settings); }
                                });
                    }
                })
                .show();
    }

    private void writeSettingsDocument(final Uri uri, final SyncSettings settings) {
        new Thread(new Runnable() {
            @Override public void run() {
                String error = null;
                try {
                    OutputStream output = activity.getContentResolver().openOutputStream(uri, "w");
                    if (output == null) throw new Exception("The file could not be opened.");
                    try {
                        output.write(SyncConfigFile.build(settings).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    } finally {
                        output.close();
                    }
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                }
                final String finalError = error;
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (finalError != null) {
                            appendLog("Save failed: " + finalError);
                            showAlert("Upgrade", "The settings file could not be saved: " + finalError);
                        } else {
                            appendLog("Settings saved to " + SyncConfigFile.DEFAULT_FILE_NAME);
                        }
                    }
                });
            }
        }, "PowerPOS-sync-config").start();
    }

    private String readText(Uri uri) throws Exception {
        InputStream input = activity.getContentResolver().openInputStream(uri);
        if (input == null) throw new Exception("The selected file could not be opened.");
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            int total = 0;
            while ((read = input.read(chunk)) >= 0) {
                total += read;
                if (total > 1024 * 1024) throw new Exception("The settings file is larger than 1 MB.");
                buffer.write(chunk, 0, read);
            }
            return new String(buffer.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }

    private static String displayName(Uri uri) {
        String last = uri == null ? null : uri.getLastPathSegment();
        if (last == null || last.length() == 0) return "the selected file";
        int slash = last.lastIndexOf('/');
        return slash >= 0 ? last.substring(slash + 1) : last;
    }

    // ------------------------------------------------------------- export ---

    private void exportZip() {
        if (busy[0]) return;
        String slug = ImageParser.slugify(shop == null ? "shop" : shop.code);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        String suggested = "powerpos-store-" + slug + "-" + stamp + ".zip";
        ((MainActivity) activity).createSyncDocument(suggested, "application/zip", new MainActivity.SyncFileConsumer() {
            @Override public void accept(final Uri uri) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        ZipExportResult result = null;
                        Exception failure = null;
                        try {
                            OutputStream output = activity.getContentResolver().openOutputStream(uri, "w");
                            if (output == null) throw new Exception("The file could not be opened.");
                            result = StoreZipExporter.export(shop, repo.getCategories(shop.id),
                                    repo.getProducts(shop.id), output);
                            result.path = displayName(uri);
                        } catch (Exception ex) {
                            failure = ex;
                        }
                        final ZipExportResult finalResult = result;
                        final Exception finalFailure = failure;
                        activity.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (finalFailure != null) {
                                    String text = finalFailure.getMessage() == null
                                            ? finalFailure.toString() : finalFailure.getMessage();
                                    appendLog("Export failed: " + text);
                                    showAlert("Export to ZIP", "The ZIP file could not be created: " + text);
                                    return;
                                }
                                String detail = finalResult.photos + " photo" +
                                        (finalResult.photos == 1 ? "" : "s") +
                                        (finalResult.missing > 0 ? ", " + finalResult.missing + " missing" : "");
                                appendLog("ZIP exported: " + detail + " → " + finalResult.path);
                                showAlert("Export to ZIP", detail + " exported to:\n" + finalResult.path +
                                        "\n\nThe ZIP contains store/<shop>/<category>/" +
                                        "<barcode>_<description>_<qty>_<unit>_<p1>_<p2>_<p3>.jpg");
                            }
                        });
                    }
                }, "PowerPOS-sync-zip").start();
            }
        });
    }
}
