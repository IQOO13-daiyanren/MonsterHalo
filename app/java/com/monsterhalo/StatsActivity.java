package com.monsterhalo;

import android.app.Activity;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 只读的匿名安装数页面。 */
public class StatsActivity extends Activity {

    private Ui ui;
    private TextView count;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this);
        Ui.applySystemBars(this);
        ui = new Ui(this);
        buildUi();
        refresh();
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

        TextView title = ui.text(Lang.t("安装数", "Installs"), 34f, Ui.TEXT);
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

        LinearLayout card = ui.card();
        card.addView(ui.label(Lang.t("匿名安装数", "Anonymous installs")));
        count = ui.text("—", 58f, Ui.TEXT);
        count.setTypeface(Ui.BLACK);
        count.setGravity(Gravity.CENTER);
        card.addView(count, ui.lp(-1, -2, 18, 0));

        status = ui.text(Lang.t("正在获取…", "Loading…"), 11.5f, Ui.SUB);
        status.setGravity(Gravity.CENTER);
        card.addView(status, ui.lp(-1, -2, 10, 0));

        TextView refresh = ui.chip(Lang.t("刷新", "Refresh"), true);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                refresh();
            }
        });
        Fx.pressable(refresh, Haptics.LIGHT);
        card.addView(refresh, ui.lp(-1, ui.dp(46), 14, 0));
        root.addView(card, ui.lp(-1, -2, 20, 0));

        TextView note = ui.text(Lang.t(
                "每次安装只发送一个随机安装 ID；不发送设备型号、系统版本、账号或位置。覆盖安装不会重复计数。",
                "Each install sends one random install ID only; no device model, OS, account, or location is sent. Upgrading in place does not count again."),
                10.5f, Ui.FAINT);
        note.setLineSpacing(ui.dp(1.2f), 1f);
        root.addView(note, ui.lp(-1, -2, 16, 0));

        setContentView(sv);
    }

    private void refresh() {
        if (status == null) return;
        status.setText(Lang.t("正在获取…", "Loading…"));
        InstallStats.refresh(this, new InstallStats.Callback() {
            @Override public void onResult(final int n, final String error) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (n >= 0) {
                            count.setText(String.valueOf(n));
                            status.setText(Lang.t("已去重", "Deduplicated"));
                        } else {
                            status.setText(Lang.t("获取失败", "Failed") + (error == null ? "" : "：" + error));
                        }
                    }
                });
            }
        });
    }
}
