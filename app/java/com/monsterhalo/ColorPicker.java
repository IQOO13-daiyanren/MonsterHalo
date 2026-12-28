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

        wheel = new HueWheel(ctx);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        wlp.topMargin = dp(12);
        root.addView(wheel, wlp);
        wheel.setColor(initial);
        wheel.setOnHue(c -> {
            // 色轮按满明度算色相/浓淡；这里把滑块的明度还回去，
            // 否则调过明度后一碰色轮颜色就会“变亮”。
            Color.colorToHSV(c, hsvScratch);
            hsvScratch[2] = currentVal[0] / 100f;
            curColor = Color.HSVToColor(hsvScratch);
            setPreview(curColor);
        });

        TextView valLabel = ui.text(Lang.tr("明度 ") + currentVal[0] + "%", 12f, Ui.SUB);
        valLabel.setPadding(0, dp(12), 0, 0);
        root.addView(valLabel);

        SeekBar valBar = ui.slider(95, currentVal[0] - 5, Lang.tr("明度"));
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
