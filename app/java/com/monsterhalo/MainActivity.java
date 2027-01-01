/*
 * 玩机小白，有漏洞勿喷。
 * Monster Halo 光环控制台 —— iQOO 13（V2408A）/ iQOO 15（V2505A）
 * iQOO 15 Root 路线已在 OriginOS 7 真机确认；OriginOS 6 / 5 理论支持。
 * iQOO 13 已验证于 Android 17 / PD2408D_A_17.2.13.3.W10；
 * Android 15 / OOS5 的 304 字节路径按 PD2408_A_15.0.26.6.W10.V000L1 全量包静态核对，尚未真机实测；
 * Android 16 / OOS6 的 304 字节适配由抖音 @抉择 在 PD2408D_A_16.1.15.3.W10 上实测，其它版本未测试。
 * 后盖预览为 iQOO 13 示意。
 */
package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.Interpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Monster Halo 控制台。
 *
 * 视觉：深浅色跟随系统，26dp 卡片，强调色走我们自己的粉→紫→青；
 * 顶部是示意后盖预览（HaloPreview），中间是总开关和效果选择，
 * 下面是多段编排时间轴。所有数值仍旧只写 SharedPreferences，
 * 执行器 halo_hook_pub 每 150ms 轮询，键名一个没改。
 */
public class MainActivity extends Activity {

