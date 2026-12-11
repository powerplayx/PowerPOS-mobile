package com.powerpos.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

final class ProductEditDialog {
    private ProductEditDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user,
                     final Product product, final Runnable onChanged) {
        final boolean creating = product == null;
        final Ui.Sheet sheet = Ui.sheet(activity, 0.94f);
        Ui.header(activity, sheet.body, creating ? "Add product" : "Edit product",
                creating ? "Create a product for this shop." : "Update the product details used by the register and receipts.");

        final LinearLayout form = Theme.column(activity);
        final EditText description = field(activity, form, "Description", product == null ? "" : product.description, false);
        final EditText barcode = field(activity, form, "Barcode", product == null ? "" : product.barcode, false);

        final String[] imagePath = { product == null || product.imagePath == null ? "" : product.imagePath };
        final Uri[] pendingImage = { null };
        TextView imageLabel = Ui.label(activity, "Product image (optional)");
        LinearLayout.LayoutParams imageLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        imageLabelLp.topMargin = Theme.dp(activity, 9);
        form.addView(imageLabel, imageLabelLp);
        final ImageView imagePreview = new ImageView(activity);
        imagePreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imagePreview.setBackgroundColor(android.graphics.Color.rgb(250, 247, 241));
        LinearLayout.LayoutParams imagePreviewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 118));
        imagePreviewLp.topMargin = Theme.dp(activity, 5);
        form.addView(imagePreview, imagePreviewLp);
        final Runnable updateImagePreview = new Runnable() {
            @Override public void run() {
                if (pendingImage[0] != null) {
                    Bitmap bitmap = ProductImageStore.loadPreview(activity, pendingImage[0], 640);
                    imagePreview.setImageBitmap(bitmap);
                } else {
                    Bitmap bitmap = ImageLoader.load(imagePath[0], 640, 400);
                    imagePreview.setImageBitmap(bitmap);
                }
            }
        };
        updateImagePreview.run();
        LinearLayout imageButtons = Theme.row(activity);
        final TextView chooseImage = Theme.outlineButton(activity,
                imagePath[0].length() == 0 ? "Choose product image" : "Change product image");
        chooseImage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!(activity instanceof MainActivity)) return;
                ((MainActivity) activity).pickProductImage(new MainActivity.ProductImageConsumer() {
                    @Override public void accept(Uri uri) {
                        pendingImage[0] = uri;
                        chooseImage.setText("Change product image");
                        updateImagePreview.run();
                    }
                });
            }
        });
        TextView removeImage = Theme.softButton(activity, "Remove image");
        removeImage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pendingImage[0] = null;
                imagePath[0] = "";
                imagePreview.setImageDrawable(null);
                chooseImage.setText("Choose product image");
            }
        });
        imageButtons.addView(chooseImage, new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 1.4f));
        LinearLayout.LayoutParams removeImageLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 38), 0.8f);
        removeImageLp.leftMargin = Theme.dp(activity, 8);
        imageButtons.addView(removeImage, removeImageLp);
        LinearLayout.LayoutParams imageButtonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 38));
        imageButtonsLp.topMargin = Theme.dp(activity, 4);
        form.addView(imageButtons, imageButtonsLp);

        TextView categoryLabel = Ui.label(activity, "Category");
        LinearLayout.LayoutParams categoryLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        categoryLabelLp.topMargin = Theme.dp(activity, 9);
        form.addView(categoryLabel, categoryLabelLp);
        final List<Category> categories = repo.getCategories(shop.id);
        List<String> categoryNames = new ArrayList<String>();
        categoryNames.add("Uncategorised");
        int selected = 0;
        for (int i = 0; i < categories.size(); i++) {
            categoryNames.add(categories.get(i).name);
            if (product != null && product.categoryId != null && product.categoryId.longValue() == categories.get(i).id)
                selected = i + 1;
        }
        final Spinner spinner = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(activity, android.R.layout.simple_spinner_item, categoryNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        spinner.setBackground(Theme.border(Theme.SURFACE, Theme.LINE, 10, activity));
        spinner.setPadding(Theme.dp(activity, 10), 0, Theme.dp(activity, 10), 0);
        LinearLayout.LayoutParams spinnerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 42));
        form.addView(spinner, spinnerLp);

        final EditText unit = field(activity, form, "Unit", product == null ? "" : product.unit, false);
        final EditText stock = field(activity, form, "Stock qty", product == null ? "0" : Totals.plainMoney(product.qty), true);
        final EditText low = field(activity, form, "Low-stock level", product == null ? "5" : Totals.plainMoney(product.lowStockLevel), true);
        final EditText price1 = field(activity, form, "Price 1", product == null ? "0.00" : Totals.plainMoney(product.price1), true);
        final EditText price2 = field(activity, form, "Price 2", product == null ? "0.00" : Totals.plainMoney(product.price2), true);
        final EditText price3 = field(activity, form, "Price 3", product == null ? "0.00" : Totals.plainMoney(product.price3), true);
        final EditText cost = field(activity, form, "Cost", product == null ? "0.00" : Totals.plainMoney(product.cost), true);

        ScrollView scroll = Ui.scroll(activity, form);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(scroll, scrollLp);

        LinearLayout buttons = Theme.row(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        buttonsLp.topMargin = Theme.dp(activity, 8);
        TextView cancel = Theme.outlineButton(activity, "Cancel");
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.confirmCancel(activity, "Discard product changes?", new Runnable() {
                    @Override public void run() { sheet.dismiss(); }
                });
            }
        });
        TextView save = Theme.primaryButton(activity, creating ? "Add product" : "Save changes");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String newlySaved = null;
                try {
                    Product update = new Product();
                    update.id = product == null ? 0 : product.id;
                    update.shopId = shop.id;
                    update.description = description.getText().toString().trim();
                    update.barcode = barcode.getText().toString().trim();
                    update.unit = unit.getText().toString().trim();
                    update.qty = parse(stock, 0);
                    update.lowStockLevel = parse(low, 5);
                    update.price1 = parse(price1, 0);
                    update.price2 = parse(price2, 0);
                    update.price3 = parse(price3, 0);
                    update.cost = parse(cost, 0);
                    update.categoryId = spinner.getSelectedItemPosition() <= 0 ? null
                            : Long.valueOf(categories.get(spinner.getSelectedItemPosition() - 1).id);
                    if (pendingImage[0] != null) {
                        newlySaved = ProductImageStore.save(activity, pendingImage[0], update.description, update.barcode);
                        imagePath[0] = newlySaved;
                    }
                    update.imagePath = imagePath[0];
                    update.imageFilename = imagePath[0].length() == 0 ? "" : new File(imagePath[0]).getName();
                    if (product == null) repo.createProduct(update, user.id);
                    else repo.updateProduct(update, shop.allowNegativeStock, user.id);
                    sheet.dismiss();
                    if (onChanged != null) onChanged.run();
                    Ui.toast(activity, creating ? "Product added." : "Product updated.");
                } catch (Exception ex) {
                    if (newlySaved != null) {
                        try { new File(newlySaved).delete(); } catch (Exception ignored) { }
                    }
                    Ui.toast(activity, ex.getMessage() == null ? "Could not save product." : ex.getMessage());
                }
            }
        });
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.35f);
        saveLp.leftMargin = Theme.dp(activity, 8);
        buttons.addView(save, saveLp);
        if (product != null) {
            TextView delete = Theme.softButton(activity, "Delete");
            delete.setTextColor(Theme.BRAND);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    confirmDelete(activity, repo, shop, user, product, sheet, onChanged);
                }
            });
            LinearLayout.LayoutParams deleteLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 0.8f);
            deleteLp.leftMargin = Theme.dp(activity, 8);
            buttons.addView(delete, deleteLp);
        }
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }

    private static void confirmDelete(final Activity activity, final Repo repo, final Shop shop, final User user,
                                      final Product product, final Ui.Sheet sheet, final Runnable onChanged) {
        new AlertDialog.Builder(activity)
                .setTitle("Delete product")
                .setMessage("Delete \"" + product.description + "\"?\n\nThe product disappears from the register. Sales history is kept and its stored photo is deleted to save space.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        try {
                            List<Long> ids = new ArrayList<Long>();
                            ids.add(Long.valueOf(product.id));
                            repo.deleteProducts(shop.id, ids);
                            sheet.dismiss();
                            if (onChanged != null) onChanged.run();
                            Ui.toast(activity, "Product deleted.");
                        } catch (Exception ex) {
                            Ui.toast(activity, ex.getMessage() == null ? "Could not delete product." : ex.getMessage());
                        }
                    }
                }).show();
    }

    private static EditText field(Activity activity, LinearLayout parent, String label, String value, boolean number) {
        TextView title = Ui.label(activity, label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(activity, 9);
        parent.addView(title, lp);
        EditText input = Ui.input(activity, label);
        input.setText(value == null ? "" : value);
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        parent.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44)));
        return input;
    }

    private static double parse(EditText input, double fallback) {
        try {
            String text = input.getText().toString().trim().replace(",", "");
            if (text.length() == 0) return fallback;
            return Double.parseDouble(text);
        } catch (Exception ex) {
            return fallback;
        }
    }
}
