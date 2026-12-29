package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;

/** Root 路线“自定义 Plus”槽位的只读索引（提醒编辑器选择用）。 */
final class RootPlus {
    private RootPlus() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("halo", Context.MODE_PRIVATE);
    }

    static boolean exists(Context c, int slot) {
        if (c == null || slot < 0 || slot >= 8) return false;
        String shape = prefs(c).getString("custom_fx_" + slot, null);
        return shape != null && !shape.isEmpty();
    }

    static String name(Context c, int slot) {
        String n = prefs(c).getString("custom_fx_" + slot + "_name", "");
        if (n != null && n.length() > 0) return n;
        return "Plus " + (slot + 1);
    }

    static int first(Context c) {
        for (int i = 0; i < 8; i++) if (exists(c, i)) return i;
        return -1;
    }
}
