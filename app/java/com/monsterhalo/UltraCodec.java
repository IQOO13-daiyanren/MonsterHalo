package com.monsterhalo;

/**
 * 「自定义 Ultra！」(custom_plus) 的 7 行 prefs 格式：纯解析 / 格式化。
 *
 * 312 包 +292 在驱动里是 led_custom_config.fallback 的配置 id，不是循环次数；
 * 只有 -1 才走正常 Type 分发。本类始终写 -1；读取旧数据时兼容旧 App 写的
 * -1..999，但不会保留这个字段，更不会把它当循环次数。
 */
public final class UltraCodec {
    /** 312 包 +292 正常 Type 分发固定值。 */
    public static final int PACKET_REPEAT = -1;
    /** 旧 App 曾写入的循环字段范围；只为读旧数据，不写回。 */
    public static final int LEGACY_REPEAT_MIN = -1;
    public static final int LEGACY_REPEAT_MAX = 999;
    /** 控制值范围：0=持续循环，1–255=有限。 */
    public static final int CONTROL_MIN = 0;
    public static final int CONTROL_MAX = 255;
    /** Ultra 合并后的 4 个类型。 */
    public static final int[] TYPES = {0, 1, 4, 6};

    public static final class Fx {
        public int type = 4;
        public int[] colors = new int[]{0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
        public int[] bright = new int[]{100, 100, 100, 100};
        public int offMask = 0;
        public int[][] tl = new int[][]{{250, 250, 250, 250}, {250, 250, 250, 250},
                {250, 250, 250, 250}, {250, 250, 250, 250}};
        public int[] ul = new int[]{0, 0, 0, 0};
        public int tt = 0;

        public Fx copy() {
            Fx c = new Fx();
            c.type = type;
            c.colors = colors.clone();
            c.bright = bright.clone();
            c.offMask = offMask;
            c.tl = new int[4][4];
            for (int i = 0; i < 4; i++) System.arraycopy(tl[i], 0, c.tl[i], 0, 4);
            c.ul = ul.clone();
            c.tt = tt;
            return c;
        }
    }

    private UltraCodec() {
    }

    /** 旧 Type 2/3/5 合并到 1/4/6；旧大数按真实硬件收下的字节折算，INT_MAX 视为旧的“无限”迁成 0。 */
    public static void normalize(int[] type, int[] tt) {
        int t = type[0];
        int v = tt[0];
        if (t == 2) {
            t = 1;
        } else if (t == 3) {
            t = 4;
            v = 0;
        } else if (t == 5) {
            t = 6;
            v = 0;
        }
        if (t == 0) {
            v = 0;
        } else if (t == 1) {
            if (v == Integer.MAX_VALUE) v = 0;
            else if (v > CONTROL_MAX) v = CONTROL_MAX;
        } else if (t == 4 || t == 6) {
            if (v == Integer.MAX_VALUE) v = 0;
            else v &= 0xFF;
        }
        type[0] = t;
        tt[0] = v;
    }

    /** 7 行格式；第 0 行第 3 个字段固定 -1（正常 Type 分发），不是循环次数。 */
    public static String format(Fx p) {
        int[] type = {p.type};
        int[] tt = {p.tt};
        normalize(type, tt);
        StringBuilder sb = new StringBuilder();
        sb.append(type[0]).append(',').append(tt[0]).append(',')
                .append(PACKET_REPEAT).append(',').append(p.offMask).append(';');
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format("%08X", p.colors[i]));
        }
        sb.append(';');
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            sb.append(p.bright[i]);
        }
        for (int lamp = 0; lamp < 4; lamp++) {
            sb.append(';');
            for (int j = 0; j < 4; j++) {
                if (j > 0) sb.append(',');
                sb.append(p.tl[lamp][j]);
            }
            sb.append(',').append(p.ul[lamp]);
        }
        return sb.toString();
    }

    public static boolean parse(String s, Fx out) {
        if (s == null || s.length() == 0) return false;
        String[] rows = s.split(";");
        if (rows.length != 7) return false;
        try {
            String[] f0 = rows[0].split(",", -1);
            if (f0.length != 4) return false;
            int type = Integer.parseInt(f0[0].trim());
            int tt = Integer.parseInt(f0[1].trim());
            int legacyRepeat = Integer.parseInt(f0[2].trim());
            int offMask = Integer.parseInt(f0[3].trim());
            if (type < 0 || type > 6) return false;
            if (tt < 0) return false;
            // 旧数据的第三字段可能不是 -1；接受旧范围但丢弃，不再当循环次数。
            if (legacyRepeat < LEGACY_REPEAT_MIN || legacyRepeat > LEGACY_REPEAT_MAX) return false;
            if (offMask < 0 || offMask > 15) return false;
            int[] ntype = {type};
            int[] ntt = {tt};
            normalize(ntype, ntt);
            out.type = ntype[0];
            out.tt = ntt[0];
            out.offMask = offMask;

            String[] f1 = rows[1].split(",", -1);
            if (f1.length != 4) return false;
            for (int i = 0; i < 4; i++) {
                long c = Long.parseLong(f1[i].trim(), 16);
                if (c < 0 || c > 0xFFFFFFFFL) return false;
                out.colors[i] = (int) c;
            }
            String[] f2 = rows[2].split(",", -1);
            if (f2.length != 4) return false;
            for (int i = 0; i < 4; i++) {
                int b = Integer.parseInt(f2[i].trim());
                if (b < 0 || b > 100) return false;
                out.bright[i] = b;
            }
            for (int lamp = 0; lamp < 4; lamp++) {
                String[] fl = rows[3 + lamp].split(",", -1);
                if (fl.length != 5) return false;
                for (int j = 0; j < 4; j++) {
                    int v = Integer.parseInt(fl[j].trim());
                    if (v < 0 || v > 60000) return false;
                    out.tl[lamp][j] = v;
                }
                int off = Integer.parseInt(fl[4].trim());
                if (off < 0 || off > 60000) return false;
                out.ul[lamp] = off;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
