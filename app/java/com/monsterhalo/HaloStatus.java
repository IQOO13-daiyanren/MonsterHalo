package com.monsterhalo;

/**
 * 执行器状态 JSON 的纯读取，以及版本/协议/状态文案（无 Android 依赖）。
 *
 * 状态文件由执行器每 150ms 左右重写；旧执行器可能没有 attached / intercept_ok，
 * v22.9 之前的执行器可能没有 hook_version / proto。这里全部按“缺字段给默认值”处理，
 * 保持 App 原来的“旧执行器 · 未验证”等状态语义不变。
 */
public final class HaloStatus {
    /** 运行版本缺失或与内置版本不一致时，状态胶囊里追加的低调提示。 */
    public static final String UPDATE_HINT = "执行器可更新";
    public static final String UNKNOWN = "未知";

    public final boolean hasAttach;
    public final boolean hasIntercept;
    public final boolean hasApply;
    public final int attached;
    public final int interceptOk;
    public final int applyOk;
    /** 执行器上报的版本；旧执行器或字段缺失时为 null。 */
    public final String hookVersion;
    /** 执行器上报的协议（unknown / 312 / 304）；缺失时为 null。 */
    public final String proto;

    private HaloStatus(boolean hasAttach, boolean hasIntercept, boolean hasApply,
                       int attached, int interceptOk, int applyOk,
                       String hookVersion, String proto) {
        this.hasAttach = hasAttach;
        this.hasIntercept = hasIntercept;
        this.hasApply = hasApply;
        this.attached = attached;
        this.interceptOk = interceptOk;
        this.applyOk = applyOk;
        this.hookVersion = hookVersion;
        this.proto = proto;
    }

    public static HaloStatus parse(String raw) {
        String s = raw;
        boolean hasAttach = hasKey(s, "attached");
        boolean hasIntercept = hasKey(s, "intercept_ok");
        boolean hasApply = hasKey(s, "apply_ok");
        return new HaloStatus(
                hasAttach,
                hasIntercept,
                hasApply,
                jsonInt(s, "attached", 0),
                jsonInt(s, "intercept_ok", 0),
                jsonInt(s, "apply_ok", 1),
                jsonString(s, "hook_version"),
                jsonString(s, "proto"));
    }

