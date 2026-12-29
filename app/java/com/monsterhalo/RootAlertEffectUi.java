package com.monsterhalo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** Root 通知/来电：当场新建/编辑一个 Custom Plus，并调速度、时长、亮度。 */
final class RootAlertEffectUi {
    private static final String[] LAMP_NAMES = {"左上", "右上", "左下", "右下"};
    private static final int[] LAMP_ORDER = {1, 0, 2, 3};

    private static abstract class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar s) {}
        @Override public void onStopTrackingTouch(SeekBar s) {}
    }

    private RootAlertEffectUi() {
    }

    static void open(final Activity a, final AlertConfig.Effect effect,
                     final String title, final Runnable onChanged) {
        if (a == null || effect == null) return;
        final int[][] shape = new int[4][5];
        boolean ok = RootPlus.parseShape(effect.rootShape, shape);
        if (!ok && effect.rootPlusSlot >= 0) {
            ok = RootPlus.parseShape(RootPlus.shapeOf(a, effect.rootPlusSlot), shape);
        }
        if (!ok) {
            for (int i = 0; i < 4; i++) {
                shape[i][0] = 32; shape[i][1] = 15; shape[i][2] = 32;
                shape[i][3] = 21; shape[i][4] = 0;
            }
        }
        SharedPreferences halo = a.getSharedPreferences("halo", 0);
        final int[] cols = new int[4];
        final int[] rootBright = new int[4];
        for (int i = 0; i < 4; i++) {
            cols[i] = halo.getInt("p" + i, BinderService.DEFAULT_COLORS[i]);
            rootBright[i] = halo.getInt("b" + i, 100);
        }
        final Ui ui = new Ui(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(4));

        final HaloPreview pv = new HaloPreview(a);
        pv.setCustomShape(shape);
        pv.setState(cols, rootBright, 32, Math.max(300, effect.rootSpeedMs), 0);
        box.addView(pv, new LinearLayout.LayoutParams(-1, ui.dp(140)));

        final EditText nameInput = new EditText(a);
        nameInput.setSingleLine(true);
        nameInput.setText(effect.name == null ? title : effect.name);
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(Lang.tr("光效名字"));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        box.addView(nameInput, ui.lp(-1, -2, 8, 4));

        final int initialDurSec = Math.max(1, Math.min(15,
                effect.durationMs > 0 ? (int) (effect.durationMs / 1000L) : 6));
        final SeekBar speedBar = ui.slider(2900,
                Math.max(0, Math.min(2900, Math.max(100, effect.rootSpeedMs) - 100)),
                Lang.tr("速度"));
        final TextView speedVal = ui.text(String.format(Locale.CHINA,
                Lang.tr("一圈 %.1f 秒"), Math.max(100, effect.rootSpeedMs) / 1000f),
                11.5f, Ui.SUB);
        speedBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                speedVal.setText(String.format(Locale.CHINA,
                        Lang.tr("一圈 %.1f 秒"), (progress + 100) / 1000f));
                pv.setCustomShape(shape);
                pv.setState(cols, rootBright, 32, progress + 100, 0);
            }
        });
        box.addView(speedVal, ui.lp(-1, -2, 4, 4));
        box.addView(speedBar, ui.lp(-1, -2, 0, 0));

        final SeekBar durationBar = ui.slider(14, initialDurSec - 1, Lang.tr("时长"));
        final TextView durationVal = ui.text(Lang.tr("时长 ") + initialDurSec + Lang.tr(" 秒"),
                11.5f, Ui.SUB);
        durationBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                durationVal.setText(Lang.tr("时长 ") + (progress + 1) + Lang.tr(" 秒"));
            }
        });
        box.addView(durationVal, ui.lp(-1, -2, 4, 4));
        box.addView(durationBar, ui.lp(-1, -2, 0, 0));

        final SeekBar brightBar = ui.slider(99,
                Math.max(0, Math.min(99, effect.rootBrightness - 1)), Lang.tr("亮度"));
        final TextView brightVal = ui.text(Lang.tr("亮度 ") + effect.rootBrightness + "%",
                11.5f, Ui.SUB);
        brightBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                brightVal.setText(Lang.tr("亮度 ") + (progress + 1) + "%");
                for (int i = 0; i < 4; i++) rootBright[i] = progress + 1;
                pv.setCustomShape(shape);
                pv.setState(cols, rootBright, 32, speedBar.getProgress() + 100, 0);
            }
        });
        box.addView(brightVal, ui.lp(-1, -2, 4, 4));
        box.addView(brightBar, ui.lp(-1, -2, 0, 0));

        TextView envTitle = ui.text(Lang.tr("亮度曲线（四颗灯共用，按比例分配周期）"), 12f, Ui.SUB);
        box.addView(envTitle, ui.lp(-1, -2, 4, 6));
        final String[] envNames = {Lang.tr("亮起"), Lang.tr("保持"), Lang.tr("熄灭"), Lang.tr("等待")};
        final SeekBar[] envBars = new SeekBar[4];
        final TextView[] envVals = new TextView[4];
        final SeekBar[] phaseBars = new SeekBar[4];
        final TextView[] phaseVals = new TextView[4];
        for (int j = 0; j < 4; j++) {
            final int idx = j;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView lab = ui.text(envNames[j], 12f, Ui.TEXT);
            row.addView(lab, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final TextView val = ui.text(shape[0][j] + "%", 12f, Ui.SUB);
            row.addView(val, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final SeekBar bar = ui.slider(100, Math.max(0, Math.min(100, shape[0][idx])), envNames[j]);
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    for (int i = 0; i < 4; i++) shape[i][idx] = progress;
                    val.setText(progress + "%");
                    pv.setCustomShape(shape);
                    pv.setState(cols, rootBright, 32, speedBar.getProgress() + 100, 0);
                }
            });
            row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row, ui.lp(-1, -2, 2, 0));
            envBars[j] = bar;
            envVals[j] = val;
        }

        LinearLayout tplRow = new LinearLayout(a);
        tplRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] tplNames = {Lang.tr("呼吸"), Lang.tr("彗星"), Lang.tr("方波"), Lang.tr("涟漪")};
        final int[][] tplEnv = {{32, 15, 32, 21}, {4, 6, 32, 58}, {20, 50, 20, 50}, {6, 6, 12, 76}};
        final int[][] tplOff = {{0, 0, 0, 0}, {0, 0, 0, 0}, {0, 0, 0, 0}, {0, 13, 25, 38}};
        for (int t = 0; t < tplNames.length; t++) {
            final int ti = t;
            TextView chip = ui.chip(tplNames[t], false);
            chip.setTextSize(11.5f);
            chip.setOnClickListener(v -> {
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 4; j++) shape[i][j] = tplEnv[ti][j];
                    shape[i][4] = tplOff[ti][i];
                }
                for (int j = 0; j < 4; j++) {
                    envBars[j].setProgress(shape[0][j]);
                    envVals[j].setText(shape[0][j] + "%");
                }
                for (int q = 0; q < 4; q++) {
                    int di = LAMP_ORDER[q];
                    phaseBars[q].setProgress(shape[di][4]);
                    phaseVals[q].setText(shape[di][4] + "%");
                }
                pv.setCustomShape(shape);
                pv.setState(cols, rootBright, 32, speedBar.getProgress() + 100, 0);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = t == 0 ? 0 : ui.dp(5);
            tplRow.addView(chip, lp);
        }
        box.addView(tplRow, ui.lp(-1, -2, 6, 2));

        TextView phaseTitle = ui.text(Lang.tr("相位（每颗灯错开多少周期）"), 12f, Ui.SUB);
        box.addView(phaseTitle, ui.lp(-1, -2, 4, 4));
        for (int i = 0; i < 4; i++) {
            final int dataIdx = LAMP_ORDER[i];
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView lab = ui.text(Lang.tr(LAMP_NAMES[dataIdx]), 12f, Ui.TEXT);
            row.addView(lab, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final TextView val = ui.text(shape[dataIdx][4] + "%", 12f, Ui.SUB);
            row.addView(val, new LinearLayout.LayoutParams(ui.dp(44), -2));
            final SeekBar bar = ui.slider(100,
                    Math.max(0, Math.min(100, shape[dataIdx][4])),
                    Lang.tr(LAMP_NAMES[dataIdx]) + " " + Lang.tr("相位"));
            bar.setOnSeekBarChangeListener(new SimpleSeek() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    shape[dataIdx][4] = progress;
                    val.setText(progress + "%");
                    pv.setCustomShape(shape);
                    pv.setState(cols, rootBright, 32, speedBar.getProgress() + 100, 0);
                }
            });
            row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(row, ui.lp(-1, -2, 2, 0));
            phaseBars[i] = bar;
            phaseVals[i] = val;
        }

        LinearLayout phaseQuick = new LinearLayout(a);
        phaseQuick.setOrientation(LinearLayout.HORIZONTAL);
        String[] qNames = {Lang.tr("同相"), Lang.tr("依次"), Lang.tr("交替"), Lang.tr("反向")};
        final int[][] qOff = {{0, 0, 0, 0}, {0, 25, 50, 75}, {0, 50, 0, 50}, {0, 75, 50, 25}};
        for (int q = 0; q < qNames.length; q++) {
            final int qi = q;
            TextView chip = ui.chip(qNames[q], false);
            chip.setTextSize(11.5f);
            chip.setOnClickListener(v -> {
                for (int i = 0; i < 4; i++) shape[i][4] = qOff[qi][i];
                for (int k = 0; k < 4; k++) {
                    int di = LAMP_ORDER[k];
                    phaseBars[k].setProgress(shape[di][4]);
                    phaseVals[k].setText(shape[di][4] + "%");
                }
                pv.setCustomShape(shape);
                pv.setState(cols, rootBright, 32, speedBar.getProgress() + 100, 0);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(34), 1f);
            lp.leftMargin = q == 0 ? 0 : ui.dp(5);
            phaseQuick.addView(chip, lp);
        }
        box.addView(phaseQuick, ui.lp(-1, -2, 6, 2));

        ScrollView sv = new ScrollView(a);
        sv.addView(box, new LinearLayout.LayoutParams(-1, -2));
        final AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        d.show();
        Ui.applyDialogBlur(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            for (int i = 0; i < 4; i++) {
                if (shape[i][0] + shape[i][1] + shape[i][2] + shape[i][3] <= 0) {
                    Toast.makeText(a, Lang.tr("亮起+保持+熄灭+等待不能全为 0"), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            String n = nameInput.getText().toString().trim();
            effect.name = n.length() == 0 ? title : n;
            effect.rootShape = RootPlus.formatShape(shape);
            effect.rootPlusSlot = -1;
            effect.rootSpeedMs = speedBar.getProgress() + 100;
            effect.durationMs = (durationBar.getProgress() + 1) * 1000L;
            effect.rootBrightness = brightBar.getProgress() + 1;
            if (onChanged != null) onChanged.run();
            d.dismiss();
        });
    }
}
