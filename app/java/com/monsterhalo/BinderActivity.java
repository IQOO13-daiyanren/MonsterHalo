package com.monsterhalo;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewParent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 免 root Binder 模式主界面。
 *
 * 视觉和根模式共用 Ui / HaloPreview / Fx / Haptics：同一套深色玻璃卡片、
 * 渐变标题、后盖预览、入场弹簧和按压反馈。能力只暴露官方 JSON 支持的
 * 基础光效、四灯颜色、亮度和速度；没有 Type 0–6、充电状态机和场景配置。
 */
public class BinderActivity extends Activity {

    private static final String[] LAMP_POSITION_NAME = {"左上", "右上", "左下", "右下"};
    // 数据通道 → 界面位置：0=右上，1=左上，2=左下，3=右下。
    private static final int[] LAMP_DISPLAY_ORDER = {1, 0, 2, 3};
    private static final int[] DEFAULT_COLORS = {
            0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF
    };
    private static final int REQ_NOTIF = 7132;
    private static final long APPLY_DEBOUNCE_MS = 180L;
    private static final String STYLE_DRAG_LABEL = "MonsterHaloBinderStyle";

    private Ui ui;
    private SharedPreferences sp;
    private String appVersionLabel;
    private int style;
    private final BinderCustom.Template[] customTpl =
            new BinderCustom.Template[BinderCustom.MAX_TEMPLATES];
    private final BinderCustom.Template[] builtinTpl =
            new BinderCustom.Template[BinderPresets.NAMES.length];
    private final String[] builtinNames = new String[BinderPresets.NAMES.length];
    private final List<Integer> styleOrder = new ArrayList<Integer>();
    private final List<BinderCustom.Segment> multiStages = new ArrayList<BinderCustom.Segment>();
    private BinderCustom.Template multiTemplate = new BinderCustom.Template();
    private boolean multiLoop = true;
    private LinearLayout multiStageRow;
    private TextView multiStageSummary;
    private int brightness = 100;
    private int periodMs = 2000;
    private int count = 8;
    private boolean forever = true;
    private boolean active;
    private final int[] cols = DEFAULT_COLORS.clone();
    private final int[] bright = {100, 100, 100, 100};

    private final List<LinearLayout> styleCells = new ArrayList<LinearLayout>();
    private final WeakHashMap<View, Float> styleSelectK = new WeakHashMap<View, Float>();
    private final WeakHashMap<View, ValueAnimator> styleSelectAnim = new WeakHashMap<View, ValueAnimator>();
    private final List<EntranceChild> effectEntranceChildren =
            new ArrayList<EntranceChild>();
    private final List<ViewGroup> entranceClipGroups = new ArrayList<ViewGroup>();
    private final Handler uiThread = new Handler(Looper.getMainLooper());
    private final Rect previewRect = new Rect();
    private boolean styleDragging;
    private int styleDragToken = -1;
    private List<Integer> styleDragOrder;
    private View styleDragTrash;
    private GradientDrawable styleDragTrashBg;
    private boolean styleDragOverTrash;

    private boolean activityResumed;
    private boolean receiverRegistered;
    private boolean syncingSliders;
    private boolean applyPending;
    private long lastTickAt;
    private boolean entranceRunning;
    private ViewTreeObserver.OnPreDrawListener entrancePreDraw;
    private Runnable entranceEnd;
    private String languageAtCreate;

    private View contentRoot;
    private ScrollView mainScroll;
    private FrameLayout pageHost;
    private LinearLayout pageControl;
    private LinearLayout pageTools;
    private final View[] pageViews = new View[2];
    private final TextView[] pageTabs = new TextView[2];
    private FrameLayout pageTabTrack;
    private View pageTabThumb;
    private ValueAnimator pageTabAnim;
    private int currentPage = 0;
    private View entranceHeader;
    private View entrancePreviewCard;
    private View entrancePowerCard;
    private View entranceEffectCard;
    private View brandTitle;
    private TextView brandSubtitle;
    private View brandStatusChip;
    private View statusDot;
    private GradientDrawable statusDotBg;
    private TextView statusText;
    private TextView settingsBtn;
    private HaloPreview preview;
    private TextView previewCap;
    private ToggleView power;
    private TextView currentStyle;
    private LinearLayout styleRow;
    private LinearLayout lampRow;
    private final TextView[] lampDots = new TextView[4];
    private SeekBar speedSlider;
    private SeekBar brightSlider;
    private SeekBar countSlider;
    private TextView foreverBtn;
    private long autoOffAt;
    private int autoOffSeconds = 1800;
    private View timerCard;
    private SeekBar timerSlider;
    private TextView timerVal;
    private TextView timerCancel;
    private TextView speedVal;
    private TextView brightVal;
    private TextView countVal;
    private TextView footerGreeting;

