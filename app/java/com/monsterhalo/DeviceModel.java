package com.monsterhalo;

import android.os.Build;

import java.util.Locale;

/** 机型展示：iQOO 13（V2408*）/ iQOO 15（V2505*），未知机型只显示 iQOO。 */
public final class DeviceModel {
    private DeviceModel() {
    }

    public static String label(String model) {
        String m = model == null ? "" : model.toUpperCase(Locale.ROOT);
        if (m.contains("V2505")) return "iQOO 15";
        if (m.contains("V2408")) return "iQOO 13";
        return "iQOO";
    }

    public static String current() {
        return label(Build.MODEL);
    }
}
