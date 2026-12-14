package com.powerpos.mobile;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_IMAGES = 41;
    private static final int REQ_FOLDER = 42;
    private static final int REQ_LOGO = 43;
    private static final int REQ_PRODUCT_IMAGE = 44;
    private static final int REQ_SCAN = 72;
    private static final int REQ_CAMERA_PERMISSION = 73;
    private static final int REQ_SYNC_SETTINGS_OPEN = 45;
    private static final int REQ_SYNC_DOCUMENT = 46;
    private static final String PREFS = "powerpos";

    interface LogoConsumer { void accept(Uri uri); }
    private LogoConsumer pendingLogo;

    interface ProductImageConsumer { void accept(Uri uri); }
    private ProductImageConsumer pendingProductImage;

    interface SyncFileConsumer { void accept(Uri uri); }
    private SyncFileConsumer pendingSyncFile;

    private boolean updateChecked;
    private Repo repo;
    private Shop shop;
    private User user;
    private FrameLayout screenRoot;
    private FrameLayout content;
    private TextView topEyebrow;
    private TextView topTitle;
    private TextView topNote;
    private TextView topStats;
    private TextView topTheme;
    private TextView topSync;
    private TextView topPendingBadge;
    private LinearLayout chipsRow;
    private GridView grid;
    private ProductAdapter adapter;
    private EditText search;
    private TextView cartItems;
    private TextView cartTotal;
    private TextView cartViewButton;
    private LinearLayout cartBar;
    private TextView tierButton;
    private long lastAddedProductId;
    private View registerView;
    private View drawer;
    private LinearLayout sideNav;
    private TextView sideNavBrand;
    private TextView sideNavCollapse;
    private boolean sideNavCollapsed;
    private boolean landscapeLayout;
    private boolean landscapeWide;
    private LinearLayout landscapeCartList;
    private TextView landscapeCartCount;
    private TextView landscapeCartTotal;
    private TextView landscapeChargeBtn;
    private final List<TextView> sideNavLabels = new ArrayList<TextView>();
    private ImportDialog activeImport;

    private final List<Product> products = new ArrayList<Product>();
    private final List<Category> categories = new ArrayList<Category>();
    private final List<CartLine> cart = new ArrayList<CartLine>();
    private long categoryFilter = 0;
    private String query = "";
    private double cartDiscount = 0;
    private String activeOrderNote = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Theme.init(this);
        applySystemBars();
        showLoading();
        showCrashReportIfAny();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    repo = new Repo(MainActivity.this);
                    repo.initialize();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            shop = repo.getShop();
                            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
                            long userId = prefs.getLong("user_id", 0);
                            if (userId > 0) user = repo.getUser(userId);
                            if (user == null) showLogin(); else showMain();
                        }
                    });
                } catch (final Exception ex) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            showFatal(ex.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    // --------------------------------------------------------------- loading ---

    private void applySystemBars() {
        try {
            getWindow().setStatusBarColor(Theme.BG);
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (Theme.isDark()) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                if (Theme.isDark()) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        } catch (Exception ignored) { }
    }

    private void toggleTheme() {
        boolean next = !Theme.isDark();
        Theme.setDark(this, next);
        if (drawer != null) closeDrawer();
        registerView = null;
        applySystemBars();
        if (user == null) showLogin();
        else showMain();
    }

    private void showCrashReportIfAny() {
        final String report = CrashLogger.readLast(this);
        if (report.length() == 0) return;
        String preview = report.length() > 3500 ? report.substring(0, 3500) + "\n…" : report;
        new AlertDialog.Builder(this)
                .setTitle("PowerPOS closed unexpectedly")
                .setMessage("The previous run stopped. This report helps identify the cause.\n\n" + preview)
                .setNegativeButton("Close", null)
                .setNeutralButton("Copy", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        android.content.ClipboardManager clipboard =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("PowerPOS crash", report));
                    }
                })
                .setPositiveButton("Share", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/plain");
                        share.putExtra(Intent.EXTRA_SUBJECT, "PowerPOS mobile crash report");
                        share.putExtra(Intent.EXTRA_TEXT, report);
                        try {
                            startActivity(Intent.createChooser(share, "Share crash report"));
                        } catch (Exception ex) {
                            Ui.toast(MainActivity.this, "No app available to share the report.");
                        }
                    }
                })
                .setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    @Override public void onDismiss(android.content.DialogInterface dialog) {
                        CrashLogger.clear(MainActivity.this);
                    }
                })
                .show();
    }

    private void showLoading() {
        LinearLayout root = Theme.column(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Theme.NAVY);
        Theme.LogoView logo = new Theme.LogoView(this);
        root.addView(logo, new LinearLayout.LayoutParams(Theme.dp(this, 68), Theme.dp(this, 68)));
        TextView title = Theme.text(this, "PowerPOS mobile", 22f, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Theme.dp(this, 18);
        root.addView(title, titleLp);
        TextView sub = Theme.text(this, "Preparing your offline shop...", 11f, Color.rgb(170, 187, 202), false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);
        setContentView(root);
    }

    private void showFatal(String message) {
        LinearLayout root = Theme.column(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Theme.NAVY);
        themeLogo(root, 64);
        TextView title = Theme.text(this, "PowerPOS mobile could not start", 16f, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Theme.dp(this, 18);
        root.addView(title, titleLp);
        TextView error = Theme.text(this, message == null ? "Unknown error" : message, 11f, Color.rgb(255, 181, 160), false);
        error.setGravity(Gravity.CENTER);
        error.setPadding(Theme.dp(this, 24), Theme.dp(this, 8), Theme.dp(this, 24), 0);
        root.addView(error);
        setContentView(root);
    }

    private void themeLogo(LinearLayout root, int size) {
        Theme.LogoView logo = new Theme.LogoView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Theme.dp(this, size), Theme.dp(this, size));
        lp.gravity = Gravity.CENTER;
        root.addView(logo, lp);
    }

    // ----------------------------------------------------------------- login ---

    private void showLogin() {
        final boolean dark = Theme.isDark();
        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[] { Color.rgb(13, 24, 35), Theme.NAVY, Color.rgb(22, 38, 51) }
                     : new int[] { Color.rgb(245, 243, 238), Color.rgb(236, 232, 224), Color.rgb(250, 247, 241) });
        root.setBackground(bg);

        LinearLayout body = Theme.column(this);
        body.setPadding(Theme.dp(this, 22), Theme.dp(this, 34), Theme.dp(this, 22), Theme.dp(this, 26));
        body.setGravity(Gravity.CENTER_HORIZONTAL);

        Theme.LogoView logo = new Theme.LogoView(this);
        body.addView(logo, new LinearLayout.LayoutParams(Theme.dp(this, 62), Theme.dp(this, 62)));
        TextView title = Theme.text(this, "PowerPOS", 24f, dark ? Color.WHITE : Theme.INK, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Theme.dp(this, 14);
        body.addView(title, titleLp);
        TextView sub = Theme.text(this, "Offline point of sale for your shop", 10f, dark ? Color.rgb(171, 189, 203) : Theme.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        body.addView(sub);

        LinearLayout card = Theme.column(this);
        card.setBackground(Theme.background(Theme.SURFACE, 20, this));
        card.setPadding(Theme.dp(this, 20), Theme.dp(this, 18), Theme.dp(this, 20), Theme.dp(this, 20));
        card.setElevation(Theme.dp(this, 5));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = Theme.dp(this, 30);
        body.addView(card, cardLp);

        TextView welcome = Theme.text(this, "Welcome back", 18f, Theme.INK, true);
        card.addView(welcome);
        TextView hint = Theme.text(this, "Sign in to open the register.", 10f, Theme.MUTED, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Theme.dp(this, 2);
        card.addView(hint, hintLp);

        TextView userLabel = Ui.label(this, "Username");
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Theme.dp(this, 16);
        card.addView(userLabel, labelLp);
        final EditText username = Ui.input(this, "admin");
        card.addView(username, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 48)));

        TextView passLabel = Ui.label(this, "Password");
        LinearLayout.LayoutParams passLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        passLabelLp.topMargin = Theme.dp(this, 10);
        card.addView(passLabel, passLabelLp);
        final EditText password = Ui.input(this, "********");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(password, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 48)));

        final TextView error = Theme.text(this, "", 9.5f, Theme.BRAND, true);
        error.setVisibility(View.GONE);
        LinearLayout.LayoutParams errorLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errorLp.topMargin = Theme.dp(this, 8);
        card.addView(error, errorLp);

        TextView signIn = Theme.primaryButton(this, "Sign in");
        LinearLayout.LayoutParams signLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 50));
        signLp.topMargin = Theme.dp(this, 12);
        card.addView(signIn, signLp);
        signIn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                signIn(username.getText().toString(), password.getText().toString(), error);
            }
        });
        password.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    signIn(username.getText().toString(), password.getText().toString(), error);
                    return true;
                }
                return false;
            }
        });
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);

        TextView demo = Theme.text(this, "Demo accounts: admin / admin123   |   manager / manager123   |   cashier / cashier123",
                8.5f, dark ? Color.rgb(183, 196, 207) : Theme.MUTED, false);
        demo.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams demoLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        demoLp.topMargin = Theme.dp(this, 18);
        body.addView(demo, demoLp);
        TextView offline = Theme.text(this, "SQLite   |   works without internet", 8.5f, dark ? Color.rgb(130, 151, 166) : Theme.MUTED_LIGHT, false);
        offline.setGravity(Gravity.CENTER);
        body.addView(offline);
        TextView version = Theme.text(this, "Version " + currentVersionName(), 8.5f, dark ? Color.rgb(130, 151, 166) : Theme.MUTED_LIGHT, false);
        version.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        versionLp.topMargin = Theme.dp(this, 4);
        body.addView(version, versionLp);
        TextView themeToggle = Theme.text(this, dark ? "Use light theme" : "Use dark theme", 9f, Theme.BRAND, true);
        themeToggle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        themeLp.topMargin = Theme.dp(this, 12);
        themeToggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTheme(); }
        });
        body.addView(themeToggle, themeLp);

        FrameLayout.LayoutParams bodyLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.gravity = Gravity.CENTER;
        root.addView(body, bodyLp);
        setContentView(root);
    }

    private void signIn(String name, String pass, TextView error) {
        if (name.trim().length() == 0) {
            error.setText("Enter your username.");
            error.setVisibility(View.VISIBLE);
            return;
        }
        User found = repo.authenticate(name, pass);
        if (found == null) {
            error.setText("Wrong username or password.");
            error.setVisibility(View.VISIBLE);
            return;
        }
        user = found;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong("user_id", user.id).apply();
        showMain();
    }

    // ------------------------------------------------------------------ main ---

    private void showMain() {
        if (shop == null) shop = repo.getShop();
        landscapeLayout = isLandscape();
        int screenWidthDp = getResources().getConfiguration().screenWidthDp;
        landscapeWide = (landscapeLayout && screenWidthDp >= 800)
                || (!landscapeLayout && screenWidthDp >= 700);
        if (!landscapeWide) {
            landscapeCartList = null;
            landscapeCartCount = null;
            landscapeCartTotal = null;
            landscapeChargeBtn = null;
        }
        screenRoot = new FrameLayout(this);
        LinearLayout root = Theme.column(this);
        root.setBackgroundColor(Theme.BG);

        LinearLayout bar = Theme.row(this);
        bar.setBackgroundColor(Theme.SURFACE);
        bar.setElevation(Theme.dp(this, 3));
        bar.setPadding(Theme.dp(this, 12), Theme.dp(this, 8), Theme.dp(this, 12), Theme.dp(this, 8));
        TextView menu = Theme.text(this, "\u2261", 24f, Theme.INK, false);
        menu.setGravity(Gravity.CENTER);
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (landscapeLayout) toggleSideNav();
                else openDrawer();
            }
        });
        bar.addView(menu, new LinearLayout.LayoutParams(Theme.dp(this, 42), Theme.dp(this, 46)));

        LinearLayout titles = Theme.column(this);
        topEyebrow = Theme.text(this, "", 8f, Theme.MUTED, true);
        topEyebrow.setAllCaps(true);
        topTitle = Theme.text(this, "Point of Sale", 18f, Theme.INK, true);
        topTitle.setSingleLine(true);
        topNote = Theme.text(this, "", 13f, Theme.BRAND, true);
        topNote.setSingleLine(true);
        topNote.setGravity(Gravity.CENTER);
        topNote.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topNote.setPadding(Theme.dp(this, 10), Theme.dp(this, 4), Theme.dp(this, 10), Theme.dp(this, 4));
        topNote.setBackground(Theme.background(Theme.BRAND_SOFT, 12, this));
        topNote.setVisibility(View.GONE);
        titles.addView(topEyebrow);
        titles.addView(topTitle);
        bar.addView(titles, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams topNoteBarLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topNoteBarLp.leftMargin = Theme.dp(this, 6);
        topNoteBarLp.rightMargin = Theme.dp(this, 6);
        bar.addView(topNote, topNoteBarLp);

        topStats = Theme.text(this, "", 9f, Theme.BRAND, true);
        topStats.setGravity(Gravity.RIGHT);
        topStats.setMaxLines(2);
        topStats.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSales(); }
        });

        FrameLayout pendingWrap = new FrameLayout(this);
        pendingWrap.setContentDescription("Pending bills");
        pendingWrap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPending(); }
        });
        TextView pendingIcon = Theme.text(this, "\u23F3", 18f, Theme.BRAND, true);
        pendingIcon.setGravity(Gravity.CENTER);
        pendingIcon.setBackground(Theme.background(Theme.BRAND_SOFT, 12, this));
        pendingWrap.addView(pendingIcon, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        topPendingBadge = Theme.text(this, "", 8f, Color.WHITE, true);
        topPendingBadge.setGravity(Gravity.CENTER);
        topPendingBadge.setBackground(Theme.background(Theme.BRAND, 10, this));
        topPendingBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(Theme.dp(this, 20), Theme.dp(this, 20), Gravity.TOP | Gravity.RIGHT);
        badgeLp.setMargins(0, 0, 1, 0);
        pendingWrap.addView(topPendingBadge, badgeLp);
        bar.addView(topStats, new LinearLayout.LayoutParams(Theme.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT));

        topSync = Theme.text(this, "\u2713", 17f, Theme.GREEN, true);
        topSync.setGravity(Gravity.CENTER);
        topSync.setBackground(Theme.background(Theme.GREEN_SOFT, 10, this));
        topSync.setContentDescription("Online sync status");
        topSync.setVisibility(View.GONE);
        topSync.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openUpgrade(false); }
        });
        LinearLayout.LayoutParams topSyncLp = new LinearLayout.LayoutParams(Theme.dp(this, 30), Theme.dp(this, 34));
        topSyncLp.leftMargin = Theme.dp(this, 2);
        topSyncLp.rightMargin = Theme.dp(this, 1);
        bar.addView(topSync, topSyncLp);

        LinearLayout.LayoutParams pendingLp = new LinearLayout.LayoutParams(Theme.dp(this, 48), Theme.dp(this, 48));
        pendingLp.leftMargin = Theme.dp(this, 3);
        pendingLp.rightMargin = Theme.dp(this, 4);
        bar.addView(pendingWrap, pendingLp);

        topTheme = Theme.text(this, Theme.isDark() ? "\u2600" : "\u263E", 19f, Theme.BRAND, true);
        topTheme.setGravity(Gravity.CENTER);
        topTheme.setBackground(Theme.background(Theme.BRAND_SOFT, 12, this));
        topTheme.setContentDescription(Theme.isDark() ? "Switch to light theme" : "Switch to dark theme");
        topTheme.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTheme(); }
        });
        LinearLayout.LayoutParams topThemeLp = new LinearLayout.LayoutParams(Theme.dp(this, 44), Theme.dp(this, 44));
        topThemeLp.leftMargin = Theme.dp(this, 2);
        bar.addView(topTheme, topThemeLp);

        content = new FrameLayout(this);
        if (landscapeLayout) {
            sideNav = buildSideNav();
            LinearLayout shell = Theme.row(this);
            shell.addView(sideNav, new LinearLayout.LayoutParams(
                    Theme.dp(this, sideNavCollapsed ? 64 : 210), ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout mainColumn = Theme.column(this);
            mainColumn.addView(bar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            mainColumn.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            shell.addView(mainColumn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            root.addView(shell, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            sideNav = null;
            root.addView(bar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        screenRoot.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(screenRoot);
        showRegister();
        refreshAll();
        checkForUpdates();
    }

    private void refreshTop() {
        if (repo == null || shop == null) return;
        topEyebrow.setText(shop.name.toUpperCase(Locale.US));
        refreshTopNote();
        DayStats stats = repo.getDayStats(shop.id);
        topStats.setText(Totals.money(stats.revenue, shop.currencySymbol) + "\n" + stats.bills + " bills");
        if (topPendingBadge != null) {
            if (stats.pendingCount > 0) {
                topPendingBadge.setText(stats.pendingCount > 99 ? "99+" : String.valueOf(stats.pendingCount));
                topPendingBadge.setVisibility(View.VISIBLE);
            } else {
                topPendingBadge.setVisibility(View.GONE);
            }
        }
        updateSyncBadge();
    }

    /** Show the green sync check on the top bar when the last sync succeeded. */
    private void updateSyncBadge() {
        if (topSync == null) return;
        SyncStatus.refresh(this);
        boolean ok = SyncStatus.hasSuccess() && user != null && user.isAdmin();
        topSync.setVisibility(ok ? View.VISIBLE : View.GONE);
        if (ok) {
            String description = "Online sync OK — " + SyncStatus.label();
            String message = SyncStatus.message();
            if (message != null && message.length() > 0) description += ". " + message;
            topSync.setContentDescription(description);
        }
    }

    private void refreshTopNote() {
        if (topNote == null) return;
        String note = activeOrderNote == null ? "" : activeOrderNote.trim();
        topNote.setText(note);
        topNote.setVisibility(note.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void checkForUpdates() {
        if (updateChecked) return;
        updateChecked = true;
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection connection = null;
                try {
                    URL url = new URL("https://api.github.com/repos/powerplayx/PowerPOS-mobile/releases/latest");
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(8000);
                    connection.setRequestProperty("Accept", "application/vnd.github+json");
                    connection.setRequestProperty("User-Agent", "PowerPOS-mobile");
                    if (connection.getResponseCode() != 200) return;
                    StringBuilder json = new StringBuilder();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
                    try {
                        String line;
                        while ((line = reader.readLine()) != null) json.append(line);
                    } finally {
                        reader.close();
                    }
                    JSONObject release = new JSONObject(json.toString());
                    final String tag = release.optString("tag_name", "").trim();
                    String latest = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
                    String current = currentVersionName();
                    if (latest.length() == 0 || compareVersions(latest, current) <= 0) return;
                    String download = release.optString("html_url", "https://github.com/powerplayx/PowerPOS-mobile/releases/latest");
                    JSONArray assets = release.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.optJSONObject(i);
                            if (asset == null) continue;
                            String name = asset.optString("name", "");
                            if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                                download = asset.optString("browser_download_url", download);
                                break;
                            }
                        }
                    }
                    String notes = release.optString("body", "").trim();
                    if (notes.length() > 600) notes = notes.substring(0, 600) + "…";
                    final String version = latest;
                    final String downloadUrl = download;
                    final String message = notes.length() == 0
                            ? "Version " + version + " is available on GitHub."
                            : "Version " + version + " is available on GitHub.\n\n" + notes;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (isFinishing() || isDestroyed() || user == null) return;
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("PowerPOS update available")
                                    .setMessage(message)
                                    .setNegativeButton("Later", null)
                                    .setPositiveButton("Download", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface dialog, int which) {
                                            try {
                                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)));
                                            } catch (Exception ex) {
                                                Ui.toast(MainActivity.this, "Open this release on GitHub: " + downloadUrl);
                                            }
                                        }
                                    }).show();
                        }
                    });
                } catch (Exception ignored) {
                    // Offline or GitHub unavailable: keep the register usable.
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
        }).start();
    }

    private String currentVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ex) {
            return "0";
        }
    }

    private static int compareVersions(String left, String right) {
        int[] a = versionParts(left);
        int[] b = versionParts(right);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] < b[i] ? -1 : 1;
        }
        return 0;
    }

    private static int[] versionParts(String value) {
        int[] parts = new int[] { 0, 0, 0 };
        if (value == null) return parts;
        String clean = value.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) clean = clean.substring(1);
        String[] pieces = clean.split("\\.");
        for (int i = 0; i < parts.length && i < pieces.length; i++) {
            StringBuilder digits = new StringBuilder();
            for (int j = 0; j < pieces[i].length(); j++) {
                char c = pieces[i].charAt(j);
                if (c < '0' || c > '9') break;
                digits.append(c);
            }
            try { parts[i] = digits.length() == 0 ? 0 : Integer.parseInt(digits.toString()); }
            catch (Exception ignored) { parts[i] = 0; }
        }
        return parts;
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private LinearLayout buildSideNav() {
        sideNavLabels.clear();
        LinearLayout panel = Theme.column(this);
        panel.setBackgroundColor(Theme.NAVY);
        panel.setPadding(Theme.dp(this, 7), Theme.dp(this, 8), Theme.dp(this, 7), Theme.dp(this, 8));

        LinearLayout head = Theme.row(this);
        head.setPadding(Theme.dp(this, 4), Theme.dp(this, 4), Theme.dp(this, 2), Theme.dp(this, 12));
        sideNavBrand = Theme.text(this, "PowerPOS", 13f, Color.WHITE, true);
        sideNavBrand.setSingleLine(true);
        sideNavBrand.setVisibility(sideNavCollapsed ? View.GONE : View.VISIBLE);
        sideNavLabels.add(sideNavBrand);
        head.addView(sideNavBrand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sideNavCollapse = Theme.text(this, sideNavCollapsed ? "\u00BB" : "\u00AB", 19f, Color.WHITE, false);
        sideNavCollapse.setGravity(Gravity.CENTER);
        sideNavCollapse.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setSideNavCollapsed(!sideNavCollapsed); }
        });
        head.addView(sideNavCollapse, new LinearLayout.LayoutParams(Theme.dp(this, 32), Theme.dp(this, 34)));
        panel.addView(head);

        addSideNavItem(panel, "\u2302", "Register", true, -1, new Runnable() {
            @Override public void run() { showRegister(); }
        });
        addSideNavItem(panel, "\u21E7", "Import photos", false, -1, new Runnable() {
            @Override public void run() { openImport(); }
        });
        addSideNavItem(panel, "\u25A4", "Sales", false, -1, new Runnable() {
            @Override public void run() { openSales(); }
        });
        addSideNavItem(panel, "\u25A6", "Products", false, -1, new Runnable() {
            @Override public void run() { openProducts(); }
        });
        addSideNavItem(panel, "\u25C8", "Categories", false, -1, new Runnable() {
            @Override public void run() { openCategories(); }
        });
        addSideNavItem(panel, "\u25A5", "Reports", false, -1, new Runnable() {
            @Override public void run() { openReports(); }
        });
        int pending = repo.getDayStats(shop.id).pendingCount;
        addSideNavItem(panel, "\u23F3", "Pending bills", false, pending, new Runnable() {
            @Override public void run() { openPending(); }
        });
        if (user != null && user.canManage()) {
            addSideNavItem(panel, "L", "Order log", false, -1, new Runnable() {
                @Override public void run() { OrderLogDialog.show(MainActivity.this, repo, shop, user); }
            });
        }
        if (user != null && user.isAdmin()) {
            addSideNavItem(panel, "\u21BB", "Upgrade", false, -1, new Runnable() {
                @Override public void run() { openUpgrade(true); }
            });
        }
        addSideNavItem(panel, "\u2699", "Shop settings", false, -1, new Runnable() {
            @Override public void run() { openSettings(); }
        });

        View spacer = new View(this);
        panel.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        addSideNavItem(panel, "\u23FB", "Sign out", false, -1, new Runnable() {
            @Override public void run() { logout(); }
        });
        return panel;
    }

    private void addSideNavItem(LinearLayout panel, String icon, String label, boolean active,
                                int badge, final Runnable action) {
        LinearLayout row = Theme.row(this);
        row.setPadding(Theme.dp(this, 6), Theme.dp(this, 9), Theme.dp(this, 6), Theme.dp(this, 9));
        row.setBackground(active ? Theme.background(Color.argb(36, 255, 90, 42), 10, this)
                : Theme.background(Color.TRANSPARENT, 10, this));

        TextView iconView = Theme.text(this, icon, 13f, active ? Theme.BRAND : Color.rgb(150, 172, 188), false);
        iconView.setGravity(Gravity.CENTER);
        row.addView(iconView, new LinearLayout.LayoutParams(Theme.dp(this, 28), Theme.dp(this, 30)));

        TextView text = Theme.text(this, label, 10.5f, active ? Color.WHITE : Color.rgb(196, 210, 220), active);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.setVisibility(sideNavCollapsed ? View.GONE : View.VISIBLE);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sideNavLabels.add(text);

        if (badge > 0) {
            TextView badgeView = Theme.text(this, badge > 99 ? "99+" : String.valueOf(badge), 8f, Color.WHITE, true);
            badgeView.setGravity(Gravity.CENTER);
            badgeView.setBackground(Theme.background(Theme.BRAND, 9, this));
            row.addView(badgeView, new LinearLayout.LayoutParams(Theme.dp(this, 22), Theme.dp(this, 20)));
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        panel.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void setSideNavCollapsed(boolean collapsed) {
        sideNavCollapsed = collapsed;
        if (sideNav == null) return;
        ViewGroup.LayoutParams lp = sideNav.getLayoutParams();
        if (lp != null) {
            lp.width = Theme.dp(this, collapsed ? 64 : 210);
            sideNav.setLayoutParams(lp);
        }
        for (TextView label : sideNavLabels) {
            label.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        }
        if (sideNavCollapse != null) sideNavCollapse.setText(collapsed ? "\u00BB" : "\u00AB");
        if (grid != null) {
            grid.setNumColumns(gridColumns());
            grid.requestLayout();
        }
    }

    private void toggleSideNav() {
        setSideNavCollapsed(!sideNavCollapsed);
    }

    private void showRegister() {
        if (content == null) return;
        content.removeAllViews();
        if (registerView == null) registerView = buildRegister();
        content.addView(registerView);
        applyFilter();
        updateCartBar();
    }

    private int gridColumns() {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        if (landscapeLayout && sideNav != null && !sideNavCollapsed) widthDp -= 210;
        if (landscapeWide) widthDp -= 300;
        if (widthDp >= 900) return 4;
        if (widthDp >= 600) return 3;
        return 2;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean nowLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (nowLandscape != landscapeLayout) {
            landscapeLayout = nowLandscape;
            if (user == null) return;
            registerView = null;
            showMain();
            return;
        }
        if (grid != null) {
            grid.setNumColumns(gridColumns());
            grid.requestLayout();
        }
    }

    private View buildRegister() {
        LinearLayout root = Theme.column(this);
        root.setBackgroundColor(Theme.BG);

        search = Ui.input(this, "Search or scan a barcode...");
        search.setTextSize(12f);
        search.setSingleLine(true);
        search.setBackground(Theme.background(Theme.SURFACE, 12, this));
        search.setPadding(Theme.dp(this, 14), Theme.dp(this, 10), Theme.dp(this, 14), Theme.dp(this, 10));
        LinearLayout searchRow = Theme.row(this);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, Theme.dp(this, 48), 1f));
        TextView scan = Theme.softButton(this, "\uD83D\uDCF7");
        scan.setTextSize(18f);
        scan.setContentDescription("Scan barcode or QR code");
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openScanner(); }
        });
        LinearLayout.LayoutParams scanLp = new LinearLayout.LayoutParams(
                Theme.dp(this, 48), Theme.dp(this, 48));
        scanLp.leftMargin = Theme.dp(this, 8);
        searchRow.addView(scan, scanLp);
        LinearLayout.LayoutParams searchRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 48));
        searchRowLp.setMargins(Theme.dp(this, 12), Theme.dp(this, 10), Theme.dp(this, 12), Theme.dp(this, 4));
        root.addView(searchRow, searchRowLp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.US);
                applyFilter();
            }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    addByBarcode(v.getText().toString());
                    return true;
                }
                return false;
            }
        });

        LinearLayout priceRow = Theme.row(this);
        priceRow.setPadding(Theme.dp(this, 12), 0, Theme.dp(this, 12), 0);
        tierButton = Theme.softButton(this, "Selling at Price " + (user == null ? 1 : user.priceTier));
        tierButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseTier(); }
        });
        priceRow.addView(tierButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Theme.dp(this, 32)));
        root.addView(priceRow);
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipsRow = Theme.row(this);
        chipsRow.setPadding(Theme.dp(this, 12), Theme.dp(this, 2), Theme.dp(this, 12), Theme.dp(this, 4));
        chipScroll.addView(chipsRow);
        root.addView(chipScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 42)));

        FrameLayout gridWrap = new FrameLayout(this);
        grid = new GridView(this);
        grid.setNumColumns(gridColumns());
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(Theme.dp(this, 2));
        grid.setVerticalSpacing(Theme.dp(this, 2));
        grid.setPadding(Theme.dp(this, 8), Theme.dp(this, 2), Theme.dp(this, 8), Theme.dp(this, 8));
        grid.setClipToPadding(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        adapter = new ProductAdapter(this, gridColumns(), new ProductAdapter.Listener() {
            @Override public void onAdd(Product product) { addProduct(product); }
            @Override public void onOpen(Product product) { addProduct(product); }
            @Override public void onEdit(Product product) { editProduct(product); }
        }, user != null && user.canManage());
        adapter.setTier(user == null ? 1 : user.priceTier);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < adapter.getCount()) addProduct((Product) adapter.getItem(position));
            }
        });
        TextView empty = Theme.text(this, "No products match this filter.", 12f, Theme.MUTED, false);
        empty.setGravity(Gravity.CENTER);
        grid.setEmptyView(empty);
        gridWrap.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gridWrap.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(gridWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (landscapeWide) {
            cartBar = null;
            LinearLayout shell = Theme.row(this);
            shell.addView(root, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            shell.addView(buildLandscapeCartPanel(), new LinearLayout.LayoutParams(
                    Theme.dp(this, 300), ViewGroup.LayoutParams.MATCH_PARENT));
            return shell;
        }

        cartBar = Theme.row(this);
        cartBar.setBackgroundColor(Theme.SURFACE);
        cartBar.setElevation(Theme.dp(this, 8));
        cartBar.setPadding(Theme.dp(this, 14), Theme.dp(this, 9), Theme.dp(this, 14), Theme.dp(this, 9));
        LinearLayout cartInfo = Theme.column(this);
        cartItems = Theme.text(this, "0 items", 9f, Theme.MUTED, false);
        cartTotal = Theme.text(this, "\u0E3F0.00", 16f, Theme.INK, true);
        cartTotal.setVisibility(View.GONE);
        cartInfo.addView(cartItems);
        cartBar.addView(cartInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cartViewButton = Theme.primaryButton(this, "\uD83D\uDED2  \u0E3F0.00");
        cartViewButton.setTextSize(12f);
        cartViewButton.setSingleLine(true);
        cartViewButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cartViewButton.setContentDescription("View order");
        cartViewButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openCart(); }
        });
        cartBar.addView(cartViewButton, new LinearLayout.LayoutParams(Theme.dp(this, 164), Theme.dp(this, 44)));
        root.addView(cartBar);
        return root;
    }

    private View buildLandscapeCartPanel() {
        LinearLayout panel = Theme.column(this);
        panel.setBackgroundColor(Theme.SURFACE);
        panel.setElevation(Theme.dp(this, 3));
        panel.setPadding(Theme.dp(this, 12), Theme.dp(this, 10), Theme.dp(this, 12), Theme.dp(this, 10));

        LinearLayout header = Theme.row(this);
        TextView title = Theme.text(this, "Current order", 14f, Theme.INK, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView viewAll = Theme.text(this, "View", 9f, Theme.BRAND, true);
        viewAll.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openCart(); }
        });
        header.addView(viewAll, new LinearLayout.LayoutParams(Theme.dp(this, 42), Theme.dp(this, 30)));
        panel.addView(header);

        landscapeCartCount = Theme.text(this, "No items yet", 8.5f, Theme.MUTED, false);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        countLp.topMargin = Theme.dp(this, 2);
        panel.addView(landscapeCartCount, countLp);

        landscapeCartList = Theme.column(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(landscapeCartList);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = Theme.dp(this, 6);
        panel.addView(scroll, scrollLp);

        landscapeCartTotal = Theme.text(this, Totals.money(0, shop == null ? "\u0E3F" : shop.currencySymbol),
                21f, Theme.INK, true);
        landscapeCartTotal.setGravity(Gravity.RIGHT);
        LinearLayout totalRow = Theme.row(this);
        TextView totalLabel = Theme.text(this, "Total", 11f, Theme.MUTED, true);
        totalRow.addView(totalLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalRow.addView(landscapeCartTotal);
        LinearLayout.LayoutParams totalLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totalLp.topMargin = Theme.dp(this, 8);
        panel.addView(totalRow, totalLp);

        LinearLayout buttons = Theme.row(this);
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Theme.dp(this, 44));
        buttonLp.topMargin = Theme.dp(this, 8);
        TextView hold = Theme.infoButton(this, "Hold");
        hold.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (cart.isEmpty()) { Ui.toast(MainActivity.this, "Add at least one product first."); return; }
                holdBill(new ArrayList<CartLine>(cart), cartDiscount);
            }
        });
        TextView charge = Theme.primaryButton(this, "Charge");
        landscapeChargeBtn = charge;
        charge.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (cart.isEmpty()) { Ui.toast(MainActivity.this, "Add at least one product first."); return; }
                checkout(new ArrayList<CartLine>(cart), cartDiscount);
            }
        });
        LinearLayout.LayoutParams holdLp = new LinearLayout.LayoutParams(0, Theme.dp(this, 44), 0.85f);
        holdLp.rightMargin = Theme.dp(this, 7);
        buttons.addView(hold, holdLp);
        buttons.addView(charge, new LinearLayout.LayoutParams(0, Theme.dp(this, 44), 1.35f));
        panel.addView(buttons, buttonLp);

        refreshLandscapeCart();
        return panel;
    }

    private void refreshLandscapeCart() {
        if (landscapeCartList == null) return;
        landscapeCartList.removeAllViews();
        int count = 0;
        for (CartLine line : cart) count += (int) Math.ceil(line.qty);
        if (landscapeCartCount != null) {
            landscapeCartCount.setText(count == 0
                    ? "No items yet"
                    : cart.size() + " line" + (cart.size() == 1 ? "" : "s") + "  |  " + count + " item" + (count == 1 ? "" : "s"));
        }
        if (cart.isEmpty()) {
            TextView empty = Theme.text(this, "Your order is empty.\nTap a product to add it.", 10f, Theme.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Theme.dp(this, 24), 0, 0);
            landscapeCartList.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            for (final CartLine line : cart) {
                LinearLayout row = Theme.row(this);
                row.setPadding(0, Theme.dp(this, 6), 0, Theme.dp(this, 6));

                LinearLayout info = Theme.column(this);
                TextView name = Theme.text(this, line.product.description, 10.5f, Theme.INK, true);
                name.setMaxLines(2);
                info.addView(name);
                TextView detail = Theme.text(this,
                        Totals.quantityWithUnit(line.qty, line.product.unit) + " x "
                                + Totals.money(line.product.priceForTier(user.priceTier), shop.currencySymbol),
                        8f, Theme.MUTED, false);
                info.addView(detail);
                String ordered = OrderGroups.dateTimeLabel(line.orderedAt);
                if (ordered.length() > 0) {
                    info.addView(Theme.text(this, ordered, 7.5f, Theme.MUTED, false));
                }
                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView qty = Theme.text(this, Totals.quantity(line.qty), 10f,
                        line.locked ? Theme.MUTED : Theme.BRAND, true);
                qty.setGravity(Gravity.CENTER);
                if (!line.locked) {
                    qty.setBackground(Theme.background(Theme.SURFACE_SOFT, 8, this));
                    qty.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            CartQuantityDialog.show(MainActivity.this, line.product.description, line.qty,
                                    line.product.unit, line.product.qty, shop.allowNegativeStock,
                                    new CartQuantityDialog.Callback() {
                                        @Override public void onQuantity(double quantity) {
                                            line.qty = quantity;
                                            updateCartBar();
                                        }
                                    });
                        }
                    });
                }
                row.addView(qty, new LinearLayout.LayoutParams(Theme.dp(this, 42), Theme.dp(this, 32)));

                TextView total = Theme.text(this,
                        Totals.money(line.lineTotal(user.priceTier), shop.currencySymbol), 9.5f, Theme.INK, true);
                row.addView(total, new LinearLayout.LayoutParams(Theme.dp(this, 62), ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView remove = Theme.text(this, "\u00D7", 14f, Theme.MUTED, false);
                remove.setGravity(Gravity.CENTER);
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { repo.logOrderEvent(shop.id, user.id, line, "item_removed"); }
                        catch (Exception ex) { Ui.toast(MainActivity.this, "Could not write delete log"); return; }
                        cart.remove(line);
                        updateCartBar();
                    }
                });
                row.addView(remove, new LinearLayout.LayoutParams(Theme.dp(this, 26), Theme.dp(this, 34)));
                landscapeCartList.addView(row);
                landscapeCartList.addView(Theme.divider(this, Theme.LINE));
            }
        }

        OrderTotals totals = Totals.compute(
                Totals.subtotal(cart, user == null ? 1 : user.priceTier),
                Math.min(cartDiscount, Totals.subtotal(cart, user == null ? 1 : user.priceTier)),
                shop.serviceChargePercent, shop.vatPercent);
        if (landscapeCartTotal != null) {
            landscapeCartTotal.setText(Totals.money(totals.total, shop.currencySymbol));
        }
        if (landscapeChargeBtn != null) {
            landscapeChargeBtn.setText("Charge " + Totals.money(totals.total, shop.currencySymbol));
        }
    }

    private void chooseTier() {
        final String[] labels = { "Price 1", "Price 2", "Price 3" };
        new AlertDialog.Builder(this)
                .setTitle("Selling price")
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        user.priceTier = which + 1;
                        if (tierButton != null) tierButton.setText("Selling at Price " + user.priceTier);
                        if (adapter != null) adapter.setTier(user.priceTier);
                        updateCartBar();
                    }
                }).show();
    }
    private void addByBarcode(String value) {
        String code = value == null ? "" : value.trim();
        if (code.length() == 0) return;
        for (Product product : products) {
            if (product.barcode.equalsIgnoreCase(code)) {
                addProduct(product);
                search.setText("");
                return;
            }
        }
        Ui.toast(this, "No product with barcode " + code);
    }

    private void editProduct(Product product) {
        if (user == null || !user.canManage()) {
            Ui.toast(this, "Only an Administrator or Manager can edit products.");
            return;
        }
        if (repo == null || shop == null || product == null) return;
        ProductEditDialog.show(this, repo, shop, user, product, new Runnable() {
            @Override public void run() {
                refreshAll();
            }
        });
    }

    private void openScanner() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.CAMERA }, REQ_CAMERA_PERMISSION);
            return;
        }
        startActivityForResult(new Intent(this, ScanActivity.class), REQ_SCAN);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_CAMERA_PERMISSION) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startActivityForResult(new Intent(this, ScanActivity.class), REQ_SCAN);
        } else {
            Ui.toast(this, "Camera permission is needed to scan barcodes.");
        }
    }

    private void refreshAll() {
        if (repo == null || shop == null) return;
        products.clear();
        products.addAll(repo.getProducts(shop.id));
        categories.clear();
        categories.addAll(repo.getCategories(shop.id));
        if (adapter != null) {
            adapter.setTier(user == null ? 1 : user.priceTier);
            adapter.setProducts(products);
        }
        rebuildChips();
        applyFilter();
        updateCartBar();
        refreshTop();
        if (drawer != null) {
            // Drawer is rebuilt next time it opens; close it if data changed.
        }
    }

    private void rebuildChips() {
        if (chipsRow == null) return;
        chipsRow.removeAllViews();
        int uncategorised = 0;
        for (Product product : products) if (product.categoryId == null) uncategorised++;
        addChip("All items", products.size(), 0);
        for (Category category : categories) {
            if (category.productCount <= 0) continue;
            addChip(category.name, category.productCount, category.id);
        }
        if (uncategorised > 0) addChip("Uncategorised", uncategorised, -1);
    }

    private void addChip(String label, int count, final long filter) {
        boolean active = categoryFilter == filter;
        TextView chip = Theme.chip(this, label + "  " + count, active);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Theme.dp(this, 34));
        lp.rightMargin = Theme.dp(this, 6);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                categoryFilter = filter;
                rebuildChips();
                applyFilter();
            }
        });
        chipsRow.addView(chip);
    }

    private void applyFilter() {
        if (adapter == null) return;
        List<Product> filtered = new ArrayList<Product>();
        for (Product product : products) {
            boolean categoryMatch = categoryFilter == 0
                    || (categoryFilter == -1 && product.categoryId == null)
                    || (categoryFilter > 0 && product.categoryId != null && product.categoryId == categoryFilter);
            if (!categoryMatch) continue;
            if (query.length() > 0) {
                String text = product.description.toLowerCase(Locale.US) + " " + product.barcode.toLowerCase(Locale.US);
                if (!text.contains(query)) continue;
            }
            filtered.add(product);
        }
        adapter.setProducts(filtered);
    }

    private void addProduct(Product product) {
        if (product == null) return;
        Shop current = shop;
        if (current != null && !current.allowNegativeStock && product.qty <= 0) {
            Ui.toast(this, product.description + " is out of stock.");
            return;
        }
        CartLine existing = null;
        for (CartLine line : cart) {
            if (line.product.id == product.id && !line.locked) { existing = line; break; }
        }
        if (existing == null) cart.add(new CartLine(product, 1));
        else existing.qty = Totals.round3(existing.qty + 1);
        lastAddedProductId = product.id;
        if (activeOrderNote.trim().length() == 0 && repo != null && shop != null) {
            activeOrderNote = "Bill #" + repo.nextBillNumber(shop.id);
        }
        updateCartBar();
        refreshTopNote();
        flashCartBar();
    }

    private void flashCartBar() {
        if (cartBar == null) return;
        final GradientDrawable background = new GradientDrawable();
        background.setColor(Theme.SURFACE);
        cartBar.setBackground(background);
        ValueAnimator animator = ValueAnimator.ofArgb(Theme.SURFACE, Color.rgb(255, 231, 221), Theme.SURFACE);
        animator.setDuration(240);
        animator.setRepeatCount(1);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                background.setColor((Integer) animation.getAnimatedValue());
            }
        });
        animator.start();
    }
    private void updateCartBar() {
        if (cart.isEmpty()) {
            activeOrderNote = "";
            refreshTopNote();
        }
        int count = 0;
        double total = 0;
        int tier = user == null ? 1 : user.priceTier;
        for (CartLine line : cart) {
            count += (int) Math.ceil(line.qty);
            total += line.lineTotal(tier);
        }
        if (cartItems != null && cartTotal != null) {
            cartItems.setText(count + " item" + (count == 1 ? "" : "s"));
            cartTotal.setText(Totals.money(Totals.round2(total), shop == null ? "\u0E3F" : shop.currencySymbol));
        }
        if (cartViewButton != null) {
            cartViewButton.setText("\uD83D\uDED2  "
                    + Totals.money(Totals.round2(total), shop == null ? "\u0E3F" : shop.currencySymbol));
        }
        refreshLandscapeCart();
    }

    private void openCart() {
        if (cart.isEmpty()) {
            Ui.toast(this, "Add at least one product first.");
            return;
        }
        final long highlight = lastAddedProductId;
        lastAddedProductId = 0;
        CartDialog.show(this, repo, shop, user, cart, cartDiscount, highlight, new CartDialog.Callback() {
            @Override public void onHold(List<CartLine> lines, double discount) {
                cartDiscount = discount;
                holdBill(lines, discount);
            }
            @Override public void onCheckout(List<CartLine> lines, double discount) {
                cartDiscount = discount;
                checkout(lines, discount);
            }
            @Override public void onChanged() { updateCartBar(); }
        });
    }

    private void holdBill(final List<CartLine> lines, final double discount) {
        int count = 0;
        double subtotal = 0;
        int tier = user.priceTier;
        for (CartLine line : lines) { count += (int) Math.ceil(line.qty); subtotal += line.lineTotal(tier); }
        final double heldTotal = Totals.round2(subtotal - Math.min(discount, subtotal));
        HoldDialog.show(this, count, heldTotal, shop.currencySymbol, activeOrderNote, new HoldDialog.Callback() {
            @Override public void onHold(String note) {
                try {
                    repo.holdBill(shop.id, user.id, user.priceTier, lines, discount, note);
                    cart.clear();
                    cartDiscount = 0;
                    activeOrderNote = "";
                    updateCartBar();
                    refreshAll();
                    Ui.toast(MainActivity.this, "Bill held" + (note.length() == 0 ? "" : "   |   " + note));
                } catch (Exception ex) {
                    Ui.toast(MainActivity.this, ex.getMessage());
                }
            }
        });
    }

    private void checkout(final List<CartLine> lines, final double discount) {
        double subtotal = Totals.subtotal(lines, user.priceTier);
        OrderTotals totals = Totals.compute(subtotal, discount, shop.serviceChargePercent, shop.vatPercent);
        CheckoutDialog.show(this, repo, shop, user, lines, discount, totals.total, shop.currencySymbol, new CheckoutDialog.Callback() {
            @Override public void onSale(SaleResult sale) {
                cart.clear();
                cartDiscount = 0;
                activeOrderNote = "";
                updateCartBar();
                refreshAll();
                ReceiptDialog.show(MainActivity.this, sale);
            }
        });
    }

    private void openPending() {
        PendingDialog.show(this, repo, shop, user, new PendingDialog.Callback() {
            @Override public void onResume(PendingBill bill) {
                try {
                    PendingBill taken = repo.takePending(shop.id, bill.id);
                    cart.clear();
                    for (PendingItem item : taken.items) {
                        Product product = repo.getProduct(item.productId);
                        if (product != null && item.qty > 0) {
                            CartLine line = new CartLine(product, item.qty);
                            line.locked = true;
                            if (item.orderedAt > 0) line.orderedAt = item.orderedAt;
                            if (shop.separateOrder) {
                                cart.add(line);
                            } else {
                                CartLine existing = null;
                                for (CartLine current : cart) if (current.product.id == product.id) { existing = current; break; }
                                if (existing == null) cart.add(line);
                                else { existing.qty = Totals.round3(existing.qty + item.qty); existing.locked = true; }
                            }
                        }
                    }
                    cartDiscount = taken.discount;
                    activeOrderNote = taken.note == null ? "" : taken.note.trim();
                    if (activeOrderNote.length() == 0) activeOrderNote = "Bill #" + repo.nextBillNumber(shop.id);
                    updateCartBar();
                    refreshAll();
                    openCart();
                } catch (Exception ex) {
                    Ui.toast(MainActivity.this, ex.getMessage());
                }
            }
            @Override public void onChanged() { refreshAll(); }
        });
    }

    private void openSales() { SalesDialog.show(this, repo, shop, user); }

    private void openProducts() {
        if (user == null || !user.canManage()) {
            Ui.toast(this, "Only an Administrator or Manager can manage products.");
            return;
        }
        ProductManagerDialog.show(this, repo, shop, user, new Runnable() {
            @Override public void run() { refreshAll(); }
        });
    }

    private void openCategories() {
        if (user == null || !user.canManage()) {
            Ui.toast(this, "Only an Administrator or Manager can manage categories.");
            return;
        }
        CategoryManagerDialog.show(this, repo, shop, user, new Runnable() {
            @Override public void run() { refreshAll(); }
        });
    }

    private void openReports() {
        ReportsDialog.show(this, repo, shop);
    }

    private void openImport() {
        activeImport = new ImportDialog(this, repo, shop, user, new Runnable() {
            @Override public void run() { refreshAll(); }
        });
        activeImport.show();
    }

    private void openSettings() {
        SettingsDialog.show(this, repo, shop, new Runnable() {
            @Override public void run() {
                shop = repo.getShop();
                refreshAll();
            }
        });
    }

    private void openUpgrade(boolean closeOpenDrawer) {
        if (closeOpenDrawer) closeDrawer();
        if (user == null || !user.isAdmin()) {
            Ui.toast(this, "Only an Administrator can sync to the online database.");
            return;
        }
        SyncDialog.show(this, repo, shop, user, new Runnable() {
            @Override public void run() {
                updateSyncBadge();
                refreshTop();
            }
        });
    }

    // ---------------------------------------------------------------- drawer ---

    private void openDrawer() {
        if (drawer != null) return;
        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.argb(120, 0, 0, 0));
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(); }
        });
        final LinearLayout panel = Theme.column(this);
        panel.setBackgroundColor(Theme.NAVY);
        panel.setPadding(Theme.dp(this, 16), Theme.dp(this, 22), Theme.dp(this, 16), Theme.dp(this, 16));
        int width = Theme.dp(this, 292);
        panel.setTranslationX(-width);

        LinearLayout brand = Theme.row(this);
        Theme.LogoView logo = new Theme.LogoView(this);
        brand.addView(logo, new LinearLayout.LayoutParams(Theme.dp(this, 34), Theme.dp(this, 34)));
        LinearLayout brandText = Theme.column(this);
        TextView name = Theme.text(this, "PowerPOS", 15f, Color.WHITE, true);
        TextView tag = Theme.text(this, "mobile", 8f, Color.WHITE, true);
        tag.setBackground(Theme.background(Theme.BRAND, 8, this));
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(Theme.dp(this, 6), Theme.dp(this, 1), Theme.dp(this, 6), Theme.dp(this, 1));
        brandText.addView(name);
        brandText.addView(tag, new LinearLayout.LayoutParams(Theme.dp(this, 46), Theme.dp(this, 16)));
        LinearLayout.LayoutParams brandTextLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        brandTextLp.leftMargin = Theme.dp(this, 8);
        brand.addView(brandText, brandTextLp);
        panel.addView(brand);

        TextView workspace = Theme.text(this, "WORKSPACE", 8f, Color.rgb(120, 140, 156), true);
        LinearLayout.LayoutParams workspaceLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        workspaceLp.topMargin = Theme.dp(this, 32);
        workspaceLp.bottomMargin = Theme.dp(this, 8);
        panel.addView(workspace, workspaceLp);

        final DayStats stats = repo.getDayStats(shop.id);
        addNav(panel, "R", "Register", true, -1, new Runnable() {
            @Override public void run() { closeDrawer(); showRegister(); }
        });
        addNav(panel, "\u21E7", "Import photos", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openImport(); }
        });
        addNav(panel, "S", "Sales", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openSales(); }
        });
        addNav(panel, "P", "Products", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openProducts(); }
        });
        addNav(panel, "C", "Categories", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openCategories(); }
        });
        addNav(panel, "R", "Reports", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openReports(); }
        });
        addNav(panel, "P", "Pending bills", false, stats.pendingCount, new Runnable() {
            @Override public void run() { closeDrawer(); openPending(); }
        });
        if (user != null && user.canManage()) {
            addNav(panel, "L", "Order log", false, -1, new Runnable() {
                @Override public void run() { closeDrawer(); OrderLogDialog.show(MainActivity.this, repo, shop, user); }
            });
        }
        if (user != null && user.isAdmin()) {
            addNav(panel, "\u21BB", "Upgrade", false, -1, new Runnable() {
                @Override public void run() { closeDrawer(); openUpgrade(false); }
            });
        }
        addNav(panel, "\u2699", "Shop settings", false, -1, new Runnable() {
            @Override public void run() { closeDrawer(); openSettings(); }
        });

        View spacer = new View(this);
        panel.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        TextView logout = Theme.text(this, "\u23FB   Sign out", 11f, Color.rgb(190, 204, 216), false);
        logout.setPadding(Theme.dp(this, 10), Theme.dp(this, 12), 0, Theme.dp(this, 8));
        logout.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { logout(); }
        });
        panel.addView(logout);
        if (user != null) {
            TextView who = Theme.text(this, user.fullName + "   |   " + user.roleLabel(), 8.5f,
                    Color.rgb(130, 151, 166), false);
            who.setPadding(Theme.dp(this, 10), 0, 0, 0);
            panel.addView(who);
        }

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT);
        overlay.addView(panel, panelLp);
        screenRoot.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawer = overlay;
        panel.animate().translationX(0).setDuration(220).start();
    }

    private void addNav(LinearLayout panel, String icon, String label, boolean active, int badge, final Runnable action) {
        LinearLayout row = Theme.row(this);
        row.setPadding(Theme.dp(this, 10), Theme.dp(this, 11), Theme.dp(this, 10), Theme.dp(this, 11));
        row.setBackground(active ? Theme.background(Color.argb(36, 255, 90, 42), 10, this)
                : Theme.background(Color.TRANSPARENT, 10, this));
        TextView iconView = Theme.text(this, icon, 14f, active ? Theme.BRAND : Color.rgb(150, 172, 188), false);
        iconView.setGravity(Gravity.CENTER);
        row.addView(iconView, new LinearLayout.LayoutParams(Theme.dp(this, 30), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView text = Theme.text(this, label, 11f, active ? Color.WHITE : Color.rgb(196, 210, 220), active);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (badge > 0) {
            TextView badgeView = Theme.text(this, String.valueOf(badge), 8f, Color.WHITE, true);
            badgeView.setGravity(Gravity.CENTER);
            badgeView.setBackground(Theme.background(Theme.BRAND, 10, this));
            badgeView.setPadding(Theme.dp(this, 7), Theme.dp(this, 2), Theme.dp(this, 7), Theme.dp(this, 2));
            row.addView(badgeView);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Theme.dp(this, 4);
        panel.addView(row, lp);
    }

    private void closeDrawer() {
        if (drawer == null) return;
        View current = drawer;
        drawer = null;
        if (screenRoot != null) screenRoot.removeView(current);
    }

    private void logout() {
        closeDrawer();
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply();
        user = null;
        cart.clear();
        cartDiscount = 0;
        activeOrderNote = "";
        showLogin();
    }

    // --------------------------------------------------------------- pickers ---

    void pickShopLogo(LogoConsumer consumer) {
        pendingLogo = consumer;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQ_LOGO);
    }

    void pickProductImage(ProductImageConsumer consumer) {
        pendingProductImage = consumer;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQ_PRODUCT_IMAGE);
    }

    void pickImages(ImportDialog dialog) {
        activeImport = dialog;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_IMAGES);
    }

    void pickFolder(ImportDialog dialog) {
        activeImport = dialog;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_FOLDER);
    }

    void pickSyncSettings(SyncFileConsumer consumer) {
        pendingSyncFile = consumer;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQ_SYNC_SETTINGS_OPEN);
    }

    void createSyncDocument(String filename, String mime, SyncFileConsumer consumer) {
        pendingSyncFile = consumer;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime == null || mime.length() == 0 ? "application/octet-stream" : mime);
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        startActivityForResult(intent, REQ_SYNC_DOCUMENT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SCAN) {
            if (resultCode == RESULT_OK && data != null) {
                String code = data.getStringExtra(ScanActivity.EXTRA_BARCODE);
                if (code != null && code.trim().length() > 0) {
                    search.setText(code.trim());
                    addByBarcode(code);
                }
            }
            return;
        }
        if (requestCode == REQ_LOGO) {
            LogoConsumer consumer = pendingLogo;
            pendingLogo = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && consumer != null) {
                consumer.accept(data.getData());
            }
            return;
        }
        if (requestCode == REQ_PRODUCT_IMAGE) {
            ProductImageConsumer consumer = pendingProductImage;
            pendingProductImage = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && consumer != null) {
                consumer.accept(data.getData());
            }
            return;
        }
        if (requestCode == REQ_SYNC_SETTINGS_OPEN || requestCode == REQ_SYNC_DOCUMENT) {
            SyncFileConsumer consumer = pendingSyncFile;
            pendingSyncFile = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && consumer != null) {
                consumer.accept(data.getData());
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null || activeImport == null) return;
        if (requestCode == REQ_IMAGES) {
            List<Uri> uris = new ArrayList<Uri>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            for (Uri uri : uris) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
            }
            activeImport.addImages(uris);
        } else if (requestCode == REQ_FOLDER) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
                activeImport.addFolder(uri);
            }
        }
    }

    @Override public void onBackPressed() {
        if (drawer != null) {
            closeDrawer();
            return;
        }
        super.onBackPressed();
    }
}

