package com.monsterhalo;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** 通知/来电灯效与 App 作用域设置。 */
public class AlertSettingsActivity extends Activity {
    private Ui ui;
    private AlertConfig cfg;
    private TextView notifySummary;
    private TextView callSummary;
    private TextView scopeSummary;
    private TextView statusText;
    private Switch notifySwitch;
    private Switch callSwitch;
    private boolean refreshing;
    private boolean rootMode;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LangPrefs.init(this);
        Ui.applyTheme(this);
        Ui.applySystemBars(this);
        ui = new Ui(this);
        cfg = AlertConfig.load(this);
        rootMode = ModeStore.ROOT.equals(ModeStore.getMode(this));
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        cfg = AlertConfig.load(this);
        refreshUi();
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackground(new AuroraBackground());
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(18), ui.dp(28), ui.dp(18), ui.dp(36));
        sv.addView(root, new LinearLayout.LayoutParams(-1, -2));

        TextView back = ui.chip(Lang.tr("‹ 返回"), false);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> finish());
        Fx.pressable(back, Haptics.LIGHT);
        root.addView(back, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(40)));

        TextView title = ui.text(Lang.t("通知 / 来电光效", "Notification / call alerts"), 30f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        root.addView(title, ui.lp(-1, -2, 20, 0));

        LinearLayout card = ui.card();
        card.addView(ui.text(Lang.t(
                "通知和来电各自使用独立灯效，不再跟随主光环。点击灯效可改样式、四灯颜色和持续时间。",
                "Notifications and calls use their own effects. Tap an effect to change style, LED colors and duration."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));

        notifySwitch = new Switch(this);
        notifySwitch.setText(Lang.t("通知提醒", "Notification alerts"));
        notifySwitch.setOnCheckedChangeListener((b, checked) -> {
            if (refreshing) return;
            cfg.notifyEnabled = checked;
            cfg.save(this);
            if (checked && !HaloAlerts.notificationAccessGranted(this)) openNotificationAccess();
        });
        card.addView(notifySwitch, ui.lp(-1, ui.dp(44), 6, 0));

        callSwitch = new Switch(this);
        callSwitch.setText(Lang.t("来电提醒", "Incoming call alerts"));
        callSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (refreshing) return;
            cfg.callEnabled = checked;
            cfg.save(this);
            if (checked) {
                if (!HaloAlerts.notificationAccessGranted(this)) openNotificationAccess();
                if (!HaloAlerts.hasCallPermissions(this)) requestCallPermissions();
                HaloAlertListener.refreshCallListener(this);
            } else {
                HaloAlertListener.refreshCallListener(this);
            }
        });
        card.addView(callSwitch, ui.lp(-1, ui.dp(44), 6, 0));

        notifySummary = effectRow(card, Lang.t("通知灯效", "Notification effect"), false);
        callSummary = effectRow(card, Lang.t("来电灯效", "Call effect"), true);
        scopeSummary = row(card, Lang.t("作用 App", "App scope"), Lang.t("全部 App", "All apps"));
        scopeSummary.setOnClickListener(v -> startActivity(new Intent(this, AlertAppsActivity.class)));

        statusText = ui.text("", 11f, Ui.SUB);
        statusText.setLineSpacing(ui.dp(1.2f), 1f);
        card.addView(statusText, ui.lp(-1, -2, 8, 0));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView access = ui.chip(Lang.t("通知使用权", "Notification access"), false);
        access.setOnClickListener(v -> openNotificationAccess());
        Fx.pressable(access, Haptics.LIGHT);
        actions.addView(access, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
        TextView test = ui.chip(Lang.t("测试通知灯效", "Test alert"), false);
        test.setOnClickListener(v -> {
            if (!HaloAlerts.throttle()) return;
            HaloAlerts.fireEffect(this, cfg.notify);
        });
        Fx.pressable(test, Haptics.LIGHT);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        tlp.leftMargin = ui.dp(8);
        actions.addView(test, tlp);
        card.addView(actions, ui.lp(-1, -2, 8, 0));
        card.addView(ui.text(Lang.t(
                "在“作用 App”里全选或只选指定 App；点某个 App 可以给它单独设一套灯效。",
                "In App scope, select all or specific apps. Tap an app to give it its own effect."),
                11f, Ui.FAINT), ui.lp(-1, -2, 8, 0));
        root.addView(card, ui.lp(-1, -2, 20, 0));
        setContentView(sv);
        refreshUi();
    }

    private TextView effectRow(LinearLayout parent, String label, final boolean call) {
        final TextView value = row(parent, label, "");
        value.setOnClickListener(v -> {
            AlertConfig.Effect effect = call ? cfg.call : cfg.notify;
            Runnable changed = () -> {
                cfg.save(this);
                refreshUi();
            };
            if (rootMode) RootAlertEffectUi.open(this, effect, label, changed);
            else AlertEffectUi.open(this, effect, label, changed);
        });
        return value;
    }

    private TextView row(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = ui.text(label, 14f, Ui.TEXT);
        l.setTypeface(Ui.MEDIUM);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = ui.text(value, 12f, Ui.SUB);
        v.setGravity(Gravity.END);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        parent.addView(row, ui.lp(-1, ui.dp(46), 2, 0));
        return v;
    }

    private void refreshUi() {
        refreshing = true;
        if (notifySwitch != null) notifySwitch.setChecked(cfg.notifyEnabled);
        if (callSwitch != null) callSwitch.setChecked(cfg.callEnabled);
        refreshing = false;
        if (notifySummary != null) {
            notifySummary.setText(rootMode ? cfg.notify.rootSummary(this) : cfg.notify.summary());
        }
        if (callSummary != null) {
            callSummary.setText(rootMode ? cfg.call.rootSummary(this) : cfg.call.summary());
        }
        if (scopeSummary != null) {
            scopeSummary.setText(cfg.allApps
                    ? Lang.t("全部 App", "All apps")
                    : Lang.t("已选 ", "selected ") + cfg.apps.size() + Lang.t(" 个", " apps"));
        }
        if (statusText != null) {
            statusText.setText(Lang.t("通知使用权：", "Notification access: ")
                    + (HaloAlerts.notificationAccessGranted(this)
                    ? Lang.t("已开启", "on") : Lang.t("未开启", "off"))
                    + Lang.t("\n电话权限：", "\nPhone permission: ")
                    + (HaloAlerts.hasCallPermissions(this)
                    ? Lang.t("已开启", "on") : Lang.t("未开启", "off")));
        }
    }

    private void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    private void requestCallPermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_PHONE_STATE,
                    Manifest.permission.READ_CALL_LOG
            }, 4201);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshUi();
        HaloAlertListener.refreshCallListener(this);
        if (requestCode == 4201 && !HaloAlerts.hasCallPermissions(this)) {
            Toast.makeText(this, Lang.t("来电权限未完全授予，来电提醒可能不生效", "Call permissions are not fully granted; call alerts may not work"), Toast.LENGTH_LONG).show();
        }
    }
}
