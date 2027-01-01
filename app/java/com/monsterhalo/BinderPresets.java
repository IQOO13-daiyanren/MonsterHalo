package com.monsterhalo;

/**
 * 免 root Binder 模式的内置模板。
 *
 * 原基础 7 个引擎保留；新增 21 个模板只用流光/追逐/呼吸，
 * 除“爆闪/红蓝爆闪”外其余都是慢速，速度彼此不同。
 */
final class BinderPresets {

    /** KPL 使用系统游戏灯效，不占用内置/自制模板编号。 */
    static final int KPL_STYLE_START = 1000;
    static final int KPL_STYLE_COUNT = 3;
    static final int MULTI_STYLE = 1003;
    static final String MULTI_NAME = "多段编排";

    static boolean isMultiStyle(int style) {
        return style == MULTI_STYLE;
    }

    static String multiHint() {
        return "把预设按顺序串起来播放";
    }

    static int[] multiGradient() {
        return new int[]{0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF};
    }

    static int[] multiGradientColors() {
        return new int[]{0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF, 0xFFFFE600};
    }

    static boolean isKplStyle(int style) {
        return style >= KPL_STYLE_START && style < KPL_STYLE_START + KPL_STYLE_COUNT;
    }

    static int kplSubtype(int style) {
        return style - KPL_STYLE_START + 1;
    }

    static String kplName(int style) {
        int sub = kplSubtype(style);
        return sub >= 1 && sub <= 3 ? "KPL " + sub : "KPL";
    }

    static String kplHint(int style) {
        int sub = kplSubtype(style);
        if (sub == 1) return "系统游戏灯效 · 混合节奏 1";
        if (sub == 2) return "系统游戏灯效 · 混合节奏 2";
        return "系统游戏灯效 · 单流动";
    }

    static int[] kplGradient(int style) {
        int sub = kplSubtype(style);
        if (sub == 1) return new int[]{0xFFFF1744, 0xFFFF8A00, 0xFFFFD600};
        if (sub == 2) return new int[]{0xFF00E5FF, 0xFF7C4DFF, 0xFFFF4081};
        return new int[]{0xFF00E676, 0xFF00BFA5, 0xFF00E5FF};
    }

    static final String[] NAMES = {
            "流光", "追逐", "双闪", "呼吸", "方波", "彗星", "交替",
            "爆闪", "红蓝爆闪", "星澜", "紫电", "赤焰", "朔望",
            "极光", "潮生", "桃夭", "冰蓝", "紫霄", "熔金", "星云",
            "夜息", "深海", "极昼", "熔心", "流霞", "白昼", "幽澜", "星火"
    };

    static final String[] HINTS = {
            "短周期流动 · 非 FLASH", "四灯依次追光", "两两交替", "四灯柔和明暗", "全亮全灭", "短闪长尾", "两组颜色轮换",
            "七彩流光 · 最快爆闪", "红蓝流光 · 极速爆闪",
            "红青黄品红 · 慢速流光", "紫黄青红 · 慢速流光", "白红橙蓝 · 慢速流光", "青橙白红 · 慢速流光",
            "绿红黄紫 · 慢速追逐", "青白橙红 · 慢速追逐", "粉黄青绿 · 慢速追逐", "浅蓝白橙红 · 慢速追逐",
            "紫黄青红 · 慢速追逐", "红黄白青 · 慢速追逐", "粉青黄绿 · 慢速追逐",
            "品红青黄白 · 慢速呼吸", "青白橙紫 · 慢速呼吸", "绿品红黄白 · 慢速呼吸", "红橙黄青 · 慢速呼吸",
            "红绿蓝黄 · 慢速流光", "白黄青红 · 慢速流光", "绿紫白青 · 慢速流光", "白橙红青 · 慢速流光"
    };

    static final int[] PREVIEW_MODES = {
            5, 5, 2, 1, 4, 5, 6,
            5, 5, 5, 5, 5, 5,
            5, 5, 5, 5, 5, 5, 5,
            1, 1, 1, 1,
            5, 5, 5, 5
    };