    /** 与旧版 MainActivity.jsonInt 完全相同的宽松整数读取（只用于执行器状态）。 */
    public static int jsonInt(String s, String key, int def) {
        if (s == null || key == null) return def;
        int j = valueStart(s, key);
        if (j < 0) return def;
        int start = j;
        if (j < s.length() && s.charAt(j) == '-') j++;
        int digits = j;
        while (j < s.length() && Character.isDigit(s.charAt(j))) j++;
        if (digits == j) return def;
        try {
            return Integer.parseInt(s.substring(start, j));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 读取 JSON 字符串字段（支持常见转义）；缺失或格式不对返回 null。 */
    public static String jsonString(String s, String key) {
        if (s == null || key == null) return null;
        int j = valueStart(s, key);
        if (j < 0) return null;
        if (j >= s.length() || s.charAt(j) != '"') return null;
        j++;
        StringBuilder sb = new StringBuilder();
        while (j < s.length()) {
            char c = s.charAt(j++);
            if (c == '"') return sb.toString();
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (j >= s.length()) return null;
            char e = s.charAt(j++);
            switch (e) {
                case '"':
                    sb.append('"');
                    break;
                case '\\':
                    sb.append('\\');
                    break;
                case '/':
                    sb.append('/');
                    break;
                case 'b':
                    sb.append('\b');
                    break;
                case 'f':
                    sb.append('\f');
                    break;
                case 'n':
                    sb.append('\n');
                    break;
                case 'r':
                    sb.append('\r');
                    break;
                case 't':
                    sb.append('\t');
                    break;
                case 'u':
                    if (j + 4 > s.length()) return null;
                    int cp = 0;
                    for (int k = 0; k < 4; k++) {
                        int d = Character.digit(s.charAt(j + k), 16);
                        if (d < 0) return null;
                        cp = (cp << 4) | d;
                    }
                    sb.append((char) cp);
                    j += 4;
                    break;
                default:
                    return null;
            }
        }
        return null;
    }

    private static boolean hasKey(String s, String key) {
        return valueStart(s, key) >= 0;
    }

    /** 找到 "key" 后面的 ':' 及其后的第一个非空白字符；容忍冒号前后的 JSON 空白。 */
    private static int valueStart(String s, String key) {
        if (s == null || key == null) return -1;
        String needle = "\"" + key + "\"";
        int from = 0;
        while (true) {
            int i = s.indexOf(needle, from);
            if (i < 0) return -1;
            int j = i + needle.length();
            while (j < s.length() && Character.isWhitespace(s.charAt(j))) j++;
            if (j < s.length() && s.charAt(j) == ':') {
                j++;
                while (j < s.length() && Character.isWhitespace(s.charAt(j))) j++;
                return j;
            }
            from = i + needle.length();
        }
    }

    /** 粗判一段文本是否像执行器状态 JSON，避免空/截断/乱码文件被当成“已连接”。 */
    public static boolean looksLikeStatus(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.length() < 2 || s.charAt(0) != '{' || s.charAt(s.length() - 1) != '}') return false;
        return hasKey(s, "scene") || hasKey(s, "mode") || hasKey(s, "attached")
                || hasKey(s, "hook_version") || hasKey(s, "ts");
    }

    /**
     * 主状态文案，保持原来五档语义：
     * 未连接 / 旧执行器 · 未验证 / 已连接 · 拦截异常 / 已连接 · 未生效 / 已连接。
     */
    public static String statusLabel(boolean live, boolean hasAttach, boolean hasIntercept,
                                     boolean interceptOk, boolean applied) {
        if (!live) return Lang.tr("未连接");
        if (!hasAttach || !hasIntercept) return Lang.tr("旧执行器 · 未验证");
        if (!interceptOk) return Lang.tr("已连接 · 拦截异常");
        if (!applied) return Lang.tr("已连接 · 未生效");
        return Lang.tr("已连接");
    }

    /** 去掉首尾空白，并把 "v22.9" 归一成 "22.9"；空串视为缺失。 */
    public static String normalizeVersion(String v) {
        if (v == null) return null;
        String t = v.trim();
        if (t.length() == 0) return null;
        if (t.length() > 1 && (t.charAt(0) == 'v' || t.charAt(0) == 'V')
                && Character.isDigit(t.charAt(1))) {
            t = t.substring(1);
        }
        return t.length() == 0 ? null : t;
    }

    /**
     * 是否需要提示“执行器可更新”：
     * 运行版本缺失 → 是；内置版本未知 → 无法比较，不提示（运行版本也缺失时仍提示）；
     * 两者都有 → 不一致才提示。
     */
    public static boolean hasUpdateHint(String runningVersion, String builtinVersion) {
        String running = normalizeVersion(runningVersion);
        String builtin = normalizeVersion(builtinVersion);
        if (running == null) return true;
        if (builtin == null) return false;
        return !running.equals(builtin);
    }

    /**
     * 主状态文本。只有已连接（live）且需要提示时，才追加第二行小字“执行器可更新”；
     * 未连接时保持原来的“未连接”，不追加，避免把执行器没运行误报成可更新。
     * 用换行而不是同一行，是为了小屏顶部标题区不被挤压；调用方可对第二行单独上小字/淡色。
     */
    public static String statusText(String baseLabel, boolean live, String runningVersion,
                                    String builtinVersion) {
        if (baseLabel == null) return null;
        if (!live || !hasUpdateHint(runningVersion, builtinVersion)) return baseLabel;
        return baseLabel + "\n" + Lang.tr(UPDATE_HINT);
    }

    public static String displayVersion(String v) {
        String n = normalizeVersion(v);
        return n == null ? Lang.tr(UNKNOWN) : n;
    }

    public static String displayProto(String proto) {
        if (proto == null) return Lang.tr(UNKNOWN);
        String p = proto.trim();
        if (p.length() == 0) return Lang.tr(UNKNOWN);
        if ("unknown".equalsIgnoreCase(p)) return Lang.tr(UNKNOWN);
        if ("312".equals(p) || "312b".equalsIgnoreCase(p)) return "312B";
        if ("304".equals(p) || "304b".equalsIgnoreCase(p)) return "304B";
        return p;
    }

    /** 版本比较文案（体检包用）。 */
    public static String versionCheckText(String runningVersion, String builtinVersion) {
        String running = normalizeVersion(runningVersion);
        String builtin = normalizeVersion(builtinVersion);
        if (builtin == null) {
            if (running == null) return Lang.tr("执行器可更新（运行版本缺失，内置版本未知）");
            return Lang.tr("无法判断（内置版本未知）");
        }
        if (running == null) return Lang.tr("执行器可更新（运行版本缺失）");
        if (!running.equals(builtin)) return Lang.tr("执行器可更新（运行版本与内置不一致）");
        return Lang.tr("一致");
    }

    /**
     * 高级参数里的低调查看，两行小字：
     *   App 22.9（237） · 内置执行器 22.9
     *   运行执行器 22.9 · 协议 312B
     * 未连接时显示“运行执行器 未连接 · 协议 —”；版本不一致时在运行版本后加“（可更新）”。
     */
    public static String versionInfoText(String appVersion, String builtinVersion,
                                         String runningVersion, String proto, boolean live) {
        StringBuilder sb = new StringBuilder();
        sb.append("App ").append(displayVersion(appVersion))
                .append(Lang.tr(" · 内置执行器 ")).append(displayVersion(builtinVersion))
                .append('\n');
        if (live) {
            sb.append(Lang.tr("运行执行器 ")).append(displayVersion(runningVersion));
            if (hasUpdateHint(runningVersion, builtinVersion)) sb.append(Lang.tr("（可更新）"));
            sb.append(Lang.tr(" · 协议 ")).append(displayProto(proto));
        } else {
            sb.append(Lang.tr("运行执行器 未连接 · 协议 —"));
        }
        return sb.toString();
    }
}
