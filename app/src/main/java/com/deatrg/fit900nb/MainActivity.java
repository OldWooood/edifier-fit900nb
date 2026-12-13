package com.deatrg.fit900nb;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

public final class MainActivity extends Activity {
    private static final int REQ_BT = 41;

    // Material 3 palette, loaded from res/values(-night) by loadPalette().
    // Instance fields (not constants) so onConfigurationChanged can swap in
    // the other scheme and rebuild the programmatic UI without dropping the
    // SPP connection. ACCENT_FILL is kept as the alias for "selected/filled".
    private int BG;
    private int CARD;
    private int CARD_2;
    private int ROW;
    private int TEXT;
    private int MUTED;
    private int FAINT;
    private int OUTLINE;
    private int BORDER;
    private int ACCENT;
    private int ACCENT_FILL;
    private int ACCENT_DIM;
    private int ON_PRIMARY;
    private int PRIMARY_CONTAINER;
    private int ON_PRIMARY_CONTAINER;
    private int SECONDARY_CONTAINER;
    private int ON_SECONDARY_CONTAINER;
    private int ON_ERROR;
    private int DANGER_FILL;
    private int LOG_BG;
    private int LOG_TEXT;
    private int RIPPLE;
    private int GREEN;
    private int AMBER;
    private int RED;
    private boolean nightMode;

    private static final int SETTINGS_BLUETOOTH = 0;
    private static final int SETTINGS_APP = 1;
    private static final int SETTINGS_PERMISSION = 2;

    private static final int DEFAULT_ANC_INDEX = 0x10;
    private static final long ANC_SWITCH_COOLDOWN_MS = 2200L;
    private static final long SCENE_SWITCH_COOLDOWN_MS = 1500L;
    private static final long SHUTDOWN_CONFIRM_TIMEOUT_MS = 3000L;
    private static final long BATTERY_QUERY_COOLDOWN_MS = 900L;
    private static final int LOG_LIMIT = 14000;
    private static final long STATUS_PULSE_MS = 760L;

    private static final long COLOR_TRANSITION_MS = 150L;
    private static final long SELECTION_TRANSITION_MS = 300L;
    private static final long SELECTION_POP_MS = 280L;
    private static final long DISABLED_TRANSITION_MS = 120L;
    private static final long SPINNER_IN_ANIMATION_MS = 100L;
    private static final long SPINNER_OUT_ANIMATION_MS = 80L;
    private static final long PANEL_IN_ANIMATION_MS = 160L;
    private static final long PANEL_OUT_ANIMATION_MS = 120L;
    private static final Interpolator EASE_OUT = new PathInterpolator(0.23f, 1f, 0.32f, 1f);
    private static final ArgbEvaluator ARGB_EVALUATOR = new ArgbEvaluator();
    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

    private static final String PREFS_NAME = "fit900nb_prefs";
    private static final String PREF_KEY_ANC_INDEX = "anc_index";
    private static final String PREF_KEY_BT_REQUESTED = "bt_permission_requested";

    private static final int[] QUERY_COMMANDS = {
            Protocol.CMD_FUNCTION,
            Protocol.CMD_ANC_QUERY,
            Protocol.CMD_BATTERY,
            Protocol.CMD_DEVICE_STATE,
            Protocol.CMD_VERSION,
            Protocol.CMD_NAME,
            Protocol.CMD_SCENE_QUERY
    };

    private static final String[] MODES_10 = {"深度降噪", "舒适降噪", "防风噪", "环境声", "降噪关"};
    private static final String[] MODES_1B = {"深度降噪", "舒适降噪", "宽频降噪", "防风噪", "环境声", "降噪关"};
    private static final String[] MODES_1F = {"深度降噪", "舒适降噪", "轻度降噪", "环境声", "防风噪", "降噪关"};
    private static final String[] MODES_2E = {"自适应降噪", "深度降噪", "舒适降噪", "防风噪", "环境声", "降噪关"};
    private static final String[] MODES_2F = {"深度降噪", "舒适降噪", "防风噪", "环境声", "降噪关"};
    private static final String[] MODES_DEFAULT = {"模式 1", "模式 2", "模式 3", "模式 4", "模式 5", "模式 6"};
    private static final String[] SCENE_NAMES = {"音乐", "游戏", "空间音效"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final StringBuilder logs = new StringBuilder();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.US);
    private final List<ModeRow> modeRows = new ArrayList<>();
    private final List<SceneRow> sceneRows = new ArrayList<>();
    private final Map<View, GradientDrawable> fillDrawables = new WeakHashMap<>();
    private final Map<View, ValueAnimator> fillAnimations = new WeakHashMap<>();
    private final Map<View, ValueAnimator> textAnimations = new WeakHashMap<>();
    private final Map<View, ValueAnimator> popAnimations = new WeakHashMap<>();
    private final SwitchState ancSwitch = new SwitchState();
    private final SwitchState sceneSwitch = new SwitchState();

    private float density = 1f;
    private SharedPreferences prefs;
    private boolean debugBuilt;

    private BluetoothAdapter adapter;
    private SppClient spp;
    private BluetoothDevice selected;
    private boolean connected;
    private boolean connecting;
    private int settingsMode = SETTINGS_BLUETOOTH;
    private boolean btPermissionRequested;
    private boolean permissionDialogShown;
    private boolean logFollow = true;
    private int queryGeneration;
    private int clientGeneration;
    private long lastBatteryQueryAt;
    private long lastDeviceScanAt = -10_000L;
    private boolean shutdownConfirmPending;
    private int shutdownConfirmToken;
    private ValueAnimator statusPulse;

    private int batteryPercent = -1;
    private boolean charging;
    private int ancIndex = DEFAULT_ANC_INDEX;
    private int ancValue = -1;
    private int sceneMode = -1;
    private int sceneMenu = -1;
    private String version = "";
    private String btName = "";
    private String appVersionName = "";

    private View statusDot;
    private TextView statusText;
    private TextView deviceText;
    private TextView connectButton;
    private TextView settingsButton;
    private TextView shutdownButton;
    private TextView batteryPill;
    private TextView ancCurrent;
    private ProgressBar ancSpinner;
    private TextView ancIndexText;
    private LinearLayout modeList;
    private TextView sceneCurrent;
    private ProgressBar sceneSpinner;
    private LinearLayout sceneList;
    private TextView infoText;
    private ScrollView mainScroll;
    private LinearLayout rootLayout;
    private LinearLayout debugCard;
    private TextView logView;
    private ScrollView logScroll;
    private EditText consoleInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        nightMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        loadPalette();
        applySystemBarAppearance();

