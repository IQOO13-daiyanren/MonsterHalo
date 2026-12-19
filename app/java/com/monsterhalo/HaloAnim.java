package com.monsterhalo;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 实时动画的纯 Java 规格、控制文件编解码与预览帧公式。
 *
 * 和 root 执行器侧 src/halo_anim.h（HALOANIM 1）保持同一套约定：
 *   - 控制文件放在 App 外部私有目录 files/halo_anim，App 写 .tmp 后 rename；
 *   - 灯位数据通道：0=右上、1=左上、2=左下、3=右下；
 *   - 物理顺时针环序：左上(1) -> 右上(0) -> 右下(3) -> 左下(2)；
 *   - 预览帧与执行器逐帧公式一致（RGB 每通道压到 200，A = 原 A × bright% × 包络%）。
 *
 * 本类不依赖 Android，供 AnimationActivity、HaloPreview 和单测共用。
 */
public final class HaloAnim {

    // ---- 图案 ----
    public static final int PATTERN_GRADIENT = 0;
    public static final int PATTERN_CHASE = 1;
    public static final int PATTERN_TRAIL = 2;
    public static final int PATTERN_STEP = 3;
    public static final int PATTERN_BREATHE2 = 4;
    public static final int PATTERN_COUNT = 5;

    /** 写入控制文件和状态 anim_pattern 的固定字符串（与执行器一致）。 */
    public static final String[] PATTERN_KEYS = {
            "gradient", "chase", "trail", "step", "breathe2"
    };
    /** 界面显示名。 */
    public static final String[] PATTERN_NAMES = {
            "渐变流转", "四灯追光", "拖尾", "逐格点亮", "双色呼吸"
    };

    // ---- 参数范围（与执行器一致） ----
    public static final int SPEED_MIN = 100;
    public static final int SPEED_MAX = 30000;
    public static final int SPEED_DEFAULT = 2000;
    public static final int BRIGHT_MIN = 0;
    public static final int BRIGHT_MAX = 100;
    public static final int BRIGHT_DEFAULT = 100;

    /** 控制文件里 rev 允许的范围（执行器按 int32 解析；不要用 epoch 毫秒）。 */
    public static final int REV_MAX = 2147483647;

    public static final int FILE_VERSION = 1;
    public static final int MAX_BYTES = 4096;

    /** 数据通道下标：0=右上、1=左上、2=左下、3=右下。 */
    public static final int[] DISPLAY_ORDER = {1, 0, 2, 3};
    public static final int[] RING_ORDER = {1, 0, 3, 2};
    public static final String[] LAMP_NAMES = {"左上", "右上", "左下", "右下"};

    public static final int[] DEFAULT_COLORS = {
            0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF
    };

    /** 状态错误码（与执行器 anim_err 一致）。 */
    public static final int ERR_OK = 0;
    public static final int ERR_MISSING = 1;
    public static final int ERR_FORMAT = 2;
    public static final int ERR_PATTERN = 3;
    public static final int ERR_VERSION = 4;
    public static final int ERR_SEND = 5;
    public static final int ERR_TOO_BIG = 6;
    public static final int ERR_SUPPRESSED = 7;

    // ---- 数据字段 ----
    public boolean on;
    public int pattern = PATTERN_GRADIENT;
    public int speedMs = SPEED_DEFAULT;
    public int bright = BRIGHT_DEFAULT;
    public int[] colors = DEFAULT_COLORS.clone();
    public long rev = 0L;

    public HaloAnim() {
    }

    public HaloAnim copy() {
        HaloAnim c = new HaloAnim();
        c.on = on;
        c.pattern = pattern;
        c.speedMs = speedMs;
        c.bright = bright;
        c.colors = colors == null ? DEFAULT_COLORS.clone() : colors.clone();
        c.rev = rev;
        return c;
    }

    /** 逐项钳制到执行器认可的范围内。 */
    public void normalize() {
        if (pattern < 0 || pattern >= PATTERN_COUNT) pattern = PATTERN_GRADIENT;
        if (speedMs < SPEED_MIN) speedMs = SPEED_MIN;
        if (speedMs > SPEED_MAX) speedMs = SPEED_MAX;
        if (bright < BRIGHT_MIN) bright = BRIGHT_MIN;
        if (bright > BRIGHT_MAX) bright = BRIGHT_MAX;
        if (rev < 0) rev = 0;
        if (rev > REV_MAX) rev = REV_MAX;
        if (colors == null) {
            colors = DEFAULT_COLORS.clone();
        } else if (colors.length != 4) {
            int[] n = DEFAULT_COLORS.clone();
            System.arraycopy(colors, 0, n, 0, Math.min(colors.length, 4));
            colors = n;
        }
    }

