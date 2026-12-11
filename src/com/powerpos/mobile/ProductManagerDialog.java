package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class ProductManagerDialog {
    private ProductManagerDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user, final Runnable onChanged) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Products", "Add, search, edit or remove products.");
        final EditText search = Ui.input(activity, "Search by description or barcode...");
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        searchLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(search, searchLp);

        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout list = Theme.column(activity);
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final List<CheckBox> checks = new ArrayList<CheckBox>();
        final List<Product> visibleProducts = new ArrayList<Product>();
        Runnable refresh = new Runnable() {
            @Override public void run() {
                checks.clear();
                visibleProducts.clear();
                list.removeAllViews();
                String query = search.getText().toString().trim().toLowerCase(java.util.Locale.US);
                for (Product product : repo.getProducts(shop.id)) {
                    String hay = product.description.toLowerCase(java.util.Locale.US) + " " + product.barcode.toLowerCase(java.util.Locale.US);
                    if (query.length() > 0 && !hay.contains(query)) continue;
                    visibleProducts.add(product);
                    checks.add(row(activity, repo, shop, user, product, list, sheet, onChanged));
                }
                if (visibleProducts.isEmpty()) {
                    TextView empty = Theme.text(activity, "No products match this search.", 10f, Theme.MUTED, false);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, Theme.dp(activity, 24), 0, Theme.dp(activity, 24));
                    list.addView(empty);
                }
            }
        };
        TextView close = Theme.outlineButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        TextView add = Theme.primaryButton(activity, "Add product");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ProductEditDialog.show(activity, repo, shop, user, null, new Runnable() {
                    @Override public void run() {
                        if (onChanged != null) onChanged.run();
                        refreshList(search);
                    }
                });
            }
        });
        TextView delete = Theme.softButton(activity, "Delete selected");
        delete.setTextColor(Theme.BRAND);
        delete.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<Long> ids = new ArrayList<Long>();
                for (int i = 0; i < checks.size(); i++) {
                    if (checks.get(i).isChecked()) ids.add(Long.valueOf(visibleProducts.get(i).id));
                }
                if (ids.isEmpty()) {
                    Ui.toast(activity, "Check at least one product first.");
                    return;
                }
                final List<Long> selected = ids;
                new AlertDialog.Builder(activity)
                        .setTitle("Delete selected products")
                        .setMessage("Delete " + ids.size() + " selected product(s)?\n\nThey disappear from the register. Sales history is kept and stored photos are deleted to save space.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                try {
                                    ProductDeleteResult result = repo.deleteProducts(shop.id, selected);
                                    if (onChanged != null) onChanged.run();
                                    Ui.toast(activity, result.productsDeleted + " product(s) deleted, " +
                                            result.imagesDeleted + " photo(s) removed.");
                                    refreshList(search);
                                } catch (Exception ex) {
                                    Ui.toast(activity, ex.getMessage() == null ? "Could not delete products." : ex.getMessage());
                                }
                            }
                        }).show();
            }
        });
        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        buttons.addView(close, new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 0.8f));
        LinearLayout.LayoutParams deleteLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1.1f);
        deleteLp.leftMargin = Theme.dp(activity, 6);
        buttons.addView(delete, deleteLp);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f);
        addLp.leftMargin = Theme.dp(activity, 6);
        buttons.addView(add, addLp);
        sheet.body.addView(buttons, buttonsLp);

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) { refresh.run(); }
        });
        refresh.run();
        sheet.show();
    }

    private static void refreshList(EditText search) {
        String text = search.getText().toString();
        search.setText(text + " ");
        search.setText(text);
    }

    private static CheckBox row(final Activity activity, final Repo repo, final Shop shop, final User user,
                                final Product product, final LinearLayout list, final Ui.Sheet sheet, final Runnable onChanged) {
        LinearLayout row = Theme.row(activity);
        row.setPadding(Theme.dp(activity, 6), Theme.dp(activity, 8), Theme.dp(activity, 6), Theme.dp(activity, 8));
        row.setBackground(Theme.border(Theme.SURFACE, Theme.LINE, 10, activity));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Theme.dp(activity, 6);
        list.addView(row, rowLp);

        final CheckBox check = new CheckBox(activity);
        row.addView(check, new LinearLayout.LayoutParams(Theme.dp(activity, 38), Theme.dp(activity, 44)));

        LinearLayout info = Theme.column(activity);
        TextView name = Theme.text(activity, product.description, 10.5f, Theme.INK, true);
        TextView meta = Theme.text(activity, product.barcode + "  ·  " + Totals.money(product.price1, shop.currencySymbol) +
                "  ·  " + Totals.quantityWithUnit(product.qty, product.unit), 8.6f, Theme.MUTED, false);
        info.addView(name);
        info.addView(meta);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView edit = Theme.softButton(activity, "Edit");
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ProductEditDialog.show(activity, repo, shop, user, product, new Runnable() {
                    @Override public void run() {
                        if (onChanged != null) onChanged.run();
                        // Reopen the manager to guarantee a fresh list after add/delete.
                        sheet.dismiss();
                        show(activity, repo, shop, user, onChanged);
                    }
                });
            }
        });
        row.addView(edit, new LinearLayout.LayoutParams(Theme.dp(activity, 56), Theme.dp(activity, 36)));
        return check;
    }
}
