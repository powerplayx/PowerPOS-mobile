package com.powerpos.mobile;

import android.app.Activity;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

final class OrderLogDialog {
    private OrderLogDialog() { }

    static void show(final Activity activity, final Repo repo, final Shop shop, final User user) {
        final Ui.Sheet sheet = Ui.sheet(activity, 0.9f);
        Ui.header(activity, sheet.body, "Order log",
                "Items removed and bills cleared by staff.");

        LinearLayout list = Theme.column(activity);
        ScrollView scroll = Ui.scroll(activity, list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(activity, 8);
        sheet.body.addView(scroll, scrollLp);

        List<OrderEvent> events = repo.getOrderEvents(shop.id, 100);
        if (events.isEmpty()) {
            TextView empty = Theme.text(activity,
                    "No removals logged yet.\nRemoving an item or clearing a bill writes an entry here.",
                    12f, Theme.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Theme.dp(activity, 30), 0, 0);
            list.addView(empty);
        } else {
            for (OrderEvent event : events) {
                LinearLayout card = Theme.card(activity);
                LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cardLp.bottomMargin = Theme.dp(activity, 7);
                card.setLayoutParams(cardLp);

                LinearLayout top = Theme.row(activity);
                boolean cleared = "bill_cleared".equals(event.action);
                TextView action = Theme.text(activity, cleared ? "Bill cleared" : "Item removed",
                        10.5f, Theme.BRAND, true);
                top.addView(action, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView when = Theme.text(activity, event.createdAt, 8f, Theme.MUTED, false);
                top.addView(when);
                card.addView(top);

                TextView item = Theme.text(activity,
                        Totals.quantity(event.qty) + " x " + event.productName,
                        11f, Theme.INK, true);
                item.setMaxLines(2);
                LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                itemLp.topMargin = Theme.dp(activity, 3);
                card.addView(item, itemLp);

                String staff = event.cashierName == null || event.cashierName.length() == 0
                        ? "Staff" : event.cashierName;
                String order = event.orderStartedAt.length() == 0 ? "" : "   |   Order " + event.orderStartedAt;
                TextView meta = Theme.text(activity, "By " + staff + order, 8f, Theme.MUTED, false);
                LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                metaLp.topMargin = Theme.dp(activity, 3);
                card.addView(meta, metaLp);
                list.addView(card);
            }
        }

        Ui.closeButton(activity, sheet.body, sheet, "Close");
        sheet.show();
    }
}
