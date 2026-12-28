package com.monsterhalo;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个充电区间（或 100% 充满）使用的完整灯效快照。
 *
 * 字段与主界面的效果状态一一对应：效果模式、四灯颜色/亮度、速度、逐灯关闭、
 * 官方 Type 覆盖、自定义 Type 时序、多段编排。执行器会从 prefs 读取同一份字段；
 * 主界面复用现有编辑器修改它，因此不需要再做一套缩水版效果 UI。
 */
final class ChargeEffect {
    int mode;
    int[] colors = new int[4];
    int[] bright = new int[]{100, 100, 100, 100};
    int brightAll = 100;
    int periodMs = 2000;
    int amp = 100;
    int u18ms = 0;
    int lampOffMask = 0;

    boolean workModeOn = false;
    int workMode = 0;
    String workModeName = "";
    boolean workTimingOn = false;
    int[][] workTiming = new int[4][5];

    List<Stage> stages = new ArrayList<Stage>();
    boolean stageLoop = true;
    boolean stagesOn = true;

    static ChargeEffect defaults() {
        ChargeEffect e = new ChargeEffect();
        e.colors = new int[]{0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
        StageCodec.fillDefaultTiming(e.workTiming);
        return e;
    }

    ChargeEffect copy() {
        ChargeEffect e = new ChargeEffect();
        e.mode = mode;
        e.colors = colors == null ? new int[4] : colors.clone();
        e.bright = bright == null ? new int[]{100, 100, 100, 100} : bright.clone();
        e.brightAll = brightAll;
        e.periodMs = periodMs;
        e.amp = amp;
        e.u18ms = u18ms;
        e.lampOffMask = lampOffMask;
        e.workModeOn = workModeOn;
        e.workMode = workMode;
        e.workModeName = workModeName == null ? "" : workModeName;
        e.workTimingOn = workTimingOn;
        e.workTiming = new int[4][5];
        if (workTiming != null) {
            for (int lamp = 0; lamp < 4 && lamp < workTiming.length; lamp++) {
                if (workTiming[lamp] != null) {
                    System.arraycopy(workTiming[lamp], 0, e.workTiming[lamp], 0,
                            Math.min(5, workTiming[lamp].length));
                }
            }
        }
        e.stages = new ArrayList<Stage>();
        if (stages != null) {
            for (Stage st : stages) if (st != null) e.stages.add(st.copy());
        }
        e.stageLoop = stageLoop;
        e.stagesOn = stagesOn;
        return e;
    }

    /** 与执行器 prepare_effect 的生效判断保持一致。 */
    boolean stagesActive() {
        return mode != 11 && !workModeOn && stagesOn && !stages.isEmpty();
    }

    /** 摘要用：没有多段/官方类型覆盖时返回预设名，否则给组合描述。 */
    String summary() {
        String what;
        if (mode == 11) {
            what = Lang.tr("关闭");
        } else if (stagesActive()) {
            what = Lang.tr("多段 ") + stages.size() + Lang.tr(" 段");
        } else if (workModeOn) {
            what = workModeName != null && workModeName.length() > 0
                    ? workModeName : "Type " + workMode;
        } else {
            String[] names = {Lang.tr("常亮"), Lang.tr("呼吸"), Lang.tr("脉冲"), Lang.tr("闪烁"), Lang.tr("流光"), Lang.tr("跑马"),
                    Lang.tr("流光循环"), Lang.tr("追逐"), Lang.tr("双闪"), Lang.tr("方波"), Lang.tr("彗星"), Lang.tr("交替"),
                    Lang.tr("潮汐"), Lang.tr("星火"), Lang.tr("涟漪"), Lang.tr("萤火"), Lang.tr("极光"), Lang.tr("星环"), Lang.tr("月相"),
                    Lang.tr("旋涡"), Lang.tr("浪涌"), Lang.tr("幻影"), Lang.tr("风铃"), Lang.tr("关闭")};
            String name = Lang.tr("效果");
            for (int i = 0; i < StageCodec.PRESET_MODES.length; i++) {
                if (StageCodec.PRESET_MODES[i] == mode) {
                    name = names[Math.min(i, names.length - 1)];
                    break;
                }
            }
            what = name;
        }
        int lit = 4 - Integer.bitCount(lampOffMask & 15);
        if (mode != 11 && !stagesActive()) what += Lang.tr(" · ") + lit + Lang.tr(" 灯");
        return what;
    }
}
