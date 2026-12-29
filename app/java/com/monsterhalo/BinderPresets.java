package com.monsterhalo;

/**
 * 免 root Binder 模式的基础光效。
 *
 * 24 个内置模板只用流光/追逐/交替，少量呼吸；全部使用高对比固定四色，
 * 每个模板的基准速度彼此不同，避免像换皮。
 */
final class BinderPresets {

    static final String[] NAMES = {
            "流光", "追逐", "双闪", "呼吸", "方波", "彗星", "交替",
            "霓虹爆闪", "紫电爆闪", "赤焰爆闪", "冰火爆闪",
            "极光追逐", "海啸追逐", "蜜桃追逐", "冰蓝追逐", "紫电追逐", "熔岩追逐", "星云追逐",
            "霓虹交替", "电光交替", "冰火交替", "赛博交替", "日落交替",
            "呼吸·霓虹", "呼吸·深海", "呼吸·极光", "呼吸·熔岩",
            "幻彩流光", "极昼流光", "毒液流光", "星火流光"
    };

    static final String[] HINTS = {
            "短周期流动 · 非 FLASH", "四灯依次追光", "两两交替", "四灯柔和明暗", "全亮全灭", "短闪长尾", "两组颜色轮换",
            "红青黄品红 · 高速爆闪", "紫黄青红 · 高速爆闪", "白红橙蓝 · 高速爆闪", "青橙白红 · 高速爆闪",
            "绿红黄紫 · 慢速追逐", "青白橙红 · 中速追逐", "粉黄青绿 · 中速追逐", "浅蓝白橙红 · 中速追逐",
            "紫黄青红 · 中慢追逐", "红黄白青 · 中慢追逐", "粉青黄绿 · 慢速追逐",
            "青品红白黄 · 中速交替", "红青黄绿 · 中速交替", "蓝橙白绿 · 中速交替", "青品红黄绿 · 慢速交替", "红绿蓝白 · 慢速交替",
            "品红青黄白 · 低速呼吸", "青白橙紫 · 低速呼吸", "绿品红黄白 · 低速呼吸", "红橙黄青 · 低速呼吸",
            "红绿蓝黄 · 慢速流光", "白黄青红 · 快速流光", "绿紫白青 · 中速流光", "白橙红青 · 中快速流光"
    };

    static final int[] PREVIEW_MODES = {
            5, 5, 2, 1, 4, 5, 6,
            5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
            6, 6, 6, 6, 6,
            1, 1, 1, 1,
            5, 5, 5, 5
    };

    static final int FIXED_START = 7;
    static final int NEW_START = 7;
    static final int NEW_COUNT = 24;

