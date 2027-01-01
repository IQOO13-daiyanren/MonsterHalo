package com.monsterhalo;

import java.util.Calendar;

/** 根据机型和当前系统时间生成页脚问候。 */
final class FooterGreeting {
    private FooterGreeting() {
    }

    static String text() {
        String device = DeviceModel.current();
        String whoZh;
        String whoEn;
        if ("iQOO 13".equals(device)) {
            whoZh = "尊贵的 iQOO 13 机主";
            whoEn = "respected iQOO 13 owner";
        } else if ("iQOO 15".equals(device)) {
            whoZh = "尊贵的 iQOO 15 机主";
            whoEn = "respected iQOO 15 owner";
        } else {
            whoZh = "尊贵的 iQOO 机主";
            whoEn = "respected iQOO owner";
        }
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greetZh;
        String greetEn;
        if (hour >= 5 && hour < 12) {
            greetZh = "早上好";
            greetEn = "Good morning";
        } else if (hour >= 12 && hour < 14) {
            greetZh = "中午好";
            greetEn = "Good noon";
        } else if (hour >= 14 && hour < 18) {
            greetZh = "下午好";
            greetEn = "Good afternoon";
        } else {
            greetZh = "晚上好";
            greetEn = "Good evening";
        }
        return Lang.t(whoZh + greetZh, greetEn + ", " + whoEn);
    }
}
