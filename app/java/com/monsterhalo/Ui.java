package com.monsterhalo;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Monster Halo 的视觉底座：深/浅两套配色、圆角、字体和控件工厂。
 *
 * 跟随系统深浅色：applyTheme() 按 UiMode 切换调色板，深色保持原来的
 * 黑底玻璃卡片，浅色用浅灰底 + 白卡片；主色仍是粉 → 紫 → 青。
 */
public final class Ui {

    // ---- 底色（applyTheme 按系统深浅色切换，深色为原值） ----
    public static int BG      = 0xFF060608;
    public static int CARD    = 0xFF111114;
    public static int CARD_HI = 0xFF1B1B21;
    public static int LINE    = 0x14FFFFFF;   // 8% 白，卡片描边
    public static int DIVIDER = 0x0FFFFFFF;   // 6% 白，分隔线

    // ---- 文字 ----
    public static int TEXT  = 0xFFF2F2F5;
    public static int SUB   = 0xFF8C8C95;
    public static int FAINT = 0xFF565660;

    // ---- 品牌色 ----
    public static int PINK   = 0xFFFF3D8B;
    public static int PURPLE = 0xFFA05CFF;
    public static int CYAN   = 0xFF29E0FF;
    public static int GREEN  = 0xFF3DDC84;

    // ---- 局部底色（公开给 MainActivity 替换硬编码；深色保持原值） ----
    public static int INSET         = 0xFF17171C;  // 输入框 / 内嵌小底
    public static int CHIP_BG       = 0xFF14141A;  // 状态胶囊底
    public static int HAIRLINE      = 0x0AFFFFFF;  // 细描边
    public static int WARN          = 0xFFFFA000;  // 警告琥珀色
    public static int OFFLINE       = 0xFF6B6B75;  // 未连接灰
    public static int TOGGLE_OFF    = 0xFF2B2B33;  // 开关关闭轨道
    public static int SEEK_TRACK    = 0xFF23232A;  // 滑杆轨道
    public static int PREVIEW_BEZEL = 0xFF1A1A1E;  // 预览兜底机身底色
    public static int DIALOG_BG     = 0xFF0D1119;  // 调色盘弹窗底
    public static int SELECT_A      = 0x33FF3D8B;  // 选中效果格渐变起点
    public static int SELECT_B      = 0x33A05CFF;  // 选中效果格渐变终点

    // 仅 Ui 内部使用的可切换色（深色保持原值）。
    private static int CARD_HI_LINE       = 0x22FFFFFF;
    private static int LAMP_HALO_ON       = 0x33FFFFFF;
    private static int LAMP_HALO_OFF      = 0x0AFFFFFF;
    private static int LAMP_RING_ON       = 0xFFFFFFFF;
    private static int LAMP_RING_OFF_ALPHA = 0x55;

    private static boolean dark = true;

    public static final Typeface BLACK  = Typeface.create("sans-serif-black", Typeface.NORMAL);
    public static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public final Context ctx;
    public final float density;

    public Ui(Context c) {
        ctx = c;
        density = c.getResources().getDisplayMetrics().density;
        applyTheme(c);
    }

    // ---------------- 深浅色 ----------------

