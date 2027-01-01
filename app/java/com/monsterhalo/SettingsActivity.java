package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 两种控制模式之间的切换入口、免 root 通知权限和版本信息。
 * 首次启动的选择在 LauncherActivity；这里保留一个随时可改的入口。
 */
public class SettingsActivity extends Activity {

    private static final String UPDATE_URL =
            "https://github.com/IQOO13-daiyanren/MonsterHalo/releases/latest";

    private Ui ui;
    private String mode;
    private String appVersionLabel;
    private boolean activityResumed;
    private TextView footerGreeting;
    private boolean switchingToBinder;
    private boolean switchingToRoot;
    private boolean switchRequireStop;
    private boolean forceStopping;
    private AlertDialog switchingDialog;
    private String languageAtCreate;

    private TextView notifState;
    private TextView notifAction;
    private TextView batteryState;
    private TextView alertState;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LangPrefs.init(this);
        languageAtCreate = Lang.tag();
        Ui.applyTheme(this);
        Ui.applySystemBars(this);
        ui = new Ui(this);
        mode = ModeStore.getMode(this);
        appVersionLabel = HealthPack.appVersionLabel(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (languageAtCreate != null && !languageAtCreate.equals(Lang.tag())) {
            recreate();
            return;
        }
        activityResumed = true;
        if (footerGreeting != null) footerGreeting.setText(FooterGreeting.text());
        refreshNotificationUi();
        refreshBatteryUi();
        refreshAlertUi();
        // 切换过程中，Root 停止回调可能发生在页面退到后台之后；回来时按已落盘的模式跳转。
        if (!switchingToBinder) {
            String saved = ModeStore.getMode(this);
            if (saved != null && !saved.equals(mode)) {
                ModeStore.open(this, saved);
                return;
            }
        }
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dismissSwitchingDialog();
        super.onDestroy();
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackground(new AuroraBackground());
        sv.setVerticalScrollBarEnabled(false);
        if (Build.VERSION.SDK_INT >= 35) {
            sv.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return insets;
                }
            });
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(18), ui.dp(28), ui.dp(18), ui.dp(36));
        sv.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView back = ui.chip(Lang.tr("‹ 返回"), false);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        });
        Fx.pressable(back, Haptics.LIGHT);
        root.addView(back, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(40)));

        TextView title = ui.text(Lang.tr("设置"), 34f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        title.setLetterSpacing(-0.035f);
        root.addView(title, ui.lp(-1, -2, 20, 0));
        View accent = new View(this);
        GradientDrawable accentBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        accentBg.setCornerRadius(ui.dp(2));
        accent.setBackground(accentBg);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ui.dp(42), ui.dp(3));
        alp.topMargin = ui.dp(12);
        root.addView(accent, alp);
        View languageCard = languageCard();
        View modeCard = modeCard();
        View executorCard = null;
        View backgroundCard = null;
        View alertsCard = null;
        View appAlertsCard = null;
        root.addView(languageCard, ui.lp(-1, -2, 20, 0));
        root.addView(modeCard, ui.lp(-1, -2, 12, 0));
        if (ModeStore.ROOT.equals(mode) && RootHook.hasInstalledExecutor(this)) {
            executorCard = executorCard();
            root.addView(executorCard, ui.lp(-1, -2, 12, 0));
        }
        if (ModeStore.BINDER.equals(mode)) {
            backgroundCard = backgroundCard();
            root.addView(backgroundCard, ui.lp(-1, -2, 12, 0));
        }
        if (ModeStore.ROOT.equals(mode) || ModeStore.BINDER.equals(mode)) {
            alertsCard = alertsCard();
            root.addView(alertsCard, ui.lp(-1, -2, 12, 0));
            appAlertsCard = appAlertsCard();
            root.addView(appAlertsCard, ui.lp(-1, -2, 12, 0));
        }
        View forceStopCard = forceStopCard();
        root.addView(forceStopCard, ui.lp(-1, -2, 12, 0));
        View statsCard = statsCard();
        root.addView(statsCard, ui.lp(-1, -2, 12, 0));
        View aboutCard = aboutCard();
        root.addView(aboutCard, ui.lp(-1, -2, 12, 0));
        View supportCard = supportCard();
        root.addView(supportCard, ui.lp(-1, -2, 12, 0));

        TextView foot = ui.text(Lang.tr("Monster Halo · 控制方式可随时切换"), 10f, Ui.FAINT);
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, ui.lp(-1, -2, 20, 0));
        footerGreeting = ui.text(FooterGreeting.text(), 10.5f, Ui.SUB);
        footerGreeting.setGravity(Gravity.CENTER);
        root.addView(footerGreeting, ui.lp(-1, -2, 4, 0));

        TextView contact = ui.text(Lang.t(
                "抖音：69499082970\nTelegram：@fadelQ13（t.me/fadelQ13）\n"
                        + "有问题或改进建议都可以联系我，想骂也随便骂。",
                "Douyin: 69499082970\nTelegram: @fadelQ13 (t.me/fadelQ13)\n"
                        + "Questions, suggestions, or even a roast — contact me anytime."),
                10f, Ui.FAINT);
        contact.setGravity(Gravity.CENTER);
        contact.setLineSpacing(ui.dp(1.2f), 1f);
        contact.setLinkTextColor(Ui.PINK);
        Linkify.addLinks(contact, Linkify.WEB_URLS);
        contact.setMovementMethod(LinkMovementMethod.getInstance());
        root.addView(contact, ui.lp(-1, -2, 14, 0));

        setContentView(sv);

        if (ValueAnimator.areAnimatorsEnabled()) {
            final View[] cards = {languageCard, modeCard, executorCard, backgroundCard, alertsCard, appAlertsCard, forceStopCard, statsCard, aboutCard, supportCard};
            for (int i = 0; i < cards.length; i++) {
                if (cards[i] == null) continue;
                cards[i].setAlpha(0f);
                cards[i].setTranslationY(ui.dp(24));
            }
            sv.post(new Runnable() {
                @Override public void run() {
                    for (int i = 0; i < cards.length; i++) {
                        if (cards[i] == null) continue;
                        cards[i].animate().alpha(1f).translationY(0f)
                                .setStartDelay(60L + i * 70L).setDuration(560L)
                                .setInterpolator(new DecelerateInterpolator(1.8f)).start();
                    }
                }
            });
        }
    }

    private View languageCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("语言", "Language")));

        final boolean en = Lang.EN.equals(Lang.tag());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView zh = ui.chip(Lang.t("简体中文", "Chinese"), !en);
        TextView english = ui.chip("English", en);
        zh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                changeLanguage(Lang.ZH);
            }
        });
        english.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                changeLanguage(Lang.EN);
            }
        });
        Fx.pressable(zh, Haptics.LIGHT);
        Fx.pressable(english, Haptics.LIGHT);

        LinearLayout.LayoutParams lpZh = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        lpZh.setMargins(0, 0, ui.dp(6), 0);
        row.addView(zh, lpZh);
        LinearLayout.LayoutParams lpEn = new LinearLayout.LayoutParams(0, ui.dp(44), 1f);
        lpEn.setMargins(ui.dp(6), 0, 0, 0);
        row.addView(english, lpEn);
        card.addView(row, ui.lp(-1, -2, 12, 0));

        return card;
    }

    private void changeLanguage(String target) {
        if (target == null || target.equals(Lang.tag())) return;
        LangPrefs.setLanguage(this, target);
        BinderService.refreshLanguage(this);
        recreate();
    }

    private View modeCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("控制方式")));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = ui.text(ModeStore.ROOT.equals(mode) ? Lang.tr("Root 完整模式") : Lang.tr("免 root（Binder）"),
                19f, Ui.TEXT);
        name.setTypeface(Ui.MEDIUM);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView badge = ui.text(Lang.tr("使用中"), 10.5f, Ui.PINK);
        badge.setBackground(ui.round(Ui.CARD_HI, 14));
        badge.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        head.addView(badge);
        card.addView(head, ui.lp(-1, -2, 12, 0));

        card.addView(ui.divider());
        TextView change = ui.chip(Lang.tr("更改控制方式"), true);
        change.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ModeChooser.show(SettingsActivity.this, true, new ModeChooser.OnMode() {
                    @Override public void onMode(String chosen) {
                        changeMode(chosen);
                    }
                });
            }
        });
        Fx.pressable(change, Haptics.MEDIUM);
        card.addView(change, ui.lp(-1, ui.dp(48), 0, 0));

        return card;
    }

    private View backgroundCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("后台运行")));
        LinearLayout notifRow = new LinearLayout(this);
        notifRow.setOrientation(LinearLayout.HORIZONTAL);
        notifRow.setGravity(Gravity.CENTER_VERTICAL);
        notifRow.setPadding(ui.dp(12), ui.dp(10), ui.dp(8), ui.dp(10));
        notifRow.setBackground(ui.round(Ui.INSET, 16));

        notifState = ui.text(Lang.tr("通知权限"), 12.5f, Ui.TEXT);
        notifRow.addView(notifState, new LinearLayout.LayoutParams(0, -2, 1f));

        notifAction = ui.text("", 12f, Ui.PINK);
        notifAction.setTypeface(Ui.MEDIUM);
        notifAction.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        notifAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openNotificationSettings();
            }
        });
        Fx.pressable(notifAction, Haptics.LIGHT);
        notifRow.addView(notifAction);
        card.addView(notifRow, ui.lp(-1, ui.dp(50), 12, 0));

        LinearLayout batteryRow = new LinearLayout(this);
        batteryRow.setOrientation(LinearLayout.HORIZONTAL);
        batteryRow.setGravity(Gravity.CENTER_VERTICAL);
        batteryRow.setPadding(ui.dp(12), ui.dp(8), ui.dp(8), ui.dp(8));
        batteryRow.setBackground(ui.round(Ui.INSET, 16));
        batteryState = ui.text(Lang.tr("电池白名单"), 12.5f, Ui.TEXT);
        batteryRow.addView(batteryState, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView batteryAction = ui.text(Lang.tr("去设置"), 12f, Ui.PINK);
        batteryAction.setTypeface(Ui.MEDIUM);
        batteryAction.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        batteryAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openBatteryWhitelist();
            }
        });
        Fx.pressable(batteryAction, Haptics.LIGHT);
        batteryRow.addView(batteryAction);
        card.addView(batteryRow, ui.lp(-1, ui.dp(46), 12, 8));

        refreshNotificationUi();
        refreshBatteryUi();
        return card;
    }

    private View alertsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("通知 / 来电光效", "Notification / call alerts")));
        card.addView(ui.text(Lang.t(
                "通知和来电各自使用独立灯效，可按 App 指定作用域并单独设置样式、四灯颜色和时长。",
                "Notifications and calls have separate effects; choose app scope and set style, LED colors and duration per app."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));
        TextView open = ui.chip(Lang.t("打开提醒设置", "Open alert settings"), false);
        open.setOnClickListener(v -> startActivity(new Intent(this, AlertSettingsActivity.class)));
        Fx.pressable(open, Haptics.LIGHT);
        card.addView(open, ui.lp(-1, ui.dp(44), 10, 8));
        return card;
    }

    private View appAlertsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("APP 灯效管理", "App alert manager")));
        card.addView(ui.text(Lang.t(
                "查看每个 App 当前使用什么灯效，点一下就能单独自定义。这里的 App 灯效不会加到第一页的模块列表里。",
                "See each app's current effect and tap to customize it. App alert effects are kept separate from the home modules."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));
        TextView open = ui.chip(Lang.t("打开 APP 灯效管理", "Open app alert manager"), false);
        open.setOnClickListener(v -> startActivity(new Intent(this, AlertAppsActivity.class)));
        Fx.pressable(open, Haptics.LIGHT);
        card.addView(open, ui.lp(-1, ui.dp(44), 10, 8));
        return card;
    }

    private View alertsCardOld() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("通知 / 来电光效", "Notification / call alerts")));
        card.addView(ui.text(Lang.t(
                "收到通知或来电时，用当前 Binder 样式亮 6 秒；原来的光环会自动恢复。需要通知使用权，来电还需要电话状态权限。",
                "A notification or incoming call shows the current Binder style for 6 seconds, then restores the ring. Notification access is required; calls also need phone-state permission."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));

        final android.widget.Switch notify = new android.widget.Switch(this);
        notify.setText(Lang.t("通知提醒", "Notification alerts"));
        notify.setChecked(HaloAlerts.isNotifyEnabled(this));
        notify.setOnCheckedChangeListener((button, checked) -> {
            HaloAlerts.setNotifyEnabled(this, checked);
            if (checked && !HaloAlerts.notificationAccessGranted(this)) openNotificationAccess();
        });
        card.addView(notify, ui.lp(-1, ui.dp(44), 6, 0));

        final android.widget.Switch call = new android.widget.Switch(this);
        call.setText(Lang.t("来电提醒", "Incoming call alerts"));
        call.setChecked(HaloAlerts.isCallEnabled(this));
        call.setOnCheckedChangeListener((button, checked) -> {
            HaloAlerts.setCallEnabled(this, checked);
            if (checked) {
                if (!HaloAlerts.notificationAccessGranted(this)) openNotificationAccess();
                if (!HaloAlerts.hasCallPermissions(this)) requestCallPermissions();
                HaloAlertListener.refreshCallListener(this);
            } else {
                HaloAlertListener.refreshCallListener(this);
            }
        });
        card.addView(call, ui.lp(-1, ui.dp(44), 6, 0));

        alertState = ui.text("", 11f, Ui.SUB);
        alertState.setLineSpacing(ui.dp(1.2f), 1f);
        card.addView(alertState, ui.lp(-1, -2, 6, 0));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView access = ui.chip(Lang.t("通知使用权", "Notification access"), false);
        access.setOnClickListener(v -> openNotificationAccess());
        Fx.pressable(access, Haptics.LIGHT);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        actions.addView(access, lp1);
        TextView test = ui.chip(Lang.t("测试提醒", "Test alert"), false);
        test.setOnClickListener(v -> {
            if (HaloAlerts.throttle()) HaloAlerts.fire(this, "preview");
        });
        Fx.pressable(test, Haptics.LIGHT);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        lp2.leftMargin = ui.dp(8);
        actions.addView(test, lp2);
        card.addView(actions, ui.lp(-1, -2, 8, 0));
        return card;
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
        if (requestCode == 4201) {
            refreshAlertUi();
            HaloAlertListener.refreshCallListener(this);
        }
    }

    private void refreshAlertUi() {
        if (alertState == null) return;
        alertState.setText(Lang.t(
                "通知使用权：", "Notification access: ")
                + (HaloAlerts.notificationAccessGranted(this)
                ? Lang.t("已开启", "on") : Lang.t("未开启", "off"))
                + Lang.t("\n电话权限：", "\nPhone permission: ")
                + (HaloAlerts.hasCallPermissions(this)
                ? Lang.t("已开启", "on") : Lang.t("未开启", "off")));
    }

    private View forceStopCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("强制停止")));
        TextView desc = ui.text(Lang.t(
                "强制停止 Binder 和 Root 全部灯光，关闭主控和 App 充电灯效，把灯效交回系统。充电会继续，不会改动系统分区。",
                "Force-stop all Binder and Root light services, turn the main control and app charging effect off, and return light control to the system. Charging and system partitions are not touched."),
                12f, Ui.SUB);
        desc.setLineSpacing(ui.dp(1.5f), 1f);
        card.addView(desc, ui.lp(-1, -2, 8, 0));
        TextView stop = ui.chip(Lang.tr("强制停止灯光服务"), false);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirmForceStop();
            }
        });
        Fx.pressable(stop, Haptics.MEDIUM);
        card.addView(stop, ui.lp(-1, ui.dp(46), 10, 8));
        return card;
    }

    private void confirmForceStop() {
        if (forceStopping || switchingToBinder || switchingToRoot) return;
        if (RootOps.isBusy()) {
            Toast.makeText(this, Lang.tr("Root 执行器正在处理，请稍后再试"), Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(Lang.tr("强制停止灯光服务"))
                .setMessage(Lang.t(
                        "会强制停止 Binder 和 Root 的全部灯光，关闭主控和 App 充电灯效，并把灯效交回系统。充电会继续，不会改动系统分区。",
                        "This force-stops all Binder and Root light services, turns the main control and app charging effect off, and returns light control to the system. Charging continues and system partitions are not touched."))
                .setPositiveButton(Lang.tr("强制停止"), (d, w) -> runForceStop())
                .setNegativeButton(Lang.tr("取消"), null)
                .show();
    }

    private void runForceStop() {
        forceStopping = true;
        showForceStopProgress();
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                ModeStore.forceRootOff(app);
                boolean binderOk = stopBinderForForce(app);
                boolean rootNeeded = RootHook.hasInstalledExecutor(app)
                        || RootHook.executorLooksRunning(app);
                String rootResult = null;
                if (rootNeeded) rootResult = RootHook.stop(app);
                final boolean rootOk = !rootNeeded || RootHook.stopSucceeded(rootResult);
                final String rootMessage = rootResult;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        finishForceStop(binderOk, rootOk, rootMessage);
                    }
                });
            }
        }, "halo-force-stop").start();
    }

    private boolean stopBinderForForce(Context app) {
        BinderService.forceRelease(app);
        long end = System.currentTimeMillis() + 8000L;
        while (System.currentTimeMillis() < end) {
            if (!BinderService.isRunning() && !BinderService.hasPendingStop(app)) return true;
            try { Thread.sleep(80L); }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        try {
            app.stopService(new Intent(app, BinderService.class));
            Thread.sleep(500L);
        } catch (Throwable ignored) {
        }
        return !BinderService.isRunning() && !BinderService.hasPendingStop(app);
    }

    private void showForceStopProgress() {
        dismissSwitchingDialog();
        switchingDialog = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("正在强制停止"))
                .setMessage(Lang.tr("正在停止 Binder 和 Root 灯光服务，并交还系统…"))
                .setCancelable(false)
                .create();
        switchingDialog.show();
        Ui.applyDialogBlur(switchingDialog);
    }

    private void finishForceStop(boolean binderOk, boolean rootOk, String rootMessage) {
        dismissSwitchingDialog();
        forceStopping = false;
        String msg;
        if (binderOk && rootOk) {
            msg = Lang.tr("已强制停止全部灯光服务，主控已关闭；充电不受影响");
        } else if (!binderOk && !rootOk) {
            msg = Lang.tr("强制停止未完成：Binder 和 Root 都未能确认停止");
        } else if (!binderOk) {
            msg = Lang.tr("Binder 未能确认停止，请重新打开 App 再试");
        } else {
            msg = Lang.tr("Root 未能确认停止") + (rootMessage == null ? "" : "：" + rootMessage);
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        refreshNotificationUi();
        refreshBatteryUi();
    }

    private boolean batteryWhitelisted() {
        if (Build.VERSION.SDK_INT < 23) return true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void refreshBatteryUi() {
        if (batteryState == null) return;
        batteryState.setText(Lang.t(
                batteryWhitelisted() ? "电池白名单：已开启" : "电池白名单：未开启，建议开启",
                batteryWhitelisted() ? "Battery whitelist: on" : "Battery whitelist: off, recommended"));
    }

    private void openBatteryWhitelist() {
        if (batteryWhitelisted()) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) {
                Toast.makeText(this, Lang.tr("无法打开系统电池设置"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private View executorCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("执行器")));
        TextView redeploy = ui.chip(Lang.tr("重装 / 重启执行器"), false);
        redeploy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                redeployExecutor();
            }
        });
        Fx.pressable(redeploy, Haptics.MEDIUM);
        card.addView(redeploy, ui.lp(-1, ui.dp(46), 10, 0));
        return card;
    }

    private void redeployExecutor() {
        if (RootOps.isBusy()) {
            Toast.makeText(this, RootOps.isStopping() ? Lang.tr("正在停止，请稍候") : Lang.tr("正在启动，请稍候"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!RootOps.acquire(false)) return;
        Toast.makeText(this, Lang.tr("正在重装执行器…"), Toast.LENGTH_SHORT).show();
        RootOps.launchStart(getApplicationContext());
    }

    private View supportCard() {
        LinearLayout card = ui.card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = ui.text(Lang.tr("赞赏"), 14.5f, Ui.TEXT);
        title.setTypeface(Ui.MEDIUM);
        text.addView(title);
        text.addView(ui.text(Lang.tr("支持一下开发者"), 12f, Ui.SUB));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(ui.text("›", 22f, Ui.FAINT));
        row.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), ui.dp(6));
        row.setOnClickListener(v -> showSupportDialog());
        Fx.pressable(row, Haptics.LIGHT);
        card.addView(row, ui.lp(-1, -2, 4, 0));
        return card;
    }

    private void showSupportDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(4));
        ImageView qr = new ImageView(this);
        qr.setAdjustViewBounds(true);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try (java.io.InputStream in = getAssets().open("support_qr.png")) {
            qr.setImageBitmap(BitmapFactory.decodeStream(in));
        } catch (Throwable ignored) {
            Toast.makeText(this, Lang.tr("二维码加载失败"), Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(ui.dp(300), ui.dp(330));
        qlp.topMargin = ui.dp(4);
        box.addView(qr, qlp);
        TextView note = ui.text(Lang.tr("完全自愿，不影响任何正常使用。"), 12f, Ui.SUB);
        note.setGravity(Gravity.CENTER);
        box.addView(note, ui.lp(-1, -2, 8, 0));
        new AlertDialog.Builder(this)
                .setTitle(Lang.tr("赞赏"))
                .setView(box)
                .setPositiveButton(Lang.tr("好的"), null)
                .show();
    }

    private View aboutCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("关于")));
        card.addView(ui.text(Lang.tr("版本 ") + (appVersionLabel == null ? "" : appVersionLabel),
                12.5f, Ui.SUB), ui.lp(-1, -2, 8, 0));

        TextView check = ui.chip(Lang.t("检查更新", "Check for updates"), false);
        check.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openUpdatePage();
            }
        });
        Fx.pressable(check, Haptics.LIGHT);
        card.addView(check, ui.lp(-2, ui.dp(44), 10, 0));
        return card;
    }

    private View statsCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("安装数", "Installs")));
        card.addView(ui.text(Lang.t(
                "匿名统计，只发送一个随机安装 ID；覆盖安装不重复。",
                "Anonymous; one random install ID only. Upgrading in place does not count again."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));

        TextView view = ui.chip(Lang.t("查看安装数", "View install count"), false);
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, StatsActivity.class));
            }
        });
        Fx.pressable(view, Haptics.LIGHT);
        card.addView(view, ui.lp(-1, ui.dp(44), 10, 0));
        return card;
    }

    private void openUpdatePage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_URL)));
        } catch (Throwable t) {
            Toast.makeText(this, Lang.t("无法打开浏览器",
                    "No browser available"), Toast.LENGTH_SHORT).show();
        }
    }


    private void refreshNotificationUi() {
        if (notifState == null || notifAction == null) return;
        if (Build.VERSION.SDK_INT < 33) {
            notifState.setText(Lang.tr("系统无需单独通知权限"));
            notifAction.setText("");
            notifAction.setVisibility(View.GONE);
            return;
        }
        boolean granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        notifState.setText(Lang.tr("通知权限：") + (granted ? Lang.tr("已开启") : Lang.tr("未授予")));
        notifAction.setVisibility(View.VISIBLE);
        notifAction.setText(granted ? Lang.tr("管理") : Lang.tr("去开启"));
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Throwable ignored) {
                Toast.makeText(this, Lang.tr("无法打开系统通知设置"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void changeMode(final String target) {
        if (switchingToBinder || switchingToRoot) return;
        if (target == null || target.equals(mode)) return;

        if (ModeStore.BINDER.equals(target)) {
            if (RootOps.isBusy()) {
                Toast.makeText(this, Lang.tr("Root 执行器正在处理，请稍后再切换"), Toast.LENGTH_SHORT).show();
                return;
            }
            // 先保存 Root 的旧状态并把顶层模式关掉，再等 su 真正把执行器停掉。
            ModeStore.suspendRootForBinder(this);
            switchRequireStop = RootHook.executorLooksRunning(this);
            // 不能在主线程等 su（授权提示/卡住会 ANR）；停止和确认统一放后台线程。
            switchingToBinder = true;
            showSwitchingDialog(true);
            final Context app = getApplicationContext();
            new Thread(new Runnable() {
                @Override public void run() {
                    final String result = RootHook.stop(app);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            finishSwitchToBinder(result);
                        }
                    });
                }
            }, "halo-mode-switch").start();
            return;
        }

        if (ModeStore.ROOT.equals(target)) {
            BinderService.stopForRouteSwitch(this);
            switchingToRoot = true;
            showSwitchingDialog(false);
            final Context app = getApplicationContext();
            new Thread(new Runnable() {
                @Override public void run() {
                    BinderService.stopForRouteSwitch(app);
                    boolean ok = false;
                    long end = System.currentTimeMillis() + 8000L;
                    while (System.currentTimeMillis() < end) {
                        if (!BinderService.isRunning() && !BinderService.hasPendingStop(app)) {
                            ok = true;
                            break;
                        }
                        try { Thread.sleep(50L); }
                        catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                    final boolean success = ok;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            finishSwitchToRoot(success);
                        }
                    });
                }
            }, "halo-switch-root").start();
            return;
        }
    }

    private void finishSwitchToRoot(boolean ok) {
        dismissSwitchingDialog();
        switchingToRoot = false;
        if (!ok) {
            Toast.makeText(this, Lang.tr("Binder 尚未确认熄灭，未切换；请再试一次"), Toast.LENGTH_LONG).show();
            return;
        }
        ModeStore.setMode(this, ModeStore.ROOT);
        ModeStore.restoreRootAfterBinder(this);
        ModeStore.open(this, ModeStore.ROOT);
    }

    private void showSwitchingDialog(boolean toBinder) {
        dismissSwitchingDialog();
        switchingDialog = new AlertDialog.Builder(this)
                .setTitle(Lang.tr(toBinder ? "正在切换到免 root" : "正在切换到 Root"))
                .setMessage(Lang.tr(toBinder
                        ? "正在停止 Root 执行器，并把灯光交给系统 Binder 服务…"
                        : "正在停止 Binder 服务并确认灯已熄灭，再把控制权交给 Root…"))
                .setCancelable(false)
                .create();
        Window w = switchingDialog.getWindow();
        if (w != null) w.setWindowAnimations(R.style.MonsterDialogAnim);
        switchingDialog.show();
        Ui.applyDialogBlur(switchingDialog);
    }

    private void dismissSwitchingDialog() {
        if (switchingDialog != null) {
            try {
                if (switchingDialog.isShowing()) switchingDialog.dismiss();
            } catch (Throwable ignored) {
            }
            switchingDialog = null;
        }
    }

    private void finishSwitchToBinder(String result) {
        dismissSwitchingDialog();
        switchingToBinder = false;
        if (switchRequireStop && !RootHook.stopSucceeded(result)) {
            // 停止失败时留在 Root，恢复切换前保存的配置，不能假装已经切换成功。
            ModeStore.restoreRootAfterBinder(this);
            if (result != null && result.length() > 0) {
                Toast.makeText(this, result, Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (result != null && result.length() > 0) {
            Toast.makeText(this, result, Toast.LENGTH_LONG).show();
        }
        ModeStore.setMode(this, ModeStore.BINDER);
        if (isFinishing() || isDestroyed()) return;
        if (activityResumed) {
            ModeStore.open(this, ModeStore.BINDER);
        }
    }
}
