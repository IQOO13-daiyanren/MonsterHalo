package com.monsterhalo;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.LinearGradient;
import android.graphics.RenderEffect;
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
import android.view.WindowManager;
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
    public static int CARD_END = 0xFF0E0E11;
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
            BG = 0xFF000000;
            CARD = 0xFF17171A;
            CARD_END = 0xFF101012;
            CARD_HI = 0xCC232326;
            LINE = 0x1FFFFFFF;
            DIVIDER = 0x18FFFFFF;

            TEXT = 0xFFF5F5F7;
            SUB = 0xFFA1A1A6;
            FAINT = 0xFF6E6E73;

            PINK = 0xFFFF4D94;
            PURPLE = 0xFFA78BFA;
            CYAN = 0xFF3DD9F5;
            GREEN = 0xFF30D158;

            INSET = 0xB3222226;
            CHIP_BG = 0xFF1A1A1D;
            HAIRLINE = 0x14FFFFFF;
            WARN = 0xFFFF9F0A;
            OFFLINE = 0xFF8E8E93;
            TOGGLE_OFF = 0xFF39393D;
            SEEK_TRACK = 0xFF2C2C2E;
            PREVIEW_BEZEL = 0xFF1A1A1E;
            DIALOG_BG = 0xFF1C1C1E;
            SELECT_A = 0xFFE0448A;
            SELECT_B = 0xFF7C5CFF;

            CARD_HI_LINE = 0x28FFFFFF;
            LAMP_HALO_ON = 0x33FFFFFF;
            LAMP_HALO_OFF = 0x0AFFFFFF;
            LAMP_RING_ON = 0xFFFFFFFF;
            LAMP_RING_OFF_ALPHA = 0x55;
        } else {
            BG = 0xFFF5F5F7;
            CARD = 0xFFFFFFFF;
            CARD_END = 0xFFFBFBFD;
            CARD_HI = 0xCCF2F2F7;
            LINE = 0x17000000;          // 9% 黑，卡片描边
            DIVIDER = 0x14000000;       // 8% 黑，分隔线

            TEXT = 0xFF1D1D1F;
            SUB = 0xFF6E6E73;
            FAINT = 0xFF86868B;

            // 浅底上把品牌色压深，保证文字/白字按钮可读。
            PINK = 0xFFD92C73;
            PURPLE = 0xFF7452E0;
            CYAN = 0xFF0B8197;
            GREEN = 0xFF1B8F45;

            INSET = 0xB3F2F2F7;
            CHIP_BG = 0xFFF2F2F7;
            HAIRLINE = 0x0D000000;
            WARN = 0xFFB25000;
            OFFLINE = 0xFF8E8E93;
            TOGGLE_OFF = 0xFFD1D1D6;
            SEEK_TRACK = 0xFFE5E5EA;
            PREVIEW_BEZEL = 0xFFF1F2F7;
            DIALOG_BG = 0xFFFFFFFF;
            // 浅色下选中格改用不透明深粉/深紫，白字仍有 4.5:1 左右对比度。
            SELECT_A = 0xFFD62E75;
            SELECT_B = 0xFF7452E0;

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
    private static final java.util.WeakHashMap<Dialog, Boolean> BLUR_DIALOGS =
            new java.util.WeakHashMap<Dialog, Boolean>();
    private static final java.util.WeakHashMap<Activity, Integer> BLUR_COUNTS =
            new java.util.WeakHashMap<Activity, Integer>();
    private static final java.util.WeakHashMap<Activity, View> BLUR_TARGETS =
            new java.util.WeakHashMap<Activity, View>();

    /** All dialogs share the same frosted fill plus real backdrop blur and a full-screen blurred backdrop. */
    public static void applyDialogBlur(final Dialog dialog) {
        if (dialog == null || Build.VERSION.SDK_INT < 31) return;
        if (BLUR_DIALOGS.containsKey(dialog)) return;
        BLUR_DIALOGS.put(dialog, Boolean.TRUE);
        Window window = dialog.getWindow();
        if (window == null) return;
        final float density = dialog.getContext().getResources().getDisplayMetrics().density;
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            int radius = Math.max(1, Math.round(30f * density));
            try { lp.setBlurBehindRadius(radius); } catch (Throwable ignored) { }
            window.setAttributes(lp);
            window.setBackgroundBlurRadius(radius);
        } catch (Throwable ignored) {
            // Some limited ROMs refuse window blur; the frosted fill still works.
        }
        final Activity activity = ownerActivity(dialog);
        if (activity == null) return;
        View target = null;
        try {
            target = activity.getWindow().getDecorView().findViewById(android.R.id.content);
        } catch (Throwable ignored) { }
        if (target == null) return;
        Integer count = BLUR_COUNTS.get(activity);
        int n = count == null ? 0 : count.intValue();
        if (n <= 0) {
            try {
                View decor = activity.getWindow().getDecorView();
                decor.setRenderEffect(RenderEffect.createBlurEffect(
                        Math.max(1f, 26f * density), Math.max(1f, 26f * density),
                        Shader.TileMode.CLAMP));
                BLUR_TARGETS.put(activity, decor);
            } catch (Throwable ignored) { }
        }
        BLUR_COUNTS.put(activity, Integer.valueOf(n + 1));
        final View dialogDecor = window.getDecorView();
        final WeakHashMapDone done = new WeakHashMapDone();
        dialogDecor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) {
                if (done.value) return;
                done.value = true;
                v.removeOnAttachStateChangeListener(this);
                releaseBlur(activity);
            }
        });
    }

    private static final class WeakHashMapDone {
        boolean value;
    }

    private static Activity ownerActivity(Dialog dialog) {
        try {
            Activity owner = dialog.getOwnerActivity();
            if (owner != null) return owner;
        } catch (Throwable ignored) { }
        Context context = dialog.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static void releaseBlur(Activity activity) {
        if (activity == null) return;
        Integer count = BLUR_COUNTS.get(activity);
        int n = count == null ? 0 : count.intValue();
        if (n > 1) {
            BLUR_COUNTS.put(activity, Integer.valueOf(n - 1));
            return;
        }
        BLUR_COUNTS.remove(activity);
        View decor = BLUR_TARGETS.remove(activity);
        if (decor != null) {
            try { decor.setRenderEffect(null); } catch (Throwable ignored) { }
        }
    }

    public static int alpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int mix(int from, int to, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int a = Math.round(((from >>> 24) & 0xff) + (((to >>> 24) & 0xff) - ((from >>> 24) & 0xff)) * k);
        int r = Math.round(((from >>> 16) & 0xff) + (((to >>> 16) & 0xff) - ((from >>> 16) & 0xff)) * k);
        int g = Math.round(((from >>> 8) & 0xff) + (((to >>> 8) & 0xff) - ((from >>> 8) & 0xff)) * k);
        int b = Math.round((from & 0xff) + ((to & 0xff) - (from & 0xff)) * k);
        return (Math.max(0, Math.min(255, a)) << 24)
                | (Math.max(0, Math.min(255, r)) << 16)
                | (Math.max(0, Math.min(255, g)) << 8)
                | Math.max(0, Math.min(255, b));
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
        TextView t = text(s, 17f, TEXT);
        t.setTypeface(MEDIUM);
        t.setLetterSpacing(-0.01f);
        return t;
    }

    public TextView sub(String s) {
        return text(s, 13f, SUB);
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

    /** 手机预览卡的旧样式；刻意与全局新卡片分离，保住用户圈出的手机主体。 */
    public GradientDrawable previewCardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(dark ? 0xFF111114 : 0xFFFFFFFF);
        g.setCornerRadius(dp(26));
        g.setStroke(dp(1), dark ? 0x14FFFFFF : 0x14000000);
        return g;
    }

    /** 新卡片：半透明白/黑玻璃 + 很细的粉紫青虹彩边 + 内柔光。 */
    public Drawable glassCardBg() {
        int top = dark ? 0xD918181B : 0xD9FFFFFF;
        int bottom = dark ? 0xC8101012 : 0xC8EEF4FF;
        int rim = dark ? 0x66 : 0x3D;
        // No rim stroke: a border drawn over the fill cuts into the rounded corners.
        return new GlassDrawable(dp(30), top, bottom, null, 0f, false);
    }

    public Drawable glassChipBg(boolean primary) {
        int top;
        int bottom;
        int rim;
        if (primary) {
            top = dark ? 0xFFF5F5F7 : 0xFF1C1C1F;
            bottom = dark ? 0xFFE4E4EA : 0xFF08080A;
            rim = 0xD0;
        } else {
            top = dark ? 0xD9222226 : 0xD9FFFFFF;
            bottom = dark ? 0xC81B1B1E : 0xC8EFF2FC;
            rim = dark ? 0x4E : 0x40;
        }
        return new GlassDrawable(dp(primary ? 26 : 24), top, bottom, null, 0f, false);
    }

    public Drawable glassPillBg() {
        int top = dark ? 0xE6343438 : 0xE6FFFFFF;
        int bottom = dark ? 0xD52A2A2E : 0xD3F3F3F9;
        return new GlassDrawable(dp(21), top, bottom, null, 0f, false);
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
        l.setBackground(glassCardBg());
        l.setPadding(dp(22), dp(20), dp(22), dp(20));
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

        int h = dp(4);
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
        int t = dp(24);
        GradientDrawable thumb = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFFFFFFF, 0xFFF2E8FB});
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setStroke(dp(1.5f), alpha(PINK, 0xB0));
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
    public void styleChip(TextView t, boolean primary) {
        t.setBackground(glassChipBg(primary));
        if (primary) t.setTextColor(dark ? 0xFF1D1D1F : 0xFFFFFFFF);
        else t.setTextColor(TEXT);
    }

    public TextView chip(String s, boolean primary) {
        TextView t = text(s, 13.5f, primary
                ? (dark ? 0xFF1D1D1F : 0xFFFFFFFF) : TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(MEDIUM);
        t.setPadding(dp(16), 0, dp(16), 0);
        styleChip(t, primary);
        Fx.pressable(t, Haptics.LIGHT);
        return t;
    }
}
