package com.monsterhalo;

/**
 * 免 root Binder 模式的基础光效。
 *
 * 只有官方 JSON 能表达的 strobe / marquee 两条路径；名称是产品层命名，
 * 不是底层 WorkMode 编号。这里不提供 Type 0–6、LASER、FLASH 或充电档位。
 */
final class BinderPresets {

    static final String[] NAMES = {
            "流光", "追逐", "双闪", "呼吸", "方波", "彗星", "交替", "星澜",
            "落日", "月汐", "森语", "樱粉", "云岫", "熔金", "薄荷", "赛博",
            "岚影", "晨雾", "溪光", "流萤", "霁月", "极昼", "微澜", "雨幕",
            "清辉", "疏影", "游丝", "旋羽", "轻羽", "流霞", "漫雪", "露珠",
            "春汐", "碎星", "幽澜", "绯雾", "辰光", "夜雨", "霜月", "柔波",
            "蓝鲸", "浅川", "金鳞", "凝露", "白露", "暖沙", "桃夭", "归潮",
            "长夜", "缓潮", "静汐", "沉雾"
    };

    static final String[] HINTS = {
            "短周期流动 · 非 FLASH", "四灯依次追光", "两两交替", "四灯柔和明暗", "全亮全灭", "短闪长尾", "两组颜色轮换", "柔光追逐 · 星海起伏",
            "橙红金渐变", "四灯慢呼吸 · 潮汐", "绿青柠黄", "粉白玫红", "双灯轮闪 · 云雾", "金橙红", "薄荷白青", "青洋红紫",
            "追逐接呼吸 · 山岚", "柔光追逐 · 短停", "流光接追逐 · 清辉", "黄绿呼吸 · 连续", "双闪接追逐 · 疏影", "白青呼吸 · 连续", "呼吸转双闪 · 霞光", "冰蓝追逐 · 短停",
            "追逐接呼吸 · 雪落", "双闪接呼吸 · 深水", "粉紫追逐 · 短停", "蓝紫双闪 · 短停", "粉白呼吸 · 连续", "流光接双闪 · 晨曦", "呼吸接追逐转双闪 · 柔波", "绿白呼吸 · 连续",
            "青绿追逐 · 短停", "紫粉双闪 · 短停", "双闪接流光 · 浅川", "红紫呼吸 · 连续", "追逐接呼吸 · 露华", "夜雨呼吸 · 短双闪", "霜月双灯", "呼吸接双闪 · 暖沙",
            "蓝鲸长呼吸", "双闪接追逐 · 静汐", "金鳞追逐 · 双闪", "追逐转双闪接呼吸 · 绯云", "白露呼吸 · 追逐", "呼吸接流光接追逐 · 碧落", "桃夭慢呼吸", "归潮追逐 · 三段",
            "长呼吸 · 慢", "慢追逐 · 呼吸", "双闪接追逐接呼吸 · 澄雾", "慢呼吸 · 追逐"
    };

    static final int[] PREVIEW_MODES = {
            5, 5, 2, 1, 4, 5, 6,
            6, 1, 5, 5, 1, 4, 4, 2, 4, 6,
            5, 6, 1, 5, 1, 2, 5, 1, 6, 5, 2, 1, 5, 6, 1, 5, 2, 6, 1,
            5, 1, 2, 6, 1, 2, 5, 6, 1, 2, 1, 5,
            1, 5, 2, 1
    };

    /** 从这一项开始使用固定配色，不跟随四灯颜色。 */
    static final int FIXED_START = 7;
    /** 新增内置平滑光效从旧内置数量之后开始（前 19 个 + 后 12 个）。 */
    static final int NEW_START = 17;
    static final int NEW_COUNT = 35;

