package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

/**
 * KPL 三套灯效由系统游戏灯效提供：走 startLightForGame(GameJson)，
 * 不依赖 Binder JSON 的固定动作，也不需要包名白名单。
 */
public class KplService extends Service {
    static final String ACTION_START = "com.monsterhalo.action.KPL_START";
    static final String ACTION_STOP = "com.monsterhalo.action.KPL_STOP";
    static final String ACTION_RELEASE = "com.monsterhalo.action.KPL_RELEASE";
    static final String EXTRA_SUBTYPE = "kpl_subtype";
    private static final String CHANNEL_ID = "halo_kpl";
    private static final int NOTIF_ID = 0x4A20;
    private static final String TAG = "KplService";
    private static volatile boolean running;

    private final BinderBridge bridge = new BinderBridge();
    private boolean foregrounded;
    private boolean releaseOnly;
    private int subtype = 1;

    static boolean isRunning() {
        return running;
    }

    static void start(Context c, int subtype) {
        if (c == null) return;
        Intent i = new Intent(c, KplService.class).setAction(ACTION_START)
                .putExtra(EXTRA_SUBTYPE, subtype);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void stop(Context c) {
        if (c == null) return;
        Intent i = new Intent(c, KplService.class).setAction(ACTION_STOP);
        try { c.startService(i); } catch (Throwable t) { c.stopService(i); }
    }

    /** 切换回 Binder/Root 时只释放 KPL 服务，不让它再执行 stopAll 抢掉新灯效。 */
    static void release(Context c) {
        if (c == null || !running) return;
        Intent i = new Intent(c, KplService.class).setAction(ACTION_RELEASE);
        try { c.startService(i); } catch (Throwable ignored) { }
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopShow();
            running = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_RELEASE.equals(action)) {
            releaseOnly = true;
            running = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(action)) {
            stopShow();
            stopSelf();
            return START_NOT_STICKY;
        }
        subtype = intent.getIntExtra(EXTRA_SUBTYPE, 1);
        if (subtype < 1 || subtype > 3) subtype = 1;
        releaseOnly = false;
        createChannel();
        if (!ensureForeground()) return START_NOT_STICKY;
        bridge.connect();
        bridge.stopAllFromUser();
        String json = "{\"game\":{\"id\":1001,\"subId\":0,\"type\":0,"
                + "\"defaultSubtype\":" + subtype + ",\"defaultColorIdx\":0,"
                + "\"customSubtype\":0,\"customColorIdx\":0}}";
        int id = bridge.startLightForGame(getPackageName(), json);
        if (id <= 0) {
            Log.w(TAG, "KPL start failed id=" + id + " " + bridge.lastError());
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        updateNotification(subtype);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (!releaseOnly) stopShow();
        running = false;
        if (foregrounded) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregrounded = false;
        }
        super.onDestroy();
    }

    private void stopShow() {
        try {
            bridge.stopAllFromUser();
        } catch (Throwable ignored) {
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                "KPL 灯效", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("KPL 系统游戏灯效");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(int subtype) {
        Intent stop = new Intent(this, KplService.class).setAction(ACTION_STOP);
        int imm = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) imm |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stopPi = PendingIntent.getService(this, 0x4A21, stop, imm);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_halo)
                .setContentTitle("Monster Halo · KPL")
                .setContentText("KPL " + subtype + " · 系统游戏灯效")
                .setColor(0xFFFF3D8B)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(R.drawable.ic_stat_halo, "熄灭", stopPi)
                .build();
    }

    private boolean ensureForeground() {
        if (foregrounded) return true;
        try {
            Notification n = buildNotification(subtype);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            foregrounded = true;
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "startForeground failed", t);
            return false;
        }
    }

    private void updateNotification(int subtype) {
        if (!foregrounded) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        try { nm.notify(NOTIF_ID, buildNotification(subtype)); } catch (Throwable ignored) { }
    }
}
