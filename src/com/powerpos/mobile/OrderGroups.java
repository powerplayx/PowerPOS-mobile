package com.powerpos.mobile;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class OrderGroups {
    private OrderGroups() { }

    static List<OrderGroup> group(List<CartLine> lines) {
        LinkedHashMap<Long, OrderGroup> map = new LinkedHashMap<Long, OrderGroup>();
        if (lines != null) {
            for (CartLine line : lines) {
                if (line == null || line.product == null || line.qty <= 0) continue;
                OrderGroup group = map.get(line.product.id);
                if (group == null) {
                    group = new OrderGroup();
                    group.product = line.product;
                    map.put(line.product.id, group);
                }
                group.qty = Totals.round3(group.qty + line.qty);
                if (line.orderedAt > 0) group.orderedAt.add(line.orderedAt);
            }
        }
        return new ArrayList<OrderGroup>(map.values());
    }

    static long earliest(List<CartLine> lines) {
        long earliest = 0;
        if (lines != null) {
            for (CartLine line : lines) {
                if (line.orderedAt > 0 && (earliest == 0 || line.orderedAt < earliest)) earliest = line.orderedAt;
            }
        }
        return earliest;
    }

    static String timeLabel(long millis) {
        if (millis <= 0) return "";
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(millis));
    }

    static String dateTimeLabel(long millis) {
        if (millis <= 0) return "";
        return new SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(new Date(millis));
    }

    static String timesLabel(OrderGroup group) {
        if (group == null || group.orderedAt.isEmpty()) return "";
        Set<String> times = new LinkedHashSet<String>();
        for (Long value : group.orderedAt) {
            String label = timeLabel(value.longValue());
            if (label.length() > 0) times.add(label);
        }
        StringBuilder builder = new StringBuilder();
        for (String time : times) {
            if (builder.length() > 0) builder.append(", ");
            builder.append(time);
        }
        return builder.toString();
    }
}
