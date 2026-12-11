package com.powerpos.mobile;

import android.app.Activity;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

class ImportDialog {
    private final Activity activity;
    private final Repo repo;
    private final Shop shop;
    private final User user;
    private final Runnable onImported;
    private final Ui.Sheet sheet;
    private final Spinner categorySpinner;
    private final CheckBox updateStock;
    private final LinearLayout list;
    private final TextView status;
    private final List<Entry> entries = new ArrayList<Entry>();
    private final List<Category> categories;

    private static class Entry {
        Uri uri;
        String name;
        String folder;
        ParsedImage parsed;
    }

    ImportDialog(Activity activity, Repo repo, Shop shop, User user, Runnable onImported) {
        this.activity = activity;
        this.repo = repo;
        this.shop = shop;
        this.user = user;
        this.onImported = onImported;
        this.categories = repo.getCategories(shop.id);
        this.sheet = Ui.sheet(activity, 0.92f);
        Ui.header(activity, sheet.body, "Import product photos",
                "barcode_description_qty_[unit_]price1_price2_price3.jpg   |   folders become categories");

        TextView categoryLabel = Ui.label(activity, "Category for selected files");
        LinearLayout.LayoutParams catLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        catLabelLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(categoryLabel, catLabelLp);

        categorySpinner = new Spinner(activity);
        List<String> names = new ArrayList<String>();
        for (Category category : categories) names.add(category.name);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(activity, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(adapter);
        categorySpinner.setBackground(Theme.border(Theme.SURFACE, Theme.LINE, 10, activity));
        LinearLayout.LayoutParams spinnerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        spinnerLp.topMargin = Theme.dp(activity, 4);
        sheet.body.addView(categorySpinner, spinnerLp);

        updateStock = new CheckBox(activity);
        updateStock.setText("Set stock qty from the filename");
        updateStock.setChecked(true);
        updateStock.setTextSize(10f);
        updateStock.setTextColor(Theme.INK_SOFT);
        LinearLayout.LayoutParams stockLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stockLp.topMargin = Theme.dp(activity, 2);
        sheet.body.addView(updateStock, stockLp);

        LinearLayout pickers = Theme.row(activity);
        TextView files = Theme.outlineButton(activity, "Add JPG files");
        files.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ((MainActivity) activity).pickImages(ImportDialog.this);
            }
        });
        TextView folder = Theme.outlineButton(activity, "Import a folder");
        folder.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ((MainActivity) activity).pickFolder(ImportDialog.this);
            }
        });
        pickers.addView(files, new LinearLayout.LayoutParams(0, Theme.dp(activity, 40), 1f));
        LinearLayout.LayoutParams folderLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 40), 1f);
        folderLp.leftMargin = Theme.dp(activity, 8);
        pickers.addView(folder, folderLp);
        LinearLayout.LayoutParams pickersLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pickersLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(pickers, pickersLp);

        status = Theme.text(activity, "Choose JPG files or a folder. Filenames drive barcode, stock and prices.",
                9f, Theme.MUTED, false);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(status, statusLp);

        list = Theme.column(activity);
        ScrollView scroll = Ui.scroll(activity, list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 6);
        sheet.body.addView(scroll, scrollLp);

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        TextView close = Theme.outlineButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        TextView importButton = Theme.primaryButton(activity, "Import");
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runImport(); }
        });
        buttons.addView(close, new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f));
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1.4f);
        importLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(importButton, importLp);
        sheet.body.addView(buttons, buttonsLp);
        refreshList();
    }

    void show() { sheet.show(); }

    void addImages(List<Uri> uris) {
        if (uris == null) return;
        for (Uri uri : uris) {
            if (uri == null) continue;
            String name = TreeUtil.nameOf(activity, uri);
            Entry entry = new Entry();
            entry.uri = uri;
            entry.name = name;
            entry.folder = "";
            entry.parsed = ImageParser.parse(name);
            entries.add(entry);
        }
        refreshList();
    }

    void addFolder(Uri treeUri) {
        List<TreeUtil.Doc> docs = TreeUtil.listTree(activity, treeUri);
        if (docs.isEmpty()) {
            Ui.toast(activity, "No .jpg images found in that folder.");
            return;
        }
        for (TreeUtil.Doc doc : docs) {
            Entry entry = new Entry();
            entry.uri = doc.uri;
            entry.name = doc.name;
            entry.folder = doc.folder;
            entry.parsed = ImageParser.parse(doc.name);
            entries.add(entry);
        }
        refreshList();
        Ui.toast(activity, docs.size() + " image" + (docs.size() == 1 ? "" : "s") + " added.");
    }

    private void refreshList() {
        list.removeAllViews();
        int valid = 0;
        for (Entry entry : entries) {
            if (entry.parsed != null && entry.parsed.ok) valid++;
            LinearLayout row = Theme.column(activity);
            row.setPadding(0, Theme.dp(activity, 6), 0, Theme.dp(activity, 6));
            TextView name = Theme.text(activity, entry.name, 9.5f, Theme.INK, true);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            row.addView(name);
            String detail;
            if (entry.parsed == null || !entry.parsed.ok) {
                detail = entry.parsed == null ? "Invalid filename" : entry.parsed.error;
            } else {
                detail = entry.parsed.description + "   |   " + Totals.quantityWithUnit(entry.parsed.qty, entry.parsed.unit)
                        + "   |   \u0E3F" + Totals.plainMoney(entry.parsed.price1)
                        + (entry.folder.length() == 0 ? "" : "   |   " + prettify(entry.folder));
            }
            TextView sub = Theme.text(activity, detail, 8.5f,
                    entry.parsed != null && entry.parsed.ok ? Theme.MUTED : Theme.BRAND, false);
            sub.setMaxLines(2);
            row.addView(sub);
            list.addView(row);
            list.addView(Theme.divider(activity, Theme.LINE));
        }
        if (entries.isEmpty()) {
            TextView empty = Theme.text(activity, "No files selected yet.", 10f, Theme.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Theme.dp(activity, 20), 0, 0);
            list.addView(empty);
        }
        status.setText(entries.size() + " file" + (entries.size() == 1 ? "" : "s") + " selected   |   " + valid + " valid");
    }

    private void runImport() {
        if (entries.isEmpty()) {
            Ui.toast(activity, "Choose at least one image first.");
            return;
        }
        Category selected = null;
        int position = categorySpinner.getSelectedItemPosition();
        if (position >= 0 && position < categories.size()) selected = categories.get(position);
        boolean setStock = updateStock.isChecked();
        int added = 0;
        int updated = 0;
        int failed = 0;
        String lastError = "";
        for (Entry entry : entries) {
            if (entry.parsed == null || !entry.parsed.ok) {
                failed++;
                if (lastError.length() == 0) lastError = entry.parsed == null ? "Invalid filename." : entry.parsed.error;
                continue;
            }
            Category category = selected;
            if (entry.folder != null && entry.folder.length() > 0) {
                category = repo.ensureCategory(shop.id, prettify(entry.folder), "#FF5A2A");
            }
            if (category == null) {
                failed++;
                lastError = "Choose a category for files that are not inside a folder.";
                continue;
            }
            InputStream in = null;
            try {
                in = activity.getContentResolver().openInputStream(entry.uri);
                if (in == null) throw new Exception("The image could not be opened.");
                ImportOutcome outcome = repo.importPhoto(entry.name, in, category, setStock, user.id, true);
                if (outcome.ok) {
                    if (outcome.updated) updated++;
                    else added++;
                } else {
                    failed++;
                    lastError = outcome.message;
                }
            } catch (Exception ex) {
                failed++;
                lastError = ex.getMessage();
            } finally {
                if (in != null) try { in.close(); } catch (Exception ignored) { }
            }
        }
        String message = added + " added";
        if (updated > 0) message += ", " + updated + " updated";
        if (failed > 0) message += ", " + failed + " failed";
        if (lastError.length() > 0 && failed > 0) message += " - " + lastError;
        Ui.toast(activity, message);
        if (onImported != null && (added + updated) > 0) onImported.run();
        entries.clear();
        refreshList();
    }

    private static String prettify(String value) {
        String text = value == null ? "" : value.replace('-', ' ').replace('_', ' ').trim();
        if (text.length() == 0) return "Imported";
        StringBuilder builder = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (word.length() == 0) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return builder.toString();
    }
}
