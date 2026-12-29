package com.monsterhalo;

import android.app.Notification;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;

/** 系统通知监听 + 来电状态监听。必须由用户授予“通知使用权”。 */
public class HaloAlertListener extends NotificationListenerService {
    private static volatile HaloAlertListener instance;
    private TelephonyManager telephony;
    private Object modernCallback;
    private PhoneStateListener legacyCallback;

    private static final class CallStateCallback extends TelephonyCallback
            implements TelephonyCallback.CallStateListener {
        private final HaloAlertListener owner;

        CallStateCallback(HaloAlertListener owner) {
            this.owner = owner;
        }

        @Override public void onCallStateChanged(int state) {
            owner.onCallState(state);
        }
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        registerCalls();
    }

    @Override public void onListenerDisconnected() {
        unregisterCalls();
        if (instance == this) instance = null;
        super.onListenerDisconnected();
    }

    @Override public void onDestroy() {
        unregisterCalls();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        Notification n = sbn.getNotification();
        if (n == null) return;
        if (getPackageName().equals(sbn.getPackageName())) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        boolean isCall = Notification.CATEGORY_CALL.equals(n.category);
        if (isCall) {
            if (!HaloAlerts.isCallEnabled(this)) return;
        } else {
            if (sbn.isOngoing()) return;
            if (!HaloAlerts.isNotifyEnabled(this)) return;
        }
        if (!HaloAlerts.throttle()) return;
        HaloAlerts.fire(this, isCall ? "call" : "notification");
    }

    private void registerCalls() {
        unregisterCalls();
        if (!HaloAlerts.isCallEnabled(this) || !HaloAlerts.hasCallPermissions(this)) return;
        telephony = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
        if (telephony == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                TelephonyCallback cb = new CallStateCallback(this);
                telephony.registerTelephonyCallback(getMainExecutor(), cb);
                modernCallback = cb;
            } else {
                PhoneStateListener psl = new PhoneStateListener() {
                    @Override public void onCallStateChanged(int state, String phoneNumber) {
                        onCallState(state);
                    }
                };
                telephony.listen(psl, PhoneStateListener.LISTEN_CALL_STATE);
                legacyCallback = psl;
            }
        } catch (Throwable t) {
            telephony = null;
        }
    }

    private void onCallState(int state) {
        if (state != TelephonyManager.CALL_STATE_RINGING) return;
        if (!HaloAlerts.isCallEnabled(this)) return;
        if (!HaloAlerts.throttle()) return;
        HaloAlerts.fire(this, "call");
    }

    private void unregisterCalls() {
        if (telephony != null) {
            try {
                if (Build.VERSION.SDK_INT >= 31 && modernCallback instanceof TelephonyCallback) {
                    telephony.unregisterTelephonyCallback((TelephonyCallback) modernCallback);
                } else if (legacyCallback != null) {
                    telephony.listen(legacyCallback, PhoneStateListener.LISTEN_NONE);
                }
            } catch (Throwable ignored) {
            }
        }
        telephony = null;
        modernCallback = null;
        legacyCallback = null;
    }

    /** 设置页切换提醒开关或授权后，立即尝试重新注册来电监听。 */
    static void refreshCallListener(android.content.Context c) {
        HaloAlertListener s = instance;
        if (s != null) s.registerCalls();
    }
}
