package com.monsterhalo;

/**
 * 免 root Binder 模式的基础光效。
 *
 * 只有官方 JSON 能表达的 strobe / marquee 两条路径；名称是产品层命名，
 * 不是底层 WorkMode 编号。这里不提供 Type 0–6、LASER、FLASH 或充电档位。
 */
final class BinderPresets {

    static final String[] NAMES = {
            "频闪", "追逐", "双闪", "呼吸",
            "方波", "彗星", "交替",
            "霓虹", "落日", "冰川", "森语", "樱粉",
            "紫夜", "熔金", "薄荷", "赛博", "星云"
    };

    static final String[] HINTS = {
            "短周期流动 · 非 FLASH", "四灯依次追光", "两两交替",
            "四灯柔和明暗", "全亮全灭", "短闪长尾",
            "两组颜色轮换",
            "紫青黄撞色", "橙红金渐变", "冰蓝青白", "绿青柠黄", "粉白玫红",
            "深紫电光", "金橙红", "薄荷白青", "青洋红紫", "蓝紫粉青"
    };

    static final int[] PREVIEW_MODES = {
            4, 5, 2, 1, 4, 5, 6,
            6, 1, 5, 5, 1, 4, 4, 2, 4, 6
    };

    /** 从这一项开始使用固定配色，不跟随四灯颜色。 */
    static final int FIXED_START = 7;

    /** 后 10 个创意配色的固定四色（ARGB）。 */
    private static final int[][] PALETTES = {
            {0xFFFF2BD6, 0xFF00E5FF, 0xFFB6FF3C, 0xFF8B5CFF}, // 霓虹
            {0xFFFF6B35, 0xFFFF2D55, 0xFFFFC145, 0xFF9B30FF}, // 落日
            {0xFF7FFFD4, 0xFF00D4FF, 0xFFE8FBFF, 0xFF4D7CFF}, // 冰川
            {0xFF39D353, 0xFF9BE15D, 0xFFFFE066, 0xFF00C2A8}, // 森语
            {0xFFFF8FB3, 0xFFFFC2D6, 0xFFFFF0F5, 0xFFFF5C8A}, // 樱粉
            {0xFF7B2FF7, 0xFFB16CFF, 0xFFE0C3FF, 0xFF4A00E0}, // 紫夜
            {0xFFFFD700, 0xFFFF8C00, 0xFFFF4500, 0xFFB22222}, // 熔金
            {0xFF98FF98, 0xFF00FFC6, 0xFFF0FFF0, 0xFFB8FFF0}, // 薄荷
            {0xFF00F0FF, 0xFFFF00A8, 0xFF6C00FF, 0xFF00FF85}, // 赛博
            {0xFF5B8CFF, 0xFFB26BFF, 0xFFFF7AD9, 0xFF7DF9FF}  // 星云
    };

    private BinderPresets() {
    }

    static int clampStyle(int style) {
        return Math.max(0, Math.min(NAMES.length - 1, style));
    }

    static boolean isFixedPalette(int style) {
        return clampStyle(style) >= FIXED_START;
    }

    static int[] colorsForStyle(int style, int[] userColors) {
        int s = clampStyle(style);
        if (s >= FIXED_START) {
            int[] p = PALETTES[s - FIXED_START];
            int[] out = new int[4];
            System.arraycopy(p, 0, out, 0, 4);
            return out;
        }
        return BinderEffect.copyColors(userColors);
    }

    /**
     * v26.0-beta1 的 0 号是伪“常亮”（60 秒 strobe），已删除。
     * 旧索引整体前移一位；旧的 0/1 都落到新的 0（频闪）。
     */
    static int migrateV1Style(int oldStyle) {
        if (oldStyle <= 0) return 0;
        return oldStyle - 1;
    }

    /**
     * v3 删除了「心跳」（旧索引 7），历史数据并到 3（呼吸）。
     * version 传保存时的 style_version；v1 先整体前移一位再处理心跳。
     */
    static int migrateStyle(int oldStyle, int version) {
        int style = oldStyle;
        if (version <= 1) style = migrateV1Style(style);
        if (version <= 2 && style == 7) style = 3;
        return clampStyle(style);
    }

