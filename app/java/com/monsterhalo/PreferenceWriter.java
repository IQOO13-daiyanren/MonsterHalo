package com.monsterhalo;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 进程内串行保存，避免主线程磁盘 I/O；失败保留快照供重试和界面重建。 */
final class PreferenceWriter {
    interface Completion { void done(boolean ok, boolean current); }
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Map<String, Object> latest;
    private static long generation;
    private static volatile boolean failed;
    static boolean hasUnsavedChanges() { return failed; }

    static synchronized Map<String, Object> snapshot(SharedPreferences sp) {
        return latest == null ? new HashMap<String, Object>(sp.getAll())
                : new HashMap<String, Object>(latest);
    }

    static void save(final SharedPreferences sp, Map<String, Object> values,
                     final Completion completion) {
        final Map<String, Object> copy = new HashMap<String, Object>(values);
        final long ticket;
        synchronized (PreferenceWriter.class) {
            latest = copy;
            ticket = ++generation;
        }
        WORKER.execute(new Runnable() {
            public void run() {
                boolean saved = false;
                boolean unsupported = false;
                for (int attempt = 0; attempt < 3 && !saved && !unsupported; attempt++) {
                    synchronized (PreferenceWriter.class) {
                        if (generation != ticket) break;
                    }
                    try {
                        SharedPreferences.Editor e = sp.edit();
                        for (Map.Entry<String, Object> item : copy.entrySet()) {
                            Object value = item.getValue();
                            if (value == null) e.remove(item.getKey());
                            else if (value instanceof Integer) e.putInt(item.getKey(), (Integer)value);
                            else if (value instanceof String) e.putString(item.getKey(), (String)value);
                            else if (value instanceof Boolean) e.putBoolean(item.getKey(), (Boolean)value);
                            else if (value instanceof Long) e.putLong(item.getKey(), (Long)value);
                            else if (value instanceof Float) e.putFloat(item.getKey(), (Float)value);
                            else {
                                unsupported = true;
                                break;
                            }
                        }
                        if (unsupported) break;
                        // commit 失败后内存仍可能已更新，用变化的标记确保重试确实写盘。
                        e.putString("save_revision", ticket + ":" + attempt + ":" + System.nanoTime());
                        saved = e.commit();
                    } catch (RuntimeException ignored) { }
                    if (!saved && attempt < 2) {
                        try { Thread.sleep(300); }
                        catch (InterruptedException ex) { Thread.currentThread().interrupt(); break; }
                    }
                }
                final boolean ok = saved;
                final boolean current;
                synchronized (PreferenceWriter.class) {
                    current = (generation == ticket);
                    if (current) {
                        failed = !ok;
                        if (ok) latest = null;
                    }
                }
                MAIN.post(new Runnable() {
                    public void run() { completion.done(ok && current, current); }
                });
            }
        });
    }
}
