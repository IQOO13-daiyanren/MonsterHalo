package com.monsterhalo;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 对外版的一键部署：把 APK 内置的 halo_hook_pub 落到 /data/adb/monster_halo_pub
 * 并用 root 启动。和自用版（halo_hook17 / monster_halo）完全分开，互不干扰。
 *
 * 部署采用“复制到临时文件 -> 校验字节一致 -> 停旧进程 -> 原子 rename”的顺序；
 * 失败时不会覆盖旧执行器。su 是 root 身份，因此始终只传固定参数和已转义的文件路径。
 */
public final class RootHook {

    private RootHook() {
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
            throw new java.io.IOException("无法替换执行器临时文件");
        }
        return f;
    }

    private static String readOutput(File file) {
        StringBuilder sb = new StringBuilder();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) {
                if (sb.length() > 65536) break;
                sb.append(new String(b, 0, n, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    /** 把 su 的 stdout/stderr 落盘，避免输出占满管道后卡到超时。 */
    private static Result runSu(Context c, String su, String cmd, long timeoutSec)
            throws Exception {
        File outFile = File.createTempFile("halo-root-", ".log", c.getCacheDir());
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(su, "-c", cmd);
            pb.redirectErrorStream(true);
            pb.redirectOutput(outFile);
            pb.redirectInput(new File("/dev/null"));
            p = pb.start();
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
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
            return "未授权：请在 root 管理器里给本应用授权后再点一次";
        }
        try {
            File bin = extract(c);
            String src = sq(bin.getAbsolutePath());
            StringBuilder sb = new StringBuilder();
            sb.append("if pidof halo_hook17 >/dev/null 2>&1; then echo OTHER_HOOK; exit 0; fi; ");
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
            sb.append("P=$(pidof halo_hook_pub 2>/dev/null); if [ -n \"$P\" ]; then for p in $P; do kill $p 2>/dev/null; done; fi; ");
            sb.append("i=0; while [ $i -lt 5 ] && pidof halo_hook_pub >/dev/null 2>&1; do sleep 1; i=$((i+1)); done; ");
            sb.append("if pidof halo_hook_pub >/dev/null 2>&1; then echo DEPLOY_BUSY; exit 0; fi; ");
            sb.append("mv -f \"$TMP\" /data/adb/monster_halo_pub/halo_hook_pub || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("cd /data/adb/monster_halo_pub || { echo DEPLOY_FAIL; exit 0; }; ");
            sb.append("setsid ./halo_hook_pub >halo_hook_pub.log 2>&1 </dev/null & ");
            sb.append("i=0; while [ $i -lt 12 ]; do P=$(pidof halo_hook_pub 2>/dev/null | awk '{print $1}'); ");
            sb.append("if [ -n \"$P\" ] ");
            sb.append("&& grep -q '\"attached\":1[,}]' ").append(STATUS_FILE).append(" 2>/dev/null ");
            sb.append("&& grep -q '\"intercept_ok\":1[,}]' ").append(STATUS_FILE).append(" 2>/dev/null ");
            sb.append("&& grep -q '\"pid\":'$P'[,}]' ").append(STATUS_FILE).append(" 2>/dev/null; ");
            sb.append("then echo \"DEPLOY_OK pid=$P\"; exit 0; fi; ");
            sb.append("sleep 1; i=$((i+1)); done; ");
            sb.append("P=$(pidof halo_hook_pub 2>/dev/null | awk '{print $1}'); ");
            sb.append("if [ -z \"$P\" ]; then echo DEPLOY_FAIL; tail -5 /data/adb/monster_halo_pub/halo_hook_pub.log 2>/dev/null; else echo \"DEPLOY_WARN pid=$P\"; fi");

            Result r = runSu(c, su, sb.toString(), 60);
            String text = r.output.trim();
            if (r.timeout) return "启动超时：可能还在等 root 授权，或部署卡住";
            if (text.contains("OTHER_HOOK")) return "另一个执行器（halo_hook17）正在运行，请先停止它";
            if (text.contains("DEPLOY_OK")) return "已启动执行器并确认接管灯光服务";
            if (text.contains("DEPLOY_BUSY")) return "旧执行器 5 秒内没有退出，未替换；请先停止它再试";
            if (text.contains("DEPLOY_WARN")) return "执行器已启动，但还没确认接管灯光服务（可能未就绪或被另一版本占着）";
            if (r.exit != 0 && text.length() == 0) return "启动失败：su 退出码 " + r.exit;
            return "启动失败：" + (text.length() == 0 ? "无输出（可能未授权）" : text);
        } catch (Throwable t) {
            return "启动失败：" + t.getMessage();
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
            return new Diagnostics(false, null, null, null, null, "未找到 su（设备可能未 root 或未授权）");
        }
        try {
            String cmd = "echo '@@HALO_DIAG_BEGIN@@'; "
                    + "if [ -r /data/adb/monster_halo_pub/filter ]; then echo '@@FILTER_BEGIN@@'; "
                    + "cat /data/adb/monster_halo_pub/filter 2>&1; echo; echo '@@FILTER_END@@'; "
                    + "else echo '@@FILTER_MISSING@@'; fi; "
                    + "if [ -r /data/adb/monster_halo_pub/halo_hook_pub.log ]; then echo '@@LOG_BEGIN@@'; "
                    + "tail -n " + lines + " /data/adb/monster_halo_pub/halo_hook_pub.log 2>&1; echo; echo '@@LOG_END@@'; "
                    + "else echo '@@LOG_MISSING@@'; fi; "
                    + "echo '@@HALO_DIAG_END@@'";
            Result r = runSu(c, su, cmd, 20);
            if (r.timeout) {
                return new Diagnostics(false, null, null, null, null, "读取超时（可能还在等 root 授权）");
            }
            String out = r.output == null ? "" : r.output;
            if (!out.contains("@@HALO_DIAG_BEGIN@@") || !out.contains("@@HALO_DIAG_END@@")) {
                if (r.exit != 0) {
                    return new Diagnostics(false, null, null, null, null, "未获取 root（su 退出码 " + r.exit + "）");
                }
                return new Diagnostics(false, null, null, null, null, "未获取 root（su 无有效输出，可能未授权）");
            }
            String filter = null;
            String filterNote = null;
            String log = null;
            String logNote = null;
            if (out.contains("@@FILTER_MISSING@@")) {
                filterNote = "文件不存在或不可读";
            } else {
                filter = section(out, "@@FILTER_BEGIN@@", "@@FILTER_END@@");
                if (filter == null) filterNote = "读取结果不完整";
            }
            if (out.contains("@@LOG_MISSING@@")) {
                logNote = "文件不存在或不可读";
            } else {
                log = section(out, "@@LOG_BEGIN@@", "@@LOG_END@@");
                if (log == null) logNote = "读取结果不完整";
            }
            return new Diagnostics(true, filter, filterNote, log, logNote, null);
        } catch (Throwable t) {
            return new Diagnostics(false, null, null, null, null, "读取失败：" + t.getClass().getSimpleName());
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

    /** 停止本包执行器；发现自用版仍在运行时如实报告，不报告“系统控制已归还”。 */
    public static String stop(Context c) {
        String su = findSu();
        if (su == null) {
            return "未授权：请在 root 管理器里给本应用授权后再点一次";
        }
        try {
            String cmd = "P=$(pidof halo_hook_pub 2>/dev/null); "
                    + "if [ -n \"$P\" ]; then for p in $P; do kill $p 2>/dev/null; done; fi; "
                    + "i=0; while [ $i -lt 5 ] && pidof halo_hook_pub >/dev/null 2>&1; do sleep 1; i=$((i+1)); done; "
                    + "if pidof halo_hook_pub >/dev/null 2>&1; then echo STOP_TIMEOUT; exit 0; fi; "
                    + "if pidof halo_hook17 >/dev/null 2>&1; then echo OTHER_HOOK_RUNNING; exit 0; fi; "
                    + "echo STOP_OK";
            Result r = runSu(c, su, cmd, 20);
            String text = r.output.trim();
            if (r.timeout) return "停止超时：可能还在等 root 授权";
            if (text.contains("OTHER_HOOK_RUNNING"))
                return "已停止公版执行器，但自用版 halo_hook17 仍在运行；系统控制尚未完全归还";
            if (text.contains("STOP_TIMEOUT")) return "停止超时：执行器还在运行，请再试一次";
            if (text.contains("STOP_OK")) return "已停止执行器，系统控制已归还";
            if (r.exit != 0 && text.length() == 0) return "停止失败：su 退出码 " + r.exit;
            return "停止失败：" + (text.length() == 0 ? "无输出（可能未授权）" : text);
        } catch (Throwable t) {
            return "停止失败：" + t.getMessage();
        }
    }

}
