package com.monsterhalo;

/**
 * 本地体检包文本渲染（纯 Java，不读文件、不联网、不依赖 Android）。
 *
 * 所有内容由调用方采集后传入；取不到的字段传 null（或空串），渲染时明确写“未知/取不到”。
 * 报告不含账号、序列号、IMEI 等个人标识；root 只读内容取不到时标注原因。
 */
public final class HealthReport {
    public static final String TITLE = "Monster Halo 本地体检包";
    public static final String DISCLAIMER = "仅本机生成，分享前自行检查";
    public static final String PRIVACY_NOTE =
            "不会自动上传；只有你点复制 / 保存 / 分享后，内容才会离开本机。";
    public static final String DEVICE_NOTE = "本段不含账号、设备序列号、IMEI 等个人标识。";
    public static final String UNKNOWN = "未知";
    public static final String ROOT_FILTER_PATH = "/data/adb/monster_halo_pub/filter";
    public static final String ROOT_LOG_PATH = "/data/adb/monster_halo_pub/halo_hook_pub.log";
    public static final int RAW_STATUS_LIMIT = 8192;
    public static final int FILTER_LIMIT = 1024;
    public static final int LOG_LIMIT = 16384;

    /** 采集结果。字段全部是普通字符串，方便纯 Java 测试。 */
    public static final class Input {
        public String generatedAt;

        // 设备与系统
        public String manufacturer;
        public String model;
        public String device;
        public String board;
        public String hardware;
        public String product;
        public String androidRelease;
        public String sdkInt;
        public String securityPatch;
        public String buildId;
        public String buildDisplay;
        public String buildIncremental;
        public String buildTags;
        public String buildType;
        public String fingerprint;
        public String kernelVersion;

        // App 与执行器
        public String packageName;
        public String appVersion;
        public String builtinHookVersion;
        public String runningHookVersion;
        public String proto;
        /** 状态文件是否新鲜（8 秒内）。不新鲜时不判断版本是否可更新。 */
        public boolean statusFresh;

        // 状态文件
        public String statusPath;
        public String statusNote;
        public String rawStatus;

        // root 只读内容
        public String rootSummary;
        public String filterText;
        public String filterNote;
        public String logText;
        public String logNote;
        /** 日志尾部最多几行，用于标题说明；缺省按 80。 */
        public String logLines;
    }

    private HealthReport() {
    }

