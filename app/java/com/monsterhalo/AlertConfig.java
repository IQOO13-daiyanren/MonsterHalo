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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 通知/来电自定义灯效与 App 作用域。主界面写入文件，:halo 提醒进程读取。 */
final class AlertConfig {
    static final String FILE = "alert_config.json";
    static final long DEFAULT_DURATION_MS = 6000L;

    static final class Effect {
        String spec;
        String name;
        /** 提醒总时长；0 表示按模板自身的周期×次数计算。 */
        long durationMs;
        /** Root 路线：引用 Root 主页的自定义 Plus 槽位，以及提醒自己的速度/亮度。 */
        int rootPlusSlot = -1;
        int rootSpeedMs = 2000;
        int rootBrightness = 100;
        String rootShape = "";

        Effect() {
            int[] colors = BinderService.DEFAULT_COLORS;
            BinderCustom.Template t = BinderCustom.newTemplate(colors);
            spec = BinderCustom.formatSpec(t.segs);
            name = "提醒灯效";
        }

        Effect copy() {
            Effect e = new Effect();
            e.spec = spec;
            e.name = name;
            e.durationMs = durationMs;
            e.rootPlusSlot = rootPlusSlot;
            e.rootSpeedMs = rootSpeedMs;
            e.rootBrightness = rootBrightness;
            e.rootShape = rootShape;
            return e;
        }

        String summary() {
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(spec);
            if (segs.isEmpty()) return name;
            long ms = durationMs > 0 ? durationMs : computedMs(segs);
            return name + " · " + String.format(Locale.US, "%.1f", ms / 1000f)
                    + Lang.t(" 秒", " s");
        }

        String rootSummary(Context c) {
            if ((rootShape == null || rootShape.isEmpty())
                    && (rootPlusSlot < 0 || !RootPlus.exists(c, rootPlusSlot))) {
                return Lang.t("未选择自定义 Plus", "No Custom Plus selected");
            }
            String n = rootShape != null && !rootShape.isEmpty()
                    ? name : RootPlus.name(c, rootPlusSlot);
            return n
                    + " · " + String.format(Locale.US, "%.1f", durationMs / 1000f)
                    + Lang.t(" 秒", " s")
                    + " · " + String.format(Locale.US, "%.1f", rootSpeedMs / 1000f)
                    + Lang.t(" 秒/圈", " s/loop")
                    + " · " + rootBrightness + "%";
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
        int[] colors = BinderService.loadColors(sp);
        BinderCustom.Template t = BinderCustom.newTemplate(colors);
        cfg.notify.spec = BinderCustom.formatSpec(t.segs);
        cfg.call.spec = cfg.notify.spec;
        cfg.notify.name = Lang.t("通知灯效", "Notification effect");
        cfg.call.name = Lang.t("来电灯效", "Call effect");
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
                while ((n = in.read(b)) > 0 && out.size() < 524288) out.write(b, 0, n);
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
        BinderEffect e = buildEffect(effect);
        return e == null ? null : e.toJson();
    }

    static long durationMs(Effect effect) {
        if (effect != null && effect.durationMs > 0) {
            return Math.max(1000L, Math.min(15000L, effect.durationMs));
        }
        BinderEffect e = buildEffect(effect);
        return e == null ? DEFAULT_DURATION_MS : e.totalDuration();
    }

    private static BinderEffect buildEffect(Effect effect) {
        if (effect == null) return null;
        List<BinderCustom.Segment> segs = BinderCustom.parseSpec(effect.spec);
        if (segs.isEmpty()) return null;
        BinderEffect e = BinderCustom.build(effect.name == null || effect.name.length() == 0
                ? "MonsterHalo Alert" : effect.name, segs);
        if (e.segs.isEmpty()) return null;
        // 提醒必须是有限次数：先按拉杆总时长等比放大每段的次数，
        // 到点由 BinderService 的计时器兜底停止，不能交给 HAL 无限循环。
        e.repeat = 0;
        e.totalTimeOverride = -1;
        e.countOverride = -1;
        long target = effect.durationMs > 0
                ? Math.max(1000L, Math.min(15000L, effect.durationMs)) : 0L;
        if (target > 0) {
            long base = e.totalDuration();
            if (base > 0) {
                for (BinderEffect.Seg s : e.segs) {
                    long part = target * s.durationMs() / base;
                    int period = Math.max(50, s.periodMs);
                    s.count = Math.max(1, Math.min(1000,
                            (int) Math.round(part / (double) period)));
                }
            }
        }
        return e;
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
        o.put("spec", e.spec == null ? "" : e.spec);
        o.put("name", e.name == null ? "" : e.name);
        o.put("duration_ms", e.durationMs);
        o.put("root_plus_slot", e.rootPlusSlot);
        o.put("root_speed_ms", e.rootSpeedMs);
        o.put("root_brightness", e.rootBrightness);
        o.put("root_shape", e.rootShape == null ? "" : e.rootShape);
        return o;
    }

    private static Effect effectFrom(JSONObject o, Effect fallback) {
        if (o == null) return fallback.copy();
        Effect e = fallback.copy();
        String spec = o.optString("spec", null);
        if (spec != null && !spec.isEmpty()) {
            e.spec = spec;
        } else if (o.has("style")) {
            // 兼容 DEV 的旧配置：style + colors + duration_ms。
            int style = Math.max(0, Math.min(BinderPresets.NAMES.length - 1, o.optInt("style", 0)));
            int[] colors = BinderService.DEFAULT_COLORS.clone();
            JSONArray ca = o.optJSONArray("colors");
            if (ca != null && ca.length() >= 4) {
                for (int i = 0; i < 4; i++) colors[i] = ca.optInt(i, colors[i]);
            }
            BinderEffect built = BinderPresets.create(style, colors, 100, 2000, 1);
            if (built != null && !built.segs.isEmpty()) {
                BinderEffect.Seg s = built.segs.get(0);
                BinderCustom.Template t = BinderCustom.newTemplate(s.colors);
                t.segs.get(0).kind = Math.max(0, Math.min(6, s.subType < 0 ? 0 : s.subType + 1));
                t.segs.get(0).periodMs = Math.max(100, Math.min(3000, s.periodMs));
                t.segs.get(0).count = 8;
                t.segs.get(0).brightness = s.brightness;
                e.spec = BinderCustom.formatSpec(t.segs);
            }
        }
        e.name = o.optString("name", e.name);
        e.durationMs = Math.max(0L, o.optLong("duration_ms", 0L));
        e.rootPlusSlot = o.optInt("root_plus_slot", e.rootPlusSlot);
        e.rootSpeedMs = Math.max(100, Math.min(3000, o.optInt("root_speed_ms", 2000)));
        e.rootBrightness = Math.max(1, Math.min(100, o.optInt("root_brightness", 100)));
        e.rootShape = o.optString("root_shape", "");
        return e;
    }

    private static long computedMs(List<BinderCustom.Segment> segs) {
        long ms = 0;
        if (segs != null) {
            for (BinderCustom.Segment s : segs) {
                ms += (long) Math.max(100, Math.min(3000, s.periodMs))
                        * Math.max(1, Math.min(50, s.count));
            }
        }
        return Math.max(1000L, ms);
    }
}
