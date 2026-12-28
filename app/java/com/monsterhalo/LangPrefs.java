package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** 语言偏好的 Android 读写；默认跟随系统语言。 */
public final class LangPrefs {

    private static final String PREFS = "ui_lang";
    private static final String KEY = "lang";

    private LangPrefs() {}

    public static void init(Context c) {
        if (c == null) return;
        SharedPreferences sp = c.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY, null);
        if (saved == null) {
            String lang = Locale.getDefault().getLanguage();
            Lang.setCurrent(lang != null && lang.toLowerCase(Locale.ROOT).startsWith("zh")
                    ? Lang.ZH : Lang.EN);
        } else {
            Lang.setCurrent(saved);
        }
    }

    public static void setLanguage(Context c, String lang) {
        Lang.setCurrent(lang);
        HealthPack.clearVersionCache();
        if (c != null) {
            c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY, Lang.tag()).apply();
        }
    }
}
