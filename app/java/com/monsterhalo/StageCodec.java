package com.monsterhalo;

import java.util.ArrayList;
import java.util.List;

/**
 * 多段编排 / 四灯时序 / stages 字符串的纯解析与格式化。
 *
 * 不依赖 Android，MainActivity 与单元测试共用同一套实现，避免行为漂移。
 * 校验边界与原实现保持一致：stages2 最多 8 段、时长 500–30000ms、
 * 颜色 0–0xFFFFFFFF、单灯时序 0–60000ms。
 */
public final class StageCodec {
    public static final int MAX_STAGES = 8;
    public static final int STAGE_MS_MIN = 500;
    public static final int STAGE_MS_MAX = 30000;
    public static final int TIMING_MS_MIN = 0;
    public static final int TIMING_MS_MAX = 60000;
    public static final int TIMING_SLIDER_MIN_MS = 50;
    public static final int TIMING_SLIDER_MAX_MS = 10000;
    public static final int TIMING_SLIDER_MAX_PROGRESS = 199;
    public static final int[] WORK_TIMING_DEFAULT = {250, 500, 750, 1000};

    /** 预设灯效的 mode 值；MainActivity.EFF_MODE 直接引用这份列表，避免两处漂移。 */
    public static final int[] PRESET_MODES = {0, 1, 2, 3, 4, 5, 6, 11};
    private static final int STAGES2_MAX_LENGTH = 4096;
    private static final int STAGES2_FIELDS = 28;

    private StageCodec() {
    }

    public static boolean isPresetModeValue(int m) {
        for (int v : PRESET_MODES) if (v == m) return true;
        return false;
    }

    /** 四颗灯的默认时序：每颗灯默认值相同，最后一位是 0 占位。 */
    public static void fillDefaultTiming(int[][] timing) {
        for (int lamp = 0; lamp < 4; lamp++) {
            for (int j = 0; j < 4; j++) timing[lamp][j] = WORK_TIMING_DEFAULT[lamp];
            timing[lamp][4] = 0;
        }
    }

    /** 新建一段预设灯效，颜色跟随当前四灯颜色。 */
    public static Stage newPresetStage(int mode, int ms, int[] colors) {
        Stage s = new Stage();
        s.kind = Stage.KIND_PRESET;
        s.value = mode;
        s.ms = ms;
        s.timingOn = false;
        s.colors = (colors != null && colors.length == 4) ? colors.clone() : new int[4];
        fillDefaultTiming(s.timing);
        return s;
    }

    public static String formatLampTiming(int[] t) {
        return t[0] + "," + t[1] + "," + t[2] + "," + t[3] + "," + t[4];
    }

    public static String formatWorkTiming(int[][] timing) {
        StringBuilder sb = new StringBuilder();
        for (int lamp = 0; lamp < 4; lamp++) {
            if (lamp > 0) sb.append(';');
            sb.append(formatLampTiming(timing[lamp]));
        }
        return sb.toString();
    }

