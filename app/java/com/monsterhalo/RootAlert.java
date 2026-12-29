package com.monsterhalo;

import android.content.Context;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Root 路线的临时提醒：把“自定义 Plus”槽位及提醒自己的速度/亮度
 * 写入 root_alert.txt，由 halo_hook_pub 自己计时、播放并恢复原灯效。
 * 不依赖 App 主进程存活，也不改任何分区。
 */
final class RootAlert {
    private static final String FILE = "root_alert.txt";
    private static final AtomicLong SEQ = new AtomicLong(SystemClock.uptimeMillis());

    private RootAlert() {
    }

    static boolean fire(Context c, AlertConfig.Effect effect) {
        if (c == null || effect == null) return false;
        try {
            if (!ModeStore.ROOT.equals(ModeStore.getMode(c))) return false;
            if (!RootHook.executorLooksRunning(c)) return false;
            String shape = effect.rootShape;
            if (shape == null || shape.isEmpty()) {
                int slot = effect.rootPlusSlot;
                if (slot >= 0) shape = RootPlus.shapeOf(c, slot);
            }
            if (shape == null || shape.isEmpty()) return false;
            long duration = AlertConfig.durationMs(effect);
            long uptime = SystemClock.uptimeMillis();
            long seq = SEQ.incrementAndGet();
            String data = seq + "|" + uptime + "|" + duration + "|S|"
                    + effect.rootSpeedMs + "|" + effect.rootBrightness + "|" + shape;
            File dir = c.getFilesDir();
            if (dir == null) return false;
            File tmp = new File(dir, FILE + ".tmp");
            File dst = new File(dir, FILE);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data.getBytes("UTF-8"));
                out.getFD().sync();
            }
            if (!tmp.renameTo(dst)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
