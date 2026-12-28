package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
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
    private boolean switchingToBinder;
    private AlertDialog switchingDialog;
    private String languageAtCreate;

    private TextView notifState;
    private TextView notifAction;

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
        refreshNotificationUi();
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
        sv.setBackgroundColor(Ui.BG);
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

        TextView title = ui.text(Lang.tr("设置"), 30f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        title.setLetterSpacing(-0.02f);
        Ui.gradient(title, new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        root.addView(title, ui.lp(-1, -2, 20, 0));
        TextView sub = ui.text(Lang.tr("控制方式、后台运行与版本"), 11.5f, Ui.SUB);
        sub.setLetterSpacing(0.04f);
        root.addView(sub, ui.lp(-2, -2, 3, 0));

        root.addView(languageCard(), ui.lp(-1, -2, 20, 0));
        root.addView(modeCard(), ui.lp(-1, -2, 12, 0));
        if (ModeStore.BINDER.equals(mode)) {
            root.addView(backgroundCard(), ui.lp(-1, -2, 12, 0));
        }
        root.addView(aboutCard(), ui.lp(-1, -2, 12, 0));

        TextView foot = ui.text(Lang.tr("Monster Halo · 控制方式可随时切换"), 10f, Ui.FAINT);
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, ui.lp(-1, -2, 20, 0));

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

        TextView hint = ui.text(Lang.t(
                "切换后立即生效并记住；英文模式覆盖全部 App 界面。",
                "Switches immediately and is remembered; English covers all in-app text."),
                10.5f, Ui.FAINT);
        hint.setLineSpacing(ui.dp(1.2f), 1f);
        card.addView(hint, ui.lp(-1, -2, 10, 0));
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

        String desc;
        if (ModeStore.ROOT.equals(mode)) {
            desc = Lang.tr("由 root 执行器直驱后盖灯光，功能最完整：Type 0–6、逐灯时序、多段、充电灯效、自定义 Plus/Ultra 和官方场景接管。需要 root 授权。");
        } else {
            desc = Lang.tr("不申请 root，直接调用系统后置光效服务。支持 17 个内置光效、1–8 段自制光效模板、四灯颜色、亮度、速度和持续循环；不支持 Root 的 Type 0–6、充电档位和逐灯关闭。");
        }
        TextView d = ui.text(desc, 12f, Ui.SUB);
        d.setLineSpacing(ui.dp(2), 1f);
        card.addView(d, ui.lp(-1, -2, 8, 0));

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

        if (ModeStore.ROOT.equals(mode)) {
            TextView hint = ui.text(Lang.tr("切到免 root 时会先关闭并停止 Root 执行器；切回 Root 后需要在首页重新启动执行器。"),
                    10.5f, Ui.FAINT);
            hint.setLineSpacing(ui.dp(1.2f), 1f);
            card.addView(hint, ui.lp(-1, -2, 10, 0));
        }
        return card;
    }

    private View backgroundCard() {
        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.tr("后台运行")));
        TextView desc = ui.text(Lang.tr("免 root 灯效由前台服务保持，退到后台或锁屏后继续运行；通知栏里有一键熄灭。"),
                12f, Ui.SUB);
        desc.setLineSpacing(ui.dp(2), 1f);
        card.addView(desc, ui.lp(-1, -2, 8, 0));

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

        TextView hint = ui.text(Lang.tr("Android 13 及以上可在系统里关闭通知；关闭后灯效仍可使用，但常驻通知可能不显示。"),
                10.5f, Ui.FAINT);
        hint.setLineSpacing(ui.dp(1.2f), 1f);
        card.addView(hint, ui.lp(-1, -2, 10, 0));
        refreshNotificationUi();
        return card;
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
        TextView updateHint = ui.text(Lang.t(
                "App 不申请 INTERNET 权限；点击后用浏览器打开 GitHub 最新 Release。",
                "This app has no INTERNET permission; opens the latest GitHub release in your browser."),
                10.5f, Ui.FAINT);
        updateHint.setLineSpacing(ui.dp(1.2f), 1f);
        card.addView(updateHint, ui.lp(-1, -2, 8, 0));

        TextView t = ui.text(Lang.tr("Root 模式保留现有执行器的完整能力；免 root 模式使用系统 vivo_light_service。")
                + Lang.tr("两条路线共用同一套视觉与配色，切换时会先收掉另一条路线的灯光控制。"),
                12f, Ui.SUB);
        t.setLineSpacing(ui.dp(2), 1f);
        card.addView(t, ui.lp(-1, -2, 8, 0));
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
        if (switchingToBinder) return;
        if (target == null || target.equals(mode)) return;

        if (ModeStore.BINDER.equals(target)) {
            if (RootOps.isBusy()) {
                Toast.makeText(this, Lang.tr("Root 执行器正在处理，请稍后再切换"), Toast.LENGTH_SHORT).show();
                return;
            }
            // 先保存 Root 的旧状态并把顶层模式关掉，再等 su 真正把执行器停掉。
            ModeStore.suspendRootForBinder(this);
            // 路线选择先落盘：即使切换过程中页面被回收，下次打开也直接进入 Binder，
            // 不会重新落回 Root 再重复走一遍停止流程。
            ModeStore.setMode(this, ModeStore.BINDER);
            if (!RootHook.executorLooksRunning(this)) {
                // 状态文件不新鲜：临时 root 可能已经掉了，执行器也没在跑。不要再弹 su。
                ModeStore.open(this, ModeStore.BINDER);
                return;
            }
            switchingToBinder = true;
            showSwitchingDialog();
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
            ModeStore.setMode(this, ModeStore.ROOT);
            ModeStore.restoreRootAfterBinder(this);
            ModeStore.open(this, ModeStore.ROOT);
        }
    }

    private void showSwitchingDialog() {
        dismissSwitchingDialog();
        switchingDialog = new AlertDialog.Builder(this)
                .setTitle(Lang.tr("正在切换到免 root"))
                .setMessage(Lang.tr("正在停止 Root 执行器，并把灯光交给系统 Binder 服务…"))
                .setCancelable(false)
                .create();
        Window w = switchingDialog.getWindow();
        if (w != null) w.setWindowAnimations(R.style.MonsterDialogAnim);
        switchingDialog.show();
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
        if (result != null && result.length() > 0) {
            Toast.makeText(this, result, Toast.LENGTH_LONG).show();
        }
        if (isFinishing() || isDestroyed()) return;
        if (activityResumed) {
            ModeStore.open(this, ModeStore.BINDER);
        }
    }
}
