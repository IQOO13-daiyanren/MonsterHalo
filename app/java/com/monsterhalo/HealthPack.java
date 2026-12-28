package com.monsterhalo;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 本地体检包的 Android 侧数据采集与保存。
 *
 * 全程不联网、不申请权限：
 *  - 设备/系统/内核/App 版本直接读 Build / PackageManager / 系统属性；
 *  - 内置执行器版本读 APK assets/halo_hook_pub.version；
 *  - 状态原始 JSON 读 App 自己的外部私有目录；
 *  - root 内容只通过 RootHook 的固定只读 su 命令读取，取不到就在报告里注明。
 * 保存优先写“下载/MonsterHalo/”（Android 10+ MediaStore，无需存储权限），失败回退 App 私有目录；
 * 复制、系统分享由 MainActivity 在用户点击时触发，不会自动发送或上传。
 */
public final class HealthPack {
    public static final String BUILTIN_VERSION_ASSET = "halo_hook_pub.version";
    public static final String STATUS_FILE_NAME = "halo_status.json";
    public static final int LOG_LINES = 80;
    private static final long FRESH_MS = 8000L;
    private static final int STATUS_READ_LIMIT = 65536;
    private static volatile String cachedBuiltinVersion;
    private static volatile boolean builtinVersionLoaded;
    private static volatile String cachedAppVersion;
    private static volatile boolean appVersionLoaded;

    /** 语言切换后清掉带括号格式的版本标签缓存。 */
    static void clearVersionCache() {
        cachedAppVersion = null;
        appVersionLoaded = false;
    }

    private HealthPack() {
    }