    /** 读取系统当前深浅色并刷新整套调色板；深色数值与原来逐项一致。 */
    public static void applyTheme(Context c) {
        if (c == null) return;
        boolean night = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = night;
        if (night) {
            BG = 0xFF060608;
            CARD = 0xFF111114;
            CARD_HI = 0xFF1B1B21;
            LINE = 0x14FFFFFF;
            DIVIDER = 0x0FFFFFFF;

            TEXT = 0xFFF2F2F5;
            SUB = 0xFF8C8C95;
            FAINT = 0xFF565660;

            PINK = 0xFFFF3D8B;
            PURPLE = 0xFFA05CFF;
            CYAN = 0xFF29E0FF;
            GREEN = 0xFF3DDC84;

            INSET = 0xFF17171C;
            CHIP_BG = 0xFF14141A;
            HAIRLINE = 0x0AFFFFFF;
            WARN = 0xFFFFA000;
            OFFLINE = 0xFF6B6B75;
            TOGGLE_OFF = 0xFF2B2B33;
            SEEK_TRACK = 0xFF23232A;
            PREVIEW_BEZEL = 0xFF1A1A1E;
            DIALOG_BG = 0xFF0D1119;
            SELECT_A = 0x33FF3D8B;
            SELECT_B = 0x33A05CFF;

            CARD_HI_LINE = 0x22FFFFFF;
            LAMP_HALO_ON = 0x33FFFFFF;
            LAMP_HALO_OFF = 0x0AFFFFFF;
            LAMP_RING_ON = 0xFFFFFFFF;
            LAMP_RING_OFF_ALPHA = 0x55;
        } else {
            BG = 0xFFF6F5F9;
            CARD = 0xFFFFFFFF;
            CARD_HI = 0xFFF0EEF5;
            LINE = 0x14000000;          // 8% 黑，卡片描边
            DIVIDER = 0x0F000000;       // 6% 黑，分隔线

            TEXT = 0xFF17171C;
            SUB = 0xFF5F5F6A;
            FAINT = 0xFF83838E;

            // 浅底上把品牌色压深，保证文字/白字按钮可读。
            PINK = 0xFFD62B76;
            PURPLE = 0xFF8748E0;
            CYAN = 0xFF0B7D93;
            GREEN = 0xFF157F43;

            INSET = 0xFFECEBF1;
            CHIP_BG = 0xFFEAE8F1;
            HAIRLINE = 0x0D000000;
            WARN = 0xFFB25A00;
            OFFLINE = 0xFF8A8A95;
            TOGGLE_OFF = 0xFFD3D2DA;
            SEEK_TRACK = 0xFFE2E1E9;
            PREVIEW_BEZEL = 0xFFE7E6EC;
            DIALOG_BG = 0xFFFFFFFF;
            // 浅色下选中格改用不透明深粉/深紫，白字仍有 4.5:1 左右对比度。
            SELECT_A = 0xFFD62B76;
            SELECT_B = 0xFF8748E0;

            CARD_HI_LINE = 0x22000000;
            LAMP_HALO_ON = 0x1FD62B76;
            LAMP_HALO_OFF = 0x08000000;
            LAMP_RING_ON = 0xFFD62B76;
            LAMP_RING_OFF_ALPHA = 0xB0;
        }
    }

    public static boolean isDark() {
        return dark;
    }