    public static HaloAnim defaults() {
        HaloAnim s = new HaloAnim();
        s.normalize();
        return s;
    }

    // ---- 图案名字 ----

    /** 名字或 "0".."4" -> 下标；不合法返回 -1。 */
    public static int patternFrom(String s) {
        if (s == null) return -1;
        String v = s.trim();
        for (int i = 0; i < PATTERN_COUNT; i++) {
            if (PATTERN_KEYS[i].equals(v)) return i;
        }
        if (v.length() == 1 && v.charAt(0) >= '0' && v.charAt(0) <= '9') {
            int n = v.charAt(0) - '0';
            return n < PATTERN_COUNT ? n : -1;
        }
        return -1;
    }

    public static String patternKey(int pattern) {
        if (pattern < 0 || pattern >= PATTERN_COUNT) return "";
        return PATTERN_KEYS[pattern];
    }

    public static String patternName(int pattern) {
        if (pattern < 0 || pattern >= PATTERN_COUNT) return "实时动画";
        return PATTERN_NAMES[pattern];
    }

    /** 状态里的 anim_pattern（字符串）-> 界面名；未知/空返回 "实时动画"。 */
    public static String patternNameOf(String raw) {
        int p = patternFrom(raw);
        return p < 0 ? "实时动画" : PATTERN_NAMES[p];
    }

    /** 执行器 anim_err 的用户可见说明。 */
    public static String errText(int err) {
        switch (err) {
            case ERR_OK:
                return "";
            case ERR_MISSING:
                return "控制文件被移除，动画已停止（已恢复原有灯效）";
            case ERR_FORMAT:
                return "控制文件格式异常，执行器沿用上一份有效设置";
            case ERR_PATTERN:
                return "图案无法识别，执行器沿用上一份有效设置";
            case ERR_VERSION:
                return "动画控制文件版本不受支持，执行器沿用上一份有效设置";
            case ERR_SEND:
                return "灯效下发失败，请检查执行器状态或 root 授权";
            case ERR_TOO_BIG:
                return "控制文件过大，执行器沿用上一份有效设置";
            case ERR_SUPPRESSED:
                return "光环已关闭，动画被压制";
            default:
                return "未知动画状态（" + err + "）";
        }
    }

    // ---- 控制文件 ----

    /** 生成 HALOANIM 1 文本；保证各字段合法。 */
    public String format() {
        normalize();
        StringBuilder sb = new StringBuilder(192);
        sb.append("HALOANIM ").append(FILE_VERSION).append('\n');
        sb.append("rev=").append(rev).append('\n');
        sb.append("on=").append(on ? 1 : 0).append('\n');
        sb.append("pattern=").append(patternKey(pattern)).append('\n');
        sb.append("speed_ms=").append(speedMs).append('\n');
        sb.append("bright=").append(bright).append('\n');
        for (int i = 0; i < 4; i++) {
            sb.append('c').append(i).append('=')
                    .append(String.format(Locale.US, "%08X", colors[i])).append('\n');
        }
        return sb.toString();
    }

