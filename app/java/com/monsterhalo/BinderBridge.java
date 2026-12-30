package com.monsterhalo;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * 普通 App 身份直接调用系统后置灯光服务。
 *
 * 协议来自 monster_halo 包（MIT，amarnathcjd）：
 *   ServiceManager.getService("vivo_light_service")
 *   → IVivoLightManager.startLightJson(IBinder, String pkg, String json)
 *
 * 服务端没有发现调用权限校验，因此这条链路不需要 root。但这个 AIDL 属于
 * vivo 内部接口，跨系统版本可能变化；调用失败必须明确报错，不能假装成功。
 */
final class BinderBridge {

    private static final String TAG = "BinderBridge";

    static final String SERVICE_NAME = "vivo_light_service";
    static final String DESCRIPTOR = "vivo.app.vivolight.IVivoLightManager";

    private static final int TX_HAS_LIGHT = 1;
    private static final int TX_GET_LIGHT_CASE = 2;
    private static final int TX_GET_LIGHT_TYPE = 3;
    private static final int TX_START_LIGHT_JSON = 5;
    private static final int TX_STOP_LIGHT_BY_ID = 6;
    private static final int TX_STOP_LIGHT_BY_TYPE = 7;
    private static final int TX_STOP_LIGHT_ALL = 8;
    private static final int TX_UPDATE_BRIGHTNESS_BY_ID = 9;
    private static final int TX_START_LIGHT_FOR_GAME = 6;
    private static final int TX_STOP_LIGHT_ALL_FROM_USER = 10;

    private IBinder binder;
    private final Binder callback = new Binder();
    private String lastError = "";
    private boolean attempted;

    boolean connect() {
        if (binder != null && binder.isBinderAlive()) return true;
        attempted = true;
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method get = sm.getMethod("getService", String.class);
            binder = (IBinder) get.invoke(null, SERVICE_NAME);
            if (binder == null) lastError = Lang.tr("ServiceManager 返回 null（服务未注册）");
        } catch (Throwable t) {
            binder = null;
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.w(TAG, "connect failed", t);
        }
        return binder != null;
    }

    boolean isConnected() {
        return binder != null && binder.isBinderAlive();
    }

    boolean isAttempted() {
        return attempted;
    }

    String lastError() {
        return lastError == null ? "" : lastError;
    }

    private int intCall(int code, Writer w) {
        if (!connect()) return Integer.MIN_VALUE;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (w != null) w.write(data);
            if (!binder.transact(code, data, reply, 0)) {
                lastError = "transact(" + code + Lang.tr(") 返回 false");
                return Integer.MIN_VALUE;
            }
            reply.readException();
            return reply.readInt();
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.w(TAG, "tx " + code, t);
            return Integer.MIN_VALUE;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private boolean voidCall(int code, Writer w) {
        if (!connect()) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (w != null) w.write(data);
            if (!binder.transact(code, data, reply, 0)) {
                lastError = "transact(" + code + Lang.tr(") 返回 false");
                return false;
            }
            reply.readException();
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            Log.w(TAG, "tx " + code, t);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    int hasLight() {
        return intCall(TX_HAS_LIGHT, null);
    }

    int getLightCase() {
        return intCall(TX_GET_LIGHT_CASE, null);
    }

    int getLightType() {
        return intCall(TX_GET_LIGHT_TYPE, null);
    }

    /** 成功返回 lightId（>0）；失败返回 Integer.MIN_VALUE。 */
    int startLight(final String pkg, final String json) {
        return intCall(TX_START_LIGHT_JSON, new Writer() {
            @Override public void write(Parcel p) {
                p.writeStrongBinder(callback);
                p.writeString(pkg == null ? "" : pkg);
                p.writeString(json == null ? "{}" : json);
            }
        });
    }

    boolean stopById(final int id) {
        return voidCall(TX_STOP_LIGHT_BY_ID, new Writer() {
            @Override public void write(Parcel p) {
                p.writeInt(id);
            }
        });
    }

    boolean stopByType(final int lightType, final String pkg) {
        return voidCall(TX_STOP_LIGHT_BY_TYPE, new Writer() {
            @Override public void write(Parcel p) {
                p.writeInt(lightType);
                p.writeString(pkg == null ? "" : pkg);
            }
        });
    }

    boolean stopAll() {
        return voidCall(TX_STOP_LIGHT_ALL, null);
    }

    /** 系统游戏灯效：GameJson 由系统解析，效果配置在系统里；不经过 JSON/多段。 */
    int startLightForGame(final String pkg, final String json) {
        return intCall(TX_START_LIGHT_FOR_GAME, new Writer() {
            @Override public void write(Parcel p) {
                p.writeStrongBinder(callback);
                p.writeString(pkg == null ? "" : pkg);
                p.writeString(json == null ? "{}" : json);
            }
        });
    }

    /** stopLightAllFromUser，事务码 10；停止后台 KPL 服务。 */
    boolean stopAllFromUser() {
        return voidCall(TX_STOP_LIGHT_ALL_FROM_USER, null);
    }

    int updateBrightness(final int id, final int level) {
        return intCall(TX_UPDATE_BRIGHTNESS_BY_ID, new Writer() {
            @Override public void write(Parcel p) {
                p.writeInt(id);
                p.writeInt(level);
            }
        });
    }

    private interface Writer {
        void write(Parcel p);
    }
}
