package com.powerpos.mobile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Theme {
    static int BRAND = Color.rgb(255, 90, 42);
    static int BRAND_DARK = Color.rgb(241, 74, 24);
    static int BRAND_SOFT = Color.rgb(255, 227, 218);
    static int BG = Color.rgb(245, 243, 238);
    static int NAVY = Color.rgb(16, 26, 37);
    static int NAVY_SOFT = Color.rgb(25, 39, 53);
    static int SURFACE = Color.WHITE;
    static int SURFACE_SOFT = Color.rgb(248, 245, 239);
    static int INK = Color.rgb(20, 28, 38);
    static int INK_SOFT = Color.rgb(54, 67, 82);
    static int MUTED = Color.rgb(113, 126, 140);
    static int MUTED_LIGHT = Color.rgb(151, 161, 173);
    static int LINE = Color.rgb(230, 225, 216);
    static int LINE_STRONG = Color.rgb(211, 204, 193);
    static int GREEN = Color.rgb(18, 133, 111);
    static int GREEN_SOFT = Color.rgb(223, 243, 238);
    static int AMBER = Color.rgb(185, 120, 8);
    static int AMBER_SOFT = Color.rgb(250, 239, 219);
    static int BLUE = Color.rgb(45, 98, 183);
    static int BLUE_SOFT = Color.rgb(237, 243, 253);
    static int PURPLE = Color.rgb(124, 92, 214);
    static int PURPLE_SOFT = Color.rgb(241, 237, 255);
    static int RED = Color.rgb(199, 63, 68);
    static int RED_SOFT = Color.rgb(253, 238, 239);

    private static Typeface regular;
    private static Typeface bold;
    private static boolean dark;
    private static boolean modeLoaded;

    private Theme() { }

    static void init(Context context) {
        if (regular == null) {
            try {
                regular = Typeface.createFromAsset(context.getAssets(), "Sarabun-Regular.ttf");
                bold = Typeface.createFromAsset(context.getAssets(), "Sarabun-Bold.ttf");
            } catch (Exception ex) {
                regular = Typeface.DEFAULT;
                bold = Typeface.DEFAULT_BOLD;
            }
        }
        if (!modeLoaded) {
            modeLoaded = true;
            boolean mode;
            try {
                mode = context.getSharedPreferences("powerpos", Context.MODE_PRIVATE).getBoolean("dark_theme",
                        (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                                == android.content.res.Configuration.UI_MODE_NIGHT_YES);
            } catch (Exception ex) {
                mode = false;
            }
            apply(mode);
        }
    }

    static void apply(boolean darkMode) {
        dark = darkMode;
        if (darkMode) {
            BG = Color.rgb(13, 19, 27);
            SURFACE = Color.rgb(24, 33, 44);
            SURFACE_SOFT = Color.rgb(31, 43, 56);
            INK = Color.rgb(242, 246, 250);
            INK_SOFT = Color.rgb(195, 205, 216);
            MUTED = Color.rgb(139, 152, 168);
            MUTED_LIGHT = Color.rgb(111, 125, 141);
            LINE = Color.rgb(42, 55, 70);
            LINE_STRONG = Color.rgb(58, 74, 94);
            BRAND = Color.rgb(255, 106, 61);
            BRAND_DARK = Color.rgb(255, 137, 102);
            BRAND_SOFT = Color.rgb(43, 26, 21);
            GREEN = Color.rgb(55, 199, 164);
            GREEN_SOFT = Color.rgb(22, 50, 41);
            AMBER = Color.rgb(241, 183, 94);
            AMBER_SOFT = Color.rgb(52, 42, 23);
            BLUE = Color.rgb(107, 166, 255);
            BLUE_SOFT = Color.rgb(16, 36, 60);
            PURPLE = Color.rgb(196, 181, 253);
            PURPLE_SOFT = Color.rgb(36, 27, 61);
            RED = Color.rgb(255, 123, 131);
            RED_SOFT = Color.rgb(53, 26, 30);
            NAVY = Color.rgb(12, 20, 29);
            NAVY_SOFT = Color.rgb(22, 36, 49);
        } else {
            BG = Color.rgb(245, 243, 238);
            SURFACE = Color.WHITE;
            SURFACE_SOFT = Color.rgb(248, 245, 239);
            INK = Color.rgb(20, 28, 38);
            INK_SOFT = Color.rgb(54, 67, 82);
            MUTED = Color.rgb(113, 126, 140);
            MUTED_LIGHT = Color.rgb(151, 161, 173);
            LINE = Color.rgb(230, 225, 216);
            LINE_STRONG = Color.rgb(211, 204, 193);
            BRAND = Color.rgb(255, 90, 42);
            BRAND_DARK = Color.rgb(241, 74, 24);
            BRAND_SOFT = Color.rgb(255, 227, 218);
            GREEN = Color.rgb(18, 133, 111);
            GREEN_SOFT = Color.rgb(223, 243, 238);
            AMBER = Color.rgb(185, 120, 8);
            AMBER_SOFT = Color.rgb(250, 239, 219);
            BLUE = Color.rgb(45, 98, 183);
            BLUE_SOFT = Color.rgb(237, 243, 253);
            PURPLE = Color.rgb(124, 92, 214);
            PURPLE_SOFT = Color.rgb(241, 237, 255);
            RED = Color.rgb(199, 63, 68);
            RED_SOFT = Color.rgb(253, 238, 239);
            NAVY = Color.rgb(16, 26, 37);
            NAVY_SOFT = Color.rgb(25, 39, 53);
        }
    }

    static void setDark(Context context, boolean darkMode) {
        apply(darkMode);
        try {
            context.getSharedPreferences("powerpos", Context.MODE_PRIVATE)
                    .edit().putBoolean("dark_theme", darkMode).apply();
        } catch (Exception ignored) { }
    }

    static boolean isDark() { return dark; }

    static Typeface regular() { return regular == null ? Typeface.DEFAULT : regular; }
    static Typeface bold() { return bold == null ? Typeface.DEFAULT_BOLD : bold; }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context context, String value, float sp, int color, boolean isBold) {
        TextView view = new TextView(context);
        view.setText(value == null ? "" : value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(isBold ? bold() : regular());
        view.setIncludeFontPadding(false);
        return view;
    }

    static TextView title(Context context, String value, float sp) {
        TextView view = text(context, value, sp, INK, true);
        view.setLineSpacing(dp(context, 1), 1f);
        return view;
    }

    static GradientDrawable background(int color, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable border(int fill, int stroke, float radiusDp, Context context) {
        GradientDrawable drawable = background(fill, radiusDp, context);
        drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static RippleDrawable ripple(int normal, int pressed, float radiusDp, Context context) {
        return new RippleDrawable(ColorStateList.valueOf(pressed), background(normal, radiusDp, context), null);
    }

    static View divider(Context context, int color) {
        View view = new View(context);
        view.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        view.setLayoutParams(lp);
        return view;
    }

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    static void pad(View view, int left, int top, int right, int bottom) {
        view.setPadding(left, top, right, bottom);
    }

    static void padDp(Context context, View view, float left, float top, float right, float bottom) {
        pad(view, dp(context, left), dp(context, top), dp(context, right), dp(context, bottom));
    }

    static TextView primaryButton(Context context, String text) {
        TextView button = text(context, text, 11f, Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(ripple(BRAND, Color.rgb(215, 62, 22), 12, context));
        button.setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 12));
        button.setMinHeight(dp(context, 46));
        return button;
    }

    static TextView outlineButton(Context context, String text) {
        TextView button = text(context, text, 11f, INK, true);
        button.setGravity(Gravity.CENTER);
        GradientDrawable content = border(SURFACE, LINE_STRONG, 12, context);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(SURFACE_SOFT), content, null));
        button.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        button.setMinHeight(dp(context, 46));
        return button;
    }

    static TextView softButton(Context context, String text) {
        TextView button = text(context, text, 10f, INK, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(ripple(SURFACE_SOFT, LINE, 10, context));
        button.setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9));
        return button;
    }

    static TextView toneButton(Context context, String text, int fill, int textColor) {
        TextView button = text(context, text, 11f, textColor, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(ripple(fill, fill, 12, context));
        button.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        button.setMinHeight(dp(context, 46));
        return button;
    }

    static TextView infoButton(Context context, String text) {
        return toneButton(context, text, BLUE_SOFT, BLUE);
    }

    static TextView successButton(Context context, String text) {
        return toneButton(context, text, GREEN_SOFT, GREEN);
    }

    static TextView dangerButton(Context context, String text) {
        return toneButton(context, text, RED_SOFT, RED);
    }

    static TextView purpleButton(Context context, String text) {
        return toneButton(context, text, PURPLE_SOFT, PURPLE);
    }

    static TextView chip(Context context, String text, boolean active) {
        TextView chip = text(context, text, 10f, active ? Color.WHITE : INK_SOFT, active);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setPadding(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9));
        chip.setBackground(active ? background(BRAND, 20, context) : border(SURFACE, LINE, 20, context));
        return chip;
    }

    static LinearLayout card(Context context) {
        LinearLayout layout = column(context);
        layout.setBackground(background(SURFACE, 16, context));
        layout.setElevation(dp(context, 2));
        layout.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16));
        return layout;
    }

    static StateListDrawable selectable(int normal, int selected, float radiusDp, Context context) {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[] { android.R.attr.state_selected }, background(selected, radiusDp, context));
        drawable.addState(new int[] { }, background(normal, radiusDp, context));
        return drawable;
    }

    static final class LogoView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        LogoView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float radius = Math.min(w, h) * 0.29f;
            paint.setColor(BRAND);
            canvas.drawRoundRect(new RectF(0, 0, w, h), radius, radius, paint);
            paint.setColor(Color.WHITE);
            path.reset();
            path.moveTo(w * 0.57f, h * 0.16f);
            path.lineTo(w * 0.30f, h * 0.58f);
            path.lineTo(w * 0.48f, h * 0.58f);
            path.lineTo(w * 0.41f, h * 0.84f);
            path.lineTo(w * 0.72f, h * 0.43f);
            path.lineTo(w * 0.53f, h * 0.43f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