    /**
     * 解析 HALOANIM 1 文本；未知键忽略，已知键非法/版本不符/超过 4096 字节返回 null。
     * 与执行器解析保持同样的钳制规则（speed 100..30000、bright 0..100、rev 0..int32）。
     */
    public static HaloAnim parse(String text) {
        if (text == null) return null;
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) return null;
        if (text.length() == 0) return null;
        HaloAnim s = new HaloAnim();
        boolean hasHeader = false;
        String[] lines = text.split("\r\n|\n|\r", -1);
        for (String raw : lines) {
            if (raw.length() >= 256) return null; // 执行器单行上限 255 字节
            String line = raw.trim();
            if (line.length() == 0 || line.charAt(0) == '#') continue;
            if (!hasHeader) {
                int hash = line.indexOf('#');
                String head = hash >= 0 ? line.substring(0, hash).trim() : line;
                String[] tok = head.split("\\s+");
                if (tok.length < 2 || !"HALOANIM".equals(tok[0])) return null;
                if (!"1".equals(tok[1])) return null;
                hasHeader = true;
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) return null;
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            if (key.length() == 0) return null;
            if ("on".equals(key)) {
                long v = parseIntRange(val, 0, 1);
                if (v < 0) return null;
                s.on = v == 1;
            } else if ("pattern".equals(key)) {
                int p = patternFrom(val);
                if (p < 0) return null;
                s.pattern = p;
            } else if ("speed_ms".equals(key)) {
                long v = parseLong(val);
                if (v == Long.MIN_VALUE) return null;
                if (v < SPEED_MIN) v = SPEED_MIN;
                if (v > SPEED_MAX) v = SPEED_MAX;
                s.speedMs = (int) v;
            } else if ("bright".equals(key)) {
                long v = parseLong(val);
                if (v == Long.MIN_VALUE) return null;
                if (v < BRIGHT_MIN) v = BRIGHT_MIN;
                if (v > BRIGHT_MAX) v = BRIGHT_MAX;
                s.bright = (int) v;
            } else if ("rev".equals(key)) {
                long v = parseIntRange(val, 0L, REV_MAX);
                if (v < 0) return null;
                s.rev = v;
            } else if (key.length() == 2 && key.charAt(0) == 'c'
                    && key.charAt(1) >= '0' && key.charAt(1) <= '3') {
                long c = parseColor(val);
                if (c < 0) return null;
                s.colors[key.charAt(1) - '0'] = (int) c;
            }
            // 未知键忽略（向前兼容）
        }
        if (!hasHeader) return null;
        s.normalize();
        return s;
    }

    private static long parseLong(String s) {
        if (s == null || s.length() == 0) return Long.MIN_VALUE;
        int i = 0;
        if (s.charAt(0) == '+') i = 1;
        if (i >= s.length()) return Long.MIN_VALUE;
        for (int k = i; k < s.length(); k++) {
            char c = s.charAt(k);
            if (c < '0' || c > '9') return Long.MIN_VALUE;
        }
        try {
            return Long.parseLong(s.substring(i));
        } catch (NumberFormatException e) {
            return Long.MIN_VALUE;
        }
    }

    private static long parseIntRange(String s, long min, long max) {
        long v = parseLong(s);
        if (v < min || v > max) return Long.MIN_VALUE;
        return v;
    }

    /** 6 位 RGB（补 FF）或 8 位 ARGB；非法返回 -1（合法颜色范围 0..0xFFFFFFFF）。 */
    private static long parseColor(String s) {
        if (s == null) return -1L;
        int n = s.length();
        if (n != 6 && n != 8) return -1L;
        long v = 0;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            int h;
            if (c >= '0' && c <= '9') h = c - '0';
            else if (c >= 'a' && c <= 'f') h = c - 'a' + 10;
            else if (c >= 'A' && c <= 'F') h = c - 'A' + 10;
            else return -1L;
            v = (v << 4) | h;
        }
        if (n == 6) v |= 0xFF000000L;
        return v;
    }

    // ---- 预览帧公式（与 src/halo_anim.h 的 halo_anim_frame 同源） ----

    private static final long Q = 65536L;

    /** 把 ARGB 的 RGB 压到 200，A 乘 bright% 与包络 env%（0..100）。 */
    public static int applyColor(int argb, int bright, int env) {
        if (bright < 0) bright = 0;
        if (bright > 100) bright = 100;
        if (env < 0) env = 0;
        if (env > 100) env = 100;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        if (r > 200) r = 200;
        if (g > 200) g = 200;
        if (b > 200) b = 200;
        int a2 = a * bright * env / 10000;
        if (a2 < 0) a2 = 0;
        if (a2 > 255) a2 = 255;
        return (a2 << 24) | (r << 16) | (g << 8) | b;
    }

    /** 两个 ARGB 线性混合；frac 0..65536（0 -> a，65536 -> b）。 */
    public static int mixColor(int a, int b, long frac) {
        if (frac < 0) frac = 0;
        if (frac > Q) frac = Q;
        long inv = Q - frac;
        int out = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 0xFF;
            int cb = (b >>> sh) & 0xFF;
            int v = (int) ((ca * inv + cb * frac + 32768L) >> 16);
            if (v > 255) v = 255;
            out |= (v & 0xFF) << sh;
        }
        return out;
    }

    /**
     * 第 tMs 毫秒时（相对动画起点）的四灯最终 ARGB（已应用 RGB<=200 与 bright）。
     * tMs 在内部按 speed_ms 取模；负值按 0。out 长度至少 4。
     */
    public static void frame(HaloAnim spec, long tMs, int[] out) {
        if (spec == null || out == null || out.length < 4) return;
        int speed = spec.speedMs;
        if (speed < SPEED_MIN) speed = SPEED_MIN;
        if (speed > SPEED_MAX) speed = SPEED_MAX;
        int bright = spec.bright;
        if (bright < 0) bright = 0;
        if (bright > 100) bright = 100;
        int[] colors = spec.colors;
        if (colors == null || colors.length < 4) colors = DEFAULT_COLORS;

        long t = tMs > 0 ? tMs : 0L;
        long p = (t % speed) * Q / speed; // 0..65535 周期相位

        switch (spec.pattern) {
            case PATTERN_GRADIENT: {
                // 环位 j 的取色位置 f=(4p+j) mod 4，在环序四色相邻色间插值；四灯满亮。
                for (int j = 0; j < 4; j++) {
                    long fp = (p * 4L + (long) j * Q) % (4L * Q);
                    int idx = (int) (fp >> 16);
                    long frac = fp & 0xFFFFL;
                    int ca = colors[RING_ORDER[idx & 3]];
                    int cb = colors[RING_ORDER[(idx + 1) & 3]];
                    out[RING_ORDER[j]] = applyColor(mixColor(ca, cb, frac), bright, 100);
                }
                break;
            }
            case PATTERN_CHASE: {
                // 亮点连续位置 pos=4p，环位 j 的包络 e=max(0,1-d)，d=环距（半宽 1 格）。
                long pos = p * 4L;
                for (int j = 0; j < 4; j++) {
                    long jq = (long) j * Q;
                    long d = pos > jq ? pos - jq : jq - pos;
                    if (d > 2L * Q) d = 4L * Q - d;
                    int e = d < Q ? (int) ((Q - d) * 100L / Q) : 0;
                    int ch = RING_ORDER[j];
                    out[ch] = applyColor(colors[ch], bright, e);
                }
                break;
            }
            case PATTERN_TRAIL: {
                // pos=4p，灯 j 后向距离 b=(pos-j) mod 4，e=max(0,1-b/3)，三格线性拖尾。
                long pos = p * 4L;
                for (int j = 0; j < 4; j++) {
                    long jq = (long) j * Q;
                    long b = (pos + 4L * Q - jq) % (4L * Q);
                    int e = b < 3L * Q ? (int) ((3L * Q - b) * 100L / (3L * Q)) : 0;
                    int ch = RING_ORDER[j];
                    out[ch] = applyColor(colors[ch], bright, e);
                }
                break;
            }
            case PATTERN_STEP: {
                // pos=4.5p，灯 j 在 (pos-j) 的 0..0.6 格内线性淡入后满亮保持；周期末约 20% 全亮。
                long pos = p * 9L / 2L;
                for (int j = 0; j < 4; j++) {
                    long jq = (long) j * Q;
                    int e = 0;
                    if (pos > jq) {
                        long d = pos - jq;
                        final long fade = 39321L; // 0.6 灯位
                        e = d >= fade ? 100 : (int) (d * 100L / fade);
                    }
                    int ch = RING_ORDER[j];
                    out[ch] = applyColor(colors[ch], bright, e);
                }
                break;
            }
            case PATTERN_BREATHE2:
            default: {
                // 双色呼吸：四灯同相，只用 c0 与 c1。r=1-|2p-1|，s=r^2(3-2r)；
                // 颜色=lerp(c0,c1,s)，亮度=20%+80%*s。
                long tri = p < 32768L ? p * 2L : (Q - p) * 2L;
                long x2 = (tri * tri) >> 16;
                long s = (x2 * (3L * Q - 2L * tri)) >> 16;
                if (s > Q) s = Q;
                int e = 20 + (int) (s * 80L / Q);
                int col = mixColor(colors[0], colors[1], s);
                for (int i = 0; i < 4; i++) {
                    out[i] = applyColor(col, bright, e);
                }
                break;
            }
        }
    }

    /** 停止/未运行时的静态示意：四色按当前亮度显示（不跑图案）。 */
    public static void staticFrame(int[] colors, int bright, int[] out) {
        if (out == null || out.length < 4) return;
        int[] c = (colors != null && colors.length >= 4) ? colors : DEFAULT_COLORS;
        for (int i = 0; i < 4; i++) {
            out[i] = applyColor(c[i], bright, 100);
        }
    }
}
