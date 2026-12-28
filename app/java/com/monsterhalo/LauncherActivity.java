package com.monsterhalo;

import android.app.Activity;
import android.os.Bundle;

/**
 * 桌面入口。第一次只问一次“是否使用 Root”，之后直接进入上次选择。
 */
public class LauncherActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        InstallStats.reportOnce(getApplicationContext());
        Ui.applyTheme(this);
        Ui.applySystemBars(this);

        final String mode = ModeStore.getMode(this);
        if (mode != null) {
            ModeStore.open(this, mode);
            return;
        }

        ModeChooser.show(this, false, new ModeChooser.OnMode() {
            @Override public void onMode(String chosen) {
                ModeStore.setMode(LauncherActivity.this, chosen);
                if (ModeStore.BINDER.equals(chosen)) {
                    // 升级安装时旧版 Root 执行器可能还在跑。先把 Root 的顶层模式关掉；
                    // 真正停止执行器的 su 操作只在“设置 → 从 Root 切到免 root”时做，
                    // 首次选“否”不弹 root 授权，避免和用户的选择矛盾。
                    ModeStore.suspendRootForBinder(LauncherActivity.this);
                }
                ModeStore.open(LauncherActivity.this, chosen);
            }
        });
    }
}
