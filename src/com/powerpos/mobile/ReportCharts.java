package com.powerpos.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.View;

import java.util.List;

/** Canvas charts used by the Reports sheet. */
final class ReportCharts {
    private ReportCharts() { }

    private static float sp(Context context, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                context.getResources().getDisplayMetrics());
    }

    private static float baselineForCenter(Paint paint, float centerY) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        return centerY - (metrics.ascent + metrics.descent) / 2f;
    }

    private static void drawFitted(Canvas canvas, Paint paint, String text, float x, float baseline,
                                   float maxWidth, Paint.Align align) {
        paint.setTextAlign(align);
        float width = paint.measureText(text);
        if (width <= maxWidth || width <= 0) {
            canvas.drawText(text, x, baseline, paint);
            return;
        }
        float scale = Math.max(0.01f, maxWidth / width);
        canvas.save();
        canvas.translate(x, baseline);
        canvas.scale(scale, 1f);
        canvas.drawText(text, 0, 0, paint);
        canvas.restore();
    }

    /** Seven coloured vertical bars, Monday through Sunday. */
    static final class WeekdayView extends View {
        private final ReportData.WeekdayTotals data;
        private final String symbol;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int desiredHeight;
        private final float valueHeight;
        private final float labelHeight;

        WeekdayView(Context context, ReportData.WeekdayTotals data, String symbol) {
            super(context);
            this.data = data;
            this.symbol = symbol;
            this.desiredHeight = Theme.dp(context, 188);
            Paint metrics = new Paint();
            metrics.setTypeface(Theme.regular());
            metrics.setTextSize(sp(context, 8.5f));
            Paint.FontMetrics valueMetrics = metrics.getFontMetrics();
            this.valueHeight = valueMetrics.descent - valueMetrics.ascent;
            metrics.setTypeface(Theme.bold());
            metrics.setTextSize(sp(context, 9.5f));
            Paint.FontMetrics labelMetrics = metrics.getFontMetrics();
            this.labelHeight = labelMetrics.descent - labelMetrics.ascent;
            setContentDescription(describe(data, symbol));
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = resolveSize(Theme.dp(getContext(), 260), widthMeasureSpec);
            int height = resolveSize(desiredHeight, heightMeasureSpec);
            setMeasuredDimension(width, height);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Context context = getContext();
            float width = getWidth();
            float height = getHeight();
            if (width <= 0 || height <= 0) return;

            float pad = Theme.dp(context, 4);
            float valueRow = Math.max(Theme.dp(context, 14), valueHeight + Theme.dp(context, 1));
            float labelRow = Math.max(Theme.dp(context, 22), labelHeight + Theme.dp(context, 4));
            float gap = Theme.dp(context, 4);
            float trackTop = Theme.dp(context, 2) + valueRow + gap;
            float trackBottom = height - labelRow - Theme.dp(context, 2);
            float trackHeight = Math.max(1, trackBottom - trackTop);
            float available = Math.max(1, width - pad * 2);
            float columnGap = Theme.dp(context, 6);
            float columnWidth = Math.max(1, (available - columnGap * 6) / 7f);
            float barWidth = Math.min(columnWidth, Theme.dp(context, 30));
            double max = data.max();

            for (int i = 0; i < 7; i++) {
                float centerX = pad + columnWidth / 2f + i * (columnWidth + columnGap);
                rect.set(centerX - barWidth / 2f, trackTop, centerX + barWidth / 2f, trackBottom);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Theme.LINE);
                float radius = Theme.dp(context, 5);
                canvas.drawRoundRect(rect, radius, radius, paint);

                double value = data.totals[i];
                if (value > 0 && max > 0) {
                    float barHeight = Math.min(trackHeight,
                            Math.max(Theme.dp(context, 2), (float) (value / max * trackHeight)));
                    paint.setColor(ReportData.WEEKDAY_COLORS[i]);
                    canvas.save();
                    canvas.clipRect(rect);
                    canvas.drawRoundRect(new RectF(rect.left, trackBottom - barHeight, rect.right, trackBottom),
                            radius, radius, paint);
                    canvas.restore();
                }

                paint.setTypeface(Theme.regular());
                paint.setTextSize(sp(context, 8.5f));
                paint.setColor(Theme.MUTED);
                String valueText = value > 0 ? ReportData.shortMoney(value, symbol) : "-";
                float valueCenter = trackTop - gap - valueRow / 2f;
                drawFitted(canvas, paint, valueText, centerX, baselineForCenter(paint, valueCenter),
                        columnWidth - Theme.dp(context, 1), Paint.Align.CENTER);

                paint.setTypeface(Theme.bold());
                paint.setTextSize(sp(context, 9.5f));
                paint.setColor(ReportData.WEEKDAY_COLORS[i]);
                String label = ReportData.WEEKDAY_NAMES[i];
                if (paint.measureText(label) > columnWidth - Theme.dp(context, 1)) {
                    label = ReportData.WEEKDAY_SHORT[i];
                }
                float labelCenter = trackBottom + labelRow / 2f;
                drawFitted(canvas, paint, label, centerX, baselineForCenter(paint, labelCenter),
                        columnWidth - Theme.dp(context, 1), Paint.Align.CENTER);
            }
        }

        private static String describe(ReportData.WeekdayTotals data, String symbol) {
            StringBuilder text = new StringBuilder("Sales by day of week. ");
            for (int i = 0; i < 7; i++) {
                text.append(ReportData.WEEKDAY_NAMES[i]).append(": ")
                        .append(Totals.money(data.totals[i], symbol)).append(", ")
                        .append(data.bills[i]).append(data.bills[i] == 1 ? " bill. " : " bills. ");
            }
            return text.toString();
        }
    }

    /** Donut chart for the famous items. */
    static final class RingView extends View {
        private final List<ReportData.FamousSlice> slices;
        private final double total;
        private final String symbol;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private final int preferredSize;
        private final float labelHeight;
        private final float valueHeight;
        private final float lineGap;

        RingView(Context context, List<ReportData.FamousSlice> slices, double total, String symbol) {
            super(context);
            this.slices = slices;
            this.total = total;
            this.symbol = symbol;
            this.preferredSize = Theme.dp(context, 160);
            Paint metrics = new Paint();
            metrics.setTypeface(Theme.regular());
            metrics.setTextSize(sp(context, 8.5f));
            Paint.FontMetrics labelMetrics = metrics.getFontMetrics();
            this.labelHeight = labelMetrics.descent - labelMetrics.ascent;
            metrics.setTypeface(Theme.bold());
            metrics.setTextSize(sp(context, 14.5f));
            Paint.FontMetrics valueMetrics = metrics.getFontMetrics();
            this.valueHeight = valueMetrics.descent - valueMetrics.ascent;
            this.lineGap = Theme.dp(context, 1);
            setContentDescription(describe(slices, total, symbol));
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = resolveSize(preferredSize, widthMeasureSpec);
            int height = resolveSize(preferredSize, heightMeasureSpec);
            int size = Math.min(width, height);
            setMeasuredDimension(size, size);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Context context = getContext();
            float width = getWidth();
            float height = getHeight();
            if (width <= 0 || height <= 0) return;

            float stroke = Theme.dp(context, 18);
            float centerX = width / 2f;
            float centerY = height / 2f;
            float radius = Math.max(1, Math.min(width, height) / 2f - stroke / 2f - Theme.dp(context, 2));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setColor(Theme.LINE);
            canvas.drawCircle(centerX, centerY, radius, paint);

            arcRect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
            float start = -90f;
            float gap = slices.size() > 1 ? 2.5f : 0f;
            for (ReportData.FamousSlice slice : slices) {
                float sweep = total > 0 ? (float) (360.0 * slice.revenue / total) : 0f;
                if (sweep > gap) {
                    paint.setColor(slice.color);
                    canvas.drawArc(arcRect, start + gap / 2f, sweep - gap, false, paint);
                }
                start += sweep;
            }

            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Theme.regular());
            paint.setTextSize(sp(context, 8.5f));
            paint.setColor(Theme.MUTED);
            paint.setTextAlign(Paint.Align.CENTER);
            float blockHeight = labelHeight + lineGap + valueHeight;
            float labelCenter = centerY - blockHeight / 2f + labelHeight / 2f;
            canvas.drawText("Revenue", centerX, baselineForCenter(paint, labelCenter), paint);

            paint.setTypeface(Theme.bold());
            paint.setTextSize(sp(context, 14.5f));
            paint.setColor(Theme.INK);
            float valueCenter = centerY + blockHeight / 2f - valueHeight / 2f;
            drawFitted(canvas, paint, ReportData.shortMoney(total, symbol), centerX,
                    baselineForCenter(paint, valueCenter),
                    Math.max(1, radius * 2f - stroke - Theme.dp(context, 4)), Paint.Align.CENTER);
        }

        private static String describe(List<ReportData.FamousSlice> slices, double total, String symbol) {
            StringBuilder text = new StringBuilder("Famous items by revenue, total ")
                    .append(Totals.money(total, symbol)).append(". ");
            for (ReportData.FamousSlice slice : slices) {
                double percent = total > 0 ? slice.revenue / total * 100.0 : 0;
                text.append(slice.name).append(": ").append(Totals.money(slice.revenue, symbol))
                        .append(", ").append(String.format(java.util.Locale.US, "%.1f%%", percent)).append(". ");
            }
            return text.toString();
        }
    }

    /** Last twelve months as horizontal (landscape) bars. */
    static final class MonthlyView extends View {
        private final List<ReportMonth> months;
        private final String symbol;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int rowHeight;
        private final int topPad;
        private final float valueHeight;
        private final float billHeight;
        private final float lineGap;

        MonthlyView(Context context, List<ReportMonth> months, String symbol) {
            super(context);
            this.months = months;
            this.symbol = symbol;
            this.topPad = Theme.dp(context, 2);
            Paint metrics = new Paint();
            metrics.setTypeface(Theme.bold());
            metrics.setTextSize(sp(context, 9f));
            Paint.FontMetrics valueMetrics = metrics.getFontMetrics();
            this.valueHeight = valueMetrics.descent - valueMetrics.ascent;
            metrics.setTypeface(Theme.regular());
            metrics.setTextSize(sp(context, 7.5f));
            Paint.FontMetrics billMetrics = metrics.getFontMetrics();
            this.billHeight = billMetrics.descent - billMetrics.ascent;
            this.lineGap = Theme.dp(context, 1);
            float needed = valueHeight + billHeight + lineGap + Theme.dp(context, 8);
            this.rowHeight = Math.max(Theme.dp(context, 32), (int) Math.ceil(needed));
            setContentDescription(describe(months, symbol));
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = resolveSize(Theme.dp(getContext(), 260), widthMeasureSpec);
            int height = topPad * 2 + Math.max(1, months.size()) * rowHeight;
            setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Context context = getContext();
            float width = getWidth();
            if (width <= 0 || months.isEmpty()) return;

            float pad = Theme.dp(context, 2);
            float labelWidth = Math.min(Theme.dp(context, 64), width * 0.26f);
            float valueWidth = Math.min(Theme.dp(context, 82), width * 0.30f);
            float gap = Theme.dp(context, 8);
            float trackLeft = pad + labelWidth + gap;
            float trackRight = width - pad - valueWidth - gap;
            float trackWidth = Math.max(1, trackRight - trackLeft);
            float trackHeight = Theme.dp(context, 14);
            float barRadius = Theme.dp(context, 4);
            double max = 0;
            for (ReportMonth month : months) max = Math.max(max, month.total);
            float blockHeight = valueHeight + lineGap + billHeight;

            for (int i = 0; i < months.size(); i++) {
                ReportMonth month = months.get(i);
                float centerY = topPad + i * rowHeight + rowHeight / 2f;

                paint.setTypeface(Theme.bold());
                paint.setTextSize(sp(context, 9f));
                paint.setColor(month.current ? Theme.BRAND : Theme.INK);
                drawFitted(canvas, paint, month.label, pad, baselineForCenter(paint, centerY),
                        labelWidth, Paint.Align.LEFT);

                rect.set(trackLeft, centerY - trackHeight / 2f, trackRight, centerY + trackHeight / 2f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Theme.LINE);
                canvas.drawRoundRect(rect, barRadius, barRadius, paint);
                if (month.total > 0 && max > 0) {
                    float barWidth = Math.min(trackWidth, Math.max(Theme.dp(context, 2),
                            (float) (month.total / max * trackWidth)));
                    rect.set(trackLeft, centerY - trackHeight / 2f, trackLeft + barWidth,
                            centerY + trackHeight / 2f);
                    paint.setColor(Theme.BRAND);
                    paint.setAlpha(month.current ? 255 : 200);
                    canvas.drawRoundRect(rect, barRadius, barRadius, paint);
                    paint.setAlpha(255);
                }

                paint.setTypeface(Theme.bold());
                paint.setTextSize(sp(context, 9f));
                paint.setColor(Theme.INK);
                float valueCenter = centerY - blockHeight / 2f + valueHeight / 2f;
                drawFitted(canvas, paint,
                        month.total > 0 ? ReportData.shortMoney(month.total, symbol) : "-",
                        width - pad, baselineForCenter(paint, valueCenter), valueWidth, Paint.Align.RIGHT);

                paint.setTypeface(Theme.regular());
                paint.setTextSize(sp(context, 7.5f));
                paint.setColor(Theme.MUTED);
                String billText = month.bills + (month.bills == 1 ? " bill" : " bills");
                float billCenter = centerY + blockHeight / 2f - billHeight / 2f;
                drawFitted(canvas, paint, billText, width - pad, baselineForCenter(paint, billCenter),
                        valueWidth, Paint.Align.RIGHT);
            }
        }

        private static String describe(List<ReportMonth> months, String symbol) {
            StringBuilder text = new StringBuilder("Monthly comparison. ");
            for (ReportMonth month : months) {
                text.append(month.label).append(": ").append(Totals.money(month.total, symbol))
                        .append(", ").append(month.bills).append(month.bills == 1 ? " bill. " : " bills. ");
            }
            return text.toString();
        }
    }
}
