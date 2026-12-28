package com.monsterhalo;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Translucent glass surface with a thin iridescent rim and a quiet inner glow. */
public final class GlassDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;
    private final int fillTop;
    private final int fillBottom;
    private final int[] rimColors;
    private final float rimWidth;
    private final boolean glow;
    private int alpha = 255;
    private Shader fillShader;
    private Shader rimShader;

    public GlassDrawable(float radius, int fillTop, int fillBottom,
                         int[] rimColors, float rimWidth, boolean glow) {
        this.radius = Math.max(0f, radius);
        this.fillTop = fillTop;
        this.fillBottom = fillBottom;
        this.rimColors = rimColors;
        this.rimWidth = Math.max(0f, rimWidth);
        this.glow = glow;
    }

    @Override
    public void onBoundsChange(Rect bounds) {
        rect.set(bounds);
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        fillShader = new LinearGradient(bounds.left, bounds.top, bounds.left, bounds.bottom,
                fillTop, fillBottom, Shader.TileMode.CLAMP);
        if (rimColors != null && rimColors.length > 0 && rimWidth > 0f) {
            rimShader = new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                    rimColors, null, Shader.TileMode.CLAMP);
        } else {
            rimShader = null;
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(fillShader);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(rect, radius, radius, paint);

        if (rimColors != null && rimWidth > 0f) {
            paint.setShader(rimShader);
            paint.setStyle(Paint.Style.STROKE);
            if (glow) {
                paint.setStrokeWidth(rimWidth * 4.2f);
                paint.setAlpha(Math.round(alpha * 0.13f));
                canvas.drawRoundRect(rect, radius, radius, paint);
            }
            paint.setStrokeWidth(rimWidth);
            paint.setAlpha(alpha);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
        paint.setShader(null);
        paint.setAlpha(255);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
