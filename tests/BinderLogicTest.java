package com.monsterhalo;

/**
 * 免 root Binder 路线的纯逻辑测试：不依赖 Android，可在 CI 直接跑。
 * 重点锁住官方 startLightJson 必需字段、四灯颜色格式和 8 种样式映射。
 */
public final class BinderLogicTest {

    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    private static void contains(String s, String needle) {
        check(s != null && s.contains(needle), "missing " + needle + " in " + s);
    }

    private static void notContains(String s, String needle) {
        check(s == null || !s.contains(needle), "unexpected " + needle + " in " + s);
    }

    public static void main(String[] args) {
        strobeJson();
        permanentAndCount();
        smoothTemplateSet();
        presetTable();
        jsonEscaping();
        clamping();
        System.out.println("binder logic tests: OK (" + checks + " checks)");
    }

    private static void strobeJson() {
        int[] colors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF};
        BinderEffect.Seg seg = BinderEffect.strobe(colors, 1000, 8);
        seg.brightness = 77;
        String json = BinderEffect.jsonFor(seg, "test");

        contains(json, "\"sceneId\":0");
        contains(json, "\"keepGoingOnScreenOff\":true");
        contains(json, "\"repeat\":1");
        contains(json, "\"combineName\":\"test\"");
        contains(json, "\"type\":\"strobe\"");
        contains(json, "\"lightName\":\"test\"");
        contains(json, "\"brightness\":77");
        contains(json, "\"periodTime\":1000");
        contains(json, "\"count\":8");
        contains(json, "\"totalTime\":8000");
        contains(json, "\"isCountPriority\":true");
        contains(json, "\"firstLightColor\":\"FF0000\"");
        contains(json, "\"secondLightColor\":\"00FF00\"");
        contains(json, "\"thirdLightColor\":\"0000FF\"");
        contains(json, "\"fourthLightColor\":\"FFFFFF\"");
        contains(json, "\"subType\":0");
        contains(json, "\"riseTime\":333");
        contains(json, "\"holdTime\":166");
        contains(json, "\"fallTime\":333");
        contains(json, "\"closeTime\":166");
        notContains(json, "#");
        notContains(json, "0x");

