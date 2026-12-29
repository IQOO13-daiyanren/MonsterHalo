package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 通知/来电自定义灯效与 App 作用域。主界面写入文件，:halo 提醒进程读取。 */
final class AlertConfig {
    static final String FILE = "alert_config.json";
    static final long DEFAULT_DURATION_MS = 6000L;
    static final long MIN_DURATION_MS = 1000L;
    static final long MAX_DURATION_MS = 15000L;

    static final class Effect {
        int style;
        int[] colors = BinderService.DEFAULT_COLORS.clone();
        long durationMs = DEFAULT_DURATION_MS;

        Effect copy() {
            Effect e = new Effect();
            e.style = style;
            e.colors = colors == null ? BinderService.DEFAULT_COLORS.clone() : colors.clone();
            e.durationMs = durationMs;
            return e;
        }

        String summary() {
            int s = style >= 0 && style < BinderPresets.NAMES.length ? style : 0;
            return BinderPresets.NAMES[s] + " · " + (durationMs / 1000L) + " 秒";
        }
    }

    boolean notifyEnabled;
    boolean callEnabled;
    boolean allApps = true;
    Effect notify = new Effect();
    Effect call = new Effect();
    final Set<String> apps = new LinkedHashSet<>();
    final Map<String, Effect> appEffects = new LinkedHashMap<>();

    private static AlertConfig defaults(Context c) {
        AlertConfig cfg = new AlertConfig();
        SharedPreferences old = c.getApplicationContext()
                .getSharedPreferences("halo_alerts", Context.MODE_PRIVATE);
        cfg.notifyEnabled = old.getBoolean("notify_enabled", false);
        cfg.callEnabled = old.getBoolean("call_enabled", false);
        SharedPreferences sp = c.getApplicationContext()
                .getSharedPreferences(BinderService.PREFS, Context.MODE_PRIVATE);
        int style = BinderService.loadStyle(sp);
        int[] colors = BinderService.loadColors(sp);
        if (style < 0 || style >= BinderPresets.NAMES.length) style = 0;
        cfg.notify.style = style;
        cfg.call.style = style;
        cfg.notify.colors = colors.clone();
        cfg.call.colors = colors.clone();
        return cfg;
    }

    static AlertConfig load(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.isFile()) return defaults(c);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0 && out.size() < 262144) out.write(b, 0, n);
            }
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            AlertConfig cfg = defaults(c);
            cfg.notifyEnabled = o.optBoolean("notify_enabled", cfg.notifyEnabled);
            cfg.callEnabled = o.optBoolean("call_enabled", cfg.callEnabled);
            cfg.allApps = o.optBoolean("all_apps", true);
            cfg.notify = effectFrom(o.optJSONObject("notify"), cfg.notify);
            cfg.call = effectFrom(o.optJSONObject("call"), cfg.call);
            cfg.apps.clear();
            JSONArray apps = o.optJSONArray("apps");
            if (apps != null) {
                for (int i = 0; i < apps.length(); i++) {
                    String p = apps.optString(i, "");
                    if (p.length() > 0) cfg.apps.add(p);
                }
            }
            cfg.appEffects.clear();
            JSONObject perApp = o.optJSONObject("app_effects");
            if (perApp != null) {
                JSONArray names = perApp.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String p = names.optString(i);
                        JSONObject v = perApp.optJSONObject(p);
                        if (v != null) cfg.appEffects.put(p, effectFrom(v, cfg.notify));
                    }
                }
            }
            return cfg;
        } catch (Throwable ignored) {
            return defaults(c);
        }
    }

    void save(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("notify_enabled", notifyEnabled);
            o.put("call_enabled", callEnabled);
            o.put("all_apps", allApps);
            o.put("notify", effectTo(notify));
            o.put("call", effectTo(call));
            JSONArray a = new JSONArray();
            for (String p : apps) a.put(p);
            o.put("apps", a);
            JSONObject map = new JSONObject();
            for (Map.Entry<String, Effect> en : appEffects.entrySet()) {
                map.put(en.getKey(), effectTo(en.getValue()));
            }
            o.put("app_effects", map);
            byte[] data = o.toString().getBytes(StandardCharsets.UTF_8);
            File tmp = new File(c.getFilesDir(), FILE + ".tmp");
            File target = new File(c.getFilesDir(), FILE);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
                out.getFD().sync();
            }
            if (!tmp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    boolean allowsPackage(String pkg) {
        return allApps || apps.contains(pkg);
    }

    Effect effectForPackage(String pkg) {
        Effect e = appEffects.get(pkg);
        return e != null ? e.copy() : notify.copy();
    }

    Effect effectForCall() {
        return call.copy();
    }

    static String buildJson(Effect effect) {
        Effect e = effect == null ? new Effect() : effect;
        int style = e.style;
        if (style < 0 || style >= BinderPresets.NAMES.length) style = 0;
        int[] colors = e.colors == null ? BinderService.DEFAULT_COLORS.clone() : e.colors;
        BinderEffect built = BinderPresets.create(style, colors, 100, 2000, 1);
        if (built == null || built.segs.isEmpty()) return null;
        BinderEffect.Seg seg = built.segs.get(0);
        int period = Math.max(50, seg.periodMs);
        long duration = Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, e.durationMs));
        int count = Math.max(1, (int) Math.ceil(duration / (double) period));
        return BinderEffect.jsonFor(seg, "MonsterHalo Alert", 0, -1, count);
    }

    static String[] styleNames() {
        return BinderPresets.NAMES;
    }

    static String styleLabel(int style) {
        if (style < 0 || style >= BinderPresets.NAMES.length) style = 0;
        return BinderPresets.NAMES[style];
    }

    private static JSONObject effectTo(Effect e) throws Exception {
        JSONObject o = new JSONObject();
        o.put("style", e.style);
        JSONArray a = new JSONArray();
        for (int i = 0; i < 4; i++) a.put(e.colors != null && i < e.colors.length ? e.colors[i] : 0);
        o.put("colors", a);
        o.put("duration_ms", e.durationMs);
        return o;
    }

    private static Effect effectFrom(JSONObject o, Effect fallback) {
        if (o == null) return fallback.copy();
        Effect e = fallback.copy();
        e.style = o.optInt("style", e.style);
        if (e.style < 0 || e.style >= BinderPresets.NAMES.length) e.style = 0;
        e.durationMs = Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS,
                o.optLong("duration_ms", e.durationMs)));
        JSONArray a = o.optJSONArray("colors");
        if (a != null && a.length() >= 4) {
            for (int i = 0; i < 4; i++) e.colors[i] = a.optInt(i, e.colors[i]);
        }
        return e;
    }
}
