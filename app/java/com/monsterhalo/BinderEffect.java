package com.monsterhalo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * startLightJson 的灯效对象。
 *
 * 这里只使用官方 JSON 能表达的 segment：
 *   strobe    → WorkMode 7 / 8（FLOWING / FLOWING_CYCLE）
 *   marquee   → WorkMode 5 / 6（MARQUEE / MARQUEE_CYCLE）
 *   breathing → WorkMode 1 / 4（BREATH / BREATH_CYCLE）
 *
 * 本版界面用 marquee 的 pulse 子类型做“呼吸”，这样四颗灯的颜色都能保留；
 * breathing 只读取第一颗灯的颜色，因此不作为四色基础光效使用。
 */
final class BinderEffect {

    static final String T_STROBE = "strobe";
    static final String T_MARQUEE = "marquee";
    static final String T_BREATHING = "breathing";

    // marquee 的 subType，参考 monster_halo 的已用值。
    static final int M_CHASE = 0;
    static final int M_PAIR = 1;
    static final int M_PULSE = 2;
    static final int M_SQUARE = 3;
    static final int M_COMET = 4;
    static final int M_ALT = 5;

    private static final int DEFAULT_COLOR = 0xFFAA8866;

    static final class Seg {
        String type = T_STROBE;
        int subType = -1;
        int[] colors = {DEFAULT_COLOR, DEFAULT_COLOR, DEFAULT_COLOR, DEFAULT_COLOR};
        int brightness = 100;
        int periodMs = 1000;
        int count = 8;
        int rise, hold, fall, close;

        Seg(String type) {
            this.type = type;
        }

        int durationMs() {
            long d = (long) Math.max(50, periodMs) * Math.max(1, count);
            return d > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) d;
        }
    }

    final List<Seg> segs = new ArrayList<Seg>();
    String name = "monster_halo";
    int repeat = 1;
    int totalTimeOverride = -1;
    int countOverride = -1;
    boolean keepScreenOff = true;

    BinderEffect add(Seg s) {
        if (s != null) segs.add(s);
        return this;
    }

    int totalDuration() {
        long t = 0;
        for (Seg s : segs) t += s.durationMs();
        return t > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) t;
    }

    String toJson() {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        sb.append("\"sceneId\":0");
        sb.append(",\"keepGoingOnScreenOff\":").append(keepScreenOff);
        sb.append(",\"repeat\":").append(repeat);
        sb.append(",\"combineName\":\"").append(escape(name)).append('"');
        sb.append(",\"effects\":[");
        for (int i = 0; i < segs.size(); i++) {
            if (i > 0) sb.append(',');
            Seg s = segs.get(i);
            int[] c = normalizedColors(s.colors);
            int period = Math.max(50, s.periodMs);
            int count = countOverride >= 0 ? countOverride : Math.max(1, s.count);
            long total = totalTimeOverride >= 0 ? totalTimeOverride : (long) period * count;
            int rise = s.rise > 0 ? s.rise : Math.max(100, period / 3);
            int hold = s.hold > 0 ? s.hold : Math.max(80, period / 6);
            int fall = s.fall > 0 ? s.fall : Math.max(100, period / 3);
            int close = s.close > 0 ? s.close : Math.max(80, period / 6);
            sb.append('{');
            sb.append("\"type\":\"").append(escape(s.type)).append('"');
            sb.append(",\"lightName\":\"").append(escape(name)).append('"');
            sb.append(",\"brightness\":").append(clamp(s.brightness, 1, 100));
            sb.append(",\"periodTime\":").append(period);
            sb.append(",\"count\":").append(count);
            sb.append(",\"totalTime\":").append(total);
            sb.append(",\"isCountPriority\":true");
            sb.append(",\"firstLightColor\":\"").append(hex(c[0])).append('"');
            sb.append(",\"secondLightColor\":\"").append(hex(c[1])).append('"');
            sb.append(",\"thirdLightColor\":\"").append(hex(c[2])).append('"');
            sb.append(",\"fourthLightColor\":\"").append(hex(c[3])).append('"');
            sb.append(",\"subType\":").append(Math.max(0, s.subType));
            sb.append(",\"riseTime\":").append(rise);
            sb.append(",\"holdTime\":").append(hold);
            sb.append(",\"fallTime\":").append(fall);
            sb.append(",\"closeTime\":").append(close);
            sb.append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    /** 单段单次 JSON，供前台服务逐段续播。 */
    static String jsonFor(Seg seg, String name) {
        return jsonFor(seg, name, 1, -1);
    }

    /** repeat=-1 交给系统无限循环；totalOverride=0 对应 HAL duration_ms=0。 */
    static String jsonFor(Seg seg, String name, int repeat, int totalOverride) {
        return jsonFor(seg, name, repeat, totalOverride, -1);
    }

    static String jsonFor(Seg seg, String name, int repeat, int totalOverride, int countOverride) {
        BinderEffect e = new BinderEffect();
        e.name = (name == null || name.length() == 0) ? "monster_halo" : name;
        e.repeat = repeat;
        e.totalTimeOverride = totalOverride;
        e.countOverride = countOverride;
        e.keepScreenOff = true;
        e.add(seg);
        return e.toJson();
    }

    static String jsonFor(Seg seg, String name, int repeat) {
        return jsonFor(seg, name, repeat, -1);
    }

    static Seg strobe(int[] c, int periodMs, int count) {
        Seg s = new Seg(T_STROBE);
        s.colors = copyColors(c);
        s.periodMs = periodMs;
        s.count = count;
        return s;
    }

    static Seg marquee(int subType, int[] c, int periodMs, int count) {
        Seg s = new Seg(T_MARQUEE);
        s.subType = subType;
        s.colors = copyColors(c);
        s.periodMs = periodMs;
        s.count = count;
        return s;
    }

    static Seg breathe(int[] c, int periodMs, int count) {
        // 四色呼吸用 marquee/pulse，而不是只认第一颗颜色的 breathing 类型。
        return marquee(M_PULSE, c, periodMs, count);
    }

    static int[] same(int c) {
        return new int[]{c, c, c, c};
    }

    static int[] rgb(int a, int b, int c, int d) {
        return new int[]{a, b, c, d};
    }

    static BinderEffect of(String name, Seg... segs) {
        BinderEffect e = new BinderEffect();
        e.name = (name == null || name.length() == 0) ? "monster_halo" : name;
        for (Seg s : segs) e.add(s);
        return e;
    }

    static int[] copyColors(int[] c) {
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            out[i] = (c != null && i < c.length) ? c[i] : DEFAULT_COLOR;
        }
        return out;
    }

    static int[] normalizedColors(int[] c) {
        return copyColors(c);
    }

    static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    static String hex(int color) {
        return String.format(Locale.US, "%06X", color & 0xFFFFFF);
    }

    static String escape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': out.append("\\\\"); break;
                case '"': out.append("\\\""); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        out.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        return out.toString();
    }
}
