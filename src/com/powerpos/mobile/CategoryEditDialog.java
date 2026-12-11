package com.powerpos.mobile;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class CategoryEditDialog {
    private static final String[] COLORS = {
            "#FF5A2A", "#B97808", "#2D62B7", "#12856F", "#C73F44", "#7B4FB0", "#9AA0A8"
    };

    private CategoryEditDialog() { }

    private static int color(String value) {
        try { return Color.parseColor(value); } catch (Exception ex) { return Theme.BRAND; }
    }

    static void show(final Activity activity, final Repo repo, final Shop shop, final Category category,
                     final Runnable onChanged) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0f);
        Ui.header(activity, sheet.body, category == null ? "New category" : "Edit category",
                "Categories group products on the register and in reports.");
        final EditText name = Ui.input(activity, "Category name");
        name.setText(category == null ? "" : category.name);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        nameLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(name, nameLp);

        TextView label = Ui.label(activity, "Chip colour");
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(label, labelLp);
        LinearLayout colors = Theme.row(activity);
        final String[] selected = { category == null ? COLORS[0] : category.color };
        for (final String color : COLORS) {
            final View swatch = new View(activity);
            swatch.setBackground(Theme.background(color(color), 10, activity));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Theme.dp(activity, 32), Theme.dp(activity, 32));
            lp.leftMargin = Theme.dp(activity, 5);
            colors.addView(swatch, lp);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selected[0] = color;
                    for (int i = 0; i < colors.getChildCount(); i++) {
                        View child = colors.getChildAt(i);
                        String c = COLORS[i];
                        child.setBackground(Theme.border(color(c), c.equals(selected[0]) ? Theme.INK : Theme.LINE, 10, activity));
                    }
                }
            });
        }
        sheet.body.addView(colors, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 40)));

        TextView save = Theme.primaryButton(activity, "Save category");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    repo.saveCategory(shop.id, category == null ? 0 : category.id, name.getText().toString(), selected[0]);
                    sheet.dismiss();
                    if (onChanged != null) onChanged.run();
                    Ui.toast(activity, category == null ? "Category added." : "Category updated.");
                } catch (Exception ex) {
                    Ui.toast(activity, ex.getMessage() == null ? "Could not save category." : ex.getMessage());
                }
            }
        });
        TextView cancel = Theme.outlineButton(activity, "Cancel");
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirmCancel(activity, "Discard this category change?", new Runnable() {
                    @Override public void run() { sheet.dismiss(); }
                });
            }
        });
        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        buttonsLp.topMargin = Theme.dp(activity, 10);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.3f);
        saveLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(save, saveLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }
}
