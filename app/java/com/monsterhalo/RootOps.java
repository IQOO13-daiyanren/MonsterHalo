package com.monsterhalo;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 进程级 root 操作协调器：同一时间只允许一个部署/启动/停止操作。
 * 操作在后台线程完成，Toast 与状态更新不依赖发起它的 Activity 是否还活着。
 */
final class RootOps {
    interface Observer {
        void onRootOpFinished(String result, boolean stop);
    }

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();
    private static boolean busy;
    private static boolean stopping;
    private static Observer observer;

    private RootOps() {
    }

    static boolean isBusy() {
        synchronized (LOCK) { return busy; }
    }

    static boolean isStopping() {
        synchronized (LOCK) { return stopping; }
    }

    /** 占用操作槽（保存开始前就占用，避免两个页面同时发起启动/停止）。 */
    static boolean acquire(boolean stop) {
        synchronized (LOCK) {
            if (busy) return false;
            busy = true;
            stopping = stop;
            return true;
        }
    }

    /** 保存失败等前置步骤中止时释放操作槽。 */
    static void cancel() {
        synchronized (LOCK) {
            busy = false;
            stopping = false;
        }
    }

    static void setObserver(Observer o) {
        synchronized (LOCK) { observer = o; }
    }

    static void clearObserver(Observer o) {
        synchronized (LOCK) {
            if (observer == o) observer = null;
        }
    }

    static void launchStart(Context app) {
        launch(app, false);
    }

    static void launchStop(Context app) {
        launch(app, true);
    }

    static void launchRemove(final Context app) {
        WORKER.execute(new Runnable() {
            @Override public void run() {
                final String result = RootHook.remove(app);
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        Observer o;
                        synchronized (LOCK) {
                            busy = false;
                            stopping = false;
                            o = observer;
                        }
                        if (result != null && result.length() > 0) {
                            Toast.makeText(app, result, Toast.LENGTH_SHORT).show();
                        }
                        if (o != null) o.onRootOpFinished(result, false);
                    }
                });
            }
        });
    }

    private static void launch(final Context app, final boolean stop) {
        WORKER.execute(new Runnable() {
            @Override public void run() {
                final String result = stop ? RootHook.stop(app) : RootHook.start(app);
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        Observer o;
                        synchronized (LOCK) {
                            busy = false;
                            stopping = false;
                            o = observer;
                        }
                        if (result != null && result.length() > 0) {
                            Toast.makeText(app, result, Toast.LENGTH_SHORT).show();
                        }
                        if (o != null) o.onRootOpFinished(result, stop);
                    }
                });
            }
        });
    }
}
