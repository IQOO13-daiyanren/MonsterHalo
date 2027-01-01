package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * 免 root 灯光的前台服务。
 *
 * 官方 startLightJson 只接受单次灯效，早期原型在 Activity 里用 Handler
 * 逐段续播；这里把同一套续播搬进前台 Service，App 退到后台后灯效仍然保持。
 * 多段/持续循环都由 App 逐段续播；repeat=-1 在该 Binder 上不能单独保证长亮。
 */
public class BinderService extends Service {

    static final String PREFS = "binder_halo";
    static final String K_STYLE = "style";
    static final String K_STYLE_VERSION = "style_version";
    static final int STYLE_VERSION = 4;
    static final String K_BRIGHT = "bright";
    static final String K_SPEED = "speed_ms";
    static final String K_COUNT = "count";
    static final String K_FOREVER = "loop_forever";
    static final String K_AUTO_OFF_AT = "auto_off_at";
    static final String K_AUTO_OFF_SECONDS = "auto_off_seconds";
    static final String K_ACTIVE = "active";
    static final String K_COLOR_PREFIX = "color";
    static final String K_NOTIF_ASKED = "notif_asked";
    static final String K_PENDING_STOP = "pending_stop";
    static final String K_STYLE_LAYOUT_VERSION = "style_layout_version";
    static final int STYLE_LAYOUT_VERSION = 7;

    static final String ACTION_APPLY = "com.monsterhalo.action.BINDER_APPLY";
    static final String ACTION_STOP = "com.monsterhalo.action.BINDER_STOP";
    static final String ACTION_FORCE_RELEASE = "com.monsterhalo.action.BINDER_FORCE_RELEASE";
    static final String ACTION_REFRESH_LANG = "com.monsterhalo.action.BINDER_REFRESH_LANG";
    static final String ACTION_ALERT = "com.monsterhalo.action.BINDER_ALERT";
    static final String ACTION_STATE = "com.monsterhalo.action.BINDER_STATE";
    static final String EXTRA_ACTIVE = "active";
    static final String EXTRA_ERROR = "error";
    private static final String EXTRA_NOTIFICATION_STOP = "notification_stop";
    private static final String EXTRA_ALERT_JSON = "alert_json";
    private static final String EXTRA_ALERT_MS = "alert_ms";

    private static final String CHANNEL_ID = "halo_binder";
    private static final int NOTIF_ID = 0x4A10;
    private static final long RENEW_GAP_MS = 80L;
    private static final String TAG = "BinderService";
    private static final String FORCE_OFF_JSON =
            "{\"sceneId\":0,\"repeat\":0,\"combineName\":\"off\",\"effects\":[{\"type\":\"strobe\","
                    + "\"lightName\":\"off\",\"brightness\":1,\"periodTime\":100,\"count\":1,"
                    + "\"totalTime\":100,\"isCountPriority\":true,\"firstLightColor\":\"000000\","
                    + "\"secondLightColor\":\"000000\",\"thirdLightColor\":\"000000\","
                    + "\"fourthLightColor\":\"000000\"}]}";

    private static volatile boolean running;
    private static volatile String lastError = "";
    private static volatile boolean fgStartPending;
    static final int[] DEFAULT_COLORS = {
            0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BinderBridge bridge = new BinderBridge();
    private BinderEffect effect;
    private boolean forever = true;
    private int showIndex;
    private int generation;
    private int currentId = Integer.MIN_VALUE;
    private boolean foregrounded;
    private boolean announced;
    private Runnable advance;
    private PowerManager.WakeLock wakeLock;
    private int lastStartId = -1;
    private int stopRetries;
    private boolean stopErrorSent;
    private boolean alertActive;
    private int alertId = Integer.MIN_VALUE;
    private BinderEffect savedEffect;
    private int savedIndex;
    private boolean savedRunning;
    private Runnable alertEnd;

    private final Runnable autoOffCheck = new Runnable() {
        @Override public void run() {
            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            long at = sp.getLong(K_AUTO_OFF_AT, 0);
            if (at <= 0) return;
            long now = System.currentTimeMillis();
            if (now < at) {
                handler.postDelayed(this, Math.min(Math.max(50L, at - now), 500L));
                return;
            }
            sp.edit().putLong(K_AUTO_OFF_AT, 0).putBoolean(K_ACTIVE, false).apply();
            shutdown(true);
        }
    };

    private final Runnable stopRetry = new Runnable() {
        @Override public void run() {
            // 用户在清理失败后重新开启时，旧的熄灭重试不能反过来把新灯灭掉。
            if (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false)) return;
            if (!stopShowInternal(true)) {
                if (!BinderStopPolicy.retryAllowed(++stopRetries)) {
                    fail(Lang.tr("熄灭失败，请重新打开 App 重试"));
                    return;
                }
                if (!stopErrorSent) {
                    broadcastState(false, Lang.tr("熄灭失败，正在重试"));
                    stopErrorSent = true;
                }
                handler.postDelayed(this, 500L);
                return;
            }
            finishShutdown();
        }
    };

