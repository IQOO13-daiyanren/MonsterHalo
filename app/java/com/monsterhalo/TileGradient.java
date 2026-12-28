package com.monsterhalo;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 效果模块方块的统一样式：每个模块用自己的代表色做渐变底，用户名只有模块名。 */
final class TileGradient {

    private static final int DARK = 0xFF10131D;

    private TileGradient() {
    }

    /** 压暗原色，保证白色模块名在亮色（白/粉/青）上也能读清。 */
    static int[] prepare(int[] colors) {
        if (colors == null || colors.length == 0) {
            return new int[]{0xFF2A2F3D, 0xFF161A24};
        }
        int n = Math.min(3, colors.length);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            out[i] = Ui.mix(colors[i], DARK, 0.48f);
        }
        return out;
    }

    /** 选中态不换掉模块色，只加亮一点并描白边，保留每个模块自己的渐变识别。 */
    static void apply(LinearLayout cell, int[] colors, float select, Ui ui) {
        if (cell == null) return;
        int[] base = prepare(colors);
        Drawable cur = cell.getBackground();
        GradientDrawable bg;
        if (cur instanceof GradientDrawable) {
            bg = (GradientDrawable) cur;
        } else {
            bg = new GradientDrawable();
            cell.setBackground(bg);
        }
        bg.setCornerRadius(ui.dp(16));
        bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        float k = Math.max(0f, Math.min(1f, select));
        int[] shown = new int[base.length];
        for (int i = 0; i < base.length; i++) {
            shown[i] = Ui.mix(base[i], 0xFFFFFFFF, 0.16f * k);
        }
        bg.setColors(shown);
        int alpha = Math.round(255f * k);
        bg.setStroke(ui.dp(2), (alpha << 24) | 0x00FFFFFF);
        for (int i = 0; i < cell.getChildCount(); i++) {
            if (cell.getChildAt(i) instanceof TextView) {
                ((TextView) cell.getChildAt(i)).setTextColor(0xFFFFFFFF);
            }
        }
    }
}
