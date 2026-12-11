package com.powerpos.mobile;

import android.app.Activity;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class SettingsDialog {
    private SettingsDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final Runnable onSaved) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.92f);
        Ui.header(activity, sheet.body, "Shop settings", "Receipt, tax and stock preferences.");

        LinearLayout form = Theme.column(activity);
        final EditText name = field(activity, form, "Shop name", shop.name, false);
        final EditText address = field(activity, form, "Address", shop.address, false);
        final EditText phone = field(activity, form, "Phone", shop.phone, false);
        final EditText header = field(activity, form, "Receipt header", shop.receiptHeader, false);
        final EditText footer = field(activity, form, "Receipt footer", shop.receiptFooter, false);
        final EditText vat = field(activity, form, "VAT %", String.valueOf(shop.vatPercent), true);
        final EditText service = field(activity, form, "Service charge %", String.valueOf(shop.serviceChargePercent), true);
        final EditText quota = field(activity, form, "Daily bill quota", String.valueOf(shop.dailyBillQuota), true);
        final EditText currency = field(activity, form, "Currency symbol", shop.currencySymbol, false);
        final EditText promptId = field(activity, form, "PromptPay phone / national ID / e-wallet", shop.promptPayId, false);
        final EditText promptName = field(activity, form, "PromptPay account name (optional)", shop.promptPayName, false);

        TextView logoLabel = Ui.label(activity, "Shop image / logo (used on receipts)");
        LinearLayout.LayoutParams logoLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        logoLabelLp.topMargin = Theme.dp(activity, 9);
        form.addView(logoLabel, logoLabelLp);

        ImageView logoPreview = new ImageView(activity);
        logoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoPreview.setBackgroundColor(android.graphics.Color.rgb(250, 247, 241));
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(Theme.dp(activity, 90), Theme.dp(activity, 64));
        previewLp.topMargin = Theme.dp(activity, 5);
        form.addView(logoPreview, previewLp);
        final Runnable updateLogo = new Runnable() {
            @Override public void run() {
                Bitmap logo = LogoStore.load(shop.imagePath, 240);
                logoPreview.setImageBitmap(logo);
            }
        };
        updateLogo.run();
        LinearLayout logoButtons = Theme.row(activity);
        TextView uploadLogo = Theme.outlineButton(activity, "Choose shop image");
        uploadLogo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ((MainActivity) activity).pickShopLogo(new MainActivity.LogoConsumer() {
                    @Override public void accept(Uri uri) {
                        try {
                            shop.imagePath = LogoStore.save(activity, uri);
                            updateLogo.run();
                        } catch (Exception ex) {
                            Ui.toast(activity, "Shop image could not be loaded: " + ex.getMessage());
                        }
                    }
                });
            }
        });
        TextView removeLogo = Theme.softButton(activity, "Remove");
        removeLogo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                shop.imagePath = "";
                logoPreview.setImageDrawable(null);
            }
        });
        logoButtons.addView(uploadLogo, new LinearLayout.LayoutParams(0, Theme.dp(activity, 36), 1.4f));
        LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 36), 0.8f);
        removeLp.leftMargin = Theme.dp(activity, 8);
        logoButtons.addView(removeLogo, removeLp);
        LinearLayout.LayoutParams logoButtonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 36));
        logoButtonsLp.topMargin = Theme.dp(activity, 4);
        form.addView(logoButtons, logoButtonsLp);

        CheckBox separate = new CheckBox(activity);
        separate.setText("Separate Order");
        separate.setChecked(shop.separateOrder);
        separate.setTextSize(10f);
        separate.setTextColor(Theme.INK_SOFT);
        LinearLayout.LayoutParams separateLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        separateLp.topMargin = Theme.dp(activity, 8);
        form.addView(separate, separateLp);
        TextView separateHint = Theme.text(activity,
                "Each addition stays as its own order line. Pre-sale bills and receipts group the same product and add up the quantity.",
                8.5f, Theme.MUTED, false);
        form.addView(separateHint);

        CheckBox negative = new CheckBox(activity);
        negative.setText("Allow selling below zero stock");
        negative.setChecked(shop.allowNegativeStock);
        negative.setTextSize(10f);
        negative.setTextColor(Theme.INK_SOFT);
        LinearLayout.LayoutParams negativeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        negativeLp.topMargin = Theme.dp(activity, 6);
        form.addView(negative, negativeLp);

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
                Ui.confirmCancel(activity, "Discard unsaved shop settings?", new Runnable() {
                    @Override public void run() { sheet.dismiss(); }
                });
            }
        });
        TextView save = Theme.primaryButton(activity, "Save settings");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    shop.name = name.getText().toString().trim();
                    shop.address = address.getText().toString().trim();
                    shop.phone = phone.getText().toString().trim();
                    shop.receiptHeader = header.getText().toString().trim();
                    shop.receiptFooter = footer.getText().toString().trim();
                    shop.currencySymbol = currency.getText().toString().trim();
                    if (shop.currencySymbol.length() == 0) shop.currencySymbol = "\u0E3F";
                    shop.vatPercent = parse(vat, 0);
                    shop.serviceChargePercent = parse(service, 0);
                    shop.dailyBillQuota = (int) parse(quota, 1000);
                    shop.allowNegativeStock = negative.isChecked();
                    shop.separateOrder = separate.isChecked();
                    String prompt = promptId.getText().toString().trim();
                    if (prompt.length() > 0 && PromptPay.parse(prompt) == null) {
                        Ui.toast(activity, "Enter a valid PromptPay phone, national ID or e-wallet ID.");
                        return;
                    }
                    shop.promptPayId = prompt;
                    shop.promptPayName = promptName.getText().toString().trim();
                    repo.saveShop(shop);
                    if (onSaved != null) onSaved.run();
                    sheet.dismiss();
                    Ui.toast(activity, "Shop settings saved.");
                } catch (Exception ex) {
                    Ui.toast(activity, "Could not save: " + ex.getMessage());
                }
            }
        });
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, Theme.dp(activity, 46), 1.5f);
        saveLp.leftMargin = Theme.dp(activity, 9);
        buttons.addView(save, saveLp);
        sheet.body.addView(buttons, buttonsLp);
        sheet.show();
    }

    private static EditText field(Activity activity, LinearLayout parent, String label, String value, boolean number) {
        TextView title = Ui.label(activity, label);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(activity, 9);
        parent.addView(title, labelLp);
        EditText input = Ui.input(activity, label);
        input.setText(value == null ? "" : value);
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        parent.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 44)));
        return input;
    }

    private static double parse(EditText input, double fallback) {
        try {
            String text = input.getText().toString().trim().replace("%", "");
            if (text.length() == 0) return fallback;
            double value = Double.parseDouble(text);
            return Math.max(0, value);
        } catch (Exception ex) {
            return fallback;
        }
    }
}