    static boolean isRunning() {
        return running;
    }

    static boolean hasPendingStop(Context c) {
        return c != null && c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(K_PENDING_STOP, false);
    }

    /** 语言切换后刷新正在运行的前台通知；没有运行时不拉起服务。 */
    static void refreshLanguage(Context c) {
        if (c == null || !running) return;
        try {
            c.startService(new Intent(c, BinderService.class).setAction(ACTION_REFRESH_LANG));
        } catch (Throwable ignored) {
        }
    }

    static String lastError() {
        return lastError;
    }

    static boolean requestApply(Context c) {
        if (c == null) return false;
        try {
            Intent i = new Intent(c, BinderService.class).setAction(ACTION_APPLY);
            if (running) {
                // 服务已经在前台，后续调参直接发普通 startService，避免每次都重新走 FGS 启动校验。
                c.startService(i);
            } else if (Build.VERSION.SDK_INT >= 26) {
                fgStartPending = true;
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
            return true;
        } catch (Throwable t) {
            fgStartPending = false;
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    static void requestStop(Context c) {
        if (c == null) return;
        Intent i = new Intent(c, BinderService.class).setAction(ACTION_STOP);
        try {
            // 不用 stopService：服务可能刚被 startForegroundService 拉起、还没执行
            // startForeground，直接 stopService 会触发系统的 FGS 启动超时异常。
            // 统一送 ACTION_STOP，让服务按顺序把 APPLY 处理完（含 startForeground）再停。
            c.startService(i);
        } catch (Throwable t) {
            c.stopService(i);
        }
    }

    /** 强制停止：连提醒和 :halo 直接点亮的灯也要清掉。 */
    static boolean forceRelease(Context c) {
        if (c == null) return false;
        c.getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putBoolean(K_ACTIVE, false).commit();
        try {
            Intent i = new Intent(c, BinderService.class).setAction(ACTION_FORCE_RELEASE);
            if (running) c.startService(i);
            else if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    /** 切换回 Root 前用：停掉灯，同时把“免 root 正在运行”的历史状态清掉。 */
    static void stopForRouteSwitch(Context c) {
        if (c == null) return;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(K_ACTIVE, false).apply();
        requestStop(c);
    }

    static int[] loadColors(SharedPreferences sp) {
        int[] c = new int[4];
        for (int i = 0; i < 4; i++) c[i] = sp.getInt(K_COLOR_PREFIX + i, DEFAULT_COLORS[i]);
        return c;
    }

    /** 28.1 内置模板最后收敛为 7 基础 + 21 新模板；旧自定义槽位统一搬到末尾。 */
    static void ensureStyleLayout(SharedPreferences sp) {
        if (sp == null) return;
        if (sp.getInt(K_STYLE_LAYOUT_VERSION, 1) >= STYLE_LAYOUT_VERSION) return;
        SharedPreferences.Editor ed = sp.edit();
        final int layout = sp.getInt(K_STYLE_LAYOUT_VERSION, 1);
        final boolean layout24 = layout == 5;
        final boolean layout31 = layout == 6;
        final int oldBuiltins = layout31 ? 31 : layout24 ? 24
                : (layout >= 4 ? 52 : (layout >= 3 ? 48 : (layout >= 2 ? 36 : 17)));
        final int newBuiltins = BinderPresets.NAMES.length;
        final int styleVersion = sp.getInt(K_STYLE_VERSION,
                sp.contains(K_STYLE) ? 1 : STYLE_VERSION);
        int current = sp.getInt(K_STYLE, -1);
        if (current >= oldBuiltins && current < oldBuiltins + BinderCustom.MAX_TEMPLATES) {
            int slot = current - oldBuiltins;
            if (sp.contains("custom_style_" + slot + "_spec")) {
                ed.putInt(K_STYLE, newBuiltins + slot);
            } else {
                ed.putInt(K_STYLE, 0);
            }
        } else if (current >= 0) {
            if (layout31) {
                ed.putInt(K_STYLE, current < BinderPresets.NEW_START
                        ? current : mapNewLayoutStyle(current, true));
            } else if (layout24 && current < 24) {
                ed.putInt(K_STYLE, mapNewLayoutStyle(current, false));
            } else {
                ed.putInt(K_STYLE, BinderPresets.migrateStyle(current, styleVersion));
            }
        }
        String rawOrder = sp.getString("style_order", "");
        if (rawOrder != null && rawOrder.length() > 0) {
            List<Integer> order = new ArrayList<Integer>();
            for (String part : rawOrder.split(",")) {
                try {
                    int idx = Integer.parseInt(part.trim());
                    int mapped = -1;
                    if (idx >= oldBuiltins && idx < oldBuiltins + BinderCustom.MAX_TEMPLATES) {
                        int slot = idx - oldBuiltins;
                        if (!sp.contains("custom_style_" + slot + "_spec")) continue;
                        mapped = newBuiltins + slot;
                    } else if (idx >= 0) {
                        if (layout31) {
                            mapped = idx < BinderPresets.NEW_START
                                    ? idx : mapNewLayoutStyle(idx, true);
                        } else if (layout24 && idx < 24) {
                            mapped = mapNewLayoutStyle(idx, false);
                        } else {
                            mapped = BinderPresets.migrateStyle(idx, styleVersion);
                        }
                    }
                    if (mapped >= 0 && mapped < newBuiltins
                            && !order.contains(Integer.valueOf(mapped))) {
                        order.add(Integer.valueOf(mapped));
                    }
                } catch (Exception ignored) {
                }
            }
            for (int i = 0; i < newBuiltins; i++) {
                if (!order.contains(Integer.valueOf(i))) order.add(Integer.valueOf(i));
            }
            for (int slot = 0; slot < BinderCustom.MAX_TEMPLATES; slot++) {
                if (sp.contains("custom_style_" + slot + "_spec")) {
                    int idx = newBuiltins + slot;
                    if (!order.contains(Integer.valueOf(idx))) order.add(Integer.valueOf(idx));
                }
            }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < order.size(); i++) {
                if (i > 0) out.append(',');
                out.append(order.get(i));
            }
            ed.putString("style_order", out.toString());
        }
        // 旧装饰模板的覆盖参数不再适用于新模板；基础 0-6 和自定义槽位保留。
        for (int i = BinderPresets.NEW_START; i < 52; i++) {
            ed.remove("builtin_style_" + i + "_spec");
            ed.remove("builtin_style_" + i + "_name");
        }
        ed.putInt(K_STYLE_VERSION, STYLE_VERSION);
        ed.putInt(K_STYLE_LAYOUT_VERSION, STYLE_LAYOUT_VERSION).apply();
    }

    /** 旧 24 模板布局到新 21 个新模板的映射；删除的交替样式落到“星澜”。 */
    private static int mapNewLayoutStyle(int oldStyle, boolean baseIncluded) {
        int oldNew = baseIncluded ? oldStyle - BinderPresets.NEW_START : oldStyle;
        int next;
        if (oldNew <= 10) next = oldNew + 2;
        else if (oldNew <= 15) next = 2;
        else next = oldNew - 3;
        return BinderPresets.NEW_START + next;
    }

    /** 读取光效编号；支持内置 NAMES.length 项和自定义模板槽位（内置数量 + slot）。 */
    static int loadStyle(SharedPreferences sp) {
        ensureStyleLayout(sp);
        int version = sp.getInt(K_STYLE_VERSION,
                sp.contains(K_STYLE) ? 1 : STYLE_VERSION);
        int raw = sp.getInt(K_STYLE, 0);
        if (version < STYLE_VERSION) {
            int migrated = BinderPresets.migrateStyle(raw, version);
            sp.edit()
                    .putInt(K_STYLE, migrated)
                    .putInt(K_STYLE_VERSION, STYLE_VERSION)
                    .apply();
            return migrated;
        }
        if (raw < 0) raw = 0;
        if (BinderPresets.isKplStyle(raw) || BinderPresets.isMultiStyle(raw)) return raw;
        if (raw < BinderPresets.NAMES.length) return BinderPresets.clampStyle(raw);
        int slot = raw - BinderPresets.NAMES.length;
        if (slot >= 0 && slot < BinderCustom.MAX_TEMPLATES
                && sp.contains("custom_style_" + slot + "_spec")) {
            return raw;
        }
        return 0;
    }

    static String styleName(SharedPreferences sp, int style) {
        if (BinderPresets.isKplStyle(style)) return BinderPresets.kplName(style);
        if (BinderPresets.isMultiStyle(style)) return BinderPresets.MULTI_NAME;
        if (style >= 0 && style < BinderPresets.NAMES.length) {
            if (BinderPresets.isReplacedStyle(style)) return Lang.tr(BinderPresets.NAMES[style]);
            String n = sp.getString("builtin_style_" + style + "_name", "");
            if (n != null && n.length() > 0) return n;
            return Lang.tr(BinderPresets.NAMES[style]);
        }
        int slot = style - BinderPresets.NAMES.length;
        String n = sp.getString("custom_style_" + slot + "_name", "");
        if (n == null || n.length() == 0) n = Lang.tr("自制 ") + (slot + 1);
        return n;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        LangPrefs.init(this);
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        Log.i("MonsterHalo", "BinderService.onStart action=" + (intent == null ? "null" : intent.getAction()) + " active=" + getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false) + " running=" + running + " startId=" + startId);
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        Log.i("MonsterHalo", "BinderService.beginFromPrefs active=" + sp.getBoolean(K_ACTIVE, false));
        if (intent == null) {
            fgStartPending = false;
            // 被系统以 START_STICKY 重启时，服务上一世是前台服务，重启后要先立刻
            // 重新 startForeground，不能先读 prefs 再决定，否则会撞 FGS 超时。
            if (!ensureForeground()) {
                fail(Lang.tr("无法恢复前台服务：") + lastError());
                return START_NOT_STICKY;
            }
            if (sp.getBoolean(K_ACTIVE, false)) {
                beginFromPrefs();
                return START_STICKY;
            }
            shutdown(false);
            return START_NOT_STICKY;
        }

        String action = intent.getAction();
        if (fgStartPending) {
            fgStartPending = false;
            if (!ensureForeground()) {
                fail(Lang.tr("无法启动前台服务：") + lastError());
                return START_NOT_STICKY;
            }
        }
        if (ACTION_STOP.equals(action)) {
            // 即便进程刚被系统拉起、旧 fgStartPending 已丢失，也在停止前先完成
            // startForeground，避免 Android 12+ 的 FGS 启动超时异常。
            if (!foregrounded && !ensureForeground()) {
                fail(Lang.tr("无法恢复前台服务：") + lastError());
                return START_NOT_STICKY;
            }
            if (intent.getBooleanExtra(EXTRA_NOTIFICATION_STOP, false)) {
                sp.edit().putBoolean(K_ACTIVE, false).apply();
            }
            // 防止已经过期的 STOP 覆盖用户刚刚写下的“开启”：以落盘的最新状态为准。
            if (sp.getBoolean(K_ACTIVE, false)) {
                if (!foregrounded && !ensureForeground()) {
                    fail(Lang.tr("无法恢复前台服务：") + lastError());
                    return START_NOT_STICKY;
                }
                beginFromPrefs();
                return START_STICKY;
            }
            shutdown(false);
            return START_NOT_STICKY;
        }
        if (ACTION_FORCE_RELEASE.equals(action)) {
            if (!foregrounded && !ensureForeground()) {
                fail(Lang.tr("无法恢复前台服务：") + lastError());
                return START_NOT_STICKY;
            }
            forceReleaseInternal();
            return START_NOT_STICKY;
        }
        if (ACTION_REFRESH_LANG.equals(action)) {
            if (!running) {
                stopSelf();
                return START_NOT_STICKY;
            }
            createChannel();
            updateNotification();
            return START_STICKY;
        }
        if (ACTION_ALERT.equals(action)) {
            if (!foregrounded && !ensureForeground()) {
                fail(Lang.tr("无法显示提醒：") + lastError());
                return START_NOT_STICKY;
            }
            String alertJson = intent.getStringExtra(EXTRA_ALERT_JSON);
            if (alertJson == null || alertJson.length() == 0) {
                alertJson = HaloAlerts.buildAlertJson(this);
            }
            if (alertJson != null && alertJson.length() > 0) {
                showAlert(alertJson, intent.getLongExtra(EXTRA_ALERT_MS, HaloAlerts.ALERT_MS));
            } else if (!running && !alertActive) {
                stopSelf();
                return START_NOT_STICKY;
            }
            return START_STICKY;
        }
        if (!ACTION_APPLY.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!foregrounded && !ensureForeground()) {
            fail(Lang.tr("无法启动前台服务：") + lastError());
            return START_NOT_STICKY;
        }
        if (!sp.getBoolean(K_ACTIVE, false)) {
            shutdown(false);
            return START_NOT_STICKY;
        }

        beginFromPrefs();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.i("MonsterHalo", "BinderService.onDestroy active=" + getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false));
        // 系统回收服务 ≠ 用户关灯。期望状态仍为开启时不要主动 clean，
        // 否则会把系统正在显示的最后一帧灭掉；START_STICKY 重启后会按 active 恢复续播。
        boolean stillWanted = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(K_ACTIVE, false);
        if (!stillWanted) stopShowInternal(false);
        handler.removeCallbacksAndMessages(null);
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
        }
        fgStartPending = false;
        releaseCpuLock();
        running = false;
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Log.i("MonsterHalo", "BinderService.onTaskRemoved active=" + getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false));
        // 任务被划掉时如果用户期望状态本来就是关，补一次清理；开启状态保留前台灯效。
        if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false)) {
            shutdown(false);
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void beginFromPrefs() {
        KplService.release(getApplicationContext());
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        handler.removeCallbacks(stopRetry);
        stopRetries = 0;
        stopErrorSent = false;
        int style = loadStyle(sp);
        int bright = BinderEffect.clamp(sp.getInt(K_BRIGHT, 100), 1, 100);
        int speed = BinderEffect.clamp(sp.getInt(K_SPEED, 2000), 100, 3000);
        int count = BinderEffect.clamp(sp.getInt(K_COUNT, 8), 1, 50);
        forever = sp.getBoolean(K_FOREVER, true);
        int[] colors = loadColors(sp);

        if (!bridge.connect()) {
            fail(Lang.tr("找不到系统灯光服务 vivo_light_service（这台设备可能不支持）"));
            return;
        }
        BinderEffect e;
        if (BinderPresets.isMultiStyle(style)) {
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(sp.getString("multi_stage_spec", ""));
            if (segs.isEmpty()) {
                fail(Lang.tr("多段编排为空或已损坏"));
                return;
            }
            forever = sp.getBoolean("multi_loop", true);
            e = BinderCustom.build(BinderPresets.MULTI_NAME, segs);
        } else if (style >= BinderPresets.NAMES.length) {
            int slot = style - BinderPresets.NAMES.length;
            String spec = sp.getString("custom_style_" + slot + "_spec", "");
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (segs.isEmpty()) {
                fail(Lang.tr("自制光效模板为空或已损坏"));
                return;
            }
            e = BinderCustom.build(styleName(sp, style), segs);
        } else {
            String spec = BinderPresets.isReplacedStyle(style) ? ""
                    : sp.getString("builtin_style_" + style + "_spec", "");
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (!segs.isEmpty()) {
                e = BinderCustom.build(styleName(sp, style), segs);
            } else {
                e = BinderPresets.create(style, colors, bright, speed, count);
            }
        }
        if (e.segs.isEmpty()) {
            fail(Lang.tr("没有可播放的灯效"));
            return;
        }

        // 进入这条路线或重新下发时清掉可能残留的旧 record；这是用户主动要求点灯。
        stopShowInternal(true);
        effect = e;
        showIndex = 0;
        announced = false;
        // startLight 成功一次才算真正接管成功；失败时不能留下“运行中”的假象。
        running = true;
        lastError = "";
        acquireCpuLock();
        startNextSegment(generation);
        scheduleAutoOff();
        updateNotification();
    }

    private void scheduleAutoOff() {
        handler.removeCallbacks(autoOffCheck);
        long at = getSharedPreferences(PREFS, MODE_PRIVATE).getLong(K_AUTO_OFF_AT, 0);
        if (at <= 0) return;
        long now = System.currentTimeMillis();
        if (now < at) handler.postDelayed(autoOffCheck, Math.min(Math.max(50L, at - now), 500L));
        else handler.post(autoOffCheck);
    }

    private void startNextSegment(final int token) {
        if (!running || token != generation || effect == null || effect.segs.isEmpty()) return;
        BinderEffect.Seg seg = effect.segs.get(showIndex % effect.segs.size());
        int oldId = currentId;
        int newId = bridge.startLight(getPackageName(),
                BinderEffect.jsonFor(seg, effect.name, BinderPolicy.repeat(forever),
                        BinderPolicy.totalTimeOverride(forever),
                        BinderPolicy.countOverride(forever)));
        if (newId <= 0) {
            String detail = bridge.lastError();
            fail(Lang.tr("灯效启动失败：系统返回 ") + newId
                    + (detail.length() == 0 ? Lang.tr("（JSON 或系统版本不兼容）") : Lang.tr("（") + detail + Lang.tr("）")));
            return;
        }
        currentId = newId;
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putBoolean(K_PENDING_STOP, true).apply();
        if (oldId != Integer.MIN_VALUE && oldId != newId) bridge.stopById(oldId);
        if (!announced) {
            announced = true;
            broadcastState(true, "");
            updateNotification();
        }
        if (BinderPolicy.systemLoopsSingle(forever, effect.segs.size())) {
            advance = null;
            return;
        }
        final Runnable next = new Runnable() {
            @Override public void run() {
                if (!running || token != generation) return;
                if (BinderPolicy.finishAfterSegment(forever, showIndex, effect.segs.size())) {
                    shutdown(true);
                    return;
                }
                showIndex = (showIndex + 1) % effect.segs.size();
                startNextSegment(token);
            }
        };
        advance = next;
        long delay = BinderPolicy.nextDelay(forever, seg.durationMs(), RENEW_GAP_MS);
        handler.postDelayed(next, delay);
    }

    private boolean stopShowInternal(boolean force) {
        Log.i("MonsterHalo", "BinderService.stopShow force=" + force + " running=" + running + " effect=" + (effect != null) + " current=" + currentId + " active=" + getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false), new Throwable("stopShow caller"));
        int alertToStop = alertId;
        if (alertEnd != null) {
            handler.removeCallbacks(alertEnd);
            alertEnd = null;
        }
        alertActive = false;
        alertId = Integer.MIN_VALUE;
        savedEffect = null;
        savedRunning = false;
        savedIndex = 0;
        boolean owned = force || running || effect != null || currentId != Integer.MIN_VALUE
                || alertToStop != Integer.MIN_VALUE;
        generation++;
        if (advance != null) {
            handler.removeCallbacks(advance);
            advance = null;
        }
        running = false;
        boolean cleaned = true;
        if (owned && (bridge.isConnected() || bridge.connect())) {
            if (alertToStop != Integer.MIN_VALUE) bridge.stopById(alertToStop);
            if (currentId != Integer.MIN_VALUE) bridge.stopById(currentId);
            boolean stoppedAll = bridge.stopAll();
            int offId = forceOff();
            // stopAll 与黑帧都必须成功；只成功一个时保留状态继续重试。
            cleaned = BinderStopPolicy.cleaned(stoppedAll, offId > 0);
        } else if (owned) {
            cleaned = false;
        }
        if (!cleaned) {
            return false;
        }
        handler.removeCallbacks(stopRetry);
        currentId = Integer.MIN_VALUE;
        effect = null;
        showIndex = 0;
        announced = false;
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putBoolean(K_PENDING_STOP, false).apply();
        releaseCpuLock();
        return true;
    }

    /** 只释放我们的灯效记录；不发送黑帧，不杀系统官方灯效。 */
    private void forceReleaseInternal() {
        generation++;
        if (advance != null) {
            handler.removeCallbacks(advance);
            advance = null;
        }
        handler.removeCallbacks(stopRetry);
        int alertToStop = alertId;
        if (alertEnd != null) {
            handler.removeCallbacks(alertEnd);
            alertEnd = null;
        }
        alertActive = false;
        alertId = Integer.MIN_VALUE;
        savedEffect = null;
        savedRunning = false;
        savedIndex = 0;
        boolean released = true;
        int idToStop = alertToStop != Integer.MIN_VALUE ? alertToStop : currentId;
        if (!bridge.isConnected() && !bridge.connect()) {
            released = false;
        } else {
            if (idToStop != Integer.MIN_VALUE) bridge.stopById(idToStop);
            // 提醒可能由 :halo 直接点亮，本进程没有记录；强制停止一律清到底。
            if (!bridge.stopAll()) released = false;
        }
        SharedPreferences sh = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (released) {
            currentId = Integer.MIN_VALUE;
            effect = null;
            showIndex = 0;
            announced = false;
            sh.edit().putBoolean(K_PENDING_STOP, false).apply();
            running = false;
            releaseCpuLock();
            broadcastState(false, "");
            if (foregrounded) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                foregrounded = false;
            }
            stopSelf();
        } else {
            // 不能假装交还成功；保留记录并让下次打开补清理。
            running = false;
            sh.edit().putBoolean(K_PENDING_STOP, true).apply();
            lastError = Lang.tr("交还系统失败，灯光可能还在");
            broadcastState(false, lastError);
            releaseCpuLock();
            if (foregrounded) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                foregrounded = false;
            }
            stopSelf();
        }
    }

    /** 仅在已经开始点灯时调用：临时播放提醒，结束后恢复用户原来的灯效。 */
    static boolean requestAlert(Context c, String json, long ms) {
        if (c == null || json == null || json.length() == 0 || !running) return false;
        if (!c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(K_ACTIVE, false)) return false;
        try {
            Intent i = new Intent(c, BinderService.class)
                    .setAction(ACTION_ALERT)
                    .putExtra(EXTRA_ALERT_JSON, json)
                    .putExtra(EXTRA_ALERT_MS, ms);
            c.startService(i);
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    /** 来自独立提醒进程：服务在跑就交给它，没跑则在允许时拉起前台服务临时播放。 */
    static boolean tryStartAlert(Context c, String json, long ms) {
        if (c == null || json == null || json.length() == 0) return false;
        try {
            Intent i = new Intent(c, BinderService.class)
                    .setAction(ACTION_ALERT)
                    .putExtra(EXTRA_ALERT_JSON, json)
                    .putExtra(EXTRA_ALERT_MS, ms);
            c.startForegroundService(i);
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        }
    }

    private void showAlert(final String json, final long ms) {
        if (json == null || json.length() == 0) return;
        if (!bridge.isConnected() && !bridge.connect()) return;
        if (alertEnd != null) {
            handler.removeCallbacks(alertEnd);
            alertEnd = null;
        }
        if (alertActive) {
            if (alertId != Integer.MIN_VALUE) bridge.stopById(alertId);
            alertId = Integer.MIN_VALUE;
            alertActive = false;
        } else {
            savedEffect = effect;
            savedIndex = showIndex;
            savedRunning = running;
            if (advance != null) {
                handler.removeCallbacks(advance);
                advance = null;
            }
            generation++;
            if (currentId != Integer.MIN_VALUE) bridge.stopById(currentId);
            currentId = Integer.MIN_VALUE;
            running = false;
            effect = null;
            showIndex = 0;
        }
        int id = bridge.startLight(getPackageName(), json);
        if (id <= 0) {
            restoreAfterAlert();
            return;
        }
        alertId = id;
        alertActive = true;
        acquireCpuLock();
        alertEnd = new Runnable() {
            @Override public void run() {
                alertEnd = null;
                if (alertId != Integer.MIN_VALUE) {
                    bridge.stopById(alertId);
                    alertId = Integer.MIN_VALUE;
                }
                alertActive = false;
                restoreAfterAlert();
            }
        };
        handler.postDelayed(alertEnd, Math.max(1000L, ms));
    }

    private void restoreAfterAlert() {
        BinderEffect saved = savedEffect;
        int idx = savedIndex;
        boolean wasRunning = savedRunning;
        savedEffect = null;
        savedIndex = 0;
        savedRunning = false;
        if (alertEnd != null) {
            handler.removeCallbacks(alertEnd);
            alertEnd = null;
        }
        alertActive = false;
        if (alertId != Integer.MIN_VALUE) {
            bridge.stopById(alertId);
            alertId = Integer.MIN_VALUE;
        }
        if (wasRunning && saved != null && !saved.segs.isEmpty()) {
            effect = saved;
            showIndex = idx;
            running = true;
            generation++;
            currentId = Integer.MIN_VALUE;
            startNextSegment(generation);
            updateNotification();
        } else {
            running = false;
            releaseCpuLock();
            if (foregrounded) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                foregrounded = false;
            }
            stopSelf();
        }
    }

    private void finishShutdown() {
        handler.removeCallbacks(stopRetry);
        broadcastState(false, "");
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
        }
        if (lastStartId >= 0) stopSelf(lastStartId);
        else stopSelf();
    }

    private void shutdown(boolean markInactive) {
        Log.i("MonsterHalo", "BinderService.shutdown markInactive=" + markInactive);
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putLong(K_AUTO_OFF_AT, 0).apply();
        if (markInactive) {
            getSharedPreferences(PREFS, MODE_PRIVATE)
                    .edit().putBoolean(K_ACTIVE, false).apply();
        }
        if (!stopShowInternal(true)) {
            stopRetries = 1;
            if (!stopErrorSent) {
                broadcastState(false, Lang.tr("熄灭失败，正在重试"));
                stopErrorSent = true;
            }
            handler.removeCallbacks(stopRetry);
            handler.postDelayed(stopRetry, 500L);
            return;
        }
        finishShutdown();
    }

    /*
     * 旧的 stopShowInternal 尾部已并入上面的返回路径。
     */

    /**
     * 系统 stop 可能按上一帧效果淡出；先补一个全黑单帧，强制系统立即进入熄灭态。
     * 某些机型仍会保留极短过渡，但不再等上一条灯效的整段时间。
     */
    private int forceOff() {
        Log.i("MonsterHalo", "BinderService.forceOff");
        if (!bridge.isConnected() && !bridge.connect()) return Integer.MIN_VALUE;
        // 不立刻 stop 这个黑帧；让它作为最后一条灯效自然结束，避免旧灯效重新露出。
        return bridge.startLight(getPackageName(), FORCE_OFF_JSON);
    }

    private void fail(String message) {
        lastError = message == null ? Lang.tr("未知错误") : message;
        running = false;
        stopShowInternal(true);
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit().putBoolean(K_ACTIVE, false).apply();
        broadcastState(false, lastError);
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
        }
        stopSelf();
    }

    private void broadcastState(boolean active, String error) {
        Intent i = new Intent(ACTION_STATE).setPackage(getPackageName());
        i.putExtra(EXTRA_ACTIVE, active);
        if (error != null && error.length() > 0) i.putExtra(EXTRA_ERROR, error);
        sendBroadcast(i);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                Lang.tr("免 root 光环"), NotificationManager.IMPORTANCE_LOW);
        ch.setDescription(Lang.tr("免 root Binder 模式的后台灯效状态与熄灭按钮"));
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, BinderActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int imm = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) imm |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent openPi = PendingIntent.getActivity(this, 0x4A11, open, imm);

        Intent stop = new Intent(this, BinderService.class).setAction(ACTION_STOP)
                .putExtra(EXTRA_NOTIFICATION_STOP, true);
        PendingIntent stopPi = PendingIntent.getService(this, 0x4A12, stop, imm);

        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_halo)
                .setContentTitle(Lang.tr("Monster Halo · 免 root"))
                .setContentText(text)
                .setColor(0xFFFF3D8B)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(R.drawable.ic_stat_halo, Lang.tr("熄灭"), stopPi);
        return b.build();
    }

    private boolean ensureForeground() {
        if (foregrounded) return true;
        try {
            String text = Lang.tr("正在连接系统灯光服务…");
            Notification n = buildNotification(text);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            foregrounded = true;
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.w(TAG, "startForeground failed", t);
            return false;
        }
    }

    /** 保住 Handler 续播：设备 suspend 后不再丢延迟任务。只在灯效运行期间持有。 */
    private void acquireCpuLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) return;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null) return;
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                        "MonsterHalo:binder-light");
                wakeLock.setReferenceCounted(false);
            }
            wakeLock.acquire();
        } catch (Throwable t) {
            Log.w(TAG, "acquire wake lock failed", t);
        }
    }

    private void releaseCpuLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable t) {
            Log.w(TAG, "release wake lock failed", t);
        }
        wakeLock = null;
    }

    private void updateNotification() {
        if (!foregrounded) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        int style = loadStyle(sp);
        String text = styleName(sp, style) + Lang.tr(" · 后台控制中");
        try {
            nm.notify(NOTIF_ID, buildNotification(text));
        } catch (Throwable ignored) {
        }
    }
}
