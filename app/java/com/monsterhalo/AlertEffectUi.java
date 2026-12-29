package com.monsterhalo;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 通知/来电灯效编辑：直接复用自制光效的多段编辑面板。 */
final class AlertEffectUi {
    private interface IntSetter { void set(int v); }

    private AlertEffectUi() {
    }

    static void open(final Activity a, final AlertConfig.Effect effect,
                     final String title, final Runnable onChanged) {
        List<BinderCustom.Segment> segs = BinderCustom.parseSpec(effect.spec);
        BinderCustom.Template working = new BinderCustom.Template();
        working.name = effect.name == null || effect.name.length() == 0
                ? title : effect.name;
        working.segs = segs.isEmpty()
                ? BinderCustom.newTemplate(BinderService.DEFAULT_COLORS).segs : segs;
        open(a, effect, title, onChanged, working);
    }

    private static void open(final Activity a, final AlertConfig.Effect effect,
                             final String title, final Runnable onChanged,
                             final BinderCustom.Template working) {
        final Ui ui = new Ui(a);
        final AlertDialog[] holder = new AlertDialog[1];
        final int[] fallbackColors = working.segs.isEmpty()
                ? BinderService.DEFAULT_COLORS.clone()
                : BinderEffect.copyColors(working.segs.get(0).colors);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(4));

        final HaloPreview pv = new HaloPreview(a);
        box.addView(pv, new LinearLayout.LayoutParams(-1, ui.dp(140)));
        refreshPreview(pv, working, fallbackColors);