    /** 内置样式对应的可编辑模板：动作、固定/跟随配色、当前周期/次数/亮度。 */
    static BinderCustom.Template templateForStyle(int styleIndex, int[] userColors,
                                                  int brightness, int periodMs, int count) {
        int s = clampStyle(styleIndex);
        BinderCustom.Template t = new BinderCustom.Template();
        BinderCustom.Segment seg = new BinderCustom.Segment();
        // 0..6 与 BinderCustom.kind 的 7 种基础动作一一对应；7..16 按实际 marquee/strobe 落点。
        int[] kinds = {0, 1, 2, 3, 4, 5, 6, 6, 3, 5, 1, 3, 4, 0, 2, 0, 6};
        seg.kind = kinds[s];
        seg.periodMs = Math.max(100, Math.min(3000, periodMs));
        seg.count = Math.max(1, Math.min(50, count));
        seg.brightness = Math.max(1, Math.min(100, brightness));
        seg.colors = colorsForStyle(s, userColors);
        t.segs.add(seg);
        t.name = Lang.tr(NAMES[s]);
        return t;
    }

    static BinderEffect create(int styleIndex, int[] colors, int brightness,
                               int periodMs, int count) {
        int style = clampStyle(styleIndex);
        int period = Math.max(100, Math.min(3000, periodMs));
        int n = Math.max(1, Math.min(50, count));
        int[] c = colorsForStyle(style, colors);
        BinderEffect e;

        switch (style) {
            case 0:
                e = BinderEffect.of("strobe",
                        BinderEffect.strobe(c, period, n));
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
                e = BinderEffect.of("breathe",
                        BinderEffect.breathe(c, period, n));
                break;
            case 4:
                e = BinderEffect.of("square",
                        BinderEffect.marquee(BinderEffect.M_SQUARE, c, period, n));
                break;
            case 5:
                e = BinderEffect.of("comet",
                        BinderEffect.marquee(BinderEffect.M_COMET, c, period, n));
                break;
            case 6:
                e = BinderEffect.of("alt_flow",
                        BinderEffect.marquee(BinderEffect.M_ALT, c, period, n));
                break;
            case 7:
                e = BinderEffect.of("neon",
                        BinderEffect.marquee(BinderEffect.M_ALT, c, period, n));
                break;
            case 8:
                e = BinderEffect.of("sunset",
                        BinderEffect.breathe(c, period, n));
                break;
            case 9:
                e = BinderEffect.of("glacier",
                        BinderEffect.marquee(BinderEffect.M_COMET, c, period, n));
                break;
            case 10:
                e = BinderEffect.of("forest",
                        BinderEffect.marquee(BinderEffect.M_CHASE, c, period, n));
                break;
            case 11:
                e = BinderEffect.of("sakura",
                        BinderEffect.breathe(c, period, n));
                break;
            case 12:
                e = BinderEffect.of("violet",
                        BinderEffect.marquee(BinderEffect.M_SQUARE, c, period, n));
                break;
            case 13:
                e = BinderEffect.of("gold",
                        BinderEffect.strobe(c, period, n));
                break;
            case 14:
                e = BinderEffect.of("mint",
                        BinderEffect.marquee(BinderEffect.M_PAIR, c, period, n));
                break;
            case 15:
                e = BinderEffect.of("cyber",
                        BinderEffect.strobe(c, period, n));
                break;
            case 16:
                e = BinderEffect.of("nebula",
                        BinderEffect.marquee(BinderEffect.M_ALT, c, period, n));
                break;
            default:
                e = BinderEffect.of("strobe",
                        BinderEffect.strobe(c, period, n));
                break;
        }

        for (BinderEffect.Seg s : e.segs) {
            s.brightness = BinderEffect.clamp(brightness, 1, 100);
        }
        return e;
    }
}
