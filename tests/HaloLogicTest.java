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
        testStatusLabelsAndVersionHints();
        testVersionDisplay();
        testHaloAnimPatternMeta();
        testHaloAnimParseAndFormat();
        testHaloAnimFrameVectors();
        testHealthReportFull();
        testHealthReportMissingAndEdgeCases();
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
        eq(StageCodec.parseStages2(stage2(0, 12, 1000, 0, COLORS, 0)), null, "预设模式 12 应非法");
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
        eq(a.value, 2, "旧段 value");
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
        eq(back.value, st.value, "回读 value");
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

    // ---------------- 实时动画规格 / 预览公式 ----------------

    private static void testHaloAnimPatternMeta() {
        eq(HaloAnim.PATTERN_GRADIENT, 0, "gradient id");
        eq(HaloAnim.PATTERN_CHASE, 1, "chase id");
        eq(HaloAnim.PATTERN_TRAIL, 2, "trail id");
        eq(HaloAnim.PATTERN_STEP, 3, "step id");
        eq(HaloAnim.PATTERN_BREATHE2, 4, "breathe2 id");
        eq(HaloAnim.PATTERN_KEYS.length, 5, "图案 key 数量");
        eq(HaloAnim.PATTERN_NAMES.length, 5, "图案中文名数量");
        eq(HaloAnim.PATTERN_KEYS[0], "gradient", "gradient key");
        eq(HaloAnim.PATTERN_KEYS[4], "breathe2", "breathe2 key");
        eq(HaloAnim.PATTERN_NAMES[0], "渐变流转", "gradient 中文名");
        eq(HaloAnim.PATTERN_NAMES[4], "双色呼吸", "breathe2 中文名");
        eq(HaloAnim.patternFrom("trail"), 2, "名字 → id");
        eq(HaloAnim.patternFrom("3"), 3, "数字 → id");
        eq(HaloAnim.patternFrom("5"), -1, "越界数字拒绝");
        eq(HaloAnim.patternFrom("rainbow"), -1, "未知名字拒绝");
        eq(HaloAnim.patternFrom(null), -1, "null 名字拒绝");
        eq(HaloAnim.patternKey(2), "trail", "id → key");
        eq(HaloAnim.patternKey(9), "", "越界 id → 空");
        eq(HaloAnim.patternName(2), "拖尾", "id → 中文名");
        eq(HaloAnim.patternName(-1), "实时动画", "越界 id 中文名");
        eq(HaloAnim.patternNameOf("chase"), "四灯追光", "状态字符串 → 中文名");
        eq(HaloAnim.patternNameOf(""), "实时动画", "空状态字符串");
        eq(HaloAnim.patternNameOf(null), "实时动画", "null 状态字符串");

        // 灯位映射与执行器/现有 App 一致：圆点从左到右 左上(1) 右上(0) 左下(2) 右下(3)；
        // 物理顺时针 左上(1) → 右上(0) → 右下(3) → 左下(2)。
        eq(HaloAnim.DISPLAY_ORDER.length, 4, "显示顺序长度");
        eq(HaloAnim.DISPLAY_ORDER[0], 1, "显示 1=左上=data1");
        eq(HaloAnim.DISPLAY_ORDER[1], 0, "显示 2=右上=data0");
        eq(HaloAnim.DISPLAY_ORDER[2], 2, "显示 3=左下=data2");
        eq(HaloAnim.DISPLAY_ORDER[3], 3, "显示 4=右下=data3");
        eq(HaloAnim.RING_ORDER.length, 4, "环序长度");
        eq(HaloAnim.RING_ORDER[0], 1, "环序 0=data1");
        eq(HaloAnim.RING_ORDER[1], 0, "环序 1=data0");
        eq(HaloAnim.RING_ORDER[2], 3, "环序 2=data3");
        eq(HaloAnim.RING_ORDER[3], 2, "环序 3=data2");

        check(HaloAnim.errText(HaloAnim.ERR_MISSING).length() > 0, "err 1 文案");
        check(HaloAnim.errText(HaloAnim.ERR_FORMAT).length() > 0, "err 2 文案");
        check(HaloAnim.errText(HaloAnim.ERR_PATTERN).length() > 0, "err 3 文案");
        check(HaloAnim.errText(HaloAnim.ERR_VERSION).length() > 0, "err 4 文案");
        check(HaloAnim.errText(HaloAnim.ERR_SEND).length() > 0, "err 5 文案");
        check(HaloAnim.errText(HaloAnim.ERR_TOO_BIG).length() > 0, "err 6 文案");
        check(HaloAnim.errText(HaloAnim.ERR_SUPPRESSED).length() > 0, "err 7 文案");
        eq(HaloAnim.errText(HaloAnim.ERR_OK), "", "err 0 无文案");
    }

    private static void testHaloAnimParseAndFormat() {
        HaloAnim d = HaloAnim.defaults();
        check(!d.on, "默认不播");
        eq(d.pattern, HaloAnim.PATTERN_GRADIENT, "默认图案");
        eq(d.speedMs, 2000, "默认速度");
        eq(d.bright, 100, "默认亮度");
        eq(d.colors[0], 0xFFFF2979, "默认 c0");
        eq(d.colors[3], 0xFF9C27FF, "默认 c3");
        eq(d.rev, 0L, "默认 rev");

        HaloAnim s = new HaloAnim();
        s.on = true;
        s.pattern = HaloAnim.PATTERN_TRAIL;
        s.speedMs = 1600;
        s.bright = 85;
        s.colors = new int[]{0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
        s.rev = 7;
        String text = s.format();
        String expected =
                "HALOANIM 1\n"
                        + "rev=7\n"
                        + "on=1\n"
                        + "pattern=trail\n"
                        + "speed_ms=1600\n"
                        + "bright=85\n"
                        + "c0=FFFF2979\n"
                        + "c1=FFFF0000\n"
                        + "c2=FFFFD400\n"
                        + "c3=FF9C27FF\n";
        eq(text, expected, "HALOANIM 1 格式化");

        HaloAnim back = HaloAnim.parse(text);
        check(back != null, "格式化结果应可回读");
        check(back.on, "回读 on");
        eq(back.pattern, HaloAnim.PATTERN_TRAIL, "回读 pattern");
        eq(back.speedMs, 1600, "回读 speed_ms");
        eq(back.bright, 85, "回读 bright");
        eq(back.rev, 7L, "回读 rev");
        eq(back.colors[0], 0xFFFF2979, "回读 c0");
        eq(back.colors[1], 0xFFFF0000, "回读 c1");
        eq(back.colors[2], 0xFFFFD400, "回读 c2");
        eq(back.colors[3], 0xFF9C27FF, "回读 c3");

        // 只有头：用默认值（与执行器一致）。
        HaloAnim empty = HaloAnim.parse("HALOANIM 1\n");
        check(empty != null, "只有头应合法");
        eq(empty.pattern, HaloAnim.PATTERN_GRADIENT, "只有头默认图案");
        eq(empty.speedMs, 2000, "只有头默认速度");
        eq(empty.rev, 0L, "只有头默认 rev");

        // 注释/空行/CRLF/未知键忽略/重复键后者生效/6 位补 FF。
        String messy =
                "\r\n# comment\r\nHALOANIM 1\r\n"
                        + "rev=42\r\non=1\npattern=2\nbright=0\non=0\n"
                        + "c0=FF112233\nc1=445566\nc2=FF778899\nc3=FFAABBCC\n"
                        + "future_key=whatever\n";
        HaloAnim m = HaloAnim.parse(messy);
        check(m != null, "带注释/未知键应可解析");
        eq(m.rev, 42L, "rev=42");
        check(!m.on, "on 后者覆盖");
        eq(m.pattern, HaloAnim.PATTERN_TRAIL, "pattern 数字 id");
        eq(m.bright, 0, "bright=0");
        eq(m.colors[1], 0xFF445566, "6 位颜色补 FF");
        eq(m.colors[0], 0xFF112233, "8 位颜色保留");

        // 颜色 0x80000000 是合法 ARGB，不能被当成错误哨兵。
        HaloAnim alpha = HaloAnim.parse("HALOANIM 1\nc0=80000000\n");
        check(alpha != null, "c0=80000000 应合法");
        eq(alpha.colors[0], 0x80000000, "c0 保留最高位 ARGB");

        // 钳制与上限。
        HaloAnim clamp = HaloAnim.parse(
                "HALOANIM 1\nspeed_ms=1\nbright=999\nrev=2147483647\npattern=4\n");
        check(clamp != null, "钳制用例应合法");
        eq(clamp.speedMs, HaloAnim.SPEED_MIN, "speed 下界");
        eq(clamp.bright, HaloAnim.BRIGHT_MAX, "bright 上界");
        eq(clamp.rev, (long) HaloAnim.REV_MAX, "rev 上限");
        eq(clamp.pattern, HaloAnim.PATTERN_BREATHE2, "pattern=4");
        HaloAnim clamp2 = HaloAnim.parse("HALOANIM 1\nspeed_ms=99999\nbright=0\n");
        check(clamp2 != null, "第二组钳制用例");
        eq(clamp2.speedMs, HaloAnim.SPEED_MAX, "speed 上界");
        eq(clamp2.bright, 0, "bright 下界 0");

        // 错误用例：与执行器解析语义一致（整份拒绝；空/无头/版本/格式/图案/颜色/rev/过长）。
        check(HaloAnim.parse(null) == null, "null 拒绝");
        check(HaloAnim.parse("") == null, "空文本拒绝");
        check(HaloAnim.parse("HELLO\n") == null, "无 HALOANIM 头拒绝");
        check(HaloAnim.parse("HALOANIM\n") == null, "缺版本拒绝");
        check(HaloAnim.parse("HALOANIM 2\n") == null, "版本 2 拒绝");
        check(HaloAnim.parse("HALOANIM 0\n") == null, "版本 0 拒绝");
        check(HaloAnim.parse("HALOANIM 1\npattern=rainbow\n") == null, "未知图案拒绝");
        check(HaloAnim.parse("HALOANIM 1\npattern=5\n") == null, "图案 5 拒绝");
        check(HaloAnim.parse("HALOANIM 1\non=2\n") == null, "on=2 拒绝");
        check(HaloAnim.parse("HALOANIM 1\non=-1\n") == null, "on=-1 拒绝");
        check(HaloAnim.parse("HALOANIM 1\nbright=abc\n") == null, "非数字 bright 拒绝");
        check(HaloAnim.parse("HALOANIM 1\nrev=-1\n") == null, "负 rev 拒绝");
        check(HaloAnim.parse("HALOANIM 1\nrev=2147483648\n") == null, "rev 超 int32 拒绝");
        check(HaloAnim.parse("HALOANIM 1\nc0=GGGGGG\n") == null, "非法颜色拒绝");
        check(HaloAnim.parse("HALOANIM 1\nc0=FFF\n") == null, "3 位颜色拒绝");
        check(HaloAnim.parse("HALOANIM 1\nc0=0x112233\n") == null, "0x 前缀颜色拒绝");
        check(HaloAnim.parse("HALOANIM 1\njust_a_line\n") == null, "无等号行拒绝");
        check(HaloAnim.parse("HALOANIM 1\n=1\n") == null, "空 key 拒绝");

        StringBuilder big = new StringBuilder("HALOANIM 1\non=1\n");
        for (int i = 0; i < HaloAnim.MAX_BYTES + 10; i++) big.append('#');
        check(HaloAnim.parse(big.toString()) == null, "超过 4096 字节拒绝");

        // 归一化：非法数组/范围。
        HaloAnim norm = new HaloAnim();
        norm.colors = new int[]{1, 2};
        norm.pattern = 99;
        norm.speedMs = -1;
        norm.bright = 200;
        norm.rev = -5;
        norm.normalize();
        eq(norm.colors.length, 4, "颜色数组补齐到 4");
        eq(norm.colors[0], 1, "补齐保留原值");
        eq(norm.colors[2], HaloAnim.DEFAULT_COLORS[2], "缺位用默认色");
        eq(norm.pattern, HaloAnim.PATTERN_GRADIENT, "非法图案归一");
        eq(norm.speedMs, HaloAnim.SPEED_MIN, "非法速度归一");
        eq(norm.bright, HaloAnim.BRIGHT_MAX, "非法亮度归一");
        eq(norm.rev, 0L, "非法 rev 归一");

        // copy 是独立副本。
        HaloAnim src = HaloAnim.defaults();
        src.on = true;
        src.rev = 5;
        src.colors[0] = 0xFF010203;
        HaloAnim cp = src.copy();
        cp.on = false;
        cp.rev = 6;
        cp.colors[0] = 0xFF040506;
        check(src.on, "copy 不改源 on");
        eq(src.rev, 5L, "copy 不改源 rev");
        eq(src.colors[0], 0xFF010203, "copy 不改源 colors");
    }

    private static void testHaloAnimFrameVectors() {
        int[] out = new int[4];
        HaloAnim s = new HaloAnim();
        s.pattern = HaloAnim.PATTERN_GRADIENT;
        s.speedMs = 2000;
        s.bright = 100;
        s.colors = HaloAnim.DEFAULT_COLORS.clone();

        // 向量来自 engine 原型 halo_anim_frame（C 侧同参数打印）；预览必须逐帧一致。
        HaloAnim.frame(s, 0, out);
        eq(out[0], 0xFFC82979, "gradient t=0 c0");
        eq(out[1], 0xFFC80000, "gradient t=0 c1");
        eq(out[2], 0xFFC8C800, "gradient t=0 c2");
        eq(out[3], 0xFF9C27C8, "gradient t=0 c3");
        HaloAnim.frame(s, 500, out);
        eq(out[0], 0xFF9C27C8, "gradient t=500 c0");
        eq(out[1], 0xFFC82979, "gradient t=500 c1");
        eq(out[2], 0xFFC80000, "gradient t=500 c2");
        eq(out[3], 0xFFC8C800, "gradient t=500 c3");
        HaloAnim.frame(s, 1000, out);
        eq(out[0], 0xFFC8C800, "gradient t=1000 c0");
        eq(out[1], 0xFF9C27C8, "gradient t=1000 c1");
        eq(out[2], 0xFFC82979, "gradient t=1000 c2");
        eq(out[3], 0xFFC80000, "gradient t=1000 c3");
        HaloAnim.frame(s, 1500, out);
        eq(out[0], 0xFFC80000, "gradient t=1500 c0");
        eq(out[1], 0xFFC8C800, "gradient t=1500 c1");
        eq(out[2], 0xFF9C27C8, "gradient t=1500 c2");
        eq(out[3], 0xFFC82979, "gradient t=1500 c3");
        HaloAnim.frame(s, 1999, out);
        eq(out[0], 0xFFC82979, "gradient t=1999 c0");
        eq(out[1], 0xFFC80000, "gradient t=1999 c1");
        eq(out[2], 0xFFC8C801, "gradient t=1999 c2");
        eq(out[3], 0xFF9C27C8, "gradient t=1999 c3");
        HaloAnim.frame(s, 2666, out);
        eq(out[0], 0xFFBD60AA, "gradient t=2666 c0");
        eq(out[1], 0xFFC828A5, "gradient t=2666 c1");
        eq(out[2], 0xFFC80E28, "gradient t=2666 c2");
        eq(out[3], 0xFFC88E00, "gradient t=2666 c3");

        int[] alt = {0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC};

        s.pattern = HaloAnim.PATTERN_TRAIL;
        s.speedMs = 1600;
        s.bright = 85;
        s.colors = alt.clone();
        HaloAnim.frame(s, 0, out);
        eq(out[0], 0x00112233, "trail t=0 c0");
        eq(out[1], 0xD8445566, "trail t=0 c1");
        eq(out[2], 0x8F778899, "trail t=0 c2");
        eq(out[3], 0x47AABBC8, "trail t=0 c3");
        HaloAnim.frame(s, 400, out);
        eq(out[0], 0xD8112233, "trail t=400 c0");
        eq(out[1], 0x8F445566, "trail t=400 c1");
        eq(out[2], 0x47778899, "trail t=400 c2");
        eq(out[3], 0x00AABBC8, "trail t=400 c3");
        HaloAnim.frame(s, 800, out);
        eq(out[0], 0x8F112233, "trail t=800 c0");
        eq(out[1], 0x47445566, "trail t=800 c1");
        eq(out[2], 0x00778899, "trail t=800 c2");
        eq(out[3], 0xD8AABBC8, "trail t=800 c3");
        HaloAnim.frame(s, 1200, out);
        eq(out[0], 0x47112233, "trail t=1200 c0");
        eq(out[1], 0x00445566, "trail t=1200 c1");
        eq(out[2], 0xD8778899, "trail t=1200 c2");
        eq(out[3], 0x8FAABBC8, "trail t=1200 c3");
        HaloAnim.frame(s, 1599, out);
        eq(out[0], 0x00112233, "trail t=1599 c0");
        eq(out[1], 0x00445566, "trail t=1599 c1");
        eq(out[2], 0x8F778899, "trail t=1599 c2");
        eq(out[3], 0x47AABBC8, "trail t=1599 c3");
        HaloAnim.frame(s, 2133, out);
        eq(out[0], 0xBE112233, "trail t=2133 c0");
        eq(out[1], 0x77445566, "trail t=2133 c1");
        eq(out[2], 0x2F778899, "trail t=2133 c2");
        eq(out[3], 0x00AABBC8, "trail t=2133 c3");

        s.pattern = HaloAnim.PATTERN_CHASE;
        s.speedMs = 1000;
        s.bright = 70;
        s.colors = alt.clone();
        HaloAnim.frame(s, 0, out);
        eq(out[0], 0x00112233, "chase t=0 c0");
        eq(out[1], 0xB2445566, "chase t=0 c1");
        eq(out[2], 0x00778899, "chase t=0 c2");
        eq(out[3], 0x00AABBC8, "chase t=0 c3");
        HaloAnim.frame(s, 250, out);
        eq(out[0], 0xB2112233, "chase t=250 c0");
        eq(out[1], 0x00445566, "chase t=250 c1");
        eq(out[2], 0x00778899, "chase t=250 c2");
        eq(out[3], 0x00AABBC8, "chase t=250 c3");
        HaloAnim.frame(s, 500, out);
        eq(out[0], 0x00112233, "chase t=500 c0");
        eq(out[1], 0x00445566, "chase t=500 c1");
        eq(out[2], 0x00778899, "chase t=500 c2");
        eq(out[3], 0xB2AABBC8, "chase t=500 c3");
        HaloAnim.frame(s, 750, out);
        eq(out[0], 0x00112233, "chase t=750 c0");
        eq(out[1], 0x00445566, "chase t=750 c1");
        eq(out[2], 0xB2778899, "chase t=750 c2");
        eq(out[3], 0x00AABBC8, "chase t=750 c3");
        HaloAnim.frame(s, 999, out);
        eq(out[0], 0x00112233, "chase t=999 c0");
        eq(out[1], 0xB0445566, "chase t=999 c1");
        eq(out[2], 0x00778899, "chase t=999 c2");
        eq(out[3], 0x00AABBC8, "chase t=999 c3");

        s.pattern = HaloAnim.PATTERN_STEP;
        s.bright = 50;
        s.colors = alt.clone();
        HaloAnim.frame(s, 0, out);
        eq(out[0], 0x00112233, "step t=0 c0");
        eq(out[1], 0x00445566, "step t=0 c1");
        eq(out[2], 0x00778899, "step t=0 c2");
        eq(out[3], 0x00AABBC8, "step t=0 c3");
        HaloAnim.frame(s, 250, out);
        eq(out[0], 0x19112233, "step t=250 c0");
        eq(out[1], 0x7F445566, "step t=250 c1");
        eq(out[2], 0x00778899, "step t=250 c2");
        eq(out[3], 0x00AABBC8, "step t=250 c3");
        HaloAnim.frame(s, 500, out);
        eq(out[0], 0x7F112233, "step t=500 c0");
        eq(out[1], 0x7F445566, "step t=500 c1");
        eq(out[2], 0x00778899, "step t=500 c2");
        eq(out[3], 0x34AABBC8, "step t=500 c3");
        HaloAnim.frame(s, 750, out);
        eq(out[0], 0x7F112233, "step t=750 c0");
        eq(out[1], 0x7F445566, "step t=750 c1");
        eq(out[2], 0x4F778899, "step t=750 c2");
        eq(out[3], 0x7FAABBC8, "step t=750 c3");
        HaloAnim.frame(s, 999, out);
        eq(out[0], 0x7F112233, "step t=999 c0");
        eq(out[1], 0x7F445566, "step t=999 c1");
        eq(out[2], 0x7F778899, "step t=999 c2");
        eq(out[3], 0x7FAABBC8, "step t=999 c3");

        s.pattern = HaloAnim.PATTERN_BREATHE2;
        s.speedMs = 1200;
        s.bright = 60;
        s.colors = alt.clone();
        HaloAnim.frame(s, 0, out);
        eq(out[0], 0x1E112233, "breathe2 t=0 c0");
        eq(out[1], 0x1E112233, "breathe2 t=0 c1");
        eq(out[2], 0x1E112233, "breathe2 t=0 c2");
        eq(out[3], 0x1E112233, "breathe2 t=0 c3");
        HaloAnim.frame(s, 300, out);
        eq(out[0], 0x5B2B3C4D, "breathe2 t=300 c0");
        eq(out[3], 0x5B2B3C4D, "breathe2 t=300 c3");
        HaloAnim.frame(s, 600, out);
        eq(out[0], 0x99445566, "breathe2 t=600 c0");
        eq(out[1], 0x99445566, "breathe2 t=600 c1");
        eq(out[2], 0x99445566, "breathe2 t=600 c2");
        eq(out[3], 0x99445566, "breathe2 t=600 c3");
        HaloAnim.frame(s, 1199, out);
        eq(out[0], 0x1E112233, "breathe2 t=1199 c0");
        HaloAnim.frame(s, 1600, out);
        eq(out[0], 0x78374859, "breathe2 t=1600 c0");

        // 静态帧：四色各按亮度缩放；RGB 强制 ≤200；亮度 0 全灭。
        int[] sc = HaloAnim.DEFAULT_COLORS.clone();
        HaloAnim.staticFrame(sc, 100, out);
        eq(out[0], 0xFFC82979, "static 默认 c0");
        eq(out[1], 0xFFC80000, "static 默认 c1");
        eq(out[2], 0xFFC8C800, "static 默认 c2");
        eq(out[3], 0xFF9C27C8, "static 默认 c3");
        HaloAnim.staticFrame(sc, 0, out);
        eq(out[0], 0x00C82979, "static bright=0 全灭 alpha");
        HaloAnim.staticFrame(sc, 50, out);
        eq(out[0], 0x7FC82979, "static bright=50 alpha（255*50*100/10000=127）");
        eq(HaloAnim.applyColor(0xFFFFFFFF, 100, 100), 0xFFC8C8C8, "RGB 压到 200");
        eq(HaloAnim.applyColor(0xFF102030, 50, 50), 0x3F102030, "A = a*bright*env/10000");

        // 越界/负时间：与执行器 t<0 按 0 处理；数组不够时不越界。
        s.pattern = HaloAnim.PATTERN_GRADIENT;
        s.speedMs = 2000;
        s.bright = 100;
        s.colors = HaloAnim.DEFAULT_COLORS.clone();
        HaloAnim.frame(s, -100, out);
        eq(out[0], 0xFFC82979, "负时间按 0");
        HaloAnim.frame(s, 0, new int[2]);
        eq(out[0], 0xFFC82979, "out 过短不写入");
        // 与 C 侧一致：图案非法走 default（breathe2）。
        HaloAnim weird = HaloAnim.defaults();
        weird.pattern = 99;
        weird.colors = new int[]{0xFFFF0000, 0xFF0000FF, 0xFF00FF00, 0xFFFFFFFF};
        weird.speedMs = 1000;
        weird.bright = 100;
        HaloAnim.frame(weird, 0, out);
        int[] exp = new int[4];
        HaloAnim bb = HaloAnim.defaults();
        bb.pattern = HaloAnim.PATTERN_BREATHE2;
        bb.colors = weird.colors;
        bb.speedMs = 1000;
        bb.bright = 100;
        HaloAnim.frame(bb, 0, exp);
        eq(out[0], exp[0], "非法图案按默认 breathe2");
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
}