        final EditText nameInput = new EditText(a);
        nameInput.setSingleLine(true);
        nameInput.setText(working.name);
        nameInput.setSelectAllOnFocus(true);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        nameInput.setHint(Lang.tr("光效名字"));
        nameInput.setHintTextColor(Ui.FAINT);
        nameInput.setTextSize(14f);
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        nameInput.setBackground(ui.round(Ui.INSET, 10));
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int ac) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                working.name = s.toString().trim();
            }
        });
        box.addView(nameInput, ui.lp(-1, -2, 6, 4));

        final EditText[] periodInputs = new EditText[working.segs.size()];
        final EditText[] countInputs = new EditText[working.segs.size()];
        final EditText[] brightInputs = new EditText[working.segs.size()];

        int initialSec = effect.durationMs > 0
                ? (int) (effect.durationMs / 1000L)
                : (int) Math.round(computedMs(working) / 1000.0);
        initialSec = Math.max(1, Math.min(15, initialSec));
        LinearLayout durationRow = new LinearLayout(a);
        durationRow.setOrientation(LinearLayout.HORIZONTAL);
        durationRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView durationLabel = ui.text(Lang.tr("提醒时长"), 12f, Ui.TEXT);
        durationRow.addView(durationLabel, new LinearLayout.LayoutParams(ui.dp(64), -2));
        final SeekBar durationBar = new SeekBar(a);
        durationBar.setMax(14);
        durationBar.setProgress(initialSec - 1);
        final TextView durationValue = ui.text(initialSec + Lang.t(" 秒", " s"), 12f, Ui.SUB);
        durationBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                durationValue.setText((progress + 1) + Lang.t(" 秒", " s"));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        durationRow.addView(durationBar, new LinearLayout.LayoutParams(0, -2, 1f));
        durationRow.addView(durationValue, new LinearLayout.LayoutParams(ui.dp(52), -2));
        box.addView(durationRow, ui.lp(-1, -2, 6, 0));
        box.addView(ui.text(Lang.t("超过单段时长会自动循环", "Loops automatically beyond one stage"),
                10f, Ui.FAINT), ui.lp(-1, -2, 0, 0));

        final int[] basePeriods = new int[working.segs.size()];
        for (int i = 0; i < working.segs.size(); i++) {
            basePeriods[i] = working.segs.get(i).periodMs;
        }
        final int baseFirst = basePeriods.length == 0 ? 1000 : basePeriods[0];
        LinearLayout speedRow = new LinearLayout(a);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView speedLabel = ui.text(Lang.tr("速度"), 12f, Ui.TEXT);
        speedRow.addView(speedLabel, new LinearLayout.LayoutParams(ui.dp(64), -2));
        final SeekBar speedBar = new SeekBar(a);
        speedBar.setMax(2900);
        speedBar.setProgress(Math.max(0, Math.min(2900, baseFirst - 100)));
        final TextView speedValue = ui.text(formatPeriod(baseFirst), 12f, Ui.SUB);
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int target = progress + 100;
                speedValue.setText(formatPeriod(target));
                for (int i = 0; i < working.segs.size(); i++) {
                    int p = (int) Math.round(basePeriods[i] * (double) target / Math.max(1, baseFirst));
                    p = Math.max(100, Math.min(3000, p));
                    working.segs.get(i).periodMs = p;
                    if (i < periodInputs.length && periodInputs[i] != null) {
                        periodInputs[i].setText(String.valueOf(p));
                    }
                }
                refreshPreview(pv, working, fallbackColors);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        speedRow.addView(speedBar, new LinearLayout.LayoutParams(0, -2, 1f));
        speedRow.addView(speedValue, new LinearLayout.LayoutParams(ui.dp(82), -2));
        box.addView(speedRow, ui.lp(-1, -2, 6, 4));

        for (int si = 0; si < working.segs.size(); si++) {
            final int segIdx = si;
            final BinderCustom.Segment seg = working.segs.get(si);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            card.setBackground(ui.round(Ui.INSET, 12));

            LinearLayout head = new LinearLayout(a);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView header = ui.text(Lang.tr("段 ") + (si + 1), 12.5f, Ui.TEXT);
            header.setTypeface(Ui.MEDIUM);
            head.addView(header, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView dur = ui.text("", 10f, Ui.SUB);
            head.addView(dur);
            if (working.segs.size() > 1) {
                TextView del = ui.text(Lang.tr("删段"), 11f, Ui.SUB);
                del.setPadding(ui.dp(8), ui.dp(4), ui.dp(2), ui.dp(4));
                del.setOnClickListener(v -> {
                    working.segs.remove(segIdx);
                    if (holder[0] != null) holder[0].dismiss();
                    open(a, effect, title, onChanged, working);
                });
                head.addView(del);
            }
            card.addView(head);

            int[][] kindRows = {{0, 1, 2, 3}, {4, 5, 6}};
            final TextView[] kindChips = new TextView[7];
            for (int[] kr : kindRows) {
                LinearLayout oneRow = new LinearLayout(a);
                oneRow.setOrientation(LinearLayout.HORIZONTAL);
                for (int k : kr) {
                    final int kind = k;
                    TextView chip = ui.chip(BinderCustom.kindName(k), false);
                    chip.setTextSize(10.5f);
                    chip.setPadding(ui.dp(2), 0, ui.dp(2), 0);
                    kindChips[k] = chip;
                    ui.styleChip(chip, seg.kind == k);
                    chip.setOnClickListener(v -> {
                        seg.kind = kind;
                        for (int q = 0; q < 7; q++) ui.styleChip(kindChips[q], seg.kind == q);
                        refreshPreview(pv, working, fallbackColors);
                    });
                    LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, ui.dp(32), 1f);
                    klp.leftMargin = k == kr[0] ? 0 : ui.dp(4);
                    oneRow.addView(chip, klp);
                }
                card.addView(oneRow, ui.lp(-1, -2, 4, 3));
            }

            LinearLayout colorRow = new LinearLayout(a);
            colorRow.setOrientation(LinearLayout.HORIZONTAL);
            colorRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView cLab = ui.text(Lang.tr("四色"), 10.5f, Ui.SUB);
            colorRow.addView(cLab, new LinearLayout.LayoutParams(ui.dp(34), -2));
            for (int j = 0; j < 4; j++) {
                final int ci = j;
                final TextView sw = new TextView(a);
                sw.setBackground(ui.round(seg.colors[j], 8));
                sw.setContentDescription(Lang.tr("第") + (j + 1) + Lang.tr("灯颜色"));
                sw.setOnClickListener(v -> {
                    ColorPicker picker = new ColorPicker(a, seg.colors[ci], false, c -> {
                        seg.colors[ci] = 0xFF000000 | (c & 0x00FFFFFF);
                        sw.setBackground(ui.round(seg.colors[ci], 8));
                        refreshPreview(pv, working, fallbackColors);
                    }, null);
                    picker.show();
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ui.dp(30), 1f);
                clp.leftMargin = j == 0 ? 0 : ui.dp(4);
                colorRow.addView(sw, clp);
            }
            card.addView(colorRow, ui.lp(-1, -2, 4, 4));

            LinearLayout numHead = new LinearLayout(a);
            numHead.setOrientation(LinearLayout.HORIZONTAL);
            String[] nl = {Lang.tr("周期ms"), Lang.tr("次数"), Lang.tr("亮度")};
            for (int j = 0; j < 3; j++) {
                TextView l = ui.text(nl[j], 9f, Ui.FAINT);
                l.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j > 0) llp.leftMargin = ui.dp(4);
                numHead.addView(l, llp);
            }
            card.addView(numHead, ui.lp(-1, -2, 4, 0));

            LinearLayout numRow = new LinearLayout(a);
            numRow.setOrientation(LinearLayout.HORIZONTAL);
            final EditText pInput = numberInput(a, ui, "100-3000", seg.periodMs, 4);
            final EditText nInput = numberInput(a, ui, "1-50", seg.count, 2);
            final EditText bInput = numberInput(a, ui, "1-100", seg.brightness, 3);
            periodInputs[si] = pInput;
            countInputs[si] = nInput;
            brightInputs[si] = bInput;
            Runnable refreshDur = () -> {
                dur.setText(String.format(Locale.CHINA, Lang.tr("%.1f 秒"),
                        seg.periodMs * seg.count / 1000f));
                refreshPreview(pv, working, fallbackColors);
            };
            bindInt(pInput, 100, 3000, v -> seg.periodMs = v, refreshDur);
            bindInt(nInput, 1, 50, v -> seg.count = v, refreshDur);
            bindInt(bInput, 1, 100, v -> seg.brightness = v, refreshDur);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            nlp.leftMargin = ui.dp(4);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ui.dp(36), 1f);
            blp.leftMargin = ui.dp(4);
            numRow.addView(pInput, plp);
            numRow.addView(nInput, nlp);
            numRow.addView(bInput, blp);
            card.addView(numRow, ui.lp(-1, -2, 4, 4));
            dur.setText(String.format(Locale.CHINA, Lang.tr("%.1f 秒"),
                    seg.periodMs * seg.count / 1000f));

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
            cardLp.topMargin = ui.dp(8);
            box.addView(card, cardLp);
        }

        if (working.segs.size() < BinderCustom.MAX_SEGMENTS) {
            TextView addSeg = ui.chip(Lang.tr("＋添加一段"), false);
            addSeg.setTextSize(11.5f);
            addSeg.setOnClickListener(v -> {
                BinderCustom.Segment ns = new BinderCustom.Segment();
                ns.colors = BinderEffect.copyColors(fallbackColors);
                working.segs.add(ns);
                if (holder[0] != null) holder[0].dismiss();
                open(a, effect, title, onChanged, working);
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, ui.dp(34));
            alp.topMargin = ui.dp(8);
            box.addView(addSeg, alp);
        }

        ScrollView sv = new ScrollView(a);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        final AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton(Lang.tr("保存"), null)
                .setNegativeButton(Lang.tr("取消"), null)
                .create();
        holder[0] = d;
        d.show();
        Ui.applyDialogBlur(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (working.segs.isEmpty()) {
                Toast.makeText(a, Lang.tr("至少保留一段"), Toast.LENGTH_SHORT).show();
                return;
            }
            for (int i = 0; i < working.segs.size(); i++) {
                Integer p = parseSmallInt(periodInputs[i].getText().toString(), 100, 3000);
                Integer c = parseSmallInt(countInputs[i].getText().toString(), 1, 50);
                Integer b = parseSmallInt(brightInputs[i].getText().toString(), 1, 100);
                if (p == null || c == null || b == null) {
                    Toast.makeText(a, Lang.tr("周期 100–3000ms；次数 1–50；亮度 1–100"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                working.segs.get(i).periodMs = p;
                working.segs.get(i).count = c;
                working.segs.get(i).brightness = b;
            }
            String spec = BinderCustom.formatSpec(working.segs);
            if (BinderCustom.parseSpec(spec).isEmpty()) {
                Toast.makeText(a, Lang.tr("模板数据不合法"), Toast.LENGTH_SHORT).show();
                return;
            }
            effect.spec = spec;
            effect.name = working.name == null || working.name.length() == 0 ? title : working.name;
            effect.durationMs = (durationBar.getProgress() + 1) * 1000L;
            if (onChanged != null) onChanged.run();
            d.dismiss();
        });
    }

    private static void refreshPreview(HaloPreview pv, BinderCustom.Template tpl, int[] fallback) {
        if (pv == null || tpl == null) return;
        if (tpl.segs == null || tpl.segs.isEmpty()) {
            pv.setState(fallback, new int[]{100, 100, 100, 100}, 11, 1000, 0);
            return;
        }
        int[] shown = BinderCustom.previewColors(tpl.segs);
        int b = tpl.segs.get(0).brightness;
        pv.setState(shown, new int[]{b, b, b, b}, BinderCustom.previewMode(tpl.segs),
                BinderCustom.previewPeriod(tpl.segs), 0);
    }

    private static void bindInt(EditText et, final int min, final int max,
                                final IntSetter setter, final Runnable after) {
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                try {
                    int v = Integer.parseInt(s.toString().trim());
                    if (v < min || v > max) return;
                    setter.set(v);
                    if (after != null) after.run();
                } catch (Exception ignored) {
                }
            }
        });
    }

    private static EditText numberInput(Activity a, Ui ui, String hint, int value, int maxLen) {
        EditText et = new EditText(a);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setHint(hint);
        et.setHintTextColor(Ui.FAINT);
        et.setTextSize(11f);
        et.setTextColor(Ui.TEXT);
        et.setGravity(Gravity.CENTER);
        et.setPadding(ui.dp(2), 0, ui.dp(2), 0);
        et.setBackground(ui.round(Ui.INSET, 8));
        et.setText(String.valueOf(value));
        return et;
    }

    private static Integer parseSmallInt(String s, int min, int max) {
        try {
            int v = Integer.parseInt(s == null ? "" : s.trim());
            if (v < min || v > max) return null;
            return v;
        } catch (Exception e) {
            return null;
        }
    }

    private static long computedMs(BinderCustom.Template t) {
        long ms = 0;
        if (t != null && t.segs != null) {
            for (BinderCustom.Segment s : t.segs) {
                ms += (long) Math.max(100, Math.min(3000, s.periodMs))
                        * Math.max(1, Math.min(50, s.count));
            }
        }
        return Math.max(1000L, ms);
    }

    private static String formatPeriod(int ms) {
        return Lang.t("周期 ", "Period ") + String.format(Locale.CHINA, "%.1f", ms / 1000f)
                + Lang.t(" 秒", " s");
    }
}