    /** 后 45 个创意配色的固定四色（ARGB）。 */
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
            {0xFF5B8CFF, 0xFFB26BFF, 0xFFFF7AD9, 0xFF7DF9FF}, // 星云
            {0xFF8FEFFF, 0xFFB6FFEA, 0xFFE8FFFF, 0xFF4FC3F7}, // 晨雾
            {0xFFFF9A6B, 0xFFFF5E7E, 0xFFC77DFF, 0xFFFFD166}, // 晚霞
            {0xFFFFF176, 0xFFB8FF6A, 0xFF69F0AE, 0xFFFFE082}, // 流萤
            {0xFF6C9BFF, 0xFFB388FF, 0xFFE1F5FE, 0xFF4DD0E1}, // 星轨
            {0xFFFFFFFF, 0xFFD7F9FF, 0xFFB3E5FC, 0xFF81D4FA}, // 极昼
            {0xFF0D1B4C, 0xFF1A237E, 0xFF3949AB, 0xFF00E5FF}, // 夜航
            {0xFF84FFFF, 0xFFB2EBF2, 0xFF4DD0E1, 0xFF0288D1}, // 雨幕
            {0xFF80DEEA, 0xFFB39DDB, 0xFFCE93D8, 0xFF4DB6AC}, // 雾海
            {0xFFFF8A80, 0xFFFFD180, 0xFF80CBC4, 0xFF82B1FF}, // 折光
            {0xFFFF80AB, 0xFFEA80FC, 0xFFB388FF, 0xFFFFD1DC}, // 游丝
            {0xFF82B1FF, 0xFFB388FF, 0xFF448AFF, 0xFFD1C4E9}, // 旋羽
            {0xFFFFF0F5, 0xFFFFC1E3, 0xFFFF8FB3, 0xFFFF5C8A}, // 轻羽
            {0xFF80FFDB, 0xFF64DFDF, 0xFF48BFE3, 0xFF56CFE1}, // 浮光
            {0xFFB0BEC5, 0xFF90CAF9, 0xFFE3F2FD, 0xFF4FC3F7}, // 月影
            {0xFFA5FFD6, 0xFFFFFFFF, 0xFF80FFDB, 0xFF00E5A8}, // 露珠
            {0xFF00E5C0, 0xFF00B8D4, 0xFF4DD0E1, 0xFFB2FFDA}, // 春汐
            {0xFFFF80AB, 0xFFEA80FC, 0xFFB388FF, 0xFFFFD6E0}, // 碎星
            {0xFF64FFDA, 0xFFB2FF59, 0xFF84FFFF, 0xFFC5E1A5}, // 青岚
            {0xFFFF5252, 0xFFD500F9, 0xFF7C4DFF, 0xFFFF8A80}, // 绯雾
            {0xFF9FA8DA, 0xFF80D8FF, 0xFFE1F5FE, 0xFF536DFE}, // 星河
            {0xFFB3E5FC, 0xFF4FC3F7, 0xFF01579B, 0xFF00E5FF}, // 夜雨
            {0xFFE0F7FA, 0xFFB2EBF2, 0xFF80DEEA, 0xFF4DD0E1}, // 霜月
            {0xFFFF5252, 0xFFFF6D00, 0xFFFFD600, 0xFFFF1744}, // 赤焰
            {0xFF0D47A1, 0xFF1976D2, 0xFF42A5F5, 0xFF80D8FF}, // 蓝鲸
            {0xFF8E24AA, 0xFF7B1FA2, 0xFFB388FF, 0xFF00E5FF}, // 紫电
            {0xFFFFD700, 0xFFFFAB00, 0xFFFF6D00, 0xFFFFF176}, // 金鳞
            {0xFF00C853, 0xFF00BFA5, 0xFFA5FFD6, 0xFF00E5FF}, // 青羽
            {0xFFFFFFFF, 0xFFE0F7FA, 0xFFB2EBF2, 0xFF80DEEA}, // 白露
            {0xFF1A237E, 0xFF283593, 0xFF00E5FF, 0xFF7C4DFF}, // 暗涌
            {0xFFFFB7C5, 0xFFFF8FB3, 0xFFFFE0EC, 0xFFFF5C8A}, // 桃夭
            {0xFF00BFA5, 0xFF00E5FF, 0xFF80D8FF, 0xFF2979FF}, // 归潮
            {0xFF0D1B4C, 0xFF1A237E, 0xFF5C6BC0, 0xFF00E5FF}, // 长夜
            {0xFF0077B6, 0xFF00B4D8, 0xFF90E0EF, 0xFF48CAE4}, // 缓潮
            {0xFF7B1FA2, 0xFFAD1457, 0xFFFFB74D, 0xFFFFF176}, // 迟光
            {0xFF00695C, 0xFF26A69A, 0xFF80CBC4, 0xFFB2DFDB}  // 沉雾
    };

    /** 35 个新增内置模块的默认模板：只用流光/追逐/双闪/呼吸，不含方波/彗星/交替。 */
    /** 前 7 个基础光效的固定代表渐变色；不随用户四灯颜色改变，方便一眼区分模块。 */
    private static final int[][] BASE_GRADIENTS = {
            {0xFFFF1744, 0xFFFF8A00, 0xFFFFD600},
            {0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF},
            {0xFFD500F9, 0xFFFF4081, 0xFFFFAB40},
            {0xFF00E676, 0xFF00BFA5, 0xFF00E5FF},
            {0xFFFFEA00, 0xFFFF6D00, 0xFFFF1744},
            {0xFF304FFE, 0xFF00B0FF, 0xFF00E5FF},
            {0xFFFF4081, 0xFF7C4DFF, 0xFF00E5FF}
    };

    /*
     * 第 8 个以后组合模板中，以“方波/彗星/交替”作底层的条目统一换成只使用前四种动作的新模板。前 7 个原始引擎保留。
     * 每个条目：{kind, periodMs, count, colorShift(保留字段), brightness}；kind 只用 0..3；新模板逐段使用同一套配色顺序。
     */
    private static final int[][][] SMOOTH_PATTERNS = {
            {{1, 1700, 12, 0, 90}, {3, 2300, 8, 0, 86}},
            {{3, 2200, 10, 0, 88}},
            {{2, 1500, 14, 1, 88}},
            {{1, 1200, 13, 0, 90}, {3, 2300, 8, 2, 84}},
            {{2, 2200, 16, 1, 88}, {1, 1500, 14, 1, 86}},
            {{3, 2800, 9, 0, 90}, {1, 1600, 14, 2, 84}},
            {{1, 900, 14, 0, 90}, {2, 1200, 16, 2, 86}},
            {{0, 2400, 12, 0, 88}, {1, 1500, 14, 1, 86}},
            {{2, 1600, 16, 0, 90}, {1, 1600, 14, 0, 86}, {3, 2100, 9, 0, 84}},
            {{3, 3000, 9, 0, 90}, {2, 1300, 16, 1, 86}},
            {{1, 1000, 14, 0, 90}, {3, 2300, 8, 2, 85}},
            {{2, 1800, 16, 1, 88}, {3, 2200, 10, 1, 84}},
            {{0, 2600, 13, 1, 88}, {2, 1400, 16, 1, 86}},
            {{3, 1300, 8, 0, 90}, {1, 1600, 14, 0, 86}, {2, 1200, 16, 0, 84}},
            {{2, 2000, 16, 0, 90}, {0, 1800, 12, 0, 86}},
            {{1, 800, 13, 0, 88}, {3, 2300, 8, 0, 86}, {2, 1200, 16, 0, 84}},
            {{3, 2700, 9, 0, 90}, {2, 1400, 16, 1, 86}},
            {{2, 1100, 16, 0, 90}, {1, 1600, 14, 1, 86}, {3, 2200, 9, 2, 84}},
            {{1, 1900, 14, 0, 90}, {2, 1200, 16, 1, 86}, {3, 2100, 9, 1, 84}},
            {{3, 2300, 9, 0, 90}, {0, 1800, 12, 0, 86}, {1, 1500, 14, 0, 84}},
            {{2, 1500, 16, 0, 90}, {1, 1600, 14, 0, 86}, {3, 2200, 9, 1, 84}}
    };

    static int[] gradientForStyle(int style) {
        int s = clampStyle(style);
        if (s < FIXED_START) return BASE_GRADIENTS[s].clone();
        int[] p = PALETTES[s - FIXED_START];
        return new int[]{p[0], p[2], p[3]};
    }

    private static final BinderCustom.Template[] NEW_TEMPLATES = buildNewTemplates();

    private static BinderCustom.Template[] buildNewTemplates() {
        BinderCustom.Template[] a = new BinderCustom.Template[NEW_COUNT];
        // 8 个单模板：动作相同也各自配不同速度/次数/颜色，不靠塞多段撑变化。
        a[0] = tpl(17, seg(1, 700, 30, 86, 10, 0));
        a[4] = tpl(21, seg(3, 1600, 12, 95, 14, 0));
        a[10] = tpl(27, seg(2, 500, 40, 86, 20, 0));
        a[13] = tpl(30, seg(6, 700, 30, 86, 23, 0));
        a[15] = tpl(32, seg(1, 450, 45, 84, 25, 0));
        a[16] = tpl(33, seg(2, 900, 20, 84, 26, 0));
        a[17] = tpl(34, seg(6, 480, 44, 86, 27, 0));
        a[18] = tpl(35, seg(3, 1000, 22, 88, 28, 0));
        // 7 个两段：不同动作，速度/段数拉开。
        a[1] = tpl(18, seg(6, 560, 40, 90, 11, 0), seg(1, 420, 45, 84, 11, 1));
        a[2] = tpl(19, seg(3, 1400, 14, 88, 12, 0), seg(2, 480, 40, 82, 12, 2));
        a[6] = tpl(23, seg(1, 430, 50, 84, 16, 0), seg(2, 760, 25, 80, 16, 1));
        a[7] = tpl(24, seg(3, 1300, 16, 85, 17, 0), seg(6, 520, 35, 82, 17, 2));
        a[9] = tpl(26, seg(1, 900, 22, 80, 19, 0), seg(3, 600, 28, 86, 19, 2));
        a[11] = tpl(28, seg(3, 1500, 14, 86, 21, 0), seg(1, 450, 40, 82, 21, 2));
        a[14] = tpl(31, seg(3, 900, 24, 86, 24, 0), seg(2, 520, 35, 80, 24, 1));
        // 3 个三段混搭。
        a[3] = tpl(20, seg(1, 400, 50, 84, 13, 0), seg(6, 700, 30, 80, 13, 1),
                seg(2, 500, 25, 86, 13, 2));
        a[5] = tpl(22, seg(2, 500, 45, 86, 15, 0), seg(6, 850, 24, 82, 15, 1),
                seg(1, 420, 40, 88, 15, 2));
        a[8] = tpl(25, seg(6, 500, 45, 88, 18, 0), seg(1, 750, 28, 82, 18, 1),
                seg(2, 430, 35, 84, 18, 2));
        // 1 个四段混搭。
        a[12] = tpl(29, seg(1, 520, 40, 88, 22, 0), seg(6, 1000, 20, 82, 22, 1),
                seg(3, 1400, 12, 84, 22, 3), seg(2, 600, 25, 82, 22, 2));
        // 追加 12 个：单模板/两段/三段混合，速度与配色各自独立。
        a[19] = tpl(36, seg(1, 600, 35, 88, 29, 0), seg(6, 900, 20, 82, 29, 2));
        a[20] = tpl(37, seg(3, 1200, 16, 86, 30, 0), seg(2, 450, 40, 84, 30, 1));
        a[21] = tpl(38, seg(2, 420, 45, 88, 31, 0));
        a[22] = tpl(39, seg(6, 500, 40, 90, 32, 0), seg(1, 380, 50, 84, 32, 1));
        a[23] = tpl(40, seg(3, 1700, 10, 94, 33, 0));
        a[24] = tpl(41, seg(2, 600, 35, 88, 34, 0), seg(6, 420, 45, 84, 34, 1),
                seg(3, 1100, 16, 86, 34, 2));
        a[25] = tpl(42, seg(1, 520, 40, 86, 35, 0), seg(2, 800, 25, 82, 35, 2));
        a[26] = tpl(43, seg(6, 900, 24, 86, 36, 0));
        a[27] = tpl(44, seg(3, 800, 30, 86, 37, 0), seg(1, 450, 35, 82, 37, 1));
        a[28] = tpl(45, seg(2, 480, 45, 86, 38, 0), seg(1, 650, 30, 84, 38, 1),
                seg(6, 1100, 18, 82, 38, 2));
        a[29] = tpl(46, seg(3, 1300, 14, 88, 39, 0));
        a[30] = tpl(47, seg(1, 700, 30, 86, 40, 0), seg(3, 1000, 20, 84, 40, 1),
                seg(2, 450, 35, 82, 40, 2));
        // 4 个慢速模块：长周期、低次数，只用前四种动作。
        a[31] = tpl(48, seg(3, 2600, 9, 88, 41, 0));
        a[32] = tpl(49, seg(1, 2000, 12, 84, 42, 0), seg(3, 2800, 7, 86, 42, 2));
        a[33] = tpl(50, seg(2, 1800, 12, 84, 43, 0), seg(6, 2400, 10, 82, 43, 1),
                seg(3, 3000, 8, 86, 43, 2));
        a[34] = tpl(51, seg(3, 3000, 8, 90, 44, 0), seg(1, 2000, 10, 80, 44, 1));
        for (int i = 0; i < a.length; i++) {
            if (smoothVariant(NEW_START + i) >= 0) {
                a[i] = smoothTemplate(NEW_START + i, null);
            }
        }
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
        t.name = NAMES[styleIndex];
        for (BinderCustom.Segment s : segs) if (s != null) t.segs.add(s);
        return t;
    }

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
     * 旧索引整体前移一位；旧的 0/1 都落到新的 0（流光）。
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
        if (s >= NEW_START && s < NAMES.length) {
            BinderCustom.Template t = NEW_TEMPLATES[s - NEW_START].copy();
            applyTuning(t, brightness, periodMs, count);
            return t;
        }
        int smooth = smoothVariant(s);
        if (smooth >= 0) {
            BinderCustom.Template t = smoothTemplate(s, userColors);
            applyTuning(t, brightness, periodMs, count);
            return t;
        }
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
        if (style < NEW_START && smoothVariant(style) >= 0) {
            BinderCustom.Template t = smoothTemplate(style, colors);
            applyTuning(t, brightness, period, n);
            return BinderCustom.build(t.name, t.segs);
        }
        if (style >= NEW_START && style < NAMES.length) {
            BinderCustom.Template t = NEW_TEMPLATES[style - NEW_START].copy();
            applyTuning(t, brightness, periodMs, count);
            BinderEffect e = BinderCustom.build(t.name, t.segs);
            return e;
        }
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

    /** 第 8 个以后组合模板的替换位置；-1 表示保留（前 7 个原始引擎也保留）。 */
    static boolean isReplacedStyle(int style) {
        return smoothVariant(style) >= 0;
    }

    private static int smoothVariant(int style) {
        switch (style) {
            case 7: return 3;
            case 9: return 4;
            case 12: return 5;
            case 16: return 6;
            case 18: return 7;
            case 20: return 8;
            case 22: return 9;
            case 24: return 10;
            case 25: return 11;
            case 29: return 12;
            case 30: return 13;
            case 34: return 14;
            case 36: return 15;
            case 39: return 16;
            case 41: return 17;
            case 43: return 18;
            case 45: return 19;
            case 50: return 20;
            default: return -1;
        }
    }

    private static BinderCustom.Template smoothTemplate(int style, int[] userColors) {
        int v = smoothVariant(style);
        if (v < 0) return null;
        BinderCustom.Template t = new BinderCustom.Template();
        t.name = Lang.tr(NAMES[clampStyle(style)]);
        int[] base = colorsForStyle(style, userColors);
        for (int[] p : SMOOTH_PATTERNS[v]) {
            BinderCustom.Segment seg = new BinderCustom.Segment();
            seg.kind = p[0];
            seg.periodMs = p[1];
            seg.count = p[2];
            seg.brightness = p[4];
            seg.colors = rotateColors(base, 0);
            t.segs.add(seg);
        }
        return t;
    }

    private static int[] rotateColors(int[] base, int shift) {
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) out[i] = base[(i + shift) & 3];
        return out;
    }

    /**
     * 新模板的段自带不同周期/次数；以第一段为基准等比缩放，
     * 让速度和次数滑杆生效，同时保留段间节奏比例。
     */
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
