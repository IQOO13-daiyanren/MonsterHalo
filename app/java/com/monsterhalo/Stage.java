package com.monsterhalo;

/**
 * 多段编排里的一段。纯数据、无 Android 依赖，方便抽取解析逻辑做单元测试。
 *
 * 字段语义和旧版 MainActivity.Stage 完全一致：
 * kind=0 是预设灯效（value 为预设 mode），kind=1 是官方灯效（value 为 Type 0–10）。
 */
public final class Stage {
    public static final int KIND_PRESET = 0;
    public static final int KIND_OFFICIAL = 1;

    public int kind = KIND_PRESET;
    public int value;              // 预设 mode 或底层灯效编号 0-10（当前只用 0-6）
    public int ms = 2000;
    public boolean timingOn;       // 是否手动调四颗灯的快慢
    public int[] colors = new int[4];
    public int[][] timing = new int[4][5];

    public Stage() {
    }

    public Stage copy() {
        Stage s = new Stage();
        s.kind = kind;
        s.value = value;
        s.ms = ms;
        s.timingOn = timingOn;
        s.colors = colors == null ? new int[4] : colors.clone();
        s.timing = new int[4][5];
        if (timing != null) {
            for (int lamp = 0; lamp < 4 && lamp < timing.length; lamp++) {
                if (timing[lamp] != null) {
                    System.arraycopy(timing[lamp], 0, s.timing[lamp], 0,
                            Math.min(5, timing[lamp].length));
                }
            }
        }
        return s;
    }
}