    private final Runnable applyTask = new Runnable() {
        @Override public void run() {
            applyPending = false;
            if (!active) return;
            if (!BinderService.requestApply(BinderActivity.this)) {
                active = false;
                saveState();
                refreshAll();
                Toast.makeText(BinderActivity.this, Lang.tr("无法启动免 root 服务"), Toast.LENGTH_SHORT).show();
            } else {
                refreshStatus();
            }
        }
    };

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || !BinderService.ACTION_STATE.equals(intent.getAction())) return;
            String error = intent.getStringExtra(BinderService.EXTRA_ERROR);
            // 广播只是触发器，界面状态以已经落盘的 active 为准，避免“刚点熄灭又被旧广播拉回开启”的竞态。
            loadState();
            if (!active) {
                applyPending = false;
                uiThread.removeCallbacks(applyTask);
            }
            refreshAll();
            if (error != null && error.length() > 0) {
                Toast.makeText(BinderActivity.this, error, Toast.LENGTH_LONG).show();
            }
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshStatus();
            if (activityResumed) uiThread.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LangPrefs.init(this);
        languageAtCreate = Lang.tag();
        if (!ModeStore.BINDER.equals(ModeStore.getMode(this))) {
            ModeStore.open(this, ModeStore.getMode(this));
            return;
        }
        Ui.applyTheme(this);
        Ui.applySystemBars(this);
        ui = new Ui(this);
        sp = getSharedPreferences(BinderService.PREFS, MODE_PRIVATE);
        appVersionLabel = HealthPack.appVersionLabel(this);
        loadState();
        buildUi();
        refreshAll();
        prepareEntranceAnimation(b == null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        loadState();
        refreshAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.i("MonsterHalo", "BinderActivity.onResume active=" + active + " running=" + BinderService.isRunning());
        if (languageAtCreate != null && !languageAtCreate.equals(Lang.tag())) {
            recreate();
            return;
        }
        activityResumed = true;
        loadState();
        refreshAll();
        // 选完 Binder 路线进入本页后提示；Root 路线不会进入此页。
        askBatteryOptimizationOnce();
        registerStateReceiver();
        if (!active && sp.getBoolean(BinderService.K_PENDING_STOP, false)) {
            // 上次关闭请求可能在进程被杀/系统回收前没执行完；重新打开时补一次强制停止。
            BinderService.requestStop(this);
        }
        uiThread.removeCallbacks(ticker);
        uiThread.postDelayed(ticker, 1000L);
        updatePreviewAnimation();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        Log.i("MonsterHalo", "BinderActivity.onPause active=" + active + " applyPending=" + applyPending + " running=" + BinderService.isRunning());
        uiThread.removeCallbacks(ticker);
        if (applyPending && active) {
            // 滑动后马上切到后台时，别把最后这次参数变更丢在 180ms 防抖里。
            applyPending = false;
            BinderService.requestApply(this);
        }
        uiThread.removeCallbacks(applyTask);
        unregisterStateReceiver();
        finishEntranceAnimation();
        updatePreviewAnimation();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (currentPage != 0) {
            selectPage(0, true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        finishEntranceAnimation();
        unregisterStateReceiver();
        uiThread.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF && !hasNotificationPermission()) {
            Toast.makeText(this, Lang.tr("通知权限未授予：灯效仍可使用，但常驻通知可能不显示；可在设置里开启"),
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------------- 数据 ----------------

    private void loadState() {
        if (sp == null) sp = getSharedPreferences(BinderService.PREFS, MODE_PRIVATE);
        style = BinderService.loadStyle(sp);
        brightness = BinderEffect.clamp(sp.getInt(BinderService.K_BRIGHT, 100), 1, 100);
        periodMs = BinderEffect.clamp(sp.getInt(BinderService.K_SPEED, 2000), 100, 3000);
        count = BinderEffect.clamp(sp.getInt(BinderService.K_COUNT, 8), 1, 50);
        forever = sp.getBoolean(BinderService.K_FOREVER, true);
        autoOffAt = sp.getLong(BinderService.K_AUTO_OFF_AT, 0);
        autoOffSeconds = Math.max(60, Math.min(7200, sp.getInt(BinderService.K_AUTO_OFF_SECONDS, 1800)));
        active = sp.getBoolean(BinderService.K_ACTIVE, false);
        for (int i = 0; i < 4; i++) {
            int c = sp.getInt(BinderService.K_COLOR_PREFIX + i, DEFAULT_COLORS[i]);
            cols[i] = 0xFF000000 | (c & 0x00FFFFFF);
            bright[i] = brightness;
        }
        loadCustomTemplates();
        loadBuiltinOverrides();
        loadStyleOrder();
        loadMultiStages();
    }

    private void loadMultiStages() {
        multiStages.clear();
        multiStages.addAll(BinderCustom.parseSpec(sp.getString("multi_stage_spec", "")));
        multiLoop = sp.getBoolean("multi_loop", true);
        rebuildMultiTemplate();
    }

    private void rebuildMultiTemplate() {
        BinderCustom.Template t = new BinderCustom.Template();
        t.name = BinderPresets.MULTI_NAME;
        t.segs = new ArrayList<BinderCustom.Segment>();
        for (BinderCustom.Segment s : multiStages) if (s != null) t.segs.add(s.copy());
        multiTemplate = t;
    }

    private void saveMultiStages() {
        sp.edit().putString("multi_stage_spec", BinderCustom.formatSpec(multiStages))
                .putBoolean("multi_loop", multiLoop).apply();
        rebuildMultiTemplate();
    }

    private void loadCustomTemplates() {
        for (int slot = 0; slot < BinderCustom.MAX_TEMPLATES; slot++) {
            String spec = sp.getString("custom_style_" + slot + "_spec", "");
            if (spec == null || spec.length() == 0) {
                customTpl[slot] = null;
                continue;
            }
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (segs.isEmpty()) {
                customTpl[slot] = null;
                continue;
            }
            BinderCustom.Template t = new BinderCustom.Template();
            t.segs = segs;
            String n = sp.getString("custom_style_" + slot + "_name", "");
            t.name = (n == null || n.length() == 0) ? Lang.tr("自制 ") + (slot + 1) : n;
            customTpl[slot] = t;
        }
    }

    private void loadBuiltinOverrides() {
        for (int i = 0; i < builtinTpl.length; i++) {
            if (BinderPresets.isReplacedStyle(i)) {
                // 被替换的旧模板（含旧底层动作）不再沿用用户旧覆盖。
                builtinNames[i] = "";
                builtinTpl[i] = null;
                continue;
            }
            String n = sp.getString("builtin_style_" + i + "_name", "");
            builtinNames[i] = n == null ? "" : n;
            String spec = sp.getString("builtin_style_" + i + "_spec", "");
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (segs.isEmpty()) {
                builtinTpl[i] = null;
                continue;
            }
            BinderCustom.Template t = new BinderCustom.Template();
            t.segs = segs;
            t.name = styleName(i);
            builtinTpl[i] = t;
        }
    }

    private void loadStyleOrder() {
        styleOrder.clear();
        boolean hasOrder = sp.contains("style_order");
        String raw = sp.getString("style_order", "");
        if (raw != null && raw.length() > 0) {
            for (String part : raw.split(",")) {
                try {
                    int idx = Integer.parseInt(part.trim());
                    if (isValidStyleIndex(idx) && !styleOrder.contains(Integer.valueOf(idx))) {
                        styleOrder.add(Integer.valueOf(idx));
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (!hasOrder) {
            for (int i = 0; i < BinderPresets.NAMES.length; i++) {
                if (!styleOrder.contains(Integer.valueOf(i))) styleOrder.add(Integer.valueOf(i));
            }
        }
        for (int slot = 0; slot < customTpl.length; slot++) {
            int idx = BinderPresets.NAMES.length + slot;
            if (customTpl[slot] != null && !styleOrder.contains(Integer.valueOf(idx))) {
                styleOrder.add(Integer.valueOf(idx));
            }
        }
        for (int k = BinderPresets.KPL_STYLE_START;
             k < BinderPresets.KPL_STYLE_START + BinderPresets.KPL_STYLE_COUNT; k++) {
            if (!styleOrder.contains(Integer.valueOf(k))) styleOrder.add(Integer.valueOf(k));
        }
        if (styleOrder.isEmpty()) {
            for (int i = 0; i < BinderPresets.NAMES.length; i++) {
                styleOrder.add(Integer.valueOf(i));
            }
        }
    }

    private boolean isValidStyleIndex(int idx) {
        return (idx >= 0 && idx < BinderPresets.NAMES.length) || isCustomStyle(idx)
                || BinderPresets.isKplStyle(idx) || BinderPresets.isMultiStyle(idx);
    }

    private void ensureStyleInOrder(int idx) {
        if (isValidStyleIndex(idx) && !styleOrder.contains(Integer.valueOf(idx))) {
            styleOrder.add(Integer.valueOf(idx));
        }
    }

    private void removeStyleFromOrder(int idx) {
        styleOrder.remove(Integer.valueOf(idx));
    }

    private boolean isBuiltinStyle(int idx) {
        return idx >= 0 && idx < BinderPresets.NAMES.length;
    }

    private boolean hasTemplate(int idx) {
        if (BinderPresets.isKplStyle(idx)) return false;
        if (BinderPresets.isMultiStyle(idx)) return !multiStages.isEmpty();
        if (idx >= 0 && idx < BinderPresets.NAMES.length) return builtinTpl[idx] != null;
        return isCustomStyle(idx);
    }

    private BinderCustom.Template templateFor(int idx) {
        if (BinderPresets.isMultiStyle(idx)) return multiTemplate.segs.isEmpty() ? null : multiTemplate;
        if (idx >= 0 && idx < BinderPresets.NAMES.length) {
            if (builtinTpl[idx] != null) return builtinTpl[idx];
            if (idx >= BinderPresets.NEW_START) {
                return BinderPresets.templateForStyle(idx, cols, brightness, periodMs, count);
            }
            return null;
        }
        return isCustomStyle(idx) ? customTpl[styleSlot(idx)] : null;
    }

    private boolean isBuiltinEdited(int idx) {
        return idx >= 0 && idx < BinderPresets.NAMES.length && builtinTpl[idx] != null;
    }

    private boolean isCustomStyle(int idx) {
        int slot = idx - BinderPresets.NAMES.length;
        return slot >= 0 && slot < BinderCustom.MAX_TEMPLATES && customTpl[slot] != null;
    }

    private int clampStyleAny(int idx) {
        if (idx < 0) return 0;
        if (BinderPresets.isKplStyle(idx) || BinderPresets.isMultiStyle(idx)) return idx;
        if (idx < BinderPresets.NAMES.length) return BinderPresets.clampStyle(idx);
        if (isCustomStyle(idx)) return idx;
        return 0;
    }

    private String styleName(int idx) {
        if (BinderPresets.isKplStyle(idx)) return BinderPresets.kplName(idx);
        if (BinderPresets.isMultiStyle(idx)) return BinderPresets.MULTI_NAME;
        if (idx >= 0 && idx < BinderPresets.NAMES.length) {
            String n = builtinNames[idx];
            if (n != null && n.length() > 0) return n;
            return Lang.tr(BinderPresets.NAMES[idx]);
        }
        if (isCustomStyle(idx)) return customTpl[idx - BinderPresets.NAMES.length].name;
        return Lang.tr(BinderPresets.NAMES[0]);
    }

    private int styleSlot(int idx) {
        return idx - BinderPresets.NAMES.length;
    }

    private interface IntSetter { void set(int v); }

    private void bindTemplateInt(EditText et, final int min, final int max,
                                 final IntSetter setter, final Runnable after) {
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                try {
                    int v = Integer.parseInt(s.toString().trim());
                    if (v < min || v > max) return;
                    setter.set(v);
                    if (after != null) after.run();
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void refreshCustomPreview(HaloPreview pv, BinderCustom.Template tpl) {
        if (pv == null || tpl == null) return;
        if (tpl.segs == null || tpl.segs.isEmpty()) {
            pv.setState(cols, bright, 11, 1000, 0);
            return;
        }
        int[] shown = BinderCustom.previewColors(tpl.segs);
        int b = tpl.segs.get(0).brightness;
        int[] ba = {b, b, b, b};
        pv.setState(shown, ba, BinderCustom.previewMode(tpl.segs),
                BinderCustom.previewPeriod(tpl.segs), 0);
    }

    private void showCustomManager() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(6));
        final AlertDialog[] holder = new AlertDialog[1];
        for (int slot = 0; slot < customTpl.length; slot++) {
            if (customTpl[slot] == null) continue;
            final int s = slot;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            row.setBackground(ui.round(Ui.INSET, 12));
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = ui.text(customTpl[slot].name, 13f, Ui.TEXT);
            name.setTypeface(Ui.MEDIUM);
            head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView copy = ui.text(Lang.tr("复制"), 11.5f, Ui.PINK);
            copy.setPadding(ui.dp(8), ui.dp(5), ui.dp(4), ui.dp(5));
            copy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    copyBinderConfig(s);
                }
            });
            head.addView(copy);
            TextView del = ui.text(Lang.tr("删除"), 11.5f, Ui.SUB);
            del.setPadding(ui.dp(8), ui.dp(5), ui.dp(4), ui.dp(5));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    final String name = customTpl[s] == null ? "" : customTpl[s].name;
                    if (holder[0] != null) holder[0].dismiss();
                    confirmDeleteStyle(BinderPresets.NAMES.length + s, name);
                }
            });
            head.addView(del);
            row.addView(head);
            TextView sum = ui.text(BinderCustom.summary(customTpl[slot].segs), 10f, Ui.FAINT);
            sum.setSingleLine(true);
            sum.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(sum, ui.lp(-1, -2, 3, 0));
            attachCardTap(row, Haptics.LIGHT);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (holder[0] != null) holder[0].dismiss();
                    if (customTpl[s] != null) openCustomEditor(s, customTpl[s].copy());
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(8);
            box.addView(row, lp);
        }
        TextView add = ui.chip(Lang.tr("新建自制光效"), true);
        add.setTextSize(12.5f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int free = -1;
                for (int i = 0; i < customTpl.length; i++) {
                    if (customTpl[i] == null) { free = i; break; }
                }
                if (free < 0) {
                    Toast.makeText(BinderActivity.this, Lang.tr("最多保存 8 个自制光效"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (holder[0] != null) holder[0].dismiss();
                openCustomEditor(free, BinderCustom.newTemplate(cols));
            }
        });
        attachTap(add, Haptics.MEDIUM);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        alp.topMargin = ui.dp(12);
        box.addView(add, alp);
        TextView importCode = ui.chip(Lang.tr("导入配置码"), false);
        importCode.setTextSize(12f);
        importCode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                showImportBinderCodeDialog();
            }
        });
        attachTap(importCode, Haptics.LIGHT);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        ilp.topMargin = ui.dp(8);
        box.addView(importCode, ilp);
        TextView reset = ui.chip(Lang.tr("恢复默认模块"), false);
        reset.setTextSize(12f);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
                confirmRestoreDefaultStyles();
            }
        });
        attachTap(reset, Haptics.LIGHT);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        rlp.topMargin = ui.dp(8);
        box.addView(reset, rlp);
        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("自制光效"))
                .setView(sv)
                .setNegativeButton(Lang.tr("关闭"), null)
                .create();
        holder[0] = d;
        d.show();
        Ui.applyDialogBlur(d);
    }

    private void copyBinderConfig(int slot) {
        if (slot < 0 || slot >= customTpl.length || customTpl[slot] == null) return;
        String code = BinderCodeCodec.encode(customTpl[slot].name, customTpl[slot].segs);
        if (code.length() == 0) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            Toast.makeText(this, Lang.tr("剪贴板不可用"), Toast.LENGTH_SHORT).show();
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("Monster Halo Binder 配置码", code));
        Toast.makeText(this, Lang.tr("配置码已复制，发给对方粘贴导入"),
                Toast.LENGTH_SHORT).show();
    }

    private void showImportBinderCodeDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(Lang.tr("粘贴 MH1B:... 配置码"));
        input.setHintTextColor(Ui.FAINT);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(12f);
        input.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        input.setBackground(ui.round(Ui.INSET, 10));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("导入配置码"))
                .setView(input)
                .setPositiveButton(Lang.tr("导入"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.show();
        Ui.applyDialogBlur(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        BinderCodeCodec.Decoded dec =
                                BinderCodeCodec.decode(input.getText().toString());
                        if (dec == null) {
                            Toast.makeText(BinderActivity.this,
                                    Lang.tr("配置码无效或不是本软件的配置码"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!importBinderDecoded(dec)) return;
                        d.dismiss();
                    }
                });
    }

    private boolean importBinderDecoded(BinderCodeCodec.Decoded dec) {
        int free = -1;
        for (int i = 0; i < customTpl.length; i++) {
            if (customTpl[i] == null) { free = i; break; }
        }
        if (free < 0) {
            Toast.makeText(this, Lang.tr("最多保存 8 个自制光效"),
                    Toast.LENGTH_SHORT).show();
            return false;
        }
        BinderCustom.Template t = new BinderCustom.Template();
        t.name = dec.name == null || dec.name.length() == 0
                ? Lang.tr("自制 ") + (free + 1) : dec.name;
        t.segs = dec.segs;
        sp.edit()
                .putString("custom_style_" + free + "_spec",
                        BinderCustom.formatSpec(t.segs))
                .putString("custom_style_" + free + "_name", t.name)
                .apply();
        customTpl[free] = t;
        style = BinderPresets.NAMES.length + free;
        ensureStyleInOrder(style);
        saveState();
        buildStyleGrid();
        refreshAll();
        if (active) scheduleApply();
        Toast.makeText(this, Lang.tr("已导入自制光效：") + t.name,
                Toast.LENGTH_SHORT).show();
        return true;
    }

    private void styleChip(TextView t, boolean primary) {
        if (t == null) return;
        ui.styleChip(t, primary);
    }

    private EditText customNumberInput(String hint, int value, int maxLen) {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setHint(hint);
        et.setHintTextColor(Ui.FAINT);
        et.setTextSize(11f);
        et.setTextColor(Ui.TEXT);
        et.setGravity(Gravity.CENTER);
        et.setPadding(ui.dp(2), 0, ui.dp(2), 0);
        et.setBackground(ui.round(Ui.INSET, 8));
        et.setText(String.valueOf(value));
        return et;
    }

    private Integer parseSmallInt(String s, int min, int max) {
        try {
            int v = Integer.parseInt(s == null ? "" : s.trim());
            if (v < min || v > max) return null;
            return v;
        } catch (Exception e) {
            return null;
        }
    }

    private void openCustomEditor(final int slot, final BinderCustom.Template working) {
        openEditor(slot, -1, working, false);
    }

    private void openBuiltinEditor(final int style, final BinderCustom.Template working) {
        openEditor(-1, style, working, false);
    }

    private void openMultiEditor() {
        openEditor(-1, -1, multiTemplate.copy(), true);
    }

    private void openEditor(final int slot, final int builtinStyle,
                            final BinderCustom.Template working, final boolean multi) {
        final boolean existing = multi ? !multiStages.isEmpty()
                : (builtinStyle >= 0 ? builtinTpl[builtinStyle] != null : customTpl[slot] != null);
        final String defaultName = multi ? Lang.tr("多段编排") : (builtinStyle >= 0
                ? Lang.tr(BinderPresets.NAMES[builtinStyle]) : Lang.tr("自制 ") + (slot + 1));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(4));

        final HaloPreview pv = new HaloPreview(this);
        box.addView(pv, new LinearLayout.LayoutParams(-1, ui.dp(140)));
        refreshCustomPreview(pv, working);

        final EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText(working.name == null || working.name.length() == 0
                ? defaultName : working.name);
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(Lang.tr("光效名字"));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                working.name = s.toString().trim();
            }
        });
        box.addView(nameInput, ui.lp(-1, -2, 6, 4));

        final EditText[] periodInputs = new EditText[working.segs.size()];
        final EditText[] countInputs = new EditText[working.segs.size()];
        final EditText[] brightInputs = new EditText[working.segs.size()];
        final TextView[] durationLabels = new TextView[working.segs.size()];

        for (int si = 0; si < working.segs.size(); si++) {
            final int segIdx = si;
            final BinderCustom.Segment seg = working.segs.get(si);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            card.setBackground(ui.round(Ui.INSET, 12));

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = ui.text(Lang.tr("段 ") + (si + 1), 12.5f, Ui.TEXT);
            title.setTypeface(Ui.MEDIUM);
            head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView dur = ui.text("", 10f, Ui.SUB);
            durationLabels[si] = dur;
            head.addView(dur);
            if (working.segs.size() > 1) {
                TextView del = ui.text(Lang.tr("删段"), 11f, Ui.SUB);
                del.setPadding(ui.dp(8), ui.dp(4), ui.dp(2), ui.dp(4));
                del.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        working.segs.remove(segIdx);
                        if (holderDialog[0] != null) holderDialog[0].dismiss();
                        openEditor(slot, builtinStyle, working, multi);
                    }
                });
                head.addView(del);
            }
            card.addView(head);

            LinearLayout typeRow = new LinearLayout(this);
            typeRow.setOrientation(LinearLayout.HORIZONTAL);
            final TextView[] kindChips = new TextView[7];
            int[][] kindRows = {{0, 1, 2, 3}, {4, 5, 6}};
            for (int[] kr : kindRows) {
                LinearLayout oneRow = new LinearLayout(this);
                oneRow.setOrientation(LinearLayout.HORIZONTAL);
                for (int k : kr) {
                    final int kind = k;
                    TextView chip = ui.chip(BinderCustom.kindName(k), false);
                    chip.setTextSize(10.5f);
                    chip.setPadding(ui.dp(2), 0, ui.dp(2), 0);
                    kindChips[k] = chip;
                    styleChip(chip, seg.kind == k);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            seg.kind = kind;
                            for (int q = 0; q < 7; q++) styleChip(kindChips[q], seg.kind == q);
                            refreshCustomPreview(pv, working);
                        }
                    });
                    LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, ui.dp(32), 1f);
                    klp.leftMargin = k == kr[0] ? 0 : ui.dp(4);
                    oneRow.addView(chip, klp);
                }
                card.addView(oneRow, ui.lp(-1, -2, 4, 3));
            }

            LinearLayout colorRow = new LinearLayout(this);
            colorRow.setOrientation(LinearLayout.HORIZONTAL);
            colorRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView cLab = ui.text(Lang.tr("四色"), 10.5f, Ui.SUB);
            colorRow.addView(cLab, new LinearLayout.LayoutParams(ui.dp(34), -2));
            for (int j = 0; j < 4; j++) {
                final int ci = j;
                final TextView sw = new TextView(this);
                sw.setBackground(ui.round(seg.colors[j], 8));
                sw.setContentDescription(Lang.tr("第") + (j + 1) + Lang.tr("灯颜色"));
                sw.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        ColorPicker picker = new ColorPicker(BinderActivity.this,
                                seg.colors[ci], false,
                                new ColorPicker.OnPick() {
                                    @Override public void onPick(int c) {
                                        seg.colors[ci] = 0xFF000000 | (c & 0x00FFFFFF);
                                        sw.setBackground(ui.round(seg.colors[ci], 8));
                                        refreshCustomPreview(pv, working);
                                    }
                                }, null);
                        picker.show();
                    }
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ui.dp(30), 1f);
                clp.leftMargin = j == 0 ? 0 : ui.dp(4);
                colorRow.addView(sw, clp);
            }
            card.addView(colorRow, ui.lp(-1, -2, 4, 4));

            LinearLayout numHead = new LinearLayout(this);
            numHead.setOrientation(LinearLayout.HORIZONTAL);
            String[] nl = {Lang.tr("周期ms"), Lang.tr("次数"), Lang.tr("亮度")};
            for (int j = 0; j < 3; j++) {
                TextView l = ui.text(nl[j], 9f, Ui.FAINT);
                l.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j > 0) llp.leftMargin = ui.dp(4);
                numHead.addView(l, llp);
            }
            card.addView(numHead, ui.lp(-1, -2, 4, 0));

            LinearLayout numRow = new LinearLayout(this);
            numRow.setOrientation(LinearLayout.HORIZONTAL);
            final EditText pInput = customNumberInput("100-3000", seg.periodMs, 4);
            final EditText nInput = customNumberInput("1-50", seg.count, 2);
            final EditText bInput = customNumberInput("1-100", seg.brightness, 3);
            periodInputs[si] = pInput;
            countInputs[si] = nInput;
            brightInputs[si] = bInput;
            Runnable refreshDur = new Runnable() {
                @Override public void run() {
                    dur.setText(String.format(java.util.Locale.CHINA, Lang.tr("%.1f 秒"),
                            seg.periodMs * seg.count / 1000f));
                    refreshCustomPreview(pv, working);
                }
            };
            bindTemplateInt(pInput, 100, 3000, new IntSetter() {
                @Override public void set(int v) { seg.periodMs = v; }
            }, refreshDur);
            bindTemplateInt(nInput, 1, 50, new IntSetter() {
                @Override public void set(int v) { seg.count = v; }
            }, refreshDur);
            bindTemplateInt(bInput, 1, 100, new IntSetter() {
                @Override public void set(int v) { seg.brightness = v; }
            }, refreshDur);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            nlp.leftMargin = ui.dp(4);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            blp.leftMargin = ui.dp(4);
            numRow.addView(pInput, plp);
            numRow.addView(nInput, nlp);
            numRow.addView(bInput, blp);
            card.addView(numRow, ui.lp(-1, -2, 4, 4));
            dur.setText(String.format(java.util.Locale.CHINA, Lang.tr("%.1f 秒"),
                    seg.periodMs * seg.count / 1000f));

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
            cardLp.topMargin = ui.dp(8);
            box.addView(card, cardLp);
        }

        if (working.segs.size() < BinderCustom.MAX_SEGMENTS) {
            TextView addSeg = ui.chip(Lang.tr("＋添加一段"), false);
            addSeg.setTextSize(11.5f);
            addSeg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    BinderCustom.Segment ns = new BinderCustom.Segment();
                    ns.colors = BinderEffect.copyColors(cols);
                    working.segs.add(ns);
                    if (holderDialog[0] != null) holderDialog[0].dismiss();
                    openEditor(slot, builtinStyle, working, multi);
                }
            });
            attachTap(addSeg, Haptics.LIGHT);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, ui.dp(34));
            alp.topMargin = ui.dp(8);
            box.addView(addSeg, alp);
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(multi ? Lang.tr("编辑多段编排")
                        : (builtinStyle >= 0 ? Lang.tr("编辑内置光效")
                        : (existing ? Lang.tr("编辑自制光效") : Lang.tr("新建自制光效"))))
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        holderDialog[0] = d;
        d.show();
        Ui.applyDialogBlur(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String n = nameInput.getText().toString().trim();
                        if (n.length() > 20) {
                            Toast.makeText(BinderActivity.this, Lang.tr("名字最多 20 个字"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (working.segs.isEmpty()) {
                            Toast.makeText(BinderActivity.this, Lang.tr("至少保留一段"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        for (int i = 0; i < working.segs.size(); i++) {
                            Integer p = parseSmallInt(periodInputs[i].getText().toString(), 100, 3000);
                            Integer c = parseSmallInt(countInputs[i].getText().toString(), 1, 50);
                            Integer b = parseSmallInt(brightInputs[i].getText().toString(), 1, 100);
                            if (p == null || c == null || b == null) {
                                Toast.makeText(BinderActivity.this,
                                        Lang.tr("周期 100–3000ms；次数 1–50；亮度 1–100"),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                            working.segs.get(i).periodMs = p;
                            working.segs.get(i).count = c;
                            working.segs.get(i).brightness = b;
                        }
                        String spec = BinderCustom.formatSpec(working.segs);
                        if (BinderCustom.parseSpec(spec).isEmpty()) {
                            Toast.makeText(BinderActivity.this, Lang.tr("模板数据不合法"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (multi) {
                            multiStages.clear();
                            for (BinderCustom.Segment s : working.segs) if (s != null) multiStages.add(s.copy());
                            working.name = Lang.tr("多段编排");
                            saveMultiStages();
                            style = BinderPresets.MULTI_STYLE;
                            saveState();
                            buildStyleGrid();
                            refreshAll();
                            if (active) scheduleApply();
                            Toast.makeText(BinderActivity.this,
                                    Lang.tr("已保存多段编排"), Toast.LENGTH_SHORT).show();
                        } else if (builtinStyle >= 0) {
                            boolean defaultNameHit = n.length() == 0 || n.equals(defaultName);
                            builtinNames[builtinStyle] = defaultNameHit ? "" : n;
                            working.name = defaultNameHit ? defaultName : n;
                            sp.edit().putString("builtin_style_" + builtinStyle + "_spec", spec)
                                    .putString("builtin_style_" + builtinStyle + "_name",
                                            builtinNames[builtinStyle]).apply();
                            builtinTpl[builtinStyle] = working.copy();
                            style = builtinStyle;
                            ensureStyleInOrder(style);
                            saveState();
                            buildStyleGrid();
                            refreshAll();
                            if (active) scheduleApply();
                            Toast.makeText(BinderActivity.this,
                                    Lang.tr("已保存内置光效：") + working.name, Toast.LENGTH_SHORT).show();
                        } else {
                            working.name = n.length() == 0 ? Lang.tr("自制 ") + (slot + 1) : n;
                            sp.edit().putString("custom_style_" + slot + "_spec", spec)
                                    .putString("custom_style_" + slot + "_name", working.name).apply();
                            customTpl[slot] = working.copy();
                            style = BinderPresets.NAMES.length + slot;
                            ensureStyleInOrder(style);
                            saveState();
                            buildStyleGrid();
                            refreshAll();
                            if (active) scheduleApply();
                            Toast.makeText(BinderActivity.this,
                                    Lang.tr("已保存自制光效：") + working.name, Toast.LENGTH_SHORT).show();
                        }
                        d.dismiss();
                    }
                });
    }

    private final AlertDialog[] holderDialog = new AlertDialog[1];

    private void saveState() {
        if (sp == null) return;
        SharedPreferences.Editor e = sp.edit();
        e.putInt(BinderService.K_STYLE, style);
        e.putInt(BinderService.K_STYLE_VERSION, BinderService.STYLE_VERSION);
        e.putInt(BinderService.K_BRIGHT, brightness);
        e.putInt(BinderService.K_SPEED, periodMs);
        e.putInt(BinderService.K_COUNT, count);
        e.putBoolean(BinderService.K_FOREVER, forever);
        e.putLong(BinderService.K_AUTO_OFF_AT, autoOffAt);
        e.putInt(BinderService.K_AUTO_OFF_SECONDS, autoOffSeconds);
        e.putBoolean(BinderService.K_ACTIVE, active);
        for (int i = 0; i < 4; i++) e.putInt(BinderService.K_COLOR_PREFIX + i, cols[i]);
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < styleOrder.size(); i++) {
            if (i > 0) order.append(',');
            order.append(styleOrder.get(i));
        }
        e.putString("style_order", order.toString());
        e.apply();
    }

    private void selectStyle(int idx) {
        idx = clampStyleAny(idx);
        if (idx == style) return;
        style = idx;
        if (!isContinuous()) autoOffAt = 0;
        if (BinderPresets.isKplStyle(idx)) {
            active = false;
            saveState();
            refreshStyleCells();
            refreshLamps();
            refreshPreview();
            updateValueLabels();
            startKpl(BinderPresets.kplSubtype(idx));
            return;
        }
        saveState();
        refreshStyleCells();
        refreshLamps();
        refreshPreview();
        updateValueLabels();
        scheduleApply();
    }

    private void setPower(boolean on) {
        if (BinderPresets.isKplStyle(style)) {
            if (power != null) power.setChecked(active);
            if (on) startKpl(BinderPresets.kplSubtype(style));
            else KplService.stop(this);
            return;
        }
        if (active == on) {
            if (power != null) power.setChecked(active);
            refreshStatus();
            return;
        }
        active = on;
        saveState();
        refreshAll();
        if (on) {
            requestApplyNow();
            askNotificationOnce();
        } else {
            applyPending = false;
            uiThread.removeCallbacks(applyTask);
            BinderService.requestStop(this);
        }
    }

    private void requestApplyNow() {
        uiThread.removeCallbacks(applyTask);
        if (!BinderService.requestApply(this)) {
            active = false;
            saveState();
            refreshAll();
            Toast.makeText(this, Lang.tr("无法启动免 root 服务：") + BinderService.lastError(),
                    Toast.LENGTH_LONG).show();
        } else {
            refreshStatus();
        }
    }

    private void scheduleApply() {
        if (!active) return;
        applyPending = true;
        uiThread.removeCallbacks(applyTask);
        uiThread.postDelayed(applyTask, APPLY_DEBOUNCE_MS);
    }

    private void askNotificationOnce() {
        if (Build.VERSION.SDK_INT < 33 || hasNotificationPermission()) return;
        if (sp.getBoolean(BinderService.K_NOTIF_ASKED, false)) return;
        sp.edit().putBoolean(BinderService.K_NOTIF_ASKED, true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** 系统会冻结后台进程；Binder 的前台服务被冻结后续播和唤醒锁都会被停。 */
    private void askBatteryOptimizationOnce() {
        if (Build.VERSION.SDK_INT < 23) return;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        if (sp.getBoolean("battery_asked_done", false)) return;
        sp.edit().putBoolean("battery_asked_done", true).apply();
        new AlertDialog.Builder(this)
                .setTitle(Lang.tr("建议开启电池白名单"))
                .setMessage(Lang.tr("Binder 的多段切换和固定次数需要后台继续运行，建议允许「忽略电池优化」。不开启也可以，单段持续循环可能仍能自己亮；之后可在 设置 → 后台运行 里再开启。"))
                .setPositiveButton(Lang.tr("去设置"), (d, w) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Throwable t) {
                        try {
                            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .setNegativeButton(Lang.tr("暂不开启"), null)
                .show();
    }

    // ---------------- 界面 ----------------

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        mainScroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(false);
        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int scrollX, int scrollY,
                                                 int oldScrollX, int oldScrollY) {
                updatePreviewAnimation();
            }
        });
        sv.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                                 int oldLeft, int oldTop, int oldRight, int oldBottom) {
                updatePreviewAnimation();
            }
        });

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(new AuroraBackground());
        shell.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        if (Build.VERSION.SDK_INT >= 35) {
            shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    mainScroll.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return insets;
                }
            });
        }

        // Binder has no More page: everything lives on one short Halo page.
        LinearLayout page = newPage();
        contentRoot = page;
        entranceHeader = header();
        page.addView(entranceHeader, ui.lp(-1, -2, 0, 18));

        LinearLayout utilityRow = new LinearLayout(this);
        utilityRow.setOrientation(LinearLayout.HORIZONTAL);
        utilityRow.setGravity(Gravity.END);
        settingsBtn = ui.chip(Lang.tr("设置"), false);
        settingsBtn.setTextSize(13f);
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(BinderActivity.this, SettingsActivity.class));
            }
        });
        attachTap(settingsBtn, Haptics.MEDIUM);
        utilityRow.addView(settingsBtn, new LinearLayout.LayoutParams(-2, ui.dp(40)));
        page.addView(utilityRow, ui.lp(-1, -2, 0, 8));

        entrancePreviewCard = previewCard();
        page.addView(entrancePreviewCard, ui.lp(-1, -2, 0, 8));
        previewCap = ui.text("", 12f, Ui.SUB);
        previewCap.setGravity(Gravity.CENTER);
        page.addView(previewCap, ui.lp(-1, -2, 0, 12));
        entrancePowerCard = powerCard();
        page.addView(entrancePowerCard, ui.lp(-1, -2, 0, 12));
        entranceEffectCard = effectCard();
        page.addView(entranceEffectCard, ui.lp(-1, -2, 0, 0));
        timerCard = timerCard();
        page.addView(timerCard, ui.lp(-1, -2, 12, 12));
        page.addView(multiStageCard(), ui.lp(-1, -2, 0, 12));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setGravity(Gravity.CENTER);
        TextView fBrand = ui.text("Monster Halo · Binder", 10.5f, Ui.FAINT);
        fBrand.setGravity(Gravity.CENTER);
        foot.addView(fBrand);
        TextView fVer = ui.text(Lang.tr("版本 ") + (appVersionLabel == null ? "" : appVersionLabel),
                10f, Ui.FAINT);
        fVer.setGravity(Gravity.CENTER);
        foot.addView(fVer, ui.lp(-1, -2, 3, 0));
        footerGreeting = ui.text(FooterGreeting.text(), 10.5f, Ui.SUB);
        footerGreeting.setGravity(Gravity.CENTER);
        foot.addView(footerGreeting, ui.lp(-1, -2, 6, 0));
        page.addView(foot, ui.lp(-1, -2, 22, 0));


        sv.addView(page, new ViewGroup.LayoutParams(-1, -2));
        setContentView(shell);
    }

    private void revealPage(final View page) {
        if (page == null || !ValueAnimator.areAnimatorsEnabled()) return;
        page.setAlpha(0f);
        page.setTranslationY(ui.dp(30));
        page.setScaleX(0.94f);
        page.setScaleY(0.94f);
        page.post(new Runnable() {
            @Override public void run() {
                page.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                        .setDuration(400L)
                        .setInterpolator(new DecelerateInterpolator(1.7f))
                        .start();
            }
        });
    }

    private LinearLayout newPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ui.dp(18), ui.dp(22), ui.dp(18), ui.dp(36));
        return page;
    }

    private void buildPageTabs(LinearLayout topBar) {
        pageTabTrack = new FrameLayout(this);
        pageTabTrack.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Ui.INSET);
        trackBg.setCornerRadius(ui.dp(20));
        pageTabTrack.setBackground(trackBg);

        pageTabThumb = new View(this);
        pageTabThumb.setBackground(ui.glassPillBg());
        pageTabTrack.addView(pageTabThumb, new FrameLayout.LayoutParams(0, ui.dp(44)));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        final String[] labels = {Lang.tr("光环"), Lang.tr("更多")};
        for (int i = 0; i < 2; i++) {
            final int index = i;
            TextView tab = pageTabLabel(labels[i]);
            tab.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectPage(index, true);
                }
            });
            tab.setContentDescription(labels[i]);
            pageTabs[i] = tab;
            tabs.addView(tab, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        }
        pageTabTrack.addView(tabs, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, ui.dp(44)));
        pageTabTrack.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                                 int oldLeft, int oldTop, int oldRight, int oldBottom) {
                positionPageThumb(false);
            }
        });
        topBar.addView(pageTabTrack, new LinearLayout.LayoutParams(0, ui.dp(50), 1f));

        settingsBtn = ui.chip(Lang.tr("设置"), false);
        settingsBtn.setTextSize(13f);
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(BinderActivity.this, SettingsActivity.class));
            }
        });
        attachTap(settingsBtn, Haptics.MEDIUM);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, ui.dp(40));
        slp.leftMargin = ui.dp(8);
        topBar.addView(settingsBtn, slp);
    }

    private TextView pageTabLabel(String label) {
        TextView tab = ui.text(label, 13.5f, Ui.SUB);
        tab.setGravity(Gravity.CENTER);
        tab.setSingleLine(true);
        tab.setTypeface(Ui.MEDIUM);
        tab.setClickable(true);
        Fx.pressable(tab, Haptics.LIGHT, Fx.STYLE_SMALL);
        return tab;
    }

    private void selectPage(int index, boolean animate) {
        if (index < 0 || index >= 2 || pageHost == null) return;
        currentPage = index;
        for (int i = 0; i < 2; i++) {
            if (pageViews[i] == null) continue;
            pageViews[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            if (pageTabs[i] != null) {
                pageTabs[i].setSelected(i == index);
                pageTabs[i].setTextColor(i == index ? Ui.TEXT : Ui.SUB);
            }
        }
        positionPageThumb(animate);
        if (mainScroll != null) mainScroll.scrollTo(0, 0);
        View page = pageViews[index];
        if (animate && ValueAnimator.areAnimatorsEnabled()) {
            page.animate().cancel();
            page.setAlpha(0f);
            page.setTranslationY(ui.dp(14));
            page.animate().alpha(1f).translationY(0f)
                    .setDuration(280L)
                    .setInterpolator(new DecelerateInterpolator(1.8f))
                    .start();
        } else if (page != null) {
            page.setAlpha(1f);
            page.setTranslationY(0f);
        }
        updatePreviewAnimation();
    }

    private void positionPageThumb(boolean animate) {
        if (pageTabTrack == null || pageTabThumb == null) return;
        int inner = pageTabTrack.getWidth() - pageTabTrack.getPaddingLeft()
                - pageTabTrack.getPaddingRight();
        if (inner <= 0) return;
        int width = inner / 2;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pageTabThumb.getLayoutParams();
        if (lp.width != width) {
            lp.width = width;
            pageTabThumb.setLayoutParams(lp);
        }
        float target = currentPage * (float) width;
        if (pageTabAnim != null) {
            pageTabAnim.cancel();
            pageTabAnim = null;
        }
        if (!animate || Math.abs(pageTabThumb.getTranslationX() - target) < 0.5f) {
            pageTabThumb.setTranslationX(target);
            return;
        }
        ValueAnimator anim = ValueAnimator.ofFloat(pageTabThumb.getTranslationX(), target);
        anim.setDuration(260L);
        anim.setInterpolator(new DecelerateInterpolator(1.8f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                pageTabThumb.setTranslationX((Float) animation.getAnimatedValue());
            }
        });
        pageTabAnim = anim;
        anim.start();
    }

    private View pageHero(String title, String subtitle) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView t = ui.text(title, 30f, Ui.TEXT);
        t.setTypeface(Ui.BLACK);
        t.setLetterSpacing(-0.03f);
        head.addView(t);
        View accent = new View(this);
        GradientDrawable accentBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        accentBg.setCornerRadius(ui.dp(2));
        accent.setBackground(accentBg);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ui.dp(38), ui.dp(3));
        alp.topMargin = ui.dp(10);
        head.addView(accent, alp);
        TextView sub = ui.text(subtitle, 12.5f, Ui.SUB);
        sub.setLetterSpacing(0.015f);
        head.addView(sub, ui.lp(-1, -2, 5, 0));
        return head;
    }

    private View header() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(ui.dp(2), 0, ui.dp(2), 0);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setBaselineAligned(true);
        titleRow.setGravity(Gravity.CENTER);
        TextView first = ui.text("Monster ", 40f, Ui.TEXT);
        first.setTypeface(Ui.BLACK);
        first.setLetterSpacing(-0.035f);
        TextView second = ui.text("Halo", 40f, Ui.TEXT);
        second.setTypeface(Ui.BLACK);
        second.setLetterSpacing(-0.035f);
        Ui.gradient(second, new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        titleRow.addView(first);
        titleRow.addView(second);
        brandTitle = titleRow;
        hero.addView(titleRow);

        TextView sub = ui.text(DeviceModel.current(), 13f, Ui.SUB);
        sub.setLetterSpacing(0.015f);
        sub.setGravity(Gravity.CENTER);
        brandSubtitle = sub;
        hero.addView(sub, ui.lp(-2, -2, 4, 0));
        TextView tagline = ui.text(Lang.tr("把光环的控制权还给用户"), 10.5f, Ui.FAINT);
        tagline.setLetterSpacing(0.01f);
        tagline.setGravity(Gravity.CENTER);
        hero.addView(tagline, ui.lp(-2, -2, 3, 0));

        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(ui.glassPillBg());
        chip.setPadding(ui.dp(10), ui.dp(6), ui.dp(12), ui.dp(6));
        brandStatusChip = chip;

        statusDot = new View(this);
        statusDotBg = new GradientDrawable();
        statusDotBg.setShape(GradientDrawable.OVAL);
        statusDotBg.setColor(Ui.FAINT);
        statusDot.setBackground(statusDotBg);
        chip.addView(statusDot, new LinearLayout.LayoutParams(ui.dp(7), ui.dp(7)));

        statusText = ui.text(Lang.tr("未点亮"), 11f, Ui.SUB);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-2, -2);
        stp.leftMargin = ui.dp(6);
        chip.addView(statusText, stp);

        hero.addView(chip, ui.lp(-2, -2, 14, 0));
        return hero;
    }

    private View previewCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // 手机本体保持原样，但不再套白底卡片：直接悬浮在 Aurora 背景上。
        card.setBackground(null);

        preview = new HaloPreview(this);
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.setOnLamp(new HaloPreview.OnLamp() {
            @Override public void onLamp(int i) {
                pickColor(i);
            }
        });
        card.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private View powerCard() {
        LinearLayout card = ui.card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(ui.title(Lang.tr("光环"), 16.5f, Ui.TEXT));
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        power = new ToggleView(this);
        power.setChecked(active);
        power.setContentDescription(Lang.tr("光环开关"));
        power.setOnChange(new ToggleView.OnChange() {
            @Override public void on(boolean on) {
                setPower(on);
            }
        });
        attachCardTap(power, Haptics.MEDIUM);
        row.addView(power);

        card.addView(row);
        return card;
    }

    private View kplCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("KPL 灯效")), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(ui.text(Lang.tr("系统游戏预设"), 12f, Ui.PINK));
        card.addView(head);
        card.addView(ui.text(Lang.tr("KPL 1/2 是混合节奏，KPL 3 是单流动"), 10f, Ui.SUB),
                ui.lp(-1, -2, 6, 0));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 1; i <= 3; i++) {
            final int subtype = i;
            TextView b = ui.chip("KPL " + i, false);
            b.setTextSize(12f);
            b.setOnClickListener(v -> startKpl(subtype));
            attachTap(b, Haptics.LIGHT);
            row.addView(b, ui.lp(0, ui.dp(40), 0, i < 3 ? 8 : 0));
        }
        card.addView(row, ui.lp(-1, -2, 8, 0));
        TextView stop = ui.chip(Lang.tr("停止 KPL"), false);
        stop.setTextSize(12f);
        stop.setOnClickListener(v -> {
            KplService.stop(BinderActivity.this);
            Toast.makeText(BinderActivity.this, Lang.tr("KPL 灯效已停止"), Toast.LENGTH_SHORT).show();
        });
        card.addView(stop, ui.lp(-1, ui.dp(38), 6, 0));
        return card;
    }

    private void startKpl(final int subtype) {
        Toast.makeText(this, Lang.tr("正在切换 KPL…"), Toast.LENGTH_SHORT).show();
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                if (BinderService.isRunning()) {
                    BinderService.stopForRouteSwitch(app);
                    for (int i = 0; i < 20 && BinderService.isRunning(); i++) {
                        try { Thread.sleep(100L); } catch (InterruptedException e) { break; }
                    }
                }
                KplService.start(app, subtype);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(BinderActivity.this, Lang.tr("KPL 灯效已启动"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }, "kpl-binder-switch").start();
    }

    private boolean isContinuous() {
        if (BinderPresets.isKplStyle(style)) return false;
        if (BinderPresets.isMultiStyle(style)) return multiLoop;
        return forever;
    }

    private View timerCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("定时")), new LinearLayout.LayoutParams(0, -2, 1f));
        timerVal = ui.text("", 12.5f, Ui.PINK);
        timerVal.setTypeface(Ui.MEDIUM);
        head.addView(timerVal);
        card.addView(head);
        card.addView(ui.text(Lang.t("到点自动熄灭", "Automatically turn off at this time"),
                11.5f, Ui.SUB), ui.lp(-1, -2, 8, 0));
        timerSlider = ui.slider(7140, Math.max(0, Math.min(7140, autoOffSeconds - 60)),
                Lang.tr("定时关闭时间"));
        timerSlider.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                autoOffSeconds = Math.max(60, Math.min(7200, progress + 60));
                autoOffAt = System.currentTimeMillis() + autoOffSeconds * 1000L;
                saveState();
                refreshTimerUi();
                if (active) scheduleApply();
            }
        });
        card.addView(timerSlider, ui.lp(-1, -2, 8, 0));
        timerCancel = ui.text(Lang.tr("取消定时"), 12f, Ui.PINK);
        timerCancel.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), ui.dp(4));
        timerCancel.setOnClickListener(v -> {
            autoOffAt = 0;
            saveState();
            refreshTimerUi();
            if (active) scheduleApply();
        });
        card.addView(timerCancel, ui.lp(-1, -2, 6, 0));
        return card;
    }

    private void refreshTimerUi() {
        if (timerCard == null) return;
        boolean show = isContinuous();
        timerCard.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        if (timerSlider != null) {
            int p = Math.max(0, Math.min(7140, autoOffSeconds - 60));
            if (timerSlider.getProgress() != p) timerSlider.setProgress(p);
        }
        if (timerVal != null) {
            if (autoOffAt > System.currentTimeMillis()) {
                timerVal.setText(android.text.format.DateFormat.getTimeFormat(this)
                        .format(new java.util.Date(autoOffAt)) + Lang.tr(" 自动关"));
            } else {
                timerVal.setText(Lang.tr("未开启"));
            }
        }
        if (timerCancel != null) {
            timerCancel.setVisibility(autoOffAt > System.currentTimeMillis()
                    ? View.VISIBLE : View.GONE);
        }
    }

    private View multiStageCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("多段编排")), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView loop = ui.text(multiLoop ? Lang.tr("循环 · 开") : Lang.tr("循环 · 关"), 12f, Ui.SUB);
        loop.setBackground(ui.round(Ui.CARD_HI, 14));
        loop.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        loop.setOnClickListener(v -> {
            multiLoop = !multiLoop;
            if (!multiLoop) autoOffAt = 0;
            loop.setText(multiLoop ? Lang.tr("循环 · 开") : Lang.tr("循环 · 关"));
            saveMultiStages();
            saveState();
            refreshAll();
            if (BinderPresets.isMultiStyle(style) && active) scheduleApply();
        });
        attachTap(loop, Haptics.LIGHT);
        head.addView(loop);
        card.addView(head);

        multiStageSummary = ui.text("", 12f, Ui.SUB);
        card.addView(multiStageSummary, ui.lp(-1, -2, 10, 0));
        multiStageRow = new LinearLayout(this);
        multiStageRow.setOrientation(LinearLayout.VERTICAL);
        card.addView(multiStageRow, ui.lp(-1, -2, 8, 0));

        TextView add = ui.chip(Lang.tr("+ 添加一段"), false);
        add.setTextSize(12.5f);
        add.setOnClickListener(v -> {
            if (multiStages.size() >= BinderCustom.MAX_SEGMENTS) {
                Toast.makeText(BinderActivity.this, Lang.tr("最多 8 段"), Toast.LENGTH_SHORT).show();
                return;
            }
            BinderCustom.Segment seg = new BinderCustom.Segment();
            seg.kind = 1;
            seg.colors = BinderEffect.copyColors(cols);
            multiStages.add(seg);
            saveMultiStages();
            style = BinderPresets.MULTI_STYLE;
            saveState();
            refreshAll();
            if (active) scheduleApply();
        });
        attachTap(add, Haptics.MEDIUM);
        card.addView(add, ui.lp(-1, ui.dp(40), 10, 0));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView edit = ui.chip(Lang.tr("编辑多段编排"), false);
        edit.setTextSize(12.5f);
        edit.setOnClickListener(v -> openMultiEditor());
        attachTap(edit, Haptics.LIGHT);
        TextView play = ui.chip(Lang.tr("▶ 播放多段编排"), true);
        play.setTextSize(12.5f);
        play.setOnClickListener(v -> {
            if (multiStages.isEmpty()) {
                Toast.makeText(BinderActivity.this, Lang.tr("先添加至少一段"), Toast.LENGTH_SHORT).show();
                return;
            }
            style = BinderPresets.MULTI_STYLE;
            active = true;
            saveState();
            refreshAll();
            requestApplyNow();
        });
        attachTap(play, Haptics.MEDIUM);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        lp2.leftMargin = ui.dp(6);
        actions.addView(edit, lp1);
        actions.addView(play, lp2);
        card.addView(actions, ui.lp(-1, -2, 8, 0));

        buildMultiStageCard();
        return card;
    }

    private void buildMultiStageCard() {
        if (multiStageRow == null) return;
        multiStageRow.removeAllViews();
        if (multiStages.isEmpty()) {
            multiStageSummary.setText(Lang.tr("还没有多段。长按预设，选择“增加至多段编排”。"));
            return;
        }
        multiStageSummary.setText(multiStages.size() + Lang.tr(" 段 · ") + BinderPresets.MULTI_NAME);
        for (int i = 0; i < multiStages.size(); i++) {
            final int idx = i;
            final BinderCustom.Segment seg = multiStages.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(10), ui.dp(8), ui.dp(6), ui.dp(8));
            row.setBackground(ui.round(Ui.INSET, 15));
            View sw = new View(this);
            GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, seg.colors);
            sg.setCornerRadius(ui.dp(3));
            sw.setBackground(sg);
            row.addView(sw, new LinearLayout.LayoutParams(ui.dp(4), ui.dp(26)));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.addView(ui.text((idx + 1) + "  " + BinderCustom.kindName(seg.kind), 13.5f, Ui.TEXT));
            String sec = String.format(java.util.Locale.CHINA, Lang.tr("%.1f 秒"),
                    seg.periodMs * seg.count / 1000f);
            txt.addView(ui.text(seg.periodMs + "ms×" + seg.count + " · " + sec, 10.5f, Ui.FAINT));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            tlp.leftMargin = ui.dp(10);
            row.addView(txt, tlp);
            TextView del = ui.text("✕", 15f, Ui.FAINT);
            del.setPadding(ui.dp(12), ui.dp(4), ui.dp(10), ui.dp(4));
            del.setOnClickListener(v -> {
                multiStages.remove(idx);
                saveMultiStages();
                if (multiStages.isEmpty() && BinderPresets.isMultiStyle(style)) {
                    style = 0;
                }
                saveState();
                refreshAll();
                if (active) scheduleApply();
            });
            row.addView(del);
            row.setOnClickListener(v -> openMultiEditor());
            multiStageRow.addView(row, ui.lp(-1, ui.dp(52), 0, 6));
        }
    }

    private View effectCard() {
        LinearLayout card = ui.card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("光效")), new LinearLayout.LayoutParams(0, -2, 1f));
        currentStyle = ui.text("", 12.5f, Ui.PINK);
        currentStyle.setTypeface(Ui.MEDIUM);
        head.addView(currentStyle);
        card.addView(head);

        TextView customBtn = ui.chip(Lang.tr("自制光效"), false);
        customBtn.setTextSize(12.5f);
        customBtn.setContentDescription(Lang.tr("自制光效，打开 Binder 自定义模板"));
        customBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showCustomManager();
            }
        });
        attachTap(customBtn, Haptics.LIGHT);
        card.addView(customBtn, ui.lp(-1, ui.dp(38), 10, 2));

        styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.VERTICAL);
        styleRow.setOnDragListener(new View.OnDragListener() {
            @Override public boolean onDrag(View view, DragEvent event) {
                return onStyleGridDrag(event);
            }
        });
        card.addView(styleRow, ui.lp(-1, -2, 10, 0));
        buildStyleGrid();


        card.addView(ui.divider());

        LinearLayout sHead = new LinearLayout(this);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);
        sHead.addView(ui.label(Lang.tr("速度")), new LinearLayout.LayoutParams(0, -2, 1f));
        speedVal = ui.text("", 12.5f, Ui.SUB);
        sHead.addView(speedVal);
        card.addView(sHead);

        SeekBar speed = ui.slider(2900,
                Math.max(0, Math.min(2900, periodMs - 100)), Lang.tr("灯效周期"));
        speedSlider = speed;
        speed.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (syncingSliders) return;
                periodMs = progress + 100;
                if (fromUser) tick();
                updateValueLabels();
                setSliderState(s, speedText());
                refreshPreview();
                saveState();
                scheduleApply();
            }
        });
        card.addView(speed, ui.lp(-1, -2, 8, 0));

        card.addView(ui.divider());

        LinearLayout nHead = new LinearLayout(this);
        nHead.setOrientation(LinearLayout.HORIZONTAL);
        nHead.setGravity(Gravity.CENTER_VERTICAL);
        nHead.addView(ui.label(Lang.tr("循环次数")), new LinearLayout.LayoutParams(0, -2, 1f));
        countVal = ui.text("", 12.5f, Ui.SUB);
        nHead.addView(countVal);
        card.addView(nHead);

        SeekBar countBar = ui.slider(49, Math.max(0, Math.min(49, count - 1)), Lang.tr("循环次数"));
        countSlider = countBar;
        countBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (syncingSliders) return;
                count = progress + 1;
                if (fromUser) tick();
                updateValueLabels();
                setSliderState(s, count + Lang.tr(" 次"));
                saveState();
                scheduleApply();
            }
        });
        card.addView(countBar, ui.lp(-1, -2, 8, 0));

        TextView foreverChip = ui.chip(Lang.tr("持续循环"), false);
        foreverBtn = foreverChip;
        foreverChip.setTextSize(12.5f);
        foreverChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                forever = !forever;
                if (!forever) autoOffAt = 0;
                tick();
                updateValueLabels();
                syncSliders();
                saveState();
                refreshAll();
                scheduleApply();
            }
        });
        attachTap(foreverChip, Haptics.LIGHT);
        LinearLayout.LayoutParams foreverLp =
                new LinearLayout.LayoutParams(-1, ui.dp(38));
        foreverLp.topMargin = ui.dp(10);
        card.addView(foreverChip, foreverLp);
        syncCountControls();

        card.addView(ui.divider());

        LinearLayout cHead = new LinearLayout(this);
        cHead.setOrientation(LinearLayout.HORIZONTAL);
        cHead.setGravity(Gravity.CENTER_VERTICAL);
        cHead.addView(ui.label(Lang.tr("颜色")), new LinearLayout.LayoutParams(0, -2, 1f));
        cHead.addView(ui.text(Lang.tr("四灯独立"), 12.5f, Ui.SUB));
        card.addView(cHead);

        lampRow = new LinearLayout(this);
        lampRow.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(lampRow, ui.lp(-1, -2, 14, 0));
        buildLamps();

        LinearLayout colorActions = new LinearLayout(this);
        colorActions.setOrientation(LinearLayout.HORIZONTAL);
        TextView same = ui.chip(Lang.tr("四灯同色"), false);
        same.setTextSize(12.5f);
        same.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (hasTemplate(style)) {
                    Toast.makeText(BinderActivity.this,
                            Lang.tr("这个模块使用模板内的四色；长按编辑参数里改色"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (style >= BinderPresets.FIXED_START) {
                    Toast.makeText(BinderActivity.this,
                            Lang.tr("这个光效使用固定配色；切回前 7 个基础光效可改四灯颜色"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                int c = cols[LAMP_DISPLAY_ORDER[0]];
                for (int i = 0; i < 4; i++) cols[i] = c;
                refreshLamps();
                saveState();
                refreshPreview();
                scheduleApply();
            }
        });
        attachTap(same, Haptics.LIGHT);
        TextView reset = ui.chip(Lang.tr("重置颜色"), false);
        reset.setTextSize(12.5f);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                resetColors();
            }
        });
        attachTap(reset, Haptics.LIGHT);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ui.dp(38), 1f);
        half.leftMargin = ui.dp(3);
        half.rightMargin = ui.dp(3);
        colorActions.addView(same, half);
        colorActions.addView(reset, new LinearLayout.LayoutParams(0, ui.dp(38), 1f));
        card.addView(colorActions, ui.lp(-1, -2, 12, 0));

        card.addView(ui.divider());

        LinearLayout bHead = new LinearLayout(this);
        bHead.setOrientation(LinearLayout.HORIZONTAL);
        bHead.setGravity(Gravity.CENTER_VERTICAL);
        bHead.addView(ui.label(Lang.tr("亮度")), new LinearLayout.LayoutParams(0, -2, 1f));
        brightVal = ui.text("", 12.5f, Ui.SUB);
        bHead.addView(brightVal);
        card.addView(bHead);

        SeekBar bs = ui.slider(99, Math.max(0, Math.min(99, brightness - 1)), Lang.tr("整体亮度"));
        brightSlider = bs;
        bs.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (syncingSliders) return;
                brightness = progress + 1;
                for (int i = 0; i < 4; i++) bright[i] = brightness;
                if (fromUser) tick();
                updateValueLabels();
                setSliderState(s, brightness + "%");
                refreshPreview();
                saveState();
                scheduleApply();
            }
        });
        card.addView(bs, ui.lp(-1, -2, 8, 0));

        return card;
    }

    private void buildStyleGrid() {
        renderStyleGrid(styleOrder, -1);
    }

    private String styleHint(int idx) {
        if (BinderPresets.isKplStyle(idx)) return BinderPresets.kplHint(idx);
        if (BinderPresets.isMultiStyle(idx)) return BinderCustom.summary(multiStages);
        BinderCustom.Template t = templateFor(idx);
        if (idx >= 0 && idx < BinderPresets.NAMES.length) {
            if (builtinTpl[idx] == null) return Lang.tr(BinderPresets.HINTS[idx]);
            if (t != null) return BinderCustom.summary(t.segs);
        }
        if (t != null) return BinderCustom.summary(t.segs);
        return "";
    }

    private void renderStyleGrid(List<Integer> indices, int placeholder) {
        styleRow.removeAllViews();
        styleCells.clear();
        int per = 4;
        int total = indices == null ? 0 : indices.size();
        int rows = (total + per - 1) / per;
        for (int r = 0; r < rows; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < per; c++) {
                int pos = r * per + c;
                if (pos >= total) {
                    addStyleBlank(line);
                    continue;
                }
                final int idx = indices.get(pos).intValue();
                if (idx == placeholder) {
                    addStyleBlank(line);
                    continue;
                }
                String cellName = styleName(idx);
                final StyleCell cell = new StyleCell(idx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(ui.dp(3), ui.dp(4), ui.dp(3), ui.dp(4));
                cell.setTag(Integer.valueOf(idx));
                BinderCustom.Template gradientTpl = templateFor(idx);
                cell.gradient = gradientTpl != null
                        ? BinderCustom.previewColors(gradientTpl.segs)
                        : BinderPresets.gradientForStyle(idx);

                TextView n = ui.text(cellName, 13f, 0xFFFFFFFF);
                n.setTypeface(Ui.MEDIUM);
                n.setGravity(Gravity.CENTER);
                n.setSingleLine(false);
                n.setMaxLines(2);
                n.setEllipsize(null);
                n.setShadowLayer(2f, 0f, 1f, 0x99000000);
                cell.addView(n);
                TileGradient.apply(cell, cell.gradient, 0f, ui);

                attachCardTap(cell, Haptics.LIGHT);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        selectStyle(idx);
                    }
                });
                cell.setContentDescription(cellName + Lang.tr("，长按管理"));

                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(0, ui.dp(60), 1f);
                int m = ui.dp(3);
                lp.setMargins(m, m, m, m);
                line.addView(cell, lp);
                styleCells.add(cell);
            }
            styleRow.addView(line);
        }
    }

    private void addStyleBlank(LinearLayout line) {
        View blank = new View(this);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, ui.dp(60), 1f);
        int m = ui.dp(3);
        lp.setMargins(m, m, m, m);
        line.addView(blank, lp);
    }

    /** 长按不动后进入模块菜单；长按后拖动则排序。 */
    private final class StyleCell extends LinearLayout {
        final int styleIndex;
        final int touchSlop;
        int[] gradient;
        boolean fingerDown;
        boolean longPressed;
        boolean dragStarted;
        boolean dragFailed;
        float downRawX;
        float downRawY;

        final Runnable longPressRunnable = new Runnable() {
            @Override public void run() {
                if (!fingerDown || longPressed || dragStarted) return;
                longPressed = true;
                Fx.noteLongPress(StyleCell.this);
                Haptics.tap(BinderActivity.this, Haptics.HEAVY);
                setDisallowIntercept(true);
            }
        };

        StyleCell(int styleIndex) {
            super(BinderActivity.this);
            this.styleIndex = styleIndex;
            touchSlop = ViewConfiguration.get(BinderActivity.this).getScaledTouchSlop();
            setLongClickable(false);
        }

        private void setDisallowIntercept(boolean disallow) {
            ViewParent p = getParent();
            if (p != null) p.requestDisallowInterceptTouchEvent(disallow);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                fingerDown = true;
                longPressed = false;
                dragStarted = false;
                dragFailed = false;
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                removeCallbacks(longPressRunnable);
                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout());
                return super.onTouchEvent(e);
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - downRawX;
                float dy = e.getRawY() - downRawY;
                boolean moved = dx * dx + dy * dy > touchSlop * touchSlop;
                if (longPressed) {
                    if (!dragStarted && !dragFailed && moved) {
                        removeCallbacks(longPressRunnable);
                        if (startStyleDrag(this, styleIndex)) dragStarted = true;
                        else dragFailed = true;
                    }
                    return true;
                }
                if (fingerDown && moved) removeCallbacks(longPressRunnable);
                return super.onTouchEvent(e);
            }
            if (action == MotionEvent.ACTION_UP) {
                removeCallbacks(longPressRunnable);
                boolean wasLong = longPressed;
                boolean wasDrag = dragStarted;
                fingerDown = false;
                longPressed = false;
                dragStarted = false;
                dragFailed = false;
                setDisallowIntercept(false);
                if (wasLong) {
                    setPressed(false);
                    if (!wasDrag) showStyleMenu(styleIndex);
                    return true;
                }
                return super.onTouchEvent(e);
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                removeCallbacks(longPressRunnable);
                fingerDown = false;
                longPressed = false;
                dragStarted = false;
                dragFailed = false;
                setDisallowIntercept(false);
                return super.onTouchEvent(e);
            }
            return super.onTouchEvent(e);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(longPressRunnable);
            fingerDown = false;
            longPressed = false;
            dragStarted = false;
            dragFailed = false;
            super.onDetachedFromWindow();
        }
    }

    private void ensureStyleDragTrash() {
        if (styleDragTrash == null) {
            FrameLayout panel = new FrameLayout(this);
            panel.setElevation(ui.dp(12));
            panel.setClickable(false);
            panel.setFocusable(false);
            panel.setLongClickable(false);
            panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            panel.setAlpha(0f);
            styleDragTrashBg = new GradientDrawable();
            panel.setBackground(styleDragTrashBg);
            TrashIconView icon = new TrashIconView(this);
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                    ui.dp(38), ui.dp(38), Gravity.CENTER);
            panel.addView(icon, iconLp);
            panel.setOnDragListener(new View.OnDragListener() {
                @Override public boolean onDrag(View view, DragEvent event) {
                    return onStyleTrashDrag(event);
                }
            });
            styleDragTrash = panel;
        }
        ViewGroup content = findViewById(android.R.id.content);
        if (content instanceof FrameLayout && styleDragTrash.getParent() == null) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(80),
                    Gravity.BOTTOM);
            ((FrameLayout) content).addView(styleDragTrash, lp);
        }
    }

    private void showStyleDragTrash() {
        ensureStyleDragTrash();
        if (styleDragTrash != null) {
            styleDragTrash.setVisibility(View.VISIBLE);
            styleDragTrash.setAlpha(1f);
        }
        styleStyleDragTrash(false);
    }

    private void hideStyleDragTrash() {
        if (styleDragTrash != null) styleDragTrash.setAlpha(0f);
        styleDragOverTrash = false;
    }

    private void styleStyleDragTrash(boolean hover) {
        if (styleDragTrashBg != null) {
            styleDragTrashBg.setColor(0xFFFF0000);
        }
    }

    private boolean onStyleTrashDrag(DragEvent event) {
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_STARTED) {
            return isStyleDrag(event);
        }
        if (action == DragEvent.ACTION_DRAG_ENTERED) {
            if (styleDragging) {
                styleDragOverTrash = true;
                styleStyleDragTrash(true);
            }
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_EXITED) {
            styleDragOverTrash = false;
            styleStyleDragTrash(false);
            return true;
        }
        if (action == DragEvent.ACTION_DROP) {
            if (styleDragging) dropStyleOnTrash();
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_ENDED) {
            styleDragOverTrash = false;
            styleStyleDragTrash(false);
            return true;
        }
        return true;
    }

    private void dropStyleOnTrash() {
        if (!styleDragging) return;
        final int token = styleDragToken;
        final String name = styleName(token);
        cancelStyleDrag();
        confirmDeleteStyle(token, name);
    }

    private void showStyleMenu(final int idx) {
        if (isFinishing() || isDestroyed() || BinderPresets.isKplStyle(idx)
                || BinderPresets.isMultiStyle(idx)) return;
        final boolean builtin = idx >= 0 && idx < BinderPresets.NAMES.length;
        final boolean canReset = builtin && (builtinTpl[idx] != null
                || (builtinNames[idx] != null && builtinNames[idx].length() > 0));
        final List<String> items = new ArrayList<String>();
        items.add(Lang.tr("重命名"));
        items.add(Lang.tr("编辑参数"));
        if (canReset) items.add(Lang.tr("恢复此模块默认"));
        final int addAt = items.size();
        items.add(Lang.tr("增加至多段编排"));
        final int deleteAt = items.size();
        items.add(Lang.tr("删除"));
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(styleName(idx))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) showRenameStyleDialog(idx);
                        else if (which == 1) editStyle(idx);
                        else if (canReset && which == 2) resetBuiltinStyle(idx);
                        else if (which == addAt) addStyleToMulti(idx);
                        else if (which == deleteAt) confirmDeleteStyle(idx, styleName(idx));
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null);
        AlertDialog d = b.create();
        d.show();
        Ui.applyDialogBlur(d);
    }

    private void addStyleToMulti(final int idx) {
        if (BinderPresets.isKplStyle(idx) || BinderPresets.isMultiStyle(idx)) return;
        List<BinderCustom.Segment> add = new ArrayList<BinderCustom.Segment>();
        BinderCustom.Template t = templateFor(idx);
        if (t != null && !t.segs.isEmpty()) {
            for (BinderCustom.Segment s : t.segs) if (s != null) add.add(s.copy());
        } else if (idx >= 0 && idx < BinderPresets.FIXED_START) {
            BinderCustom.Segment s = new BinderCustom.Segment();
            s.kind = idx;
            s.periodMs = periodMs;
            s.count = count;
            s.brightness = brightness;
            s.colors = BinderPresets.colorsForStyle(idx, cols);
            add.add(s);
        }
        if (add.isEmpty()) {
            Toast.makeText(this, Lang.tr("这个预设不能加入多段编排"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (multiStages.size() + add.size() > BinderCustom.MAX_SEGMENTS) {
            Toast.makeText(this, Lang.tr("多段编排最多 8 段"), Toast.LENGTH_SHORT).show();
            return;
        }
        multiStages.addAll(add);
        saveMultiStages();
        style = BinderPresets.MULTI_STYLE;
        saveState();
        refreshAll();
        if (active) scheduleApply();
        Toast.makeText(this, Lang.tr("已加入多段编排"), Toast.LENGTH_SHORT).show();
    }

    private void showRenameStyleDialog(final int idx) {
        final boolean builtin = idx >= 0 && idx < BinderPresets.NAMES.length;
        if (!builtin && !isCustomStyle(idx)) return;
        final String defaultName = builtin ? Lang.tr(BinderPresets.NAMES[idx])
                : Lang.tr("自制 ") + (styleSlot(idx) + 1);
        final String currentName = styleName(idx);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(4));
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(currentName);
        input.setSelectAllOnFocus(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        input.setHint(defaultName);
        input.setHintTextColor(Ui.FAINT);
        input.setTextSize(14f);
        input.setTextColor(Ui.TEXT);
        input.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        input.setBackground(ui.round(Ui.INSET, 10));
        box.addView(input, ui.lp(-1, -2, 8, 0));
        TextView help = ui.text(Lang.tr("留空恢复默认名字（") + defaultName + Lang.tr("）"), 11f, Ui.SUB);
        box.addView(help, ui.lp(-1, -2, 8, 0));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("重命名模块"))
                .setView(box)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        Ui.applyDialogBlur(d);
        input.requestFocus();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String n = input.getText().toString().trim();
                        if (n.length() > 20) {
                            Toast.makeText(BinderActivity.this, Lang.tr("名称最多 20 个字"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (builtin) {
                            builtinNames[idx] = (n.length() == 0 || n.equals(defaultName)) ? "" : n;
                            sp.edit().putString("builtin_style_" + idx + "_name", builtinNames[idx]).apply();
                            if (builtinTpl[idx] != null) builtinTpl[idx].name = styleName(idx);
                        } else {
                            int slot = styleSlot(idx);
                            if (customTpl[slot] == null) {
                                d.dismiss();
                                return;
                            }
                            customTpl[slot].name = (n.length() == 0 || n.equals(defaultName))
                                    ? Lang.tr("自制 ") + (slot + 1) : n;
                            sp.edit().putString("custom_style_" + slot + "_name",
                                    customTpl[slot].name).apply();
                        }
                        saveState();
                        buildStyleGrid();
                        refreshAll();
                        if (active) scheduleApply();
                        Toast.makeText(BinderActivity.this,
                                Lang.tr("已重命名为：") + styleName(idx), Toast.LENGTH_SHORT).show();
                        d.dismiss();
                    }
                });
    }

    private void editStyle(final int idx) {
        if (BinderPresets.isMultiStyle(idx)) {
            openMultiEditor();
            return;
        }
        if (idx >= 0 && idx < BinderPresets.NAMES.length) {
            BinderCustom.Template t = builtinTpl[idx] != null
                    ? builtinTpl[idx].copy()
                    : BinderPresets.templateForStyle(idx, cols, brightness, periodMs, count);
            t.name = styleName(idx);
            openBuiltinEditor(idx, t);
        } else if (isCustomStyle(idx)) {
            openCustomEditor(styleSlot(idx), customTpl[styleSlot(idx)].copy());
        }
    }

    private void resetBuiltinStyle(final int idx) {
        if (idx < 0 || idx >= BinderPresets.NAMES.length) return;
        sp.edit().remove("builtin_style_" + idx + "_spec")
                .remove("builtin_style_" + idx + "_name").apply();
        builtinTpl[idx] = null;
        builtinNames[idx] = "";
        saveState();
        buildStyleGrid();
        refreshAll();
        if (active) scheduleApply();
        Toast.makeText(BinderActivity.this, Lang.tr("已恢复默认光效：") + Lang.tr(BinderPresets.NAMES[idx]),
                Toast.LENGTH_SHORT).show();
    }

    private void confirmDeleteStyle(final int idx, final String name) {
        if (!isValidStyleIndex(idx)) return;
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("删除模块"))
                .setMessage(Lang.tr("确定删除「") + name + Lang.tr("」？"))
                .setPositiveButton(Lang.tr("删除"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        deleteStyle(idx);
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.show();
        Ui.applyDialogBlur(d);
    }

    private void deleteStyle(int idx) {
        if (!isValidStyleIndex(idx)) return;
        if (styleOrder.size() <= 1) {
            Toast.makeText(this, Lang.tr("至少保留一个模块"), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean wasCurrent = style == idx;
        styleOrder.remove(Integer.valueOf(idx));
        if (isCustomStyle(idx)) {
            int slot = styleSlot(idx);
            sp.edit().remove("custom_style_" + slot + "_spec")
                    .remove("custom_style_" + slot + "_name").apply();
            customTpl[slot] = null;
        }
        if (wasCurrent || !isValidStyleIndex(style)) {
            style = styleOrder.isEmpty() ? 0 : styleOrder.get(0).intValue();
        }
        saveState();
        buildStyleGrid();
        refreshAll();
        if (active) scheduleApply();
        Toast.makeText(this, Lang.tr("已删除模块"), Toast.LENGTH_SHORT).show();
    }

    private void confirmRestoreDefaultStyles() {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("恢复默认模块"))
                .setMessage(Lang.tr("恢复 52 个内置模块并重置模块顺序、名称与参数？自制模块会保留。"))
                .setPositiveButton(Lang.tr("恢复"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        restoreDefaultStyles();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.show();
        Ui.applyDialogBlur(d);
    }

    private void restoreDefaultStyles() {
        for (int i = 0; i < BinderPresets.NAMES.length; i++) {
            sp.edit().remove("builtin_style_" + i + "_spec")
                    .remove("builtin_style_" + i + "_name").apply();
            builtinTpl[i] = null;
            builtinNames[i] = "";
        }
        styleOrder.clear();
        for (int i = 0; i < BinderPresets.NAMES.length; i++) styleOrder.add(Integer.valueOf(i));
        for (int slot = 0; slot < customTpl.length; slot++) {
            if (customTpl[slot] != null) styleOrder.add(Integer.valueOf(BinderPresets.NAMES.length + slot));
        }
        if (!isValidStyleIndex(style)) {
            style = styleOrder.isEmpty() ? 0 : styleOrder.get(0).intValue();
        }
        saveState();
        buildStyleGrid();
        refreshAll();
        if (active) scheduleApply();
        Toast.makeText(this, Lang.tr("已恢复默认模块"), Toast.LENGTH_SHORT).show();
    }

    private boolean startStyleDrag(View cell, int token) {
        if (styleDragging) return false;
        if (!styleOrder.contains(Integer.valueOf(token))) return false;
        styleDragging = true;
        styleDragToken = token;
        styleDragOverTrash = false;
        styleDragOrder = new ArrayList<Integer>(styleOrder);
        ClipData data = ClipData.newPlainText(STYLE_DRAG_LABEL, String.valueOf(token));
        boolean started = cell.startDragAndDrop(data,
                new View.DragShadowBuilder(cell), null, 0);
        if (!started) {
            cancelStyleDrag();
            return false;
        }
        showStyleDragTrash();
        renderStyleGrid(styleDragOrder, styleDragToken);
        return true;
    }

    private boolean onStyleGridDrag(DragEvent event) {
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_STARTED) {
            return isStyleDrag(event);
        }
        if (action == DragEvent.ACTION_DRAG_LOCATION) {
            if (styleDragging) updateStyleDragTarget(event.getX(), event.getY());
            return true;
        }
        if (action == DragEvent.ACTION_DROP) {
            if (styleDragging) {
                updateStyleDragTarget(event.getX(), event.getY());
                commitStyleDrag();
            }
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_ENDED) {
            if (styleDragging) commitStyleDrag();
            return true;
        }
        return true;
    }

    private boolean isStyleDrag(DragEvent event) {
        android.content.ClipDescription desc = event.getClipDescription();
        return desc != null && STYLE_DRAG_LABEL.contentEquals(desc.getLabel());
    }

    private void updateStyleDragTarget(float x, float y) {
        if (!styleDragging || styleDragOrder == null || styleDragToken < 0) return;
        int count = styleDragOrder.size();
        if (count == 0) return;
        int target = styleDragTargetIndex(x, y, count);
        int from = styleDragOrder.indexOf(Integer.valueOf(styleDragToken));
        if (from < 0 || target == from) return;
        styleDragOrder.remove(from);
        styleDragOrder.add(target, Integer.valueOf(styleDragToken));
        renderStyleGrid(styleDragOrder, styleDragToken);
        Haptics.tap(this, Haptics.LIGHT);
    }

    private int styleDragTargetIndex(float x, float y, int count) {
        if (styleRow == null || styleRow.getChildCount() == 0) return 0;
        int bestRow = 0;
        float bestY = Float.MAX_VALUE;
        for (int r = 0; r < styleRow.getChildCount(); r++) {
            View line = styleRow.getChildAt(r);
            float cy = (line.getTop() + line.getBottom()) / 2f;
            float dy = Math.abs(y - cy);
            if (dy < bestY) {
                bestY = dy;
                bestRow = r;
            }
        }
        LinearLayout line = (LinearLayout) styleRow.getChildAt(bestRow);
        int bestCol = 0;
        float bestX = Float.MAX_VALUE;
        for (int c = 0; c < line.getChildCount(); c++) {
            View slot = line.getChildAt(c);
            float cx = (slot.getLeft() + slot.getRight()) / 2f;
            float dx = Math.abs(x - cx);
            if (dx < bestX) {
                bestX = dx;
                bestCol = c;
            }
        }
        int idx = bestRow * 4 + bestCol;
        if (idx >= count) idx = count - 1;
        return Math.max(0, idx);
    }

    private void commitStyleDrag() {
        if (!styleDragging) return;
        if (styleDragOrder != null) {
            styleOrder.clear();
            styleOrder.addAll(styleDragOrder);
        }
        styleDragging = false;
        styleDragToken = -1;
        styleDragOrder = null;
        hideStyleDragTrash();
        saveState();
        buildStyleGrid();
        refreshAll();
    }

    private void cancelStyleDrag() {
        boolean was = styleDragging;
        styleDragging = false;
        styleDragToken = -1;
        styleDragOrder = null;
        styleDragOverTrash = false;
        hideStyleDragTrash();
        if (was) buildStyleGrid();
    }

    private void buildLamps() {
        lampRow.removeAllViews();
        for (int pos = 0; pos < 4; pos++) {
            final int idx = LAMP_DISPLAY_ORDER[pos];
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView dot = ui.lampDot(pos, cols[idx], false, false);
            dot.setContentDescription(Lang.tr(LAMP_POSITION_NAME[pos]) + Lang.tr("灯颜色"));
            lampDots[pos] = dot;
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pickColor(idx);
                }
            });
            attachSmallTap(dot, Haptics.LIGHT);
            wrap.addView(dot, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
            TextView label = ui.text(Lang.tr(LAMP_POSITION_NAME[pos]), 10f, Ui.FAINT);
            label.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pickColor(idx);
                }
            });
            attachSmallTap(label, Haptics.LIGHT);
            wrap.addView(label, ui.lp(-2, -2, 3, 0));
            lampRow.addView(wrap, new LinearLayout.LayoutParams(0, ui.dp(66), 1f));
        }
    }

    /** 重置到当前光效的默认四色；内置覆盖模板只恢复颜色，不改动其它参数。 */
    private void resetColors() {
        if (isBuiltinStyle(style) && builtinTpl[style] != null) {
            int[] def = BinderPresets.colorsForStyle(style, DEFAULT_COLORS);
            BinderCustom.Template t = builtinTpl[style];
            for (BinderCustom.Segment seg : t.segs) seg.colors = def.clone();
            sp.edit().putString("builtin_style_" + style + "_spec",
                    BinderCustom.formatSpec(t.segs)).apply();
            refreshLamps();
            saveState();
            refreshPreview();
            scheduleApply();
            Toast.makeText(this, Lang.tr("已恢复默认颜色"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (isCustomStyle(style)) {
            Toast.makeText(this, Lang.tr("自定义模板的颜色在编辑参数里修改"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        int[] def = style >= BinderPresets.FIXED_START
                ? BinderPresets.colorsForStyle(style, DEFAULT_COLORS) : DEFAULT_COLORS;
        System.arraycopy(def, 0, cols, 0, 4);
        refreshLamps();
        saveState();
        refreshPreview();
        scheduleApply();
        Toast.makeText(this, Lang.tr("已恢复默认颜色"), Toast.LENGTH_SHORT).show();
    }

    private void pickColor(final int i) {
        if (hasTemplate(style)) {
            Toast.makeText(this, Lang.tr("这个模块使用模板内的四色；长按编辑参数里改色"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (style >= BinderPresets.FIXED_START) {
            Toast.makeText(this, Lang.tr("这个光效使用固定配色；切回前 7 个基础光效可改四灯颜色"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        ColorPicker picker = new ColorPicker(this, cols[i], false,
                new ColorPicker.OnPick() {
                    @Override public void onPick(int c) {
                        cols[i] = 0xFF000000 | (c & 0x00FFFFFF);
                        refreshLamps();
                        saveState();
                        refreshPreview();
                        scheduleApply();
                    }
                }, null);
        picker.show();
    }

    private void refreshFooterGreeting() {
        if (footerGreeting != null) footerGreeting.setText(FooterGreeting.text());
    }

    private void refreshAll() {
        if (contentRoot == null) return;
        if (power != null && power.isChecked() != active) power.setChecked(active);
        syncSliders();
        refreshStyleCells();
        refreshLamps();
        updateValueLabels();
        refreshPreview();
        refreshStatus();
        refreshTimerUi();
        buildMultiStageCard();
    }

    private void syncSliders() {
        syncingSliders = true;
        try {
            if (speedSlider != null) {
                int p = Math.max(0, Math.min(2900, periodMs - 100));
                if (speedSlider.getProgress() != p) speedSlider.setProgress(p);
                setSliderState(speedSlider, speedText());
            }
            if (brightSlider != null) {
                int p = Math.max(0, Math.min(99, brightness - 1));
                if (brightSlider.getProgress() != p) brightSlider.setProgress(p);
                setSliderState(brightSlider, brightness + "%");
            }
            if (countSlider != null) {
                int p = Math.max(0, Math.min(49, count - 1));
                if (countSlider.getProgress() != p) countSlider.setProgress(p);
                setSliderState(countSlider, forever ? Lang.tr("持续循环") : (count + Lang.tr(" 次")));
            }
        } finally {
            syncingSliders = false;
        }
        syncCountControls();
    }

    private void syncCountControls() {
        if (countSlider != null) {
            countSlider.setEnabled(!forever);
            countSlider.setAlpha(forever ? 0.4f : 1f);
        }
        if (foreverBtn != null) {
            styleChip(foreverBtn, forever);
            foreverBtn.setContentDescription(forever ? Lang.tr("持续循环，已开启") : Lang.tr("持续循环，已关闭"));
        }
    }

    private void refreshStyleCells() {
        for (int i = 0; i < styleCells.size(); i++) {
            LinearLayout cell = styleCells.get(i);
            Object tag = cell.getTag();
            if (!(tag instanceof Integer)) continue;
            boolean on = ((Integer) tag).intValue() == style;
            if (cell.isSelected() != on) cell.setSelected(on);
            if (Build.VERSION.SDK_INT >= 30) {
                cell.setStateDescription(on ? Lang.tr("当前选中") : "");
            }
            animateStyleSelection(cell, on);
        }
    }

    private void animateStyleSelection(final LinearLayout cell, boolean on) {
        final float to = on ? 1f : 0f;
        final Float cur = styleSelectK.get(cell);
        final float from = cur == null ? 0f : cur.floatValue();
        ValueAnimator old = styleSelectAnim.get(cell);
        if (old != null) old.cancel();
        if (Math.abs(from - to) < 0.001f) {
            styleSelectK.put(cell, Float.valueOf(to));
            applyStyleSelection(cell, to);
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(260);
        a.setInterpolator(new DecelerateInterpolator(1.8f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                float k = (Float) animation.getAnimatedValue();
                styleSelectK.put(cell, Float.valueOf(k));
                applyStyleSelection(cell, k);
            }
        });
        styleSelectAnim.put(cell, a);
        a.start();
    }

    private void applyStyleSelection(LinearLayout cell, float k) {
        if (cell instanceof StyleCell) {
            TileGradient.apply(cell, ((StyleCell) cell).gradient, k, ui);
        }
    }

    private void refreshLamps() {
        if (lampRow == null) return;
        boolean ready = true;
        for (int i = 0; i < 4; i++) if (lampDots[i] == null) ready = false;
        if (!ready) {
            buildLamps();
            return;
        }
        int[] shown = styleColorsShown();
        for (int pos = 0; pos < 4; pos++) {
            int idx = LAMP_DISPLAY_ORDER[pos];
            ui.applyLampDot(lampDots[pos], pos, shown[idx], false, false);
            lampDots[pos].setContentDescription(Lang.tr(LAMP_POSITION_NAME[pos])
                    + (hasTemplate(style) ? Lang.tr("灯模板配色")
                    : (style >= BinderPresets.FIXED_START ? Lang.tr("灯固定配色") : Lang.tr("灯颜色"))));
        }
        if (preview != null) preview.setState(shown, styleBrightShown(),
                previewMode(), stylePreviewPeriod(), 0);
    }

    private int[] styleColorsShown() {
        BinderCustom.Template t = templateFor(style);
        if (t != null) return BinderCustom.previewColors(t.segs);
        return BinderPresets.colorsForStyle(style, cols);
    }

    private int[] styleBrightShown() {
        BinderCustom.Template t = templateFor(style);
        if (t != null) {
            int b = t.segs.get(0).brightness;
            return new int[]{b, b, b, b};
        }
        for (int i = 0; i < 4; i++) bright[i] = brightness;
        return bright;
    }

    private int stylePreviewPeriod() {
        BinderCustom.Template t = templateFor(style);
        if (t != null) return BinderCustom.previewPeriod(t.segs);
        return periodMs;
    }

    private void updateValueLabels() {
        if (currentStyle != null) {
            String s = styleName(style);
            if (!TextUtils.equals(currentStyle.getText(), s)) currentStyle.setText(s);
        }
        if (speedVal != null) {
            String s = speedText();
            if (!TextUtils.equals(speedVal.getText(), s)) speedVal.setText(s);
        }
        if (brightVal != null) {
            String s = brightness + "%";
            if (!TextUtils.equals(brightVal.getText(), s)) brightVal.setText(s);
        }
        if (countVal != null) {
            String s = forever ? Lang.tr("持续循环") : (count + Lang.tr(" 次"));
            if (!TextUtils.equals(countVal.getText(), s)) countVal.setText(s);
        }
    }

    private String speedText() {
        return String.format(java.util.Locale.CHINA, Lang.tr("周期 %.1f 秒"), periodMs / 1000f);
    }

    private String previewCapText() {
        if (!active) return Lang.tr("已关闭 · 光环熄灭");
        BinderCustom.Template t = templateFor(style);
        if (t != null) {
            boolean editedBuiltin = isBuiltinStyle(style) && builtinTpl[style] != null;
            String suffix = isCustomStyle(style) ? Lang.tr(" · 自制模板") : (editedBuiltin ? Lang.tr(" · 已编辑") : "");
            return styleName(style) + suffix + (forever ? Lang.tr(" · 持续循环") : "");
        }
        return styleName(style) + Lang.tr(" · ") + speedText()
                + (forever ? Lang.tr(" · 持续循环") : Lang.tr(" · 循环 ") + count + Lang.tr(" 次"));
    }

    private int previewMode() {
        if (!active) return 11;
        BinderCustom.Template t = templateFor(style);
        if (t != null) return BinderCustom.previewMode(t.segs);
        return BinderPresets.PREVIEW_MODES[BinderPresets.clampStyle(style)];
    }

    private void refreshPreview() {
        int[] shown = styleColorsShown();
        int[] shownBright = styleBrightShown();
        if (preview != null) preview.setState(shown, shownBright, previewMode(),
                stylePreviewPeriod(), 0);
        if (previewCap != null) previewCap.setText(previewCapText());
    }

    private void refreshStatus() {
        if (statusText == null || statusDotBg == null) return;
        String label;
        int color;
        if (!active) {
            label = Lang.tr("未点亮");
            color = Ui.FAINT;
        } else if (BinderService.isRunning()) {
            label = Lang.tr("运行中");
            color = Ui.GREEN;
        } else {
            label = Lang.tr("连接中");
            color = Ui.WARN;
        }
        if (!TextUtils.equals(statusText.getText(), label)) statusText.setText(label);
        statusText.setTextColor(color);
        statusDotBg.setColor(color);
    }

    private void updatePreviewAnimation() {
        if (preview == null) return;
        boolean visible = activityResumed && preview.getGlobalVisibleRect(previewRect);
        preview.setHostResumed(visible);
    }

    // ---------------- 入场 ----------------

    private void openEntranceClip(View v) {
        View current = v;
        while (current != null) {
            if (current instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) current;
                // 入场弹性只允许在 ScrollView 内部溢出；滚动容器自己继续裁剪。
                if (group instanceof ScrollView) break;
                if (!entranceClipGroups.contains(group)) entranceClipGroups.add(group);
                group.setClipChildren(false);
                group.setClipToPadding(false);
            }
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
    }

    private void restoreEntranceClip() {
        for (ViewGroup group : entranceClipGroups) {
            group.setClipChildren(true);
            group.setClipToPadding(true);
        }
        entranceClipGroups.clear();
    }

    private void prepareEntranceAnimation(boolean allow) {
        if (!allow || !ValueAnimator.areAnimatorsEnabled()) return;
        if (contentRoot == null || preview == null
                || brandTitle == null || brandSubtitle == null
                || brandStatusChip == null || settingsBtn == null
                || entrancePreviewCard == null || previewCap == null
                || entrancePowerCard == null || entranceEffectCard == null) {
            return;
        }
        entranceRunning = true;
        contentRoot.setAlpha(1f);
        openEntranceClip(settingsBtn);
        openEntranceClip(brandTitle);
        openEntranceClip(entranceHeader);
        openEntranceClip(entrancePreviewCard);
        openEntranceClip(entrancePowerCard);
        openEntranceClip(entranceEffectCard);
        setEntranceStart(brandTitle, 26f, 0.84f);
        setEntranceStart(brandSubtitle, 18f, 0.94f);
        setEntranceStart(brandStatusChip, 16f, 0.90f);
        setEntranceStart(settingsBtn, 12f, 0.90f);
        entrancePreviewCard.setAlpha(0f);
        entrancePreviewCard.setTranslationY(ui.dp(54));
        entrancePreviewCard.setScaleX(0.80f);
        entrancePreviewCard.setScaleY(0.80f);
        setEntranceStart(previewCap, 16f, 0.96f);
        setEntranceStart(entrancePowerCard, 40f, 0.90f);
        setEntranceStart(entranceEffectCard, 44f, 0.89f);
        prepareEntranceChildren(effectEntranceChildren, entranceEffectCard);

        entrancePreDraw = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (entrancePreDraw != null) {
                    ViewTreeObserver vto = contentRoot != null
                            ? contentRoot.getViewTreeObserver() : null;
                    if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(entrancePreDraw);
                    entrancePreDraw = null;
                }
                startEntranceAnimation();
                return true;
            }
        };
        contentRoot.getViewTreeObserver().addOnPreDrawListener(entrancePreDraw);
    }

    private void setEntranceStart(View v, float offsetDp, float scale) {
        if (v == null) return;
        v.setAlpha(0f);
        v.setTranslationY(ui.dp(offsetDp));
        v.setScaleX(scale);
        v.setScaleY(scale);
    }

    private void prepareEntranceChildren(List<EntranceChild> out, View card) {
        out.clear();
        if (!(card instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) card;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            out.add(new EntranceChild(child));
            child.setAlpha(0f);
            child.setTranslationY(ui.dp(8));
        }
    }

    private void startEntranceAnimation() {
        if (!entranceRunning) return;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            finishEntranceAnimation();
            return;
        }
        animateEntranceView(settingsBtn, 130L, 800L, ENTRANCE_CARD_SPRING);
        animateEntranceView(brandTitle, 75L, 1220L, ENTRANCE_HEADER_SPRING);
        animateEntranceView(brandSubtitle, 260L, 980L, ENTRANCE_CARD_SPRING);
        animateEntranceView(brandStatusChip, 480L, 820L, ENTRANCE_CARD_SPRING);

        if (entrancePreviewCard != null) {
            entrancePreviewCard.animate().alpha(1f).translationY(0f)
                    .scaleX(1f).scaleY(1f)
                    .setStartDelay(260L).setDuration(1500L)
                    .setInterpolator(ENTRANCE_PREVIEW_SPRING)
                    .withEndAction(new Runnable() {
                        @Override public void run() {
                            settlePreviewEntrance();
                        }
                    }).start();
        }
        if (preview != null) preview.playLightsEntrance(520L);
        animateEntranceView(previewCap, 1070L, 880L, ENTRANCE_CARD_SPRING);
        animateEntranceView(entrancePowerCard, 1210L, 1140L, ENTRANCE_CARD_SPRING);
        animateEntranceView(entranceEffectCard, 1660L, 1200L, ENTRANCE_CARD_SPRING);
        animateEntranceChildren(effectEntranceChildren, 1830L, 42L, 620L);
        if (entranceEnd != null) uiThread.removeCallbacks(entranceEnd);
        entranceEnd = new Runnable() {
            @Override public void run() {
                entranceEnd = null;
                if (!entranceRunning) return;
                entranceRunning = false;
                restoreEntranceClip();
            }
        };
        uiThread.postDelayed(entranceEnd, 3700L);
    }

    private void settlePreviewEntrance() {
        if (!entranceRunning || entrancePreviewCard == null) return;
        entrancePreviewCard.animate()
                .scaleX(0.988f).scaleY(0.988f).translationY(ui.dp(2))
                .setDuration(130L)
                .setInterpolator(new DecelerateInterpolator(2f))
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (!entranceRunning || entrancePreviewCard == null) return;
                        entrancePreviewCard.animate()
                                .scaleX(1f).scaleY(1f).translationY(0f)
                                .setDuration(480L)
                                .setInterpolator(ENTRANCE_PREVIEW_RECOVER).start();
                    }
                }).start();
    }

    private void animateEntranceView(View v, long delay, long duration, Interpolator interpolator) {
        if (v == null) return;
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setStartDelay(delay).setDuration(duration)
                .setInterpolator(interpolator).start();
    }

    private void animateEntranceChildren(List<EntranceChild> children, long firstDelay,
                                         long step, long duration) {
        for (int i = 0; i < children.size(); i++) {
            EntranceChild child = children.get(i);
            child.view.animate().alpha(child.alpha).translationY(child.translationY)
                    .setStartDelay(firstDelay + i * step).setDuration(duration)
                    .setInterpolator(ENTRANCE_DETAIL_INTERPOLATOR).start();
        }
    }

    private void finishEntranceAnimation() {
        if (entrancePreDraw != null) {
            ViewTreeObserver vto = contentRoot != null
                    ? contentRoot.getViewTreeObserver() : null;
            if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(entrancePreDraw);
            entrancePreDraw = null;
        }
        if (entranceEnd != null) {
            uiThread.removeCallbacks(entranceEnd);
            entranceEnd = null;
        }
        restoreEntranceClip();
        if (!entranceRunning) return;
        entranceRunning = false;
        View[] views = {
                contentRoot, entranceHeader, brandTitle, brandSubtitle, brandStatusChip,
                settingsBtn, entrancePreviewCard, previewCap,
                entrancePowerCard, entranceEffectCard
        };
        for (View v : views) {
            if (v == null) continue;
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
        }
        for (EntranceChild child : effectEntranceChildren) {
            child.view.animate().cancel();
            child.view.setAlpha(child.alpha);
            child.view.setTranslationY(child.translationY);
        }
        effectEntranceChildren.clear();
        if (preview != null) preview.finishLightsEntrance();
    }

    // ---------------- 小工具 ----------------

    private void attachTap(View v, int level) {
        Fx.pressable(v, level, Fx.STYLE_BUTTON);
    }

    private void attachCardTap(View v, int level) {
        Fx.pressable(v, level, Fx.STYLE_CARD);
    }

    private void attachSmallTap(View v, int level) {
        Fx.pressable(v, level, Fx.STYLE_SMALL);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        if (now - lastTickAt < 70) return;
        lastTickAt = now;
        Haptics.tap(this, Haptics.LIGHT);
    }

    private static void setSliderState(View v, CharSequence text) {
        if (v != null && Build.VERSION.SDK_INT >= 30) v.setStateDescription(text);
    }

    private void registerStateReceiver() {
        if (receiverRegistered) return;
        IntentFilter f = new IntentFilter(BinderService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, f);
        }
        receiverRegistered = true;
    }

    private void unregisterStateReceiver() {
        if (!receiverRegistered) return;
        try {
            unregisterReceiver(stateReceiver);
        } catch (Throwable ignored) {
        }
        receiverRegistered = false;
    }

    private static final Interpolator ENTRANCE_HEADER_SPRING =
            new SpringInterpolator(0.48f, 1.15f);
    private static final Interpolator ENTRANCE_PREVIEW_SPRING =
            new SpringInterpolator(0.42f, 1.28f);
    private static final Interpolator ENTRANCE_PREVIEW_RECOVER =
            new SpringInterpolator(0.46f, 1.12f);
    private static final Interpolator ENTRANCE_CARD_SPRING =
            new SpringInterpolator(0.50f, 1.18f);
    private static final Interpolator ENTRANCE_DETAIL_INTERPOLATOR =
            new DecelerateInterpolator(1.6f);

    private static final class EntranceChild {
        final View view;
        final float alpha;
        final float translationY;

        EntranceChild(View v) {
            view = v;
            alpha = v.getAlpha();
            translationY = v.getTranslationY();
        }
    }

    private static final class SpringInterpolator implements Interpolator {
        private final double zeta;
        private final double omega;
        private final double omegaD;
        private final double tail;

        SpringInterpolator(float zeta, float cycles) {
            this.zeta = zeta;
            double w = 2.0 * Math.PI * cycles;
            this.omega = w;
            this.omegaD = w * Math.sqrt(1.0 - zeta * zeta);
            this.tail = 1.0 - Math.exp(-zeta * w)
                    * (Math.cos(omegaD) + zeta / Math.sqrt(1.0 - zeta * zeta)
                    * Math.sin(omegaD));
        }

        @Override public float getInterpolation(float input) {
            if (input <= 0f) return 0f;
            if (input >= 1f) return 1f;
            double t = input;
            double v = 1.0 - Math.exp(-zeta * omega * t)
                    * (Math.cos(omegaD * t)
                    + (zeta * omega / omegaD) * Math.sin(omegaD * t));
            return (float) (v / tail);
        }
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar s) {
        }

        @Override public void onStopTrackingTouch(SeekBar s) {
        }
    }
}