        BinderEffect effect = BinderEffect.of("two", seg, BinderEffect.breathe(colors, 500, 2));
        contains(effect.toJson(), "\"effects\":[");
        contains(effect.toJson(), "\"type\":\"marquee\"");
        check(effect.totalDuration() == 9000, "total duration");
        check("x".length() == 1, "sanity");
    }

    private static void permanentAndCount() {
        int[] colors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF};
        BinderEffect.Seg seg = BinderEffect.strobe(colors, 1000, 8);
        String forever = BinderEffect.jsonFor(seg, "perm", -1, 0, 0);
        contains(forever, "\"repeat\":-1");
        contains(forever, "\"count\":0");
        contains(forever, "\"totalTime\":0");
        String finite = BinderEffect.jsonFor(seg, "finite", -1, 0, 3);
        contains(finite, "\"repeat\":-1");
        contains(finite, "\"count\":3");
        contains(finite, "\"totalTime\":0");
        String normal = BinderEffect.jsonFor(seg, "normal");
        contains(normal, "\"repeat\":1");
        contains(normal, "\"count\":8");
        contains(normal, "\"totalTime\":8000");
        check(BinderPolicy.repeat(true) == -1 && BinderPolicy.repeat(false) == -1, "repeat policy");
        check(BinderPolicy.totalTimeOverride(true) == 0
                && BinderPolicy.totalTimeOverride(false) == 0, "total policy");
        check(BinderPolicy.countOverride(true) == 0
                && BinderPolicy.countOverride(false) == -1, "count policy");
        check(BinderPolicy.systemLoopsSingle(true, 1), "single permanent");
        check(!BinderPolicy.systemLoopsSingle(true, 2), "multi must renew");
        check(!BinderPolicy.systemLoopsSingle(false, 1), "finite must finish");
        check(BinderPolicy.finishAfterSegment(false, 0, 1), "finite single finish");
        check(!BinderPolicy.finishAfterSegment(true, 0, 1), "permanent no finish");
        check(BinderPolicy.nextDelay(false, 2000, 80) == 2080, "finite delay");
        check(BinderPolicy.nextDelay(true, 2000, 80) < 2000, "permanent early handoff");
        check(BinderStopPolicy.cleaned(true, true), "stopAll + black");
        check(!BinderStopPolicy.cleaned(true, false), "black rejected");
        check(!BinderStopPolicy.cleaned(false, true), "stopAll failed");
        check(BinderStopPolicy.retryAllowed(0), "retry from zero");
        check(BinderStopPolicy.retryAllowed(BinderStopPolicy.MAX_RETRIES - 1), "last retry");
        check(!BinderStopPolicy.retryAllowed(BinderStopPolicy.MAX_RETRIES), "retry cap");
        BinderCustom.Template frost = BinderPresets.templateForStyle(38, colors, 77, 2000, 6);
        check(frost.segs.get(0).periodMs == 420, "new template keeps its own speed");
        check(frost.segs.get(0).count == 6, "new template count");
        BinderCustom.Template frostFast = BinderPresets.templateForStyle(38, colors, 77, 1000, 6);
        check(frostFast.segs.get(0).periodMs == 210, "speed slider scales");
        BinderCustom.Template star = BinderPresets.templateForStyle(7, colors, 77, 2000, 6);
        check(star.segs.size() == 2, "multi template size");
        check(star.segs.get(0).periodMs == 1200, "multi first speed");
        check(star.segs.get(0).count == 6, "multi first count");
        check(star.segs.get(1).periodMs == 2300, "multi ratio preserved");
        check(BinderPresets.templateForStyle(9, colors, 77, 2000, 6).segs.get(0).periodMs
                != frost.segs.get(0).periodMs, "templates have distinct speeds");
    }

    private static void smoothTemplateSet() {
        check("方波".equals(BinderPresets.NAMES[4])
                && "彗星".equals(BinderPresets.NAMES[5])
                && "交替".equals(BinderPresets.NAMES[6]), "original 7 kept");
        int[] colors = {0xFFFF2979, 0xFF00E5FF, 0xFFFFD400, 0xFF9C27FF};
        for (int i = 0; i < 7; i++) {
            BinderEffect e = BinderPresets.create(i, colors, 90, 2000, 8);
            if (i == 4) check("marquee".equals(e.segs.get(0).type)
                    && e.segs.get(0).subType == BinderEffect.M_SQUARE, "original square");
            if (i == 5) check("marquee".equals(e.segs.get(0).type)
                    && e.segs.get(0).subType == BinderEffect.M_COMET, "original comet");
            if (i == 6) check("marquee".equals(e.segs.get(0).type)
                    && e.segs.get(0).subType == BinderEffect.M_ALT, "original alt");
        }
        for (int i = 7; i < BinderPresets.NAMES.length; i++) {
            BinderEffect e = BinderPresets.create(i, colors, 90, 2000, 8);
            for (BinderEffect.Seg seg : e.segs) {
                if ("marquee".equals(seg.type)) {
                    check(seg.subType != BinderEffect.M_SQUARE
                            && seg.subType != BinderEffect.M_COMET
                            && seg.subType != BinderEffect.M_ALT,
                            "dropped underlying kind in style " + i);
                }
            }
        }
    }

    private static void presetTable() {
        int[] colors = {0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
        check(BinderPresets.NAMES.length == 52, "7 basic + 45 color styles");
        check(BinderPresets.HINTS.length == 52, "52 hints");
        check(BinderPresets.PREVIEW_MODES.length == 52, "52 preview modes");
        String[] allowed = {"\"type\":\"strobe\"", "\"type\":\"marquee\"", "\"type\":\"breathing\""};
        for (int i = 0; i < BinderPresets.NAMES.length; i++) {
            BinderEffect e = BinderPresets.create(i, colors, 80, 1200, 3);
            check(e != null && !e.segs.isEmpty(), "style " + i + " has segment");
            String json = e.toJson();
            boolean ok = false;
            for (String a : allowed) {
                if (json.contains(a)) ok = true;
            }
            check(ok, "style " + i + " JSON type allowed");
            notContains(json, "\"type\":\"flash\"");
            notContains(json, "\"type\":\"laser\"");
            if (i < BinderPresets.NEW_START) check(json.contains("\"brightness\":80"), "style " + i + " brightness");
            else check(json.contains("\"brightness\":"), "style " + i + " brightness");

            for (BinderEffect.Seg seg : e.segs) {
                check(seg.durationMs() >= 50, "style " + i + " duration");
            }
        }
        for (int i = BinderPresets.NEW_START; i < BinderPresets.NAMES.length; i++) {
            BinderEffect e = BinderPresets.create(i, colors, 80, 1200, 3);
            for (BinderEffect.Seg seg : e.segs) {
                check(seg.subType != BinderEffect.M_SQUARE, "new style " + i + " must not use square");
                check(seg.subType != BinderEffect.M_COMET, "new style " + i + " must not use comet");
            }
        }
        BinderEffect strobe = BinderPresets.create(0, colors, 100, 1000, 8);
        check(strobe.segs.size() == 1, "strobe one segment");
        check(strobe.segs.get(0).durationMs() == 8000, "strobe duration");
        check(BinderPresets.clampStyle(-1) == 0, "style clamp low");
        check(BinderPresets.clampStyle(99) == 51, "style clamp high");
        check(BinderPresets.migrateV1Style(0) == 0, "v1 solid removed");
        check(BinderPresets.migrateV1Style(1) == 0, "v1 strobe shifts");
        check(BinderPresets.migrateV1Style(8) == 7, "v1 heart old index shifts");
        check(BinderPresets.migrateStyle(7, 2) == 3, "v2 heart becomes breathe");
        check(BinderPresets.migrateStyle(8, 1) == 3, "v1 heart becomes breathe");
        check(BinderPresets.migrateStyle(3, 3) == 3, "v3 breathe unchanged");
        check(BinderPresets.migrateStyle(99, 3) == 51, "v3 clamps");
        BinderCustom.Template tpl = BinderCustom.newTemplate(colors);
        BinderCustom.Segment s2 = new BinderCustom.Segment();
        s2.kind = 4;
        s2.periodMs = 1500;
        s2.count = 3;
        s2.brightness = 60;
        s2.colors = BinderEffect.rgb(0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC);
        tpl.segs.add(s2);
        String spec = BinderCustom.formatSpec(tpl.segs);
        java.util.List<BinderCustom.Segment> back = BinderCustom.parseSpec(spec);
        check(back.size() == 2, "custom spec roundtrip segments");
        check(back.get(1).kind == 4 && back.get(1).periodMs == 1500, "custom spec fields");
        check(back.get(1).colors[2] == 0xFF778899, "custom spec colors");
        BinderEffect built = BinderCustom.build("mine", back);
        check(built.segs.size() == 2, "custom build segments");
        check(built.segs.get(1).brightness == 60, "custom build brightness");
        check(built.toJson().contains("\"effects\":["), "custom build json");
        check(BinderCustom.parseSpec("9,1000,8,100,FFFFFFFF,FFFFFFFF,FFFFFFFF,FFFFFFFF").isEmpty(),
                "custom spec rejects bad kind");
        check(BinderCustom.previewModeForKind(4) == 4, "custom preview mode");
        check(!BinderPresets.isFixedPalette(6), "basic style uses user colors");
        check(BinderPresets.isFixedPalette(7), "color style uses fixed palette");
        int[] userA = {0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC};
        int[] userB = {0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000};
        int[] pa = BinderPresets.colorsForStyle(7, userA);
        int[] pb = BinderPresets.colorsForStyle(7, userB);
        for (int i = 0; i < 4; i++) check(pa[i] == pb[i], "fixed palette ignores user colors");
        int[] base = BinderPresets.colorsForStyle(0, userA);
        for (int i = 0; i < 4; i++) check(base[i] == userA[i], "base style uses user colors");
    }

    private static void jsonEscaping() {
        BinderEffect.Seg seg = BinderEffect.strobe(new int[]{0, 0, 0, 0}, 1000, 2);
        String json = BinderEffect.jsonFor(seg, "a\"b\\c\n");
        contains(json, "\"lightName\":\"a\\\"b\\\\c\\n\"");
    }

    private static void clamping() {
        BinderEffect.Seg seg = BinderEffect.strobe(new int[]{0x123456, 1, 2, 3}, 1, 0);
        check(seg.durationMs() == 50, "period/count clamp");
        check(BinderEffect.clamp(200, 1, 100) == 100, "brightness clamp");
        check(BinderEffect.hex(0x1A2B3C) != null && BinderEffect.hex(0x1A2B3C).equals("1A2B3C"),
                "hex uppercase");
        check(BinderEffect.hex(0xFF000001) != null && BinderEffect.hex(0xFF000001).equals("000001"),
                "hex strips alpha");
    }
}