    /** 读取 APK 内置执行器版本（assets/halo_hook_pub.version，纯版本号）。读不到返回 null。 */
    public static String builtinHookVersion(Context c) {
        if (builtinVersionLoaded) return cachedBuiltinVersion;
        if (c == null) return null;
        InputStream in = null;
        try {
            in = c.getAssets().open(BUILTIN_VERSION_ASSET);
            byte[] buf = new byte[64];
            int total = 0;
            while (total < buf.length) {
                int n = in.read(buf, total, buf.length - total);
                if (n <= 0) break;
                total += n;
            }
            if (total <= 0) return null;
            String v = new String(buf, 0, total, StandardCharsets.UTF_8).trim();
            cachedBuiltinVersion = v.length() == 0 ? null : v;
            builtinVersionLoaded = true;
            return cachedBuiltinVersion;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** App 版本展示：versionName（versionCode），取不到返回 null。 */
    public static String appVersionLabel(Context c) {
        if (appVersionLoaded) return cachedAppVersion;
        if (c == null) return null;
        try {
            android.content.pm.PackageInfo pi =
                    c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            String name = pi.versionName;
            long code = -1;
            if (Build.VERSION.SDK_INT >= 28) code = pi.getLongVersionCode();
            if (name == null || name.trim().length() == 0) {
                return code >= 0 ? Lang.tr("未知（") + code + Lang.tr("）") : null;
            }
            String v = name.trim();
            String label = code >= 0 ? v + Lang.tr("（") + code + Lang.tr("）") : v;
            cachedAppVersion = label;
            appVersionLoaded = true;
            return label;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 采集并渲染完整本地体检包。会通过 su 只读读取 filter/日志，可能短暂等待 root 授权；请勿在主线程调用。 */
    public static String buildReport(Context c) {
        HealthReport.Input in = new HealthReport.Input();
        in.generatedAt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(new Date());

        in.manufacturer = safe(Build.MANUFACTURER);
        in.model = safe(Build.MODEL);
        in.device = safe(Build.DEVICE);
        in.board = safe(Build.BOARD);
        in.hardware = safe(Build.HARDWARE);
        in.product = safe(Build.PRODUCT);
        in.androidRelease = safe(Build.VERSION.RELEASE);
        in.sdkInt = String.valueOf(Build.VERSION.SDK_INT);
        in.securityPatch = safe(Build.VERSION.SECURITY_PATCH);
        in.buildId = safe(Build.ID);
        in.buildDisplay = safe(Build.DISPLAY);
        in.buildIncremental = safe(Build.VERSION.INCREMENTAL);
        in.buildTags = safe(Build.TAGS);
        in.buildType = safe(Build.TYPE);
        in.fingerprint = safe(Build.FINGERPRINT);
        in.kernelVersion = safe(System.getProperty("os.version"));

        in.packageName = safe(c == null ? null : c.getPackageName());
        in.appVersion = appVersionLabel(c);
        in.builtinHookVersion = builtinHookVersion(c);

        // 状态文件：和 MainActivity / 执行器写的是同一份（App 外部私有目录）。
        String rawStatus = null;
        boolean statusFresh = false;
        File sf = statusFile(c);
        in.statusPath = sf == null ? null : sf.getAbsolutePath();
        if (sf == null) {
            in.statusNote = Lang.tr("无法确定状态文件路径（外部存储不可用）");
        } else if (!sf.exists() || !sf.isFile()) {
            in.statusNote = Lang.tr("未找到状态文件（执行器可能未运行）");
        } else {
            long age = System.currentTimeMillis() - sf.lastModified();
            rawStatus = readText(sf, STATUS_READ_LIMIT);
            if (rawStatus == null) {
                in.statusNote = Lang.tr("状态文件存在但读取失败");
                statusFresh = false;
            } else if (rawStatus.trim().length() == 0) {
                in.statusNote = Lang.tr("状态文件存在但为空");
                statusFresh = false;
            } else if (age < 0) {
                in.statusNote = Lang.tr("状态文件时间戳异常（未来时间）");
                statusFresh = false;
            } else if (!HaloStatus.looksLikeStatus(rawStatus)) {
                in.statusNote = Lang.tr("状态文件存在但内容无法识别");
                statusFresh = false;
            } else {
                statusFresh = age < FRESH_MS;
                in.statusNote = Lang.tr("已读取（最近更新 ") + (age / 1000) + Lang.tr(" 秒前，")
                        + (statusFresh ? Lang.tr("状态新鲜") : Lang.tr("超过 8 秒未更新")) + Lang.tr("）");
            }
        }
        in.rawStatus = rawStatus;
        in.statusFresh = statusFresh;
        // 只有状态文件新鲜时，里面的 hook_version / proto 才能算“运行中执行器”。
        if (statusFresh && rawStatus != null) {
            HaloStatus st = HaloStatus.parse(rawStatus);
            in.runningHookVersion = st.hookVersion;
            in.proto = st.proto;
        }

        RootHook.Diagnostics rd;
        try {
            rd = RootHook.readDiagnostics(c, LOG_LINES);
        } catch (Throwable t) {
            rd = null;
        }
        if (rd == null) {
            in.rootSummary = Lang.tr("未获取（读取失败）");
            in.filterText = null;
            in.filterNote = Lang.tr("读取失败");
            in.logText = null;
            in.logNote = Lang.tr("读取失败");
        } else {
            in.rootSummary = rd.rootRead
                    ? Lang.tr("已获取（只读）")
                    : Lang.tr("未获取：") + (rd.error == null ? Lang.tr("原因未知") : rd.error);
            in.filterText = rd.filter;
            in.filterNote = rd.filterNote;
            in.logText = rd.logTail;
            in.logNote = rd.logNote;
        }
        in.logLines = String.valueOf(LOG_LINES);
        return HealthReport.render(in);
    }

    /**
     * 保存报告到本机，返回给用户看的位置说明。
     * Android 10+ 写到 下载/MonsterHalo/（MediaStore 插入自己的文件，不需要权限）；
     * 失败或更老系统写到 App 外部私有目录。不申请任何存储权限。
     */
    public static String saveReport(Context c, String text) throws Exception {
        if (c == null) throw new IllegalArgumentException(Lang.tr("缺少 Context"));
        String name = "halo_report_"
                + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new Date())
                + ".txt";
        byte[] data = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return saveToDownloads(c, name, data);
            } catch (Throwable ignored) {
                // 媒体库不可用时退回 App 私有目录；不申请存储权限。
            }
        }
        return saveToAppDir(c, name, data);
    }

    private static String saveToDownloads(Context c, String name, byte[] data) throws Exception {
        ContentResolver resolver = c.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MonsterHalo");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new java.io.IOException(Lang.tr("媒体库未返回保存位置"));
        try {
            try (OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new java.io.IOException(Lang.tr("无法写入下载目录"));
                out.write(data);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(uri, done, null, null) != 1)
                throw new java.io.IOException(Lang.tr("报告未能发布到下载目录"));
        } catch (Exception e) {
            try {
                resolver.delete(uri, null, null);
            } catch (Throwable ignored) {
            }
            throw e;
        }
        return Environment.DIRECTORY_DOWNLOADS + "/MonsterHalo/" + name;
    }

    private static String saveToAppDir(Context c, String name, byte[] data) throws Exception {
        File dir = c.getExternalFilesDir(null);
        if (dir == null) dir = c.getFilesDir();
        if (dir == null) throw new java.io.IOException(Lang.tr("无法确定保存目录"));
        if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException(Lang.tr("无法创建保存目录"));
        File f = new File(dir, name);
        File tmp = new File(dir, name + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw e;
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new java.io.IOException(Lang.tr("无法写入体检包"));
        }
        return f.getAbsolutePath();
    }

    private static File statusFile(Context c) {
        if (c == null) return null;
        try {
            File d = c.getExternalFilesDir(null);
            return d == null ? null : new File(d, STATUS_FILE_NAME);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readText(File f, int max) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while (total < max && (n = in.read(buf, 0, Math.min(buf.length, max - total))) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String safe(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() == 0 ? null : t;
    }
}
