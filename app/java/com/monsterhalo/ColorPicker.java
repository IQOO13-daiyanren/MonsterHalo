package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** 独立调色盘弹窗：不受外层 ScrollView 干扰，色轮触摸完整。 */
public class ColorPicker extends Dialog {

    public interface OnPick { void onPick(int color); }
    public interface OnOff { void onOff(); }

    private final Ui ui;
    private final HueWheel wheel;
    private final TextView preview;
    private int curColor;
    private GradientDrawable previewBg;
    private long lastHaptic;
    private final float[] hsvScratch = new float[3];

    public ColorPicker(Context ctx, int initial, boolean lampOff, OnPick cb, OnOff offCb) {
        super(ctx, R.style.Theme_MonsterHalo_DialogPanel);
        ui = new Ui(ctx);
        curColor = initial;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(28));
        root.setBackground(null);

        TextView title = ui.text(Lang.tr("调色盘"), 24f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        title.setLetterSpacing(-0.025f);
        Ui.gradient(title, new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        root.addView(title);

        preview = new TextView(ctx);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        plp.topMargin = dp(14);
        root.addView(preview, plp);
        setPreview(initial);

        float[] initHsv = new float[3];
        Color.colorToHSV(initial, initHsv);
        final int[] currentVal = {Math.max(5, Math.min(100, Math.round(initHsv[2] * 100f)))};

        LinearLayout tabs = new LinearLayout(ctx);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        TextView wheelTab = ui.chip(Lang.tr("色轮"), true);
        TextView paletteTab = ui.chip(Lang.tr("色板"), false);
        final TextView whiteChip = ui.chip(Lang.tr("白色"), false);
        wheelTab.setGravity(Gravity.CENTER);
        paletteTab.setGravity(Gravity.CENTER);
        whiteChip.setGravity(Gravity.CENTER);
        ui.styleChip(wheelTab, true);
        ui.styleChip(paletteTab, false);
        ui.styleChip(whiteChip, false);
        tabs.addView(wheelTab, new LinearLayout.LayoutParams(0, dp(38), 1f));
        tabs.addView(paletteTab, new LinearLayout.LayoutParams(0, dp(38), 1f));
        tabs.addView(whiteChip, new LinearLayout.LayoutParams(0, dp(38), 1f));
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        tabsLp.topMargin = dp(12);
        root.addView(tabs, tabsLp);

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout wheelPage = new LinearLayout(ctx);
        wheelPage.setOrientation(LinearLayout.VERTICAL);
        LinearLayout palettePage = new LinearLayout(ctx);
        palettePage.setOrientation(LinearLayout.VERTICAL);
        palettePage.setVisibility(android.view.View.GONE);
        content.addView(wheelPage, new LinearLayout.LayoutParams(-1, 0, 1f));
        content.addView(palettePage, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        contentLp.topMargin = dp(12);
        root.addView(content, contentLp);

        wheel = new HueWheel(ctx);
        wheelPage.addView(wheel, new LinearLayout.LayoutParams(-1, 0, 1f));
        wheel.setColor(initial);
        wheel.setOnHue(c -> {
            // 色轮按满明度算色相/浓淡；这里把滑块的明度还回去，
            // 否则调过明度后一碰色轮颜色就会“变亮”。
            Color.colorToHSV(c, hsvScratch);
            hsvScratch[2] = currentVal[0] / 100f;
            curColor = Color.HSVToColor(hsvScratch);
            setPreview(curColor);
        });

        final TextView valLabel = ui.text(Lang.tr("明度 ") + currentVal[0] + "%", 12f, Ui.SUB);
        valLabel.setPadding(0, dp(12), 0, 0);
        root.addView(valLabel);

        final SeekBar valBar = ui.slider(95, currentVal[0] - 5, Lang.tr("明度"));
        if (Build.VERSION.SDK_INT >= 30) {
            valBar.setStateDescription(Lang.tr("明度 ") + currentVal[0] + "%");
        }
        valBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = p + 5;
                currentVal[0] = v;
                valLabel.setText(Lang.tr("明度 ") + v + "%");
                if (Build.VERSION.SDK_INT >= 30) s.setStateDescription(Lang.tr("明度 ") + v + "%");
                Color.colorToHSV(curColor, hsvScratch);
                hsvScratch[2] = v / 100f;
                curColor = Color.HSVToColor(hsvScratch);
                setPreview(curColor);
                if (fromUser) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastHaptic >= 100L) {
                        lastHaptic = now;
                        Haptics.tap(ctx, Haptics.LIGHT);
                    }
                }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(valBar);


        final int[] paletteColors = {
                0xFFFF1744, 0xFFFF6D00, 0xFFFFD600, 0xFF7CFF00,
                0xFF00E676, 0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF,
                0xFFD500F9, 0xFFFF4081, 0xFF00FFCC, 0xFF00B0FF,
                0xFF304FFE, 0xFF9C27FF, 0xFFFF4FA3, 0xFF00BCD4,
                0xFFFFC107, 0xFFFF9100, 0xFF8D6E63, 0xFF795548,
                0xFFB0BEC5, 0xFF000000, 0xFFFFFFFF, 0xFF00E676
        };
        LinearLayout palette = new LinearLayout(ctx);
        palette.setOrientation(LinearLayout.VERTICAL);
        palette.setGravity(Gravity.CENTER);
        for (int start = 0; start < paletteColors.length; start += 6) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 6 && start + c < paletteColors.length; c++) {
                final int color = paletteColors[start + c];
                TextView cell = new TextView(ctx);
                cell.setBackground(ui.round(color, dp(10)));
                cell.setContentDescription(Lang.tr("色板颜色"));
                cell.setOnClickListener(v -> {
                    curColor = color;
                    Color.colorToHSV(color, hsvScratch);
                    int bv = Math.max(5, Math.min(100,
                            Math.round(hsvScratch[2] * 100f)));
                    currentVal[0] = bv;
                    valBar.setProgress(bv - 5);
                    valLabel.setText(Lang.tr("明度 ") + bv + "%");
                    wheel.setColor(color);
                    setPreview(curColor);
                });
                LinearLayout.LayoutParams cellLp =
                        new LinearLayout.LayoutParams(0, dp(42), 1f);
                if (c > 0) cellLp.leftMargin = dp(4);
                row.addView(cell, cellLp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(42));
            rowLp.topMargin = start == 0 ? 0 : dp(6);
            palette.addView(row, rowLp);
        }
        palettePage.addView(palette, new LinearLayout.LayoutParams(-1, -2));
        palettePage.addView(ui.text(Lang.tr("选一个颜色，再用下面的明度调深浅"),
                11f, Ui.SUB), new LinearLayout.LayoutParams(-1, -2));