    /** 单灯时序：5 个 0–60000 的整数，逗号分隔。 */
    public static boolean parseLampTiming(String s, int[] out) {
        if (s == null) return false;
        String[] f = s.trim().split("\\s*,\\s*");
        if (f.length != 5) return false;
        try {
            for (int i = 0; i < 5; i++) {
                int v = Integer.parseInt(f[i]);
                if (v < TIMING_MS_MIN || v > TIMING_MS_MAX) return false;
                out[i] = v;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 四灯时序：4 行单灯时序，分号分隔。 */
    public static boolean parseWorkTiming(String s, int[][] out) {
        if (s == null) return false;
        String[] rows = s.trim().split(";");
        if (rows.length != 4) return false;
        for (int lamp = 0; lamp < 4; lamp++) {
            if (!parseLampTiming(rows[lamp], out[lamp])) return false;
        }
        return true;
    }

    public static int timingSliderMs(int progress) {
        return (progress + 1) * 50;
    }

    public static int timingMsToProgress(int ms) {
        int v = Math.max(TIMING_SLIDER_MIN_MS, Math.min(TIMING_SLIDER_MAX_MS, ms));
        return Math.max(0, Math.min(TIMING_SLIDER_MAX_PROGRESS, (v + 25) / 50 - 1));
    }

    /** 旧执行器/旧版 App 仍读 stages；颜色只保留第一颗灯。 */
    public static String stageLegacyString(Stage s, int fallbackColor) {
        int color = (s.colors != null && s.colors.length == 4) ? s.colors[0] : fallbackColor;
        return s.value + ":" + String.format("%06X", color & 0xFFFFFF) + ":" + s.ms;
    }

    /** stages2：kind,value,ms,timingOn,4×颜色ARGB,20×时序。 */
    public static String stage2String(Stage s) {
        StringBuilder b = new StringBuilder();
        b.append(s.kind).append(',')
                .append(s.value).append(',')
                .append(s.ms).append(',')
                .append((s.kind == Stage.KIND_OFFICIAL || s.timingOn) ? 1 : 0);
        for (int i = 0; i < 4; i++) {
            b.append(',').append(String.format("%08X", s.colors[i]));
        }
        for (int lamp = 0; lamp < 4; lamp++) {
            for (int j = 0; j < 5; j++) {
                b.append(',').append(s.timing[lamp][j]);
            }
        }
        return b.toString();
    }

    /** 返回 null 表示 stages2 结构非法，调用方应回退旧 stages。 */
    public static List<Stage> parseStages2(String s) {
        List<Stage> out = new ArrayList<Stage>();
        if (s == null || s.length() == 0) return out;
        if (s.length() >= STAGES2_MAX_LENGTH) return null;
        String[] parts = s.split(";");
        if (parts.length > MAX_STAGES) return null;
        for (String part : parts) {
            String[] f = part.split(",", -1);
            if (f.length != STAGES2_FIELDS) return null;
            try {
                int kind = Integer.parseInt(f[0]);
                int value = Integer.parseInt(f[1]);
                int ms = Integer.parseInt(f[2]);
                int timingFlag = Integer.parseInt(f[3]);
                if (timingFlag != 0 && timingFlag != 1) return null;
                boolean timingOn = timingFlag == 1;
                if (kind != Stage.KIND_PRESET && kind != Stage.KIND_OFFICIAL) return null;
                if (ms < STAGE_MS_MIN || ms > STAGE_MS_MAX) return null;
                if (kind == Stage.KIND_PRESET) {
                    if (!isPresetModeValue(value)) return null;
                } else {
                    if (value < 0 || value > 10) return null;
                    timingOn = true;
                }
                Stage st = new Stage();
                st.kind = kind;
                st.value = value;
                st.ms = ms;
                st.timingOn = timingOn;
                for (int i = 0; i < 4; i++) {
                    long c = Long.parseLong(f[4 + i], 16);
                    if (c < 0 || c > 0xFFFFFFFFL) return null;
                    st.colors[i] = (int) c;
                }
                for (int i = 0; i < 20; i++) {
                    int t = Integer.parseInt(f[8 + i]);
                    if (t < TIMING_MS_MIN || t > TIMING_MS_MAX) return null;
                    st.timing[i / 5][i % 5] = t;
                }
                out.add(st);
            } catch (Exception e) {
                return null;
            }
        }
        return out;
    }

    /**
     * 旧 stages 格式 "mode:RRGGBB:ms;..."；非法段跳过，最多 8 段，时长夹到 500–30000ms，
     * 颜色四颗灯相同，时序用默认值。与旧版 load() 的循环逐条对应。
     */
    public static List<Stage> parseLegacyStages(String s) {
        List<Stage> out = new ArrayList<Stage>();
        if (s == null || s.length() == 0) return out;
        for (String part : s.split(";")) {
            String[] f = part.split(":", -1);
            if (f.length != 3) continue;
            if (out.size() >= MAX_STAGES) break;
            try {
                int m = Integer.parseInt(f[0]);
                int ms = Integer.parseInt(f[2]);
                if (!isPresetModeValue(m)) continue;
                if (ms < STAGE_MS_MIN) ms = STAGE_MS_MIN;
                if (ms > STAGE_MS_MAX) ms = STAGE_MS_MAX;
                Stage st = new Stage();
                st.kind = Stage.KIND_PRESET;
                st.value = m;
                st.ms = ms;
                st.timingOn = false;
                long rawColor = Long.parseLong(f[1], 16);
                if (rawColor < 0 || rawColor > 0xFFFFFFL) continue;
                int color = (int) rawColor | 0xFF000000;
                for (int i = 0; i < 4; i++) st.colors[i] = color;
                fillDefaultTiming(st.timing);
                out.add(st);
            } catch (Exception ignored) {
                // 单段格式坏掉时跳过，不影响其它段；与旧实现一致。
            }
        }
        return out;
    }
}
