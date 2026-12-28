package com.monsterhalo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Binder 路线（官方 startLightJson）的自定义光效模板。
 *
 * Binder 只能表达官方 strobe / marquee 两类基础光效，所以模板做成"多段编排"：
 * 每段 = 7 种基础动作之一 + 四色 + 周期 + 次数 + 亮度；最多 8 段，循环播放。
 * 不依赖 Android，方便单测。
 */
final class BinderCustom {

    static final int MAX_TEMPLATES = 8;
    static final int MAX_SEGMENTS = 8;

    static final String[] KIND_NAMES = {
            "流光", "追逐", "双闪", "呼吸", "方波", "彗星", "交替"
    };
    // 对应 HaloPreview 预览模式（Binder 路线使用 1–6）。
    static final int[] PREVIEW_MODES = {
            5, 5, 2, 1, 4, 5, 6
    };

    static final class Segment {
        int kind = 1;               // 0=strobe；1..6=marquee subType 0..5
        int periodMs = 1000;        // 100–3000
        int count = 8;              // 1–50
        int brightness = 100;       // 1–100
        int[] colors = {0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};

        Segment copy() {
            Segment s = new Segment();
            s.kind = kind;
            s.periodMs = periodMs;
            s.count = count;
            s.brightness = brightness;
            s.colors = colors == null ? new int[4] : colors.clone();
            return s;
        }
    }

    static final class Template {
        String name = "";
        List<Segment> segs = new ArrayList<Segment>();

        Template copy() {
            Template t = new Template();
            t.name = name;
            t.segs = new ArrayList<Segment>();
            for (Segment s : segs) if (s != null) t.segs.add(s.copy());
            return t;
        }
    }

    private BinderCustom() {
    }

    static Template newTemplate(int[] colors) {
        Template t = new Template();
        Segment s = new Segment();
        s.kind = 1;
        s.periodMs = 1000;
        s.count = 8;
        s.brightness = 100;
        s.colors = BinderEffect.copyColors(colors);
        t.segs.add(s);
        return t;
    }

    static String kindName(int kind) {
        if (kind < 0 || kind >= KIND_NAMES.length) return "?";
        return Lang.tr(KIND_NAMES[kind]);
    }

    static int previewModeForKind(int kind) {
        if (kind < 0 || kind >= PREVIEW_MODES.length) return 1;
        return PREVIEW_MODES[kind];
    }

    static String formatSpec(List<Segment> segs) {
        if (segs == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segs.size() && i < MAX_SEGMENTS; i++) {
            Segment s = segs.get(i);
            if (s == null) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(s.kind).append(',').append(s.periodMs).append(',')
                    .append(s.count).append(',').append(s.brightness);
            for (int j = 0; j < 4; j++) {
                int c = (s.colors != null && j < s.colors.length) ? s.colors[j] : 0xFFAA8866;
                sb.append(',').append(String.format(Locale.US, "%08X", c));
            }
        }
        return sb.toString();
    }

    /** 非法/损坏的 spec 返回空列表。 */
    static List<Segment> parseSpec(String spec) {
        List<Segment> out = new ArrayList<Segment>();
        if (spec == null || spec.length() == 0) return out;
        String[] rows = spec.split(";");
        if (rows.length == 0 || rows.length > MAX_SEGMENTS) return out;
        for (String row : rows) {
            String[] f = row.split(",", -1);
            if (f.length != 8) return new ArrayList<Segment>();
            try {
                Segment s = new Segment();
                s.kind = Integer.parseInt(f[0].trim());
                s.periodMs = Integer.parseInt(f[1].trim());
                s.count = Integer.parseInt(f[2].trim());
                s.brightness = Integer.parseInt(f[3].trim());
                if (s.kind < 0 || s.kind > 6) return new ArrayList<Segment>();
                if (s.periodMs < 100 || s.periodMs > 3000) return new ArrayList<Segment>();
                if (s.count < 1 || s.count > 50) return new ArrayList<Segment>();
                if (s.brightness < 1 || s.brightness > 100) return new ArrayList<Segment>();
                s.colors = new int[4];
                for (int j = 0; j < 4; j++) {
                    long c = Long.parseLong(f[4 + j].trim(), 16);
                    if (c < 0 || c > 0xFFFFFFFFL) return new ArrayList<Segment>();
                    s.colors[j] = (int) c;
                }
                out.add(s);
            } catch (Exception e) {
                return new ArrayList<Segment>();
            }
        }
        return out;
    }

    static BinderEffect build(String name, List<Segment> segs) {
        BinderEffect e = new BinderEffect();
        e.name = (name == null || name.length() == 0) ? "monster_halo" : name;
        e.repeat = 1;
        e.keepScreenOff = true;
        if (segs == null) return e;
        for (int i = 0; i < segs.size() && i < MAX_SEGMENTS; i++) {
            Segment s = segs.get(i);
            if (s == null) continue;
            BinderEffect.Seg seg;
            int[] c = BinderEffect.copyColors(s.colors);
            int period = Math.max(100, Math.min(3000, s.periodMs));
            int n = Math.max(1, Math.min(50, s.count));
            if (s.kind == 0) {
                seg = BinderEffect.strobe(c, period, n);
            } else {
                seg = BinderEffect.marquee(s.kind - 1, c, period, n);
            }
            seg.brightness = Math.max(1, Math.min(100, s.brightness));
            e.add(seg);
        }
        return e;
    }

    static String summary(List<Segment> segs) {
        if (segs == null || segs.isEmpty()) return Lang.tr("空模板");
        Segment first = segs.get(0);
        return segs.size() + Lang.tr(" 段 · 首段 ") + kindName(first.kind) + " "
                + first.periodMs + "ms×" + first.count;
    }

    static int previewMode(List<Segment> segs) {
        if (segs == null || segs.isEmpty()) return 1;
        return previewModeForKind(segs.get(0).kind);
    }

    static int[] previewColors(List<Segment> segs) {
        if (segs == null || segs.isEmpty()) return null;
        return BinderEffect.copyColors(segs.get(0).colors);
    }

    static int previewPeriod(List<Segment> segs) {
        if (segs == null || segs.isEmpty()) return 1000;
        return Math.max(100, Math.min(3000, segs.get(0).periodMs));
    }
}