        wheelTab.setOnClickListener(v -> {
            wheelPage.setVisibility(android.view.View.VISIBLE);
            palettePage.setVisibility(android.view.View.GONE);
            ui.styleChip(wheelTab, true);
            ui.styleChip(paletteTab, false);
        });
        paletteTab.setOnClickListener(v -> {
            wheelPage.setVisibility(android.view.View.GONE);
            palettePage.setVisibility(android.view.View.VISIBLE);
            ui.styleChip(wheelTab, false);
            ui.styleChip(paletteTab, true);
        });
        whiteChip.setOnClickListener(v -> {
            curColor = 0xFFFFFFFF;
            currentVal[0] = 100;
            valBar.setProgress(95);
            valLabel.setText(Lang.tr("明度 100%"));
            wheel.setColor(0xFFFFFFFF);
            setPreview(curColor);
        });

        // Binder 模式暂不支持逐灯关闭（官方 JSON 的 ledMask 尚未验证），
        // 没有回调时直接不展示这个按钮，避免出现按了没反应的假功能。
        if (offCb != null) {
            TextView offBtn = ui.chip(lampOff ? Lang.tr("打开此灯") : Lang.tr("关闭此灯"), false);
            offBtn.setTextColor(lampOff ? Ui.PINK : Ui.TEXT);
            offBtn.setTextSize(15);
            offBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams offLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
            offLp.topMargin = dp(10);
            root.addView(offBtn, offLp);
            Fx.pressable(offBtn, Haptics.LIGHT);
            offBtn.setOnClickListener(v -> {
                offCb.onOff();
                dismiss();
            });
        }

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        blp.topMargin = dp(16);
        root.addView(btnRow, blp);

        TextView cancel = ui.chip(Lang.tr("取消"), false);
        cancel.setTextColor(Ui.SUB);
        cancel.setTextSize(15);
        cancel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        clp.rightMargin = dp(8);
        btnRow.addView(cancel, clp);
        cancel.setOnClickListener(v -> dismiss());
        Fx.pressable(cancel, Haptics.LIGHT);

        TextView ok = ui.chip(Lang.tr("确定"), true);
        ok.setTextSize(15);
        ok.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        olp.leftMargin = dp(8);
        btnRow.addView(ok, olp);
        Fx.pressable(ok, Haptics.LIGHT);
        ok.setOnClickListener(v -> {
            if (cb != null) cb.onPick(curColor);
            dismiss();
        });

        setContentView(root);
        Window w = getWindow();
        if (w != null) {
            w.setWindowAnimations(R.style.MonsterDialogAnim);
            int sw = ctx.getResources().getDisplayMetrics().widthPixels;
            int sh = ctx.getResources().getDisplayMetrics().heightPixels;
            w.setLayout((int) (sw * 0.92f), (int) (sh * 0.82f));
        }
    }

    @Override
    public void show() {
        super.show();
        Ui.applyDialogBlur(this);
    }

    private void setPreview(int c) {
        if (previewBg == null) {
            previewBg = round(c, dp(14));
            previewBg.setStroke(dp(1), Ui.LINE);
            preview.setBackground(previewBg);
        } else {
            previewBg.setColor(c);
        }
    }

    private int dp(float v) {
        return Math.round(getContext().getResources().getDisplayMetrics().density * v);
    }

    private static android.graphics.drawable.GradientDrawable round(int color, int r) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }
}
