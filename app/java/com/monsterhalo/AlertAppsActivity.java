package com.monsterhalo;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 通知作用域：手机已安装 App 长列表，顶部全选；点 App 单独配置灯效。 */
public class AlertAppsActivity extends Activity {
    private Ui ui;
    private AlertConfig cfg;
    private final List<CheckBox> boxes = new ArrayList<>();
    private final List<String> packages = new ArrayList<>();
    private CheckBox allBox;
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
        refreshBoxes();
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

        TextView title = ui.text(Lang.t("作用 App", "App scope"), 30f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        root.addView(title, ui.lp(-1, -2, 18, 0));
        root.addView(ui.text(Lang.t(
                "勾选哪些 App 的通知会亮灯；点 App 本身可以单独设置样式、颜色和时长。",
                "Choose which apps trigger a notification light. Tap an app to set its own style, colors and duration."),
                12f, Ui.SUB), ui.lp(-1, -2, 8, 0));

        allBox = new CheckBox(this);
        allBox.setText(Lang.t("全选", "Select all"));
        allBox.setOnCheckedChangeListener((b, checked) -> {
            if (refreshing) return;
            cfg.allApps = checked;
            cfg.apps.clear();
            cfg.save(this);
            refreshBoxes();
        });
        root.addView(allBox, ui.lp(-1, ui.dp(44), 8, 4));

        List<AppRow> rows = installedApps();
        if (rows.isEmpty()) {
            root.addView(ui.text(Lang.t("没有找到可通过桌面启动的 App", "No launchable apps found"), 12f, Ui.FAINT),
                    ui.lp(-1, -2, 8, 0));
        }
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (final AppRow app : rows) {
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            final CheckBox cb = new CheckBox(this);
            cb.setChecked(cfg.allApps || cfg.apps.contains(app.pkg));
            cb.setOnCheckedChangeListener((b, checked) -> {
                if (refreshing) return;
                if (checked) {
                    if (!cfg.allApps) cfg.apps.add(app.pkg);
                } else if (cfg.allApps) {
                    cfg.allApps = false;
                    Set<String> selected = new HashSet<>();
                    for (AppRow a : rows) if (!a.pkg.equals(app.pkg)) selected.add(a.pkg);
                    cfg.apps.clear();
                    cfg.apps.addAll(selected);
                } else {
                    cfg.apps.remove(app.pkg);
                }
                cfg.save(this);
                refreshAllBox();
            });
            row.addView(cb, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
            boxes.add(cb);
            packages.add(app.pkg);

            LinearLayout textBox = new LinearLayout(this);
            textBox.setOrientation(LinearLayout.VERTICAL);
            textBox.setPadding(ui.dp(4), ui.dp(5), 0, ui.dp(5));
            TextView label = ui.text(app.label, 14f, Ui.TEXT);
            label.setTypeface(Ui.MEDIUM);
            textBox.addView(label);
            final TextView summary = ui.text(appEffectSummary(app.pkg), 11f, Ui.SUB);
            textBox.addView(summary);
            textBox.setOnClickListener(v -> {
                AlertConfig.Effect base = cfg.appEffects.get(app.pkg);
                if (base == null) base = cfg.notify.copy();
                final AlertConfig.Effect effect = base;
                Runnable changed = () -> {
                    cfg.appEffects.put(app.pkg, effect);
                    cfg.save(this);
                    summary.setText(appEffectSummary(app.pkg));
                };
                if (rootMode) RootAlertEffectUi.open(this, effect, app.label, changed);
                else AlertEffectUi.open(this, effect, app.label, changed);
            });
            row.addView(textBox, new LinearLayout.LayoutParams(0, -2, 1f));
            list.addView(row, ui.lp(-1, -2, 2, 0));
        }
        root.addView(list, ui.lp(-1, -2, 6, 0));
        setContentView(sv);
        refreshBoxes();
    }

    private String appEffectSummary(String pkg) {
        AlertConfig.Effect e = cfg.appEffects.get(pkg);
        return e != null ? e.summary() : Lang.t("跟随通知：", "Follow notification: ") + cfg.notify.summary();
    }

    private void refreshBoxes() {
        if (allBox == null) return;
        refreshing = true;
        allBox.setChecked(cfg.allApps);
        for (int i = 0; i < boxes.size(); i++) {
            boxes.get(i).setChecked(cfg.allApps || cfg.apps.contains(packages.get(i)));
        }
        refreshing = false;
    }

    private void refreshAllBox() {
        refreshing = true;
        allBox.setChecked(cfg.allApps);
        refreshing = false;
    }

    private static final class AppRow {
        final String label;
        final String pkg;

        AppRow(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    private List<AppRow> installedApps() {
        List<AppRow> out = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (getPackageName().equals(pkg) || !seen.add(pkg)) continue;
                CharSequence cs = ri.loadLabel(pm);
                out.add(new AppRow(cs == null ? pkg : cs.toString(), pkg));
            }
        } catch (Throwable ignored) {
        }
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }
}
