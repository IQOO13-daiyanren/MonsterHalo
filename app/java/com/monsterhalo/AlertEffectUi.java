package com.monsterhalo;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.SeekBar;

import java.util.Locale;

/** 通知/来电灯效的样式、颜色、时长编辑。 */
final class AlertEffectUi {
    private AlertEffectUi() {
    }

    static void open(final Activity a, final AlertConfig.Effect effect,
                     final String title, final Runnable onChanged) {
        String[] items = {
                Lang.t("样式：", "Style: ") + AlertConfig.styleLabel(effect.style),
                Lang.t("时长：", "Duration: ") + (effect.durationMs / 1000L) + Lang.t(" 秒", " s"),
                Lang.t("颜色 1：", "Color 1: ") + hex(effect.colors[0]),
                Lang.t("颜色 2：", "Color 2: ") + hex(effect.colors[1]),
                Lang.t("颜色 3：", "Color 3: ") + hex(effect.colors[2]),
                Lang.t("颜色 4：", "Color 4: ") + hex(effect.colors[3])
        };
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setItems(items, (d, which) -> {
                    if (which == 0) chooseStyle(a, effect, onChanged);
                    else if (which == 1) chooseDuration(a, effect, onChanged);
                    else chooseColor(a, effect, which - 2, onChanged);
                })
                .setNegativeButton(Lang.t("完成", "Done"), null)
                .show();
    }

    private static void chooseStyle(final Activity a, final AlertConfig.Effect effect,
                                    final Runnable onChanged) {
        new AlertDialog.Builder(a)
                .setTitle(Lang.t("选择样式", "Choose style"))
                .setSingleChoiceItems(AlertConfig.styleNames(), effect.style,
                        (d, which) -> {
                            effect.style = which;
                            onChanged.run();
                            d.dismiss();
                        })
                .setNegativeButton(Lang.t("取消", "Cancel"), null)
                .show();
    }

    private static void chooseDuration(final Activity a, final AlertConfig.Effect effect,
                                       final Runnable onChanged) {
        final SeekBar sb = new SeekBar(a);
        sb.setMax(14);
        sb.setProgress(Math.max(0, Math.min(14, (int) (effect.durationMs / 1000L) - 1)));
        LinearLayout box = new LinearLayout(a);
        box.setPadding(48, 24, 48, 0);
        box.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a)
                .setTitle(Lang.t("时长（1–15 秒）", "Duration (1–15 s)"))
                .setView(box)
                .setPositiveButton(Lang.t("确定", "OK"), (d, which) -> {
                    effect.durationMs = (sb.getProgress() + 1) * 1000L;
                    onChanged.run();
                })
                .setNegativeButton(Lang.t("取消", "Cancel"), null)
                .show();
    }

    private static void chooseColor(final Activity a, final AlertConfig.Effect effect,
                                    final int index, final Runnable onChanged) {
        new ColorPicker(a, effect.colors[index], false, c -> {
            effect.colors[index] = 0xFF000000 | (c & 0x00FFFFFF);
            onChanged.run();
        }, null).show();
    }

    private static String hex(int color) {
        return String.format(Locale.US, "#%06X", color & 0xFFFFFF);
    }
}
