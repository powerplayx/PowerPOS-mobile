package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class CategoryManagerDialog {
    private CategoryManagerDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user, final Runnable onChanged) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, "Product categories", "Organise products; deleting a category removes its stored photos.");
        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout list = Theme.column(activity);
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                for (final Category category : repo.getCategories(shop.id)) {
                    LinearLayout row = Theme.row(activity);
                    row.setPadding(Theme.dp(activity, 10), Theme.dp(activity, 10), Theme.dp(activity, 10), Theme.dp(activity, 10));
                    row.setBackground(Theme.border(Theme.SURFACE, Theme.LINE, 10, activity));
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowLp.topMargin = Theme.dp(activity, 6);
                    list.addView(row, rowLp);

                    View dot = new View(activity);
                    int color;
                    try { color = Color.parseColor(category.color); } catch (Exception ex) { color = Theme.BRAND; }
                    dot.setBackground(Theme.background(color, 12, activity));
                    LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Theme.dp(activity, 14), Theme.dp(activity, 14));
                    dotLp.rightMargin = Theme.dp(activity, 8);
                    row.addView(dot, dotLp);

                    LinearLayout info = Theme.column(activity);
                    info.addView(Theme.text(activity, category.name, 10.5f, Theme.INK, true));
                    info.addView(Theme.text(activity, category.productCount + " product" + (category.productCount == 1 ? "" : "s"),
                            8.6f, Theme.MUTED, false));
                    row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView edit = Theme.softButton(activity, "Edit");
                    edit.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            CategoryEditDialog.show(activity, repo, shop, category, new Runnable() {
                                @Override public void run() { if (onChanged != null) onChanged.run(); refresh[0].run(); }
                            });
                        }
                    });
                    row.addView(edit, new LinearLayout.LayoutParams(Theme.dp(activity, 50), Theme.dp(activity, 34)));

                    TextView delete = Theme.softButton(activity, "Delete");
                    delete.setTextColor(Theme.BRAND);
                    delete.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            new AlertDialog.Builder(activity)
                                    .setTitle("Delete category")
                                    .setMessage("Delete \"" + category.name + "\"?\n\n" + category.productCount +
                                            " product(s) move to Uncategorised. Their stored photos are deleted to save space. Products and sales history are kept.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface dialog, int which) {
                                            try {
                                                CategoryDeleteResult result = repo.deleteCategory(shop.id, category.id);
                                                if (onChanged != null) onChanged.run();
                                                refresh[0].run();
                                                Ui.toast(activity, result.productsMoved + " product(s) moved; " +
                                                        result.imagesDeleted + " photo(s) deleted, " + result.bytesFreed + " bytes freed.");
                                            } catch (Exception ex) {
                                                Ui.toast(activity, ex.getMessage() == null ? "Could not delete category." : ex.getMessage());
                                            }
                                        }
                                    }).show();
                        }
                    });
                    row.addView(delete, new LinearLayout.LayoutParams(Theme.dp(activity, 58), Theme.dp(activity, 34)));
                }
                if (repo.getCategories(shop.id).isEmpty()) {
                    TextView empty = Theme.text(activity, "No categories yet.", 10f, Theme.MUTED, false);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, Theme.dp(activity, 24), 0, Theme.dp(activity, 24));
                    list.addView(empty);
                }
            }
        };

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        TextView close = Theme.outlineButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        TextView add = Theme.primaryButton(activity, "Add category");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                CategoryEditDialog.show(activity, repo, shop, null, new Runnable() {
                    @Override public void run() { if (onChanged != null) onChanged.run(); refresh[0].run(); }
                });
            }
        });
        buttons.addView(close, new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1f));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 44), 1.2f);
        addLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(add, addLp);
        sheet.body.addView(buttons, buttonsLp);
        refresh[0].run();
        sheet.show();
    }
}
