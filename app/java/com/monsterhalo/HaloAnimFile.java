package com.monsterhalo;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 实时动画控制文件（外部 files 根 halo_anim）的原子读写。
 *
 * 执行器 watcher 约 150ms 看一次 mtime（参数变更到画面约 150–250ms）；App 必须写 halo_anim.tmp 再 rename，
 * 不能直接截断目标文件。外部 files 根与 halo_status.json 同目录，不需要额外权限；
 * 目录未挂载/不可写时明确失败（调用方据此提示，不能假装动画已生效）。
 *
 * 停止只把 on 写 0，不删除文件，保留图案/四色/速度/亮度，下次进入可继续用。
 * 同一进程内两个 Activity 可能先后写，所有读写用静态锁串行，rev 在锁内自增。
 */
public final class HaloAnimFile {

    public static final String FILE_NAME = "halo_anim";
    private static final String TMP_NAME = "halo_anim.tmp";
    private static final Object LOCK = new Object();

    private HaloAnimFile() {
    }

    /** 读当前控制文件；不存在、不可读、超过 4096 字节或格式非法都返回 null。 */
    public static HaloAnim read(Context ctx) {
        if (ctx == null) return null;
        synchronized (LOCK) {
            return readLocked(ctx);
        }
    }

    /** 控制文件当前是否请求播放（on=1）。文件不存在/非法返回 false。 */
    public static boolean isOn(Context ctx) {
        HaloAnim s = read(ctx);
        return s != null && s.on;
    }

    /**
     * 原子写入完整规格：读取旧 rev 后 +1，写 tmp、rename。
     * 成功后 spec.rev 被更新；失败（无外部目录、写入/rename 失败、超长）返回 false。
     */
    public static boolean write(Context ctx, HaloAnim spec) {
        if (ctx == null || spec == null) return false;
        synchronized (LOCK) {
            return writeLocked(ctx, spec);
        }
    }

    /**
     * 只改 on，保留已有参数；成功后返回 true，rev 自增；失败返回 false。不删除文件。
     *
     * 如果控制文件不存在/不可读：
     *   - on=false：什么也不写，返回 true（调用方（如主界面退出）不应凭空创建控制文件）；
     *   - on=true：用默认合法规格写 on=1（极少数“只写 on”的调用场景）。
     * 需要“即使文件损坏也强制写一份合法 on=0”的调用方请直接用 write(ctx, HaloAnim.defaults())。
     */
    public static boolean setOn(Context ctx, boolean on) {
        if (ctx == null) return false;
        synchronized (LOCK) {
            HaloAnim spec = readLocked(ctx);
            if (spec == null) {
                if (!on) return true;
                spec = HaloAnim.defaults();
            }
            spec.on = on;
            return writeLocked(ctx, spec);
        }
    }

    /** 外部 files 目录当前是否可用（不写文件，只检查目录）。 */
    public static boolean storageReady(Context ctx) {
        if (ctx == null) return false;
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return false;
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            return dir.canWrite();
        } catch (Exception e) {
            return false;
        }
    }

    // ---- 下面两个方法必须在持有 LOCK 时调用 ----

    private static HaloAnim readLocked(Context ctx) {
        File f = controlFile(ctx);
        if (f == null || !f.isFile()) return null;
        long len = f.length();
        if (len <= 0 || len > HaloAnim.MAX_BYTES) return null;
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] buf = new byte[(int) len];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n <= 0) break;
                off += n;
            }
            if (off <= 0) return null;
            String text = new String(buf, 0, off, StandardCharsets.UTF_8);
            return HaloAnim.parse(text);
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static boolean writeLocked(Context ctx, HaloAnim spec) {
        File dir;
        try {
            dir = ctx.getExternalFilesDir(null);
        } catch (Exception e) {
            return false;
        }
        if (dir == null) return false;
        if (!dir.isDirectory() && !dir.mkdirs()) return false;

        File dest = new File(dir, FILE_NAME);
        File tmp = new File(dir, TMP_NAME);

        // rev 从现有文件续；文件缺失/损坏时从 1 开始（状态侧用“相等”确认，不会误判）。
        long nextRev = 1L;
        HaloAnim old = readLocked(ctx);
        if (old != null && old.rev >= 0 && old.rev < HaloAnim.REV_MAX) {
            nextRev = old.rev + 1L;
        }
        spec.rev = nextRev;
        spec.normalize();

        byte[] data;
        try {
            data = spec.format().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            return false;
        }
        if (data.length <= 0 || data.length > HaloAnim.MAX_BYTES) return false;

        FileOutputStream out = null;
        boolean ok = false;
        try {
            out = new FileOutputStream(tmp);
            out.write(data);
            out.flush();
            out.close();
            out = null;
            if (!tmp.renameTo(dest)) return false;
            ok = true;
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
            if (!ok) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static File controlFile(Context ctx) {
        try {
            File dir = ctx.getExternalFilesDir(null);
            return dir == null ? null : new File(dir, FILE_NAME);
        } catch (Exception e) {
            return null;
        }
    }
}
