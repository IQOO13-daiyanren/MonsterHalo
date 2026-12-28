package com.monsterhalo;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Apple-like quiet ambient canvas: near-white / black with three very soft brand glows. */
public final class AuroraBackground extends Drawable {

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int w = 1;
    private int h = 1;

    @Override
    public void onBoundsChange(Rect bounds) {
        w = Math.max(1, bounds.width());
        h = Math.max(1, bounds.height());
    }

    @Override
    public void draw(Canvas canvas) {
        boolean dark = Ui.isDark();
        // A real tinted canvas so white glass buttons and cards have contrast.
        int top;
        int mid;
        int bottom;
        if (dark) {
            top = 0xFF080612;
            mid = 0xFF160B24;
            bottom = 0xFF06131D;
        } else {
            top = 0xFFE5DBFF;
            mid = 0xFFF9E8F7;
            bottom = 0xFFD8F1FF;
        }
        Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        base.setShader(new LinearGradient(0, 0, w, h,
                new int[]{top, mid, bottom}, new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, base);
        float radius = Math.max(w, h) * 0.72f;
        glow(canvas, w * 0.02f, h * 0.02f, radius, Ui.PINK, dark ? 58 : 36);
        glow(canvas, w * 1.02f, h * 0.10f, radius * 0.86f, Ui.PURPLE, dark ? 48 : 28);
        glow(canvas, w * 0.55f, h * 0.86f, radius * 0.94f, Ui.CYAN, dark ? 30 : 20);
    }

    private void glow(Canvas canvas, float cx, float cy, float radius, int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        glowPaint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{Ui.alpha(color, a), Ui.alpha(color, a / 3), Ui.alpha(color, 0)},
                new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, glowPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        // The canvas is intentionally a quiet, mostly opaque surface.
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