    // ---- 模式表 ----
    private static final int[] EFF_MODE = StageCodec.PRESET_MODES;
    /** The four engine families that actually do something in the driver. */
    private static final int[] ENGINE_TYPES = {0, 1, 4, 6};
    private static final String[] EFF_NAME = {
            "常亮", "呼吸", "脉冲", "闪烁", "流光", "跑马",
            "流光循环", "追逐", "双闪", "方波", "彗星", "交替",
            "潮汐", "星火", "涟漪", "萤火", "极光", "星环", "月相",
            "旋涡", "浪涌", "幻影", "风铃", "关闭"
    };
    private static final String[] EFF_DESC = {
            "恒亮", "官方同款", "闪光", "快闪", "相位", "绕圈",
            "官方同款", "官方同款", "官方同款", "官方同款", "官方同款", "官方同款",
            "自研", "自研", "自研", "自研", "自研", "自研", "自研",
            "自研", "自研", "自研", "自研",
            "全灭"
    };
    private static final int PRESET_LIBRARY_VERSION = 6;
    /** Root 模块方块的代表渐变，顺序与 EFF_MODE / EFF_NAME 一致。 */
    private static final int[][] PRESET_GRADIENTS = {
            {0xFFFFB300, 0xFFFF6F00, 0xFFFFF176},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF},
            {0xFF2979FF, 0xFF7C4DFF, 0xFF00E5FF},
            {0xFFFFD600, 0xFFFF8F00, 0xFFFF1744},
            {0xFF00E5FF, 0xFF2979FF, 0xFF00B0FF},
            {0xFFFF4081, 0xFF7C4DFF, 0xFFFFAB40},
            {0xFFFF1744, 0xFFFF8A00, 0xFFFFD600},
            {0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF},
            {0xFFD500F9, 0xFFFF4081, 0xFFFFAB40},
            {0xFFFFEA00, 0xFFFF6D00, 0xFFFF1744},
            {0xFF304FFE, 0xFF00B0FF, 0xFF00E5FF},
            {0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF},
            {0xFF00BFA5, 0xFF00E5FF, 0xFF2979FF},
            {0xFFFF6D00, 0xFFFFD600, 0xFFFF1744},
            {0xFF00B0FF, 0xFF00E5FF, 0xFF00BFA5},
            {0xFFB2FF59, 0xFFFFEA00, 0xFF00E676},
            {0xFF00E676, 0xFF00E5FF, 0xFF7C4DFF},
            {0xFFFFD600, 0xFFB388FF, 0xFF2979FF},
            {0xFFB0BEC5, 0xFF90CAF9, 0xFFE3F2FD},
            {0xFF7C4DFF, 0xFFFF4081, 0xFF00E5FF},
            {0xFF2979FF, 0xFF00E5FF, 0xFF00BFA5},
            {0xFF304FFE, 0xFF7C4DFF, 0xFF00B0FF},
            {0xFFFF80AB, 0xFF84FFFF, 0xFFB388FF},
            {0xFF424242, 0xFF212121, 0xFF616161}
    };

    private static final int[][] CUSTOM_GRADIENTS = {
            {0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF},
            {0xFF00E5FF, 0xFF00BFA5, 0xFFB2FF59},
            {0xFFFFD600, 0xFFFF6D00, 0xFFFF1744},
            {0xFFB388FF, 0xFF7C4DFF, 0xFF2979FF},
            {0xFF00E676, 0xFFFFEA00, 0xFF00E5FF},
            {0xFFFF80AB, 0xFFFFAB40, 0xFFFF1744},
            {0xFF00B0FF, 0xFF304FFE, 0xFF00E5FF},
            {0xFFB2FF59, 0xFF00E676, 0xFF00BFA5}
    };

    private static final int[][] TYPE_GRADIENTS = {
            {0xFFFF6D00, 0xFFFFD600, 0xFFFF1744},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF},
            {0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF},
            {0xFFFF4081, 0xFFFF8A80, 0xFFFFAB40},
            {0xFF7C4DFF, 0xFFB388FF, 0xFF00E5FF},
            {0xFFFFD600, 0xFFFF8F00, 0xFFFF1744},
            {0xFF00E5FF, 0xFF00B0FF, 0xFF304FFE},
            {0xFFB2FF59, 0xFF00E676, 0xFF00BFA5},
            {0xFFD500F9, 0xFFFF4081, 0xFF7C4DFF},
            {0xFF00B0FF, 0xFF00E5FF, 0xFFFF80AB},
            {0xFFFF80AB, 0xFFB388FF, 0xFF2979FF}
    };
    private static final String KEY_PRESET_LIBRARY_VERSION = "preset_library_version";

    // 312 直接下发的底层类型：0–6 可用（4 套引擎成对），7/8 驱动空操作，7–10 置灰。
    private static final int WORK_MODE_USABLE_MAX = StageCodec.WORK_TYPE_MAX;
    // 颜色区从左到右四个位置对应的灯位。
    private static final String[] LAMP_POSITION_NAME = {"左上", "右上", "左下", "右下"};
    // 颜色区显示顺序：前两颗的球互换，编号仍按从左到右 1、2、3、4。
    private static final int[] LAMP_DISPLAY_ORDER = {1, 0, 2, 3};
    // App 里默认叫 Type 0…Type 10，名字可自定义；编号原样下发。
    private final String[] workModeNames = new String[11];
    // 预设模块可以起别名；没有别名时仍用 EFF_NAME。
    private final String[] presetNames = new String[32];
    // 用户自制光效（mode 32–39）：名字 + 四灯 [亮起,保持,熄灭,等待,相位偏移] 百分比。
    private final String[] customFxNames = new String[StageCodec.CUSTOM_MODE_COUNT];
    private final int[][][] customFxShape = new int[StageCodec.CUSTOM_MODE_COUNT][4][5];
    private final boolean[] customFxOn = new boolean[StageCodec.CUSTOM_MODE_COUNT];
    // 开发者模式「自定义 Ultra！」（mode 40–47）：完整 312/304 字段。
    private final UltraCodec.Fx[] customPlus = new UltraCodec.Fx[StageCodec.CUSTOM_PLUS_COUNT];
    private final String[] customPlusNames = new String[StageCodec.CUSTOM_PLUS_COUNT];
    // 每个官方 type 可以有一份独立的四灯时序；保存后成为效果区里的自定义模块。
    private static final int[] WORK_TIMING_DEFAULT = StageCodec.WORK_TIMING_DEFAULT;
    private final int[][][] workTiming = new int[11][4][5];
    private final boolean[] workTimingOn = new boolean[11];
    // 效果区模块顺序：p<mode> 是原有预设，w<type> 是自定义 Type 模块。
    private final List<String> moduleOrder = new ArrayList<String>();
    private static final int MAX_CHARGE_RULES = 12;
    private static final int CHARGE_DEFAULTS_VERSION = 2;

    private Ui ui;
    private SharedPreferences sp;

    // ---- 状态 ----
    private static final int[] DEFAULT_COLORS = {0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
    private final int[] cols = DEFAULT_COLORS.clone();
    private final int[] bright = {100, 100, 100, 100};
    private int mode = 0;
    private int lastMode = 0;
    private int periodMs = 2000;
    private int amp = 100;
    private int brightAll = 100;
    private int u18ms = 0;
    private int lampOffMask;
    private boolean workModeOn = false;
    private int workMode = 0;
    private boolean advOpen = false;
    private boolean exclusiveMode;
    private boolean advancedBuilt = false;
    private boolean tourRunning = false;
    private long lastTourToggleAt;
    private long lastStageAddAt;
    private long lastStageDeleteAt;
    private boolean activityResumed = false;
    private boolean stageLoop = true;
    private boolean stagesOn = true;
    private long autoOffAt;
    private int autoOffSeconds = 1800;
    private View entranceTimerCard;
    private SeekBar timerSlider;
    private TextView timerVal;
    private TextView timerCancel;
    private TextView controlGreeting;
    private TextView toolsGreeting;
    private boolean chargeEnabled;
    private final List<ChargeRule> chargeRules = new ArrayList<ChargeRule>();
    private ChargeEffect chargeFull;
    private boolean chargeEditActive;
    private boolean chargeEditFull;
    private int chargeEditRule = -1;
    private ChargeRule chargeEditNewRule;
    private ChargeRule chargeEditSplitRule;
    private int chargeEditSplitOldStart;
    private int chargeEditSplitOldEnd;
    private int chargeEditStart;
    private int chargeEditEnd;
    private int chargeEditReturnScroll;
    private ChargeEditBackup chargeEditBackup;
    private TextView chargeSummary;
    private ToggleView chargeToggle;
    private LinearLayout chargeBody;
    private boolean savePending = false;
    private TextView retrySave;
    private final List<Dialog> activeDialogs = new ArrayList<Dialog>();
    private Map<String, Object> loadedPrefs;
    private SeekBar speedSlider, brightSlider;
    private boolean syncingPeriod;
    private final List<Stage> stages = new ArrayList<Stage>();
    private String appVersionLabel;
    private String builtinHookVersion;
    private RootOps.Observer rootObserver;
    private ExecutorService statusExec;
    private int statusRequest;
    private boolean statusReading;
    private String healthClipboardReport;

    private static boolean startPendingAfterSave;
    private static boolean retryStartAfterSave;
    private static boolean healthReportGenerating;
    private static boolean healthSaving;
    private static String pendingHealthReport;
    private static String pendingHealthError;
    private static WeakReference<MainActivity> activeHealthActivity;
    private static final Handler HEALTH_UI = new Handler(Looper.getMainLooper());

    // ---- 控件 ----
    private HaloPreview preview;
    private ToggleView power;
    private TextView previewCap;
    private LinearLayout effRow;
    private LinearLayout lampRow;
    private final TextView[] lampDots = new TextView[4];
    private LinearLayout stageRow;
    private LinearLayout stageBar;
    private LinearLayout advPanel;
    private LinearLayout contentRoot;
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
    private View entranceModeCard;
    private View entranceEffectCard;
    private View entranceStageCard;
    private View brandTitle;
    private TextView brandSubtitle;
    private View brandStatusChip;
    private TextView modeAlwaysSeg;
    private TextView modeFollowSeg;
    private TextView modeDescription;
    private FrameLayout modeTrack;
    private View modeThumb;
    private ValueAnimator modeThumbAnim;
    private final List<EntranceChild> effectEntranceChildren =
            new ArrayList<EntranceChild>();
    private final List<EntranceChild> stageEntranceChildren =
            new ArrayList<EntranceChild>();
    private final List<ViewGroup> entranceClipGroups = new ArrayList<ViewGroup>();
    private ViewTreeObserver.OnPreDrawListener entrancePreDraw;
    private boolean entranceRunning;
    private Runnable entranceEnd;
    private static final String MODULE_DRAG_LABEL = "MonsterHaloModule";
    private boolean moduleDragging;
    private String moduleDragToken;
    private List<String> moduleDragOriginal;
    private List<String> moduleDragOrder;
    private View moduleDragTrash;
    private GradientDrawable moduleDragTrashBg;
    private boolean moduleDragOverTrash;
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
    private TextView speedVal;
    private TextView brightVal;
    private TextView stageOnChip;
    private TextView stageSummary;
    private TextView advToggle;
    private TextView tourBtn;
    private TextView statusText;
    private TextView versionInfoText;
    private View statusDot;
    private GradientDrawable dotBg;
    private int lastDotColor = Integer.MIN_VALUE;
    private File statusFileCache;
    private boolean statusSnapshotValid;
    private boolean statusSnapshotFresh;
    private String statusSnapshotRaw;
    private LinearLayout connectRow;
    private TextView connectTitle;
    private TextView connectHint;
    private TextView connectBtn;
    private TextView settingsBtn;
    private TextView stopBtn;
    private TextView removeExecBtn;
    private TextView packBtn;
    private AlertDialog typeDevDialog;
    private ScrollView mainScroll;
    private final Rect previewRect = new Rect();
    private Runnable tourNext;

    private final Handler uiThread = new Handler(Looper.getMainLooper());
    private long lastTick = 0;

    // 多段里每一段的数据在 Stage.java（纯 Java，解析见 StageCodec）。
    private static final int STAGE_PRESET = Stage.KIND_PRESET;
    private static final int STAGE_OFFICIAL = Stage.KIND_OFFICIAL;
    private String languageAtCreate;

    // ---------------- 生命周期 ----------------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LangPrefs.init(this);
        languageAtCreate = Lang.tag();
        // 直接通过内部入口/旧任务栈拉起根界面时，仍以已保存的控制方式为准。
        if (!ModeStore.ROOT.equals(ModeStore.getMode(this))) {
            ModeStore.open(this, ModeStore.getMode(this));
            return;
        }
        Ui.applyTheme(this);
        Ui.applySystemBars(this);
        ui = new Ui(this);
        sp = getSharedPreferences("halo", 0);
        loadedPrefs = PreferenceWriter.snapshot(sp);
        appVersionLabel = HealthPack.appVersionLabel(this);
        builtinHookVersion = HealthPack.builtinHookVersion(this);
        statusExec = Executors.newSingleThreadExecutor();
        load();
        buildUi();
        refreshState();
        prepareEntranceAnimation(b == null);
        maybePromptExecutorReinstall();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean wasDark = Ui.isDark();
        Ui.applyTheme(this);
        if (Ui.isDark() == wasDark) return;
        // 深浅色切换就地重建主界面，不销毁 Activity，已打开的弹窗和未保存编辑保留。
        // 先按新配置重新应用 Activity 主题，后续新建的 AlertDialog 才会使用新配色。
        setTheme(R.style.Theme_MonsterHalo);
        finishEntranceAnimation();
        cancelModuleDrag();
        int savedScroll = mainScroll != null ? mainScroll.getScrollY() : 0;
        Ui.applySystemBars(this);
        ui = new Ui(this);
        buildUi();
        refreshState();
        updatePreviewAnimation();
        updateStatusUi();
        syncRootBusyUi();
        if (mainScroll != null) {
            final int y = savedScroll;
            mainScroll.post(new Runnable() {
                @Override public void run() {
                    if (mainScroll != null) mainScroll.scrollTo(0, y);
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (languageAtCreate != null && !languageAtCreate.equals(Lang.tag())) {
            recreate();
            return;
        }
        activityResumed = true;
        updatePreviewAnimation();
        rootObserver = new RootOps.Observer() {
            @Override public void onRootOpFinished(String result, boolean stop) {
                syncRootBusyUi();
                updateStatusUi();
                if (result != null && result.contains(Lang.tr("执行器已移除"))
                        && advPanel != null) {
                    buildAdvanced();
                }
            }
        };
        RootOps.setObserver(rootObserver);
        activeHealthActivity = new WeakReference<MainActivity>(this);
        syncRootBusyUi();
        consumeHealthReport();
        uiThread.removeCallbacks(statusTick);
        statusTick.run();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        finishEntranceAnimation();
        cancelModuleDrag();
        updatePreviewAnimation();
        stopTour();
        uiThread.removeCallbacks(statusTick);
        RootOps.clearObserver(rootObserver);
        rootObserver = null;
        activeHealthActivity = null;
        super.onPause();
    }

    @Override
    protected void onStop() {
        flushSave();
        super.onStop();
    }

    @Override
    public void onBackPressed() {
        if (chargeEditActive) {
            finishChargeEffectEdit(false);
            return;
        }
        if (currentPage != 0) {
            selectPage(0, true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        finishEntranceAnimation();
        cancelModuleDrag();
        stopTour();
        if (tourNext != null) { uiThread.removeCallbacks(tourNext); tourNext = null; }
        flushSave();
        dismissActiveDialogs();
        RootOps.clearObserver(rootObserver);
        rootObserver = null;
        activeHealthActivity = null;
        if (statusExec != null) {
            statusExec.shutdownNow();
            statusExec = null;
        }
        clearHealthClipboardIfOurs();
        uiThread.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private AlertDialog showDialog(AlertDialog.Builder b) {
        AlertDialog d = b.create();
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        return d;
    }

    private ColorPicker showPicker(ColorPicker p) {
        trackDialog(p);
        p.show();
        return p;
    }

    private void trackDialog(final Dialog d) {
        if (d == null) return;
        Window w = d.getWindow();
        if (w != null) {
            w.setWindowAnimations(R.style.MonsterDialogAnim);
            w.getDecorView().addOnAttachStateChangeListener(
                    new View.OnAttachStateChangeListener() {
                        @Override public void onViewAttachedToWindow(View v) {
                            Ui.applyDialogBlur(d);
                        }

                        @Override public void onViewDetachedFromWindow(View v) {
                            activeDialogs.remove(d);
                            v.removeOnAttachStateChangeListener(this);
                        }
                    });
        }
        activeDialogs.add(d);
    }

    /** 给系统 AlertDialog 的按钮补上统一的按压回弹和触觉反馈。 */
    private void attachDialogButtons(AlertDialog d) {
        if (d == null) return;
        int[] ids = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL};
        for (int id : ids) {
            android.widget.Button btn = d.getButton(id);
            if (btn != null) Fx.pressable(btn, Haptics.LIGHT);
        }
    }

    private void dismissActiveDialogs() {
        for (Dialog d : new ArrayList<Dialog>(activeDialogs)) {
            try {
                if (d.isShowing()) d.dismiss();
            } catch (Throwable ignored) {
            }
        }
        activeDialogs.clear();
    }

    private void consumeHealthReport() {
        if (pendingHealthError != null) {
            String err = pendingHealthError;
            pendingHealthError = null;
            if (!isFinishing() && !isDestroyed()) {
                Toast.makeText(this, Lang.tr("生成体检包失败：") + err, Toast.LENGTH_SHORT).show();
            }
        }
        if (pendingHealthReport != null) {
            String report = pendingHealthReport;
            pendingHealthReport = null;
            if (!isFinishing() && !isDestroyed()) showHealthPackDialog(report);
        }
    }

    private void clearHealthClipboardIfOurs() {
        if (healthClipboardReport == null) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData clip = cm.getPrimaryClip();
                String text = clip != null && clip.getItemCount() > 0
                        ? String.valueOf(clip.getItemAt(0).coerceToText(this)) : null;
                if (healthClipboardReport.equals(text)) {
                    if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip();
                    else cm.setPrimaryClip(ClipData.newPlainText("", ""));
                }
            }
        } catch (Throwable ignored) {
        }
        healthClipboardReport = null;
    }

    // ---------------- 界面搭建 ----------------

    /** 按下缩放 + 松手回弹 + 震动。OnTouchListener 返回 false，不影响原来的点击逻辑。 */
    private void attachTap(final View v, final int level) {
        Fx.pressable(v, level, Fx.STYLE_BUTTON);
    }

    private void attachCardTap(final View v, final int level) {
        Fx.pressable(v, level, Fx.STYLE_CARD);
    }

    private void attachSmallTap(final View v, final int level) {
        Fx.pressable(v, level, Fx.STYLE_SMALL);
    }

    private void attachHapticTap(final View v, final int level) {
        Fx.pressable(v, level, Fx.STYLE_NONE);
    }

    /** 滑杆拖动时的轻震，70ms 节流，避免滴滴滴。 */
    private void tick() {
        long now = System.currentTimeMillis();
        if (now - lastTick < 70) return;
        lastTick = now;
        Haptics.tap(this, Haptics.LIGHT);
    }

    /** 未连接时显示的提示条 + 一键启动按钮。 */
    private View connectBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(ui.round(Ui.CARD_HI, 22));
        row.setPadding(ui.dp(14), ui.dp(10), ui.dp(10), ui.dp(10));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        connectTitle = ui.text(Lang.tr("执行器未安装"), 12f, Ui.SUB);
        texts.addView(connectTitle);
        connectHint = ui.text(Lang.tr("首次使用需授权 root 后安装"), 10.5f, Ui.FAINT);
        texts.addView(connectHint);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        connectBtn = ui.chip(Lang.tr("一键启动"), true);
        connectBtn.setTextSize(12f);
        connectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startHook();
            }
        });
        attachTap(connectBtn, Haptics.MEDIUM);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, ui.dp(36));
        row.addView(connectBtn, blp);

        connectRow = row;
        row.setVisibility(View.GONE);
        return row;
    }

    /** 覆盖安装 App 后，已装过执行器的用户提醒重装一次；入口以后在设置里。 */
    private void maybePromptExecutorReinstall() {
        if (chargeEditActive) return;
        final boolean installed = RootHook.hasInstalledExecutor(this);
        final long stamp;
        try {
            stamp = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
        } catch (Throwable t) {
            return;
        }
        SharedPreferences meta = getSharedPreferences("halo_meta", 0);
        long lastStamp = meta.getLong("last_package_update", 0L);
        meta.edit().putLong("last_package_update", stamp).apply();
        if (!installed) {
            // First run without an executor: offer installation once the screen settles.
            uiThread.postDelayed(new Runnable() {
                @Override public void run() {
                    if (isFinishing() || isDestroyed() || chargeEditActive) return;
                    if (!activeDialogs.isEmpty()) return;
                    if (!RootHook.hasInstalledExecutor(MainActivity.this)) showInstallExecutorDialog();
                }
            }, 800L);
            return;
        }
        if (lastStamp == stamp) return;
        uiThread.postDelayed(new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed()) return;
                showDialog(new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Lang.tr("检测到覆盖安装"))
                        .setMessage(Lang.tr("执行器可能仍是旧版本，建议现在重装。\n也可以稍后在 设置 → 执行器 里处理。"))
                        .setPositiveButton(Lang.tr("重装执行器"), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                startHookConfirmed();
                            }
                        })
                        .setNegativeButton(Lang.tr("稍后"), null)
                        .setCancelable(false));
            }
        }, 800L);
    }

    /** 首页一键启动；第一次安装执行器先弹确认，之后不再重复。 */
    private void startHook() {
        if (RootOps.isBusy()) {
            Toast.makeText(this, RootOps.isStopping() ? Lang.tr("正在停止，请稍候") : Lang.tr("正在启动，请稍候"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!RootHook.hasInstalledExecutor(this)) {
            showInstallExecutorDialog();
            return;
        }
        startHookConfirmed();
    }

    /** 首次安装确认；自动提示和点一键启动共用。 */
    private void showInstallExecutorDialog() {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("安装执行器"))
                .setMessage(Lang.tr("首次使用需要安装 Root 执行器。\n安装后，重装 / 重启入口在 设置 → 执行器。"))
                .setPositiveButton(Lang.tr("安装执行器"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        startHookConfirmed();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null)
                .setCancelable(false));
    }

    /** 已安装执行器的启动/重启路径；覆盖安装后的“重装执行器”也走这里。 */
    private void startHookConfirmed() {
        if (RootOps.isBusy()) {
            Toast.makeText(this, RootOps.isStopping() ? Lang.tr("正在停止，请稍候") : Lang.tr("正在启动，请稍候"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String model = Build.MODEL == null ? "" : Build.MODEL;
        String upperModel = model.toUpperCase();
        boolean knownModel = upperModel.contains("V2408A") || upperModel.contains("V2505A");
        if (!knownModel) {
            showDialog(new AlertDialog.Builder(this)
                    .setTitle(Lang.tr("不支持的机型"))
                    .setMessage(Lang.tr("当前版本支持的机型是 iQOO 13（V2408A）与 iQOO 15（V2505A）。\n当前机型：") + model + Lang.tr("\n已取消启动。"))
                    .setPositiveButton(Lang.tr("知道了"), null));
            return;
        }
        checkSystemAndStart();
    }

    /** 机型确认后，再检查 Android 版本。 */
    private void checkSystemAndStart() {
        String release = Build.VERSION.RELEASE == null ? "?" : Build.VERSION.RELEASE;
        int sdk = Build.VERSION.SDK_INT;
        if (sdk != 35 && sdk != 36 && sdk != 37) {
            showDialog(new AlertDialog.Builder(this)
                    .setTitle(Lang.tr("未验证的系统版本"))
                    .setMessage(Lang.tr("当前是 Android ") + release + Lang.tr("（SDK ") + sdk + Lang.tr("）。\n")
                            + Lang.tr("当前版本支持 Android 15（OOS5）/ 16（OOS6）/ 17（OOS7）；其它版本未验证，继续可能不会成功。\n仍要尝试吗？"))
                    .setPositiveButton(Lang.tr("继续"), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            reallyStartHook();
                        }
                    })
                    .setNegativeButton(Lang.tr("取消"), null));
            return;
        }
        reallyStartHook();
    }

    /** 机型/版本检查通过后，真正用 root 部署并启动执行器。 */
    private boolean reallyStartHook() {
        if (!RootOps.acquire(false)) return false;
        KplService.release(getApplicationContext());
        // 执行器只认 SharedPreferences。首次使用（还没改过任何设置）时
        // halo.xml 可能还不存在，启动前先把当前界面状态落盘，避免被当成无配置。
        uiThread.removeCallbacks(saveTask);
        startPendingAfterSave = true;
        retryStartAfterSave = false;
        syncRootBusyUi();
        persist();
        return true;
    }

    private void stopHook() {
        if (!RootOps.acquire(true)) {
            Toast.makeText(this, Lang.tr("正在处理，请稍候"), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, Lang.tr("正在停止执行器…"), Toast.LENGTH_SHORT).show();
        autoOffAt = 0;
        stopTour();
        flushSave();
        syncRootBusyUi();
        RootOps.launchStop(getApplicationContext());
    }

    private void confirmRemoveExecutor() {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("移除执行器"))
                .setMessage(Lang.tr("移除后系统灯光服务恢复接管。"))
                .setPositiveButton(Lang.tr("移除"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        startRemoveExecutor();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null)
                .setCancelable(false));
    }

    private void startRemoveExecutor() {
        if (RootOps.isBusy()) {
            Toast.makeText(this, RootOps.isStopping() ? Lang.tr("正在停止，请稍候") : Lang.tr("正在处理，请稍候"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!RootOps.acquire(false)) return;
        Toast.makeText(this, Lang.tr("正在移除执行器…"), Toast.LENGTH_SHORT).show();
        RootOps.launchRemove(getApplicationContext());
    }

    private void buildUi() {
        advancedBuilt = false;
        versionInfoText = null;
        stopBtn = null;
        removeExecBtn = null;
        packBtn = null;
        settingsBtn = null;
        dotBg = null;
        lastDotColor = Integer.MIN_VALUE;

        ScrollView sv = new ScrollView(this);
        mainScroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(false);
        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY,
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

        if (chargeEditActive) {
            sv.setBackground(new AuroraBackground());
            if (Build.VERSION.SDK_INT >= 35) {
                sv.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                    @Override
                    public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                        Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                        v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                        return insets;
                    }
                });
            }
            LinearLayout chargeRoot = new LinearLayout(this);
            chargeRoot.setOrientation(LinearLayout.VERTICAL);
            chargeRoot.setPadding(ui.dp(18), ui.dp(30), ui.dp(18), ui.dp(36));
            sv.addView(chargeRoot, new ViewGroup.LayoutParams(-1, -2));
            contentRoot = chargeRoot;
            buildChargeEditorUi(chargeRoot);
            setContentView(sv);
            refreshState();
            return;
        }

        // 27 front-end: fixed segmented page switch. The long card list is split into
        // Control / Effects / Tools, so every page stays short and focused.
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(new AuroraBackground());
        // 给滚动内容再加一层固定裁剪边界；即使 ScrollView/按压动画把内部裁剪打开，
        // 页头也不能画到顶栏或状态栏上方。
        FrameLayout scrollClip = new FrameLayout(this);
        scrollClip.setClipChildren(true);
        scrollClip.setClipToPadding(true);

        final LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(6));
        buildPageTabs(topBar);

        shell.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        scrollClip.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        shell.addView(scrollClip, new LinearLayout.LayoutParams(-1, 0, 1f));

        if (Build.VERSION.SDK_INT >= 35) {
            shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    topBar.setPadding(ui.dp(18) + bars.left, ui.dp(12) + bars.top,
                            ui.dp(18) + bars.right, ui.dp(6));
                    mainScroll.setPadding(bars.left, 0, bars.right, bars.bottom);
                    return insets;
                }
            });
        }

        pageHost = new FrameLayout(this);
        sv.addView(pageHost, new ViewGroup.LayoutParams(-1, -2));

        pageControl = newPage();
        pageTools = newPage();
        pageViews[0] = pageControl;
        pageViews[1] = pageTools;

        // ---- Page 0: control / preview -------------------------------------
        entranceHeader = header();
        pageControl.addView(entranceHeader, ui.lp(-1, -2, 0, 18));
        retrySave = ui.chip(Lang.tr("设置未保存 · 点此重试"), false);
        retrySave.setTextColor(Ui.WARN);
        retrySave.setOnClickListener(v -> retrySaveNow());
        attachTap(retrySave, Haptics.LIGHT);
        pageControl.addView(retrySave, ui.lp(-1, ui.dp(44), 0, 8));
        updateSaveWarning();

        pageControl.addView(connectBar(), ui.lp(-1, -2, 0, 10));
        entrancePreviewCard = previewCard();
        pageControl.addView(entrancePreviewCard, ui.lp(-1, -2, 0, 8));
        previewCap = ui.text("", 12f, Ui.SUB);
        previewCap.setGravity(Gravity.CENTER);
        pageControl.addView(previewCap, ui.lp(-1, -2, 0, 12));
        entrancePowerCard = powerCard();
        pageControl.addView(entrancePowerCard, ui.lp(-1, -2, 0, 12));
        entranceModeCard = modeCard();
        pageControl.addView(entranceModeCard, ui.lp(-1, -2, 0, 12));
        // Control and effects belong together; they stay on the same page.
        entranceEffectCard = effectCard();
        pageControl.addView(entranceEffectCard, ui.lp(-1, -2, 0, 12));
        entranceTimerCard = timerCard();
        pageControl.addView(entranceTimerCard, ui.lp(-1, -2, 0, 12));
        entranceStageCard = stageCard();
        pageControl.addView(entranceStageCard, ui.lp(-1, -2, 0, 0));

        LinearLayout controlFoot = new LinearLayout(this);
        controlFoot.setOrientation(LinearLayout.VERTICAL);
        controlFoot.setGravity(Gravity.CENTER);
        TextView cBrand = ui.text("Monster Halo · " + DeviceModel.current(), 10.5f, Ui.FAINT);
        cBrand.setGravity(Gravity.CENTER);
        controlFoot.addView(cBrand);
        TextView cVer = ui.text(Lang.tr("版本 ") + (appVersionLabel == null ? "" : appVersionLabel),
                10f, Ui.FAINT);
        cVer.setGravity(Gravity.CENTER);
        controlFoot.addView(cVer, ui.lp(-1, -2, 3, 0));
        controlGreeting = ui.text(FooterGreeting.text(), 10.5f, Ui.SUB);
        controlGreeting.setGravity(Gravity.CENTER);
        controlFoot.addView(controlGreeting, ui.lp(-1, -2, 6, 0));
        pageControl.addView(controlFoot, ui.lp(-1, -2, 22, 0));

        // ---- Page 1: tools ---------------------------------------------------
        pageTools.addView(pageHero(Lang.tr("更多"), Lang.tr("充电、试听与高级设置")),
                ui.lp(-1, -2, 0, 18));
        addCustomEffectButtons(pageTools);

        pageTools.addView(chargeCard(), ui.lp(-1, -2, 0, 12));

        tourBtn = ui.chip(tourRunning ? Lang.tr("停止试听") : Lang.tr("试听全部效果"), false);
        if (tourRunning) styleChip(tourBtn, true);
        tourBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleTour();
            }
        });
        attachTap(tourBtn, Haptics.MEDIUM);
        pageTools.addView(tourBtn, ui.lp(-1, ui.dp(50), 0, 14));

        advToggle = ui.chip(advOpen ? Lang.tr("安全  ⌄") : Lang.tr("安全  ›"), false);
        advToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                advOpen = !advOpen;
                if (advOpen && !advancedBuilt) {
                    buildAdvanced();
                    updateStatusUi();
                }
                if (advPanel.getParent() instanceof ViewGroup) {
                    TransitionManager.beginDelayedTransition(
                            (ViewGroup) advPanel.getParent(),
                            new AutoTransition().setDuration(180));
                }
                advPanel.setVisibility(advOpen ? View.VISIBLE : View.GONE);
                advToggle.setText(advOpen ? Lang.tr("安全  ⌄") : Lang.tr("安全  ›"));
            }
        });
        attachTap(advToggle, Haptics.MEDIUM);
        pageTools.addView(advToggle, ui.lp(-1, ui.dp(50), 0, 0));

        advPanel = new LinearLayout(this);
        advPanel.setOrientation(LinearLayout.VERTICAL);
        advPanel.setVisibility(advOpen ? View.VISIBLE : View.GONE);
        advPanel.setPadding(0, ui.dp(20), 0, 0);
        pageTools.addView(advPanel, ui.lp(-1, -2, 0, 0));
        if (advOpen) buildAdvanced();

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setGravity(Gravity.CENTER);
        TextView fBrand = ui.text("Monster Halo · " + DeviceModel.current(), 10.5f, Ui.FAINT);
        fBrand.setGravity(Gravity.CENTER);
        foot.addView(fBrand);
        TextView fVer = ui.text(Lang.tr("版本 ") + (appVersionLabel == null ? "" : appVersionLabel),
                10f, Ui.FAINT);
        fVer.setGravity(Gravity.CENTER);
        foot.addView(fVer, ui.lp(-1, -2, 3, 0));
        toolsGreeting = ui.text(FooterGreeting.text(), 10.5f, Ui.SUB);
        toolsGreeting.setGravity(Gravity.CENTER);
        foot.addView(toolsGreeting, ui.lp(-1, -2, 6, 0));
        pageTools.addView(foot, ui.lp(-1, -2, 22, 0));


        pageHost.addView(pageControl, new FrameLayout.LayoutParams(-1, -2));
        pageHost.addView(pageTools, new FrameLayout.LayoutParams(-1, -2));
        contentRoot = pageControl;
        selectPage(0, false);

        setContentView(shell);
        if (statusSnapshotValid) applyStatusUi(statusSnapshotFresh, statusSnapshotRaw);
        ensureModuleDragTrash();
        syncRootBusyUi();
    }

    private void addCustomEffectButtons(LinearLayout parent) {
        TextView customFxBtn = ui.chip(Lang.tr("自定义 Plus"), false);
        customFxBtn.setTextSize(13f);
        customFxBtn.setContentDescription(Lang.tr("自定义 Plus，打开自定义灯效编辑器"));
        customFxBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showCustomFxManager();
            }
        });
        attachTap(customFxBtn, Haptics.LIGHT);
        parent.addView(customFxBtn, ui.lp(-1, ui.dp(44), 0, 10));

        SpannableString ultraLabel = new SpannableString(Lang.tr("自定义 Ultra！\n开发者模式"));
        int ultraSub = ultraLabel.toString().indexOf('\n') + 1;
        ultraLabel.setSpan(new RelativeSizeSpan(0.72f), ultraSub, ultraLabel.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ultraLabel.setSpan(new ForegroundColorSpan(Ui.FAINT), ultraSub, ultraLabel.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView customPlusBtn = ui.chip("", false);
        customPlusBtn.setText(ultraLabel);
        customPlusBtn.setTextSize(13f);
        customPlusBtn.setGravity(Gravity.CENTER);
        customPlusBtn.setLineSpacing(ui.dp(1), 1f);
        customPlusBtn.setContentDescription(Lang.tr("自定义 Ultra！，开发者模式"));
        customPlusBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showCustomPlusManager();
            }
        });
        attachTap(customPlusBtn, Haptics.LIGHT);
        parent.addView(customPlusBtn, ui.lp(-1, ui.dp(56), 0, 10));
    }

    private void jumpToEffects() {
        selectPage(0, true);
        if (mainScroll == null || entranceEffectCard == null) return;
        mainScroll.postDelayed(new Runnable() {
            @Override public void run() {
                // 保存后会延迟滚到效果卡；若用户已经切到“更多”，这次滚动必须取消，
                // 否则会把“更多”页滚过头，顶部露出被裁掉的半截按钮。
                if (currentPage != 0) return;
                if (mainScroll == null || entranceEffectCard == null) return;
                int[] card = new int[2];
                int[] scroll = new int[2];
                entranceEffectCard.getLocationOnScreen(card);
                mainScroll.getLocationOnScreen(scroll);
                int y = mainScroll.getScrollY() + card[1] - scroll[1] - ui.dp(12);
                mainScroll.smoothScrollTo(0, Math.max(0, y));
            }
        }, 220L);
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
        settingsBtn.setContentDescription(Lang.tr("设置，更改控制方式"));
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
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
            page.setTranslationY(ui.dp(30));
            page.setScaleX(0.94f);
            page.setScaleY(0.94f);
            page.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(430L)
                    .setInterpolator(new DecelerateInterpolator(1.7f))
                    .start();
        } else if (page != null) {
            page.setAlpha(1f);
            page.setTranslationY(0f);
            page.setScaleX(1f);
            page.setScaleY(1f);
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
        anim.setDuration(330L);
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
        return head;
    }

    // ---------------- 开场 ----------------

    private void openEntranceClip(View v) {
        View current = v;
        while (current != null) {
            if (current instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) current;
                // 入场弹性只允许在 ScrollView 内部溢出；滚动容器自己继续裁剪，
                // 否则入场期间页头会画到顶栏/状态栏上。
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
        if (contentRoot == null || mainScroll == null || preview == null
                || entranceHeader == null || entrancePreviewCard == null
                || entrancePowerCard == null || entranceModeCard == null
                || entranceEffectCard == null || entranceStageCard == null
                || brandTitle == null || brandSubtitle == null || brandStatusChip == null
                || settingsBtn == null) {
            return;
        }
        entranceRunning = true;
        contentRoot.setAlpha(1f);
        // The spring overshoots a little above scale 1; open the ancestor clip so
        // cards/titles never get that classic chopped-corner/edge cut while landing.
        openEntranceClip(pageTabTrack);
        openEntranceClip(settingsBtn);
        openEntranceClip(brandTitle);
        openEntranceClip(entranceHeader);
        openEntranceClip(entrancePreviewCard);
        openEntranceClip(entrancePowerCard);
        openEntranceClip(entranceModeCard);
        openEntranceClip(entranceEffectCard);
        openEntranceClip(entranceStageCard);

        // Layer 0: the tabs and the tiny settings door land first.
        if (pageTabTrack != null) {
            pageTabTrack.setAlpha(0f);
            pageTabTrack.setTranslationY(ui.dp(-16));
            pageTabTrack.setScaleX(0.92f);
            pageTabTrack.setScaleY(0.92f);
        }
        setEntranceStart(settingsBtn, 12f, 0.90f);

        // Layer 1: wordmark -> subtitle -> status chip.
        setEntranceStart(brandTitle, 26f, 0.84f);
        setEntranceStart(brandSubtitle, 18f, 0.94f);
        setEntranceStart(brandStatusChip, 16f, 0.90f);

        // Layer 2: phone arrives from below with a big, soft spring.
        entrancePreviewCard.setAlpha(0f);
        entrancePreviewCard.setTranslationY(ui.dp(54));
        entrancePreviewCard.setScaleX(0.80f);
        entrancePreviewCard.setScaleY(0.80f);
        setEntranceStart(previewCap, 16f, 0.96f);

        // Layer 3: control -> mode -> effects -> stage.
        setEntranceStart(entrancePowerCard, 40f, 0.90f);
        setEntranceStart(entranceModeCard, 40f, 0.90f);
        setEntranceStart(entranceEffectCard, 44f, 0.89f);
        setEntranceStart(entranceStageCard, 44f, 0.89f);
        prepareEntranceChildren(effectEntranceChildren, entranceEffectCard);
        prepareEntranceChildren(stageEntranceChildren, entranceStageCard);

        entrancePreDraw = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (entrancePreDraw != null) {
                    ViewTreeObserver vto = mainScroll != null
                            ? mainScroll.getViewTreeObserver() : null;
                    if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(entrancePreDraw);
                    entrancePreDraw = null;
                }
                startEntranceAnimation();
                return true;
            }
        };
        mainScroll.getViewTreeObserver().addOnPreDrawListener(entrancePreDraw);
    }

    private void setEntranceStart(View v, float offsetDp, float scale) {
        if (v == null) return;
        v.setAlpha(0f);
        v.setTranslationY(ui.dp(offsetDp));
        v.setScaleX(scale);
        v.setScaleY(scale);
    }

    /** 卡片外壳先出现，卡片里的每一行再晚半拍浮上来；只动不透明子项。 */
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
        // A slow, staggered spring cascade: tabs -> hero -> phone -> controls -> effects.
        animateEntranceView(pageTabTrack, 0L, 820L, ENTRANCE_HEADER_SPRING);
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
        animateEntranceView(entranceModeCard, 1430L, 1140L, ENTRANCE_CARD_SPRING);
        animateEntranceView(entranceEffectCard, 1660L, 1200L, ENTRANCE_CARD_SPRING);
        animateEntranceChildren(effectEntranceChildren, 1830L, 42L, 620L);
        animateEntranceView(entranceStageCard, 1930L, 1200L, ENTRANCE_CARD_SPRING);
        animateEntranceChildren(stageEntranceChildren, 2110L, 46L, 620L);

        if (entranceEnd != null) uiThread.removeCallbacks(entranceEnd);
        entranceEnd = new Runnable() {
            @Override public void run() {
                entranceEnd = null;
                if (!entranceRunning) return;
                entranceRunning = false;
                restoreEntranceClip();
                syncRootBusyUi();
                syncHealthPackUi();
            }
        };
        uiThread.postDelayed(entranceEnd, 3900L);
    }

    /**
     * 四灯全亮时预览卡像接住了一股力：先轻轻收一点，再弹回原位。
     * 这里只改变缩放/位移，不叠任何发光，灯的颜色和亮度上限保持原样。
     */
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
            ViewTreeObserver vto = mainScroll != null ? mainScroll.getViewTreeObserver() : null;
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
                contentRoot, pageTabTrack, entranceHeader, brandTitle, brandSubtitle, brandStatusChip,
                settingsBtn, entrancePreviewCard, previewCap,
                entrancePowerCard, entranceModeCard, entranceEffectCard, entranceStageCard,
                tourBtn, advToggle
        };
        for (View v : views) {
            if (v == null) continue;
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
        }
        restoreEntranceChildren(effectEntranceChildren);
        restoreEntranceChildren(stageEntranceChildren);
        if (preview != null) preview.finishLightsEntrance();
        syncRootBusyUi();
        syncHealthPackUi();
    }

    private void restoreEntranceChildren(List<EntranceChild> children) {
        for (EntranceChild child : children) {
            child.view.animate().cancel();
            child.view.setAlpha(child.alpha);
            child.view.setTranslationY(child.translationY);
        }
        children.clear();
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
        setDotColor(Ui.FAINT);
        chip.addView(statusDot, new LinearLayout.LayoutParams(ui.dp(7), ui.dp(7)));

        statusText = ui.text(Lang.tr("未连接"), 11f, Ui.SUB);
        // “执行器可更新”会作为同一状态文本的第二行小字追加，行距留一点点，避免挤在一起。
        statusText.setLineSpacing(ui.dp(1), 1f);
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
        // 下方已有四个可访问的色球；预览只做装饰，避免读屏承诺不存在的点击动作。
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.setOnLamp(new HaloPreview.OnLamp() {
            @Override
            public void onLamp(int i) {
                pickColor(i);
            }
        });
        card.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    /** 预览滚出屏幕后暂停 60fps 演示动画，滚回来立刻恢复；不改变灯效和最终画面。 */
    private void updatePreviewAnimation() {
        if (preview == null) return;
        boolean visible = activityResumed && preview.getGlobalVisibleRect(previewRect);
        preview.setHostResumed(visible);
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
        power.setChecked(mode != 11);
        power.setOnChange(new ToggleView.OnChange() {
            @Override
            public void on(boolean on) {
                if (on) {
                    stopTour();
                    if (workModeOn) {
                        // 官方 Type 模块仍然有效时，mode 只需离开 11；基础预设丢失也不影响它。
                        int base = usableLastMode();
                        mode = base == 11 ? 0 : base;
                    } else {
                        int target = usableLastMode();
                        if (target == 11) {
                            power.setChecked(false);
                            Toast.makeText(MainActivity.this,
                                    Lang.tr("没有可用预设模块，请先恢复默认模块"), Toast.LENGTH_SHORT).show();
                            save();
                            refreshState();
                            return;
                        }
                        mode = target;
                    }
                } else {
                    stopTour();
                    autoOffAt = 0;
                    if (mode != 11) lastMode = mode;
                    mode = 11;
                    repairLastMode();
                    // 关闭是控制命令，不能只排进异步保存队列；先把 mode=11 同步落盘，
                    // 避免关灯后立刻被杀时执行器仍读到旧 mode 继续点亮。
                    sp.edit().putInt("mode", 11).commit();
                }
                save();
                if (!on) flushSave();
                refreshState();
            }
        });
        attachCardTap(power, Haptics.MEDIUM);
        row.addView(power);

        card.addView(row);
        return card;
    }

    private View modeCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("模式选择")));

        FrameLayout track = new FrameLayout(this);
        track.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Ui.INSET);
        trackBg.setCornerRadius(ui.dp(20));
        track.setBackground(trackBg);

        modeThumb = new View(this);
        modeThumb.setBackground(ui.glassPillBg());
        track.addView(modeThumb, new FrameLayout.LayoutParams(0, ui.dp(44)));

        LinearLayout segments = new LinearLayout(this);
        segments.setOrientation(LinearLayout.HORIZONTAL);
        modeAlwaysSeg = modeSegment(Lang.tr("永远亮"), true);
        modeFollowSeg = modeSegment(Lang.tr("跟随系统"), false);
        segments.addView(modeAlwaysSeg, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        segments.addView(modeFollowSeg, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        track.addView(segments, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, ui.dp(44)));
        modeTrack = track;
        track.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                                 int oldLeft, int oldTop, int oldRight, int oldBottom) {
                positionModeThumb(false);
            }
        });
        card.addView(track, ui.lp(-1, ui.dp(50), 14, 0));

        modeDescription = ui.text(modeDescText(exclusiveMode), 12f, Ui.SUB);
        modeDescription.setLineSpacing(ui.dp(1.4f), 1f);
        card.addView(modeDescription, ui.lp(-1, -2, 12, 0));

        refreshModeUi();
        return card;
    }

    private String modeDescText(boolean always) {
        return always
                ? Lang.tr("官方灯效不接管")
                : Lang.tr("官方灯效结束后恢复");
    }

    private TextView modeSegment(String title, final boolean always) {
        TextView seg = ui.text(title, 14f, Ui.SUB);
        seg.setGravity(Gravity.CENTER);
        seg.setTypeface(Ui.MEDIUM);
        seg.setSingleLine(true);
        seg.setClickable(true);
        seg.setBackground(null);
        seg.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        Fx.pressable(seg, Haptics.LIGHT, Fx.STYLE_SMALL);
        seg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                setExclusiveMode(always);
            }
        });
        return seg;
    }

    private void refreshModeUi() {
        if (modeAlwaysSeg == null || modeFollowSeg == null) return;
        modeAlwaysSeg.setSelected(exclusiveMode);
        modeFollowSeg.setSelected(!exclusiveMode);
        modeAlwaysSeg.setTextColor(exclusiveMode ? Ui.TEXT : Ui.SUB);
        modeFollowSeg.setTextColor(exclusiveMode ? Ui.SUB : Ui.TEXT);
        positionModeThumb(true);
        String desc = modeDescText(exclusiveMode);
        if (modeDescription != null && !desc.contentEquals(modeDescription.getText())) {
            Fx.fadeSwap(modeDescription, new Runnable() {
                @Override public void run() {
                    modeDescription.setText(modeDescText(exclusiveMode));
                }
            });
        }
        modeAlwaysSeg.setContentDescription(Lang.tr("永远亮，通知、充电等官方灯效无法打断")
                + (exclusiveMode ? Lang.tr("，已选") : ""));
        modeFollowSeg.setContentDescription(Lang.tr("跟随系统，通知、充电等官方灯效会暂时接管，结束后自动恢复")
                + (exclusiveMode ? "" : Lang.tr("，已选")));
    }

    private void positionModeThumb(boolean animate) {
        if (modeTrack == null || modeThumb == null) return;
        int inner = modeTrack.getWidth() - modeTrack.getPaddingLeft() - modeTrack.getPaddingRight();
        if (inner <= 0) {
            if (animate) modeTrack.post(new Runnable() {
                @Override public void run() {
                    positionModeThumb(false);
                }
            });
            return;
        }
        int half = inner / 2;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) modeThumb.getLayoutParams();
        if (lp.width != half) {
            lp.width = half;
            modeThumb.setLayoutParams(lp);
        }
        float target = exclusiveMode ? 0f : half;
        if (modeThumbAnim != null) {
            modeThumbAnim.cancel();
            modeThumbAnim = null;
        }
        if (!animate || Math.abs(modeThumb.getTranslationX() - target) < 0.5f) {
            modeThumb.setTranslationX(target);
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(modeThumb.getTranslationX(), target);
        a.setDuration(330);
        a.setInterpolator(new DecelerateInterpolator(1.8f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                modeThumb.setTranslationX((Float) animation.getAnimatedValue());
            }
        });
        modeThumbAnim = a;
        a.start();
    }

    private void setExclusiveMode(boolean always) {
        if (exclusiveMode == always) return;
        exclusiveMode = always;
        refreshModeUi();
        save();
        flushSave();
        Toast.makeText(this, always
                ? Lang.tr("已切换：永远亮（官方灯效无法打断）")
                : Lang.tr("已切换：跟随系统（官方灯效结束后自动恢复）"), Toast.LENGTH_SHORT).show();
    }

    // ---------------- 充电灯效 ----------------

    private View chargeCard() {
        LinearLayout card = ui.card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ui.title(Lang.tr("充电灯效"), 16.5f, Ui.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1f));

        chargeToggle = new ToggleView(this);
        chargeToggle.setChecked(chargeEnabled);
        chargeToggle.setContentDescription(Lang.tr("充电灯效开关"));
        chargeToggle.setOnChange(new ToggleView.OnChange() {
            @Override public void on(boolean on) {
                setChargeEnabled(on);
            }
        });
        attachCardTap(chargeToggle, Haptics.MEDIUM);
        row.addView(chargeToggle);
        card.addView(row);

        chargeSummary = ui.text("", 11.5f, Ui.SUB);
        card.addView(chargeSummary, ui.lp(-1, -2, 6, 0));

        chargeBody = new LinearLayout(this);
        chargeBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(chargeBody, ui.lp(-1, -2, 10, 0));
        buildChargeBody();
        refreshChargeUi();
        return card;
    }

    private void refreshChargeUi() {
        if (chargeToggle != null && chargeToggle.isChecked() != chargeEnabled) {
            chargeToggle.setChecked(chargeEnabled);
        }
        if (chargeSummary == null) return;
        String text;
        if (!chargeEnabled) text = Lang.tr("未开启。打开后充电时按下面区间生效。");
        else if (chargeRules.isEmpty() && chargeFull == null) text = Lang.tr("已开启。还没有区间或充满效果。");
        else text = Lang.tr("已开启，充电时按下面区间切换（不用开上面的“光环”开关）。");
        chargeSummary.setText(text);
    }

    private void setChargeEnabled(boolean on) {
        if (chargeEditActive) return;
        if (on) seedDefaultChargeRulesIfNeeded();
        chargeEnabled = on;
        refreshChargeUi();
        refreshChargeCardBody();
        save();
        flushSave();
        Toast.makeText(this, on ? Lang.tr("充电灯效已开启") : Lang.tr("充电灯效已关闭"),
                Toast.LENGTH_SHORT).show();
    }

    private void refreshChargeCardLater() {
        uiThread.postDelayed(new Runnable() {
            @Override public void run() {
                if (chargeEditActive || isFinishing() || isDestroyed()) return;
                refreshChargeUi();
                refreshChargeCardBody();
            }
        }, 80L);
    }

    private void refreshChargeCardBody() {
        if (chargeEditActive || chargeBody == null) return;
        chargeBody.removeAllViews();
        buildChargeBody();
    }

    private void buildChargeBody() {
        LinearLayout body = chargeBody;
        if (body == null) return;
        for (int i = 0; i < chargeRules.size(); i++) {
            final ChargeRule rule = chargeRules.get(i);
            final int index = i;
            LinearLayout row = chargeTierRow(rule.effect,
                    rule.start + Lang.tr("%–") + rule.end + "%",
                    rule.effect.summary(),
                    new Runnable() {
                        @Override public void run() {
                            startChargeEffectEdit(false, index);
                        }
                    },
                    new Runnable() {
                        @Override public void run() {
                            confirmDeleteChargeRule(rule);
                        }
                    },
                    Lang.tr("删除 ") + rule.start + Lang.tr("%–") + rule.end + Lang.tr("% 这一档"));
            body.addView(row, ui.lp(-1, -2, 0, 6));
        }

        LinearLayout fullRow = chargeTierRow(chargeFull, Lang.tr("100% 充满"),
                chargeEffectLine(chargeFull, true),
                new Runnable() {
                    @Override public void run() {
                        startChargeEffectEdit(true, -1);
                    }
                },
                chargeFull == null ? null : new Runnable() {
                    @Override public void run() {
                        confirmDeleteChargeFull();
                    }
                },
                Lang.tr("删除 100% 充满档"));
        body.addView(fullRow, ui.lp(-1, -2, 0, 6));

        TextView add = ui.chip(Lang.tr("+ 添加区间"), false);
        add.setTextSize(12.5f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                addChargeRule();
            }
        });
        attachTap(add, Haptics.MEDIUM);
        body.addView(add, ui.lp(-1, ui.dp(42), 6, 6));

    }

    /** 列表一行：四个色点 + 区间 + 效果摘要 + 进入 + 删除。 */
    private LinearLayout chargeTierRow(ChargeEffect effect, String rangeLabel, String summary,
                                       final Runnable editAction, final Runnable deleteAction,
                                       String deleteDescription) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(10), ui.dp(9), ui.dp(6), ui.dp(9));
        row.setBackground(ui.round(Ui.INSET, 15));

        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.rightMargin = ui.dp(10);
        row.addView(chargeColorTag(effect), dlp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView range = ui.text(rangeLabel, 13.5f, Ui.TEXT);
        range.setTypeface(Ui.MEDIUM);
        texts.addView(range);
        TextView desc = ui.text(summary, 11.5f, Ui.SUB);
        desc.setSingleLine(true);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(desc, ui.lp(-1, -2, 2, 0));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.leftMargin = ui.dp(4);
        row.addView(ui.text("›", 20f, Ui.FAINT), alp);
        if (deleteAction != null) {
            TextView del = ui.text("✕", 14f, Ui.WARN);
            del.setGravity(Gravity.CENTER);
            del.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            del.setContentDescription(deleteDescription);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    deleteAction.run();
                }
            });
            attachTap(del, Haptics.LIGHT);
            row.addView(del, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        }
        attachCardTap(row, Haptics.LIGHT);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                editAction.run();
            }
        });
        return row;
    }

    private TextView chargeColorTag(ChargeEffect effect) {
        TextView tag = ui.text(chargeColorLabel(effect), 11.5f, Ui.TEXT);
        tag.setTypeface(Ui.MEDIUM);
        tag.setGravity(Gravity.CENTER);
        tag.setMinWidth(ui.dp(38));
        tag.setSingleLine(true);
        tag.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        tag.setBackground(ui.round(Ui.CARD_HI, 10));
        return tag;
    }

    private String chargeColorLabel(ChargeEffect effect) {
        if (effect == null) return Lang.tr("未设");
        int[] colors = effect.colors;
        boolean off = effect.mode == 11;
        if (effect.stagesActive() && effect.stages != null && !effect.stages.isEmpty()) {
            Stage first = effect.stages.get(0);
            colors = first.colors;
            off = first.kind == Stage.KIND_PRESET && first.value == 11;
        }
        if (off || colors == null) return Lang.tr("关闭");
        int firstColor = 0;
        boolean haveColor = false;
        boolean anyOff = false;
        boolean sameColor = true;
        for (int i = 0; i < 4; i++) {
            if ((effect.lampOffMask & (1 << i)) != 0 || colors[i] == 0) {
                anyOff = true;
                continue;
            }
            if (!haveColor) {
                firstColor = colors[i];
                haveColor = true;
            } else if (colors[i] != firstColor) {
                sameColor = false;
            }
        }
        if (!haveColor) return Lang.tr("关闭");
        if (anyOff || !sameColor) return Lang.tr("多色");
        return chargeColorName(firstColor);
    }

    private String chargeColorName(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        if (max - min <= 18) {
            if (max >= 230) return Lang.tr("白");
            if (max <= 40) return Lang.tr("黑");
            return Lang.tr("灰");
        }
        float hue;
        if (max == r) {
            hue = 60f * ((g - b) / (float)(max - min));
        } else if (max == g) {
            hue = 60f * (2f + (b - r) / (float)(max - min));
        } else {
            hue = 60f * (4f + (r - g) / (float)(max - min));
        }
        if (hue < 0) hue += 360f;
        if (hue < 10f || hue >= 345f) return Lang.tr("红");
        if (hue < 25f) return Lang.tr("橙");
        if (hue < 45f) return Lang.tr("橙黄");
        if (hue < 70f) return Lang.tr("黄");
        if (hue < 160f) return Lang.tr("绿");
        if (hue < 200f) return Lang.tr("青");
        if (hue < 260f) return Lang.tr("蓝");
        if (hue < 300f) return Lang.tr("紫");
        return Lang.tr("粉");
    }

    private void confirmDeleteChargeRule(final ChargeRule rule) {
        AlertDialog confirm = showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("删除档位"))
                .setMessage(Lang.tr("删除 ") + rule.start + Lang.tr("%–") + rule.end + Lang.tr("% 这一档？"))
                .setPositiveButton(Lang.tr("删除"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dia, int which) {
                        chargeRules.remove(rule);
                        if (chargeRules.isEmpty() && chargeFull == null) chargeEnabled = false;
                        save();
                        flushSave();
                        refreshChargeUi();
                        refreshChargeCardBody();
                        Toast.makeText(MainActivity.this, Lang.tr("已删除"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
        attachDialogButtons(confirm);
    }

    private void confirmDeleteChargeFull() {
        AlertDialog confirm = showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("删除档位"))
                .setMessage(Lang.tr("删除 100% 充满这一档？"))
                .setPositiveButton(Lang.tr("删除"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dia, int which) {
                        chargeFull = null;
                        if (chargeRules.isEmpty()) chargeEnabled = false;
                        save();
                        flushSave();
                        refreshChargeUi();
                        refreshChargeCardBody();
                        Toast.makeText(MainActivity.this, Lang.tr("已删除"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
        attachDialogButtons(confirm);
    }

    /** 官方充电 0–6 档用 Type 3；100% 是一次性 Type 4。 */
    private ChargeEffect officialChargeEffect(int workType, int color, String name) {
        ChargeEffect e = new ChargeEffect();
        e.mode = 0;
        for (int i = 0; i < 4; i++) {
            e.colors[i] = color;
            e.bright[i] = 100;
        }
        e.brightAll = 100;
        e.periodMs = 2000;
        e.amp = 100;
        e.u18ms = 0;
        e.lampOffMask = 0;
        e.workModeOn = true;
        e.workMode = workType;
        e.workModeName = name;
        e.workTimingOn = true;
        int[] values = workType == 4
                ? new int[]{500, 9000, 500, 20, 20}
                : new int[]{1900, 100, 1900, 1100, 20};
        for (int lamp = 0; lamp < 4; lamp++) {
            System.arraycopy(values, 0, e.workTiming[lamp], 0, 5);
        }
        e.stages.clear();
        e.stageLoop = true;
        e.stagesOn = true;
        return e;
    }

    /** 官方 5 档：0–20 / 21–49 / 50–79 / 80–99 四段 + 100% 充满。 */
    private void fillOfficialChargeDefaults() {
        chargeRules.clear();
        int[][] defs = {
                {0, 20, 0xFFFF0D00},
                {21, 49, 0xFFFF4D00},
                {50, 79, 0xFFFF8C00},
                {80, 99, 0xFF1A66FF},
        };
        for (int[] d : defs) {
            ChargeRule r = new ChargeRule();
            r.start = d[0];
            r.end = d[1];
            r.effect = officialChargeEffect(3, d[2], Lang.tr("官方充电"));
            chargeRules.add(r);
        }
        chargeFull = officialChargeEffect(4, 0xFF1AFF00, Lang.tr("官方充满"));
        sortChargeRules();
    }

    private void seedDefaultChargeRulesIfNeeded() {
        if (!chargeRules.isEmpty() || chargeFull != null) return;
        fillOfficialChargeDefaults();
    }

    private String chargeEffectLine(ChargeEffect e, boolean full) {
        if (e == null) return Lang.tr("未设置");
        return e.summary() + (full ? Lang.tr(" · 一次性") : "");
    }

    private boolean chargeRangeValid(int start, int end, ChargeRule exclude) {
        if (start < 0 || end > 99 || start > end) return false;
        for (ChargeRule other : chargeRules) {
            if (other == exclude) continue;
            if (start <= other.end && end >= other.start) return false;
        }
        return true;
    }

    private int[] findFreeChargeRange() {
        sortChargeRules();
        int cursor = 0;
        for (ChargeRule r : chargeRules) {
            if (cursor < r.start) return new int[]{cursor, r.start - 1};
            if (cursor <= r.end) cursor = r.end + 1;
            if (cursor > 99) break;
        }
        if (cursor <= 99) return new int[]{cursor, 99};
        return null;
    }

    private ChargeEffect newChargeRuleEffect() {
        ChargeEffect e = captureChargeEffect();
        if (e.mode == 11 && !e.workModeOn) {
            e = chargeRules.isEmpty()
                    ? officialChargeEffect(3, 0xFF1A66FF, Lang.tr("官方充电"))
                    : chargeRules.get(0).effect.copy();
        }
        return e;
    }

    private void addChargeRule() {
        if (chargeRules.size() >= MAX_CHARGE_RULES) {
            Toast.makeText(this, Lang.tr("最多 ") + MAX_CHARGE_RULES + Lang.tr(" 个区间"), Toast.LENGTH_SHORT).show();
            return;
        }
        int[] gap = findFreeChargeRange();
        if (gap == null) {
            chooseChargeRuleToSplit();
            return;
        }
        ChargeRule r = new ChargeRule();
        r.start = gap[0];
        r.end = gap[1];
        r.effect = newChargeRuleEffect();
        startNewChargeRuleEdit(r, null, 0, 0);
    }

    private void chooseChargeRuleToSplit() {
        if (chargeEditActive) return;
        final List<ChargeRule> candidates = new ArrayList<ChargeRule>();
        final List<String> labels = new ArrayList<String>();
        for (ChargeRule r : chargeRules) {
            if (r.end > r.start) {
                candidates.add(r);
                labels.add(r.start + Lang.tr("%–") + r.end + "%  " + r.effect.summary());
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, Lang.tr("每档都只有 1%；先删掉一个再添加"), Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog d = showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("添加档位：选一个来拆分"))
                .setItems(labels.toArray(new String[labels.size()]),
                        new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dia, int which) {
                        startSplitChargeRule(candidates.get(which));
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
        attachDialogButtons(d);
    }

    private void startSplitChargeRule(final ChargeRule rule) {
        if (rule == null || rule.end <= rule.start) return;
        if (chargeRules.size() >= MAX_CHARGE_RULES) {
            Toast.makeText(this, Lang.tr("最多 ") + MAX_CHARGE_RULES + Lang.tr(" 个区间"), Toast.LENGTH_SHORT).show();
            return;
        }
        // 先把普通灯效的待保存改动落盘，避免后面临时缩短区间被顺手写进 prefs。
        flushSave();
        uiThread.removeCallbacks(saveTask);
        int oldStart = rule.start;
        int oldEnd = rule.end;
        int split = oldStart + (oldEnd - oldStart + 1) / 2;
        ChargeRule added = new ChargeRule();
        added.start = split;
        added.end = oldEnd;
        added.effect = rule.effect.copy();
        rule.end = split - 1;
        Toast.makeText(this, Lang.tr("已从 ") + oldStart + Lang.tr("%–") + oldEnd + Lang.tr("% 拆出一档；保存后生效"),
                Toast.LENGTH_SHORT).show();
        startNewChargeRuleEdit(added, rule, oldStart, oldEnd);
    }

    private void startNewChargeRuleEdit(ChargeRule rule, ChargeRule splitRule,
                                        int splitOldStart, int splitOldEnd) {
        if (chargeEditActive) return;
        if (rule == null || chargeRules.size() >= MAX_CHARGE_RULES) {
            if (splitRule != null) {
                splitRule.start = splitOldStart;
                splitRule.end = splitOldEnd;
            }
            return;
        }
        if (!chargeRangeValid(rule.start, rule.end, rule)) {
            if (splitRule != null) {
                splitRule.start = splitOldStart;
                splitRule.end = splitOldEnd;
            }
            Toast.makeText(this, Lang.tr("这一档和已有区间重叠了"), Toast.LENGTH_SHORT).show();
            return;
        }
        chargeEditNewRule = rule;
        chargeEditSplitRule = splitRule;
        chargeEditSplitOldStart = splitOldStart;
        chargeEditSplitOldEnd = splitOldEnd;
        chargeEditStart = rule.start;
        chargeEditEnd = rule.end;
        beginChargeEdit(false, -1, rule.effect);
    }

    private void startChargeEffectEdit(boolean full, int index) {
        if (chargeEditActive) return;
        chargeEditSplitRule = null;
        chargeEditSplitOldStart = 0;
        chargeEditSplitOldEnd = 0;
        if (full) {
            chargeEditNewRule = null;
            ChargeEffect target = chargeFull != null
                    ? chargeFull : officialChargeEffect(4, 0xFF1AFF00, Lang.tr("官方充满"));
            beginChargeEdit(true, -1, target);
            return;
        }
        if (index < 0 || index >= chargeRules.size()) return;
        ChargeRule rule = chargeRules.get(index);
        chargeEditNewRule = null;
        chargeEditStart = rule.start;
        chargeEditEnd = rule.end;
        beginChargeEdit(false, index, rule.effect);
    }

    private void beginChargeEdit(boolean full, int index, ChargeEffect target) {
        if (chargeEditActive || target == null) return;
        dismissActiveDialogs();
        chargeEditReturnScroll = mainScroll != null ? mainScroll.getScrollY() : 0;
        finishEntranceAnimation();
        stopTour();
        flushSave();
        uiThread.removeCallbacks(saveTask);
        chargeEditBackup = captureChargeEditBackup();
        applyChargeEffectToUi(target);
        chargeEditActive = true;
        chargeEditFull = full;
        chargeEditRule = index;
        buildUi();
        refreshState();
        if (mainScroll != null) {
            mainScroll.post(new Runnable() {
                @Override public void run() {
                    mainScroll.scrollTo(0, 0);
                }
            });
        }
    }

    private void finishChargeEffectEdit(boolean saveEffect) {
        if (!chargeEditActive) return;
        ChargeRule targetRule = null;
        if (!chargeEditFull) {
            if (chargeEditNewRule != null) {
                targetRule = chargeEditNewRule;
            } else if (chargeEditRule >= 0 && chargeEditRule < chargeRules.size()) {
                targetRule = chargeRules.get(chargeEditRule);
            }
        }
        if (saveEffect && !chargeEditFull) {
            if (targetRule == null) {
                Toast.makeText(this, Lang.tr("充电区间已变化，请退出重试"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!chargeRangeValid(chargeEditStart, chargeEditEnd, targetRule)) {
                Toast.makeText(this, chargeEditStart > chargeEditEnd
                        ? Lang.tr("起始电量不能大于结束电量") : Lang.tr("区间和已有区间重叠了"),
                        Toast.LENGTH_SHORT).show();
                return;
            }
        }
        ChargeEffect captured = saveEffect ? captureChargeEffect() : null;
        if (saveEffect) {
            if (chargeEditFull) {
                chargeFull = captured;
            } else if (targetRule != null) {
                targetRule.start = chargeEditStart;
                targetRule.end = chargeEditEnd;
                targetRule.effect = captured;
                if (chargeEditNewRule != null && !chargeRules.contains(targetRule)) {
                    chargeRules.add(targetRule);
                }
                sortChargeRules();
            }
        } else if (chargeEditNewRule != null && chargeEditSplitRule != null) {
            chargeEditSplitRule.start = chargeEditSplitOldStart;
            chargeEditSplitRule.end = chargeEditSplitOldEnd;
            sortChargeRules();
        }
        chargeEditActive = false;
        chargeEditFull = false;
        chargeEditRule = -1;
        chargeEditNewRule = null;
        chargeEditSplitRule = null;
        chargeEditSplitOldStart = 0;
        chargeEditSplitOldEnd = 0;
        chargeEditStart = 0;
        chargeEditEnd = 0;
        restoreChargeEditBackup(chargeEditBackup);
        chargeEditBackup = null;
        buildUi();
        refreshState();
        updateStatusUi();
        if (mainScroll != null) {
            final int y = chargeEditReturnScroll;
            mainScroll.post(new Runnable() {
                @Override public void run() {
                    if (mainScroll != null) mainScroll.scrollTo(0, y);
                }
            });
        }
        if (saveEffect) {
            save();
            flushSave();
        }
        Toast.makeText(this, saveEffect ? Lang.tr("已保存充电灯效") : Lang.tr("已取消编辑"), Toast.LENGTH_SHORT).show();
    }

    private String chargeEditTitle() {
        if (chargeEditFull) return Lang.tr("正在编辑 100% 充满灯效");
        return chargeEditNewRule != null ? Lang.tr("正在添加充电区间") : Lang.tr("正在编辑充电区间");
    }

    private void addChargeEditActions(LinearLayout root, boolean top) {
        LinearLayout card = ui.card();
        if (top) {
            card.addView(ui.eyebrow(Lang.tr("充电灯效")));
            card.addView(ui.title(chargeEditTitle(), 18f, Ui.TEXT), ui.lp(-1, -2, 6, 0));
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = ui.chip(Lang.tr("取消"), false);
        cancel.setTextSize(13f);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finishChargeEffectEdit(false);
            }
        });
        attachTap(cancel, Haptics.LIGHT);
        TextView save = ui.chip(Lang.tr("保存灯效"), true);
        save.setTextSize(13f);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finishChargeEffectEdit(true);
            }
        });
        attachTap(save, Haptics.MEDIUM);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        clp.rightMargin = ui.dp(8);
        row.addView(cancel, clp);
        row.addView(save, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        card.addView(row, ui.lp(-1, -2, top ? 12 : 10, 0));
        root.addView(card, ui.lp(-1, -2, 0, top ? 14 : 12));
    }

    private View chargeRangeCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("电量范围")));
        final TextView startText = ui.text(Lang.tr("起始电量  ") + chargeEditStart + "%", 13f, Ui.TEXT);
        card.addView(startText, ui.lp(-1, -2, 10, 0));
        SeekBar ss = ui.slider(99, Math.max(0, Math.min(99, chargeEditStart)), Lang.tr("起始电量"));
        ss.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                chargeEditStart = progress;
                startText.setText(Lang.tr("起始电量  ") + progress + "%");
            }
        });
        card.addView(ss, ui.lp(-1, -2, 0, 0));

        final TextView endText = ui.text(Lang.tr("结束电量  ") + chargeEditEnd + "%", 13f, Ui.TEXT);
        card.addView(endText, ui.lp(-1, -2, 10, 0));
        SeekBar es = ui.slider(99, Math.max(0, Math.min(99, chargeEditEnd)), Lang.tr("结束电量"));
        es.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                chargeEditEnd = progress;
                endText.setText(Lang.tr("结束电量  ") + progress + "%");
            }
        });
        card.addView(es, ui.lp(-1, -2, 0, 0));
        return card;
    }

    private void buildChargeEditorUi(LinearLayout root) {
        // 编辑器页面不创建主屏的状态/电源/模式卡片，清掉旧引用，避免后台刷新碰旧 View。
        retrySave = null;
        connectTitle = null;
        connectHint = null;
        connectBtn = null;
        stopBtn = null;
        removeExecBtn = null;
        packBtn = null;
        power = null;
        chargeSummary = null;
        chargeToggle = null;
        chargeBody = null;
        tourBtn = null;
        advToggle = null;
        advPanel = null;
        modeAlwaysSeg = null;
        modeFollowSeg = null;
        modeDescription = null;
        modeTrack = null;
        modeThumb = null;
        modeThumbAnim = null;
        speedSlider = null;
        brightSlider = null;
        preview = null;
        previewCap = null;

        addChargeEditActions(root, true);
        if (!chargeEditFull) {
            root.addView(chargeRangeCard(), ui.lp(-1, -2, 0, 12));
        }
        entrancePreviewCard = previewCard();
        root.addView(entrancePreviewCard, ui.lp(-1, -2, 0, 8));
        previewCap = ui.text("", 12f, Ui.SUB);
        previewCap.setGravity(Gravity.CENTER);
        root.addView(previewCap, ui.lp(-1, -2, 0, 12));
        entranceEffectCard = effectCard();
        root.addView(entranceEffectCard, ui.lp(-1, -2, 0, 12));
        entranceStageCard = stageCard();
        root.addView(entranceStageCard, ui.lp(-1, -2, 0, 12));
        addChargeEditActions(root, false);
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
            KplService.stop(MainActivity.this);
            Toast.makeText(MainActivity.this, Lang.tr("KPL 灯效已停止"), Toast.LENGTH_SHORT).show();
        });
        card.addView(stop, ui.lp(-1, ui.dp(38), 6, 0));
        return card;
    }

    private void startKpl(final int subtype) {
        if (RootOps.isBusy()) {
            Toast.makeText(this, Lang.tr("正在处理，请稍候"), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, Lang.tr("正在切换 KPL…"), Toast.LENGTH_SHORT).show();
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if (BinderService.isRunning()) BinderService.stopForRouteSwitch(app);
                    if (RootHook.hasInstalledExecutor(app)) {
                        RootHook.stop(app);
                    }
                } catch (Throwable ignored) {
                }
                KplService.start(app, subtype);
                uiThread.post(new Runnable() {
                    @Override public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(MainActivity.this, Lang.tr("KPL 灯效已启动"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }, "kpl-root-switch").start();
    }

    private View effectCard() {
        LinearLayout card = ui.card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("效果")), new LinearLayout.LayoutParams(0, -2, 1f));
        effCurrent = ui.text("", 12.5f, Ui.PINK);
        effCurrent.setTypeface(Ui.MEDIUM);
        head.addView(effCurrent);
        card.addView(head);

        effRow = new LinearLayout(this);
        effRow.setOrientation(LinearLayout.VERTICAL);
        effRow.setOnDragListener(new View.OnDragListener() {
            @Override public boolean onDrag(View v, DragEvent event) {
                return onModuleGridDrag(event);
            }
        });
        card.addView(effRow, ui.lp(-1, -2, 10, 0));
        buildEffects();

        TextView plus = ui.text("+", 24f, Ui.SUB);
        plus.setGravity(Gravity.CENTER);
        plus.setTypeface(Ui.MEDIUM);
        plus.setContentDescription(Lang.tr("官方灯效选择"));
        GradientDrawable plusBg = new GradientDrawable();
        plusBg.setColor(Ui.INSET);
        plusBg.setCornerRadius(ui.dp(14));
        plus.setBackground(plusBg);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTypeDev();
            }
        });
        attachTap(plus, Haptics.MEDIUM);
        card.addView(plus, ui.lp(-1, ui.dp(46), 8, 0));

        TextView moduleHint = ui.text(Lang.tr("长按模块管理"), 10f, Ui.FAINT);
        moduleHint.setGravity(Gravity.CENTER);
        card.addView(moduleHint, ui.lp(-1, -2, 6, 0));
        if (chargeEditActive) moduleHint.setVisibility(View.GONE);

        card.addView(ui.divider());

        LinearLayout sHead = new LinearLayout(this);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);
        sHead.addView(ui.label(Lang.tr("速度")), new LinearLayout.LayoutParams(0, -2, 1f));
        speedVal = ui.text("", 12.5f, Ui.SUB);
        sHead.addView(speedVal);
        card.addView(sHead);

        SeekBar speed = ui.slider(9700, Math.max(0, Math.min(9700, periodMs - 300)), Lang.tr("灯效速度"));
        speedSlider = speed;
        speed.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (syncingPeriod) return;
                if (fromUser) tick();
                periodMs = progress + 300;
                syncPeriodControls();
                speedVal.setText(speedLabel());
                applyPreviewState();
                if (previewCap != null) previewCap.setText(capText());
                save();
            }
        });
        card.addView(speed, ui.lp(-1, -2, 8, 0));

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
            @Override
            public void onClick(View v) {
                int c = cols[LAMP_DISPLAY_ORDER[0]];
                for (int i = 0; i < 4; i++) cols[i] = c;
                refreshColorState();
                save();
            }
        });
        attachTap(same, Haptics.LIGHT);
        TextView reset = ui.chip(Lang.tr("重置颜色"), false);
        reset.setTextSize(12.5f);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                System.arraycopy(DEFAULT_COLORS, 0, cols, 0, 4);
                refreshColorState();
                save();
                Toast.makeText(MainActivity.this, Lang.tr("已恢复默认颜色"), Toast.LENGTH_SHORT).show();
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

        SeekBar bs = ui.slider(99, Math.max(0, Math.min(99, brightAll - 1)), Lang.tr("整体亮度"));
        brightSlider = bs;
        bs.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) tick();
                brightAll = progress + 1;
                for (int i = 0; i < 4; i++) bright[i] = brightAll;
                if (brightVal != null) brightVal.setText(brightAll + "%");
                setSliderState(s, brightAll + "%");
                applyPreviewState();
                save();
            }
        });
        card.addView(bs, ui.lp(-1, -2, 8, 0));

        return card;
    }

    // ---------------- 自定义 Plus ----------------

    private int firstFreeCustomSlot() {
        for (int i = 0; i < customFxOn.length; i++) if (!customFxOn[i]) return i;
        return -1;
    }

    private String customShapeSummary(int slot) {
        int[][] sh = customFxShape[slot];
        return Lang.tr("亮起 ") + sh[0][0] + Lang.tr("% · 保持 ") + sh[0][1] + Lang.tr("% · 熄灭 ") + sh[0][2]
                + Lang.tr("% · 等待 ") + sh[0][3] + Lang.tr("% · 相位 ")
                + sh[0][4] + "/" + sh[1][4] + "/" + sh[2][4] + "/" + sh[3][4] + "%";
    }

    private void showCustomFxManager() {
        if (chargeEditActive || isFinishing() || isDestroyed()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(6));

        for (int slot = 0; slot < customFxOn.length; slot++) {
            if (!customFxOn[slot]) continue;
            final int s = slot;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            row.setBackground(ui.round(Ui.INSET, 14));
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = ui.text(customFxName(slot), 13.5f, Ui.TEXT);
            name.setTypeface(Ui.MEDIUM);
            head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView copy = ui.text(Lang.tr("复制"), 11.5f, Ui.PINK);
            copy.setPadding(ui.dp(8), ui.dp(4), ui.dp(2), ui.dp(4));
            attachSmallTap(copy, Haptics.LIGHT);
            copy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    copyPlusConfig(s);
                }
            });
            head.addView(copy);
            row.addView(head);
            TextView sum = ui.text(customShapeSummary(slot), 10f, Ui.FAINT);
            sum.setSingleLine(true);
            sum.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(sum, ui.lp(-1, -2, 4, 0));
            attachCardTap(row, Haptics.LIGHT);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    managerDismissAndEdit(s);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(8);
            box.addView(row, lp);
        }

        TextView add = ui.chip(Lang.tr("新建自定义 Plus"), true);
        add.setTextSize(13f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int slot = firstFreeCustomSlot();
                if (slot < 0) {
                    Toast.makeText(MainActivity.this, Lang.tr("最多保存 8 个自定义 Plus"), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (customMgrDialog != null) {
                    customMgrDialog.dismiss();
                    customMgrDialog = null;
                }
                openCustomFxEditor(slot);
            }
        });
        attachTap(add, Haptics.MEDIUM);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-1, ui.dp(40));
        addLp.topMargin = ui.dp(12);
        box.addView(add, addLp);

        TextView importCode = ui.chip(Lang.tr("导入配置码"), false);
        importCode.setTextSize(12.5f);
        importCode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (customMgrDialog != null) {
                    customMgrDialog.dismiss();
                    customMgrDialog = null;
                }
                showImportCodeDialog();
            }
        });
        attachTap(importCode, Haptics.LIGHT);
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        importLp.topMargin = ui.dp(8);
        box.addView(importCode, importLp);

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("自定义 Plus"))
                .setView(sv)
                .setNegativeButton(Lang.tr("关闭"), null)
                .create();
        customMgrDialog = d;
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (customMgrDialog == d) customMgrDialog = null;
            }
        });
    }

    private AlertDialog customMgrDialog;

    private void managerDismissAndEdit(int slot) {
        if (customMgrDialog != null) {
            customMgrDialog.dismiss();
            customMgrDialog = null;
        }
        openCustomFxEditor(slot);
    }

    private void copyPlusConfig(int slot) {
        if (slot < 0 || slot >= customFxOn.length || !customFxOn[slot]) return;
        int speed = sp.getInt("custom_fx_" + slot + "_speed", 0);
        if (speed < 100) speed = 2000;
        int bright = sp.getInt("custom_fx_" + slot + "_bright", 0);
        if (bright < 1) bright = 100;
        int duration = sp.getInt("custom_fx_" + slot + "_duration", 0);
        copyConfigCode(RootEffectCodec.encodePlus(
                customFxName(slot), customFxShape[slot], speed, bright, duration, cols));
    }

    private void copyUltraConfig(int slot) {
        if (slot < 0 || slot >= customPlus.length || customPlus[slot] == null) return;
        copyConfigCode(RootEffectCodec.encodeUltra(
                customPlusName(slot), customPlus[slot]));
    }

    private void copyConfigCode(String code) {
        if (code == null || code.length() == 0) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            Toast.makeText(this, Lang.tr("剪贴板不可用"), Toast.LENGTH_SHORT).show();
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("Monster Halo 配置码", code));
        Toast.makeText(this, Lang.tr("配置码已复制，发给对方粘贴导入"),
                Toast.LENGTH_SHORT).show();
    }

    private void showImportCodeDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(Lang.tr("粘贴 MH1P:... 或 MH1U:... 配置码"));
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
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        RootEffectCodec.Decoded dec =
                                RootEffectCodec.decode(input.getText().toString());
                        if (dec == null) {
                            Toast.makeText(MainActivity.this,
                                    Lang.tr("配置码无效或不是本软件的配置码"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!importDecoded(dec)) return;
                        d.dismiss();
                    }
                });
    }

    private void addImportedToken(int slot) {
        String token = "p" + slot;
        if (moduleOrder.contains(token)) return;
        int closeIndex = moduleOrder.indexOf("p11");
        if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
        else moduleOrder.add(token);
    }

    private boolean importDecoded(RootEffectCodec.Decoded dec) {
        if (dec.plus) {
            int slot = firstFreeCustomSlot();
            if (slot < 0) {
                Toast.makeText(this, Lang.tr("最多保存 8 个自定义 Plus"),
                        Toast.LENGTH_SHORT).show();
                return false;
            }
            customFxOn[slot] = true;
            customFxNames[slot] = dec.name == null || dec.name.length() == 0
                    ? null : dec.name;
            for (int i = 0; i < 4; i++) {
                System.arraycopy(dec.shape[i], 0, customFxShape[slot][i], 0, 5);
            }
            for (int i = 0; i < 4; i++) cols[i] = dec.colors[i];
            sp.edit()
                    .putInt("custom_fx_" + slot + "_speed", dec.speedMs)
                    .putInt("custom_fx_" + slot + "_bright", dec.brightness)
                    .putInt("custom_fx_" + slot + "_duration", dec.durationMs)
                    .apply();
            addImportedToken(StageCodec.CUSTOM_MODE_START + slot);
            stopTour();
            pauseStagesForManual();
            workModeOn = false;
            mode = StageCodec.CUSTOM_MODE_START + slot;
            lastMode = mode;
            save();
            flushSave();
            buildEffects();
            refreshState();
            Toast.makeText(this, Lang.tr("已导入自定义 Plus：") + customFxName(slot),
                    Toast.LENGTH_SHORT).show();
            return true;
        }
        int slot = firstFreePlusSlot();
        if (slot < 0) {
            Toast.makeText(this, Lang.tr("最多保存 8 个自定义 Ultra！"),
                    Toast.LENGTH_SHORT).show();
            return false;
        }
        customPlus[slot] = dec.ultra.copy();
        customPlusNames[slot] = dec.name == null || dec.name.length() == 0
                ? null : dec.name;
        addImportedToken(StageCodec.CUSTOM_PLUS_START + slot);
        stopTour();
        pauseStagesForManual();
        workModeOn = false;
        mode = StageCodec.CUSTOM_PLUS_START + slot;
        lastMode = mode;
        save();
        flushSave();
        buildEffects();
        refreshState();
        Toast.makeText(this, Lang.tr("已导入自定义 Ultra！：") + customPlusName(slot),
                Toast.LENGTH_SHORT).show();
        return true;
    }

    private void openCustomFxEditor(final int slot) {
        if (chargeEditActive || isFinishing() || isDestroyed()) return;
        if (slot < 0 || slot >= customFxOn.length) return;
        final boolean existing = customFxOn[slot];
        final int[][] shape = new int[4][5];
        if (existing) {
            for (int i = 0; i < 4; i++) System.arraycopy(customFxShape[slot][i], 0, shape[i], 0, 5);
        } else {
            for (int i = 0; i < 4; i++) {
                shape[i][0] = 32; shape[i][1] = 15; shape[i][2] = 32; shape[i][3] = 21;
                shape[i][4] = 0;
            }
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(4));

        final HaloPreview pv = new HaloPreview(this);
        pv.setCustomShape(shape);
        pv.setState(cols, bright, 32 + slot, periodMs, 0);
        box.addView(pv, new LinearLayout.LayoutParams(-1, ui.dp(150)));

        final EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText(existing ? customFxName(slot) : defaultCustomName(StageCodec.CUSTOM_MODE_START + slot));
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(Lang.tr("光效名字（最多 20 字）"));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        box.addView(nameInput, ui.lp(-1, -2, 8, 0));

        int savedSpeed = sp.getInt("custom_fx_" + slot + "_speed", 0);
        int savedBright = sp.getInt("custom_fx_" + slot + "_bright", 0);
        int savedDuration = sp.getInt("custom_fx_" + slot + "_duration", 0);
        final SeekBar fxSpeed = ui.slider(2900,
                Math.max(0, Math.min(2900, (savedSpeed > 0 ? savedSpeed : 2000) - 100)),
                Lang.tr("速度"));
        final TextView fxSpeedVal = ui.text("", 11.5f, Ui.SUB);
        fxSpeedVal.setText(String.format(java.util.Locale.CHINA,
                Lang.tr("一圈 %.1f 秒"), ((savedSpeed > 0 ? savedSpeed : 2000)) / 1000f));
        fxSpeed.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                fxSpeedVal.setText(String.format(java.util.Locale.CHINA,
                        Lang.tr("一圈 %.1f 秒"), (progress + 100) / 1000f));
            }
        });
        box.addView(fxSpeedVal, ui.lp(-1, -2, 4, 4));
        box.addView(fxSpeed, ui.lp(-1, -2, 0, 0));

        final int durSeconds = Math.max(0, Math.min(30, savedDuration / 1000));
        final SeekBar fxDuration = ui.slider(30, durSeconds, Lang.tr("时长"));
        final TextView fxDurationVal = ui.text("", 11.5f, Ui.SUB);
        fxDurationVal.setText(durSeconds == 0 ? Lang.tr("持续") : Lang.tr("时长 ") + durSeconds + Lang.tr(" 秒"));
        fxDuration.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                fxDurationVal.setText(progress == 0 ? Lang.tr("持续")
                        : Lang.tr("时长 ") + progress + Lang.tr(" 秒"));
            }
        });
        box.addView(fxDurationVal, ui.lp(-1, -2, 4, 4));
        box.addView(fxDuration, ui.lp(-1, -2, 0, 0));

        final SeekBar fxBright = ui.slider(99,
                Math.max(0, Math.min(99, (savedBright > 0 ? savedBright : 100) - 1)),
                Lang.tr("亮度"));
        final TextView fxBrightVal = ui.text("", 11.5f, Ui.SUB);
        fxBrightVal.setText(Lang.tr("亮度 ") + (savedBright > 0 ? savedBright : 100) + "%");
        fxBright.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                fxBrightVal.setText(Lang.tr("亮度 ") + (progress + 1) + "%");
            }
        });
        box.addView(fxBrightVal, ui.lp(-1, -2, 4, 4));
        box.addView(fxBright, ui.lp(-1, -2, 0, 0));

        final TextView envTitle = ui.text(Lang.tr("亮度曲线（四颗灯共用，按比例分配周期）"), 12f, Ui.SUB);
        box.addView(envTitle, ui.lp(-1, -2, 4, 6));
        final String[] envNames = {Lang.tr("亮起"), Lang.tr("保持"), Lang.tr("熄灭"), Lang.tr("等待")};
        final SeekBar[] envBars = new SeekBar[4];
        final TextView[] envVals = new TextView[4];
        final SeekBar[] phaseBars = new SeekBar[4];
        final TextView[] phaseVals = new TextView[4];
        for (int j = 0; j < 4; j++) {
            final int idx = j;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView lab = ui.text(envNames[j], 12f, Ui.TEXT);
            row.addView(lab, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final TextView val = ui.text(shape[0][j] + "%", 12f, Ui.SUB);
            row.addView(val, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final SeekBar bar = ui.slider(100, Math.max(0, Math.min(100, shape[0][idx])), envNames[j]);
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    for (int i = 0; i < 4; i++) shape[i][idx] = progress;
                    val.setText(progress + "%");
                    pv.setCustomShape(shape);
                    pv.setState(cols, bright, 32 + slot, periodMs, 0);
                }
            });
            row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row, ui.lp(-1, -2, 2, 0));
            envBars[j] = bar;
            envVals[j] = val;
        }

        LinearLayout tplRow = new LinearLayout(this);
        tplRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] tplNames = {Lang.tr("呼吸"), Lang.tr("彗星"), Lang.tr("方波"), Lang.tr("涟漪")};
        final int[][] tplEnv = {
                {32, 15, 32, 21}, {4, 6, 32, 58}, {20, 50, 20, 50}, {6, 6, 12, 76}
        };
        final int[][] tplOff = {
                {0, 0, 0, 0}, {0, 0, 0, 0}, {0, 0, 0, 0}, {0, 13, 25, 38}
        };
        for (int t = 0; t < tplNames.length; t++) {
            final int ti = t;
            TextView chip = ui.chip(tplNames[t], false);
            chip.setTextSize(11.5f);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (int i = 0; i < 4; i++) {
                        for (int j = 0; j < 4; j++) shape[i][j] = tplEnv[ti][j];
                        shape[i][4] = tplOff[ti][i];
                    }
                    for (int j = 0; j < 4; j++) {
                        envBars[j].setProgress(shape[0][j]);
                        envVals[j].setText(shape[0][j] + "%");
                    }
                    for (int q = 0; q < 4; q++) {
                        int di = LAMP_DISPLAY_ORDER[q];
                        phaseBars[q].setProgress(shape[di][4]);
                        phaseVals[q].setText(shape[di][4] + "%");
                    }
                    pv.setCustomShape(shape);
                    pv.setState(cols, bright, 32 + slot, periodMs, 0);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = t == 0 ? 0 : ui.dp(5);
            tplRow.addView(chip, lp);
        }
        box.addView(tplRow, ui.lp(-1, -2, 6, 2));

        TextView phaseTitle = ui.text(Lang.tr("相位（每颗灯错开多少周期）"), 12f, Ui.SUB);
        box.addView(phaseTitle, ui.lp(-1, -2, 4, 4));
        for (int i = 0; i < 4; i++) {
            final int lamp = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView lab = ui.text(Lang.tr(LAMP_POSITION_NAME[LAMP_DISPLAY_ORDER[i]]), 12f, Ui.TEXT);
            row.addView(lab, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final TextView val = ui.text(shape[LAMP_DISPLAY_ORDER[i]][4] + "%", 12f, Ui.SUB);
            row.addView(val, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final int dataIdx = LAMP_DISPLAY_ORDER[i];
            final SeekBar bar = ui.slider(100,
                    Math.max(0, Math.min(100, shape[dataIdx][4])), Lang.tr(LAMP_POSITION_NAME[i]) + " " + Lang.tr("相位"));
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    shape[dataIdx][4] = progress;
                    val.setText(progress + "%");
                    pv.setCustomShape(shape);
                    pv.setState(cols, bright, 32 + slot, periodMs, 0);
                }
            });
            row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row, ui.lp(-1, -2, 2, 0));
            phaseBars[i] = bar;
            phaseVals[i] = val;
        }

        LinearLayout phaseQuick = new LinearLayout(this);
        phaseQuick.setOrientation(LinearLayout.HORIZONTAL);
        String[] qNames = {Lang.tr("同相"), Lang.tr("依次"), Lang.tr("交替"), Lang.tr("反向")};
        final int[][] qOff = {
                {0, 0, 0, 0}, {0, 25, 50, 75}, {0, 50, 0, 50}, {0, 75, 50, 25}
        };
        for (int q = 0; q < qNames.length; q++) {
            final int qi = q;
            TextView chip = ui.chip(qNames[q], false);
            chip.setTextSize(11.5f);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (int i = 0; i < 4; i++) shape[i][4] = qOff[qi][i];
                    for (int q = 0; q < 4; q++) {
                        int di = LAMP_DISPLAY_ORDER[q];
                        phaseBars[q].setProgress(shape[di][4]);
                        phaseVals[q].setText(shape[di][4] + "%");
                    }
                    pv.setCustomShape(shape);
                    pv.setState(cols, bright, 32 + slot, periodMs, 0);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = q == 0 ? 0 : ui.dp(5);
            phaseQuick.addView(chip, lp);
        }
        box.addView(phaseQuick, ui.lp(-1, -2, 6, 2));

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(existing ? Lang.tr("编辑自定义 Plus") : Lang.tr("新建自定义 Plus"))
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String n = nameInput.getText().toString().trim();
                        if (n.length() > 20) {
                            Toast.makeText(MainActivity.this, Lang.tr("名字最多 20 个字"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        int total = 0;
                        for (int i = 0; i < 4; i++) {
                            for (int j = 0; j < 4; j++) total += shape[i][j];
                            if (shape[i][0] + shape[i][1] + shape[i][2] + shape[i][3] <= 0) {
                                Toast.makeText(MainActivity.this, Lang.tr("亮起+保持+熄灭+等待不能全为 0"),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                        }
                        customFxOn[slot] = true;
                        customFxNames[slot] = n.length() == 0
                                ? null : (n.equals(defaultCustomName(StageCodec.CUSTOM_MODE_START + slot))
                                        ? null : n);
                        for (int i = 0; i < 4; i++) {
                            System.arraycopy(shape[i], 0, customFxShape[slot][i], 0, 5);
                        }
                        sp.edit()
                                .putInt("custom_fx_" + slot + "_speed", fxSpeed.getProgress() + 100)
                                .putInt("custom_fx_" + slot + "_duration", fxDuration.getProgress() * 1000)
                                .putInt("custom_fx_" + slot + "_bright", fxBright.getProgress() + 1)
                                .apply();
                        String token = "p" + (StageCodec.CUSTOM_MODE_START + slot);
                        if (!moduleOrder.contains(token)) {
                            int closeIndex = moduleOrder.indexOf("p11");
                            if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
                            else moduleOrder.add(token);
                        }
                        stopTour();
                        pauseStagesForManual();
                        workModeOn = false;
                        mode = StageCodec.CUSTOM_MODE_START + slot;
                        lastMode = mode;
                        save();
                        buildEffects();
                        refreshState();
                        Toast.makeText(MainActivity.this,
                                Lang.tr("已保存自定义 Plus：") + customFxName(slot), Toast.LENGTH_SHORT).show();
                        d.dismiss();
                        jumpToEffects();
                    }
                });
    }

    // ---------------- 自定义 Ultra！（开发者模式） ----------------

    private AlertDialog plusMgrDialog;

    private interface IntSetter { void set(int v); }

    private void bindIntEdit(EditText et, final int min, final int max,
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

    private void refreshPlusPreview(HaloPreview pv, int slot, UltraCodec.Fx fx) {
        if (pv == null || fx == null) return;
        int cycle = 0;
        for (int i = 0; i < 4; i++) {
            int sum = fx.tl[i][0] + fx.tl[i][1] + fx.tl[i][2] + fx.tl[i][3];
            if (sum + fx.ul[i] > cycle) cycle = sum + fx.ul[i];
        }
        if (cycle < 300) cycle = 300;
        pv.setRawPattern(fx.tl, fx.ul, fx.type);
        pv.setState(fx.colors, fx.bright, StageCodec.CUSTOM_PLUS_START + slot, cycle, fx.offMask);
    }

    private void refreshUltraTypeUi(int type, TextView hint, EditText ttInput, TextView ttLabel) {
        boolean use = StageCodec.workTypeUsesDuration(type);
        ttInput.setEnabled(use);
        ttInput.setAlpha(use ? 1f : 0.4f);
        ttLabel.setAlpha(use ? 1f : 0.4f);
        hint.setText(Lang.tr("类型：") + StageCodec.workTypeEffectName(type) + "\n"
                + StageCodec.workTypeDurationHint(type));
    }

    private String customPlusSummary(int slot) {
        UltraCodec.Fx fx = customPlus[slot];
        if (fx == null) return "";
        return StageCodec.workTypeEffectName(fx.type)
                + (StageCodec.workTypeUsesDuration(fx.type)
                        ? Lang.tr(" · 控制值 ") + fx.tt + (fx.tt == 0 ? Lang.tr("（持续）") : "") : "")
                + Lang.tr(" · 灯1 ") + fx.tl[0][0] + "/" + fx.tl[0][1] + "/" + fx.tl[0][2]
                + "/" + fx.tl[0][3] + Lang.tr(" 偏移 ") + fx.ul[0] + "ms"
                + Lang.tr(" · 亮度 ") + fx.bright[0] + "/" + fx.bright[1] + "/"
                + fx.bright[2] + "/" + fx.bright[3];
    }

    private void showCustomPlusManager() {
        if (chargeEditActive || isFinishing() || isDestroyed()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(6));

        for (int slot = 0; slot < customPlus.length; slot++) {
            if (customPlus[slot] == null) continue;
            final int s = slot;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            row.setBackground(ui.round(Ui.INSET, 14));
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = ui.text(customPlusName(slot), 13.5f, Ui.TEXT);
            name.setTypeface(Ui.MEDIUM);
            head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView copy = ui.text(Lang.tr("复制"), 11.5f, Ui.PINK);
            copy.setPadding(ui.dp(8), ui.dp(4), ui.dp(2), ui.dp(4));
            attachSmallTap(copy, Haptics.LIGHT);
            copy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    copyUltraConfig(s);
                }
            });
            head.addView(copy);
            row.addView(head);
            TextView sum = ui.text(customPlusSummary(slot), 10f, Ui.FAINT);
            sum.setSingleLine(true);
            sum.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(sum, ui.lp(-1, -2, 4, 0));
            attachCardTap(row, Haptics.LIGHT);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (plusMgrDialog != null) {
                        plusMgrDialog.dismiss();
                        plusMgrDialog = null;
                    }
                    openCustomPlusEditor(s);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(8);
            box.addView(row, lp);
        }

        TextView add = ui.chip(Lang.tr("新建自定义 Ultra！"), true);
        add.setTextSize(13f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int slot = firstFreePlusSlot();
                if (slot < 0) {
                    Toast.makeText(MainActivity.this, Lang.tr("最多保存 8 个自定义 Ultra！"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (plusMgrDialog != null) {
                    plusMgrDialog.dismiss();
                    plusMgrDialog = null;
                }
                openCustomPlusEditor(slot);
            }
        });
        attachTap(add, Haptics.MEDIUM);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-1, ui.dp(40));
        addLp.topMargin = ui.dp(12);
        box.addView(add, addLp);

        TextView importCode = ui.chip(Lang.tr("导入配置码"), false);
        importCode.setTextSize(12.5f);
        importCode.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (plusMgrDialog != null) {
                    plusMgrDialog.dismiss();
                    plusMgrDialog = null;
                }
                showImportCodeDialog();
            }
        });
        attachTap(importCode, Haptics.LIGHT);
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(-1, ui.dp(38));
        importLp.topMargin = ui.dp(8);
        box.addView(importCode, importLp);

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("自定义 Ultra！"))
                .setView(sv)
                .setNegativeButton(Lang.tr("关闭"), null)
                .create();
        plusMgrDialog = d;
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (plusMgrDialog == d) plusMgrDialog = null;
            }
        });
    }

    private int firstFreePlusSlot() {
        for (int i = 0; i < customPlus.length; i++) if (customPlus[i] == null) return i;
        return -1;
    }

    private EditText plusNumberInput(String hint, int value, int maxLen) {
        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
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

    private void openCustomPlusEditor(final int slot) {
        if (chargeEditActive || isFinishing() || isDestroyed()) return;
        if (slot < 0 || slot >= customPlus.length) return;
        final boolean existing = customPlus[slot] != null;
        final UltraCodec.Fx fx = existing ? customPlus[slot].copy() : new UltraCodec.Fx();
        if (!existing) fx.colors = cols.clone();
        final int[][] baseTl = new int[4][4];
        final int[] baseUl = new int[4];
        for (int i = 0; i < 4; i++) {
            System.arraycopy(fx.tl[i], 0, baseTl[i], 0, 4);
            baseUl[i] = fx.ul[i];
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(4));

        final HaloPreview pv = new HaloPreview(this);
        box.addView(pv, new LinearLayout.LayoutParams(-1, ui.dp(140)));
        refreshPlusPreview(pv, slot, fx);

        final EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText(existing ? customPlusName(slot) : defaultCustomPlusName(
                StageCodec.CUSTOM_PLUS_START + slot));
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(Lang.tr("名字"));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        box.addView(nameInput, ui.lp(-1, -2, 6, 4));

        // 底层类型：旧 Type 1/2 → 单色呼吸，3/4 → 跑马，5/6 → 流光，界面只留 4 个。
        final int[] typeChoices = {0, 1, 4, 6};
        final TextView typeHint = ui.text("", 10.5f, Ui.SUB);
        typeHint.setLineSpacing(0, 1.15f);
        typeHint.setBackground(ui.round(Ui.CARD_HI, 12));
        typeHint.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        final TextView ttLab = ui.text(Lang.tr("控制值"), 11f, Ui.SUB);
        ttLab.setGravity(Gravity.CENTER_VERTICAL);
        final EditText ttInput = plusNumberInput(Lang.tr("0=持续"), fx.tt, 3);
        bindIntEdit(ttInput, 0, StageCodec.WORK_CONTROL_MAX, new IntSetter() {
            @Override public void set(int v) { fx.tt = v; }
        }, new Runnable() { @Override public void run() { refreshPlusPreview(pv, slot, fx); } });

        LinearLayout typeLabelRow = new LinearLayout(this);
        typeLabelRow.setOrientation(LinearLayout.HORIZONTAL);
        typeLabelRow.addView(ui.label(Lang.tr("底层类型")),
                new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(typeLabelRow, ui.lp(-1, -2, 4, 4));
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] typeChips = new TextView[typeChoices.length];
        for (int ci = 0; ci < typeChoices.length; ci++) {
            final int type = typeChoices[ci];
            TextView chip = ui.chip(StageCodec.workTypeEffectName(type), false);
            chip.setTextSize(11.5f);
            chip.setPadding(ui.dp(2), 0, ui.dp(2), 0);
            typeChips[ci] = chip;
            styleChip(chip, fx.type == type);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    fx.type = type;
                    for (int k = 0; k < typeChoices.length; k++) {
                        styleChip(typeChips[k], fx.type == typeChoices[k]);
                    }
                    refreshUltraTypeUi(fx.type, typeHint, ttInput, ttLab);
                    refreshPlusPreview(pv, slot, fx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = ci == 0 ? 0 : ui.dp(4);
            typeRow.addView(chip, lp);
        }
        box.addView(typeRow, ui.lp(-1, -2, 4, 4));
        box.addView(typeHint, ui.lp(-1, -2, 4, 4));

        // 312 包 +288 的 durationOrCycle；+292 的 fallback 字段固定 -1（不是循环次数）。
        LinearLayout globalRow = new LinearLayout(this);
        globalRow.setOrientation(LinearLayout.HORIZONTAL);
        globalRow.setGravity(Gravity.CENTER_VERTICAL);
        globalRow.addView(ttLab, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(38)));
        globalRow.addView(ttInput, new LinearLayout.LayoutParams(0, ui.dp(38), 1f));
        box.addView(globalRow, ui.lp(-1, -2, 4, 4));
        refreshUltraTypeUi(fx.type, typeHint, ttInput, ttLab);

        final SeekBar[] brightBars = new SeekBar[4];
        final TextView[] brightVals = new TextView[4];
        final TextView[] offChips = new TextView[4];
        final EditText[][] tlInputs = new EditText[4][4];
        final EditText[] ulInputs = new EditText[4];
        final TextView[] colorSwatches = new TextView[4];

        for (int lamp = 0; lamp < 4; lamp++) {
            final int li = lamp;
            TextView head = ui.text(Lang.tr("灯 ") + (lamp + 1), 12f, Ui.TEXT);
            head.setTypeface(Ui.MEDIUM);
            box.addView(head, ui.lp(-1, -2, 4, 8));

            LinearLayout row1 = new LinearLayout(this);
            row1.setOrientation(LinearLayout.HORIZONTAL);
            row1.setGravity(Gravity.CENTER_VERTICAL);
            final TextView swatch = ui.text(Lang.tr("颜色"), 10f, 0xFFFFFFFF);
            swatch.setGravity(Gravity.CENTER);
            swatch.setBackground(ui.round(fx.colors[lamp], 10));
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    showPicker(new ColorPicker(MainActivity.this, fx.colors[li], false,
                            new ColorPicker.OnPick() {
                                @Override public void onPick(int c) {
                                    fx.colors[li] = 0xFF000000 | (c & 0x00FFFFFF);
                                    colorSwatches[li].setBackground(ui.round(fx.colors[li], 10));
                                    refreshPlusPreview(pv, slot, fx);
                                }
                            }, null));
                }
            });
            row1.addView(swatch, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(32)));
            colorSwatches[lamp] = swatch;

            TextView bLab = ui.text(Lang.tr("亮度"), 10.5f, Ui.SUB);
            LinearLayout.LayoutParams bLabLp = new LinearLayout.LayoutParams(ui.dp(34), -2);
            bLabLp.leftMargin = ui.dp(4);
            row1.addView(bLab, bLabLp);
            final TextView bVal = ui.text(fx.bright[lamp] + "%", 10.5f, Ui.SUB);
            row1.addView(bVal, new LinearLayout.LayoutParams(ui.dp(36), -2));
            brightVals[lamp] = bVal;
            final SeekBar bar = ui.slider(100, Math.max(0, Math.min(100, fx.bright[lamp])),
                    Lang.tr("灯") + (lamp + 1) + " " + Lang.tr("亮度"));
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    fx.bright[li] = progress;
                    bVal.setText(progress + "%");
                    refreshPlusPreview(pv, slot, fx);
                }
            });
            row1.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            brightBars[lamp] = bar;

            final TextView offChip = ui.chip(Lang.tr("亮"), false);
            offChip.setTextSize(10.5f);
            final boolean off = (fx.offMask & (1 << lamp)) != 0;
            offChip.setText(off ? Lang.tr("灭") : Lang.tr("亮"));
            styleChip(offChip, !off);
            offChip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    fx.offMask ^= (1 << li);
                    boolean isOff = (fx.offMask & (1 << li)) != 0;
                    offChip.setText(isOff ? Lang.tr("灭") : Lang.tr("亮"));
                    styleChip(offChip, !isOff);
                    refreshPlusPreview(pv, slot, fx);
                }
            });
            LinearLayout.LayoutParams offLp = new LinearLayout.LayoutParams(ui.dp(44), ui.dp(30));
            offLp.leftMargin = ui.dp(4);
            row1.addView(offChip, offLp);
            offChips[lamp] = offChip;
            box.addView(row1, ui.lp(-1, -2, 2, 2));

            LinearLayout timeHead = new LinearLayout(this);
            timeHead.setOrientation(LinearLayout.HORIZONTAL);
            String[] hh = {Lang.tr("t1亮起"), Lang.tr("t2保持"), Lang.tr("t3熄灭"), Lang.tr("t4等待"), Lang.tr("偏移ms")};
            for (int j = 0; j < 5; j++) {
                TextView hl = ui.text(hh[j], 9f, Ui.FAINT);
                hl.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams hlLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j > 0) hlLp.leftMargin = ui.dp(3);
                timeHead.addView(hl, hlLp);
            }
            box.addView(timeHead, ui.lp(-1, -2, 2, 0));

            LinearLayout row2 = new LinearLayout(this);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            String[] hs = {"t1", "t2", "t3", "t4", Lang.tr("偏移")};
            for (int j = 0; j < 4; j++) {
                final int jj = j;
                EditText et = plusNumberInput(hs[j], fx.tl[lamp][j], 5);
                bindIntEdit(et, 0, 60000, new IntSetter() {
                    @Override public void set(int v) { fx.tl[li][jj] = v; }
                }, new Runnable() { @Override public void run() { refreshPlusPreview(pv, slot, fx); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j > 0) lp.leftMargin = ui.dp(3);
                row2.addView(et, lp);
                tlInputs[lamp][j] = et;
            }
            EditText ul = plusNumberInput(Lang.tr("偏移"), fx.ul[lamp], 5);
            bindIntEdit(ul, 0, 60000, new IntSetter() {
                @Override public void set(int v) { fx.ul[li] = v; }
            }, new Runnable() { @Override public void run() { refreshPlusPreview(pv, slot, fx); } });
            LinearLayout.LayoutParams ulLp = new LinearLayout.LayoutParams(0, -2, 1f);
            ulLp.leftMargin = ui.dp(3);
            row2.addView(ul, ulLp);
            ulInputs[lamp] = ul;
            box.addView(row2, ui.lp(-1, -2, 2, 4));
        }

        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] quickNames = {Lang.tr("固定常亮"), Lang.tr("全灭"), Lang.tr("偏移清零")};
        for (int q = 0; q < quickNames.length; q++) {
            final int qi = q;
            TextView chip = ui.chip(quickNames[q], false);
            chip.setTextSize(10.5f);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (qi == 0) {
                        fx.type = 0;
                        for (int i = 0; i < 4; i++) {
                            fx.tl[i][0] = 1000; fx.tl[i][1] = 0;
                            fx.tl[i][2] = 1000; fx.tl[i][3] = 0;
                            fx.ul[i] = 0; fx.bright[i] = 100;
                        }
                        fx.offMask = 0;
                        fx.tt = 0;
                        for (int k = 0; k < typeChoices.length; k++) {
                            styleChip(typeChips[k], fx.type == typeChoices[k]);
                        }
                        ttInput.setText(String.valueOf(fx.tt));
                        refreshUltraTypeUi(fx.type, typeHint, ttInput, ttLab);
                        for (int i = 0; i < 4; i++) {
                            brightBars[i].setProgress(fx.bright[i]);
                            brightVals[i].setText(fx.bright[i] + "%");
                            offChips[i].setText(Lang.tr("亮"));
                            styleChip(offChips[i], true);
                            for (int j = 0; j < 4; j++) {
                                tlInputs[i][j].setText(String.valueOf(fx.tl[i][j]));
                            }
                            ulInputs[i].setText(String.valueOf(fx.ul[i]));
                        }
                    } else if (qi == 1) {
                        fx.offMask = 15;
                        for (int i = 0; i < 4; i++) {
                            offChips[i].setText(Lang.tr("灭"));
                            styleChip(offChips[i], false);
                        }
                    } else {
                        for (int i = 0; i < 4; i++) {
                            fx.ul[i] = 0;
                            ulInputs[i].setText("0");
                        }
                    }
                    refreshPlusPreview(pv, slot, fx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = q == 0 ? 0 : ui.dp(4);
            quickRow.addView(chip, lp);
        }
        box.addView(quickRow, ui.lp(-1, -2, 4, 4));

        final SeekBar overallBright = ui.slider(100, Math.max(0, Math.min(100, fx.bright[0])),
                Lang.tr("整体亮度"));
        final TextView overallBrightVal = ui.text(Lang.tr("亮度 ") + fx.bright[0] + "%", 11.5f, Ui.SUB);
        overallBright.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                overallBrightVal.setText(Lang.tr("亮度 ") + progress + "%");
                for (int i = 0; i < 4; i++) {
                    fx.bright[i] = progress;
                    brightBars[i].setProgress(progress);
                    brightVals[i].setText(progress + "%");
                }
                refreshPlusPreview(pv, slot, fx);
            }
        });
        box.addView(overallBrightVal, ui.lp(-1, -2, 4, 4));
        box.addView(overallBright, ui.lp(-1, -2, 0, 0));

        final SeekBar speedBar = ui.slider(200, 100, Lang.tr("速度"));
        final TextView speedVal = ui.text(Lang.tr("速度 100%"), 11.5f, Ui.SUB);
        speedBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                speedVal.setText(Lang.tr("速度 ") + progress + "%");
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 4; j++) {
                        fx.tl[i][j] = Math.max(0, Math.min(60000,
                                (int) Math.round(baseTl[i][j] * progress / 100.0)));
                        tlInputs[i][j].setText(String.valueOf(fx.tl[i][j]));
                    }
                    fx.ul[i] = Math.max(0, Math.min(60000,
                            (int) Math.round(baseUl[i] * progress / 100.0)));
                    ulInputs[i].setText(String.valueOf(fx.ul[i]));
                }
                refreshPlusPreview(pv, slot, fx);
            }
        });
        box.addView(speedVal, ui.lp(-1, -2, 4, 4));
        box.addView(speedBar, ui.lp(-1, -2, 0, 0));

        final SeekBar durationBar = ui.slider(StageCodec.WORK_CONTROL_MAX,
                Math.max(0, Math.min(StageCodec.WORK_CONTROL_MAX, fx.tt)), Lang.tr("时长"));
        final TextView durationVal = ui.text(
                fx.tt == 0 ? Lang.tr("持续") : Lang.tr("时长 ") + fx.tt, 11.5f, Ui.SUB);
        durationBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                fx.tt = progress;
                ttInput.setText(String.valueOf(progress));
                durationVal.setText(progress == 0 ? Lang.tr("持续")
                        : Lang.tr("时长 ") + progress);
                refreshPlusPreview(pv, slot, fx);
            }
        });
        box.addView(durationVal, ui.lp(-1, -2, 4, 4));
        box.addView(durationBar, ui.lp(-1, -2, 0, 0));

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(existing ? Lang.tr("编辑自定义 Ultra！") : Lang.tr("新建自定义 Ultra！"))
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String n = nameInput.getText().toString().trim();
                        if (n.length() > 20) {
                            Toast.makeText(MainActivity.this, Lang.tr("名字最多 20 个字"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Integer ntt = parsePlusNumber(ttInput.getText().toString(),
                                0, StageCodec.WORK_CONTROL_MAX);
                        if (ntt == null) {
                            Toast.makeText(MainActivity.this,
                                    Lang.tr("控制值要在 0–255"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        fx.tt = StageCodec.workTypeUsesDuration(fx.type) ? ntt : 0;
                        for (int i = 0; i < 4; i++) {
                            for (int j = 0; j < 4; j++) {
                                Integer tv = parsePlusNumber(tlInputs[i][j].getText().toString(), 0, 60000);
                                if (tv == null) {
                                    Toast.makeText(MainActivity.this, Lang.tr("毫秒时序要在 0–60000"),
                                            Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                fx.tl[i][j] = tv;
                            }
                            Integer ov = parsePlusNumber(ulInputs[i].getText().toString(), 0, 60000);
                            if (ov == null) {
                                Toast.makeText(MainActivity.this, Lang.tr("偏移要在 0–60000"),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                            fx.ul[i] = ov;
                        }
                        customPlus[slot] = fx;
                        customPlusNames[slot] = n.length() == 0
                                ? null : (n.equals(defaultCustomPlusName(StageCodec.CUSTOM_PLUS_START + slot))
                                        ? null : n);
                        String token = "p" + (StageCodec.CUSTOM_PLUS_START + slot);
                        if (!moduleOrder.contains(token)) {
                            int closeIndex = moduleOrder.indexOf("p11");
                            if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
                            else moduleOrder.add(token);
                        }
                        stopTour();
                        pauseStagesForManual();
                        workModeOn = false;
                        mode = StageCodec.CUSTOM_PLUS_START + slot;
                        lastMode = mode;
                        save();
                        buildEffects();
                        refreshState();
                        Toast.makeText(MainActivity.this,
                                Lang.tr("已保存自定义 Ultra！ ") + customPlusName(slot), Toast.LENGTH_SHORT).show();
                        d.dismiss();
                        jumpToEffects();
                    }
                });
    }

    private Integer parsePlusNumber(String s, int min, int max) {
        try {
            int v = Integer.parseInt(s == null ? "" : s.trim());
            if (v < min || v > max) return null;
            return v;
        } catch (Exception e) {
            return null;
        }
    }

    /** 点“+”进入官方引擎列表：驱动实际只有 4 套引擎，不再列出 Type 7–10。 */
    private void showTypeDev() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(6));

        for (int type : ENGINE_TYPES) {
            boolean usable = isWorkModeUsable(type);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(12), ui.dp(9), ui.dp(8), ui.dp(9));
            row.setBackground(cellBg(usable && mode != 11 && workModeOn && workMode == type));

            TextView name = ui.text(workModeDisplayName(type), 14f, Ui.TEXT);
            name.setTypeface(Ui.MEDIUM);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView action = ui.text(
                    workTimingOn[type] ? Lang.tr("编辑") : Lang.tr("设置"),
                    11.5f, Ui.SUB);
            action.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(7));
            row.addView(action);

            if (usable) {
                attachCardTap(row, Haptics.LIGHT);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        editWorkModule(type);
                    }
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(6);
            box.addView(row, lp);
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        final AlertDialog dev = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("官方灯效"))
                .setView(sv)
                .setNegativeButton(Lang.tr("关闭"), null)
                .setNeutralButton(Lang.tr("恢复默认模块"), null)
                .create();
        typeDevDialog = dev;
        trackDialog(dev);
        dev.show();
        attachDialogButtons(dev);
        dev.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (typeDevDialog == dev) typeDevDialog = null;
            }
        });
        dev.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmRestoreModules();
                    }
                });
    }

    /** 选中一个当前控制方式能用的灯效，交给执行器原样下发。 */
    private void applyWorkMode(int type) {
        if (!isWorkModeUsable(type)) {
            Toast.makeText(this, workModeEffectName(type) + Lang.tr(" 目前调不了"), Toast.LENGTH_SHORT).show();
            return;
        }
        stopTour();
        pauseStagesForManual();
        if (mode == 11) {
            int base = usableLastMode();
            mode = base == 11 ? 0 : base;
        }
        workMode = type;
        workModeOn = true;
        save();
        refreshState();
    }

    private String workModeName(int type) {
        if (type < 0 || type > 10) return "";
        String fallback = StageCodec.workTypeEffectName(type);
        String n = workModeNames[type];
        if (n == null || n.trim().length() == 0 || n.trim().equals("Type " + type)) {
            return fallback;
        }
        return n.trim();
    }

    private boolean isWorkModeUsable(int type) {
        return StageCodec.isWorkTypeUsable(type);
    }

    private boolean isEngineType(int type) {
        for (int t : ENGINE_TYPES) if (t == type) return true;
        return false;
    }

    private String workModeEffectName(int type) {
        return StageCodec.workTypeEffectName(type);
    }

    private String workModeDisplayName(int type) {
        String n = workModeName(type);
        String e = workModeEffectName(type);
        return n.equals(e) ? n : n + Lang.tr(" · ") + e;
    }

    /** 0=快慢不生效，1=只用第一颗灯，4=四颗灯各自生效。 */
    private int workModeTimingSupport(int type) {
        return StageCodec.workTypeTimingSupport(type);
    }

    private String workModeLabel() {
        String n = workModeName(workMode);
        String e = workModeEffectName(workMode);
        return n.equals(e) ? n : n + Lang.tr(" · ") + e;
    }

    private int stageTimingSupport(int kind, int value) {
        if (kind == STAGE_OFFICIAL) return workModeTimingSupport(value);
        // 1 呼吸与 12–21 的时序由官方图案/自研图案固定，单灯滑杆不改它们，只受整体速度控制。
        if (value == 0 || value == 1 || value == 11 || value >= 12) return 0;
        return 4;
    }

    private void initWorkTimingDefaults() {
        for (int t = 0; t <= 10; t++) {
            StageCodec.fillDefaultTiming(workTiming[t]);
            workTimingOn[t] = false;
        }
    }

    private String formatWorkTiming(int type) {
        return StageCodec.formatWorkTiming(workTiming[type]);
    }

    /** 每个官方 type 一份四灯时序；保存后刷新效果区，同 type 只保留一个模块。 */
    private String timingSeconds(int ms) {
        return String.format(Lang.tr("%.2f 秒"), ms / 1000f);
    }

    private Stage newPresetStage(int mode, int ms) {
        return StageCodec.newPresetStage(mode, ms, cols);
    }

    private String stageEffectTitle(int kind, int value) {
        if (kind == STAGE_OFFICIAL) {
            return Lang.tr("官方灯效 · ") + workModeEffectName(value);
        }
        return Lang.tr("预设灯效 · ") + presetName(value);
    }

    private String stageSubtitle(Stage s) {
        String timing;
        int support = stageTimingSupport(s.kind, s.value);
        if (s.kind == STAGE_PRESET && s.value == 11) {
            timing = Lang.tr("关闭状态");
        } else if (support == 0) {
            timing = Lang.tr("快慢不生效");
        } else if (support == 1) {
            timing = Lang.tr("只用第一颗灯的参数");
        } else if (s.kind == STAGE_OFFICIAL || s.timingOn) {
            timing = Lang.tr("四颗灯的快慢可分别调");
        } else {
            timing = Lang.tr("快慢跟随灯效");
        }
        return String.format(Lang.tr("亮 %.1f 秒"), s.ms / 1000f) + Lang.tr(" · ") + timing;
    }

    /** 统一的模块编辑：名称、四灯滑块都可以不改，最后点一次保存才生成/更新模块。 */
    private void editWorkModule(final int type) {
        if (!isWorkModeUsable(type)) {
            Toast.makeText(this, workModeEffectName(type) + Lang.tr(" 目前调不了"), Toast.LENGTH_SHORT).show();
            return;
        }
        final AlertDialog dev = typeDevDialog;
        final boolean hadModule = workTimingOn[type];

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(4));

        int timingSupport = workModeTimingSupport(type);
        String timingHelp;
        if (timingSupport == 0) {
            timingHelp = Lang.tr("这个灯效不看快慢，下面的速度滑块不会影响效果。");
        } else if (timingSupport == 1) {
            timingHelp = Lang.tr("这个类型只读第 1 颗灯的颜色和快慢，灯 2–4 的颜色/滑块不会生效。");
        } else {
            timingHelp = Lang.tr("四颗灯设成不一样，看起来会前后错开，像流动或拖尾；设成一样就一起变。");
        }
        box.addView(ui.text(Lang.tr("模块名称"), 11.5f, Ui.SUB), ui.lp(-1, -2, 12, 0));
        final EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText(workModeName(type));
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(workModeEffectName(type));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        box.addView(nameInput, ui.lp(-1, -2, 4, 0));

        box.addView(ui.text(Lang.tr("每颗灯的快慢"), 11.5f, Ui.SUB), ui.lp(-1, -2, 12, 0));
        final int[] values = new int[4];
        for (int lamp = 0; lamp < 4; lamp++) {
            final int li = lamp;
            int initial = StageCodec.timingSliderMs(StageCodec.timingMsToProgress(workTiming[type][lamp][0]));
            values[lamp] = initial;
            boolean usable = timingSupport == 4 || (timingSupport == 1 && lamp == 0);

            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            titleRow.setAlpha(usable ? 1f : 0.4f);
            TextView label = ui.text(Lang.tr("灯 ") + (lamp + 1), 13f, Ui.TEXT);
            label.setTypeface(Ui.MEDIUM);
            titleRow.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView value = ui.text(timingSeconds(initial), 12.5f, Ui.PINK);
            titleRow.addView(value);
            box.addView(titleRow, ui.lp(-1, -2, 8, 0));

            SeekBar slider = ui.slider(199, StageCodec.timingMsToProgress(initial),
                    Lang.tr("灯 ") + (lamp + 1) + Lang.tr(" 时长"));
            slider.setEnabled(usable);
            slider.setAlpha(usable ? 1f : 0.4f);
            slider.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override
                public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    int ms = StageCodec.timingSliderMs(progress);
                    values[li] = ms;
                    value.setText(timingSeconds(ms));
                    setSliderState(s, timingSeconds(ms));
                    if (fromUser) tick();
                }
            });
            box.addView(slider, ui.lp(-1, -2, 2, 0));
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(workModeName(type) + Lang.tr(" · 官方灯效"))
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null);
        if (hadModule) b.setNeutralButton(Lang.tr("移除模块"), null);
        final AlertDialog d = b.create();
        // 先设置软键盘隐藏，再 show，避免部分 ROM 在 show 后设置不生效。
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        trackDialog(d);
        d.show();
        attachDialogButtons(d);

        if (hadModule) {
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            deleteModuleToken("w" + type);
                            Toast.makeText(MainActivity.this, Lang.tr("已移除模块"), Toast.LENGTH_SHORT).show();
                            d.dismiss();
                            closeTypeDev(dev);
                        }
                    });
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String n = nameInput.getText().toString().trim();
                        if (n.length() == 0) n = workModeEffectName(type);
                        if (n.length() > 20) {
                            Toast.makeText(MainActivity.this, Lang.tr("名称最多 20 个字"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        for (int lamp = 0; lamp < 4; lamp++) {
                            for (int j = 0; j < 4; j++) {
                                workTiming[type][lamp][j] = values[lamp];
                            }
                            workTiming[type][lamp][4] = 0;
                        }
                        workModeNames[type] = n;
                        workTimingOn[type] = true;
                        if (!moduleOrder.contains("w" + type)) {
                            moduleOrder.add("w" + type);
                        }
                        buildEffects();
                        applyWorkMode(type);
                        Toast.makeText(MainActivity.this,
                                (hadModule ? Lang.tr("已更新并应用模块：") : Lang.tr("已添加并应用模块：")) + n,
                                Toast.LENGTH_SHORT).show();
                        d.dismiss();
                        closeTypeDev(dev);
                    }
                });
    }

    private void closeTypeDev(AlertDialog dev) {
        if (dev == null) return;
        dev.dismiss();
        if (typeDevDialog == dev) typeDevDialog = null;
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
                save();
                refreshTimerUi();
            }
        });
        card.addView(timerSlider, ui.lp(-1, -2, 8, 0));
        timerCancel = ui.text(Lang.tr("取消定时"), 12f, Ui.PINK);
        timerCancel.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), ui.dp(4));
        timerCancel.setOnClickListener(v -> {
            autoOffAt = 0;
            save();
            refreshTimerUi();
        });
        card.addView(timerCancel, ui.lp(-1, -2, 6, 0));
        return card;
    }

    private final Runnable autoOffTask = new Runnable() {
        @Override public void run() {
            if (autoOffAt <= 0) return;
            long now = System.currentTimeMillis();
            if (now < autoOffAt) {
                uiThread.postDelayed(this, Math.min(1000L, autoOffAt - now));
                return;
            }
            autoOffTaskStop();
        }
    };

    private void scheduleAutoOff() {
        uiThread.removeCallbacks(autoOffTask);
        if (autoOffAt <= 0) return;
        long delay = autoOffAt - System.currentTimeMillis();
        if (delay <= 0) {
            uiThread.post(autoOffTask);
        } else {
            uiThread.postDelayed(autoOffTask, Math.min(1000L, delay));
        }
    }

    private void autoOffTaskStop() {
        autoOffAt = 0;
        if (mode != 11) {
            lastMode = mode;
            mode = 11;
            repairLastMode();
        }
        save();
        flushSave();
        refreshState();
        if (RootOps.acquire(true)) RootOps.launchStop(getApplicationContext());
    }

    private void refreshTimerUi() {
        if (entranceTimerCard == null) return;
        boolean show = mode != 11;
        entranceTimerCard.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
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
        scheduleAutoOff();
    }

    private View stageCard() {
        LinearLayout card = ui.card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label(Lang.tr("多段编排")), new LinearLayout.LayoutParams(0, -2, 1f));

        stageOnChip = ui.text(stagesOn ? Lang.tr("多段 · 开") : Lang.tr("多段 · 关"), 12f, Ui.SUB);
        stageOnChip.setBackground(ui.round(Ui.CARD_HI, 14));
        stageOnChip.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        stageOnChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean turningOn = !stagesOn;
                if (turningOn && workModeOn) {
                    workModeOn = false;
                    Toast.makeText(MainActivity.this, Lang.tr("已退出官方类型覆盖"), Toast.LENGTH_SHORT).show();
                }
                stagesOn = turningOn;
                if (stagesOn) stopTour();
                if (stagesOn && mode == 11 && !stages.isEmpty()) {
                    int base = usableLastMode();
                    mode = base == 11 ? 0 : base;
                }
                save();
                refreshState();
            }
        });
        attachTap(stageOnChip, Haptics.LIGHT);
        LinearLayout.LayoutParams stageOnLp = new LinearLayout.LayoutParams(-2, -2);
        stageOnLp.leftMargin = ui.dp(6);
        head.addView(stageOnChip, stageOnLp);

        final TextView loop = ui.text(stageLoop ? Lang.tr("循环 · 开") : Lang.tr("循环 · 关"), 12f, Ui.SUB);
        loop.setBackground(ui.round(Ui.CARD_HI, 14));
        loop.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        loop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stageLoop = !stageLoop;
                loop.setText(stageLoop ? Lang.tr("循环 · 开") : Lang.tr("循环 · 关"));
                save();
            }
        });
        attachTap(loop, Haptics.LIGHT);
        head.addView(loop);
        card.addView(head);

        stageBar = new LinearLayout(this);
        stageBar.setOrientation(LinearLayout.HORIZONTAL);
        stageBar.setBackground(ui.round(Ui.CARD_HI, 6));
        card.addView(stageBar, ui.lp(-1, ui.dp(12), 12, 0));

        stageSummary = ui.text("", 12f, Ui.SUB);
        card.addView(stageSummary, ui.lp(-1, -2, 10, 0));

        stageRow = new LinearLayout(this);
        stageRow.setOrientation(LinearLayout.VERTICAL);
        card.addView(stageRow, ui.lp(-1, -2, 8, 0));

        TextView add = ui.chip(Lang.tr("+ 添加一段"), false);
        add.setTextSize(12.5f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = SystemClock.uptimeMillis();
                if (now - lastStageAddAt < 300L) return;
                lastStageAddAt = now;
                if (stages.size() >= 8) {
                    Toast.makeText(MainActivity.this, Lang.tr("最多 8 段"), Toast.LENGTH_SHORT).show();
                    return;
                }
                stopTour();
                stages.add(newPresetStage(1, 2000));
                stagesOn = true;
                workModeOn = false;
                if (mode == 11) {
                    int base = usableLastMode();
                    mode = base == 11 ? 0 : base;
                }
                save();
                buildStages();
                refreshState();
            }
        });
        attachTap(add, Haptics.MEDIUM);
        card.addView(add, ui.lp(-1, ui.dp(40), 10, 0));

        TextView playStages = ui.chip(Lang.tr("▶ 播放多段编排"), true);
        playStages.setTextSize(12.5f);
        playStages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (stages.isEmpty()) {
                    Toast.makeText(MainActivity.this, Lang.tr("先添加至少一段"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                stopTour();
                workModeOn = false;
                stagesOn = true;
                if (mode == 11) {
                    int base = usableLastMode();
                    mode = base == 11 ? 0 : base;
                }
                save();
                flushSave();
                buildStages();
                refreshState();
                Toast.makeText(MainActivity.this, Lang.tr("已开始播放多段编排"),
                        Toast.LENGTH_SHORT).show();
            }
        });
        attachTap(playStages, Haptics.MEDIUM);
        card.addView(playStages, ui.lp(-1, ui.dp(42), 6, 0));

        buildStages();
        return card;
    }

    private void buildAdvanced() {
        advancedBuilt = true;
        advPanel.removeAllViews();
        stopBtn = ui.chip(Lang.tr("停止执行器（归还系统控制）"), false);
        stopBtn.setTextSize(12.5f);
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDialog(new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Lang.tr("停止执行器"))
                        .setMessage(Lang.tr("停止后系统灯光服务接管；本版会先释放自己点亮的灯效。\n再次使用请点「一键启动」。\n继续？"))
                        .setPositiveButton(Lang.tr("停止"), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                stopHook();
                            }
                        })
                        .setNegativeButton(Lang.tr("取消"), null));
            }
        });
        attachTap(stopBtn, Haptics.MEDIUM);
        advPanel.addView(stopBtn, ui.lp(-1, ui.dp(42), 0, 0));

        removeExecBtn = null;
        if (RootHook.hasInstalledExecutor(this)) {
            removeExecBtn = ui.chip(Lang.tr("移除执行器（恢复系统灯光）"), false);
            removeExecBtn.setTextSize(12.5f);
            removeExecBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    confirmRemoveExecutor();
                }
            });
            attachTap(removeExecBtn, Haptics.MEDIUM);
            advPanel.addView(removeExecBtn, ui.lp(-1, ui.dp(42), 12, 0));
        }

        // 本地体检包入口：只在高级参数里，生成、复制、保存、分享都由用户手动触发。
        packBtn = ui.chip(Lang.tr("生成本地体检包"), false);
        packBtn.setTextSize(12.5f);
        packBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                generateHealthPack();
            }
        });
        attachTap(packBtn, Haptics.MEDIUM);
        advPanel.addView(packBtn, ui.lp(-1, ui.dp(42), 18, 0));


        // 版本/协议小字：App、内置执行器、运行执行器、协议；更新状态只在顶部状态胶囊提示。
        versionInfoText = ui.text("", 9.5f, Ui.FAINT);
        versionInfoText.setLineSpacing(0, 1.15f);
        advPanel.addView(versionInfoText, ui.lp(-1, -2, 16, 0));
        updateVersionInfoUi(HaloStatus.parse(null), false);
        syncRootBusyUi();
        syncHealthPackUi();
        if (statusSnapshotValid) applyStatusUi(statusSnapshotFresh, statusSnapshotRaw);
    }

    // ---------------- 本地体检包 ----------------

    /** 后台采集（root 只读读取可能等待授权），完成后弹预览；不自动上传、不自动分享。 */
    private void generateHealthPack() {
        if (healthReportGenerating) {
            Toast.makeText(this, Lang.tr("正在生成，请稍候"), Toast.LENGTH_SHORT).show();
            return;
        }
        healthReportGenerating = true;
        syncHealthPackUi();
        Toast.makeText(this, Lang.tr("正在生成本地体检包…"), Toast.LENGTH_SHORT).show();
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String[] result = new String[2];
                try {
                    result[0] = HealthPack.buildReport(app);
                } catch (Throwable t) {
                    result[1] = t.getClass().getSimpleName();
                }
                HEALTH_UI.post(new Runnable() {
                    @Override
                    public void run() {
                        healthReportGenerating = false;
                        if (result[0] == null) {
                            pendingHealthError = result[1] == null ? Lang.tr("未知错误") : result[1];
                        } else {
                            pendingHealthReport = result[0];
                        }
                        MainActivity active = activeHealthActivity == null
                                ? null : activeHealthActivity.get();
                        if (active != null && !active.isFinishing() && !active.isDestroyed()) {
                            active.syncHealthPackUi();
                            active.consumeHealthReport();
                        }
                    }
                });
            }
        }).start();
    }

    /** 预览体检包：复制 / 保存 / 系统分享都由用户手动点，关闭按钮关闭。 */
    private void showHealthPackDialog(final String report) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(18), ui.dp(4), ui.dp(18), ui.dp(2));

        TextView preview = ui.text(report, 9f, Ui.TEXT);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setTextIsSelectable(true);
        preview.setLineSpacing(0, 1.08f);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(true);
        sv.setBackground(ui.round(Ui.INSET, 12));
        sv.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        sv.addView(preview, new ViewGroup.LayoutParams(-1, -2));
        box.addView(sv, new LinearLayout.LayoutParams(-1, ui.dp(330)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final TextView copy = ui.chip(Lang.tr("复制"), false);
        final TextView save = ui.chip(Lang.tr("保存"), false);
        final TextView share = ui.chip(Lang.tr("分享"), false);
        copy.setTextSize(12.5f);
        save.setTextSize(12.5f);
        share.setTextSize(12.5f);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        ap.setMargins(ui.dp(3), ui.dp(10), ui.dp(3), 0);
        actions.addView(copy, ap);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        bp.setMargins(ui.dp(3), ui.dp(10), ui.dp(3), 0);
        actions.addView(save, bp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        cp.setMargins(ui.dp(3), ui.dp(10), ui.dp(3), 0);
        actions.addView(share, cp);

        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyHealthPack(report);
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveHealthPack(report);
            }
        });
        share.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareHealthPack(report);
            }
        });
        attachTap(copy, Haptics.LIGHT);
        attachTap(save, Haptics.LIGHT);
        attachTap(share, Haptics.LIGHT);
        box.addView(actions);

        showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("本地体检包"))
                .setView(box)
                .setNegativeButton(Lang.tr("关闭"), null));
    }

    private void copyHealthPack(String report) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                Toast.makeText(this, Lang.tr("剪贴板不可用"), Toast.LENGTH_SHORT).show();
                return;
            }
            ClipData clip = ClipData.newPlainText(Lang.tr("Monster Halo 本地体检包"), report);
            if (Build.VERSION.SDK_INT >= 33) {
                PersistableBundle extras = new PersistableBundle();
                extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                clip.getDescription().setExtras(extras);
            }
            cm.setPrimaryClip(clip);
            healthClipboardReport = report;
            Toast.makeText(this, Lang.tr("已复制体检包文本"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, Lang.tr("复制失败：") + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
        }
    }

    private void saveHealthPack(String report) {
        if (healthSaving) {
            Toast.makeText(this, Lang.tr("正在保存，请稍候"), Toast.LENGTH_SHORT).show();
            return;
        }
        healthSaving = true;
        final Context app = getApplicationContext();
        final String text = report;
        new Thread(new Runnable() {
            @Override public void run() {
                String where = null;
                String error = null;
                try {
                    where = HealthPack.saveReport(app, text);
                } catch (Throwable t) {
                    error = t.getClass().getSimpleName();
                }
                final String savedWhere = where;
                final String savedError = error;
                HEALTH_UI.post(new Runnable() {
                    @Override public void run() {
                        healthSaving = false;
                        if (savedWhere != null) {
                            Toast.makeText(app, Lang.tr("已保存：") + savedWhere, Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(app, Lang.tr("保存失败：") + savedError, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void shareHealthPack(String report) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, Lang.tr("Monster Halo 本地体检包"));
            send.putExtra(Intent.EXTRA_TEXT, report);
            startActivity(Intent.createChooser(send, Lang.tr("分享本地体检包")));
        } catch (Throwable t) {
            Toast.makeText(this, Lang.tr("无法打开分享面板：") + t.getClass().getSimpleName(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- 模块顺序与管理 ----------------

    private boolean isCustomMode(int m) {
        return StageCodec.isCustomMode(m) && customFxOn[m - StageCodec.CUSTOM_MODE_START];
    }

    private boolean isCustomPlusMode(int m) {
        return StageCodec.isCustomPlusMode(m)
                && customPlus[m - StageCodec.CUSTOM_PLUS_START] != null;
    }

    private String customPlusName(int slot) {
        if (slot >= 0 && slot < customPlusNames.length) {
            String n = customPlusNames[slot];
            if (n != null && n.length() > 0) return n;
        }
        return Lang.tr("Ultra！") + (slot + 1);
    }

    private String defaultCustomPlusName(int mode) {
        return Lang.tr("Ultra！") + (mode - StageCodec.CUSTOM_PLUS_START + 1);
    }

    private String defaultCustomName(int mode) {
        return "Plus " + (mode - StageCodec.CUSTOM_MODE_START + 1);
    }

    private String customFxName(int slot) {
        if (slot >= 0 && slot < customFxNames.length) {
            String n = customFxNames[slot];
            if (n != null && n.length() > 0) return n;
        }
        return "Plus " + (slot + 1);
    }

    private String formatCustomShape(int[][] shape) {
        StringBuilder sb = new StringBuilder();
        for (int lamp = 0; lamp < 4; lamp++) {
            if (lamp > 0) sb.append(';');
            for (int j = 0; j < 5; j++) {
                if (j > 0) sb.append(',');
                sb.append(shape[lamp][j]);
            }
        }
        return sb.toString();
    }

    private boolean parseCustomShape(String s, int[][] out) {
        if (s == null || s.length() == 0) return false;
        String[] rows = s.split(";");
        if (rows.length != 4) return false;
        for (int lamp = 0; lamp < 4; lamp++) {
            String[] f = rows[lamp].split(",", -1);
            if (f.length != 5) return false;
            int sum = 0;
            try {
                for (int j = 0; j < 5; j++) {
                    int v = Integer.parseInt(f[j].trim());
                    if (v < 0 || v > 100) return false;
                    out[lamp][j] = v;
                    if (j < 4) sum += v;
                }
            } catch (Exception e) {
                return false;
            }
            if (sum <= 0) return false;
        }
        return true;
    }

    private int presetModeOf(String token) {
        if (token == null || token.length() < 2 || token.charAt(0) != 'p') return -1;
        try {
            int m = Integer.parseInt(token.substring(1));
            if (!("p" + m).equals(token)) return -1;
            for (int v : EFF_MODE) if (v == m) return m;
            if (isCustomMode(m) || isCustomPlusMode(m)) return m;
        } catch (Exception ignored) {
        }
        return -1;
    }

    private int customTypeOf(String token) {
        if (token == null || token.length() < 2 || token.charAt(0) != 'w') return -1;
        try {
            int t = Integer.parseInt(token.substring(1));
            if (!("w" + t).equals(token)) return -1;
            if (t >= 0 && t <= WORK_MODE_USABLE_MAX) return t;
        } catch (Exception ignored) {
        }
        return -1;
    }

    private boolean isValidModuleToken(String token) {
        return presetModeOf(token) >= 0 || customTypeOf(token) >= 0;
    }

    private static final String[] KPL_TOKENS = {"k1", "k2", "k3"};
    private static final String[] KPL_NAMES = {"KPL 1", "KPL 2", "KPL 3"};
    private static final int[][] KPL_GRADIENTS = {
            {0xFFFF1744, 0xFFFF8A00, 0xFFFFD600},
            {0xFF00E5FF, 0xFF7C4DFF, 0xFFFF4081},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF}
    };

    private static boolean isKplToken(String token) {
        return "k1".equals(token) || "k2".equals(token) || "k3".equals(token);
    }

    private static int kplSubtypeOf(String token) {
        if ("k1".equals(token)) return 1;
        if ("k2".equals(token)) return 2;
        if ("k3".equals(token)) return 3;
        return 0;
    }

    private String kplName(String token) {
        int sub = kplSubtypeOf(token);
        return sub >= 1 && sub <= 3 ? KPL_NAMES[sub - 1] : "KPL";
    }

    private int[] kplGradient(String token) {
        int sub = kplSubtypeOf(token);
        return sub >= 1 && sub <= 3 ? KPL_GRADIENTS[sub - 1] : KPL_GRADIENTS[0];
    }

    private String presetName(int m) {
        if (StageCodec.isCustomMode(m)) {
            return customFxName(m - StageCodec.CUSTOM_MODE_START);
        }
        if (StageCodec.isCustomPlusMode(m)) {
            return customPlusName(m - StageCodec.CUSTOM_PLUS_START);
        }
        if (m >= 0 && m < presetNames.length) {
            String n = presetNames[m];
            if (n != null && n.length() > 0) return n;
        }
        return Lang.tr(EFF_NAME[idxOf(m)]);
    }

    private String moduleName(String token) {
        if (isKplToken(token)) return kplName(token);
        int m = presetModeOf(token);
        if (m >= 0) return presetName(m);
        int t = customTypeOf(token);
        if (t >= 0) return workModeName(t);
        return "";
    }

    private boolean loadModuleOrder() {
        moduleOrder.clear();
        boolean changed = false;
        if (loadedPrefs.containsKey("module_order")) {
            if (!(loadedPrefs.get("module_order") instanceof String)) changed = true;
            String order = readString("module_order", "");
            StringBuilder normalized = new StringBuilder();
            if (order != null && order.length() > 0) {
                for (String token : order.split(",")) {
                    token = token.trim();
                    if (!isValidModuleToken(token) || moduleOrder.contains(token)) {
                        changed = true;
                        continue;
                    }
                    moduleOrder.add(token);
                    if (normalized.length() > 0) normalized.append(',');
                    normalized.append(token);
                }
            }
            if (!normalized.toString().equals(order == null ? "" : order)) changed = true;
        } else {
            for (int m : EFF_MODE) moduleOrder.add("p" + m);
            changed = true;
        }
        for (int i = moduleOrder.size() - 1; i >= 0; i--) {
            int t = customTypeOf(moduleOrder.get(i));
            if (t >= 0 && (!workTimingOn[t] || !isEngineType(t))) {
                moduleOrder.remove(i);
                if (!isEngineType(t)) workTimingOn[t] = false;
                changed = true;
            }
        }
        for (int t = 0; t <= WORK_MODE_USABLE_MAX; t++) {
            if (!isEngineType(t)) {
                if (workTimingOn[t]) {
                    workTimingOn[t] = false;
                    changed = true;
                }
                continue;
            }
            if (workTimingOn[t] && !moduleOrder.contains("w" + t)) {
                moduleOrder.add("w" + t);
                changed = true;
            }
        }
        for (int slot = 0; slot < customFxOn.length; slot++) {
            if (!customFxOn[slot]) continue;
            String token = "p" + (StageCodec.CUSTOM_MODE_START + slot);
            if (!moduleOrder.contains(token)) {
                int closeIndex = moduleOrder.indexOf("p11");
                if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
                else moduleOrder.add(token);
                changed = true;
            }
        }
        for (int slot = 0; slot < customPlus.length; slot++) {
            if (customPlus[slot] == null) continue;
            String token = "p" + (StageCodec.CUSTOM_PLUS_START + slot);
            if (!moduleOrder.contains(token)) {
                int closeIndex = moduleOrder.indexOf("p11");
                if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
                else moduleOrder.add(token);
                changed = true;
            }
        }
        // 26.0 起新增官方同款和自研预设：老用户顺序里没有这些 p<mode>，
        // 一次性补到“关闭”前面；有版本号后不再复活用户删掉的项。
        // v3：删除旧的 p2/p19（心跳），把 p15（重复呼吸）并到 p1（呼吸）。
        // v4：新增自研 p22–p31，老用户一次性补到“关闭”前面；v5 删掉 p31。
        int libraryVersion = readInt(KEY_PRESET_LIBRARY_VERSION, 0);
        if (libraryVersion < PRESET_LIBRARY_VERSION) {
            if (libraryVersion < 3) {
                boolean hasBreath = moduleOrder.contains("p1");
                for (int i = moduleOrder.size() - 1; i >= 0; i--) {
                    String token = moduleOrder.get(i);
                    if (token.equals("p2") || token.equals("p19")) {
                        moduleOrder.remove(i);
                        changed = true;
                    } else if (token.equals("p15")) {
                        moduleOrder.remove(i);
                        changed = true;
                        if (!hasBreath) {
                            int closeIndex = moduleOrder.indexOf("p11");
                            if (closeIndex >= 0) moduleOrder.add(closeIndex, "p1");
                            else moduleOrder.add("p1");
                            hasBreath = true;
                        }
                    }
                }
            }
            if (libraryVersion < 4) {
                List<String> additions = new ArrayList<String>();
                for (int m : EFF_MODE) {
                    if (libraryVersion < 2) {
                        if (m < 12) continue;
                    } else {
                        if (m < 22) continue;
                    }
                    String token = "p" + m;
                    if (!moduleOrder.contains(token)) additions.add(token);
                }
                if (!additions.isEmpty()) {
                    int closeIndex = moduleOrder.indexOf("p11");
                    if (closeIndex >= 0) moduleOrder.addAll(closeIndex, additions);
                    else moduleOrder.addAll(additions);
                }
            }
            if (libraryVersion < 5) {
                // v5 删除 p31（阶梯），让默认效果网格保持 4 列整齐。
                moduleOrder.remove("p31");
            }
            changed = true;
        }
        // 28.0.2 测试版曾写入宣传模板 p48；回滚版不认识它，无论版本号都要清掉，
        // 避免旧数据让 Root 页面继续保存时越界。
        if (moduleOrder.remove("p48")) changed = true;
        return changed;
    }

    private void restoreDefaultModules() {
        moduleOrder.clear();
        for (int m : EFF_MODE) moduleOrder.add("p" + m);
        for (int t = 0; t <= WORK_MODE_USABLE_MAX; t++) {
            if (workTimingOn[t] && isEngineType(t)) moduleOrder.add("w" + t);
        }
        for (int slot = 0; slot < customFxOn.length; slot++) {
            if (!customFxOn[slot]) continue;
            int closeIndex = moduleOrder.indexOf("p11");
            String token = "p" + (StageCodec.CUSTOM_MODE_START + slot);
            if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
            else moduleOrder.add(token);
        }
        for (int slot = 0; slot < customPlus.length; slot++) {
            if (customPlus[slot] == null) continue;
            int closeIndex = moduleOrder.indexOf("p11");
            String token = "p" + (StageCodec.CUSTOM_PLUS_START + slot);
            if (closeIndex >= 0) moduleOrder.add(closeIndex, token);
            else moduleOrder.add(token);
        }
        repairLastMode();
        save();
        buildEffects();
        refreshState();
    }

    private void confirmRestoreModules() {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("恢复默认模块"))
                .setMessage(Lang.tr("恢复 ") + EFF_MODE.length + Lang.tr(" 个预设模块并重置模块顺序？自定义模块会保留。"))
                .setPositiveButton(Lang.tr("恢复"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        restoreDefaultModules();
                        Toast.makeText(MainActivity.this, Lang.tr("已恢复默认模块"), Toast.LENGTH_SHORT).show();
                        if (typeDevDialog != null) {
                            typeDevDialog.dismiss();
                            typeDevDialog = null;
                        }
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
    }

    private boolean isPresetModeValue(int m) {
        return StageCodec.isPresetModeValue(m);
    }

    private boolean isPresetAvailable(int m) {
        if (StageCodec.isCustomMode(m) && !customFxOn[m - StageCodec.CUSTOM_MODE_START]) return false;
        if (StageCodec.isCustomPlusMode(m)
                && customPlus[m - StageCodec.CUSTOM_PLUS_START] == null) return false;
        return m != 11 && isPresetModeValue(m) && moduleOrder.contains("p" + m);
    }

    private int firstAvailablePreset() {
        for (int i = 0; i < moduleOrder.size(); i++) {
            int m = presetModeOf(moduleOrder.get(i));
            if (m >= 0 && m != 11) return m;
        }
        return -1;
    }

    /** 返回仍然存在的 lastMode；没有可用预设时返回 11。 */
    private int usableLastMode() {
        if (isPresetAvailable(lastMode)) return lastMode;
        int m = firstAvailablePreset();
        if (m >= 0) {
            lastMode = m;
            return m;
        }
        return 11;
    }

    private boolean repairLastMode() {
        boolean changed = false;
        if (!isPresetAvailable(lastMode)) {
            int m = firstAvailablePreset();
            int next = m >= 0 ? m : 0;
            if (next != lastMode) {
                lastMode = next;
                changed = true;
            }
        }
        return changed;
    }

    /** 让基础 mode 始终指向仍存在的预设；workModeOn 时允许 0 作为占位。 */
    private void normalizeBaseMode() {
        if (mode == 11) return;
        if (isPresetAvailable(mode)) return;
        int fb = firstAvailablePreset();
        mode = fb >= 0 ? fb : (workModeOn ? 0 : 11);
    }

    private boolean isModuleActive(String token) {
        if (mode == 11) return false;
        int t = customTypeOf(token);
        if (t >= 0) return workModeOn && workMode == t;
        int m = presetModeOf(token);
        return m >= 0 && !workModeOn && mode == m;
    }

    private void selectFallbackModule() {
        if (mode == 11) {
            workModeOn = false;
            return;
        }
        for (int i = 0; i < moduleOrder.size(); i++) {
            String token = moduleOrder.get(i);
            int m = presetModeOf(token);
            if (m >= 0) {
                if (m == 11) continue;
                workModeOn = false;
                mode = m;
                lastMode = m;
                return;
            }
            int t = customTypeOf(token);
            if (t >= 0) {
                workModeOn = true;
                workMode = t;
                normalizeBaseMode();
                return;
            }
        }
        workModeOn = false;
        mode = 11;
    }

    private void deleteModuleToken(String token) {
        if (!moduleOrder.remove(token)) return;
        int t = customTypeOf(token);
        int pm = presetModeOf(token);
        boolean active = isModuleActive(token);
        boolean wasWorkMode = t >= 0 && workModeOn && workMode == t;
        if (t >= 0) workTimingOn[t] = false;
        if (pm >= 0 && StageCodec.isCustomMode(pm)) {
            int slot = pm - StageCodec.CUSTOM_MODE_START;
            customFxOn[slot] = false;
            customFxNames[slot] = null;
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 5; j++) customFxShape[slot][i][j] = 0;
            }
        }
        if (pm >= 0 && StageCodec.isCustomPlusMode(pm)) {
            int slot = pm - StageCodec.CUSTOM_PLUS_START;
            customPlus[slot] = null;
            customPlusNames[slot] = null;
        }
        if (active) selectFallbackModule();
        else if (wasWorkMode) workModeOn = false;
        normalizeBaseMode();
        repairLastMode();
        save();
        buildEffects();
        refreshState();
    }

    private void confirmDeleteModule(final String token, final String name) {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(Lang.tr("删除模块"))
                .setMessage(Lang.tr("确定删除「") + name + Lang.tr("」？"))
                .setPositiveButton(Lang.tr("删除"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        deleteModuleToken(token);
                        Toast.makeText(MainActivity.this, Lang.tr("已删除模块"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
    }

    // ---------------- 效果网格 ----------------

    private TextView effCurrent;

    private List<String> visibleModuleTokens() {
        List<String> tokens = new ArrayList<String>();
        for (int i = 0; i < moduleOrder.size(); i++) {
            String token = moduleOrder.get(i);
            int customType = customTypeOf(token);
            if (customType >= 0 && !workTimingOn[customType]) continue;
            if (isValidModuleToken(token)) tokens.add(token);
        }
        return tokens;
    }

    private int[] moduleGradient(int presetMode, int customType) {
        if (presetMode < 0 && customType < 0) return KPL_GRADIENTS[0];
        if (presetMode < 0) {
            if (customType >= 0 && customType < TYPE_GRADIENTS.length) return TYPE_GRADIENTS[customType];
            return PRESET_GRADIENTS[0];
        }
        if (StageCodec.isCustomMode(presetMode)) {
            int slot = presetMode - StageCodec.CUSTOM_MODE_START;
            return CUSTOM_GRADIENTS[Math.max(0, Math.min(CUSTOM_GRADIENTS.length - 1, slot))];
        }
        if (StageCodec.isCustomPlusMode(presetMode)) {
            int slot = presetMode - StageCodec.CUSTOM_PLUS_START;
            if (slot >= 0 && slot < customPlus.length && customPlus[slot] != null) {
                return customPlus[slot].colors;
            }
            return CUSTOM_GRADIENTS[Math.max(0, Math.min(CUSTOM_GRADIENTS.length - 1, slot))];
        }
        int idx = idxOf(presetMode);
        if (idx >= 0 && idx < PRESET_GRADIENTS.length) return PRESET_GRADIENTS[idx];
        return PRESET_GRADIENTS[0];
    }

    private void buildEffects() {
        if (moduleDragging) return;
        renderEffectGrid(visibleModuleTokens(), null);
    }

    private void renderEffectGrid(List<String> tokens, String placeholderToken) {
        effRow.removeAllViews();
        int per = 4;
        int total = tokens.size();
        int rows = (total + per - 1) / per;
        for (int r = 0; r < rows; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < per; c++) {
                int idx = r * per + c;
                if (idx >= total) {
                    addEffectBlank(line);
                    continue;
                }

                final String cellToken = tokens.get(idx);
                if (cellToken.equals(placeholderToken)) {
                    addEffectBlank(line);
                    continue;
                }
                final boolean kpl = isKplToken(cellToken);
                final int kplSubtype = kpl ? kplSubtypeOf(cellToken) : 0;
                int presetMode = presetModeOf(cellToken);
                boolean custom = !kpl && presetMode < 0;
                int customType = custom ? customTypeOf(cellToken) : -1;
                final int cellMode = kpl ? 200 + kplSubtype : (custom ? 100 + customType : presetMode);
                String cellName = kpl ? kplName(cellToken)
                        : (custom ? workModeName(customType) : presetName(presetMode));

                final ModuleCell cell = new ModuleCell(cellToken);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(ui.dp(3), ui.dp(4), ui.dp(3), ui.dp(4));
                cell.setTag(Integer.valueOf(cellMode));
                cell.gradient = kpl ? kplGradient(cellToken) : moduleGradient(presetMode, customType);

                TextView n = ui.text(cellName, 13f, 0xFFFFFFFF);
                n.setTypeface(Ui.MEDIUM);
                n.setGravity(Gravity.CENTER);
                n.setSingleLine(true);
                n.setEllipsize(TextUtils.TruncateAt.END);
                n.setShadowLayer(2f, 0f, 1f, 0x99000000);
                cell.addView(n);
                TileGradient.apply(cell, cell.gradient, 0f, ui);
                cell.setContentDescription(cellName + Lang.tr("，长按管理"));

                attachCardTap(cell, cellMode == 11 ? Haptics.HEAVY : Haptics.LIGHT);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (kpl) {
                            startKpl(kplSubtype);
                        } else if (cellMode >= 100) {
                            applyWorkMode(cellMode - 100);
                        } else {
                            stopTour();
                            pauseStagesForManual();
                            workModeOn = false;
                            mode = cellMode;
                            if (mode != 11) lastMode = mode;
                            save();
                            refreshState();
                        }
                    }
                });

                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(0, ui.dp(60), 1f);
                int m = ui.dp(3);
                lp.setMargins(m, m, m, m);
                line.addView(cell, lp);
            }
            effRow.addView(line);
        }
        refreshEffects();
    }

    private void addEffectBlank(LinearLayout line) {
        View blank = new View(this);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0, ui.dp(60), 1f);
        int m = ui.dp(3);
        lp.setMargins(m, m, m, m);
        line.addView(blank, lp);
    }

    // ---------------- 模块拖动排序 ----------------

    private boolean isModuleDrag(DragEvent event) {
        ClipDescription desc = event.getClipDescription();
        return desc != null && MODULE_DRAG_LABEL.contentEquals(desc.getLabel());
    }

    /**
     * 效果模块单元。长按后只有移动超过 touch slop 才进入系统拖拽；
     * 松手前没拖动则当作改名，不抢普通点击和滚动。
     */
    private final class ModuleCell extends LinearLayout {
        final String token;
        final int touchSlop;
        int[] gradient;
        float selectK;
        ValueAnimator selectAnim;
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
                Fx.noteLongPress(ModuleCell.this);
                Haptics.tap(MainActivity.this, Haptics.HEAVY);
                setDisallowIntercept(true);
            }
        };

        ModuleCell(String token) {
            super(MainActivity.this);
            this.token = token;
            touchSlop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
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
                        if (startModuleDrag(this, token)) {
                            dragStarted = true;
                        } else {
                            dragFailed = true;
                        }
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
                    if (!wasDrag) showModuleMenu(token);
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

    /** 长按模块后的管理菜单；Plus/Ultra 的“编辑参数”进入对应编辑器。 */
    private void showModuleMenu(final String token) {
        if (chargeEditActive || isFinishing() || isDestroyed() || isKplToken(token)) return;
        final int pm = presetModeOf(token);
        final int customType = customTypeOf(token);
        final boolean canEdit = (pm >= StageCodec.CUSTOM_MODE_START
                        && pm < StageCodec.CUSTOM_MODE_START + StageCodec.CUSTOM_MODE_COUNT)
                || (pm >= StageCodec.CUSTOM_PLUS_START
                        && pm < StageCodec.CUSTOM_PLUS_START + StageCodec.CUSTOM_PLUS_COUNT)
                || customType >= 0;
        final boolean canStage = (pm >= 0 && pm != 11) || customType >= 0;
        final List<String> items = new ArrayList<String>();
        items.add(Lang.tr("重命名"));
        if (canEdit) items.add(Lang.tr("编辑参数"));
        final int addAt = items.size();
        if (canStage) items.add(Lang.tr("增加至多段编排"));
        final int deleteAt = items.size();
        items.add(Lang.tr("删除"));
        showDialog(new AlertDialog.Builder(this)
                .setTitle(moduleName(token))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showRenameModuleDialog(token);
                        } else if (canEdit && which == 1) {
                            if (customType >= 0) {
                                editWorkModule(customType);
                            } else if (StageCodec.isCustomMode(pm)) {
                                openCustomFxEditor(pm - StageCodec.CUSTOM_MODE_START);
                            } else if (StageCodec.isCustomPlusMode(pm)) {
                                openCustomPlusEditor(pm - StageCodec.CUSTOM_PLUS_START);
                            }
                        } else if (canStage && which == addAt) {
                            addModuleToStages(token);
                        } else if (which == deleteAt) {
                            confirmDeleteModule(token, moduleName(token));
                        }
                    }
                })
                .setNegativeButton(Lang.tr("取消"), null));
    }

    private void addModuleToStages(String token) {
        if (stages.size() >= StageCodec.MAX_STAGES) {
            Toast.makeText(this, Lang.tr("最多 8 段"), Toast.LENGTH_SHORT).show();
            return;
        }
        int pm = presetModeOf(token);
        int ct = customTypeOf(token);
        Stage s;
        if (pm >= 0) {
            s = StageCodec.newPresetStage(pm, 2000, cols);
        } else if (ct >= 0) {
            s = new Stage();
            s.kind = STAGE_OFFICIAL;
            s.value = ct;
            s.ms = 2000;
            s.colors = cols.clone();
            StageCodec.fillDefaultTiming(s.timing);
        } else {
            return;
        }
        stages.add(s);
        stagesOn = true;
        workModeOn = false;
        if (mode == 11) {
            int base = usableLastMode();
            mode = base == 11 ? 0 : base;
        }
        save();
        buildStages();
        refreshState();
        Toast.makeText(this, Lang.tr("已加入多段编排"), Toast.LENGTH_SHORT).show();
    }

    /** 长按不动后改名；预设用别名，自定义 Type 继续写原来的 work_mode_name_<type>。 */
    private void showRenameModuleDialog(final String token) {
        if (chargeEditActive || isFinishing() || isDestroyed()) return;
        final int presetMode = presetModeOf(token);
        final int customType = customTypeOf(token);
        if (presetMode < 0 && customType < 0) return;
        final String defaultName = customType >= 0 ? workModeName(customType)
                : (StageCodec.isCustomMode(presetMode)
                        ? defaultCustomName(presetMode)
                        : (StageCodec.isCustomPlusMode(presetMode)
                        ? defaultCustomPlusName(presetMode) : Lang.tr(EFF_NAME[idxOf(presetMode)])));
        final String currentName = moduleName(token);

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
        help.setLineSpacing(ui.dp(1), 1f);
        box.addView(help, ui.lp(-1, -2, 8, 0));

        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("重命名模块"))
                .setView(box)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        trackDialog(d);
        d.show();
        attachDialogButtons(d);
        input.requestFocus();

        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String n = input.getText().toString().trim();
                        if (n.length() > 20) {
                            Toast.makeText(MainActivity.this, Lang.tr("名称最多 20 个字"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (customType >= 0) {
                            workModeNames[customType] = n.length() == 0 ? defaultName : n;
                        } else if (StageCodec.isCustomMode(presetMode)) {
                            int slot = presetMode - StageCodec.CUSTOM_MODE_START;
                            customFxNames[slot] =
                                    (n.length() == 0 || n.equals(defaultName)) ? null : n;
                        } else if (StageCodec.isCustomPlusMode(presetMode)) {
                            int slot = presetMode - StageCodec.CUSTOM_PLUS_START;
                            customPlusNames[slot] =
                                    (n.length() == 0 || n.equals(defaultName)) ? null : n;
                        } else {
                            presetNames[presetMode] =
                                    (n.length() == 0 || n.equals(defaultName)) ? null : n;
                        }
                        save();
                        buildEffects();
                        if (stageRow != null) buildStages();
                        refreshState();
                        Toast.makeText(MainActivity.this,
                                Lang.tr("已重命名为：") + moduleName(token), Toast.LENGTH_SHORT).show();
                        d.dismiss();
                    }
                });
    }

    private boolean startModuleDrag(View cell, String token) {
        if (chargeEditActive) return false;
        if (moduleDragging) return false;
        List<String> visible = visibleModuleTokens();
        if (!visible.contains(token)) return false;
        moduleDragging = true;
        moduleDragToken = token;
        moduleDragOriginal = new ArrayList<String>(visible);
        moduleDragOrder = new ArrayList<String>(visible);
        moduleDragOverTrash = false;
        showModuleDragTrash();
        ClipData data = ClipData.newPlainText(MODULE_DRAG_LABEL, token);
        boolean started = cell.startDragAndDrop(data,
                new View.DragShadowBuilder(cell), null, 0);
        if (!started) {
            cancelModuleDrag();
            return false;
        }
        // 原位置先留空，拖动时其他模块会围着空位移动。
        renderEffectGrid(moduleDragOrder, moduleDragToken);
        return true;
    }

    private boolean onModuleGridDrag(DragEvent event) {
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_STARTED) {
            return isModuleDrag(event);
        }
        if (action == DragEvent.ACTION_DRAG_LOCATION) {
            if (moduleDragging) updateModuleDragTarget(event.getX(), event.getY());
            return true;
        }
        if (action == DragEvent.ACTION_DROP) {
            if (moduleDragging) {
                updateModuleDragTarget(event.getX(), event.getY());
                commitModuleDrag();
            }
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_ENDED) {
            // 手指在网格外松开也算落在最后一个目标位置，不强行弹回。
            if (moduleDragging) commitModuleDrag();
            return true;
        }
        return true;
    }

    private void updateModuleDragTarget(float x, float y) {
        if (!moduleDragging || moduleDragOrder == null || moduleDragToken == null) return;
        int count = moduleDragOrder.size();
        if (count == 0) return;
        int target = moduleDragTargetIndex(x, y, count);
        int from = moduleDragOrder.indexOf(moduleDragToken);
        if (from < 0 || target == from) return;
        moduleDragOrder.remove(from);
        moduleDragOrder.add(target, moduleDragToken);
        renderEffectGrid(moduleDragOrder, moduleDragToken);
        Haptics.tap(this, Haptics.LIGHT);
    }

    private int moduleDragTargetIndex(float x, float y, int count) {
        if (effRow == null || effRow.getChildCount() == 0) return 0;
        int bestRow = 0;
        float bestY = Float.MAX_VALUE;
        for (int r = 0; r < effRow.getChildCount(); r++) {
            View line = effRow.getChildAt(r);
            float cy = (line.getTop() + line.getBottom()) / 2f;
            float dy = Math.abs(y - cy);
            if (dy < bestY) {
                bestY = dy;
                bestRow = r;
            }
        }
        LinearLayout line = (LinearLayout) effRow.getChildAt(bestRow);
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
        if (idx < 0) idx = 0;
        if (idx >= count) idx = count - 1;
        return idx;
    }

    private void applyVisibleModuleOrder(List<String> newOrder) {
        if (moduleDragOriginal == null || newOrder == null) return;
        if (newOrder.size() != moduleDragOriginal.size()) return;
        int j = 0;
        for (int i = 0; i < moduleOrder.size(); i++) {
            String token = moduleOrder.get(i);
            if (!moduleDragOriginal.contains(token)) continue;
            if (j >= newOrder.size()) return;
            moduleOrder.set(i, newOrder.get(j++));
        }
    }

    private void commitModuleDrag() {
        if (!moduleDragging) return;
        applyVisibleModuleOrder(moduleDragOrder);
        moduleDragging = false;
        moduleDragToken = null;
        moduleDragOriginal = null;
        moduleDragOrder = null;
        moduleDragOverTrash = false;
        hideModuleDragTrash();
        save();
        buildEffects();
        refreshState();
    }

    private void cancelModuleDrag() {
        boolean wasDragging = moduleDragging;
        moduleDragging = false;
        moduleDragToken = null;
        moduleDragOriginal = null;
        moduleDragOrder = null;
        moduleDragOverTrash = false;
        hideModuleDragTrash();
        if (wasDragging) buildEffects();
    }

    private void ensureModuleDragTrash() {
        if (moduleDragTrash == null) {
            FrameLayout panel = new FrameLayout(this);
            panel.setElevation(ui.dp(12));
            panel.setClickable(false);
            panel.setFocusable(false);
            panel.setLongClickable(false);
            panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            panel.setAlpha(0f);
            moduleDragTrashBg = new GradientDrawable();
            panel.setBackground(moduleDragTrashBg);
            TrashIconView icon = new TrashIconView(this);
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                    ui.dp(38), ui.dp(38), Gravity.CENTER);
            panel.addView(icon, iconLp);
            panel.setOnDragListener(new View.OnDragListener() {
                @Override public boolean onDrag(View view, DragEvent event) {
                    return onModuleTrashDrag(event);
                }
            });
            moduleDragTrash = panel;
        }
        ViewGroup content = findViewById(android.R.id.content);
        if (content instanceof FrameLayout && moduleDragTrash.getParent() == null) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(80),
                    Gravity.BOTTOM);
            ((FrameLayout) content).addView(moduleDragTrash, lp);
        }
    }

    private void showModuleDragTrash() {
        ensureModuleDragTrash();
        if (moduleDragTrash != null) {
            moduleDragTrash.setVisibility(View.VISIBLE);
            moduleDragTrash.setAlpha(1f);
        }
        styleModuleDragTrash(false);
    }

    private void hideModuleDragTrash() {
        if (moduleDragTrash != null) moduleDragTrash.setAlpha(0f);
        moduleDragOverTrash = false;
    }

    private void styleModuleDragTrash(boolean hover) {
        if (moduleDragTrashBg != null) {
            moduleDragTrashBg.setColor(0xFFFF0000);
        }
    }

    private boolean onModuleTrashDrag(DragEvent event) {
        int action = event.getAction();
        if (action == DragEvent.ACTION_DRAG_STARTED) {
            return isModuleDrag(event);
        }
        if (action == DragEvent.ACTION_DRAG_ENTERED) {
            if (moduleDragging) {
                moduleDragOverTrash = true;
                styleModuleDragTrash(true);
            }
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_EXITED) {
            moduleDragOverTrash = false;
            styleModuleDragTrash(false);
            return true;
        }
        if (action == DragEvent.ACTION_DROP) {
            if (moduleDragging) dropModuleOnTrash();
            return true;
        }
        if (action == DragEvent.ACTION_DRAG_ENDED) {
            moduleDragOverTrash = false;
            styleModuleDragTrash(false);
            return true;
        }
        return true;
    }

    private void dropModuleOnTrash() {
        if (!moduleDragging) return;
        final String token = moduleDragToken;
        final String name = moduleName(token);
        cancelModuleDrag();
        confirmDeleteModule(token, name);
    }

    private GradientDrawable cellBg(boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(ui.dp(16));
        if (on) {
            g.setColors(new int[]{Ui.SELECT_A, Ui.SELECT_B});
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            g.setStroke(ui.dp(1.4f), Ui.PINK);
        } else {
            g.setColor(Ui.INSET);
            g.setStroke(ui.dp(1), Ui.HAIRLINE);
        }
        return g;
    }

    private void refreshEffects() {
        if (effRow == null) return;
        for (int r = 0; r < effRow.getChildCount(); r++) {
            LinearLayout line = (LinearLayout) effRow.getChildAt(r);
            for (int c = 0; c < line.getChildCount(); c++) {
                View child = line.getChildAt(c);
                if (!(child instanceof LinearLayout)) continue;
                LinearLayout cell = (LinearLayout) child;
                Object tag = cell.getTag();
                if (!(tag instanceof Integer)) continue;
                int cellMode = ((Integer) tag).intValue();
                boolean on;
                if (cellMode >= 100) {
                    on = workModeOn && mode != 11 && workMode == cellMode - 100;
                } else {
                    on = !workModeOn && cellMode == mode;
                }
                if (cell.isSelected() != on) cell.setSelected(on);
                if (Build.VERSION.SDK_INT >= 30) {
                    CharSequence state = on ? Lang.tr("当前选中") : "";
                    if (!TextUtils.equals(cell.getStateDescription(), state)) {
                        cell.setStateDescription(state);
                    }
                }
                if (cell instanceof ModuleCell) {
                    animateEffectSelection((ModuleCell) cell, on);
                }
            }
        }
        if (effCurrent != null) {
            String text;
            if (mode == 11) {
                text = Lang.tr("已关闭");
            } else if (workModeOn) {
                text = workModeLabel();
            } else {
                text = presetName(mode);
            }
            if (!text.contentEquals(effCurrent.getText())) effCurrent.setText(text);
        }
    }

    private void animateEffectSelection(final ModuleCell cell, boolean on) {
        float to = on ? 1f : 0f;
        if (cell.selectAnim != null) cell.selectAnim.cancel();
        if (Math.abs(cell.selectK - to) < 0.001f) {
            cell.selectK = to;
            applyEffectSelection(cell, to);
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(cell.selectK, to);
        a.setDuration(330);
        a.setInterpolator(new DecelerateInterpolator(1.8f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                cell.selectK = (Float) animation.getAnimatedValue();
                applyEffectSelection(cell, cell.selectK);
            }
        });
        cell.selectAnim = a;
        a.start();
    }

    private void applyEffectSelection(ModuleCell cell, float k) {
        TileGradient.apply(cell, cell.gradient, k, ui);
    }

    // ---------------- 色环 ----------------

    private void buildLamps() {
        lampRow.removeAllViews();
        for (int pos = 0; pos < 4; pos++) {
            final int idx = LAMP_DISPLAY_ORDER[pos];
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView dot = ui.lampDot(pos, cols[idx], false, isLampOff(idx));
            lampDots[pos] = dot;
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickColor(idx);
                }
            });
            attachSmallTap(dot, Haptics.LIGHT);
            wrap.addView(dot, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
            TextView label = ui.text(Lang.tr(LAMP_POSITION_NAME[pos]), 10f, Ui.FAINT);
            label.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickColor(idx);
                }
            });
            attachSmallTap(label, Haptics.LIGHT);
            wrap.addView(label, ui.lp(-2, -2, 3, 0));
            lampRow.addView(wrap, new LinearLayout.LayoutParams(0, ui.dp(66), 1f));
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
        for (int pos = 0; pos < 4; pos++) {
            int idx = LAMP_DISPLAY_ORDER[pos];
            TextView dot = lampDots[pos];
            ui.applyLampDot(dot, pos, cols[idx], false, isLampOff(idx));
        }
    }

    private void pickColor(final int i) {
        showPicker(new ColorPicker(this, cols[i], isLampOff(i), new ColorPicker.OnPick() {
            @Override
            public void onPick(int c) {
                cols[i] = c;
                refreshColorState();
                save();
            }
        }, new ColorPicker.OnOff() {
            @Override
            public void onOff() {
                toggleLamp(i);
            }
        }));
    }

    private boolean isLampOff(int lamp) {
        return (lampOffMask & (1 << lamp)) != 0;
    }

    private void toggleLamp(int lamp) {
        lampOffMask = (lampOffMask ^ (1 << lamp)) & 15;
        refreshColorState();
        save();
        flushSave();
    }

    // ---------------- 多段 ----------------

    private void buildStages() {
        stageBar.removeAllViews();
        stageRow.removeAllViews();

        if (stages.isEmpty()) {
            stageBar.setVisibility(View.GONE);
            stageSummary.setText(Lang.tr("还没有多段。加几段，到点自动切，循环播放。"));
        } else {
            stageBar.setVisibility(View.VISIBLE);
            int total = 0;
            for (Stage s : stages) total += s.ms;
            for (int i = 0; i < stages.size(); i++) {
                Stage s = stages.get(i);
                View v = new View(this);
                GradientDrawable g = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT, s.colors);
                g.setCornerRadius(ui.dp(4));
                v.setBackground(g);
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(0, ui.dp(10), s.ms);
                int m = ui.dp(2);
                lp.setMargins(m, 0, m, 0);
                stageBar.addView(v, lp);
            }
            stageSummary.setText(stages.size() + Lang.tr(" 段 · 一轮 ")
                    + String.format("%.1f", total / 1000f) + Lang.tr(" 秒"));
        }

        for (int i = 0; i < stages.size(); i++) {
            final int idx = i;
            final Stage s = stages.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(10), ui.dp(8), ui.dp(6), ui.dp(8));
            row.setBackground(ui.round(Ui.INSET, 15));

            View sw = new View(this);
            GradientDrawable sg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT, s.colors);
            sg.setCornerRadius(ui.dp(3));
            sw.setBackground(sg);
            row.addView(sw, new LinearLayout.LayoutParams(ui.dp(4), ui.dp(26)));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView a = ui.text((idx + 1) + "  " + stageEffectTitle(s.kind, s.value),
                    13.5f, Ui.TEXT);
            a.setTypeface(Ui.MEDIUM);
            txt.addView(a);
            txt.addView(ui.text(stageSubtitle(s), 10.5f, Ui.FAINT),
                    ui.lp(-2, -2, 2, 0));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            tlp.leftMargin = ui.dp(10);
            row.addView(txt, tlp);

            TextView del = ui.text("✕", 15f, Ui.FAINT);
            del.setContentDescription(Lang.tr("删除第 ") + (idx + 1) + Lang.tr(" 段"));
            del.setPadding(ui.dp(12), ui.dp(4), ui.dp(10), ui.dp(4));
            attachSmallTap(del, Haptics.HEAVY);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastStageDeleteAt < 300L) return;
                    lastStageDeleteAt = now;
                    stages.remove(idx);
                    save();
                    buildStages();
                }
            });
            row.addView(del);

            attachCardTap(row, Haptics.LIGHT);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editStage(idx);
                }
            });

            stageRow.addView(row, ui.lp(-1, ui.dp(52), 0, 6));
        }
    }

    private void fillStageColorRow(final LinearLayout row, final int[] colors) {
        row.removeAllViews();
        for (int pos = 0; pos < 4; pos++) {
            final int li = LAMP_DISPLAY_ORDER[pos];
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(Gravity.CENTER);
            final TextView dot = ui.lampDot(pos, colors[li], false, isLampOff(li));
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPicker(new ColorPicker(MainActivity.this, colors[li], isLampOff(li),
                            new ColorPicker.OnPick() {
                        @Override
                        public void onPick(int c) {
                            colors[li] = c;
                            fillStageColorRow(row, colors);
                        }
                    }, new ColorPicker.OnOff() {
                        @Override
                        public void onOff() {
                            toggleLamp(li);
                            fillStageColorRow(row, colors);
                        }
                    }));
                }
            });
            wrap.addView(dot, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
            wrap.addView(ui.text(Lang.tr("灯 ") + (pos + 1), 10f, Ui.FAINT));
            row.addView(wrap, new LinearLayout.LayoutParams(0, ui.dp(58), 1f));
        }
    }

    private void editStage(int index) {
        final Stage st = stages.get(index);
        final int[] kind = {st.kind};
        final int[] presetPick = {st.kind == STAGE_PRESET ? idxOf(st.value) : 0};
        final int[] officialPick = {st.kind == STAGE_OFFICIAL ? st.value : 0};
        final boolean[] timingOn = {st.kind == STAGE_OFFICIAL || st.timingOn};
        final boolean[] presetTimingOn = {st.kind == STAGE_PRESET && st.timingOn};
        final int[] pickedColors = st.colors.clone();
        final int[] lampMs = new int[4];
        final boolean[] lampChanged = new boolean[4];
        for (int lamp = 0; lamp < 4; lamp++) {
            lampMs[lamp] = st.timing[lamp][0];
        }
        final int[] duration = {Math.max(500, Math.min(30000, st.ms))};
        final boolean[] updatingEffect = {false};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(4));

        box.addView(ui.title(Lang.tr("第 ") + (index + 1) + Lang.tr(" 段"), 17f, Ui.TEXT));

        LinearLayout kindRow = new LinearLayout(this);
        kindRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView presetChip = ui.chip(Lang.tr("预设灯效"), false);
        final TextView officialChip = ui.chip(Lang.tr("官方灯效"), false);
        presetChip.setTextSize(12.5f);
        officialChip.setTextSize(12.5f);
        LinearLayout.LayoutParams kp1 = new LinearLayout.LayoutParams(0, ui.dp(38), 1f);
        kp1.rightMargin = ui.dp(5);
        kindRow.addView(presetChip, kp1);
        LinearLayout.LayoutParams kp2 = new LinearLayout.LayoutParams(0, ui.dp(38), 1f);
        kp2.leftMargin = ui.dp(5);
        kindRow.addView(officialChip, kp2);
        box.addView(kindRow, ui.lp(-1, -2, 8, 0));

        final TextView modeLab = ui.text("", 13f, Ui.SUB);
        box.addView(modeLab, ui.lp(-1, -2, 10, 0));
        final SeekBar effectBar = ui.slider(0, 0, Lang.tr("阶段效果"));
        box.addView(effectBar, ui.lp(-1, -2, 2, 0));

        box.addView(ui.text(Lang.tr("四颗灯的颜色"), 12f, Ui.SUB), ui.lp(-1, -2, 14, 0));
        final TextView colorHelp = ui.text(Lang.tr("每颗灯都可以单独改颜色，点一下对应的圆点。"),
                10.5f, Ui.FAINT);
        box.addView(colorHelp, ui.lp(-1, -2, 3, 0));
        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        fillStageColorRow(colorRow, pickedColors);
        box.addView(colorRow, ui.lp(-1, -2, 4, 0));

        box.addView(ui.text(Lang.tr("每颗灯的快慢"), 12f, Ui.SUB), ui.lp(-1, -2, 14, 0));
        final TextView timingToggle = ui.chip(Lang.tr("每颗灯的快慢：自动"), false);
        timingToggle.setTextSize(12f);
        box.addView(timingToggle, ui.lp(-1, ui.dp(36), 2, 0));
        final TextView timingHelp = ui.text(
                Lang.tr("往右调大：变化更慢；往左调小：变化更快。")
                        + Lang.tr("四颗灯设成不一样，看起来会前后错开，像流动或拖尾。"),
                10.5f, Ui.FAINT);
        timingHelp.setLineSpacing(0, 1.1f);
        box.addView(timingHelp, ui.lp(-1, -2, 2, 0));

        final SeekBar[] timingBars = new SeekBar[4];
        final TextView[] timingVals = new TextView[4];
        for (int lamp = 0; lamp < 4; lamp++) {
            final int li = lamp;
            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = ui.text(Lang.tr("灯 ") + (lamp + 1), 12.5f, Ui.TEXT);
            label.setTypeface(Ui.MEDIUM);
            titleRow.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView value = ui.text(timingSeconds(lampMs[lamp]), 12f, Ui.PINK);
            titleRow.addView(value);
            box.addView(titleRow, ui.lp(-1, -2, 6, 0));

            SeekBar bar = ui.slider(199, StageCodec.timingMsToProgress(lampMs[lamp]),
                    Lang.tr("灯 ") + (lamp + 1) + Lang.tr(" 快慢"));
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override
                public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    int ms = StageCodec.timingSliderMs(progress);
                    lampMs[li] = ms;
                    lampChanged[li] = true;
                    value.setText(timingSeconds(ms));
                    setSliderState(s, timingSeconds(ms));
                    if (fromUser) tick();
                }
            });
            timingBars[lamp] = bar;
            timingVals[lamp] = value;
            box.addView(bar, ui.lp(-1, -2, 2, 0));
        }

        final TextView durLab = ui.text(
                Lang.tr("这一段亮多久：") + String.format(Lang.tr("%.1f 秒"), duration[0] / 1000f),
                12f, Ui.SUB);
        box.addView(durLab, ui.lp(-1, -2, 14, 0));
        SeekBar ds = ui.slider(29500, duration[0] - 500, Lang.tr("阶段时长"));
        ds.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                duration[0] = progress + 500;
                durLab.setText(Lang.tr("这一段亮多久：") + String.format(Lang.tr("%.1f 秒"), duration[0] / 1000f));
                setSliderState(s, String.format(Lang.tr("%.1f 秒"), duration[0] / 1000f));
                if (fromUser) tick();
            }
        });
        box.addView(ds, ui.lp(-1, -2, 2, 0));

        ScrollView sv = new ScrollView(this);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null);
        final AlertDialog d = b.create();
        trackDialog(d);
        d.show();
        attachDialogButtons(d);

        final Runnable updateEffectLabel = new Runnable() {
            @Override
            public void run() {
                int v = kind[0] == STAGE_PRESET ? EFF_MODE[presetPick[0]] : officialPick[0];
                modeLab.setText(Lang.tr("当前：") + stageEffectTitle(kind[0], v));
                String colorText = Lang.tr("每颗灯都可以单独改颜色，点一下对应的圆点。");
                String timeText = Lang.tr("往右调大：变化更慢；往左调小：变化更快。")
                        + Lang.tr("四颗灯设成不一样，看起来会前后错开，像流动或拖尾。");
                if (kind[0] == STAGE_OFFICIAL) {
                    int support = workModeTimingSupport(v);
                    if (support == 0) {
                        timeText = Lang.tr("这个灯效不看快慢，下面的滑块不会生效。");
                    } else if (support == 1) {
                        colorText = Lang.tr("这个灯效只用第一颗灯的颜色，后面三颗的颜色不生效。");
                        timeText = Lang.tr("往右调大：变化更慢；往左调小：变化更快。")
                                + Lang.tr("这个灯效只用第一颗灯的快慢，后面的滑块不会生效。");
                    }
                } else if (v == 0) {
                    timeText = Lang.tr("常亮不看快慢，下面的滑块不会生效。");
                } else if (v == 11) {
                    colorText = Lang.tr("关闭状态不显示颜色。");
                    timeText = Lang.tr("关闭状态不看快慢。");
                }
                colorHelp.setText(colorText);
                timingHelp.setText(timeText);
            }
        };

        final Runnable applyTimingState = new Runnable() {
            @Override
            public void run() {
                int v = kind[0] == STAGE_PRESET ? EFF_MODE[presetPick[0]] : officialPick[0];
                int support = stageTimingSupport(kind[0], v);
                boolean manual = timingOn[0];
                if (support == 0) {
                    timingToggle.setText(Lang.tr("每颗灯的快慢：不用调"));
                } else if (kind[0] == STAGE_OFFICIAL && support == 1) {
                    timingToggle.setText(Lang.tr("每颗灯的快慢：只用第一颗灯"));
                } else {
                    timingToggle.setText(manual ? Lang.tr("每颗灯的快慢：手动") : Lang.tr("每颗灯的快慢：自动"));
                }
                boolean toggleEnabled = kind[0] == STAGE_PRESET && support > 0;
                timingToggle.setEnabled(toggleEnabled);
                timingToggle.setAlpha(toggleEnabled ? 1f : 0.85f);
                for (int lamp = 0; lamp < 4; lamp++) {
                    boolean on = manual && (support == 4 || (support == 1 && lamp == 0));
                    SeekBar bar = timingBars[lamp];
                    if (bar != null) {
                        bar.setEnabled(on);
                        bar.setAlpha(on ? 1f : 0.4f);
                    }
                    if (timingVals[lamp] != null) {
                        timingVals[lamp].setAlpha(on ? 1f : 0.4f);
                    }
                }
            }
        };

        final Runnable applyKindState = new Runnable() {
            @Override
            public void run() {
                styleChip(presetChip, kind[0] == STAGE_PRESET);
                styleChip(officialChip, kind[0] == STAGE_OFFICIAL);
                updatingEffect[0] = true;
                if (kind[0] == STAGE_OFFICIAL) {
                    effectBar.setMax(WORK_MODE_USABLE_MAX);
                    officialPick[0] = Math.max(0, Math.min(WORK_MODE_USABLE_MAX, officialPick[0]));
                    effectBar.setProgress(officialPick[0]);
                    timingOn[0] = true;
                } else {
                    effectBar.setMax(EFF_MODE.length - 1);
                    effectBar.setProgress(presetPick[0]);
                    timingOn[0] = presetTimingOn[0];
                }
                updatingEffect[0] = false;
                updateEffectLabel.run();
                applyTimingState.run();
            }
        };

        presetChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (kind[0] == STAGE_PRESET) return;
                kind[0] = STAGE_PRESET;
                applyKindState.run();
            }
        });
        officialChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (kind[0] == STAGE_OFFICIAL) return;
                kind[0] = STAGE_OFFICIAL;
                applyKindState.run();
            }
        });
        effectBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (updatingEffect[0]) return;
                if (kind[0] == STAGE_PRESET) presetPick[0] = progress;
                else officialPick[0] = progress;
                updateEffectLabel.run();
                applyTimingState.run();
                if (fromUser) tick();
            }
        });
        timingToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (kind[0] != STAGE_PRESET) return;
                timingOn[0] = !timingOn[0];
                presetTimingOn[0] = timingOn[0];
                applyTimingState.run();
            }
        });
        attachTap(presetChip, Haptics.LIGHT);
        attachTap(officialChip, Haptics.LIGHT);
        attachTap(timingToggle, Haptics.LIGHT);
        applyKindState.run();

        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        st.kind = kind[0];
                        st.value = kind[0] == STAGE_PRESET
                                ? EFF_MODE[presetPick[0]] : officialPick[0];
                        st.ms = duration[0];
                        st.timingOn = kind[0] == STAGE_OFFICIAL || timingOn[0];
                        System.arraycopy(pickedColors, 0, st.colors, 0, 4);
                        for (int lamp = 0; lamp < 4; lamp++) {
                            if (lampChanged[lamp]) {
                                for (int j = 0; j < 4; j++) st.timing[lamp][j] = lampMs[lamp];
                                st.timing[lamp][4] = 0;
                            }
                        }
                        save();
                        buildStages();
                        d.dismiss();
                    }
                });
    }

    // ---------------- 试听 ----------------

    private void toggleTour() {
        long now = SystemClock.uptimeMillis();
        if (now - lastTourToggleAt < 400L) return;
        lastTourToggleAt = now;
        if (tourRunning) {
            stopTour();
            return;
        }
        if (availablePresetModes().isEmpty()) {
            Toast.makeText(this, Lang.tr("当前没有可试听的预设模块"), Toast.LENGTH_SHORT).show();
            return;
        }
        tourRunning = true;
        pauseStagesForManual();
        workModeOn = false;
        save();
        tourBtn.setText(Lang.tr("停止试听"));
        styleChip(tourBtn, true);
        tourStep(0);
    }

    private void stopTour() {
        if (tourNext != null) {
            uiThread.removeCallbacks(tourNext);
            tourNext = null;
        }
        if (!tourRunning) return;
        tourRunning = false;
        if (tourBtn != null) {
            tourBtn.setText(Lang.tr("试听全部效果"));
            styleChip(tourBtn, false);
        }
    }

    private List<Integer> availablePresetModes() {
        List<Integer> modes = new ArrayList<Integer>();
        for (int i = 0; i < moduleOrder.size(); i++) {
            int m = presetModeOf(moduleOrder.get(i));
            if (m >= 0) modes.add(m);
        }
        return modes;
    }

    /** 手动选效果或开始试听时，先暂停多段，避免界面选了但灯被多段盖住。 */
    private void pauseStagesForManual() {
        if (!stages.isEmpty() && stagesOn) {
            stagesOn = false;
            updateStageOnChip();
            Toast.makeText(this, Lang.tr("多段已暂停，点「多段 · 开」恢复"), Toast.LENGTH_SHORT).show();
        }
    }

    private void updateStageOnChip() {
        if (stageOnChip != null) stageOnChip.setText(stagesOn ? Lang.tr("多段 · 开") : Lang.tr("多段 · 关"));
    }

    private void styleChip(TextView t, boolean primary) {
        if (t == null) return;
        ui.styleChip(t, primary);
    }

    private void tourStep(final int n) {
        if (!tourRunning) return;
        List<Integer> modes = availablePresetModes();
        if (modes.isEmpty()) {
            stopTour();
            Toast.makeText(this, Lang.tr("当前没有可试听的预设模块"), Toast.LENGTH_SHORT).show();
            return;
        }
        mode = modes.get(n % modes.size());
        if (mode != 11) lastMode = mode;
        save();
        refreshState();
        if (tourNext != null) uiThread.removeCallbacks(tourNext);
        tourNext = new Runnable() {
            @Override
            public void run() {
                tourNext = null;
                tourStep(n + 1);
            }
        };
        uiThread.postDelayed(tourNext, 3500L);
    }

    // ---------------- 状态 ----------------

    private final Runnable statusTick = new Runnable() {
        @Override
        public void run() {
            updateStatusUi();
            refreshFooterGreeting();
            uiThread.postDelayed(this, 2000L);
        }
    };

    private String readStatusText(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[2048];
            int total = 0;
            while (total < b.length) {
                int n = in.read(b, total, b.length - total);
                if (n <= 0) break;
                total += n;
            }
            return total > 0 ? new String(b, 0, total) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 状态点：未连接灰；旧执行器/拦截异常/未生效为琥珀；新执行器健康且成功为绿。 */
    private void updateStatusUi() {
        if (chargeEditActive) return;
        updateSaveWarning();
        syncRootBusyUi();
        final ExecutorService exec = statusExec;
        if (exec == null || statusReading) return;
        statusReading = true;
        final int request = ++statusRequest;
        final File f = statusFile();
        final boolean installed = RootHook.hasInstalledExecutor(MainActivity.this);
        exec.execute(new Runnable() {
            @Override public void run() {
                boolean exists = f != null && f.exists();
                long mtime = f != null ? f.lastModified() : 0;
                long now = System.currentTimeMillis();
                boolean fresh = installed && exists && mtime > 0 && now - mtime >= 0 && now - mtime < 8000;
                String text = fresh ? readStatusText(f) : null;
                final boolean freshFinal = fresh;
                final String textFinal = text;
                uiThread.post(new Runnable() {
                    @Override public void run() {
                        statusReading = false;
                        if (isFinishing() || isDestroyed()) return;
                        if (request != statusRequest) return;
                        applyStatusUi(freshFinal, textFinal);
                    }
                });
            }
        });
    }

    private void applyStatusUi(boolean fresh, String s) {
        if (chargeEditActive) return;
        statusSnapshotValid = true;
        statusSnapshotFresh = fresh;
        statusSnapshotRaw = s;
        // 状态 JSON 的宽松读取在 HaloStatus（纯 Java，有单测）；这里只保留显示语义。
        HaloStatus st = HaloStatus.parse(fresh ? s : null);
        boolean attached = st.attached == 1;
        boolean live = fresh && HaloStatus.looksLikeStatus(s) && (!st.hasAttach || attached);
        boolean interceptOk = st.hasIntercept && st.interceptOk == 1;
        boolean verified = live && st.hasAttach && attached && interceptOk;
        boolean applied = verified && (!st.hasApply || st.applyOk == 1);
        int color = !live ? Ui.OFFLINE
                : (!verified ? Ui.WARN : (applied ? Ui.GREEN : Ui.WARN));
        setDotColor(color);
        String base = HaloStatus.statusLabel(live, st.hasAttach, st.hasIntercept, interceptOk, applied);
        if (statusText != null) {
            int textColor = !live ? Ui.FAINT
                    : (!verified ? Ui.WARN : (applied ? Ui.GREEN : Ui.WARN));
            if (statusText.getCurrentTextColor() != textColor) {
                statusText.setTextColor(textColor);
            }
            setStatusLine(base, live, st);
        }
        updateVersionInfoUi(st, live);
        refreshConnectLabels();
        if (connectRow != null) {
            int target = live ? View.GONE : View.VISIBLE;
            if (connectRow.getVisibility() != target) {
                if (connectRow.isAttachedToWindow() && connectRow.getParent() instanceof ViewGroup) {
                    TransitionManager.beginDelayedTransition(
                            (ViewGroup) connectRow.getParent(),
                            new AutoTransition().setDuration(180));
                }
                connectRow.setVisibility(target);
            }
        }
    }

    /**
     * 主状态行：基础文案保持原语义；仅当已连接、且运行版本缺失或与内置版本不一致时，
     * 追加一行更小更淡的“执行器可更新”。不弹窗，不改状态点/文字颜色。
     */
    private void setStatusLine(String base, boolean live, HaloStatus st) {
        String running = st == null ? null : st.hookVersion;
        String text = HaloStatus.statusText(base, live, running, builtinHookVersion);
        if (text == null) return;
        CharSequence old = statusText.getText();
        if (old != null && TextUtils.equals(old, text)) return;
        int nl = text == null ? -1 : text.indexOf('\n');
        if (nl < 0) {
            statusText.setText(text);
            return;
        }
        SpannableString span = new SpannableString(text);
        int start = nl + 1;
        span.setSpan(new ForegroundColorSpan(Ui.FAINT), start, span.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new RelativeSizeSpan(0.82f), start, span.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        statusText.setText(span);
    }

    /** 高级参数底部小字：App / 内置执行器 / 运行执行器 / 协议。 */
    private void updateVersionInfoUi(HaloStatus st, boolean live) {
        if (versionInfoText == null) return;
        String running = live && st != null ? st.hookVersion : null;
        String proto = live && st != null ? st.proto : null;
        String text = HaloStatus.versionInfoText(
                appVersionLabel, builtinHookVersion, running, proto, live);
        CharSequence old = versionInfoText.getText();
        if (old == null || !text.contentEquals(old)) versionInfoText.setText(text);
    }

    private void setDotColor(int c) {
        if (statusDot == null) return;
        if (dotBg == null) {
            dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            statusDot.setBackground(dotBg);
        }
        if (lastDotColor == c) return;
        dotBg.setColor(c);
        lastDotColor = c;
    }

    private File statusFile() {
        if (statusFileCache == null) {
            File d = getExternalFilesDir(null);
            if (d != null) statusFileCache = new File(d, "halo_status.json");
        }
        return statusFileCache;
    }

    // ---------------- 数据 ----------------

    private int readInt(String k, int def) {
        try {
            Object value = loadedPrefs.get(k);
            return value instanceof Integer ? (Integer)value : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    private String readString(String k, String def) {
        try {
            Object raw = loadedPrefs.get(k);
            String v = raw instanceof String ? (String)raw : def;
            return v == null ? def : v;
        } catch (RuntimeException e) {
            return def;
        }
    }

    private Integer prefInt(String k) {
        Object raw = loadedPrefs.get(k);
        return raw instanceof Integer ? (Integer)raw : null;
    }

    private String prefString(String k) {
        Object raw = loadedPrefs.get(k);
        return raw instanceof String ? (String)raw : null;
    }

    private static List<Stage> copyStages(List<Stage> src) {
        List<Stage> out = new ArrayList<Stage>();
        if (src != null) for (Stage s : src) if (s != null) out.add(s.copy());
        return out;
    }

    /** 读一条充电灯效快照。字段不全会返回 null，执行器那边也会同样判无效。 */
    private ChargeEffect readChargeEffect(String prefix) {
        try {
            Integer mode = prefInt(prefix + "mode");
            if (mode == null) return null;
            mode = StageCodec.normalizePresetMode(mode);
            if (!StageCodec.isPresetModeValue(mode)) return null;
            ChargeEffect e = new ChargeEffect();
            e.mode = mode;
            for (int i = 0; i < 4; i++) {
                Integer c = prefInt(prefix + "p" + i);
                Integer b = prefInt(prefix + "b" + i);
                if (c == null || b == null || b < 1 || b > 100) return null;
                e.colors[i] = c;
                e.bright[i] = b;
            }
            Integer v = prefInt(prefix + "bright_all");
            if (v != null) {
                if (v < 1 || v > 100) return null;
                e.brightAll = v;
            }
            v = prefInt(prefix + "amp");
            if (v == null || v < 0 || v > 100) return null;
            e.amp = v;
            v = prefInt(prefix + "speed_ms");
            if (v == null || v < 0 || v > 60000) return null;
            e.periodMs = v;
            v = prefInt(prefix + "u18");
            if (v == null || v < 0 || v > 60000) return null;
            e.u18ms = v;
            v = prefInt(prefix + "lamp_off_mask");
            if (v == null || v < 0 || v > 15) return null;
            e.lampOffMask = v;
            v = prefInt(prefix + "work_mode_on");
            if (v == null || v < 0 || v > 1) return null;
            e.workModeOn = v == 1;
            v = prefInt(prefix + "work_mode");
            if (v == null || v < 0 || v > 10) return null;
            e.workMode = v;
            String wn = prefString(prefix + "work_mode_name");
            if (wn != null) {
                wn = wn.trim();
                if (wn.length() > 20) wn = wn.substring(0, 20);
                e.workModeName = wn;
            }
            StageCodec.fillDefaultTiming(e.workTiming);
            String ts = prefString(prefix + "work_timing");
            if (e.workModeOn && ts != null && ts.length() > 0) {
                int[][] wt = new int[4][5];
                if (StageCodec.parseWorkTiming(ts, wt)) {
                    e.workTiming = wt;
                    e.workTimingOn = true;
                }
            }
            v = prefInt(prefix + "stage_loop");
            if (v == null || v < 0 || v > 1) return null;
            e.stageLoop = v == 1;
            v = prefInt(prefix + "stage_on");
            if (v == null || v < 0 || v > 1) return null;
            e.stagesOn = v == 1;
            String s2 = prefString(prefix + "stages2");
            List<Stage> list = StageCodec.parseStages2(s2 == null ? "" : s2);
            if (list == null) return null;
            e.stages.addAll(list);
            return e;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private ChargeRule readChargeRule(int index) {
        String prefix = "c" + index + "_";
        Integer start = prefInt(prefix + "start");
        Integer end = prefInt(prefix + "end");
        if (start == null || end == null || start < 0 || end > 99 || start > end) return null;
        ChargeEffect e = readChargeEffect(prefix);
        if (e == null) return null;
        ChargeRule r = new ChargeRule();
        r.start = start;
        r.end = end;
        r.effect = e;
        return r;
    }

    private static void putChargeEffect(Map<String, Object> values, String prefix,
                                        ChargeEffect e) {
        values.put(prefix + "mode", e.mode);
        for (int i = 0; i < 4; i++) {
            values.put(prefix + "p" + i, e.colors[i]);
            values.put(prefix + "b" + i, e.bright[i]);
        }
        values.put(prefix + "bright_all", e.brightAll);
        values.put(prefix + "amp", e.amp);
        values.put(prefix + "speed_ms", e.periodMs);
        values.put(prefix + "u18", e.u18ms);
        values.put(prefix + "lamp_off_mask", e.lampOffMask);
        values.put(prefix + "work_mode_on", e.workModeOn ? 1 : 0);
        values.put(prefix + "work_mode", e.workMode);
        values.put(prefix + "work_mode_name",
                e.workModeOn && e.workModeName != null && e.workModeName.length() > 0
                        ? e.workModeName : null);
        values.put(prefix + "work_timing",
                e.workModeOn && e.workTimingOn ? StageCodec.formatWorkTiming(e.workTiming) : null);
        StringBuilder sb2 = new StringBuilder();
        for (int i = 0; i < e.stages.size(); i++) {
            if (i > 0) sb2.append(';');
            sb2.append(StageCodec.stage2String(e.stages.get(i)));
        }
        values.put(prefix + "stages2", sb2.toString());
        values.put(prefix + "stage_loop", e.stageLoop ? 1 : 0);
        values.put(prefix + "stage_on", e.stagesOn ? 1 : 0);
    }

    private ChargeEffect captureChargeEffect() {
        ChargeEffect e = new ChargeEffect();
        e.mode = mode;
        e.colors = cols.clone();
        e.bright = bright.clone();
        e.brightAll = brightAll;
        e.periodMs = periodMs;
        e.amp = amp;
        e.u18ms = u18ms;
        e.lampOffMask = lampOffMask;
        e.workModeOn = workModeOn;
        e.workMode = workMode;
        e.workModeName = workModeOn ? workModeNames[workMode] : "";
        e.workTimingOn = workModeOn && workTimingOn[workMode];
        StageCodec.fillDefaultTiming(e.workTiming);
        if (workModeOn) {
            for (int lamp = 0; lamp < 4; lamp++) {
                System.arraycopy(workTiming[workMode][lamp], 0, e.workTiming[lamp], 0, 5);
            }
        }
        e.stages = copyStages(stages);
        e.stageLoop = stageLoop;
        e.stagesOn = stagesOn;
        return e;
    }

    private void applyChargeEffectToUi(ChargeEffect e) {
        mode = e.mode;
        cols[0] = e.colors[0]; cols[1] = e.colors[1];
        cols[2] = e.colors[2]; cols[3] = e.colors[3];
        bright[0] = e.bright[0]; bright[1] = e.bright[1];
        bright[2] = e.bright[2]; bright[3] = e.bright[3];
        brightAll = e.brightAll;
        periodMs = e.periodMs;
        amp = e.amp;
        u18ms = e.u18ms;
        lampOffMask = e.lampOffMask;
        workModeOn = e.workModeOn;
        workMode = e.workMode;
        if (e.workModeOn) {
            if (e.workModeName != null && e.workModeName.length() > 0) {
                workModeNames[workMode] = e.workModeName;
            }
            int[][] wt = e.workTiming == null ? new int[4][5] : e.workTiming;
            for (int lamp = 0; lamp < 4; lamp++) {
                System.arraycopy(wt[lamp], 0, workTiming[workMode][lamp], 0, 5);
            }
            workTimingOn[workMode] = e.workTimingOn;
            String token = "w" + workMode;
            if (!moduleOrder.contains(token)) moduleOrder.add(token);
        }
        stages.clear();
        stages.addAll(copyStages(e.stages));
        stageLoop = e.stageLoop;
        stagesOn = e.stagesOn;
    }

    private ChargeEditBackup captureChargeEditBackup() {
        ChargeEditBackup b = new ChargeEditBackup();
        b.mode = mode;
        b.lastMode = lastMode;
        b.periodMs = periodMs;
        b.amp = amp;
        b.u18ms = u18ms;
        b.brightAll = brightAll;
        b.lampOffMask = lampOffMask;
        b.cols = cols.clone();
        b.bright = bright.clone();
        b.workModeOn = workModeOn;
        b.workMode = workMode;
        b.workTimingOn = workTimingOn.clone();
        b.workTiming = new int[11][4][5];
        for (int t = 0; t < 11; t++) {
            for (int lamp = 0; lamp < 4; lamp++) {
                System.arraycopy(workTiming[t][lamp], 0, b.workTiming[t][lamp], 0, 5);
            }
        }
        b.workModeNames = workModeNames.clone();
        b.moduleOrder = new ArrayList<String>(moduleOrder);
        b.stages = copyStages(stages);
        b.stageLoop = stageLoop;
        b.stagesOn = stagesOn;
        return b;
    }

    private void restoreChargeEditBackup(ChargeEditBackup b) {
        if (b == null) return;
        mode = b.mode;
        lastMode = b.lastMode;
        periodMs = b.periodMs;
        amp = b.amp;
        u18ms = b.u18ms;
        brightAll = b.brightAll;
        lampOffMask = b.lampOffMask;
        System.arraycopy(b.cols, 0, cols, 0, 4);
        System.arraycopy(b.bright, 0, bright, 0, 4);
        workModeOn = b.workModeOn;
        workMode = b.workMode;
        System.arraycopy(b.workTimingOn, 0, workTimingOn, 0, 11);
        for (int t = 0; t < 11; t++) {
            for (int lamp = 0; lamp < 4; lamp++) {
                System.arraycopy(b.workTiming[t][lamp], 0, workTiming[t][lamp], 0, 5);
            }
        }
        System.arraycopy(b.workModeNames, 0, workModeNames, 0, 11);
        moduleOrder.clear();
        moduleOrder.addAll(b.moduleOrder);
        stages.clear();
        stages.addAll(copyStages(b.stages));
        stageLoop = b.stageLoop;
        stagesOn = b.stagesOn;
    }

    private void sortChargeRules() {
        Collections.sort(chargeRules, new Comparator<ChargeRule>() {
            @Override public int compare(ChargeRule a, ChargeRule b) {
                if (a.start != b.start) return a.start < b.start ? -1 : 1;
                if (a.end != b.end) return a.end < b.end ? -1 : 1;
                return 0;
            }
        });
    }

    private void load() {
        boolean migrated = false;
        initWorkTimingDefaults();
        int rawMode = readInt("mode", 0);
        int loadedMode = StageCodec.normalizePresetMode(rawMode);
        if (loadedMode != rawMode) migrated = true;
        mode = loadedMode;
        boolean ok = false;
        for (int m : EFF_MODE) if (m == mode) ok = true;
        if (!ok && StageCodec.isCustomMode(mode)) {
            ok = customFxOn[mode - StageCodec.CUSTOM_MODE_START];
        }
        if (!ok && StageCodec.isCustomPlusMode(mode)) {
            ok = customPlus[mode - StageCodec.CUSTOM_PLUS_START] != null;
        }
        if (!ok) {
            mode = 0;
            migrated = true;
        }
        int rawLast = readInt("last_mode", 0);
        int loadedLast = StageCodec.normalizePresetMode(rawLast);
        if (loadedLast != rawLast) migrated = true;
        if (loadedLast == 11) {
            lastMode = 0;
            migrated = true;
        } else {
            lastMode = loadedLast;
        }

        int loadedPeriod = readInt("speed_ms", 2000);
        periodMs = loadedPeriod;
        if (periodMs < 300) {
            periodMs = 2000;
            migrated = true;
        }
        if (periodMs > 10000) {
            periodMs = 10000;
            migrated = true;
        }

        int loadedAmp = readInt("amp", 100);
        amp = Math.max(0, Math.min(100, loadedAmp));
        if (amp != loadedAmp) migrated = true;
        int loadedBright = readInt("bright", 100);
        brightAll = Math.max(1, Math.min(100, loadedBright));
        if (brightAll != loadedBright) migrated = true;
        int loadedU18 = readInt("u18", 0);
        u18ms = Math.max(0, Math.min(3000, loadedU18));
        if (u18ms != loadedU18) migrated = true;
        int loadedLampOff = readInt("lamp_off_mask", 0);
        lampOffMask = loadedLampOff & 15;
        if (lampOffMask != loadedLampOff) migrated = true;

        workModeOn = readInt("work_mode_on", 0) != 0;
        int loadedWorkMode = readInt("work_mode", 0);
        workMode = Math.max(0, Math.min(10, loadedWorkMode));
        if (workMode != loadedWorkMode) migrated = true;
        if (!isEngineType(workMode)) {
            if (workMode == 2) workMode = 1;
            else if (workMode == 3) workMode = 4;
            else if (workMode == 5) workMode = 6;
            else {
                workModeOn = false;
                workMode = 0;
            }
            migrated = true;
        }
        int loadedExclusive = readInt("exclusive_mode", 0);
        exclusiveMode = loadedExclusive == 1;
        if (loadedExclusive != 0 && loadedExclusive != 1) migrated = true;
        for (int i = 0; i <= 10; i++) {
            String n = readString("work_mode_name_" + i, "");
            if (n == null) continue;
            String originalName = n;
            n = n.trim();
            if (n.length() > 20) n = n.substring(0, 20);
            if (n.length() > 0) workModeNames[i] = n;
            if (!n.equals(originalName)) migrated = true;
        }
        for (int m = 0; m < presetNames.length; m++) presetNames[m] = null;
        for (int m : EFF_MODE) {
            String n = readString("preset_name_" + m, "");
            if (n == null) continue;
            String originalName = n;
            n = n.trim();
            if (n.length() > 20) n = n.substring(0, 20);
            if (n.length() > 0) presetNames[m] = n;
            if (!n.equals(originalName)) migrated = true;
        }
        // 旧 p15（重复呼吸）换成 p1 时，若 p1 没有自定义名，沿用 p15 的别名。
        if (presetNames[1] == null) {
            String n = readString("preset_name_15", "");
            if (n != null) {
                n = n.trim();
                if (n.length() > 20) n = n.substring(0, 20);
                if (n.length() > 0) {
                    presetNames[1] = n;
                    migrated = true;
                }
            }
        }
        int[][] parsedTiming = new int[4][5];
        for (int i = 0; i <= 10; i++) {
            String ts = readString("work_timing_" + i, "");
            if (StageCodec.parseWorkTiming(ts, parsedTiming)) {
                for (int lamp = 0; lamp < 4; lamp++) {
                    System.arraycopy(parsedTiming[lamp], 0, workTiming[i][lamp], 0, 5);
                }
                workTimingOn[i] = true;
            } else if (ts != null && ts.length() > 0) {
                migrated = true;
            }
            if (workTimingOn[i] && !isEngineType(i)) {
                workTimingOn[i] = false;
                migrated = true;
            }
        }
        for (int slot = 0; slot < customFxOn.length; slot++) {
            String shapeStr = readString("custom_fx_" + slot, null);
            String name = readString("custom_fx_" + slot + "_name", "");
            int[][] shape = new int[4][5];
            if (shapeStr != null && parseCustomShape(shapeStr, shape)) {
                customFxOn[slot] = true;
                for (int i = 0; i < 4; i++) System.arraycopy(shape[i], 0, customFxShape[slot][i], 0, 5);
                if (name != null) {
                    name = name.trim();
                    if (name.length() > 20) name = name.substring(0, 20);
                    if (name.length() > 0) customFxNames[slot] = name;
                }
            } else {
                customFxOn[slot] = false;
                customFxNames[slot] = null;
                if (shapeStr != null && shapeStr.length() > 0) migrated = true;
            }
        }
        for (int slot = 0; slot < customPlus.length; slot++) {
            String raw = readString("custom_plus_" + slot, null);
            String name = readString("custom_plus_" + slot + "_name", "");
            if (raw != null) {
                UltraCodec.Fx fx = new UltraCodec.Fx();
                if (UltraCodec.parse(raw, fx)) {
                    // Old Ultra types 2/3/5 are aliases of the same four engines.
                    if (fx.type == 2) fx.type = 1;
                    else if (fx.type == 3) fx.type = 4;
                    else if (fx.type == 5) fx.type = 6;
                    else if (!isEngineType(fx.type)) fx.type = 0;
                    customPlus[slot] = fx;
                    if (name != null) {
                        name = name.trim();
                        if (name.length() > 20) name = name.substring(0, 20);
                        if (name.length() > 0) customPlusNames[slot] = name;
                    }
                } else {
                    customPlus[slot] = null;
                    customPlusNames[slot] = null;
                    if (raw.length() > 0) migrated = true;
                }
            } else {
                customPlus[slot] = null;
                customPlusNames[slot] = null;
            }
        }
        if (loadModuleOrder()) migrated = true;
        if (workModeOn && (!isWorkModeUsable(workMode) || !workTimingOn[workMode])) {
            workModeOn = false;
            migrated = true;
        }
        if (mode != 11 && !isPresetAvailable(mode)) {
            int fb = firstAvailablePreset();
            mode = fb >= 0 ? fb : (workModeOn ? 0 : 11);
            migrated = true;
        }
        if (repairLastMode()) migrated = true;

        for (int i = 0; i < 4; i++) {
            int color = readInt("p" + i, cols[i]);
            if (color != cols[i]) {
                cols[i] = color;
                migrated = true;
            }
            int b = readInt("b" + i, brightAll);
            int nb = Math.max(1, Math.min(100, b));
            if (nb != b) migrated = true;
            bright[i] = nb;
        }

        int loadedLoop = readInt("stage_loop", 1);
        int loadedStagesOn = readInt("stage_on", 1);
        stageLoop = loadedLoop != 0;
        stagesOn = loadedStagesOn != 0;
        if (loadedLoop != 0 && loadedLoop != 1) migrated = true;
        if (loadedStagesOn != 0 && loadedStagesOn != 1) migrated = true;

        stages.clear();
        boolean loadedV2 = false;
        String s2 = null;
        try {
            s2 = readString("stages2", null);
        } catch (RuntimeException ignored) {
        }
        if (s2 != null) {
            List<Stage> parsed = StageCodec.parseStages2(s2);
            if (parsed != null) {
                stages.addAll(parsed);
                loadedV2 = true;
            } else if (s2.length() > 0) {
                migrated = true;
            }
        }
        if (!loadedV2) {
            // 旧执行器/旧版 App 仍读 stages；解析与校验在 StageCodec（纯 Java，有单测）。
            stages.addAll(StageCodec.parseLegacyStages(readString("stages", "")));
        }
        for (int i = stages.size() - 1; i >= 0; i--) {
            Stage s = stages.get(i);
            if (s.kind == STAGE_OFFICIAL && !isWorkModeUsable(s.value)) {
                stages.remove(i);
                migrated = true;
            }
        }

        chargeRules.clear();
        chargeFull = null;
        int chargeOn = readInt("charge_enabled", 0);
        if (chargeOn == 1) chargeEnabled = true;
        else {
            chargeEnabled = false;
            if (chargeOn != 0) migrated = true;
        }
        int chargeCount = readInt("charge_count", 0);
        if (chargeCount < 0 || chargeCount > MAX_CHARGE_RULES) {
            chargeCount = Math.max(0, Math.min(MAX_CHARGE_RULES, chargeCount));
            migrated = true;
        }
        for (int i = 0; i < chargeCount; i++) {
            ChargeRule r = readChargeRule(i);
            if (r != null) chargeRules.add(r);
            else if (prefInt("c" + i + "_start") != null || prefInt("c" + i + "_mode") != null) {
                migrated = true;
            }
        }
        int fullFlag = readInt("charge_full", 0);
        if (fullFlag != 0 && fullFlag != 1) migrated = true;
        if (fullFlag == 1) {
            ChargeEffect full = readChargeEffect("cf_");
            if (full != null) chargeFull = full;
            else migrated = true;
        }
        sortChargeRules();
        for (int i = 1; i < chargeRules.size();) {
            if (chargeRules.get(i - 1).end >= chargeRules.get(i).start) {
                chargeRules.remove(i);
                migrated = true;
            } else {
                i++;
            }
        }
        if (readInt("charge_defaults_version", 0) < CHARGE_DEFAULTS_VERSION) {
            // 充电功能第一版先把官方 5 档放进列表，用户可以再改/删/加。
            fillOfficialChargeDefaults();
            migrated = true;
        }
        if (chargeEnabled && chargeRules.isEmpty() && chargeFull == null) {
            chargeEnabled = false;
            migrated = true;
        }
        autoOffAt = sp.getLong("auto_off_at", 0);
        autoOffSeconds = Math.max(60, Math.min(7200, sp.getInt("auto_off_seconds", 1800)));
        if (migrated) save();
    }

    private final Runnable saveTask = new Runnable() {
        @Override
        public void run() {
            doSave();
        }
    };

    private void save() {
        if (chargeEditActive) return;
        savePending = true;
        uiThread.removeCallbacks(saveTask);
        uiThread.postDelayed(saveTask, 250L);
    }

    private void flushSave() {
        if (chargeEditActive) return;
        if (!savePending) return;
        uiThread.removeCallbacks(saveTask);
        doSave();
    }

    /** 启动前保存失败时，用户点重试条：重新落盘并继续启动，而不是只保存。 */
    private void retrySaveNow() {
        if (RootOps.isBusy()) {
            Toast.makeText(this, Lang.tr("正在处理，请稍候"), Toast.LENGTH_SHORT).show();
            return;
        }
        boolean resumeStart = retryStartAfterSave;
        retryStartAfterSave = false;
        if (resumeStart) {
            if (!reallyStartHook()) retryStartAfterSave = true;
        } else {
            save();
            flushSave();
        }
    }

    private void doSave() {
        persist();
    }

    private void updateSaveWarning() {
        if (retrySave == null) return;
        int target = PreferenceWriter.hasUnsavedChanges() ? View.VISIBLE : View.GONE;
        if (retrySave.getVisibility() != target) retrySave.setVisibility(target);
    }

    private void persist() {
        savePending = false;
        final Context app = getApplicationContext();
        normalizeBaseMode();
        final Map<String, Object> values = new HashMap<String, Object>();
        values.put("mode", mode);
        values.put("last_mode", lastMode);
        values.put("speed_ms", periodMs);
        values.put("t1", periodMs);
        values.put("t3", periodMs);
        values.put("amp", amp);
        values.put("bright", brightAll);
        values.put("u18", u18ms);
        values.put("lamp_off_mask", lampOffMask);
        values.put("work_mode_on", workModeOn ? 1 : 0);
        values.put("work_mode", workMode);
        values.put("exclusive_mode", exclusiveMode ? 1 : 0);
        values.put(KEY_PRESET_LIBRARY_VERSION, PRESET_LIBRARY_VERSION);
        for (int i = 0; i <= 10; i++) {
            values.put("work_mode_name_" + i, workModeName(i));
            values.put("work_timing_" + i, workTimingOn[i] ? formatWorkTiming(i) : null);
        }
        for (int m : EFF_MODE) values.put("preset_name_" + m, presetNames[m]);
        for (int slot = 0; slot < customFxOn.length; slot++) {
            values.put("custom_fx_" + slot,
                    customFxOn[slot] ? formatCustomShape(customFxShape[slot]) : null);
            values.put("custom_fx_" + slot + "_name",
                    customFxOn[slot] && customFxNames[slot] != null && customFxNames[slot].length() > 0
                            ? customFxNames[slot] : null);
        }
        for (int slot = 0; slot < customPlus.length; slot++) {
            UltraCodec.Fx fx = customPlus[slot];
            values.put("custom_plus_" + slot, fx != null ? UltraCodec.format(fx) : null);
            values.put("custom_plus_" + slot + "_name",
                    fx != null && customPlusNames[slot] != null
                            && customPlusNames[slot].length() > 0 ? customPlusNames[slot] : null);
        }
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < moduleOrder.size(); i++) {
            if (i > 0) order.append(',');
            order.append(moduleOrder.get(i));
        }
        values.put("module_order", order.toString());
        for (int i = 0; i < 4; i++) {
            values.put("p" + i, cols[i]);
            values.put("b" + i, bright[i]);
        }

        StringBuilder sb = new StringBuilder();
        StringBuilder sb2 = new StringBuilder();
        boolean firstLegacy = true;
        for (int i = 0; i < stages.size(); i++) {
            Stage st = stages.get(i);
            // 旧 stages 只能表达预设段；官方灯效段只写 stages2，避免旧执行器按错误预设播放。
            if (st.kind == STAGE_PRESET) {
                if (!firstLegacy) sb.append(';');
                sb.append(StageCodec.stageLegacyString(st, cols[0]));
                firstLegacy = false;
            }
            if (i > 0) sb2.append(';');
            sb2.append(StageCodec.stage2String(st));
        }
        values.put("stages", sb.toString());
        values.put("stages2", sb2.toString());
        values.put("stage_loop", stageLoop ? 1 : 0);
        values.put("stage_on", stagesOn ? 1 : 0);
        values.put("auto_off_at", autoOffAt);
        values.put("auto_off_seconds", autoOffSeconds);
        sortChargeRules();
        values.put("charge_enabled", chargeEnabled ? 1 : 0);
        values.put("charge_defaults_version", CHARGE_DEFAULTS_VERSION);
        values.put("charge_count", chargeRules.size());
        for (int i = 0; i < chargeRules.size(); i++) {
            ChargeRule r = chargeRules.get(i);
            String prefix = "c" + i + "_";
            values.put(prefix + "start", r.start);
            values.put(prefix + "end", r.end);
            putChargeEffect(values, prefix, r.effect);
        }
        values.put("charge_full", chargeFull == null ? 0 : 1);
        if (chargeFull != null) putChargeEffect(values, "cf_", chargeFull);
        loadedPrefs = values;
        PreferenceWriter.save(sp, values, new PreferenceWriter.Completion() {
            @Override public void done(boolean ok, boolean current) {
                if (!current) return;
                if (!isDestroyed()) updateSaveWarning();
                if (!ok) {
                    Toast.makeText(app,
                            Lang.tr("保存失败，灯光可能仍用旧设置；请检查存储空间后重新操作"), Toast.LENGTH_LONG).show();
                }
                if (startPendingAfterSave) {
                    startPendingAfterSave = false;
                    if (ok) {
                        retryStartAfterSave = false;
                        RootOps.launchStart(app);
                    } else {
                        retryStartAfterSave = true;
                        RootOps.cancel();
                        if (!isDestroyed()) {
                            syncRootBusyUi();
                            updateStatusUi();
                        }
                    }
                } else {
                    // 后续普通保存成功说明用户已放弃这次重试启动，不再保留旧意图。
                    if (ok) retryStartAfterSave = false;
                    if (!isDestroyed()) syncRootBusyUi();
                }
            }
        });
    }

    private void refreshConnectLabels() {
        boolean installed = RootHook.hasInstalledExecutor(this);
        if (connectTitle != null) {
            setTextIfChanged(connectTitle, installed ? Lang.tr("执行器未连接") : Lang.tr("执行器未安装"));
        }
        if (connectHint != null) {
            setTextIfChanged(connectHint, installed ? Lang.tr("请先在 root 管理器里允许本应用")
                    : Lang.tr("首次使用需授权 root 后安装"));
        }
    }

    private void syncRootBusyUi() {
        boolean busy = RootOps.isBusy();
        boolean stopping = RootOps.isStopping();
        refreshConnectLabels();
        if (connectBtn != null) {
            String label = busy ? (stopping ? Lang.tr("停止中…") : Lang.tr("启动中…"))
                    : (RootHook.hasInstalledExecutor(this) ? Lang.tr("一键启动") : Lang.tr("安装执行器"));
            setTextIfChanged(connectBtn, label);
            setEnabledAlpha(connectBtn, !busy);
        }
        if (stopBtn != null) {
            setTextIfChanged(stopBtn, busy
                    ? (stopping ? Lang.tr("停止中…") : Lang.tr("处理中…")) : Lang.tr("停止执行器（归还系统控制）"));
            setEnabledAlpha(stopBtn, !busy);
        }
        if (removeExecBtn != null) {
            setTextIfChanged(removeExecBtn, busy ? Lang.tr("处理中…")
                    : Lang.tr("移除执行器（恢复系统灯光）"));
            setEnabledAlpha(removeExecBtn, !busy);
        }
    }

    private void setEnabledAlpha(TextView v, boolean enabled) {
        if (v.isEnabled() != enabled) v.setEnabled(enabled);
        // 入场动画自己控制 alpha；这里硬改会把按钮提前点亮（第一帧只露半边按钮）。
        if (entranceRunning) return;
        float alpha = enabled ? 1f : 0.55f;
        if (v.getAlpha() != alpha) v.setAlpha(alpha);
    }

    private void syncHealthPackUi() {
        if (packBtn == null) return;
        packBtn.setEnabled(!healthReportGenerating);
        packBtn.setAlpha(healthReportGenerating ? 0.55f : 1f);
        packBtn.setText(healthReportGenerating ? Lang.tr("正在生成…") : Lang.tr("生成本地体检包"));
    }

    private void syncPeriodControls() {
        syncingPeriod = true;
        try {
            if (speedSlider != null) speedSlider.setProgress(periodMs - 300);
            String speed = speedLabel();
            setSliderState(speedSlider, speed);
        } finally { syncingPeriod = false; }
    }

    // ---------------- 刷新 ----------------

    /** 只刷新状态相关控件，不重建任何列表/卡片；用于效果、开关、试听等常规交互。 */
    private void refreshState() {
        applyPreviewState();
        if (power != null && power.isChecked() != (mode != 11)) {
            power.setChecked(mode != 11);
        }
        setTextIfChanged(previewCap, capText());
        refreshEffects();
        String speed = speedLabel();
        setTextIfChanged(speedVal, speed);
        setSliderState(speedSlider, speed);
        String brightness = brightAll + "%";
        setTextIfChanged(brightVal, brightness);
        setSliderState(brightSlider, brightness);
        updateStageOnChip();
        refreshModeUi();
        refreshChargeUi();
        refreshTimerUi();
    }

    private void refreshFooterGreeting() {
        String text = FooterGreeting.text();
        if (controlGreeting != null) controlGreeting.setText(text);
        if (toolsGreeting != null) toolsGreeting.setText(text);
    }

    private static void setTextIfChanged(TextView v, CharSequence text) {
        if (v == null || text == null) return;
        CharSequence old = v.getText();
        if (old != null && TextUtils.equals(old, text)) return;
        v.setText(text);
    }

    private static void setSliderState(View v, CharSequence text) {
        if (v != null && Build.VERSION.SDK_INT >= 30) v.setStateDescription(text);
    }

    private void applyPreviewState() {
        if (preview == null) return;
        int slot = mode - StageCodec.CUSTOM_MODE_START;
        preview.setCustomShape(StageCodec.isCustomMode(mode) && slot >= 0
                && slot < customFxOn.length && customFxOn[slot] ? customFxShape[slot] : null);
        if (StageCodec.isCustomPlusMode(mode)) {
            int ps = mode - StageCodec.CUSTOM_PLUS_START;
            UltraCodec.Fx fx = ps >= 0 && ps < customPlus.length ? customPlus[ps] : null;
            if (fx == null) {
                preview.setRawPattern(null, null, 0);
                preview.setState(cols, bright, 11, periodMs, lampOffMask);
            } else {
                preview.setRawPattern(fx.tl, fx.ul, fx.type);
                int cycle = 0;
                for (int i = 0; i < 4; i++) {
                    int sum = fx.tl[i][0] + fx.tl[i][1] + fx.tl[i][2] + fx.tl[i][3];
                    if (sum + fx.ul[i] > cycle) cycle = sum + fx.ul[i];
                }
                if (cycle < 300) cycle = 300;
                preview.setState(fx.colors, fx.bright, mode, cycle, fx.offMask);
            }
            return;
        }
        preview.setRawPattern(null, null, 0);
        preview.setState(cols, bright, mode, periodMs, lampOffMask);
    }

    /** 取色只影响预览和四颗灯，不需要重建效果网格和多段。 */
    private void refreshColorState() {
        applyPreviewState();
        refreshLamps();
    }

    private String capText() {
        if (mode == 11) return Lang.tr("已关闭 · 光环熄灭");
        if (workModeOn) {
            if (!isWorkModeUsable(workMode)) return Lang.tr("这个灯效当前调不了");
            int support = workModeTimingSupport(workMode);
            if (support == 0) return Lang.tr("官方 ") + workModeLabel() + Lang.tr(" · 不看快慢（预览沿用原模式）");
            if (support == 1) return Lang.tr("官方 ") + workModeLabel() + Lang.tr(" · 只用第一颗灯（预览沿用原模式）");
            if (workTimingOn[workMode]) {
                return workModeLabel() + Lang.tr(" · 已手动调四颗灯的快慢（预览沿用原模式）");
            }
            return Lang.tr("官方 ") + workModeLabel() + Lang.tr(" · 预览沿用原模式");
        }
        return presetName(mode) + Lang.tr(" · ") + speedText();
    }

    private String speedText() {
        if (mode == 11) return Lang.tr("已关闭");
        if (workModeOn) {
            int support = workModeTimingSupport(workMode);
            if (support == 0) return Lang.tr("不看快慢");
            if (support == 1) return Lang.tr("只用第一颗灯");
            if (workTimingOn[workMode]) return Lang.tr("已手动调四颗灯的快慢");
        }
        if (mode == 3) return Lang.tr("脉冲 0.9 秒");
        if (mode == 4) return Lang.tr("闪烁 0.5 秒");
        if (mode == 0) return Lang.tr("恒亮");
        if (mode == 5 || mode == 6) return Lang.tr("一圈 ") + fmtSec(periodMs);
        return Lang.tr("一轮 ") + fmtSec(periodMs);
    }

    private String fmtSec(int ms) {
        return String.format(Lang.tr("%.1f 秒"), ms / 1000f);
    }

    private String speedLabel() {
        if (mode == 11) return Lang.tr("已关闭");
        if (workModeOn) {
            int support = workModeTimingSupport(workMode);
            if (support == 0) return Lang.tr("不看快慢");
            if (support == 1) return Lang.tr("只用第一颗灯");
            if (workTimingOn[workMode]) return Lang.tr("已手动调四颗灯的快慢");
        }
        if (mode == 3) return Lang.tr("0.9 秒（定速）");
        if (mode == 4) return Lang.tr("0.5 秒（定速）");
        if (mode == 0) return Lang.tr("恒亮");
        if (mode == 5 || mode == 6) return Lang.tr("一圈 ") + fmtSec(periodMs);
        return Lang.tr("一轮 ") + fmtSec(periodMs);
    }

    private int idxOf(int m) {
        for (int i = 0; i < EFF_MODE.length; i++) {
            if (EFF_MODE[i] == m) return i;
        }
        return 0;
    }

    // ---------------- 便捷 SeekBar ----------------

    /** 进入充电灯效编辑器前的普通灯效现场，取消/保存后原样恢复。 */
    private static final class ChargeEditBackup {
        int mode;
        int lastMode;
        int periodMs;
        int amp;
        int u18ms;
        int brightAll;
        int lampOffMask;
        int[] cols;
        int[] bright;
        boolean workModeOn;
        int workMode;
        boolean[] workTimingOn;
        int[][][] workTiming;
        String[] workModeNames;
        List<String> moduleOrder;
        List<Stage> stages;
        boolean stageLoop;
        boolean stagesOn;
    }

    /** 记录卡片子项入场前的不透明度/位移，提前结束开场时恢复，不覆盖业务状态。 */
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

    /** 欠阻尼弹簧曲线：起始轻盈、末尾带一点回弹，再稳稳停住。 */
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

        @Override
        public float getInterpolation(float input) {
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
        @Override
        public void onStartTrackingTouch(SeekBar s) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar s) {
        }
    }
}