    public static String render(Input in) {
        if (in == null) in = new Input();
        StringBuilder sb = new StringBuilder(4096);
        sb.append(Lang.tr(TITLE)).append('\n');
        sb.append(Lang.tr(DISCLAIMER)).append('\n');
        sb.append(Lang.tr(PRIVACY_NOTE)).append('\n');
        sb.append(Lang.tr("生成时间：")).append(orUnknown(in.generatedAt)).append('\n');
        sb.append('\n');

        sb.append(Lang.tr("[设备与系统]\n"));
        line(sb, Lang.tr("厂商"), in.manufacturer);
        line(sb, Lang.tr("型号"), in.model);
        line(sb, Lang.tr("设备代号"), in.device);
        line(sb, Lang.tr("主板"), in.board);
        line(sb, Lang.tr("硬件"), in.hardware);
        line(sb, Lang.tr("产品"), in.product);
        line(sb, Lang.tr("Android 版本"), in.androidRelease);
        line(sb, "SDK", in.sdkInt);
        line(sb, Lang.tr("安全补丁"), in.securityPatch);
        line(sb, Lang.tr("系统构建号"), in.buildId);
        line(sb, Lang.tr("显示构建"), in.buildDisplay);
        line(sb, Lang.tr("增量版本"), in.buildIncremental);
        line(sb, Lang.tr("构建标签"), in.buildTags);
        line(sb, Lang.tr("构建类型"), in.buildType);
        line(sb, Lang.tr("构建指纹"), in.fingerprint);
        line(sb, Lang.tr("内核"), in.kernelVersion);
        sb.append(Lang.tr("说明：")).append(Lang.tr(DEVICE_NOTE)).append('\n');
        sb.append('\n');

        sb.append(Lang.tr("[App 与执行器]\n"));
        line(sb, Lang.tr("包名"), in.packageName);
        line(sb, Lang.tr("App 版本"), in.appVersion);
        line(sb, Lang.tr("内置执行器版本"), in.builtinHookVersion);
        line(sb, Lang.tr("运行中执行器版本"), in.runningHookVersion);
        line(sb, Lang.tr("协议"), HaloStatus.displayProto(in.proto));
        line(sb, Lang.tr("版本检查"), in.statusFresh
                ? HaloStatus.versionCheckText(in.runningHookVersion, in.builtinHookVersion)
                : Lang.tr("无法判断（状态文件不新鲜或缺失）"));
        sb.append('\n');

        sb.append(Lang.tr("[状态文件]\n"));
        line(sb, Lang.tr("路径"), in.statusPath);
        line(sb, Lang.tr("读取情况"), in.statusNote);
        sb.append(Lang.tr("原始状态 JSON：\n"));
        if (in.rawStatus != null && in.rawStatus.length() > 0) {
            appendLimited(sb, in.rawStatus, RAW_STATUS_LIMIT, false);
        } else {
            sb.append(Lang.tr("（无原始状态：")).append(orUnknown(in.statusNote)).append(Lang.tr("）\n"));
        }
        sb.append('\n');

        sb.append(Lang.tr("[root 只读内容]\n"));
        line(sb, Lang.tr("状态"), in.rootSummary);
        sb.append(Lang.tr("filter（")).append(ROOT_FILTER_PATH).append(Lang.tr("）：\n"));
        appendSection(sb, in.filterText, in.filterNote, FILTER_LIMIT, false);
        String lines = in.logLines == null || in.logLines.trim().length() == 0 ? "80" : in.logLines.trim();
        sb.append(Lang.tr("日志尾部（")).append(ROOT_LOG_PATH).append(Lang.tr("，最多 ")).append(lines).append(Lang.tr(" 行）：\n"));
        appendSection(sb, in.logText, in.logNote, LOG_LIMIT, true);
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, String value) {
        sb.append(label).append(Lang.tr("：")).append(orUnknown(value)).append('\n');
    }

    private static String orUnknown(String s) {
        if (s == null) return Lang.tr(UNKNOWN);
        String t = s.trim();
        return t.length() == 0 ? Lang.tr(UNKNOWN) : t;
    }

    /** 内容为 null 表示取不到，写明原因；空串表示取到但为空。 */
    private static void appendSection(StringBuilder sb, String text, String note, int limit,
                                      boolean keepEnd) {
        if (text == null) {
            sb.append(Lang.tr("取不到"));
            if (note != null && note.trim().length() > 0) {
                sb.append(Lang.tr("（")).append(note.trim()).append(Lang.tr("）"));
            }
            sb.append('\n');
            return;
        }
        if (text.length() == 0) {
            sb.append(Lang.tr("（空）\n"));
            return;
        }
        appendLimited(sb, text, limit, keepEnd);
    }

    private static void appendLimited(StringBuilder sb, String text, int limit, boolean keepEnd) {
        String t = text;
        if (t.endsWith("\n")) t = t.substring(0, t.length() - 1);
        boolean truncated = t.length() > limit;
        int start = 0;
        int end = t.length();
        if (truncated) {
            if (keepEnd) start = t.length() - limit;
            else end = limit;
            if (start > 0 && start < t.length()
                    && Character.isLowSurrogate(t.charAt(start))
                    && Character.isHighSurrogate(t.charAt(start - 1))) {
                start++;
            }
            if (end < t.length() && end > 0
                    && Character.isHighSurrogate(t.charAt(end - 1))
                    && Character.isLowSurrogate(t.charAt(end))) {
                end--;
            }
        }
        sb.append(t, start, end).append('\n');
        if (truncated) {
            sb.append(Lang.tr("（内容过长，已截断；原长 ")).append(t.length()).append(Lang.tr(" 字符）\n"));
        }
    }
}