    static final int FIXED_START = 7;
    static final int NEW_START = 7;
    static final int NEW_COUNT = 21;

    private static final int[][] BASE_GRADIENTS = {
            {0xFFFF1744, 0xFFFF8A00, 0xFFFFD600},
            {0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF},
            {0xFFD500F9, 0xFFFF4081, 0xFFFFAB40},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF},
            {0xFFFFEA00, 0xFFFF6D00, 0xFFFF1744},
            {0xFF304FFE, 0xFF00B0FF, 0xFF00E5FF},
            {0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF}
    };

    /** 19 个慢速模板的固定高对比四色。 */
    private static final int[][] PALETTES = {
            {0xFFFF1744, 0xFF00E5FF, 0xFFFFE600, 0xFFFF00A8},
            {0xFF8A2BE2, 0xFFFFE600, 0xFF00F0FF, 0xFFFF3D00},
            {0xFFFFFFFF, 0xFFFF1744, 0xFFFF9100, 0xFF2962FF},
            {0xFF00E5FF, 0xFFFF6D00, 0xFFFFFFFF, 0xFFFF1744},
            {0xFF00FF66, 0xFFFF2D55, 0xFFFFE600, 0xFF9D4EDD},
            {0xFF00FFFF, 0xFFFFFFFF, 0xFFFFB300, 0xFFFF2D55},
            {0xFFFF4FA3, 0xFFFFE600, 0xFF00E5FF, 0xFF00FF66},
            {0xFF80D8FF, 0xFFFFFFFF, 0xFFFF6D00, 0xFFFF1744},
            {0xFFB000FF, 0xFFFFE600, 0xFF00E5FF, 0xFFFF1744},
            {0xFFFF1744, 0xFFFFD600, 0xFFFFFFFF, 0xFF00E5FF},
            {0xFFFF00A8, 0xFF00E5FF, 0xFFFFE600, 0xFF7CFF00},
            {0xFFFF00C8, 0xFF00E5FF, 0xFFFFD600, 0xFFFFFFFF},
            {0xFF00E5FF, 0xFFFFFFFF, 0xFFFF6D00, 0xFFB000FF},
            {0xFF00FFB0, 0xFFFF00A8, 0xFFFFE600, 0xFFFFFFFF},
            {0xFFFF1744, 0xFFFF6D00, 0xFFFFE600, 0xFF00E5FF},
            {0xFFFF1744, 0xFF00FF66, 0xFF2962FF, 0xFFFFE600},
            {0xFFFFFFFF, 0xFFFFE600, 0xFF00E5FF, 0xFFFF1744},
            {0xFF7CFF00, 0xFFB000FF, 0xFFFFFFFF, 0xFF00E5FF},
            {0xFFFFFFFF, 0xFFFF9100, 0xFFFF1744, 0xFF00E5FF}
    };

    private static final BinderCustom.Template[] TEMPLATES = buildTemplates();

    private static BinderCustom.Template[] buildTemplates() {
        BinderCustom.Template[] a = new BinderCustom.Template[NEW_COUNT];
        a[0] = tpl(0,
                segColors(0, 100, 10, 100, new int[]{0xFFFF1744, 0xFFFF9100, 0xFFFFE600, 0xFF00FF66}),
                segColors(0, 100, 10, 100, new int[]{0xFF00E5FF, 0xFF2962FF, 0xFFB000FF, 0xFFFF1744}));
        a[1] = tpl(1, segColors(0, 180, 40, 100,
                new int[]{0xFFFF1744, 0xFF2962FF, 0xFFFF1744, 0xFF2962FF}));
        a[2] = tpl(2, seg(0, 1000, 12, 90, 0, 0));
        a[3] = tpl(3, seg(0, 1120, 12, 90, 1, 0));
        a[4] = tpl(4, seg(0, 1260, 12, 90, 2, 0));
        a[5] = tpl(5, seg(0, 1420, 11, 90, 3, 1));
        a[6] = tpl(6, seg(1, 1600, 12, 92, 4, 0));
        a[7] = tpl(7, seg(1, 1800, 11, 92, 5, 0));
        a[8] = tpl(8, seg(1, 2020, 10, 92, 6, 0));
        a[9] = tpl(9, seg(1, 2260, 10, 92, 7, 0));
        a[10] = tpl(10, seg(1, 2520, 9, 92, 8, 0), seg(0, 1600, 10, 94, 8, 2));
        a[11] = tpl(11, seg(1, 2800, 9, 92, 9, 0));
        a[12] = tpl(12, seg(1, 3000, 8, 92, 10, 0));
        a[13] = tpl(13, seg(3, 1080, 10, 88, 11, 0));
        a[14] = tpl(14, seg(3, 1340, 9, 88, 12, 0));
        a[15] = tpl(15, seg(3, 1540, 9, 88, 13, 0));
        a[16] = tpl(16, seg(3, 1720, 8, 88, 14, 0));
        a[17] = tpl(17, seg(0, 1940, 10, 90, 15, 0));
        a[18] = tpl(18, seg(0, 2380, 9, 90, 16, 0));
        a[19] = tpl(19, seg(0, 2640, 8, 90, 17, 0));
        a[20] = tpl(20, seg(0, 2920, 7, 90, 18, 0));
        return a;
    }

    private static BinderCustom.Segment seg(int kind, int periodMs, int count,
                                             int brightness, int paletteIndex, int shift) {
        int[] p = PALETTES[paletteIndex];
        int[] colors = new int[4];
        for (int i = 0; i < 4; i++) colors[i] = p[(i + shift) & 3];
        return segColors(kind, periodMs, count, brightness, colors);
    }

    private static BinderCustom.Segment segColors(int kind, int periodMs, int count,
                                                  int brightness, int[] colors) {
        BinderCustom.Segment s = new BinderCustom.Segment();
        s.kind = kind;
        s.periodMs = periodMs;
        s.count = count;
        s.brightness = brightness;
        s.colors = colors == null
                ? new int[]{0xFFFF1744, 0xFF00E5FF, 0xFFFFE600, 0xFF9C27FF} : colors.clone();
        return s;
    }

    private static BinderCustom.Template tpl(int styleIndex, BinderCustom.Segment... segs) {
        BinderCustom.Template t = new BinderCustom.Template();
        t.name = NAMES[NEW_START + styleIndex];
        for (BinderCustom.Segment s : segs) if (s != null) t.segs.add(s);
        return t;
    }

    private BinderPresets() {
    }

    static int[] gradientForStyle(int style) {
        if (isKplStyle(style)) return kplGradient(style);
        if (isMultiStyle(style)) return multiGradient();
        int s = clampStyle(style);
        if (s < FIXED_START) return BASE_GRADIENTS[s].clone();
        if (s == 7) return new int[]{0xFFFF1744, 0xFF00E5FF, 0xFFFFE600};
        if (s == 8) return new int[]{0xFFFF1744, 0xFF2962FF, 0xFFFF1744};
        int[] p = PALETTES[s - NEW_START - 2];
        return new int[]{p[0], p[1], p[3]};
    }

    static int clampStyle(int style) {
        return Math.max(0, Math.min(NAMES.length - 1, style));
    }

    static boolean isFixedPalette(int style) {
        return isKplStyle(style) || isMultiStyle(style) || clampStyle(style) >= FIXED_START;
    }

    static int[] colorsForStyle(int style, int[] userColors) {
        if (isMultiStyle(style)) return multiGradientColors();
        if (isKplStyle(style)) {
            if (kplSubtype(style) == 1) return new int[]{0xFFFF1744, 0xFFFF8A00, 0xFFFFD600, 0xFF00FF66};
            if (kplSubtype(style) == 2) return new int[]{0xFF00E5FF, 0xFF7C4DFF, 0xFFFF4081, 0xFFFFE600};
            return new int[]{0xFF00E676, 0xFF00BFA5, 0xFF00E5FF, 0xFFFFFFFF};
        }
        int s = clampStyle(style);
        if (s < FIXED_START) return BinderEffect.copyColors(userColors);
        if (s == 7) {
            return new int[]{0xFFFF1744, 0xFF00E5FF, 0xFFFFE600, 0xFF00FF66};
        }
        if (s == 8) {
            return new int[]{0xFFFF1744, 0xFF2962FF, 0xFFFF1744, 0xFF2962FF};
        }
        return PALETTES[s - NEW_START - 2].clone();
    }

    static int migrateV1Style(int oldStyle) {
        if (oldStyle <= 0) return 0;
        return oldStyle - 1;
    }

    static int migrateStyle(int oldStyle, int version) {
        int style = oldStyle;
        if (version <= 1) style = migrateV1Style(style);
        if (version <= 2 && style == 7) style = 3;
        if (style < 0) return 0;
        if (style < NEW_START) return style;
        return NEW_START + 2 + ((style - NEW_START) % (NEW_COUNT - 2));
    }

    static BinderCustom.Template templateForStyle(int styleIndex, int[] userColors,
                                                  int brightness, int periodMs, int count) {
        if (isKplStyle(styleIndex) || isMultiStyle(styleIndex)) return null;
        int s = Math.max(NEW_START, styleIndex) - NEW_START;
        s = Math.max(0, Math.min(TEMPLATES.length - 1, s));
        BinderCustom.Template t = TEMPLATES[s].copy();
        applyTuning(t, brightness, periodMs, count);
        return t;
    }

    static BinderEffect create(int styleIndex, int[] colors, int brightness,
                               int periodMs, int count) {
        if (isKplStyle(styleIndex) || isMultiStyle(styleIndex)) return null;
        int s = clampStyle(styleIndex);
        if (s >= NEW_START) {
            BinderCustom.Template t = templateForStyle(s, colors, brightness, periodMs, count);
            t.name = Lang.tr(NAMES[s]);
            return BinderCustom.build(t.name, t.segs);
        }
        int period = Math.max(100, Math.min(3000, periodMs));
        int n = Math.max(1, Math.min(50, count));
        int[] c = colorsForStyle(s, colors);
        BinderEffect e;
        switch (s) {
            case 0:
                e = BinderEffect.of("strobe", BinderEffect.strobe(c, period, n));
                break;
            case 1:
                e = BinderEffect.of("chase",
                        BinderEffect.marquee(BinderEffect.M_CHASE, c, period, n));
                break;
            case 2:
                e = BinderEffect.of("pair_flip",
                        BinderEffect.marquee(BinderEffect.M_PAIR, c, period, n));
                break;
            case 3:
                e = BinderEffect.of("breathe", BinderEffect.breathe(c, period, n));
                break;
            case 4:
                e = BinderEffect.of("square",
                        BinderEffect.marquee(BinderEffect.M_SQUARE, c, period, n));
                break;
            case 5:
                e = BinderEffect.of("comet",
                        BinderEffect.marquee(BinderEffect.M_COMET, c, period, n));
                break;
            default:
                e = BinderEffect.of("alt_flow",
                        BinderEffect.marquee(BinderEffect.M_ALT, c, period, n));
                break;
        }
        for (BinderEffect.Seg seg : e.segs) seg.brightness = BinderEffect.clamp(brightness, 1, 100);
        return e;
    }

    /** 旧覆盖在布局迁移时清掉，之后允许用户继续编辑保存新模板。 */
    static boolean isReplacedStyle(int style) {
        return false;
    }

    private static void applyTuning(BinderCustom.Template t, int brightness,
                                    int periodMs, int count) {
        if (t == null || t.segs.isEmpty()) return;
        int b = Math.max(1, Math.min(100, brightness));
        int baseCount = t.segs.get(0).count;
        int targetPeriod = Math.max(100, Math.min(3000, periodMs));
        int targetCount = Math.max(1, Math.min(50, count));
        for (BinderCustom.Segment seg : t.segs) {
            seg.brightness = b;
            if (seg.periodMs > 0) {
                seg.periodMs = (int) Math.max(100, Math.min(3000,
                        (long) seg.periodMs * targetPeriod / 2000));
            }
            if (baseCount > 0) {
                seg.count = (int) Math.max(1, Math.min(50,
                        (long) seg.count * targetCount / baseCount));
            }
        }
    }
}
