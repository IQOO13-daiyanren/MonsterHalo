package com.monsterhalo;

import java.util.List;

/**
 * 纯 Java 回归测试：不依赖 Android SDK、不访问设备或网络。
 * 覆盖 MainActivity 抽取出来的时序 / stages2 / 旧 stages / 状态 JSON / 版本提示 / 体检包渲染逻辑。
 */
public final class HaloLogicTest {
    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
        checks++;
    }

    private static void eq(Object actual, Object expected, String msg) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError(msg + "；期望=" + expected + "，实际=" + actual);
        }
        checks++;
    }

    private static void contains(String haystack, String needle, String msg) {
        if (haystack == null || !haystack.contains(needle)) {
            throw new AssertionError(msg + "；应包含=" + needle + "\n实际内容：\n" + haystack);
        }
        checks++;
    }

    public static void main(String[] args) {
        testLampAndWorkTiming();
        testTimingSliderMapping();
        testStages2();
        testLegacyStages();
        testStageStrings();
        testStatusJson();
        testStatusWhitespaceAndLooksValid();
        testStatusLabelsAndVersionHints();
        testVersionDisplay();
        testHealthReportFull();
        testHealthReportMissingAndEdgeCases();
        testChargeEffectSnapshots();
        testUltraCodec();
        testWorkTypeSemantics();
        testLanguageDictionary();
        System.out.println("halo logic tests: OK (" + checks + " checks)");
    }

    // ---------------- 时序 ----------------

    private static void testLampAndWorkTiming() {
        int[] lamp = new int[5];
        check(StageCodec.parseLampTiming(" 1, 2,3,4,5 ", lamp), "带空白单灯时序应可解析");
        eq(lamp[0], 1, "lamp[0]");
        eq(lamp[4], 5, "lamp[4]");
        check(StageCodec.parseLampTiming("0,0,0,0,60000", new int[5]), "下界 0 / 上界 60000 应合法");
        check(!StageCodec.parseLampTiming("1,2,3,4", new int[5]), "字段不足应拒绝");
        check(!StageCodec.parseLampTiming("1,2,3,4,5,6", new int[5]), "字段过多应拒绝");
        check(!StageCodec.parseLampTiming("1,2,3,4,60001", new int[5]), "超过 60000 应拒绝");
        check(!StageCodec.parseLampTiming("-1,0,0,0,0", new int[5]), "负数应拒绝");
        check(!StageCodec.parseLampTiming("a,0,0,0,0", new int[5]), "非数字应拒绝");
        check(!StageCodec.parseLampTiming(null, new int[5]), "null 应拒绝");

        String valid = "1,2,3,4,5;6,7,8,9,10;11,12,13,14,15;16,17,18,19,20";
        int[][] timing = new int[4][5];
        check(StageCodec.parseWorkTiming(valid, timing), "四灯时序应可解析");
        eq(timing[0][0], 1, "timing[0][0]");
        eq(timing[3][4], 20, "timing[3][4]");
        eq(StageCodec.formatWorkTiming(timing), valid, "四灯时序格式化应往返一致");
        eq(StageCodec.formatLampTiming(new int[]{1, 2, 3, 4, 5}), "1,2,3,4,5", "单灯格式化");

        check(!StageCodec.parseWorkTiming("1,2,3,4,5;6,7,8,9,10;11,12,13,14,15", new int[4][5]), "只有 3 行应拒绝");
        check(!StageCodec.parseWorkTiming(valid + ";1,2,3,4,5", new int[4][5]), "5 行应拒绝");
        check(!StageCodec.parseWorkTiming("1,2,3,4,5;6,7,8,9,10;11,12,13,14,15;16,17,18,19,60001", new int[4][5]), "任一行越界应拒绝");
        check(!StageCodec.parseWorkTiming(null, new int[4][5]), "null 四灯时序应拒绝");
    }

    private static void testTimingSliderMapping() {
        eq(StageCodec.timingSliderMs(0), 50, "滑块 0 → 50ms");
        eq(StageCodec.timingSliderMs(1), 100, "滑块 1 → 100ms");
        eq(StageCodec.timingSliderMs(99), 5000, "滑块 99 → 5000ms");
        eq(StageCodec.timingSliderMs(199), 10000, "滑块 199 → 10000ms");

        eq(StageCodec.timingMsToProgress(50), 0, "50ms → 滑块 0");
        eq(StageCodec.timingMsToProgress(100), 1, "100ms → 滑块 1");
        eq(StageCodec.timingMsToProgress(5000), 99, "5000ms → 滑块 99");
        eq(StageCodec.timingMsToProgress(10000), 199, "10000ms → 滑块 199");
        eq(StageCodec.timingMsToProgress(0), 0, "低于下限夹到 0");
        eq(StageCodec.timingMsToProgress(-5), 0, "负数夹到 0");
        eq(StageCodec.timingMsToProgress(10001), 199, "超过上限夹到 199");
        eq(StageCodec.timingMsToProgress(30), 0, "30ms 按 50ms 处理");
        eq(StageCodec.timingMsToProgress(75), 1, "75ms → 滑块 1");
        for (int p = 0; p <= 199; p++) {
            eq(StageCodec.timingMsToProgress(StageCodec.timingSliderMs(p)), p, "滑块往返 p=" + p);
        }
    }

    // ---------------- stages2 ----------------

    private static String stage2(int kind, int value, int ms, int timingFlag,
                                 String[] colors, int timingStart) {
        StringBuilder sb = new StringBuilder();
        sb.append(kind).append(',')
                .append(value).append(',')
                .append(ms).append(',')
                .append(timingFlag);
        for (int i = 0; i < 4; i++) sb.append(',').append(colors[i]);
        for (int i = 0; i < 20; i++) sb.append(',').append(timingStart + i);
        return sb.toString();
    }

    private static final String[] COLORS = {
            "FF112233", "FF445566", "FF778899", "FFAABBCC"
    };

    private static final String V2_STAGES =
            "1,7,1500,1,FF112233,FF445566,FF778899,FFAABBCC,"
                    + "100,200,300,400,500,600,700,800,900,1000,1100,1200,1300,1400,1500,"
                    + "1600,1700,1800,1900,2000;"
                    + "0,5,700,1,FFFF0000,FF00FF00,FF0000FF,FFFFFFFF,"
                    + "10,20,30,40,50,60,70,80,90,100,110,120,130,140,150,160,170,180,190,200";

    private static void testStages2() {
        eq(StageCodec.parseStages2(null).size(), 0, "null stages2 视为空");
        eq(StageCodec.parseStages2("").size(), 0, "空 stages2 视为空");

        List<Stage> stages = StageCodec.parseStages2(V2_STAGES);
        check(stages != null, "合法 stages2 应能解析");
        eq(stages.size(), 2, "两段");
        Stage a = stages.get(0);
        eq(a.kind, Stage.KIND_OFFICIAL, "a.kind");
        eq(a.value, 7, "a.value");
        eq(a.ms, 1500, "a.ms");
        check(a.timingOn, "官方段即使 flag=0 也应 timingOn");
        eq(a.colors[0], 0xFF112233, "a.colors[0]");
        eq(a.colors[3], 0xFFAABBCC, "a.colors[3]");
        eq(a.timing[0][0], 100, "a.timing[0][0]");
        eq(a.timing[3][4], 2000, "a.timing[3][4]");
        Stage b = stages.get(1);
        eq(b.kind, Stage.KIND_PRESET, "b.kind");
        eq(b.value, 5, "b.value");
        eq(b.ms, 700, "b.ms");
        check(b.timingOn, "b.timingOn");
        eq(b.colors[0], 0xFFFF0000, "b.colors[0]");
        eq(b.timing[3][4], 200, "b.timing[3][4]");

        // 官方段强制 timingOn；预设段保留原 flag。
        List<Stage> officialOff = StageCodec.parseStages2(
                stage2(1, 3, 2000, 0, COLORS, 10));
        check(officialOff != null && officialOff.size() == 1, "官方段 flag=0 结构合法");
        check(officialOff.get(0).timingOn, "官方段 timingOn 应被置 true");
        List<Stage> presetOff = StageCodec.parseStages2(
                stage2(0, 5, 2000, 0, COLORS, 10));
        check(presetOff != null && !presetOff.get(0).timingOn, "预设段 flag=0 保持 false");

        // 合法边界。
        check(StageCodec.parseStages2(stage2(0, 11, 500, 0, COLORS, 0)) != null, "预设关闭段 500ms 合法");
        check(StageCodec.parseStages2(stage2(0, 0, 30000, 0, COLORS, 59981)) != null, "30000ms + 60000 时序合法");
        check(StageCodec.parseStages2(stage2(1, 10, 1000, 0, COLORS, 0)) != null, "官方 Type 10 结构合法");
        check(StageCodec.parseStages2(stage2(0, 2, 1000, 0,
                new String[]{"00000000", "FFFFFFFF", "ff112233", "FF112233"}, 0)) != null,
                "颜色上下界 / 小写十六进制合法");

        // 非法输入。
        eq(StageCodec.parseStages2("1,7,1500"), null, "字段不足应非法");
        eq(StageCodec.parseStages2(stage2(2, 0, 1000, 0, COLORS, 0)), null, "未知 kind 应非法");
        eq(StageCodec.parseStages2(stage2(0, 7, 1000, 0, COLORS, 0)), null, "预设模式 7 应非法");
        check(StageCodec.parseStages2(stage2(0, 12, 1000, 0, COLORS, 0)) != null,
                "预设模式 12（官方同款频闪）应合法");
        check(StageCodec.parseStages2(stage2(0, 21, 1000, 0, COLORS, 0)) != null,
                "预设模式 21（星火）应合法");
        for (int m = 22; m <= 30; m++) {
            check(StageCodec.parseStages2(stage2(0, m, 1000, 0, COLORS, 0)) != null,
                    "自研预设模式 " + m + " 应合法");
        }
        List<Stage> stairGone = StageCodec.parseStages2(stage2(0, 31, 1000, 0, COLORS, 0));
        check(stairGone != null && stairGone.size() == 1 && stairGone.get(0).value == 30,
                "旧 31（阶梯）回读归一为 30（风铃）");
        for (int m = 32; m <= 39; m++) {
            check(StageCodec.parseStages2(stage2(0, m, 1000, 0, COLORS, 0)) != null,
                    "自制光效保留模式 " + m + " 应合法");
        }
        for (int m = 40; m <= 47; m++) {
            check(StageCodec.parseStages2(stage2(0, m, 1000, 0, COLORS, 0)) != null,
                    "自定义 Plus 保留模式 " + m + " 应合法");
        }
        eq(StageCodec.parseStages2(stage2(0, 48, 1000, 0, COLORS, 0)), null,
                "预设模式 48 应非法");
        check(StageCodec.isCustomPlusMode(40) && StageCodec.isCustomPlusMode(47), "Plus 区间判断");
        check(!StageCodec.isCustomPlusMode(39) && !StageCodec.isCustomPlusMode(48), "Plus 区间边界");
        List<Stage> oldModes = StageCodec.parseStages2(
                stage2(0, 2, 1000, 0, COLORS, 0) + ";" +
                stage2(0, 15, 1000, 0, COLORS, 0) + ";" +
                stage2(0, 19, 1000, 0, COLORS, 0));
        check(oldModes != null && oldModes.size() == 3, "旧模式 2/15/19 结构可读");
        for (Stage st : oldModes) eq(st.value, 1, "旧模式 2/15/19 归一为呼吸 1");
        eq(StageCodec.normalizePresetMode(2), 1, "normalize 2 -> 1");
        eq(StageCodec.normalizePresetMode(15), 1, "normalize 15 -> 1");
        eq(StageCodec.normalizePresetMode(19), 1, "normalize 19 -> 1");
        eq(StageCodec.PRESET_MODES.length, 24, "Root 预设模块 24 个（含关闭）");
        for (int m : StageCodec.PRESET_MODES) {
            check(m != 2 && m != 15 && m != 19, "已删除的心跳/重复模式不在预设表");
        }
        eq(StageCodec.parseStages2(stage2(1, -1, 1000, 0, COLORS, 0)), null, "官方值 -1 应非法");
        eq(StageCodec.parseStages2(stage2(1, 11, 1000, 0, COLORS, 0)), null, "官方值 11 应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 499, 0, COLORS, 0)), null, "499ms 应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 30001, 0, COLORS, 0)), null, "30001ms 应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0,
                new String[]{"100000000", "FF000000", "FF000000", "FF000000"}, 0)), null,
                "颜色超过 0xFFFFFFFF 应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0,
                new String[]{"GGGGGGGG", "FF000000", "FF000000", "FF000000"}, 0)), null,
                "非十六进制颜色应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0)
                .replaceAll(",19$", ",-1")), null, "负数时序应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0)
                .replaceAll(",19$", ",60001")), null, "60001 时序应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0) + ",0"), null,
                "29 个字段应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0)
                .replace(",FFAABBCC,", ",FFAABBCC")), null, "27 个字段应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 2, COLORS, 0)), null,
                "timingOn 只能为 0/1（2 应非法）");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, -1, COLORS, 0)), null,
                "timingOn 只能为 0/1（-1 应非法）");
        check(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0) + ";;") != null,
                "末尾多余分号按 Java split 语义忽略");
        eq(StageCodec.parseStages2(";").size(), 0, "只有分号视为空");
        eq(StageCodec.parseStages2(";" + stage2(0, 0, 1000, 0, COLORS, 0)), null,
                "开头空段应非法");
        eq(StageCodec.parseStages2(stage2(0, 0, 1000, 0, COLORS, 0) + ";;"
                + stage2(0, 0, 1000, 0, COLORS, 0)), null, "中间空段应非法");

        // 最多 8 段；9 段非法。
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) many.append(';');
            many.append(stage2(0, 5, 700, 0, COLORS, 0));
        }
        List<Stage> eight = StageCodec.parseStages2(many.toString());
        check(eight != null && eight.size() == 8, "8 段合法");
        eq(StageCodec.parseStages2(many + ";" + stage2(0, 5, 700, 0, COLORS, 0)), null,
                "9 段应非法");
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 4096; i++) tooLong.append('0');
        eq(StageCodec.parseStages2(tooLong.toString()), null, ">=4096 字符应非法");
    }

    // ---------------- 旧 stages ----------------

    private static void testLegacyStages() {
        List<Stage> stages = StageCodec.parseLegacyStages("2:00FF00:1200;11:0000FF:900");
        eq(stages.size(), 2, "旧 stages 两段");
        Stage a = stages.get(0);
        eq(a.kind, Stage.KIND_PRESET, "旧段 kind");
        eq(a.value, 1, "旧段 2（心跳）归一为呼吸 1");
        eq(a.ms, 1200, "旧段 ms");
        eq(a.colors[0], 0xFF00FF00, "旧段颜色 0");
        eq(a.colors[3], 0xFF00FF00, "旧段四灯同色");
        check(!a.timingOn, "旧段不手动调时序");
        eq(a.timing[0][0], 250, "旧段默认时序灯 0");
        eq(a.timing[0][4], 0, "旧段默认时序末位");
        eq(a.timing[1][0], 500, "旧段默认时序灯 1");
        eq(a.timing[2][0], 750, "旧段默认时序灯 2");
        eq(a.timing[3][0], 1000, "旧段默认时序灯 3");
        eq(stages.get(1).value, 11, "旧段关闭模式 11");
        eq(stages.get(1).colors[0], 0xFF0000FF, "旧段颜色 1");

        List<Stage> clamped = StageCodec.parseLegacyStages("2:00FF00:100;3:112233:99999");
        eq(clamped.size(), 2, "夹取两段");
        eq(clamped.get(0).ms, 500, "过短时长夹到 500");
        eq(clamped.get(1).ms, 30000, "过长时长夹到 30000");

        List<Stage> mixed = StageCodec.parseLegacyStages(
                "7:00FF00:1200;2:GGGGGG:1200;2:00FF00:1200:extra;;3:112233:abc;4:ABCDEF:800");
        eq(mixed.size(), 1, "非法段跳过，只保留 4:ABCDEF:800");
        eq(mixed.get(0).value, 4, "保留段 value");
        eq(mixed.get(0).colors[0], 0xFFABCDEF, "保留段颜色");
        eq(StageCodec.parseLegacyStages("2:1000000:1200").size(), 0,
                "颜色超过 0xFFFFFF 的旧段应跳过");
        eq(StageCodec.parseLegacyStages("2:00FF00:1200:").size(), 0,
                "旧段末尾多余冒号应跳过");

        StringBuilder nine = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            if (i > 0) nine.append(';');
            nine.append("2:00FF00:1200");
        }
        eq(StageCodec.parseLegacyStages(nine.toString()).size(), 8, "旧 stages 最多 8 段");
        eq(StageCodec.parseLegacyStages(null).size(), 0, "null 旧 stages");
        eq(StageCodec.parseLegacyStages("").size(), 0, "空旧 stages");
    }

    // ---------------- 序列化 ----------------

    private static void testStageStrings() {
        int[] input = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF};
        Stage st = StageCodec.newPresetStage(2, 1200, input);
        input[0] = 0xFF000000;
        eq(st.colors[0], 0xFFFF0000, "颜色数组应复制，不引用外部数组");
        eq(st.kind, Stage.KIND_PRESET, "newPresetStage kind");
        eq(st.value, 2, "newPresetStage value");
        eq(st.ms, 1200, "newPresetStage ms");
        check(!st.timingOn, "newPresetStage timingOn");
        eq(st.timing[3][4], 0, "newPresetStage 时序末位");

        eq(StageCodec.stageLegacyString(st, 0x123456), "2:FF0000:1200", "旧格式取第一颗灯颜色");
        st.colors = null;
        eq(StageCodec.stageLegacyString(st, 0x123456), "2:123456:1200", "颜色缺失时用 fallback");
        st.colors = new int[]{0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF};

        String expected = "0,2,1200,0,FFFF0000,FF00FF00,FF0000FF,FFFFFFFF,"
                + "250,250,250,250,0,500,500,500,500,0,750,750,750,750,0,1000,1000,1000,1000,0";
        eq(StageCodec.stage2String(st), expected, "stages2 序列化");
        eq(StageCodec.stage2String(st).split(",", -1).length, 28, "stages2 应 28 个字段");

        List<Stage> round = StageCodec.parseStages2(StageCodec.stage2String(st));
        check(round != null && round.size() == 1, "序列化应能回读");
        Stage back = round.get(0);
        eq(back.kind, st.kind, "回读 kind");
        eq(back.value, 1, "旧 2 回读归一为呼吸 1");
        eq(back.ms, st.ms, "回读 ms");
        eq(back.colors[0], 0xFFFF0000, "回读颜色 0");
        eq(back.colors[3], 0xFFFFFFFF, "回读颜色 3（无符号高位）");
        eq(back.timing[0][0], 250, "回读时序 0");
        eq(back.timing[3][4], 0, "回读时序末位");
        check(!back.timingOn, "回读 timingOn");

        Stage off = new Stage();
        off.kind = Stage.KIND_OFFICIAL;
        off.value = 3;
        off.ms = 2000;
        off.timingOn = false;
        StageCodec.fillDefaultTiming(off.timing);
        String offStr = StageCodec.stage2String(off);
        check(offStr.startsWith("1,3,2000,1,"), "官方段序列化 flag 强制 1");
        List<Stage> offBack = StageCodec.parseStages2(offStr);
        check(offBack != null && offBack.size() == 1 && offBack.get(0).timingOn, "官方段回读 timingOn");

    }

    // ---------------- 状态 JSON ----------------

    private static void testStatusJson() {
        String full = "{\"scene\":\"home\",\"mode\":1,\"type\":5,\"stages\":2,\"attached\":1,"
                + "\"intercept_ok\":1,\"threads\":1,\"apply_ok\":1,\"errno\":0,\"pid\":1234,"
                + "\"fw\":\"x\",\"last_ok\":1,\"ts\":2,\"hook_version\":\"22.9\",\"proto\":\"312\"}";
        HaloStatus st = HaloStatus.parse(full);
        check(st.hasAttach, "hasAttach");
        check(st.hasIntercept, "hasIntercept");
        check(st.hasApply, "hasApply");
        eq(st.attached, 1, "attached");
        eq(st.interceptOk, 1, "interceptOk");
        eq(st.applyOk, 1, "applyOk");
        eq(st.hookVersion, "22.9", "hook_version");
        eq(st.proto, "312", "proto");

        HaloStatus old = HaloStatus.parse("{\"mode\":5,\"attached\":1,\"intercept_ok\":1,\"apply_ok\":0}");
        check(old.hasAttach && old.hasIntercept && old.hasApply, "旧状态 has 标志");
        eq(old.attached, 1, "旧状态 attached");
        eq(old.applyOk, 0, "旧状态 apply_ok=0");
        eq(old.hookVersion, null, "旧执行器没有 hook_version");
        eq(old.proto, null, "旧执行器没有 proto");

        HaloStatus bare = HaloStatus.parse("{\"mode\":5}");
        check(!bare.hasAttach && !bare.hasIntercept && !bare.hasApply, "缺字段 has 标志");
        eq(bare.attached, 0, "缺 attached 默认 0");
        eq(bare.interceptOk, 0, "缺 intercept_ok 默认 0");
        eq(bare.applyOk, 1, "缺 apply_ok 默认 1");
        eq(bare.hookVersion, null, "缺 hook_version");
        eq(bare.proto, null, "缺 proto");

        HaloStatus none = HaloStatus.parse(null);
        check(!none.hasAttach && !none.hasIntercept && !none.hasApply, "null 状态 has 标志");
        eq(none.attached, 0, "null attached");
        eq(none.interceptOk, 0, "null intercept_ok");
        eq(none.applyOk, 1, "null apply_ok");
        eq(none.hookVersion, null, "null hook_version");
        eq(none.proto, null, "null proto");

        HaloStatus spaced = HaloStatus.parse("{\"hook_version\":   \"22.9\", \"proto\": \"304\"}");
        eq(spaced.hookVersion, "22.9", "冒号后空白仍可读字符串");
        eq(spaced.proto, "304", "proto 冒号后空白");

        HaloStatus escaped = HaloStatus.parse(
                "{\"hook_version\":\"22.9\\\"x\",\"proto\":\"\\u0033\\u0031\\u0032\"}");
        eq(escaped.hookVersion, "22.9\"x", "字符串转义");
        eq(escaped.proto, "312", "unicode 转义");

        HaloStatus similarKeys = HaloStatus.parse(
                "{\"old_hook_version\":\"1\",\"proto2\":\"2\",\"my_proto\":\"3\"}");
        eq(similarKeys.hookVersion, null, "相似键名不误匹配 hook_version");
        eq(similarKeys.proto, null, "相似键名不误匹配 proto");

        eq(HaloStatus.jsonString("{\"hook_version\":22.9}", "hook_version"), null,
                "非字符串值不读成字符串");
        eq(HaloStatus.jsonString("{\"hook_version\":\"22.9}", "hook_version"), null,
                "未闭合字符串返回 null");
        eq(HaloStatus.jsonString("{\"hook_version\":\"\\u12\"}", "hook_version"), null,
                "不完整 unicode 转义返回 null");

        eq(HaloStatus.jsonInt("{\"attached\": 1}", "attached", 0), 1, "jsonInt 空白");
        eq(HaloStatus.jsonInt("{\"intercept_ok\":-1}", "intercept_ok", 0), -1, "jsonInt 负数");
        eq(HaloStatus.jsonInt("{\"apply_ok\": 0}", "apply_ok", 1), 0, "jsonInt 0 不回落默认");
        eq(HaloStatus.jsonInt("{\"x\":}", "x", 7), 7, "jsonInt 无数字回落默认");
        eq(HaloStatus.jsonInt("{\"x\":1.5}", "x", 7), 1, "jsonInt 小数点前截止（旧行为）");
        eq(HaloStatus.jsonInt(null, "x", 7), 7, "jsonInt null");
        eq(HaloStatus.jsonInt("{\"attached\":1}", "attached", 0), 1, "jsonInt 基本");
        eq(HaloStatus.jsonInt("{\"work_mode\":1}", "mode", 7), 7, "jsonInt 不误匹配子串键");
    }

    // ---------------- 状态文案 + 版本提示 ----------------

    private static void testStatusWhitespaceAndLooksValid() {
        HaloStatus spaced = HaloStatus.parse(
                "{\"attached\" : 1, \"intercept_ok\" : 1, \"apply_ok\" : 0, "
                        + "\"hook_version\" : \"24.3\", \"proto\" : \"312\", \"scene\" : \"idle\"}");
        check(spaced.hasAttach && spaced.hasIntercept && spaced.hasApply,
                "冒号前空白仍识别 has 标志");
        eq(spaced.attached, 1, "冒号前空白 attached");
        eq(spaced.interceptOk, 1, "冒号前空白 intercept_ok");
        eq(spaced.applyOk, 0, "冒号前空白 apply_ok");
        eq(spaced.hookVersion, "24.3", "冒号前空白 hook_version");
        eq(spaced.proto, "312", "冒号前空白 proto");

        check(HaloStatus.looksLikeStatus("{\"scene\":\"idle\"}"), "合法状态");
        check(HaloStatus.looksLikeStatus("  {\"mode\":5}\n"), "带空白合法状态");
        check(!HaloStatus.looksLikeStatus(null), "null 状态");
        check(!HaloStatus.looksLikeStatus(""), "空状态");
        check(!HaloStatus.looksLikeStatus("{}"), "空对象状态");
        check(!HaloStatus.looksLikeStatus("{\"scene\":\"idle\""), "截断状态");
        check(!HaloStatus.looksLikeStatus("<html>not json</html>"), "非 JSON 状态");
        check(!HaloStatus.looksLikeStatus("{\"other\":1}"), "无已知字段状态");
    }

    private static void testStatusLabelsAndVersionHints() {
        eq(HaloStatus.statusLabel(false, false, false, false, false), "未连接", "未连接");
        eq(HaloStatus.statusLabel(false, true, true, true, true), "未连接", "非 live 一律未连接");
        eq(HaloStatus.statusLabel(true, false, false, false, false), "旧执行器 · 未验证", "无 attached");
        eq(HaloStatus.statusLabel(true, true, false, true, true), "旧执行器 · 未验证", "无 intercept_ok");
        eq(HaloStatus.statusLabel(true, true, true, false, true), "已连接 · 拦截异常", "拦截异常");
        eq(HaloStatus.statusLabel(true, true, true, true, false), "已连接 · 未生效", "未生效");
        eq(HaloStatus.statusLabel(true, true, true, true, true), "已连接", "全部正常");

        check(HaloStatus.hasUpdateHint(null, "22.9"), "运行版本缺失 → 提示");
        check(HaloStatus.hasUpdateHint("", "22.9"), "运行版本空串 → 提示");
        check(HaloStatus.hasUpdateHint("  ", "22.9"), "运行版本纯空白 → 提示");
        check(!HaloStatus.hasUpdateHint("22.9", "22.9"), "版本一致 → 不提示");
        check(!HaloStatus.hasUpdateHint(" 22.9 ", "22.9"), "空白不影响比较");
        check(!HaloStatus.hasUpdateHint("v22.9", "22.9"), "v 前缀不误判");
        check(!HaloStatus.hasUpdateHint("22.9", "v22.9"), "内置 v 前缀不误判");
        check(HaloStatus.hasUpdateHint("22.8", "22.9"), "版本不一致 → 提示");
        check(HaloStatus.hasUpdateHint("22.10", "22.9"), "按字符串比较，不解析数字");
        check(HaloStatus.hasUpdateHint(null, null), "运行版本缺失且内置未知 → 提示");
        check(!HaloStatus.hasUpdateHint("22.9", null), "内置未知但运行版本存在 → 不提示");

        eq(HaloStatus.statusText("已连接", true, "22.9", "22.9"), "已连接", "一致时不追加");
        eq(HaloStatus.statusText("已连接", true, "22.8", "22.9"),
                "已连接\n执行器可更新", "不一致时追加第二行提示");
        eq(HaloStatus.statusText("已连接", true, null, "22.9"),
                "已连接\n执行器可更新", "运行版本缺失时追加提示");
        eq(HaloStatus.statusText("旧执行器 · 未验证", true, null, "22.9"),
                "旧执行器 · 未验证\n执行器可更新", "旧执行器文案保留并追加提示");
        eq(HaloStatus.statusText("已连接 · 拦截异常", true, "22.9", "22.9"),
                "已连接 · 拦截异常", "拦截异常但版本一致不追加");
        eq(HaloStatus.statusText("未连接", false, null, "22.9"), "未连接", "未连接不追加提示");
        eq(HaloStatus.statusText("已连接", true, "22.9", null), "已连接", "内置未知不追加");
        eq(HaloStatus.statusText("已连接", true, "v22.9", "22.9"), "已连接", "v 前缀视为一致");
        eq(HaloStatus.statusText(null, true, null, "22.9"), null, "base 为 null 时返回 null");

        eq(HaloStatus.versionCheckText("22.9", "22.9"), "一致", "版本检查一致");
        eq(HaloStatus.versionCheckText("22.8", "22.9"),
                "执行器可更新（运行版本与内置不一致）", "版本检查不一致");
        eq(HaloStatus.versionCheckText(null, "22.9"),
                "执行器可更新（运行版本缺失）", "版本检查运行缺失");
        eq(HaloStatus.versionCheckText("22.9", null),
                "无法判断（内置版本未知）", "版本检查内置未知");
        eq(HaloStatus.versionCheckText(null, null),
                "执行器可更新（运行版本缺失，内置版本未知）", "版本检查双方缺失");
    }

    private static void testVersionDisplay() {
        eq(HaloStatus.displayVersion("22.9"), "22.9", "displayVersion 基本");
        eq(HaloStatus.displayVersion("v22.9"), "22.9", "displayVersion 去 v");
        eq(HaloStatus.displayVersion(null), "未知", "displayVersion null");
        eq(HaloStatus.displayVersion("  "), "未知", "displayVersion 空白");
        eq(HaloStatus.displayProto("312"), "312B", "proto 312");
        eq(HaloStatus.displayProto("304"), "304B", "proto 304");
        eq(HaloStatus.displayProto("312b"), "312B", "proto 312b");
        eq(HaloStatus.displayProto("unknown"), "未知", "proto unknown");
        eq(HaloStatus.displayProto(""), "未知", "proto 空");
        eq(HaloStatus.displayProto(null), "未知", "proto null");
        eq(HaloStatus.displayProto("other"), "other", "未知协议原样显示");

        eq(HaloStatus.versionInfoText("22.9（237）", "22.9", "22.9", "312", true),
                "App 22.9（237） · 内置执行器 22.9\n运行执行器 22.9 · 协议 312B",
                "高级参数版本小字（一致）");
        eq(HaloStatus.versionInfoText("22.9（237）", "22.9", "22.8", "304", true),
                "App 22.9（237） · 内置执行器 22.9\n运行执行器 22.8（可更新） · 协议 304B",
                "高级参数版本小字（不一致）");
        eq(HaloStatus.versionInfoText("22.9（237）", "22.9", null, null, true),
                "App 22.9（237） · 内置执行器 22.9\n运行执行器 未知（可更新） · 协议 未知",
                "高级参数版本小字（运行版本缺失）");
        eq(HaloStatus.versionInfoText("22.9（237）", "22.9", "22.8", "unknown", true),
                "App 22.9（237） · 内置执行器 22.9\n运行执行器 22.8（可更新） · 协议 未知",
                "高级参数 proto unknown");
        eq(HaloStatus.versionInfoText("22.9（237）", "22.9", "22.9", "312", false),
                "App 22.9（237） · 内置执行器 22.9\n运行执行器 未连接 · 协议 —",
                "高级参数版本小字（未连接）");
        eq(HaloStatus.versionInfoText(null, null, null, null, false),
                "App 未知 · 内置执行器 未知\n运行执行器 未连接 · 协议 —",
                "高级参数版本小字（全未知）");
        eq(HaloStatus.versionInfoText("22.9（237）", null, "22.9", "312", true),
                "App 22.9（237） · 内置执行器 未知\n运行执行器 22.9 · 协议 312B",
                "高级参数版本小字（内置未知、运行存在）");
    }

    // ---------------- 体检包 ----------------

    private static HealthReport.Input fullReportInput() {
        HealthReport.Input in = new HealthReport.Input();
        in.generatedAt = "2026-12-19 19:30:00 +0800";
        in.manufacturer = "vivo";
        in.model = "V2408A";
        in.device = "V2408A";
        in.board = "kona";
        in.hardware = "qcom";
        in.product = "V2408A";
        in.androidRelease = "17";
        in.sdkInt = "37";
        in.securityPatch = "2026-11-01";
        in.buildId = "PD2408D_A_17.2.13.3.W10";
        in.buildDisplay = "PD2408D_A_17.2.13.3.W10";
        in.buildIncremental = "eng.test.20261101";
        in.buildTags = "release-keys";
        in.buildType = "user";
        in.fingerprint = "vivo/V2408A/V2408A:17/PD2408D_A_17.2.13.3.W10:eng.test:user/release-keys";
        in.kernelVersion = "6.6.127-android15-8-g1234567890";
        in.packageName = "com.monsterhalo.pub";
        in.appVersion = "22.9（237）";
        in.builtinHookVersion = "22.9";
        in.runningHookVersion = "22.9";
        in.proto = "312";
        in.statusFresh = true;
        in.statusPath = "/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json";
        in.statusNote = "已读取（最近更新 1 秒前，状态新鲜）";
        in.rawStatus = "{\"attached\":1,\"intercept_ok\":1,\"hook_version\":\"22.9\",\"proto\":\"312\"}";
        in.rootSummary = "已获取（只读）";
        in.filterText = "pass-system";
        in.logText = "line one\nline two";
        in.logLines = "80";
        return in;
    }

    private static void testHealthReportFull() {
        String r = HealthReport.render(fullReportInput());
        check(r.startsWith("Monster Halo 本地体检包\n仅本机生成，分享前自行检查\n"),
                "报告开头必须有固定标题和免责声明");
        contains(r, "不会自动上传；只有你点复制 / 保存 / 分享后，内容才会离开本机。", "不上传说明");
        contains(r, "生成时间：2026-12-19 19:30:00 +0800", "生成时间");
        contains(r, "[设备与系统]", "设备段");
        contains(r, "厂商：vivo\n型号：V2408A\n设备代号：V2408A\n", "机型信息");
        contains(r, "Android 版本：17\nSDK：37\n", "Android/SDK");
        contains(r, "安全补丁：2026-11-01", "安全补丁");
        contains(r, "系统构建号：PD2408D_A_17.2.13.3.W10", "构建号");
        contains(r, "构建标签：release-keys\n构建类型：user", "构建标签/类型");
        contains(r, "内核：6.6.127-android15-8-g1234567890", "内核");
        contains(r, "本段不含账号、设备序列号、IMEI 等个人标识。", "隐私说明");

        contains(r, "[App 与执行器]", "App 段");
        contains(r, "包名：com.monsterhalo.pub", "包名");
        contains(r, "App 版本：22.9（237）", "App 版本");
        contains(r, "内置执行器版本：22.9", "内置执行器版本");
        contains(r, "运行中执行器版本：22.9", "运行执行器版本");
        contains(r, "协议：312B", "协议显示");
        contains(r, "版本检查：一致", "版本检查");

        contains(r, "[状态文件]", "状态段");
        contains(r, "路径：/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json", "状态路径");
        contains(r, "读取情况：已读取（最近更新 1 秒前，状态新鲜）", "状态读取情况");
        contains(r, "原始状态 JSON：\n{\"attached\":1,\"intercept_ok\":1,\"hook_version\":\"22.9\",\"proto\":\"312\"}\n",
                "原始状态 JSON");

        contains(r, "[root 只读内容]", "root 段");
        contains(r, "状态：已获取（只读）", "root 状态");
        contains(r, "filter（/data/adb/monster_halo_pub/filter）：\npass-system\n", "filter 内容");
        contains(r, "日志尾部（/data/adb/monster_halo_pub/halo_hook_pub.log，最多 80 行）：\nline one\nline two\n",
                "日志尾部");

        // 版本不一致时体检包写明原因。
        HealthReport.Input mismatch = fullReportInput();
        mismatch.runningHookVersion = "22.8";
        mismatch.proto = "304";
        String m = HealthReport.render(mismatch);
        contains(m, "运行中执行器版本：22.8", "不一致运行版本");
        contains(m, "协议：304B", "不一致协议");
        contains(m, "版本检查：执行器可更新（运行版本与内置不一致）", "不一致版本检查");

        // 非新鲜状态不判断可更新。
        HealthReport.Input stale = fullReportInput();
        stale.statusFresh = false;
        stale.runningHookVersion = null;
        stale.proto = null;
        stale.statusNote = "已读取（最近更新 20 秒前，超过 8 秒未更新）";
        String sl = HealthReport.render(stale);
        contains(sl, "版本检查：无法判断（状态文件不新鲜或缺失）", "非新鲜状态版本检查");
        contains(sl, "运行中执行器版本：未知", "非新鲜状态不显示运行版本");
    }

    private static void testHealthReportMissingAndEdgeCases() {
        HealthReport.Input in = new HealthReport.Input();
        in.generatedAt = "2026-12-19 19:30:00 +0800";
        in.statusPath = "/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json";
        in.statusNote = "未找到状态文件（执行器可能未运行）";
        in.rootSummary = "未获取：未找到 su（设备可能未 root 或未授权）";
        in.filterText = null;
        in.filterNote = "文件不存在或不可读";
        in.logText = null;
        in.logNote = "读取结果不完整";
        in.builtinHookVersion = "22.9";
        in.logLines = "80";
        String r = HealthReport.render(in);
        contains(r, "App 版本：未知", "App 版本未知");
        contains(r, "内置执行器版本：22.9", "内置版本仍显示");
        contains(r, "运行中执行器版本：未知", "运行版本未知");
        contains(r, "协议：未知", "协议未知");
        contains(r, "版本检查：无法判断（状态文件不新鲜或缺失）", "状态缺失不判断版本");
        contains(r, "原始状态 JSON：\n（无原始状态：未找到状态文件（执行器可能未运行））\n", "无原始状态说明");
        contains(r, "状态：未获取：未找到 su（设备可能未 root 或未授权）", "root 未获取原因");
        contains(r, "filter（/data/adb/monster_halo_pub/filter）：\n取不到（文件不存在或不可读）\n", "filter 取不到原因");
        contains(r, "日志尾部（/data/adb/monster_halo_pub/halo_hook_pub.log，最多 80 行）：\n取不到（读取结果不完整）\n",
                "日志取不到原因");

        // 空文件内容明确标注；状态文件新鲜时按 versionCheckText 判断。
        HealthReport.Input empty = fullReportInput();
        empty.filterText = "";
        empty.logText = "";
        empty.rawStatus = "";
        empty.statusNote = "状态文件存在但为空";
        String e = HealthReport.render(empty);
        contains(e, "filter（/data/adb/monster_halo_pub/filter）：\n（空）\n", "空 filter");
        contains(e, "日志尾部（/data/adb/monster_halo_pub/halo_hook_pub.log，最多 80 行）：\n（空）\n", "空日志");
        contains(e, "（无原始状态：状态文件存在但为空）", "空原始状态");

        // 截断保护。
        HealthReport.Input big = fullReportInput();
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < 9000; i++) raw.append('a');
        big.rawStatus = raw.toString();
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 17000; i++) log.append('b');
        big.logText = log.toString();
        StringBuilder filter = new StringBuilder();
        for (int i = 0; i < 1100; i++) filter.append('c');
        big.filterText = filter.toString();
        String b = HealthReport.render(big);
        contains(b, "（内容过长，已截断；原长 9000 字符）", "状态 JSON 截断提示");
        contains(b, "（内容过长，已截断；原长 17000 字符）", "日志截断提示");
        contains(b, "（内容过长，已截断；原长 1100 字符）", "filter 截断提示");

        // 日志保留末尾（tail 的结果），不能把最新的错误留在截断外。
        HealthReport.Input tail = fullReportInput();
        StringBuilder logTail = new StringBuilder("HEAD-MARKER");
        for (int i = 0; i < 17000; i++) logTail.append('x');
        logTail.append("TAIL-MARKER");
        tail.logText = logTail.toString();
        String tailOut = HealthReport.render(tail);
        check(tailOut.contains("TAIL-MARKER"), "日志截断应保留末尾");
        check(!tailOut.contains("HEAD-MARKER"), "日志截断应去掉开头");

        // 传入 null 也不应崩。
        String n = HealthReport.render(null);
        contains(n, "Monster Halo 本地体检包", "null 输入仍有标题");
        contains(n, "仅本机生成，分享前自行检查", "null 输入仍有免责声明");
        contains(n, "生成时间：未知", "null 输入生成时间未知");
        contains(n, "版本检查：无法判断（状态文件不新鲜或缺失）", "null 输入版本检查");

        // 输入里的奇怪内容不会被当成格式串。
        HealthReport.Input percent = fullReportInput();
        percent.model = "100% %s %n";
        contains(HealthReport.render(percent), "型号：100% %s %n\n", "格式化字符原样输出");
    }

    private static void testChargeEffectSnapshots() {
        ChargeEffect e = ChargeEffect.defaults();
        e.mode = 0;
        e.lampOffMask = 5;
        eq(e.summary(), "常亮 · 2 灯", "充电常亮摘要 + 逐灯关闭");
        e.workModeOn = true;
        e.workMode = 3;
        eq(e.summary(), "Type 3 · 2 灯", "充电 Type 摘要");
        e.workModeName = "流光";
        eq(e.summary(), "流光 · 2 灯", "充电 Type 名称摘要");
        e.workModeOn = false;
        e.workModeName = "";
        e.mode = 1;
        Stage st = new Stage();
        st.kind = Stage.KIND_PRESET;
        st.value = 1;
        st.ms = 1200;
        e.stages.add(st);
        eq(e.summary(), "多段 1 段", "多段摘要");

        ChargeEffect c = e.copy();
        c.colors[0] = 0x7F010203;
        c.workModeName = "别的名字";
        c.stages.get(0).ms = 9999;
        c.stages.get(0).timing[1][2] = 777;
        check(e.colors[0] != 0x7F010203, "快照颜色必须深拷贝");
        check(!"别的名字".equals(e.workModeName), "快照 Type 名称必须深拷贝");
        check(e.stages.get(0).ms == 1200, "快照多段时长必须深拷贝");
        check(st.timing[1][2] != 777, "Stage.copy 必须深拷贝时序");
        check(c.stagesActive(), "多段快照应处于激活态");
        c.mode = 11;
        check(!c.stagesActive(), "关闭态不应视为多段激活");

        ChargeRule rule = new ChargeRule();
        rule.start = 21;
        rule.end = 49;
        rule.effect = e;
        ChargeRule copy = rule.copy();
        copy.start = 99;
        copy.effect.mode = 5;
        eq(rule.start, 21, "ChargeRule.copy 不应改原区间");
        eq(rule.effect.mode, 1, "ChargeRule.copy 不应改原效果");
    }

    // ---------------- 自定义 Ultra！ / 312 Type 语义 ----------------

    private static String ultraString(int type, int tt, int legacyRepeat, int offMask) {
        return type + "," + tt + "," + legacyRepeat + "," + offMask + ";"
                + "FFFFFFFF,FFFF0000,FF00FF00,FF0000FF;"
                + "50,100,0,100;"
                + "100,200,300,400,50;"
                + "250,0,250,0,0;"
                + "1,2,3,4,5;"
                + "60000,0,0,1,2";
    }

    private static void testUltraCodec() {
        UltraCodec.Fx fx = new UltraCodec.Fx();
        check(UltraCodec.parse(ultraString(4, 12345, 3, 1), fx),
                "旧 Ultra 格式（第三字段=3）应可读");
        eq(fx.type, 4, "Ultra type");
        eq(fx.tt, 57, "旧大数只取硬件实际收下的 57");
        eq(fx.offMask, 1, "Ultra offMask");
        eq(fx.colors[0], 0xFFFFFFFF, "Ultra color0");
        eq(fx.colors[3], 0xFF0000FF, "Ultra color3");
        eq(fx.bright[2], 0, "Ultra bright2");
        eq(fx.tl[0][0], 100, "Ultra tl0");
        eq(fx.tl[3][0], 60000, "Ultra tl3");
        eq(fx.ul[3], 2, "Ultra ul3");

        // 旧循环字段 -1、1、999 都兼容读入，但格式化永远写 -1。
        for (int repeat : new int[]{-1, 1, 3, 999}) {
            UltraCodec.Fx old = new UltraCodec.Fx();
            check(UltraCodec.parse(ultraString(4, 12345, repeat, 1), old),
                    "旧循环字段 " + repeat + " 应兼容读取");
            eq(old.type, 4, "旧循环字段 " + repeat + " 解析 type");
            String encoded = UltraCodec.format(old);
            String[] rows = encoded.split(";");
            eq(rows.length, 7, "Ultra 仍写 7 行");
            eq(rows[0], "4,57,-1,1", "Ultra 第三字段固定 -1");
        }
        check(!UltraCodec.parse(ultraString(4, 12345, -2, 0), new UltraCodec.Fx()),
                "旧循环字段 -2 应拒绝");
        check(!UltraCodec.parse(ultraString(4, 12345, 1000, 0), new UltraCodec.Fx()),
                "旧循环字段 1000 应拒绝");
        check(!UltraCodec.parse(ultraString(7, 12345, -1, 0), new UltraCodec.Fx()),
                "Ultra type 7 应拒绝（不可用）");
        check(!UltraCodec.parse("4,12345", new UltraCodec.Fx()), "Ultra 少行应拒绝");
        check(!UltraCodec.parse(null, new UltraCodec.Fx()), "Ultra null 应拒绝");

        // 旧 Type 2/3/5 合并；旧大数按硬件实际收下的宽度折算；旧 0x7FFFFFFF 迁成持续 0。
        int[][] legacy = {
                {2, 300, 1, 255},
                {3, 12345, 4, 0},
                {5, 12345, 6, 0},
                {1, 2147483647, 1, 0},
                {4, 2147483647, 4, 0},
                {6, 2147483647, 6, 0},
                {4, 257, 4, 1},
                {1, 257, 1, 255},
                {4, 300, 4, 44},
                {0, 123, 0, 0}
        };
        for (int[] row : legacy) {
            UltraCodec.Fx old = new UltraCodec.Fx();
            check(UltraCodec.parse(ultraString(row[0], row[1], -1, 0), old),
                    "旧 Ultra 数据应可读: type=" + row[0] + " tt=" + row[1]);
            eq(old.type, row[2], "旧数据合并后 type: " + row[0] + "/" + row[1]);
            eq(old.tt, row[3], "旧数据折算后 tt: " + row[0] + "/" + row[1]);
        }
        // 新格式往返：0（持续）与 255 都能保留。
        for (int tt : new int[]{0, 1, 128, 255}) {
            UltraCodec.Fx v = new UltraCodec.Fx();
            v.type = 4;
            v.tt = tt;
            UltraCodec.Fx back = new UltraCodec.Fx();
            check(UltraCodec.parse(UltraCodec.format(v), back), "新 Ultra 格式应往返一致 tt=" + tt);
            eq(back.type, 4, "新格式 type 保持");
            eq(back.tt, tt, "新格式 tt 保持");
        }
        // format 也会把旧编号/旧大数写成合并后的格式。
        UltraCodec.Fx oldFormat = new UltraCodec.Fx();
        oldFormat.type = 3;
        oldFormat.tt = 12345;
        eq(UltraCodec.format(oldFormat).split(";")[0], "4,0,-1,0", "旧 type3/大数格式化后落成 跑马+持续");
        eq(UltraCodec.CONTROL_MAX, 255, "控制值上限 255");
        eq(UltraCodec.TYPES.length, 4, "Ultra 界面只留 4 个类型");

        // format/parse 往返。
        UltraCodec.Fx round = new UltraCodec.Fx();
        check(UltraCodec.parse(UltraCodec.format(fx), round), "Ultra 应往返一致");
        eq(round.type, fx.type, "Ultra 往返 type");
        eq(round.tt, fx.tt, "Ultra 往返 tt");
        eq(round.offMask, fx.offMask, "Ultra 往返 offMask");
        eq(round.tl[3][3], fx.tl[3][3], "Ultra 往返 tl");
        eq(round.ul[3], fx.ul[3], "Ultra 往返 ul");
        // copy 必须深拷贝。
        UltraCodec.Fx c = fx.copy();
        c.colors[0] = 0x7F010203;
        c.bright[0] = 7;
        c.tl[0][0] = 999;
        c.ul[0] = 888;
        check(fx.colors[0] != 0x7F010203, "Ultra copy 颜色深拷贝");
        check(fx.bright[0] != 7, "Ultra copy 亮度深拷贝");
        check(fx.tl[0][0] != 999, "Ultra copy 时序深拷贝");
        check(fx.ul[0] != 888, "Ultra copy 偏移深拷贝");

        eq(UltraCodec.PACKET_REPEAT, -1, "312 +292 正常分发固定 -1");
    }

    private static void testWorkTypeSemantics() {
        eq(StageCodec.WORK_TYPE_MAX, 6, "可用 Type 只到 6");
        eq(StageCodec.workTypeEffectName(0), "常亮", "T0 效果名");
        eq(StageCodec.workTypeEffectName(1), "单色呼吸", "T1 效果名");
        eq(StageCodec.workTypeEffectName(2), "单色呼吸", "T2 与 T1 同引擎");
        eq(StageCodec.workTypeEffectName(3), "跑马", "T3 效果名");
        eq(StageCodec.workTypeEffectName(4), "跑马", "T4 与 T3 同引擎");
        eq(StageCodec.workTypeEffectName(5), "流光", "T5 效果名");
        eq(StageCodec.workTypeEffectName(6), "流光", "T6 与 T5 同引擎");
        eq(StageCodec.workTypeEffectName(7), "无效果", "T7 驱动空操作");
        eq(StageCodec.workTypeEffectName(8), "无效果", "T8 驱动空操作");
        eq(StageCodec.workTypeEffectName(9), "暂不支持", "T9 不可用");
        eq(StageCodec.workTypeEffectName(10), "暂不支持", "T10 不可用");

        check(StageCodec.isWorkTypeUsable(0) && StageCodec.isWorkTypeUsable(6), "0–6 可用");
        check(!StageCodec.isWorkTypeUsable(7) && !StageCodec.isWorkTypeUsable(-1), "7 及以上不可用");
        eq(StageCodec.workTypeTimingSupport(0), 0, "T0 不看时序");
        eq(StageCodec.workTypeTimingSupport(1), 1, "T1 只用第一灯");
        eq(StageCodec.workTypeTimingSupport(2), 1, "T2 只用第一灯");
        for (int t = 3; t <= 6; t++) {
            eq(StageCodec.workTypeTimingSupport(t), 4, "T" + t + " 四灯时序");
        }
        eq(StageCodec.workTypeTimingSupport(7), 0, "T7 不可用");

        check(!StageCodec.workTypeUsesDuration(0), "T0 不用 durationOrCycle");
        check(StageCodec.workTypeUsesDuration(1) && StageCodec.workTypeUsesDuration(2),
                "T1/T2 内部使用 durationOrCycle");
        check(!StageCodec.workTypeUsesDuration(3), "T3 不用 durationOrCycle");
        check(StageCodec.workTypeUsesDuration(4), "T4 使用 durationOrCycle");
        check(!StageCodec.workTypeUsesDuration(5), "T5 不用 durationOrCycle");
        check(StageCodec.workTypeUsesDuration(6), "T6 使用 durationOrCycle");

        contains(StageCodec.workTypeDurationHint(0), "不需要", "T0 提示");
        contains(StageCodec.workTypeDurationHint(2), "持续", "T2 提示持续 0");
        contains(StageCodec.workTypeDurationHint(4), "持续", "T4 提示持续 0");
        contains(StageCodec.workTypeDurationHint(6), "持续", "T6 提示持续 0");
        contains(StageCodec.workTypeDurationHint(1), "单色呼吸", "T1 提示单色呼吸");
        contains(StageCodec.workTypeDurationHint(1), "第一颗灯", "T1 提示只用第一颗灯");
        contains(StageCodec.workTypeDurationHint(4), "四色呼吸", "T4 提示四色呼吸走跑马引擎");
    }

    private static void testLanguageDictionary() {
        Lang.setCurrent(Lang.EN);
        eq(Lang.tr("常亮"), "Steady", "英文：常亮");
        eq(Lang.tr("单色呼吸"), "Single-color breathing", "英文：单色呼吸");
        eq(Lang.tr("（"), " (", "英文：全角左括号");
        eq(Lang.tr("」？"), "\"?", "英文：右引号问号");
        eq(Lang.tr("不存在的文案"), "不存在的文案", "英文：未收录回退");
        eq(Lang.t("中文", "English"), "English", "英文：Lang.t");
        Lang.setCurrent(Lang.ZH);
        eq(Lang.tr("常亮"), "常亮", "中文：常亮");
    }
}