    /** 按当前主题设置状态栏/导航栏图标深浅（浅色底 → 深色图标）。 */
    public static void applySystemBars(Activity a) {
        if (a == null) return;
        Window w = a.getWindow();
        if (w == null) return;
        View decor = w.getDecorView();
        boolean lightBg = !dark;
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctl = w.getInsetsController();
            if (ctl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctl.setSystemBarsAppearance(lightBg ? mask : 0, mask);
                return;
            }
        }
        int vis = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(lightBg ? (vis | flags) : (vis & ~flags));
    }

    /** 替换颜色 alpha（0–255），保留 RGB。 */
    public static int alpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public int dp(float v) {
        return (int) (v * density + 0.5f);
    }

    // ---------------- 文字 ----------------

    public TextView text(String s, float sp, int color) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    public TextView title(String s, float sp, int color) {
        TextView t = text(s, sp, color);
        t.setTypeface(MEDIUM);
        return t;
    }

    public TextView label(String s) {
        TextView t = text(s, 15f, TEXT);
        t.setTypeface(MEDIUM);
        return t;
    }

    public TextView sub(String s) {
        return text(s, 12.5f, SUB);
    }

    /** 小写字母间距宽一点的分区标题，官方那种调调。 */
    public TextView eyebrow(String s) {
        TextView t = text(s, 11.5f, FAINT);
        t.setLetterSpacing(0.18f);
        t.setTypeface(MEDIUM);
        return t;
    }

    /** 把一段文字刷成粉→紫→青的横向渐变（view 布局完成后才量得到宽度）。 */
    public static void gradient(final TextView t, final int[] colors) {
        t.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                int w = right - left;
                if (w > 0) {
                    t.getPaint().setShader(new LinearGradient(
                            0, 0, w, 0, colors, null, Shader.TileMode.CLAMP));
                    t.invalidate();
                }
            }
        });
        t.post(new Runnable() {
            @Override
            public void run() {
                int w = t.getWidth();
                if (w > 0) {
                    t.getPaint().setShader(new LinearGradient(
                            0, 0, w, 0, colors, null, Shader.TileMode.CLAMP));
                    t.invalidate();
                }
            }
        });
    }

    // ---------------- 容器 ----------------

    public GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public GradientDrawable cardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(26));
        g.setStroke(dp(1), LINE);
        return g;
    }

    public GradientDrawable cardBgHi() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD_HI);
        g.setCornerRadius(dp(26));
        g.setStroke(dp(1), CARD_HI_LINE);
        return g;
    }

    /** 一张标准卡片：26dp 圆角、18dp 内边距、竖向排列。 */
    public LinearLayout card() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(cardBg());
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        return l;
    }

    /** 卡片里一行左右分栏：左标题、右数值。 */
    public LinearLayout rowHeader(String name, String value) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView a = label(name);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView b = text(value, 12.5f, SUB);
        b.setGravity(Gravity.END);
        r.addView(b);
        return r;
    }

    public TextView valueTag(String s) {
        return text(s, 12.5f, SUB);
    }

    public android.view.View divider() {
        android.view.View v = new android.view.View(ctx);
        v.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(1));
        p.topMargin = dp(15);
        p.bottomMargin = dp(15);
        v.setLayoutParams(p);
        return v;
    }

    public LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public LinearLayout.LayoutParams lp(int w, int h, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }

    // ---------------- 滑杆 ----------------

    /** 细轨 + 粉紫渐变填充 + 空心渐变环 thumb。 */
    public SeekBar slider(int max, int progress) {
        SeekBar s = new SeekBar(ctx);
        s.setMax(max);
        s.setProgress(progress);

        int h = dp(6);
        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(h);
        track.setColor(SEEK_TRACK);

        GradientDrawable fill = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, new int[]{PINK, PURPLE});
        fill.setCornerRadius(h);

        ClipDrawable clip = new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{track, clip});
        layers.setLayerHeight(0, h);
        layers.setLayerHeight(1, h);
        s.setProgressDrawable(layers);

        // thumb 必须自己带 intrinsic size，SeekBar 靠它量把手；
        // 之前用 LayerDrawable（没有 intrinsic）所以把手整根没画出来。
        int t = dp(26);
        GradientDrawable thumb = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFFFFFFF, 0xFFF2E8FB});
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setStroke(dp(2.6f), PINK);
        thumb.setSize(t, t);
        s.setThumb(thumb);
        s.setThumbOffset(t / 2);
        s.setSplitTrack(false);
        s.setMinimumHeight(dp(48));
        s.setPadding(dp(13), dp(10), dp(13), dp(10));
        return s;
    }

    /** 带读屏标签的滑杆；数值说明由调用方随进度更新。 */
    public SeekBar slider(int max, int progress, String label) {
        SeekBar s = slider(max, progress);
        if (label != null) s.setContentDescription(label);
        return s;
    }

    // ---------------- 色环 ----------------

    /** 一颗灯的色环按钮：外环用灯色描边，内芯实色，中间压深色缝。 */
    public TextView lampDot(final int index, int color, boolean active, boolean off) {
        TextView v = new TextView(ctx);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(12f);
        v.setTypeface(MEDIUM);
        applyLampDot(v, index, color, active, off);
        return v;
    }

    public void applyLampDot(TextView v, final int index, int color, boolean active, boolean off) {
        if (off) {
            v.setText(Lang.tr("关"));
            v.setTextColor(SUB);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(INSET);
            g.setStroke(dp(1.5f), LINE);
            v.setBackground(g);
            return;
        }
        v.setText(String.valueOf(index + 1));
        v.setTextColor(lampTextColor(color));
        v.setBackground(lampBg(color, active));
    }

    static int lampTextColor(int color) {
        int r = (color >> 16) & 0xff;
        int g = (color >> 8) & 0xff;
        int b = color & 0xff;
        int luminance = (r * 299 + g * 587 + b * 114) / 1000;
        return luminance > 150 ? 0xCC000000 : 0xCCFFFFFF;
    }

    public Drawable lampBg(int color, boolean active) {
        int solid = 0xFF000000 | (color & 0xFFFFFF);
        GradientDrawable outer = new GradientDrawable();
        outer.setShape(GradientDrawable.OVAL);
        outer.setColor(active ? LAMP_HALO_ON : LAMP_HALO_OFF);
        outer.setStroke(dp(active ? 2.5f : 1.5f),
                active ? LAMP_RING_ON : alpha(color, LAMP_RING_OFF_ALPHA));

        GradientDrawable inner = new GradientDrawable();
        inner.setShape(GradientDrawable.OVAL);
        inner.setColor(solid);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{outer, inner});
        ld.setLayerInset(1, dp(5), dp(5), dp(5), dp(5));
        return ld;
    }

    /** 通用胶囊按钮。 */
    public TextView chip(String s, boolean primary) {
        TextView t = text(s, 13.5f, primary ? 0xFFFFFFFF : TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(MEDIUM);
        t.setPadding(dp(16), 0, dp(16), 0);
        if (primary) {
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT, new int[]{PINK, PURPLE});
            g.setCornerRadius(dp(24));
            t.setBackground(g);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setColor(CARD_HI);
            g.setCornerRadius(dp(24));
            g.setStroke(dp(1), LINE);
            t.setBackground(g);
        }
        return t;
    }
}
