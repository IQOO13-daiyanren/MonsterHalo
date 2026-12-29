package com.monsterhalo;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Root 通知/来电编辑器：选择自定义 Plus 槽位，并调本提醒的速度、时长、亮度。 */
final class RootAlertEffectUi {
    private RootAlertEffectUi() {
    }

    static void open(final Activity a, final AlertConfig.Effect effect,
                     final String title, final Runnable onChanged) {
        if (a == null || effect == null) return;
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            if (RootPlus.exists(a, i)) slots.add(Integer.valueOf(i));
        }
        if (slots.isEmpty()) {
            Toast.makeText(a, Lang.t(
                    "请先在 Root 主页的「自定义 Plus」里创建一个灯效",
                    "Create a Custom Plus effect on the Root home screen first"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (effect.rootPlusSlot < 0 || !RootPlus.exists(a, effect.rootPlusSlot)) {
            effect.rootPlusSlot = slots.get(0).intValue();
        }
        final Ui ui = new Ui(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);

        final TextView slotValue = ui.text(RootPlus.name(a, effect.rootPlusSlot), 13f, Ui.TEXT);
        slotValue.setGravity(Gravity.CENTER);
        slotValue.setBackground(ui.round(Ui.INSET, 10));
        slotValue.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        slotValue.setOnClickListener(v -> {
            String[] names = new String[slots.size()];
            for (int i = 0; i < slots.size(); i++) {
                names[i] = RootPlus.name(a, slots.get(i).intValue());
            }
            new AlertDialog.Builder(a)
                    .setTitle(Lang.t("选择自定义 Plus", "Choose Custom Plus"))
                    .setItems(names, (d, which) -> {
                        effect.rootPlusSlot = slots.get(which).intValue();
                        slotValue.setText(RootPlus.name(a, effect.rootPlusSlot));
                    })
                    .setNegativeButton(Lang.t("取消", "Cancel"), null)
                    .show();
        });
        box.addView(ui.label(Lang.t("灯效来源", "Effect source")), ui.lp(-1, -2, 4, 4));
        box.addView(slotValue, ui.lp(-1, ui.dp(42), 4, 8));

        final TextView speedValue = ui.text("", 12f, Ui.SUB);
        SeekBar speedBar = ui.slider(2900, Math.max(0, Math.min(2900, effect.rootSpeedMs - 100)),
                Lang.t("速度", "Speed"));
        speedValue.setText(String.format(Locale.US, Lang.t("一圈 %.1f 秒", "%.1f s per loop"),
                effect.rootSpeedMs / 1000f));
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                speedValue.setText(String.format(Locale.US,
                        Lang.t("一圈 %.1f 秒", "%.1f s per loop"), (progress + 100) / 1000f));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(speedValue, ui.lp(-1, -2, 4, 0));
        box.addView(speedBar, ui.lp(-1, -2, 0, 0));

        int durSec = effect.durationMs > 0 ? (int) (effect.durationMs / 1000L) : 6;
        durSec = Math.max(1, Math.min(15, durSec));
        final TextView durationValue = ui.text("", 12f, Ui.SUB);
        final int finalDurSec = durSec;
        SeekBar durationBar = ui.slider(14, durSec - 1, Lang.t("时长", "Duration"));
        durationValue.setText(Lang.t("时长 ", "Duration ") + finalDurSec + Lang.t(" 秒", " s"));
        durationBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                durationValue.setText(Lang.t("时长 ", "Duration ") + (progress + 1) + Lang.t(" 秒", " s"));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(durationValue, ui.lp(-1, -2, 4, 8));
        box.addView(durationBar, ui.lp(-1, -2, 0, 0));

        final TextView brightValue = ui.text("", 12f, Ui.SUB);
        SeekBar brightBar = ui.slider(99, Math.max(0, Math.min(99, effect.rootBrightness - 1)),
                Lang.t("亮度", "Brightness"));
        brightValue.setText(Lang.t("亮度 ", "Brightness ") + effect.rootBrightness + "%");
        brightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                brightValue.setText(Lang.t("亮度 ", "Brightness ") + (progress + 1) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(brightValue, ui.lp(-1, -2, 4, 8));
        box.addView(brightBar, ui.lp(-1, -2, 0, 0));

        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(Lang.t("保存", "Save"), (d, w) -> {
                    if (effect.rootPlusSlot < 0 || !RootPlus.exists(a, effect.rootPlusSlot)) {
                        Toast.makeText(a, Lang.t("请选择自定义 Plus", "Choose a Custom Plus"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    effect.rootSpeedMs = speedBar.getProgress() + 100;
                    effect.durationMs = (durationBar.getProgress() + 1) * 1000L;
                    effect.rootBrightness = brightBar.getProgress() + 1;
                    if (onChanged != null) onChanged.run();
                })
                .setNegativeButton(Lang.t("取消", "Cancel"), null)
                .show();
    }
}
