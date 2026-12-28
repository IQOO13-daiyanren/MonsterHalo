package com.monsterhalo;

import android.app.Application;

/** 应用入口：在任何 Activity/Service 使用界面文案前初始化语言。 */
public class HaloApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        LangPrefs.init(this);
    }
}
