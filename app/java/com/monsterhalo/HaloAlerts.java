package com.monsterhalo;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.List;

/** Binder 路线的通知/来电提醒：用当前 Binder 样式播放一小段灯效。 */
final class HaloAlerts {
    static final long ALERT_MS = 6000L;
    private static final String PREFS = "halo_alerts";
    private static final String K_NOTIFY = "notify_enabled";
    private static final String K_CALL = "call_enabled";
    private static final long THROTTLE_MS = 6000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final BinderBridge DIRECT = new BinderBridge();
    private static int directId = Integer.MIN_VALUE;
    private static long lastFire;

    private static final Runnable STOP_DIRECT = new Runnable() {
        @Override public void run() {
            if (directId != Integer.MIN_VALUE) {
                DIRECT.stopById(directId);
                directId = Integer.MIN_VALUE;
            }
        }
    };

    private HaloAlerts() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isNotifyEnabled(Context c) {
        return prefs(c).getBoolean(K_NOTIFY, false);
    }

    static boolean isCallEnabled(Context c) {
        return prefs(c).getBoolean(K_CALL, false);
    }

    static void setNotifyEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_NOTIFY, on).apply();
    }

    static void setCallEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_CALL, on).apply();
    }

    static boolean notificationAccessGranted(Context c) {
        try {
            String flat = Settings.Secure.getString(
                    c.getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(c.getPackageName() + "/");
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean hasCallPermissions(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(Manifest.permission.READ_CALL_LOG)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean throttle() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastFire < THROTTLE_MS) return false;
        lastFire = now;
        return true;
    }

    /** 用当前 Binder 样式生成一个 6 秒的有限灯效。 */
    static String buildAlertJson(Context c) {
        SharedPreferences sp = c.getApplicationContext()
                .getSharedPreferences(BinderService.PREFS, Context.MODE_PRIVATE);
        int style = BinderService.loadStyle(sp);
        int bright = BinderEffect.clamp(sp.getInt(BinderService.K_BRIGHT, 100), 1, 100);
        int speed = BinderEffect.clamp(sp.getInt(BinderService.K_SPEED, 2000), 100, 3000);
        int count = BinderEffect.clamp(sp.getInt(BinderService.K_COUNT, 8), 1, 50);
        int[] colors = BinderService.loadColors(sp);
        String spec;
        String name = BinderService.styleName(sp, style);
        BinderEffect effect;
        if (style >= BinderPresets.NAMES.length) {
            int slot = style - BinderPresets.NAMES.length;
            spec = sp.getString("custom_style_" + slot + "_spec", "");
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (segs.isEmpty()) return null;
            effect = BinderCustom.build(name, segs);
        } else {
            spec = BinderPresets.isReplacedStyle(style)
                    ? "" : sp.getString("builtin_style_" + style + "_spec", "");
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (!segs.isEmpty()) {
                effect = BinderCustom.build(name, segs);
            } else {
                effect = BinderPresets.create(style, colors, bright, speed, count);
            }
        }
        if (effect.segs.isEmpty()) return null;
        BinderEffect.Seg seg = effect.segs.get(0);
        int period = Math.max(50, seg.periodMs);
        int alertCount = Math.max(1, (int) Math.ceil(ALERT_MS / (double) period));
        return BinderEffect.jsonFor(seg, effect.name, 0, -1, alertCount);
    }

    static void fire(Context c, String source) {
        AlertConfig cfg = AlertConfig.load(c);
        fireEffect(c, cfg.notify);
    }

    static void fireEffect(Context c, AlertConfig.Effect effect) {
        if (effect == null) return;
        if (RootAlert.fire(c, effect)) return;
        fire(c, AlertConfig.buildJson(effect), AlertConfig.durationMs(effect));
    }

    static void fire(Context c, String json, long ms) {
        if (json == null) return;
        if (BinderService.tryStartAlert(c, json, ms)) return;
        if (!DIRECT.connect()) return;
        int id = DIRECT.startLight(c.getPackageName(), json);
        if (id <= 0) return;
        int old = directId;
        directId = id;
        if (old != Integer.MIN_VALUE) DIRECT.stopById(old);
        MAIN.removeCallbacks(STOP_DIRECT);
        MAIN.postDelayed(STOP_DIRECT, Math.max(500L, ms));
    }
}