    private static final int[][] BASE_GRADIENTS = {
            {0xFFFF1744, 0xFFFF8A00, 0xFFFFD600},
            {0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF},
            {0xFFD500F9, 0xFFFF4081, 0xFFFFAB40},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF},
            {0xFFFFEA00, 0xFFFF6D00, 0xFFFF1744},
            {0xFF304FFE, 0xFF00B0FF, 0xFF00E5FF},
            {0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF}
    };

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
            {0xFF00F0FF, 0xFFFF00A8, 0xFFFFFFFF, 0xFFFFE600},
            {0xFFFF3D00, 0xFF00E5FF, 0xFFFFE600, 0xFF00FF66},
            {0xFF2962FF, 0xFFFF6D00, 0xFFFFFFFF, 0xFF00FF66},
            {0xFF00E5FF, 0xFFFF00A8, 0xFFFFE600, 0xFF7CFF00},
            {0xFFFF1744, 0xFF00E676, 0xFF2962FF, 0xFFFFFFFF},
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
        a[0] = tpl(0, seg(0, 120, 40, 100, 0, 0));
        a[1] = tpl(1, seg(0, 160, 45, 100, 1, 0));
        a[2] = tpl(2, seg(0, 200, 40, 100, 2, 1));
        a[3] = tpl(3, seg(0, 260, 35, 100, 3, 0));
        a[4] = tpl(4, seg(1, 320, 30, 96, 4, 0), seg(0, 160, 30, 100, 4, 1));
        a[5] = tpl(5, seg(1, 400, 28, 96, 5, 0));
        a[6] = tpl(6, seg(1, 480, 24, 96, 6, 0));
        a[7] = tpl(7, seg(1, 560, 22, 96, 7, 0));
        a[8] = tpl(8, seg(1, 650, 20, 96, 8, 0), seg(6, 420, 24, 92, 8, 2));
        a[9] = tpl(9, seg(1, 750, 18, 96, 9, 0));
        a[10] = tpl(10, seg(1, 850, 16, 96, 10, 0));
        a[11] = tpl(11, seg(6, 950, 18, 96, 11, 0));
        a[12] = tpl(12, seg(6, 1100, 16, 94, 12, 0));
        a[13] = tpl(13, seg(6, 1300, 14, 94, 13, 0), seg(1, 700, 20, 96, 13, 1));
        a[14] = tpl(14, seg(6, 1500, 12, 94, 14, 0));
        a[15] = tpl(15, seg(6, 1700, 10, 94, 15, 0));
        a[16] = tpl(16, seg(3, 1900, 8, 90, 16, 0));
        a[17] = tpl(17, seg(3, 2100, 8, 90, 17, 0));
        a[18] = tpl(18, seg(3, 2400, 7, 90, 18, 0));
        a[19] = tpl(19, seg(3, 2700, 6, 90, 19, 0));
        a[20] = tpl(20, seg(0, 3000, 20, 92, 20, 0));
        a[21] = tpl(21, seg(0, 350, 40, 100, 21, 0));
        a[22] = tpl(22, seg(0, 700, 30, 96, 22, 0), seg(3, 1700, 10, 88, 22, 2));
        a[23] = tpl(23, seg(0, 1000, 24, 94, 23, 0));
        return a;
    }

    private static BinderCustom.Segment seg(int kind, int periodMs, int count,
                                             int brightness, int paletteIndex, int shift) {
        BinderCustom.Segment s = new BinderCustom.Segment();
        s.kind = kind;
        s.periodMs = periodMs;
        s.count = count;
        s.brightness = brightness;
        int[] p = PALETTES[paletteIndex];
        s.colors = new int[4];
        for (int i = 0; i < 4; i++) s.colors[i] = p[(i + shift) & 3];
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
        int s = clampStyle(style);
        if (s < FIXED_START) {
            return BASE_GRADIENTS[s].clone();
        }
        int[] p = PALETTES[s - NEW_START];
        return new int[]{p[0], p[1], p[3]};
    }

    static int clampStyle(int style) {
        return Math.max(0, Math.min(NAMES.length - 1, style));
    }

    static boolean isFixedPalette(int style) {
        return clampStyle(style) >= FIXED_START;
    }

    static int[] colorsForStyle(int style, int[] userColors) {
        int s = clampStyle(style);
        if (s < FIXED_START) {
            return BinderEffect.copyColors(userColors);
        }
        return PALETTES[s - NEW_START].clone();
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
        return NEW_START + ((style - NEW_START) % NEW_COUNT);
    }

    static BinderCustom.Template templateForStyle(int styleIndex, int[] userColors,
                                                  int brightness, int periodMs, int count) {
        int s = Math.max(NEW_START, styleIndex) - NEW_START;
        s = Math.max(0, Math.min(TEMPLATES.length - 1, s));
        BinderCustom.Template t = TEMPLATES[s].copy();
        applyTuning(t, brightness, periodMs, count);
        return t;
    }

    static BinderEffect create(int styleIndex, int[] colors, int brightness,
                               int periodMs, int count) {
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

    /** 新模板列表全部替换旧内容，旧的内置覆盖不再沿用。 */
    static boolean isReplacedStyle(int style) {
        return style >= NEW_START && style < NAMES.length;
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