        density = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int restoredAncIndex = prefs.getInt(PREF_KEY_ANC_INDEX, DEFAULT_ANC_INDEX);
        ancIndex = restoredAncIndex >= 1 && restoredAncIndex <= 0x7F
                ? restoredAncIndex : DEFAULT_ANC_INDEX;
        btPermissionRequested = prefs.getBoolean(PREF_KEY_BT_REQUESTED, false);
        BluetoothManager bluetoothManager =
                (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bluetoothManager != null ? bluetoothManager.getAdapter() : null;
        appVersionName = appVersion();
        buildUi();
        ensureBtPermission();
        refreshTargetDevice();
        appendLog("SYS", "Fit900NB 控制台已启动");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (connecting) setStatusDot(AMBER, true);
        if (hasBtPermission()) refreshTargetDevice();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopStatusPulse();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Catches Bluetooth toggles made from quick settings while we stayed
        // in the foreground; onResume only fires when we leave the app.
        if (hasFocus && !connected && !connecting && hasBtPermission()) {
            refreshTargetDevice();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // uiMode is in configChanges (see the manifest), so the system does
        // not recreate us on a light/dark toggle — and must not, or the SPP
        // socket would drop. Rebuild the programmatic UI from the other
        // scheme's resources instead; all connection state lives in fields.
        boolean nowNight = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (nowNight != nightMode) {
            nightMode = nowNight;
            rebuildForThemeChange();
        } else if (rootLayout != null) {
            // Large-screen devices ignore the portrait lock on Android 16.
            applyContentWidth(rootLayout);
        }
    }

    /** Loads the Material 3 palette for the current uiMode from resources. */
    private void loadPalette() {
        BG = getResources().getColor(R.color.md_bg, getTheme());
        CARD = getResources().getColor(R.color.md_surface, getTheme());
        CARD_2 = getResources().getColor(R.color.md_surface_inner_2, getTheme());
        ROW = getResources().getColor(R.color.md_surface_inner, getTheme());
        TEXT = getResources().getColor(R.color.md_on_surface, getTheme());
        MUTED = getResources().getColor(R.color.md_on_surface_variant, getTheme());
        FAINT = getResources().getColor(R.color.md_faint, getTheme());
        OUTLINE = getResources().getColor(R.color.md_outline, getTheme());
        BORDER = getResources().getColor(R.color.md_outline_variant, getTheme());
        ACCENT = getResources().getColor(R.color.md_primary, getTheme());
        ACCENT_FILL = ACCENT;
        ACCENT_DIM = withAlpha(ACCENT, 0x24);
        ON_PRIMARY = getResources().getColor(R.color.md_on_primary, getTheme());
        PRIMARY_CONTAINER = getResources().getColor(R.color.md_primary_container, getTheme());
        ON_PRIMARY_CONTAINER = getResources().getColor(R.color.md_on_primary_container, getTheme());
        SECONDARY_CONTAINER = getResources().getColor(R.color.md_secondary_container, getTheme());
        ON_SECONDARY_CONTAINER = getResources().getColor(R.color.md_on_secondary_container, getTheme());
        ON_ERROR = getResources().getColor(R.color.md_on_error, getTheme());
        RED = getResources().getColor(R.color.md_error, getTheme());
        DANGER_FILL = withAlpha(RED, 0x1A);
        LOG_BG = getResources().getColor(R.color.md_log_bg, getTheme());
        LOG_TEXT = getResources().getColor(R.color.md_log_text, getTheme());
        RIPPLE = getResources().getColor(R.color.md_ripple, getTheme());
        GREEN = getResources().getColor(R.color.md_success, getTheme());
        AMBER = getResources().getColor(R.color.md_warning, getTheme());
    }

    /** Bar colors + light/dark icon appearance for the active scheme. */
    private void applySystemBarAppearance() {
        Window window = getWindow();
        if (window == null) return;
        // Edge-to-edge is enforced from API 35; the theme colors cover newer
        // versions, these calls only matter below that.
        if (Build.VERSION.SDK_INT < 35) {
            window.setStatusBarColor(BG);
            window.setNavigationBarColor(BG);
        }
        boolean lightBars = !nightMode;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller =
                    window.getDecorView().getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightBars ? mask : 0, mask);
            }
        } else {
            int flags = window.getDecorView().getSystemUiVisibility();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            window.getDecorView().setSystemUiVisibility(
                    lightBars ? (flags | light) : (flags & ~light));
        }
    }

    /**
     * Rebuilds the whole view tree in the new scheme. Logical state (link,
     * battery, ANC/scene values, switch tokens, logs) lives in fields and
     * survives; only transient visuals (spinners, confirm prompt) are
     * re-derived from that state.
     */
    private void rebuildForThemeChange() {
        int scrollY = mainScroll != null ? mainScroll.getScrollY() : 0;
        boolean debugVisible = debugCard != null && debugCard.getVisibility() == View.VISIBLE;
        String consoleText = consoleInput != null
                ? consoleInput.getText().toString() : "";

        stopStatusPulse();
        for (ValueAnimator animator : new ArrayList<>(fillAnimations.values())) {
            animator.cancel();
        }
        fillAnimations.clear();
        for (ValueAnimator animator : new ArrayList<>(textAnimations.values())) {
            animator.cancel();
        }
        textAnimations.clear();
        for (ValueAnimator animator : new ArrayList<>(popAnimations.values())) {
            animator.cancel();
        }
        popAnimations.clear();

        loadPalette();
        applySystemBarAppearance();
        buildUi();

        if (debugVisible) {
            buildDebugCard();
            debugCard.setVisibility(View.VISIBLE);
            if (consoleInput != null && !consoleText.isEmpty()) {
                consoleInput.setText(consoleText);
                consoleInput.setSelection(consoleInput.getText().length());
            }
            updateAncUi();
            updateSceneUi();
            if (logFollow) scrollLogToBottomIfFollowing();
        }

        setSettingsButtonMode(settingsMode);
        updateBatteryUi();
        setBatteryVisible(connected);
        if (connecting) {
            statusText.setText("正在连接");
            setStatusDot(AMBER, true);
            connectButton.setText("连接中…");
            connectButton.setEnabled(false);
            animateAlpha(connectButton, 0.65f);
            if (selected != null) {
                deviceText.setText(safeName(selected) + " · " + safeAddress(selected));
            }
        } else if (connected) {
            statusText.setText("已连接");
            setStatusDot(GREEN, false);
            connectButton.setText("断开连接");
            if (selected != null) {
                deviceText.setText(safeName(selected) + " · " + safeAddress(selected));
            }
            if (shutdownButton != null) shutdownButton.setVisibility(View.VISIBLE);
            if (shutdownConfirmPending) applyShutdownConfirmVisuals();
            // Mid-switch cooldowns still guard re-taps; restore their visuals.
            if (ancSwitch.pendingValue >= 0) {
                showAncSpinner(true);
                setModeButtonsEnabled(false);
            }
            if (sceneSwitch.pendingValue >= 0) {
                showSceneSpinner(true);
                setSceneButtonsEnabled(false);
            }
        } else {
            lastDeviceScanAt = -10_000L;
            refreshTargetDevice();
        }

        if (mainScroll != null) {
            final int targetY = scrollY;
            mainScroll.post(() -> mainScroll.scrollTo(0, targetY));
            if (motionEnabled()) {
                mainScroll.setAlpha(0f);
                mainScroll.animate().alpha(1f).setDuration(COLOR_TRANSITION_MS)
                        .setInterpolator(EASE_OUT).start();
            }
        }
    }

    /** Recolors a dialog's window and texts for the active scheme. */
    private void styleDialog(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(bg(CARD, 24));
        applyDialogTextColors(window.getDecorView());
    }

    private void applyDialogTextColors(View view) {
        if (view instanceof TextView) {
            TextView textView = (TextView) view;
            int id = textView.getId();
            if (id == android.R.id.button1) {
                textView.setTextColor(ACCENT);
            } else if (id == android.R.id.button2 || id == android.R.id.button3) {
                textView.setTextColor(MUTED);
            } else {
                textView.setTextColor(TEXT);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyDialogTextColors(group.getChildAt(i));
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // singleTask: launcher taps reuse this instance instead of creating a
        // second MainActivity with its own (disconnected) SppClient.
        if (!connected && !connecting && hasBtPermission()) refreshTargetDevice();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        clientGeneration++;
        queryGeneration++;
        ui.removeCallbacksAndMessages(null);
        stopStatusPulse();
        for (ValueAnimator animator : new ArrayList<>(fillAnimations.values())) {
            animator.cancel();
        }
        fillAnimations.clear();
        for (ValueAnimator animator : new ArrayList<>(textAnimations.values())) {
            animator.cancel();
        }
        textAnimations.clear();
        for (ValueAnimator animator : new ArrayList<>(popAnimations.values())) {
            animator.cancel();
        }
        popAnimations.clear();
        if (spp != null) {
            spp.close();
            spp = null;
        }
    }

    // ---------------------------------------------------------------- UI

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        mainScroll = scroll;
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        // Android 15+ draws edge-to-edge by default; keep content clear of the bars.
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets systemBars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars());
                left = systemBars.left;
                top = systemBars.top;
                right = systemBars.right;
                bottom = systemBars.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        rootLayout = root;
        applyContentWidth(root);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        header.addView(titleBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        titleBox.addView(text("Fit900NB", 24, TEXT, Typeface.BOLD));
        TextView subtitle = text("EDIFIER 轻量蓝牙控制台", 13, MUTED, Typeface.NORMAL);
        subtitle.setPadding(0, dp(4), 0, 0);
        titleBox.addView(subtitle);

        TextView badge = text("SPP", 11, ACCENT, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setLetterSpacing(0.12f);
        badge.setPadding(dp(12), dp(6), dp(12), dp(6));
        badge.setMinWidth(dp(52));
        badge.setMinHeight(dp(36));
        badge.setBackground(statefulBackground(badge, ACCENT_DIM, 18));
        badge.setContentDescription("SPP 调试面板，长按显示或隐藏");
        badge.setTooltipText("长按打开调试台");
        badge.setOnLongClickListener(v -> {
            toggleDebugCard();
            return true;
        });
        installPressFeedback(badge);
        header.addView(badge);

        // Connection card
        LinearLayout connectionCard = card();
        root.addView(connectionCard, cardParams(16));

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        connectionCard.addView(statusRow);

        statusDot = new View(this);
        statusDot.setBackground(oval(FAINT));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotLp.setMargins(dp(2), 0, dp(14), 0);
        statusRow.addView(statusDot, dotLp);

        LinearLayout statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusRow.addView(statusBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Title line: "已连接 · 51%" — battery level rides inline after
        // the status word, no label and no chip.
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.BOTTOM);
        statusBox.addView(titleRow);

        statusText = text("未连接", 16, TEXT, Typeface.BOLD);
        statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        titleRow.addView(statusText);

        batteryPill = text("· —", 16, MUTED, Typeface.NORMAL);
        batteryPill.setGravity(Gravity.CENTER_VERTICAL);
        // No vertical padding or min height: at the same 16sp the line
        // height then matches the title exactly, so appearing/disappearing
        // never re-centers the title row (which read as a size jump).
        batteryPill.setPadding(dp(6), 0, dp(6), 0);
        batteryPill.setBackground(statefulBackground(
                batteryPill, Color.TRANSPARENT, 12));
        batteryPill.setContentDescription("电量未知，点击刷新");
        batteryPill.setTooltipText("点击刷新电量");
        batteryPill.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        batteryPill.setVisibility(View.GONE);
        batteryPill.setOnClickListener(v -> queryBattery());
        installPressFeedback(batteryPill);
        titleRow.addView(batteryPill);

        deviceText = text("正在查找已配对的耳机…", 12, MUTED, Typeface.NORMAL);
        deviceText.setPadding(0, dp(3), 0, 0);
        statusBox.addView(deviceText);

        connectButton = action("连接耳机", true);
        connectButton.setOnClickListener(v -> onConnectClicked());
        connectionCard.addView(connectButton, btnParams(18));

        settingsButton = action("打开系统蓝牙设置", false);
        settingsButton.setOnClickListener(v -> {
            if (settingsMode == SETTINGS_APP) openAppSettings();
            else if (settingsMode == SETTINGS_PERMISSION) ensureBtPermission();
            else openBluetoothSettings();
        });
        connectionCard.addView(settingsButton, btnParams(10));

        shutdownButton = dangerAction("关闭耳机电源");
        shutdownButton.setVisibility(View.GONE);
        shutdownButton.setOnClickListener(v -> onShutdownClicked());
        connectionCard.addView(shutdownButton, btnParams(10));

        // Noise card
        LinearLayout noiseCard = card();
        root.addView(noiseCard, cardParams(14));

        LinearLayout noiseHeader = new LinearLayout(this);
        noiseHeader.setOrientation(LinearLayout.HORIZONTAL);
        noiseHeader.setGravity(Gravity.CENTER_VERTICAL);
        noiseCard.addView(noiseHeader);
        noiseHeader.addView(text("降噪模式", 16, TEXT, Typeface.BOLD),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ancCurrent = text("未获取", 12, MUTED, Typeface.NORMAL);
        ancCurrent.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        noiseHeader.addView(ancCurrent);

        ancSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        ancSpinner.setIndeterminate(true);
        ancSpinner.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        ancSpinner.setContentDescription("正在切换降噪模式");
        ancSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spinnerLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        spinnerLp.setMargins(dp(8), 0, 0, 0);
        noiseHeader.addView(ancSpinner, spinnerLp);

        modeList = new LinearLayout(this);
        modeList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeLp.topMargin = dp(14);
        noiseCard.addView(modeList, modeLp);

        // Scene modes: music / game / spatial
        LinearLayout sceneCard = card();
        root.addView(sceneCard, cardParams(14));

        LinearLayout sceneHeader = new LinearLayout(this);
        sceneHeader.setOrientation(LinearLayout.HORIZONTAL);
        sceneHeader.setGravity(Gravity.CENTER_VERTICAL);
        sceneCard.addView(sceneHeader);
        sceneHeader.addView(text("模式", 16, TEXT, Typeface.BOLD),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sceneCurrent = text("未获取", 12, MUTED, Typeface.NORMAL);
        sceneCurrent.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        sceneHeader.addView(sceneCurrent);

        sceneSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        sceneSpinner.setIndeterminate(true);
        sceneSpinner.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        sceneSpinner.setContentDescription("正在切换模式");
        sceneSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams sceneSpinnerLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        sceneSpinnerLp.setMargins(dp(8), 0, 0, 0);
        sceneHeader.addView(sceneSpinner, sceneSpinnerLp);

        // Material segmented button: each segment carries its own outline
        // and adjacent segments overlap by 1dp to share the divider stroke.
        // (A single outline on this container would be painted over by the
        // selected segment's opaque fill, making its border disappear.)
        sceneList = new LinearLayout(this);
        sceneList.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sceneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sceneLp.topMargin = dp(16);
        sceneCard.addView(sceneList, sceneLp);

        // Debug card (hidden; long-press the SPP badge to reveal). Its contents
        // are built lazily on first show — see buildDebugCard(). Rebuilt from
        // scratch on every buildUi() (theme change), so reset the lazy flag.
        debugBuilt = false;
        debugCard = card();
        root.addView(debugCard, cardParams(14));
        debugCard.setVisibility(View.GONE);

        TextView footer = text("非官方 App · 仅供个人研究与互操作性测试",
                11, FAINT, Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(28);
        root.addView(footer, footerLp);

        rebuildModes();
        updateAncUi();
        rebuildScenes();
        updateSceneUi();

        scroll.requestFocus();
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    /** Builds the hidden debug card contents on first use. */
    private void buildDebugCard() {
        if (debugBuilt) return;
        debugBuilt = true;
        debugCard.addView(text("高级 / 调试", 16, TEXT, Typeface.BOLD));

        TextView infoHeader = text("设备信息", 11, MUTED, Typeface.BOLD);
        infoHeader.setPadding(0, dp(12), 0, 0);
        debugCard.addView(infoHeader);

        infoText = mono("", 11, MUTED);
        infoText.setLineSpacing(dp(3), 1.15f);
        infoText.setTextIsSelectable(true);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = dp(8);
        debugCard.addView(infoText, infoLp);
        updateInfo();

        LinearLayout debugAncRow = new LinearLayout(this);
        debugAncRow.setOrientation(LinearLayout.HORIZONTAL);
        debugAncRow.setGravity(Gravity.CENTER_VERTICAL);
        debugAncRow.setPadding(0, dp(12), 0, 0);
        debugCard.addView(debugAncRow);

        ancIndexText = text("ANC 索引 0x" + hex2(ancIndex), 10, MUTED, Typeface.NORMAL);
        ancIndexText.setPadding(dp(8), dp(6), dp(8), dp(6));
        ancIndexText.setMinHeight(dp(40));
        ancIndexText.setBackground(statefulBackground(ancIndexText, ROW, 20, BORDER, 1f));
        ancIndexText.setContentDescription("修改 ANC 索引");
        ancIndexText.setOnClickListener(v -> showAncIndexDialog());
        installPressFeedback(ancIndexText);
        debugAncRow.addView(ancIndexText);
        TextView ancHint = text("手动覆盖设备返回的 ANC 槽位", 10, FAINT, Typeface.NORMAL);
        ancHint.setPadding(dp(8), 0, 0, 0);
        debugAncRow.addView(ancHint);

        TextView debugHint = text(
                "输入十六进制命令。例：CC 或 C1 10 03 或完整帧 AA EC ...",
                10, FAINT, Typeface.NORMAL);
        debugHint.setPadding(0, dp(14), 0, dp(10));
        debugCard.addView(debugHint);

        consoleInput = new EditText(this);
        consoleInput.setHint("CC");
        consoleInput.setHintTextColor(FAINT);
        consoleInput.setTextColor(TEXT);
        consoleInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        consoleInput.setTypeface(Typeface.MONOSPACE);
        consoleInput.setSingleLine(true);
        consoleInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        consoleInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        consoleInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendConsole();
                return true;
            }
            return false;
        });
        consoleInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable consoleBg = bg(CARD_2, 14);
        consoleBg.setStroke(dp(1), BORDER);
        consoleInput.setBackground(consoleBg);
        debugCard.addView(consoleInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout consoleButtons = new LinearLayout(this);
        consoleButtons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams consoleBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        consoleBtnLp.topMargin = dp(10);
        debugCard.addView(consoleButtons, consoleBtnLp);

        TextView sendButton = action("发送", true);
        sendButton.setOnClickListener(v -> sendConsole());
        consoleButtons.addView(sendButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        TextView queryButton = action("查询全部", false);
        queryButton.setOnClickListener(v -> queryAll());
        LinearLayout.LayoutParams queryLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        queryLp.setMargins(dp(8), 0, 0, 0);
        consoleButtons.addView(queryButton, queryLp);

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(10), 0, 0);
        chipsScroll.addView(chips);
        debugCard.addView(chipsScroll);

        addChip(chips, "D8 能力", Protocol.CMD_FUNCTION);
        addChip(chips, "08 模式", Protocol.CMD_SCENE_QUERY);
        addChip(chips, "CC 降噪", Protocol.CMD_ANC_QUERY);
        addChip(chips, "D0 电量", Protocol.CMD_BATTERY);
        addChip(chips, "F2 状态", Protocol.CMD_DEVICE_STATE);
        addChip(chips, "C6 版本", Protocol.CMD_VERSION);

        logView = mono("", 10, LOG_TEXT);
        logView.setText("", TextView.BufferType.EDITABLE);
        logView.setLineSpacing(dp(2), 1.1f);
        logView.setTextIsSelectable(false);
        logScroll = new ScrollView(this);
        GradientDrawable logBg = bg(LOG_BG, 16);
        logBg.setStroke(dp(1), BORDER);
        logScroll.setBackground(logBg);
        logScroll.setPadding(dp(10), dp(10), dp(10), dp(10));
        logScroll.setFocusable(false);
        logScroll.setFocusableInTouchMode(false);
        logScroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        logScroll.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) -> {
            if (debugCard == null || debugCard.getVisibility() != View.VISIBLE) return;
            int distance = logView.getBottom() + logScroll.getPaddingBottom()
                    - (scrollY + logScroll.getHeight());
            logFollow = distance <= dp(24);
        });
        logScroll.addView(logView);
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
        logLp.topMargin = dp(12);
        debugCard.addView(logScroll, logLp);

        TextView copy = action("复制日志", false);
        copy.setOnClickListener(v -> copyLog());
        debugCard.addView(copy, btnParams(10));
        if (logs.length() > 0) {
            logView.setText(logs.toString(), TextView.BufferType.EDITABLE);
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        // Flat tonal surface with a hairline outline (Material 3 large shape).
        GradientDrawable surface = bg(CARD, 24);
        surface.setStroke(dp(1), BORDER);
        card.setBackground(surface);
        return card;
    }

    private LinearLayout.LayoutParams cardParams(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private LinearLayout.LayoutParams btnParams(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private TextView text(String value, float sp, int color, int style) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", style));
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView mono(String value, float sp, int color) {
        TextView view = text(value, sp, color, Typeface.NORMAL);
        view.setTypeface(Typeface.MONOSPACE);
        return view;
    }

    /** Material filled (primary) / filled-tonal (secondary) pill button. */
    private TextView action(String label, boolean primary) {
        TextView view = text(label, 14, primary ? ON_PRIMARY : ON_SECONDARY_CONTAINER,
                Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setBackground(primary
                ? statefulBackground(view, ACCENT_FILL, 26)
                : statefulBackground(view, SECONDARY_CONTAINER, 26, BORDER, 1f));
        view.setClickable(true);
        view.setFocusable(true);
        installPressFeedback(view);
        return view;
    }

    private TextView dangerAction(String label) {
        TextView view = text(label, 14, RED, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setBackground(statefulBackground(view, DANGER_FILL, 26, withAlpha(RED, 0x59), 1f));
        view.setClickable(true);
        view.setFocusable(true);
        installPressFeedback(view);
        return view;
    }

    private GradientDrawable bg(int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    private boolean motionEnabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    private void setStatusDot(int color, boolean pulse) {
        if (statusDot == null) return;
        stopStatusPulse();
        statusDot.setBackground(oval(color));
        if (!pulse || !motionEnabled()) return;

        ValueAnimator animator = ValueAnimator.ofFloat(1f, 0.35f);
        animator.setDuration(STATUS_PULSE_MS);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(a -> statusDot.setAlpha((float) a.getAnimatedValue()));
        animator.start();
        statusPulse = animator;
    }

    private void stopStatusPulse() {
        if (statusPulse != null) {
            statusPulse.cancel();
            statusPulse = null;
        }
        if (statusDot != null) statusDot.setAlpha(1f);
    }

    private int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private Drawable statefulBackground(View view, int color, float radiusDp) {
        return statefulBackground(view, color, radiusDp, 0, 0f);
    }

    private Drawable statefulBackground(View view, int color, float radiusDp,
                                        int strokeColor, float strokeDp) {
        GradientDrawable base = bg(color, radiusDp);
        if (strokeDp > 0) base.setStroke(dp(strokeDp), strokeColor);
        fillDrawables.put(view, base);

        GradientDrawable pressed = bg(RIPPLE, radiusDp);
        GradientDrawable focused = bg(Color.TRANSPARENT, radiusDp);
        focused.setStroke(dp(2), withAlpha(ACCENT, 0xCC));
        StateListDrawable overlay = new StateListDrawable();
        overlay.addState(new int[]{android.R.attr.state_focused}, focused);
        overlay.addState(new int[]{android.R.attr.state_pressed}, pressed);
        overlay.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));

        LayerDrawable content = new LayerDrawable(new Drawable[]{base, overlay});
        if (!motionEnabled()) return content;

        GradientDrawable mask = bg(Color.WHITE, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), content, mask);
    }

    /** Restrokes a registered fill (used for the selected-mode outline). */
    private void setFillStroke(View view, float strokeDp, int strokeColor) {
        GradientDrawable fill = fillDrawables.get(view);
        if (fill == null) return;
        if (strokeDp > 0) {
            fill.setStroke(dp(strokeDp), strokeColor);
        } else {
            fill.setStroke(0, Color.TRANSPARENT);
        }
        view.invalidate();
    }

    private void installPressFeedback(View view) {
        // Clickable TextViews should be announced as buttons by screen readers.
        // Press feedback itself comes from the RippleDrawable in
        // statefulBackground() — native Android buttons don't scale on press.
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }

    private void animateAlpha(View view, float alpha) {
        if (!motionEnabled()) {
            view.animate().cancel();
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.setAlpha(alpha);
            return;
        }
        view.animate()
                .alpha(alpha)
                .setDuration(DISABLED_TRANSITION_MS)
                .setInterpolator(EASE_OUT)
                .start();
    }

    private void applyFillColor(View view, int color) {
        GradientDrawable fill = fillDrawables.get(view);
        if (fill == null) {
            view.setBackground(bg(color, 14));
            return;
        }
        ColorStateList current = fill.getColor();
        if (current != null && current.getDefaultColor() == color) return;
        fill.setColor(color);
        view.invalidate();
    }

    private void setFillColor(View view, int color) {
        ValueAnimator animator = fillAnimations.remove(view);
        if (animator != null) animator.cancel();
        applyFillColor(view, color);
    }

    private void animateFillColor(View view, int color) {
        animateFillColor(view, color, COLOR_TRANSITION_MS);
    }

    private void animateFillColor(View view, int color, long durationMs) {
        GradientDrawable fill = fillDrawables.get(view);
        Integer current = null;
        if (fill != null && fill.getColor() != null) {
            current = fill.getColor().getDefaultColor();
        }
        if (!motionEnabled() || fill == null || current == null || current == color) {
            setFillColor(view, color);
            return;
        }

        ValueAnimator previous = fillAnimations.remove(view);
        if (previous != null) previous.cancel();

        ValueAnimator animator = ValueAnimator.ofObject(ARGB_EVALUATOR, current, color);
        animator.setDuration(durationMs);
        animator.setInterpolator(EASE_OUT);
        animator.addUpdateListener(animation ->
                applyFillColor(view, (Integer) animation.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (fillAnimations.get(view) == animation) fillAnimations.remove(view);
            }
        });
        fillAnimations.put(view, animator);
        animator.start();
    }

    private void animateTextColor(TextView view, int color) {
        animateTextColor(view, color, COLOR_TRANSITION_MS);
    }

    private void animateTextColor(TextView view, int color, long durationMs) {
        int current = view.getCurrentTextColor();
        if (!motionEnabled() || current == color) {
            ValueAnimator previous = textAnimations.remove(view);
            if (previous != null) previous.cancel();
            view.setTextColor(color);
            return;
        }

        ValueAnimator previous = textAnimations.remove(view);
        if (previous != null) previous.cancel();

        ValueAnimator animator = ValueAnimator.ofObject(ARGB_EVALUATOR, current, color);
        animator.setDuration(durationMs);
        animator.setInterpolator(EASE_OUT);
        animator.addUpdateListener(animation ->
                view.setTextColor((Integer) animation.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (textAnimations.get(view) == animation) textAnimations.remove(view);
            }
        });
        textAnimations.put(view, animator);
        animator.start();
    }

    /**
     * Small overshoot scale-up when a mode becomes selected, so the new
     * selection visibly lands instead of snapping in. Driven by its own
     * ValueAnimator (not ViewPropertyAnimator) so the disabled-alpha
     * animation that follows a tap cannot cancel it.
     */
    private void popView(View view) {
        if (!motionEnabled()) return;
        ValueAnimator previous = popAnimations.remove(view);
        if (previous != null) previous.cancel();
        view.setScaleX(0.93f);
        view.setScaleY(0.93f);
        ValueAnimator animator = ValueAnimator.ofFloat(0.93f, 1f);
        animator.setDuration(SELECTION_POP_MS);
        animator.setInterpolator(new OvershootInterpolator(1.4f));
        animator.addUpdateListener(animation -> {
            float scale = (float) animation.getAnimatedValue();
            view.setScaleX(scale);
            view.setScaleY(scale);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (popAnimations.get(view) == animation) popAnimations.remove(view);
                view.setScaleX(1f);
                view.setScaleY(1f);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (popAnimations.get(view) == animation) popAnimations.remove(view);
                view.setScaleX(1f);
                view.setScaleY(1f);
            }
        });
        popAnimations.put(view, animator);
        animator.start();
    }

    private void setSpinnerVisible(ProgressBar spinner, boolean show) {
        if (spinner == null) return;
        spinner.animate().cancel();
        if (!motionEnabled()) {
            spinner.setVisibility(show ? View.VISIBLE : View.GONE);
            spinner.setAlpha(1f);
            return;
        }

        if (show) {
            if (spinner.getVisibility() != View.VISIBLE) {
                spinner.setVisibility(View.VISIBLE);
                spinner.setAlpha(0f);
            }
            spinner.animate()
                    .alpha(1f)
                    .setDuration(SPINNER_IN_ANIMATION_MS)
                    .setInterpolator(EASE_OUT)
                    .start();
        } else if (spinner.getVisibility() == View.VISIBLE) {
            spinner.animate()
                    .alpha(0f)
                    .setDuration(SPINNER_OUT_ANIMATION_MS)
                    .setInterpolator(EASE_OUT)
                    .withEndAction(() -> {
                        spinner.setVisibility(View.GONE);
                        spinner.setAlpha(1f);
                    })
                    .start();
        }
    }

    private void scrollToDebugCard() {
        if (mainScroll == null || debugCard == null) return;
        debugCard.getViewTreeObserver().addOnPreDrawListener(
                new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        debugCard.getViewTreeObserver().removeOnPreDrawListener(this);
                        if (debugCard.getVisibility() != View.VISIBLE) return true;
                        int target = Math.max(0, debugCard.getTop() - dp(16));
                        if (motionEnabled()) {
                            mainScroll.smoothScrollTo(0, target);
                        } else {
                            mainScroll.scrollTo(0, target);
                        }
                        return true;
                    }
                });
    }

    private void scrollLogToBottomIfFollowing() {
        if (logScroll == null || !logFollow) return;
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private int dp(float value) {
        return Math.round(value * density);
    }

    private void applyContentWidth(LinearLayout root) {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        int sidePaddingDp = Math.max(20, (widthDp - 560) / 2);
        root.setPadding(dp(sidePaddingDp), dp(24), dp(sidePaddingDp), dp(48));
    }

    private String appVersion() {
        return BuildConfig.VERSION_NAME == null ? "" : BuildConfig.VERSION_NAME;
    }

    private static String hex2(int value) {
        int v = value & 0xFF;
        return new String(new char[]{HEX_DIGITS[(v >>> 4) & 0xF], HEX_DIGITS[v & 0xF]});
    }

    // ------------------------------------------------------------ devices

    private boolean hasBtPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureBtPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBtPermission()) {
            if (btPermissionRequested
                    && !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)) {
                showPermissionSettingsDialog();
                return;
            }
            btPermissionRequested = true;
            if (prefs != null) {
                prefs.edit().putBoolean(PREF_KEY_BT_REQUESTED, true).apply();
            }
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BT) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                refreshTargetDevice();
            } else {
                showPermissionDeniedUi();
            }
        }
    }

    /** Shared "cannot connect right now" state for the connection card. */
    private void showUnavailable(String title, String subtitle, int settingsModeValue) {
        statusText.setText(title);
        deviceText.setText(subtitle);
        setStatusDot(AMBER, false);
        setConnectAvailable(false);
        setSettingsButtonMode(settingsModeValue);
    }

    private void showPermissionDeniedUi() {
        boolean canAsk = shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT);
        showUnavailable("需要蓝牙权限", "请允许“附近的设备”权限后重试",
                canAsk ? SETTINGS_PERMISSION : SETTINGS_APP);
        if (!canAsk) {
            showPermissionSettingsDialog();
        } else {
            toast("需要蓝牙权限才能连接耳机");
        }
    }

    private void showPermissionSettingsDialog() {
        if (permissionDialogShown) return;
        permissionDialogShown = true;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("需要蓝牙权限")
                .setMessage("“附近的设备”权限用于查找并连接已配对的耳机。也可以稍后在应用设置中手动开启。")
                .setPositiveButton("去设置", (d, which) -> openAppSettings())
                .setNegativeButton("稍后", null)
                .setOnDismissListener(d -> permissionDialogShown = false)
                .create();
        dialog.show();
        styleDialog(dialog);
    }

    private void refreshTargetDevice() {
        if (connected || connecting) return;
        // onCreate/onResume/onWindowFocusChanged can all fire back-to-back;
        // scanning bonded devices involves a binder call per device.
        long now = SystemClock.elapsedRealtime();
        if (now - lastDeviceScanAt < 500) return;
        lastDeviceScanAt = now;

        if (adapter == null) {
            selected = null;
            showUnavailable("蓝牙不可用", "这台设备不支持蓝牙", SETTINGS_BLUETOOTH);
            return;
        }
        if (!hasBtPermission()) {
            selected = null;
            boolean canAsk = shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT);
            showUnavailable("需要蓝牙权限", "请允许“附近的设备”权限",
                    canAsk ? SETTINGS_PERMISSION : SETTINGS_APP);
            return;
        }
        try {
            if (!adapter.isEnabled()) {
                selected = null;
                showUnavailable("蓝牙未开启", "请先打开系统蓝牙", SETTINGS_BLUETOOTH);
                return;
            }
            BluetoothDevice found = null;
            int bestScore = 0;
            for (BluetoothDevice device : adapter.getBondedDevices()) {
                int score = targetScore(device);
                if (score > bestScore) {
                    bestScore = score;
                    found = device;
                }
            }
            selected = found;
            setSettingsButtonMode(SETTINGS_BLUETOOTH);
            if (found != null) {
                statusText.setText("未连接");
                setStatusDot(FAINT, false);
                deviceText.setText(safeName(found) + " · " + safeAddress(found));
                setConnectAvailable(true);
            } else {
                statusText.setText("未找到耳机");
                setStatusDot(AMBER, false);
                deviceText.setText("请先在系统蓝牙中配对 EDIFIER Fit900NB");
                setConnectAvailable(false);
            }
        } catch (SecurityException e) {
            selected = null;
            showUnavailable("需要蓝牙权限", "无法读取已配对设备", SETTINGS_APP);
        }
    }

    private void setSettingsButtonMode(int mode) {
        if (settingsButton == null) return;
        settingsMode = mode;
        if (mode == SETTINGS_APP) {
            settingsButton.setText("前往应用设置授权");
        } else if (mode == SETTINGS_PERMISSION) {
            settingsButton.setText("重新授权蓝牙权限");
        } else {
            settingsButton.setText("打开系统蓝牙设置");
        }
    }

    private void setConnectAvailable(boolean available) {
        if (connectButton == null) return;
        connectButton.setEnabled(available);
        animateAlpha(connectButton, available ? 1f : 0.55f);
    }

    /**
     * Fit900NB Turbo is a different product with a different SPP service, so
     * it must never win the match. Prefer an exact Fit900NB over any other
     * bonded EDIFIER headset.
     */
    private int targetScore(BluetoothDevice device) {
        String name = safeName(device).toUpperCase(Locale.ROOT);
        if (name.contains("TURBO")) return 0;
        if (name.contains("FIT900NB")) return 4;
        if (name.contains("FIT900")) return 3;
        if (name.contains("EDIFIER")) return 1;
        return 0;
    }

    private String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null || name.isEmpty() ? "未知设备" : name;
        } catch (SecurityException e) {
            return "未知设备";
        }
    }

    private String safeAddress(BluetoothDevice device) {
        try {
            return device.getAddress();
        } catch (SecurityException e) {
            return "??:??:??:??:??:??";
        }
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Exception e) {
            toast("无法打开系统蓝牙设置");
        }
    }

    private void openAppSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        } catch (Exception e) {
            toast("无法打开应用设置");
        }
    }

    // ---------------------------------------------------------- connection

    private void onConnectClicked() {
        if (connected) {
            clientGeneration++;
            if (spp != null) spp.close();
            handleConnectionState("disconnected", "已断开连接");
            return;
        }
        if (!hasBtPermission()) {
            ensureBtPermission();
            return;
        }
        if (selected == null) {
            toast("请先在系统蓝牙中配对 EDIFIER Fit900NB");
            refreshTargetDevice();
            return;
        }
        connect(selected);
    }

    private void connect(BluetoothDevice device) {
        if (!hasBtPermission()) {
            ensureBtPermission();
            return;
        }
        // Invalidate callbacks from the previous client before closing it, so
        // a late "disconnected" state cannot reset the new connection UI.
        clientGeneration++;
        if (spp != null) {
            spp.close();
            spp = null;
        }
        selected = device;
        connected = false;
        connecting = true;
        queryGeneration++;
        batteryPercent = -1;
        charging = false;
        ancValue = -1;
        sceneMode = -1;
        sceneMenu = -1;
        ancSwitch.lastSwitchAt = 0;
        sceneSwitch.lastSwitchAt = 0;
        lastBatteryQueryAt = 0;
        ancSwitch.token++;
        sceneSwitch.token++;
        ancSwitch.pendingValue = -1;
        sceneSwitch.pendingValue = -1;
        showAncSpinner(false);
        showSceneSpinner(false);
        setModeButtonsEnabled(true);
        setSceneButtonsEnabled(true);
        version = "";
        btName = "";
        updateBatteryUi();
        setBatteryVisible(false);
        updateAncUi();
        updateSceneUi();
        updateInfo();

        statusText.setText("正在连接");
        setStatusDot(AMBER, true);
        deviceText.setText(safeName(device) + " · " + safeAddress(device));
        connectButton.setText("连接中…");
        connectButton.setEnabled(false);
        animateAlpha(connectButton, 0.65f);
        resetShutdownButton();
        if (shutdownButton != null) shutdownButton.setVisibility(View.GONE);

        final int generation = clientGeneration;
        spp = new SppClient(adapter, device, new SppClient.Listener() {
            @Override
            public void onState(String state, String message) {
                ui.post(() -> {
                    if (generation == clientGeneration) handleConnectionState(state, message);
                });
            }

            @Override
            public void onFrame(Protocol.Frame frame) {
                ui.post(() -> {
                    if (generation == clientGeneration) handleFrame(frame);
                });
            }

            @Override
            public void onLog(String message) {
                ui.post(() -> {
                    if (generation == clientGeneration) appendLog("SYS", message);
                });
            }
        });
        spp.connect();
    }

    private void handleConnectionState(String state, String message) {
        if ("connected".equals(state)) {
            connected = true;
            connecting = false;
            statusText.setText("已连接");
            setStatusDot(GREEN, false);
            connectButton.setText("断开连接");
            connectButton.setEnabled(true);
            animateAlpha(connectButton, 1f);
            if (selected != null) {
                deviceText.setText(safeName(selected) + " · " + safeAddress(selected));
            }
            setBatteryVisible(true);
            setModeButtonsEnabled(true);
            setSceneButtonsEnabled(true);
            resetShutdownButton();
            if (shutdownButton != null) shutdownButton.setVisibility(View.VISIBLE);
            appendLog("SYS", message);
            queryAll();
        } else if ("connecting".equals(state)) {
            connecting = true;
            statusText.setText("正在连接");
            setStatusDot(AMBER, true);
            appendLog("SYS", message);
        } else {
            connected = false;
            connecting = false;
            statusText.setText("未连接");
            setStatusDot(FAINT, false);
            connectButton.setText("连接耳机");
            connectButton.setEnabled(true);
            animateAlpha(connectButton, 1f);
            appendLog("SYS", message);
            setBatteryVisible(false);
            ancSwitch.token++;
            ancSwitch.pendingValue = -1;
            showAncSpinner(false);
            setModeButtonsEnabled(true);
            updateAncUi();
            sceneSwitch.token++;
            sceneSwitch.pendingValue = -1;
            showSceneSpinner(false);
            setSceneButtonsEnabled(true);
            updateSceneUi();
            resetShutdownButton();
            if (shutdownButton != null) shutdownButton.setVisibility(View.GONE);
            refreshTargetDevice();

            boolean failure = message != null && (message.startsWith("连接失败")
                    || message.startsWith("获取数据流失败")
                    || message.startsWith("发送失败"));
            if (failure) {
                if (selected != null) {
                    statusText.setText("连接失败");
                    setStatusDot(RED, false);
                }
                String displayMessage = friendlyFailure(message);
                deviceText.setText(displayMessage);
                toast(displayMessage);
            } else if ("连接已断开".equals(message)) {
                toast("连接已断开");
            }
        }
    }

    private static String friendlyFailure(String message) {
        if (message == null) return "连接失败";
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("busy") || lower.contains("read failed")
                || lower.contains("socket might closed") || lower.contains("connection reset")
                || lower.contains("broken pipe")) {
            return "连接失败：耳机可能正被其他 App 占用，请先关闭 Edifier Connect 再重试";
        }
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return "连接失败：耳机没有响应，请确认耳机已开机并在附近";
        }
        if (lower.contains("security") || lower.contains("permission")) {
            return "连接失败：蓝牙权限不足，请检查“附近的设备”权限";
        }
        return message;
    }

    private void toggleDebugCard() {
        if (debugCard == null) return;
        boolean show = debugCard.getVisibility() != View.VISIBLE;
        if (show) buildDebugCard();
        debugCard.animate().cancel();

        if (!motionEnabled()) {
            debugCard.setVisibility(show ? View.VISIBLE : View.GONE);
            debugCard.setAlpha(1f);
            debugCard.setTranslationY(0f);
            if (show) {
                scrollToDebugCard();
                scrollLogToBottomIfFollowing();
            }
        } else if (show) {
            debugCard.setVisibility(View.VISIBLE);
            debugCard.setAlpha(0f);
            debugCard.setTranslationY(dp(8));
            debugCard.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(PANEL_IN_ANIMATION_MS)
                    .setInterpolator(EASE_OUT)
                    .start();
            scrollToDebugCard();
            scrollLogToBottomIfFollowing();
        } else {
            debugCard.animate()
                    .alpha(0f)
                    .translationY(dp(8))
                    .setDuration(PANEL_OUT_ANIMATION_MS)
                    .setInterpolator(EASE_OUT)
                    .withEndAction(() -> {
                        debugCard.setVisibility(View.GONE);
                        debugCard.setAlpha(1f);
                        debugCard.setTranslationY(0f);
                    })
                    .start();
        }
        toast(show ? "调试面板已显示" : "调试面板已隐藏");
    }

    private void queryAll() {
        if (!connected) {
            toast("请先连接耳机");
            return;
        }
        final int generation = ++queryGeneration;
        for (int i = 0; i < QUERY_COMMANDS.length; i++) {
            final int cmd = QUERY_COMMANDS[i];
            ui.postDelayed(() -> {
                if (connected && generation == queryGeneration) {
                    sendCommand(cmd, Protocol.EMPTY);
                }
            }, 180L + i * 330L);
        }
    }

    private void queryBattery() {
        if (!connected) {
            toast("请先连接耳机");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastBatteryQueryAt < BATTERY_QUERY_COOLDOWN_MS) return;
        lastBatteryQueryAt = now;
        sendCommand(Protocol.CMD_BATTERY, Protocol.EMPTY);
        final int generation = queryGeneration;
        ui.postDelayed(() -> {
            if (connected && generation == queryGeneration) {
                sendCommand(Protocol.CMD_DEVICE_STATE, Protocol.EMPTY);
            }
        }, 260);
    }

    private void onShutdownClicked() {
        if (!connected) {
            toast("请先连接耳机");
            return;
        }
        if (!shutdownConfirmPending) {
            shutdownConfirmPending = true;
            final int token = ++shutdownConfirmToken;
            shutdownButton.setText("再次点击确认关机");
            applyShutdownConfirmVisuals();
            ui.postDelayed(() -> {
                if (token == shutdownConfirmToken && shutdownConfirmPending) {
                    resetShutdownButton();
                }
            }, SHUTDOWN_CONFIRM_TIMEOUT_MS);
            return;
        }

        shutdownConfirmPending = false;
        shutdownConfirmToken++;
        shutdownButton.setEnabled(false);
        animateAlpha(shutdownButton, 0.6f);
        shutdownButton.setText("正在关机…");
        sendCommand(Protocol.CMD_SHUTDOWN, Protocol.EMPTY);
        appendLog("SYS", "已发送关机命令");
        toast("关机命令已发送");

        ui.postDelayed(() -> {
            if (connected) resetShutdownButton();
        }, 4000);
    }

    /** Solid error fill for the armed (awaiting second tap) shutdown state. */
    private void applyShutdownConfirmVisuals() {
        if (shutdownButton == null) return;
        animateTextColor(shutdownButton, ON_ERROR);
        animateFillColor(shutdownButton, RED);
        setFillStroke(shutdownButton, 1f, withAlpha(RED, 0x59));
    }

    private void resetShutdownButton() {
        shutdownConfirmPending = false;
        if (shutdownButton == null) return;
        shutdownButton.setText("关闭耳机电源");
        animateTextColor(shutdownButton, RED);
        animateFillColor(shutdownButton, DANGER_FILL);
        setFillStroke(shutdownButton, 1f, withAlpha(RED, 0x59));
        shutdownButton.setEnabled(true);
        animateAlpha(shutdownButton, 1f);
    }

    private void queryAnc() {
        if (connected) sendCommand(Protocol.CMD_ANC_QUERY, Protocol.EMPTY);
    }

    private void sendCommand(int cmd, byte[] payload) {
        if (!connected || spp == null) {
            toast("请先连接耳机");
            return;
        }
        byte[] frame = Protocol.frame(cmd, payload);
        appendLog("TX", Protocol.hex(frame));
        spp.send(frame);
    }

    // --------------------------------------------------------------- frames

    private void handleFrame(Protocol.Frame frame) {
        appendLog("RX", Protocol.hexFrame(
                frame.header, frame.appCode, frame.cmd, frame.payload, frame.crc));
        switch (frame.cmd) {
            case Protocol.CMD_BATTERY:
                parseBatteryD0(frame.payload);
                break;
            case Protocol.CMD_DEVICE_STATE:
                parseDeviceState(frame.payload);
                break;
            case Protocol.CMD_ANC_QUERY:
            case Protocol.CMD_ANC_SET:
                parseAnc(frame.payload);
                break;
            case Protocol.CMD_FUNCTION:
                // Raw D8 payload is already visible in the debug log.
                break;
            case Protocol.CMD_VERSION:
                version = Parsers.version(frame.payload);
                updateInfo();
                break;
            case Protocol.CMD_NAME:
                btName = Protocol.ascii(frame.payload);
                updateInfo();
                break;
            case Protocol.CMD_SCENE_QUERY:
            case Protocol.CMD_SCENE_SET:
                parseScene(frame.payload);
                break;
            case Protocol.CMD_EQ_QUERY:
                appendLog("EQ", Protocol.hex(frame.payload));
                break;
            default:
                break;
        }
    }

    private void parseBatteryD0(byte[] payload) {
        Parsers.Battery result = Parsers.batteryD0(payload, charging);
        if (result != null) setBattery(result.percent, result.charging);
    }

    private void parseDeviceState(byte[] payload) {
        Parsers.Battery result = Parsers.deviceState(payload);
        if (result != null) setBattery(result.percent, result.charging);
    }

    private void setBattery(int percent, boolean isCharging) {
        batteryPercent = Math.max(0, Math.min(100, percent));
        charging = isCharging;
        updateBatteryUi();
    }

    private void updateBatteryUi() {
        if (batteryPill != null) {
            batteryPill.setText(batteryPercent < 0
                    ? "· —" : "· " + batteryPercent + "%" + (charging ? " ⚡" : ""));
            batteryPill.setContentDescription(batteryPercent < 0
                    ? "电量未知，点击刷新" : "电量 " + batteryPercent + "%"
                    + (charging ? "，充电中" : "") + "，点击刷新");
            animateTextColor(batteryPill, MUTED);
            // Only ride along with the title once a level is known.
            batteryPill.setVisibility(connected && batteryPercent >= 0
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void setBatteryVisible(boolean visible) {
        if (batteryPill != null) {
            batteryPill.setVisibility(visible && batteryPercent >= 0
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void parseAnc(byte[] payload) {
        Parsers.Anc parsed = Parsers.anc(payload);
        if (parsed == null) return;

        // Ignore a query response that races an in-flight set; otherwise the
        // old value briefly flips the highlight back before the device applies
        // the new mode.
        if (ancSwitch.pendingValue >= 0 && parsed.value != ancSwitch.pendingValue) return;
        if (parsed.index > 0 && parsed.index != ancIndex) {
            ancIndex = parsed.index;
            rebuildModes();
            saveAncIndex();
        }
        ancSwitch.pendingValue = -1;
        ancValue = parsed.value;
        updateAncUi();
    }

    private void parseScene(byte[] payload) {
        Parsers.Scene parsed = Parsers.scene(payload);
        if (parsed == null) return;
        if (sceneSwitch.pendingValue >= 0) {
            if (parsed.mode != sceneSwitch.pendingValue) return;
            sceneSwitch.pendingValue = -1;
        }
        sceneMode = parsed.mode;
        sceneMenu = parsed.menu;
        updateSceneUi();
    }

    private void saveAncIndex() {
        if (prefs != null) {
            prefs.edit().putInt(PREF_KEY_ANC_INDEX, ancIndex).apply();
        }
    }

    /**
     * Shared follow-up schedule for ANC/scene switches: resend once (some
     * firmware needs a second write), re-query mid-way, then unlock and query
     * again at cooldown end. Every step is dropped once a newer switch (or a
     * disconnect/reconnect, which bumps the token) supersedes this one.
     */
    private void scheduleSwitchSequence(SwitchState state, int token, int pendingValue,
                                        long retryDelayMs, long queryDelayMs, long finishDelayMs,
                                        Runnable resend, Runnable query, Runnable finish) {
        ui.postDelayed(() -> {
            if (token == state.token && state.pendingValue == pendingValue) resend.run();
        }, retryDelayMs);
        ui.postDelayed(() -> {
            if (token == state.token) query.run();
        }, queryDelayMs);
        ui.postDelayed(() -> {
            if (token != state.token) return;
            state.pendingValue = -1;
            finish.run();
            query.run();
        }, finishDelayMs);
    }

    // ------------------------------------------------------------- ANC UI

    private void rebuildModes() {
        if (modeList == null) return;
        modeList.removeAllViews();
        modeRows.clear();

        String[] names = modeNames(ancIndex);
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rowLp.topMargin = dp(8);
                modeList.addView(row, rowLp);
            }
            boolean lastInRow = i % 3 == 2 || i == names.length - 1;
            createModeButton(row, i + 1, names[i], lastInRow);
        }
    }

    /** Builder for the ANC mode grid tiles. */
    private TextView gridButton(String name, boolean lastInRow,
                                View.OnClickListener listener, ViewGroup parent) {
        TextView button = text(name, 13, TEXT, Typeface.BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(12), dp(10), dp(12));
        button.setMinHeight(dp(52));
        button.setBackground(statefulBackground(button, ROW, 16, BORDER, 1f));
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(listener);
        installPressFeedback(button);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(0, 0, lastInRow ? 0 : dp(8), 0);
        parent.addView(button, lp);
        return button;
    }

    /**
     * Builder for one segment of the scene segmented button. Each segment
     * is a fully outlined button; a -1dp right margin on all but the last
     * overlaps the next segment's left stroke so borders merge into shared
     * dividers, like Material's segmented-button group.
     */
    private TextView segmentButton(String name, boolean first, boolean last,
                                   View.OnClickListener listener, ViewGroup parent) {
        TextView button = text(name, 13, TEXT, Typeface.BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(8), dp(12), dp(8), dp(12));
        button.setBackground(statefulBackground(
                button, Color.TRANSPARENT, 20, OUTLINE, 1f));
        GradientDrawable fill = fillDrawables.get(button);
        if (fill != null) {
            float r = dp(20);
            float tl = first ? r : 0f;
            float tr = last ? r : 0f;
            // Corner order: top-left, top-right, bottom-right, bottom-left.
            fill.setCornerRadii(new float[]{tl, tl, tr, tr, tr, tr, tl, tl});
        }
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(listener);
        installPressFeedback(button);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        if (!last) lp.rightMargin = -dp(1);
        parent.addView(button, lp);
        return button;
    }

    private void createModeButton(LinearLayout row, int value, String name, boolean lastInRow) {
        TextView button = gridButton(name, lastInRow, v -> setAnc(value), row);
        modeRows.add(new ModeRow(value, button));
    }

    private void updateAncUi() {
        if (ancCurrent == null) return;
        String prefix = connected ? "当前：" : "上次：";
        ancCurrent.setText(ancValue >= 0 ? prefix + modeName(ancIndex, ancValue) : "未获取");
        if (ancIndexText != null) {
            ancIndexText.setText("ANC 索引 0x" + hex2(ancIndex));
            ancIndexText.setContentDescription("ANC 索引 0x" + hex2(ancIndex) + "，点击修改");
        }

        for (ModeRow row : modeRows) {
            boolean applied = row.value == ancValue;
            boolean newlyApplied = applied && !row.applied;
            row.applied = applied;
            animateFillColor(row.button, applied ? PRIMARY_CONTAINER : ROW,
                    SELECTION_TRANSITION_MS);
            animateTextColor(row.button, applied ? ON_PRIMARY_CONTAINER : TEXT,
                    SELECTION_TRANSITION_MS);
            setFillStroke(row.button, applied ? 1.5f : 1f, applied ? ACCENT : BORDER);
            row.button.setSelected(applied);
            row.button.setContentDescription(row.button.getText()
                    + (applied ? "，已选中" : ""));
            if (newlyApplied) popView(row.button);
        }
        updateInfo();
    }

    private void setAnc(int value) {
        if (!connected) {
            toast("请先连接耳机");
            return;
        }
        // Re-tapping the mode that is already applied should not lock the row
        // for another 2.2 seconds just to send the same command again.
        if (value == ancValue) return;
        long now = SystemClock.elapsedRealtime();
        if (now - ancSwitch.lastSwitchAt < ANC_SWITCH_COOLDOWN_MS) return;
        ancSwitch.lastSwitchAt = now;

        final int token = ++ancSwitch.token;
        final int index = ancIndex;
        ancSwitch.pendingValue = value;
        sendCommand(Protocol.CMD_ANC_SET, new byte[]{(byte) index, (byte) value});
        ancValue = value;
        updateAncUi();
        setModeButtonsEnabled(false);
        showAncSpinner(true);

        // Some firmware needs a second write after switching from OFF.
        scheduleSwitchSequence(ancSwitch, token, value,
                1000L, 1400L, ANC_SWITCH_COOLDOWN_MS,
                () -> sendCommand(Protocol.CMD_ANC_SET, new byte[]{(byte) index, (byte) value}),
                this::queryAnc,
                () -> {
                    showAncSpinner(false);
                    setModeButtonsEnabled(true);
                    updateAncUi();
                });
    }

    private void setModeButtonsEnabled(boolean enabled) {
        for (ModeRow row : modeRows) {
            row.button.setEnabled(enabled);
            boolean active = row.value == ancValue;
            animateAlpha(row.button, enabled || active ? 1f : 0.55f);
        }
    }

    private void showAncSpinner(boolean show) {
        setSpinnerVisible(ancSpinner, show);
        if (show && ancCurrent != null) {
            ancCurrent.setText("切换中…");
        }
    }

    // ------------------------------------------------------------ scene UI

    private void rebuildScenes() {
        if (sceneList == null) return;
        sceneList.removeAllViews();
        sceneRows.clear();
        for (int i = 0; i < SCENE_NAMES.length; i++) {
            createSceneButton(i, SCENE_NAMES[i], i == SCENE_NAMES.length - 1);
        }
    }

    private void createSceneButton(int mode, String name, boolean last) {
        TextView button = segmentButton(name, mode == 0, last, v -> setScene(mode), sceneList);
        sceneRows.add(new SceneRow(mode, name, button));
    }

    private void updateSceneUi() {
        if (sceneCurrent == null) return;
        String prefix = connected ? "当前：" : "上次：";
        sceneCurrent.setText(sceneMode >= 0 ? prefix + sceneName(sceneMode) : "未获取");
        for (SceneRow row : sceneRows) {
            boolean applied = row.mode == sceneMode;
            boolean newlyApplied = applied && !row.applied;
            row.applied = applied;
            animateFillColor(row.button,
                    applied ? SECONDARY_CONTAINER : Color.TRANSPARENT,
                    SELECTION_TRANSITION_MS);
            animateTextColor(row.button,
                    applied ? ON_SECONDARY_CONTAINER : TEXT,
                    SELECTION_TRANSITION_MS);
            // Material segmented buttons mark the selection with a check.
            row.button.setText(applied ? "✓ " + row.name : row.name);
            row.button.setSelected(applied);
            row.button.setContentDescription(row.name
                    + (applied ? "，已选中" : ""));
            if (newlyApplied) popView(row.button);
        }
        updateInfo();
    }

    private void setScene(int mode) {
        if (!connected) {
            toast("请先连接耳机");
            return;
        }
        if (mode == sceneMode) return;
        long now = SystemClock.elapsedRealtime();
        if (now - sceneSwitch.lastSwitchAt < SCENE_SWITCH_COOLDOWN_MS) return;
        sceneSwitch.lastSwitchAt = now;

        final int token = ++sceneSwitch.token;
        sceneSwitch.pendingValue = mode;
        sendCommand(Protocol.CMD_SCENE_SET, new byte[]{(byte) mode});
        sceneMode = mode;
        updateSceneUi();
        setSceneButtonsEnabled(false);
        showSceneSpinner(true);

        scheduleSwitchSequence(sceneSwitch, token, mode,
                700L, 900L, SCENE_SWITCH_COOLDOWN_MS,
                () -> sendCommand(Protocol.CMD_SCENE_SET, new byte[]{(byte) mode}),
                () -> sendCommand(Protocol.CMD_SCENE_QUERY, Protocol.EMPTY),
                () -> {
                    showSceneSpinner(false);
                    setSceneButtonsEnabled(true);
                    updateSceneUi();
                });
    }

    private void setSceneButtonsEnabled(boolean enabled) {
        for (SceneRow row : sceneRows) {
            row.button.setEnabled(enabled);
            boolean active = row.mode == sceneMode;
            animateAlpha(row.button, enabled || active ? 1f : 0.55f);
        }
    }

    private void showSceneSpinner(boolean show) {
        setSpinnerVisible(sceneSpinner, show);
        if (show && sceneCurrent != null) {
            sceneCurrent.setText("切换中…");
        }
    }

    private static String sceneName(int mode) {
        if (mode >= 0 && mode < SCENE_NAMES.length) return SCENE_NAMES[mode];
        return "模式 " + mode;
    }

    private void showAncIndexDialog() {
        EditText input = new EditText(this);
        input.setText(hex2(ancIndex));
        input.setTextColor(TEXT);
        input.setHintTextColor(FAINT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTypeface(Typeface.MONOSPACE);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setKeyListener(DigitsKeyListener.getInstance("0123456789abcdefABCDEFxX"));
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("ANC 索引")
                .setMessage("十六进制，例如 10、1B、2E。连接后设备返回的索引会自动覆盖这里。")
                .setView(input)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> {
            styleDialog(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String raw = input.getText().toString().trim();
                if (raw.startsWith("0x") || raw.startsWith("0X")) {
                    raw = raw.substring(2);
                }
                try {
                    int value = Integer.parseInt(raw, 16);
                    if (value < 1 || value > 0x7F) throw new NumberFormatException();
                    ancIndex = value;
                    saveAncIndex();
                    rebuildModes();
                    updateAncUi();
                    toast("索引已设为 0x" + hex2(ancIndex));
                    dialog.dismiss();
                } catch (Exception e) {
                    input.setError("请输入 01–7F 的十六进制索引");
                }
            });
            input.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                    return true;
                }
                return false;
            });
            input.setSelectAllOnFocus(true);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            input.requestFocus();
        });
        dialog.show();
    }

    private static String[] modeNames(int index) {
        switch (index) {
            case 0x10:
                return MODES_10;
            case 0x1B:
                return MODES_1B;
            case 0x1F:
                return MODES_1F;
            case 0x2E:
                return MODES_2E;
            case 0x2F:
                return MODES_2F;
            default:
                return MODES_DEFAULT;
        }
    }

    private static String modeName(int index, int value) {
        String[] names = modeNames(index);
        if (value >= 1 && value <= names.length) return names[value - 1];
        return "模式 " + value;
    }

    private void updateInfo() {
        if (infoText == null) return;
        String last = connected ? "" : "上次 ";
        StringBuilder sb = new StringBuilder();
        sb.append("名称   ").append(btName.isEmpty() ? "—" : btName).append('\n');
        sb.append("固件   ").append(version.isEmpty() ? "—" : version).append('\n');
        sb.append("协议   SPP v2 · 明文\n");
        sb.append("模式   ").append(sceneMode >= 0 ? last + sceneName(sceneMode) : "—").append('\n');
        sb.append("ANC    0x").append(hex2(ancIndex));
        if (ancValue >= 0) {
            sb.append(" · ").append(last).append(modeName(ancIndex, ancValue));
        } else {
            sb.append(" · 未获取");
        }
        sb.append('\n');
        sb.append("App    ").append(appVersionName.isEmpty() ? "—" : "v" + appVersionName);
        infoText.setText(sb.toString());
    }

    // ------------------------------------------------------------- console

    private void addChip(LinearLayout parent, String label, int cmd) {
        TextView chip = text(label, 10, MUTED, Typeface.BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(11), dp(8), dp(11), dp(8));
        chip.setMinHeight(dp(40));
        chip.setBackground(statefulBackground(chip, ROW, 20, BORDER, 1f));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> sendCommand(cmd, Protocol.EMPTY));
        installPressFeedback(chip);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(7), 0);
        parent.addView(chip, lp);
    }

    private void sendConsole() {
        if (consoleInput == null) return;
        String raw = consoleInput.getText().toString().trim();
        if (raw.isEmpty()) return;

        try {
            String normalized = raw.replace(',', ' ').replace(':', ' ');
            String[] parts = normalized.split("\\s+");
            if (parts.length == 0) return;

            if (parts[0].equalsIgnoreCase("AA")) {
                byte[] frame = new byte[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    frame[i] = (byte) Integer.parseInt(parts[i], 16);
                }
                if (!connected || spp == null) {
                    toast("请先连接耳机");
                    return;
                }
                appendLog("TX", Protocol.hex(frame));
                spp.send(frame);
                return;
            }

            int cmd = Integer.parseInt(parts[0], 16);
            byte[] payload = new byte[Math.max(0, parts.length - 1)];
            for (int i = 1; i < parts.length; i++) {
                payload[i - 1] = (byte) Integer.parseInt(parts[i], 16);
            }
            sendCommand(cmd, payload);
        } catch (NumberFormatException e) {
            toast("请输入十六进制，例如 CC 或 C1 10 03");
        }
    }

    private void appendLog(String tag, String message) {
        if (BuildConfig.DEBUG) Log.d("Fit900NB", tag + "  " + message);
        String line = timeFormat.format(new Date()) + "  " + tag + "  " + message + "\n";
        logs.append(line);
        int cut = 0;
        if (logs.length() > LOG_LIMIT) {
            int newline = logs.indexOf("\n", logs.length() - LOG_LIMIT);
            cut = newline >= 0 ? newline + 1 : logs.length() - LOG_LIMIT;
            logs.delete(0, cut);
        }
        // The debug card is built lazily; before that the buffer above is the
        // only copy, and buildDebugCard() seeds the view from it.
        if (logView == null) return;
        Editable text = (Editable) logView.getText();
        if (cut > 0 && text.length() >= cut) text.delete(0, cut);
        text.append(line);
        // Keep the user's scroll position when they are reading older frames.
        if (logFollow) {
            logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void copyLog() {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        String device = selected == null
                ? "" : "  " + safeName(selected) + " " + safeAddress(selected);
        String header = "Fit900NB" + (appVersionName.isEmpty() ? "" : " v" + appVersionName)
                + device + "\n----- 调试日志 -----\n";
        manager.setPrimaryClip(ClipData.newPlainText("Fit900NB log", header + logs));
        toast("日志已复制");
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    /** Cooldown/token/pending state for one kind of mode switch (ANC or scene). */
    private static final class SwitchState {
        int token;
        int pendingValue = -1;
        long lastSwitchAt;
    }

    private static final class ModeRow {
        final int value;
        final TextView button;
        boolean applied;

        ModeRow(int value, TextView button) {
            this.value = value;
            this.button = button;
        }
    }

    private static final class SceneRow {
        final int mode;
        final String name;
        final TextView button;
        boolean applied;

        SceneRow(int mode, String name, TextView button) {
            this.mode = mode;
            this.name = name;
            this.button = button;
        }
    }
}
