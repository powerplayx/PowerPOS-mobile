package com.powerpos.mobile;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class PromptPayQrDialog {
    private PromptPayQrDialog() { }

    static void show(final Activity activity, final Shop shop, final double total) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0f);
        Ui.header(activity, sheet.body, "PromptPay QR", "Scan with a Thai banking app to pay this bill");

        TextView amount = Theme.text(activity, "PromptPay  ·  " + Totals.money(total, shop.currencySymbol),
                14f, Theme.BRAND, true);
        amount.setGravity(Gravity.CENTER);
        sheet.body.addView(amount);

        PromptPayAccount account = PromptPay.parse(shop.promptPayId);
        String payload = PromptPay.buildPayload(shop.promptPayId, total);
        final Bitmap qr = payload == null ? null : PromptPay.createQr(payload, 720);
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(android.graphics.Color.WHITE);
        image.setImageBitmap(qr);
        LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(Theme.dp(activity, 270), Theme.dp(activity, 270));
        imageLp.gravity = Gravity.CENTER_HORIZONTAL;
        imageLp.topMargin = Theme.dp(activity, 12);
        sheet.body.addView(image, imageLp);

        TextView name = Theme.text(activity, account == null ? "PromptPay is not configured"
                : (shop.promptPayName == null || shop.promptPayName.length() == 0 ? "PromptPay" : shop.promptPayName),
                12f, Theme.INK, true);
        name.setGravity(Gravity.CENTER);
        sheet.body.addView(name);
        TextView accountText = Theme.text(activity, account == null ? "Set it in Shop settings." : "PromptPay  ·  " + account.display,
                9f, Theme.MUTED, false);
        accountText.setGravity(Gravity.CENTER);
        sheet.body.addView(accountText);
        TextView status = Theme.text(activity, account == null ? "Open Shop settings and enter a PromptPay phone, national ID or e-wallet ID."
                        : "Open your banking app and scan this QR.\nThe amount is already filled in.",
                9f, Theme.MUTED, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = Theme.dp(activity, 6);
        sheet.body.addView(status, statusLp);

        TextView close = Theme.primaryButton(activity, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sheet.dismiss(); }
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(activity, 46));
        closeLp.topMargin = Theme.dp(activity, 10);
        sheet.body.addView(close, closeLp);
        sheet.dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (qr != null) qr.recycle();
            }
        });
        sheet.show();
    }
}
