package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 一键部署：把 APK 内置的 halo_hook_pub 落到 /data/adb/monster_halo_pub
 * 并用 root 启动。只保留一个执行器版本。
 *
 * 部署采用“复制到临时文件 -> 校验字节一致 -> 停旧进程 -> 原子 rename”的顺序；
 * 失败时不会覆盖旧执行器。su 是 root 身份，因此始终只传固定参数和已转义的文件路径。
 */
public final class RootHook {

    private RootHook() {
    }

    /**
     * 不执行 su，仅凭执行器自己写的状态文件判断它最近是否还活着。
     * 切换路线前用：执行器根本没在跑（或临时 root 已丢）时不必再弹 root 授权。
     */
    public static boolean executorLooksRunning(Context c) {
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir == null) return false;
            File f = new File(dir, "halo_status.json");
            if (!f.isFile()) return false;
            long age = System.currentTimeMillis() - f.lastModified();
            return age >= 0 && age < 8000L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static final String META_PREFS = "halo_meta";
    private static final String KEY_INSTALLED = "executor_installed_v2";

    /**
     * 装过一次 Root 执行器后，设置里才允许出现重装入口。
     * 旧版本升级（包被覆盖更新）时按状态文件兜底；全新安装即使旧执行器进程还活着，
     * 也不能凭状态文件冒充“已经安装”，否则卸载重装会误显示已连接。
     */
    public static boolean hasInstalledExecutor(Context c) {
        if (c == null) return false;
        try {
            SharedPreferences meta = c.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE);
            if (meta.getBoolean(KEY_INSTALLED, false)) return true;
            File dir = c.getExternalFilesDir(null);
            boolean statusExists = dir != null && new File(dir, "halo_status.json").isFile();
            if (!statusExists) return false;
            // 只有“覆盖安装”才继承旧执行器；全新安装 firstInstallTime == lastUpdateTime。
            if (meta.contains("last_package_update")) return false;
            PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (info.lastUpdateTime == info.firstInstallTime) return false;
            meta.edit().putBoolean(KEY_INSTALLED, true).apply();
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void markExecutorInstalled(Context c) {
        if (c == null) return;
        try {
            c.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_INSTALLED, true).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void clearExecutorInstalled(Context c) {
        if (c == null) return;
        try {
            c.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_INSTALLED).apply();
        } catch (Throwable ignored) {
        }
    }

    private static final String[] SU_PATHS = {
            "/system/bin/su",
            "/system/xbin/su",
            "/su/bin/su",
            "/data/adb/ksu/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su",
            "/data/adb/apd/bin/su",
            "/data/adb/ap/bin/su",
    };

    private static final String STATUS_FILE =
            "/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json";

    private static final class Result {
        final boolean timeout;
        final int exit;
        final String output;

        Result(boolean timeout, int exit, String output) {
            this.timeout = timeout;
            this.exit = exit;
            this.output = output;
        }
    }

    private static String findSu() {
        String fallback = null;
        for (String p : SU_PATHS) {
            File f = new File(p);
            if (!f.exists()) continue;
            // canExecute() 会被 SELinux 影响而误判；优先用能执行的路径，
            // 实在都不可执行时也返回一个存在的路径，交给真正 exec 再判断。
            if (f.canExecute()) return p;
            if (fallback == null) fallback = p;
        }
        return fallback;
    }

    /** 用单引号包住一段 shell 参数，并把内部的单引号转义掉。 */
    private static String sq(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    /** 把 assets 里的执行器解到 App 私有目录。先写临时文件，再 rename 替换。 */
    private static File extract(Context c) throws Exception {
        File dir = c.getFilesDir();
        File f = new File(dir, "halo_hook_pub");
        File tmp = new File(dir, "halo_hook_pub.tmp." + System.nanoTime());
        try (InputStream in = c.getAssets().open("halo_hook_pub");
             FileOutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.getFD().sync();
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw e;
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new java.io.IOException(Lang.tr("无法替换执行器临时文件"));
        }
        return f;
    }

    private static String readOutput(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int total = 0;
            while (total < 65536) {
                int n = in.read(b, 0, Math.min(b.length, 65536 - total));
                if (n <= 0) break;
                out.write(b, 0, n);
                total += n;
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    /** 把 su 的 stdout/stderr 落盘，避免输出占满管道后卡到超时。 */
    private static Result runSu(Context c, String su, String cmd, long timeoutSec)
            throws Exception {
        File outFile = File.createTempFile("halo-root-", ".log", c.getCacheDir());
        Process p = null;
        try {
            long inner = Math.max(1, timeoutSec - 5);
            String wrapped = "if command -v timeout >/dev/null 2>&1; then exec timeout " + inner
                    + " sh -c " + sq(cmd) + "; else exec sh -c " + sq(cmd) + "; fi";
            ProcessBuilder pb = new ProcessBuilder(su, "-c", wrapped);
            pb.redirectErrorStream(true);
            pb.redirectOutput(outFile);
            pb.redirectInput(new File("/dev/null"));
            p = pb.start();
            if (!p.waitFor(timeoutSec + 10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                p.waitFor(2, TimeUnit.SECONDS);
                return new Result(true, -1, readOutput(outFile));
            }
            return new Result(false, p.exitValue(), readOutput(outFile));
        } finally {
            if (p != null) {
                try { p.getOutputStream().close(); } catch (Exception ignored) {
                }
                try { p.getInputStream().close(); } catch (Exception ignored) {
                }
                try { p.getErrorStream().close(); } catch (Exception ignored) {
                }
            }
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
        }
    }

    /** 部署 + 启动。返回结果文本，给 UI 做提示。 */
    public static String start(Context c) {
        String su = findSu();
        if (su == null) {
            return Lang.tr("未授权：请在 root 管理器里给本应用授权后再点一次");
        }
        try {
            File bin = extract(c);
            String src = sq(bin.getAbsolutePath());
            StringBuilder sb = new StringBuilder();
            sb.append("our_pids() { for p in $(pidof halo_hook_pub 2>/dev/null); do ");
            sb.append("case \"$(readlink /proc/$p/exe 2>/dev/null)\" in ");
            sb.append("/data/adb/monster_halo_pub/halo_hook_pub*) echo $p;; esac; done; }; ");
            sb.append("restore_old() { ");
            sb.append("if [ -f /data/adb/monster_halo_pub/halo_hook_pub.old ]; then ");
            sb.append("rm -f /data/adb/monster_halo_pub/halo_hook_pub; ");
            sb.append("mv -f /data/adb/monster_halo_pub/halo_hook_pub.old /data/adb/monster_halo_pub/halo_hook_pub || return 1; ");
            sb.append("(cd /data/adb/monster_halo_pub && setsid ./halo_hook_pub >>halo_hook_pub.log 2>&1 </dev/null &); ");
            sb.append("return 0; fi; return 1; }; ");
            sb.append("mkdir -p /data/adb/monster_halo_pub || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("chmod 700 /data/adb/monster_halo_pub || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("chown 0:0 /data/adb/monster_halo_pub 2>/dev/null; ");
            sb.append("if [ ! -f /data/adb/monster_halo_pub/filter ]; then echo pass-system > /data/adb/monster_halo_pub/filter || { echo DEPLOY_FAIL; exit 0; }; chmod 600 /data/adb/monster_halo_pub/filter 2>/dev/null; fi; ");
            sb.append("TMP=/data/adb/monster_halo_pub/halo_hook_pub.new.$$; ");
            sb.append("trap 'rm -f \"$TMP\"' EXIT HUP INT TERM; ");
            sb.append("cp ").append(src).append(" \"$TMP\" || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("cmp -s ").append(src).append(" \"$TMP\" || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("chmod 755 \"$TMP\" || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("chown 0:0 \"$TMP\" 2>/dev/null; ");
            sb.append("P=$(our_pids); if [ -n \"$P\" ]; then for p in $P; do kill $p 2>/dev/null; done; fi; ");
            sb.append("i=0; while [ $i -lt 5 ] && [ -n \"$(our_pids)\" ]; do sleep 1; i=$((i+1)); done; ");
            sb.append("if [ -n \"$(our_pids)\" ]; then echo DEPLOY_BUSY; exit 0; fi; ");
            sb.append("OLD=/data/adb/monster_halo_pub/halo_hook_pub.old; rm -f \"$OLD\"; ");
            sb.append("if [ -f /data/adb/monster_halo_pub/halo_hook_pub ]; then mv -f /data/adb/monster_halo_pub/halo_hook_pub \"$OLD\" || { echo DEPLOY_FAIL; exit 0; }; fi; ");
            sb.append("if ! mv -f \"$TMP\" /data/adb/monster_halo_pub/halo_hook_pub; then ");
            sb.append("if restore_old; then echo DEPLOY_ROLLED_BACK; else echo DEPLOY_FAIL; fi; exit 0; fi; ");
            sb.append("cd /data/adb/monster_halo_pub || { if restore_old; then echo DEPLOY_ROLLED_BACK; else echo DEPLOY_FAIL; fi; exit 0; }; ");
            sb.append("setsid ./halo_hook_pub >halo_hook_pub.log 2>&1 </dev/null & ");
            sb.append("i=0; while [ $i -lt 12 ]; do P=$(our_pids | awk '{print $1}'); ");
            sb.append("if [ -n \"$P\" ] ");
            sb.append("&& grep -q '\"attached\":1[,}]' ").append(STATUS_FILE).append(" 2>/dev/null ");
            sb.append("&& grep -q '\"intercept_ok\":1[,}]' ").append(STATUS_FILE).append(" 2>/dev/null ");
            sb.append("&& grep -q '\"pid\":'$P'[,}]' ").append(STATUS_FILE).append(" 2>/dev/null; ");
            sb.append("then rm -f \"$OLD\"; echo \"DEPLOY_OK pid=$P\"; exit 0; fi; ");
            sb.append("sleep 1; i=$((i+1)); done; ");
            sb.append("P=$(our_pids | awk '{print $1}'); ");
            sb.append("if [ -z \"$P\" ]; then ");
            sb.append("if restore_old; then echo DEPLOY_ROLLED_BACK; else echo DEPLOY_FAIL; tail -5 /data/adb/monster_halo_pub/halo_hook_pub.log 2>/dev/null; fi; ");
            sb.append("else echo \"DEPLOY_WARN pid=$P\"; fi");

            Result r = runSu(c, su, sb.toString(), 60);
            String text = r.output.trim();
            if (r.timeout) return Lang.tr("启动超时：可能还在等 root 授权，或部署卡住");
            if (text.contains("DEPLOY_ROLLED_BACK")) return Lang.tr("新执行器启动失败，已恢复旧执行器");
            if (text.contains("DEPLOY_OK")) {
                markExecutorInstalled(c);
                return Lang.tr("已启动执行器并确认接管灯光服务");
            }
            if (text.contains("DEPLOY_BUSY")) return Lang.tr("旧执行器 5 秒内没有退出，未替换；请先停止它再试");
            if (text.contains("DEPLOY_WARN")) {
                markExecutorInstalled(c);
                return Lang.tr("执行器已启动，但还没确认接管灯光服务（可能未就绪）");
            }
            if (r.exit != 0 && text.length() == 0) return Lang.tr("启动失败：su 退出码 ") + r.exit;
            return Lang.tr("启动失败：") + (text.length() == 0 ? Lang.tr("无输出（可能未授权）") : text);
        } catch (Throwable t) {
            return Lang.tr("启动失败：") + t.getMessage();
        }
    }

    /** 体检包用的 root 只读结果：取不到的字段为 null，并给出原因。 */
    public static final class Diagnostics {
        public final boolean rootRead;
        public final String filter;
        public final String filterNote;
        public final String logTail;
        public final String logNote;
        public final String error;

        Diagnostics(boolean rootRead, String filter, String filterNote,
                    String logTail, String logNote, String error) {
            this.rootRead = rootRead;
            this.filter = filter;
            this.filterNote = filterNote;
            this.logTail = logTail;
            this.logNote = logNote;
            this.error = error;
        }
    }

    /**
     * 体检包读取：只用固定路径、固定命令读取 filter 和日志尾部，不写执行器部署目录；
     * 只沿用 runSu 在 App 缓存目录里落一份命令输出（读完即删）。
     * 没 root / 没授权 / 超时 / 文件不存在都返回原因，由报告如实写明。
     */
    public static Diagnostics readDiagnostics(Context c, int logLines) {
        int lines = Math.max(1, Math.min(200, logLines));
        String su = findSu();
        if (su == null) {
            return new Diagnostics(false, null, null, null, null, Lang.tr("未找到 su（设备可能未 root 或未授权）"));
        }
        try {
            String nonce = Long.toHexString(System.nanoTime()
                    ^ System.currentTimeMillis() ^ ((long) lines << 24));
            String begin = "@@HALO_" + nonce + "_BEGIN@@";
            String end = "@@HALO_" + nonce + "_END@@";
            String fBegin = "@@HALO_" + nonce + "_FILTER_BEGIN@@";
            String fEnd = "@@HALO_" + nonce + "_FILTER_END@@";
            String fMissing = "@@HALO_" + nonce + "_FILTER_MISSING@@";
            String lBegin = "@@HALO_" + nonce + "_LOG_BEGIN@@";
            String lEnd = "@@HALO_" + nonce + "_LOG_END@@";
            String lMissing = "@@HALO_" + nonce + "_LOG_MISSING@@";
            String cmd = "echo '" + begin + "'; "
                    + "if [ -r /data/adb/monster_halo_pub/filter ]; then echo '" + fBegin + "'; "
                    + "head -c 4096 /data/adb/monster_halo_pub/filter 2>&1; echo; echo '" + fEnd + "'; "
                    + "else echo '" + fMissing + "'; fi; "
                    + "if [ -r /data/adb/monster_halo_pub/halo_hook_pub.log ]; then echo '" + lBegin + "'; "
                    + "tail -n " + lines + " /data/adb/monster_halo_pub/halo_hook_pub.log 2>&1"
                    + " | head -c 32768; echo; echo '" + lEnd + "'; "
                    + "else echo '" + lMissing + "'; fi; "
                    + "echo '" + end + "'";
            Result r = runSu(c, su, cmd, 20);
            if (r.timeout) {
                return new Diagnostics(false, null, null, null, null, Lang.tr("读取超时（可能还在等 root 授权）"));
            }
            String out = r.output == null ? "" : r.output;
            if (!out.contains(begin) || !out.contains(end)) {
                if (r.exit != 0) {
                    return new Diagnostics(false, null, null, null, null, Lang.tr("未获取 root（su 退出码 ") + r.exit + Lang.tr("）"));
                }
                return new Diagnostics(false, null, null, null, null, Lang.tr("未获取 root（su 无有效输出，可能未授权）"));
            }
            String filter = null;
            String filterNote = null;
            String log = null;
            String logNote = null;
            if (out.contains(fMissing)) {
                filterNote = Lang.tr("文件不存在或不可读");
            } else {
                filter = section(out, fBegin, fEnd);
                if (filter == null) filterNote = Lang.tr("读取结果不完整");
            }
            if (out.contains(lMissing)) {
                logNote = Lang.tr("文件不存在或不可读");
            } else {
                log = section(out, lBegin, lEnd);
                if (log == null) logNote = Lang.tr("读取结果不完整");
            }
            return new Diagnostics(true, filter, filterNote, log, logNote, null);
        } catch (Throwable t) {
            return new Diagnostics(false, null, null, null, null, Lang.tr("读取失败：") + t.getClass().getSimpleName());
        }
    }

    private static String section(String out, String begin, String end) {
        int i = out.indexOf(begin);
        if (i < 0) return null;
        i += begin.length();
        int j = out.indexOf(end, i);
        if (j < 0) return null;
        return out.substring(i, j).trim();
    }

    /** 停止本包执行器。 */
    public static String stop(Context c) {
        String su = findSu();
        if (su == null) {
            return Lang.tr("未授权：请在 root 管理器里给本应用授权后再点一次");
        }
        try {
            String cmd = "our_pids() { for p in $(pidof halo_hook_pub 2>/dev/null); do "
                    + "case \"$(readlink /proc/$p/exe 2>/dev/null)\" in "
                    + "/data/adb/monster_halo_pub/halo_hook_pub*) echo $p;; esac; done; }; "
                    + "P=$(our_pids); "
                    + "if [ -n \"$P\" ]; then for p in $P; do kill $p 2>/dev/null; done; fi; "
                    + "i=0; while [ $i -lt 5 ] && [ -n \"$(our_pids)\" ]; do sleep 1; i=$((i+1)); done; "
                    + "if [ -n \"$(our_pids)\" ]; then echo STOP_TIMEOUT; exit 0; fi; "
                    + "if [ -e /data/adb/monster_halo_pub/light_owned ]; then "
                    + "if [ -x /data/adb/monster_halo_pub/halo_hook_pub ]; then "
                    + "/data/adb/monster_halo_pub/halo_hook_pub --stop >/dev/null 2>&1 || true; fi; fi; "
                    + "if [ -e /data/adb/monster_halo_pub/light_owned ]; then echo STOP_LEFTOVER; else echo STOP_OK; fi";
            Result r = runSu(c, su, cmd, 20);
            String text = r.output.trim();
            if (r.timeout) return Lang.tr("停止超时：可能还在等 root 授权");
            if (text.contains("STOP_TIMEOUT")) return Lang.tr("停止超时：执行器还在运行，请再试一次");
            if (text.contains("STOP_LEFTOVER")) return Lang.tr("停止不完整：灯效占用标记仍在，请重试");
            if (text.contains("STOP_OK")) {
                deleteStatusFile(c);
                return Lang.tr("已停止执行器，系统控制已归还");
            }
            if (r.exit != 0 && text.length() == 0) return Lang.tr("停止失败：su 退出码 ") + r.exit;
            return Lang.tr("停止失败：") + (text.length() == 0 ? Lang.tr("无输出（可能未授权）") : text);
        } catch (Throwable t) {
            return Lang.tr("停止失败：") + t.getMessage();
        }
    }

    /** 与 stop() 的成功文案对应，供路线切换判断是否真的可以进入 Binder。 */
    public static boolean stopSucceeded(String result) {
        return result != null && result.equals(Lang.tr("已停止执行器，系统控制已归还"));
    }

    /**
     * 移除 App 自己安装的 root 执行器并交还系统灯光。
     * 只操作 /data/adb/monster_halo_pub 与锁文件；不写分区、/system 或其它目录。
     * 先让执行器正常收到 SIGTERM 释放灯光并退出；退出失败时不删除任何文件。
     */
    public static String remove(Context c) {
        String su = findSu();
        if (su == null) {
            return Lang.tr("未授权：请在 root 管理器里给本应用授权后再点一次");
        }
        try {
            StringBuilder cmd = new StringBuilder();
            cmd.append("our_pids() { for p in $(pidof halo_hook_pub 2>/dev/null); do ");
            cmd.append("case \"$(readlink /proc/$p/exe 2>/dev/null)\" in ");
            cmd.append("/data/adb/monster_halo_pub/halo_hook_pub*) echo $p;; esac; done; }; ");
            cmd.append("P=$(our_pids); ");
            cmd.append("if [ -n \"$P\" ]; then for p in $P; do kill -TERM $p 2>/dev/null; done; fi; ");
            cmd.append("i=0; while [ $i -lt 8 ] && [ -n \"$(our_pids)\" ]; do sleep 1; i=$((i+1)); done; ");
            cmd.append("if [ -n \"$(our_pids)\" ]; then echo REMOVE_BUSY; exit 0; fi; ");
            cmd.append("if [ -e /data/adb/monster_halo_pub/light_owned ]; then ");
            cmd.append("if [ -x /data/adb/monster_halo_pub/halo_hook_pub ]; then ");
            cmd.append("/data/adb/monster_halo_pub/halo_hook_pub --stop >/dev/null 2>&1 || true; fi; fi; ");
            cmd.append("if [ -e /data/adb/monster_halo_pub/light_owned ]; then echo REMOVE_LIGHT_LEFT; exit 0; fi; ");
            // Fixed files only; no recursive delete, no /dev/block, no /system.
            cmd.append("rm -f /data/adb/monster_halo_pub/halo_hook_pub ");
            cmd.append("/data/adb/monster_halo_pub/halo_hook_pub.old ");
            cmd.append("/data/adb/monster_halo_pub/halo_hook_pub.new.* ");
            cmd.append("/data/adb/monster_halo_pub/light_owned ");
            cmd.append("/data/adb/monster_halo_pub/filter ");
            cmd.append("/data/adb/monster_halo_pub/halo_hook_pub.log ");
            cmd.append("/data/adb/monster_halo_pub/hook17.log; ");
            cmd.append("rmdir /data/adb/monster_halo_pub 2>/dev/null; ");
            // The lock can be shared with an old private executor; remove it only if no other halo process is alive.
            cmd.append("if ! ps -A 2>/dev/null | grep '[h]alo_hook' | grep -v 'halo_hook_pub' | grep -q .; then ");
            cmd.append("rm -f /data/adb/monster_halo.lock 2>/dev/null; fi; ");
            cmd.append("if [ ! -e /data/adb/monster_halo_pub ] && [ -z \"$(our_pids)\" ]; then ");
            cmd.append("echo REMOVE_OK; else echo REMOVE_PARTIAL; fi; ");
            Result r = runSu(c, su, cmd.toString(), 30);
            String text = r.output.trim();
            if (r.timeout) return Lang.tr("移除超时：执行器可能仍在停止，请稍后再试");
            if (text.contains("REMOVE_BUSY")) return Lang.tr("执行器未停止，未删除任何文件");
            if (text.contains("REMOVE_LIGHT_LEFT")) return Lang.tr("停止不完整：灯效占用标记仍在，未删除任何文件");
            if (text.contains("REMOVE_OK")) {
                clearExecutorInstalled(c);
                deleteStatusFile(c);
                return Lang.tr("执行器已移除，系统灯光已恢复");
            }
            if (text.contains("REMOVE_PARTIAL")) return Lang.tr("执行器已停止，但部署目录仍有残留文件");
            if (r.exit != 0 && text.length() == 0) return Lang.tr("移除失败：su 退出码 ") + r.exit;
            return Lang.tr("移除失败：") + (text.length() == 0 ? Lang.tr("无输出（可能未授权）") : text);
        } catch (Throwable t) {
            return Lang.tr("移除失败：") + t.getMessage();
        }
    }

    private static void deleteStatusFile(Context c) {
        try {
            File f = new File(STATUS_FILE);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
        try {
            File d = c.getExternalFilesDir(null);
            if (d != null) {
                File f = new File(d, "halo_status.json");
                if (f.exists()) f.delete();
            }
        } catch (Throwable ignored) {
        }
    }

}
