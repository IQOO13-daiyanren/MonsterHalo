package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;

/** Root 路线“自定义 Plus”槽位与 shape 格式。 */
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

    static String shapeOf(Context c, int slot) {
        if (!exists(c, slot)) return "";
        return prefs(c).getString("custom_fx_" + slot, "");
    }

    static String formatShape(int[][] shape) {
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

    static boolean parseShape(String s, int[][] out) {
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

}
