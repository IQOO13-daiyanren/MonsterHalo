package com.monsterhalo;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * 控制方式：Root 完整模式 / 免 root Binder 模式。
 *
 * 这里只负责“选哪条路”和两条路之间需要隔离的少量状态，不碰灯效参数。
 * 首次启动由 LauncherActivity 询问一次；之后每次从桌面进入都直接沿用。
 */
final class ModeStore {

    static final String ROOT = "root";
    static final String BINDER = "binder";

    private static final String PREFS = "control_route";
    private static final String KEY_MODE = "control_mode";

    private static final String ROOT_PREFS = "halo";
    private static final String KEY_ROOT_SAVED = "root_saved_for_binder";
    private static final String KEY_ROOT_MODE = "root_saved_mode";
    private static final String KEY_ROOT_CHARGE = "root_saved_charge";

    private ModeStore() {
    }

    static String getMode(Context c) {
        if (c == null) return null;
        String m = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_MODE, null);
        if (ROOT.equals(m) || BINDER.equals(m)) return m;
        return null;
    }

    static void setMode(Context c, String mode) {
        if (c == null) return;
        if (!ROOT.equals(mode) && !BINDER.equals(mode)) return;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_MODE, mode).commit();
    }

    /** 进入目标页面并清掉当前任务栈里的旧页面，避免返回时又回到另一条路线。 */
    static void open(Context c, String mode) {
        if (c == null) return;
        Class<?> target;
        if (ROOT.equals(mode)) target = MainActivity.class;
        else if (BINDER.equals(mode)) target = BinderActivity.class;
        else target = LauncherActivity.class;

        Intent i = new Intent(c, target);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        c.startActivity(i);
        if (c instanceof Activity) ((Activity) c).finish();
    }

    /**
     * 切到 Binder 前先把 Root 的当前模式收起来。
     * 只保存第一次，避免来回切换时把“已经停用的状态”覆盖掉。
     */
    static void suspendRootForBinder(Context c) {
        if (c == null) return;
        SharedPreferences halo = c.getSharedPreferences(ROOT_PREFS, Context.MODE_PRIVATE);
        SharedPreferences route = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = route.edit();
        if (!route.getBoolean(KEY_ROOT_SAVED, false)) {
            e.putBoolean(KEY_ROOT_SAVED, true);
            e.putInt(KEY_ROOT_MODE, halo.getInt("mode", 11));
            e.putInt(KEY_ROOT_CHARGE, halo.getInt("charge_enabled", 0));
        }
        e.commit();
        // 执行器顶层 mode=11 优先；充电状态机也要关，否则插电时它还会接管。
        halo.edit()
                .putInt("mode", 11)
                .putInt("charge_enabled", 0)
                .commit();
    }

    /** 从 Binder 切回 Root 时恢复切换前保存的模式；没有保存过就保持现状。 */
    static void restoreRootAfterBinder(Context c) {
        if (c == null) return;
        SharedPreferences route = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!route.getBoolean(KEY_ROOT_SAVED, false)) return;
        int mode = route.getInt(KEY_ROOT_MODE, 11);
        int charge = route.getInt(KEY_ROOT_CHARGE, 0);
        c.getSharedPreferences(ROOT_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt("mode", mode)
                .putInt("charge_enabled", charge)
                .commit();
        route.edit()
                .putBoolean(KEY_ROOT_SAVED, false)
                .remove(KEY_ROOT_MODE)
                .remove(KEY_ROOT_CHARGE)
                .commit();
    }

    /**
     * 强制停止用：只把 Root 主控关掉，保留充电配置；若当前有保存的 Root 状态，
     * 也把保存的主控改为关闭，避免以后切回 Root 时恢复成点亮。
     */
    static void forceRootOff(Context c) {
        if (c == null) return;
        c.getSharedPreferences(ROOT_PREFS, Context.MODE_PRIVATE)
                .edit().putInt("mode", 11).putInt("charge_enabled", 0).commit();
        SharedPreferences route = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (route.getBoolean(KEY_ROOT_SAVED, false)) {
            route.edit().putInt(KEY_ROOT_MODE, 11)
                    .putInt(KEY_ROOT_CHARGE, 0).commit();
        }
    }
}
