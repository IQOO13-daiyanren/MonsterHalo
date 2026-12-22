package com.monsterhalo;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

/**
 * 触觉反馈：三档力度，轻 / 中 / 重。
 *
 * 档位不是拍脑袋定的——duration 和 amplitude 都分开：
 *   LIGHT   8ms / 80   选效果、点色环、点段
 *   MEDIUM 16ms / 140  开关、试听、加段、面板展开
 *   HEAVY  28ms / 230  删除、关闭
 *
 * 尊重系统的「触感反馈」总开关；没有振幅控制的马达（转子）
 * 退化为用时长区分，不会甩 255 一刀切。
 *
 * 为了不让点击/滑杆高频抖动时分外卡顿，Vibrator、VibrationEffect
 * 和系统开关都只初始化一次；设置开关变化通过 ContentObserver 热更新。
 */
public final class Haptics {

    public static final int LIGHT = 0;
    public static final int MEDIUM = 1;
    public static final int HEAVY = 2;

    private Haptics() {
    }

    private static volatile boolean initialized;
    private static boolean observerRegistered;
    private static volatile int enabled = 1;
    private static Vibrator vibrator;
    private static VibrationEffect[] effects;

    private static void ensureInit(Context c) {
        if (initialized) return;
        synchronized (Haptics.class) {
            if (initialized) return;
            Context appCtx = c.getApplicationContext();
            final Context app = appCtx == null ? c : appCtx;
            if (!observerRegistered) {
                try {
                    enabled = Settings.System.getInt(app.getContentResolver(),
                            Settings.System.HAPTIC_FEEDBACK_ENABLED, 1);
                } catch (Throwable ignored) {
                    enabled = 1;
                }
            }
            try {
                vibrator = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
            } catch (Throwable ignored) {
                vibrator = null;
            }
            try {
                if (vibrator != null && vibrator.hasVibrator()) {
                    int[] ms = {8, 16, 28};
                    int[] amps = {80, 140, 230};
                    boolean hasAmp = vibrator.hasAmplitudeControl();
                    effects = new VibrationEffect[3];
                    for (int i = 0; i < 3; i++) {
                        effects[i] = VibrationEffect.createOneShot(ms[i],
                                hasAmp ? amps[i] : 255);
                    }
                }
            } catch (Throwable ignored) {
                effects = null;
            }
            if (!observerRegistered) {
                try {
                    app.getContentResolver().registerContentObserver(
                            Settings.System.getUriFor(Settings.System.HAPTIC_FEEDBACK_ENABLED),
                            false,
                            new ContentObserver(new Handler(Looper.getMainLooper())) {
                                @Override
                                public void onChange(boolean selfChange) {
                                    try {
                                        enabled = Settings.System.getInt(
                                                app.getContentResolver(),
                                                Settings.System.HAPTIC_FEEDBACK_ENABLED, 1);
                                    } catch (Throwable ignored) {
                                        // 查询失败时保持上一状态
                                    }
                                }
                            });
                } catch (Throwable ignored) {
                    // 观察者注册失败时仍保留初始化时的开关值
                }
                observerRegistered = true;
            }
            // 没有马达或 effect 构造失败时保持 initialized=false，下次点击重试，不会永久失灵。
            initialized = vibrator != null && effects != null;
        }
    }

    public static void tap(Context c, int level) {
        if (c == null) return;
        ensureInit(c);
        if (!initialized || enabled == 0) return;
        try {
            int idx = level == HEAVY ? HEAVY : (level == MEDIUM ? MEDIUM : LIGHT);
            vibrator.vibrate(effects[idx]);
        } catch (Throwable ignored) {
            // 没有马达 / 厂商限制，都不能影响点击本身
        }
    }
}
