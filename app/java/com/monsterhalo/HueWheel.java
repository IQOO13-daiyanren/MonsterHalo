package com.monsterhalo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 二维色轮：角度=色相，半径=浓淡。
 * 逐像素生成位图，保证从圆心到边缘是连续过渡，而不是叠一层白。
 */
public class HueWheel extends View {

    public interface OnHue { void onHue(int color); }

    /**
     * 圆心处的最低饱和度。0.18 在 HSV 里等于 (255,204,204)，肉眼就是白，
     * 所以抬到 0.45（红=255,140,140），圆心也是明确的淡彩而不是白。
     */
    private static final float CORE_SAT = 0.45f;

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final RectF dst = new RectF();
    private final float[] hsvScratch = new float[3];
    private static final Object WHEEL_LOCK = new Object();
    private static Bitmap sWheelCache;
    private static int sWheelCacheSize = -1;
    private static final ExecutorService WHEEL_EXECUTOR =
            Executors.newSingleThreadExecutor();
    private Bitmap bmp;
    private OnHue cb;
    private int cur = 0xFFFF0000;
    private int wheelSize = 0;
    private volatile int buildGeneration = 0;
    private float sat = 1f;
    private float curHue = 0f;

    public HueWheel(Context c) {
        super(c);
        dot.setStyle(Paint.Style.STROKE);
        dot.setStrokeCap(Paint.Cap.ROUND);
        setClickable(true);
        setFocusable(true);
        setContentDescription(Lang.tr("色相与浓淡选择"));
    }

    public void setOnHue(OnHue l) { cb = l; }

    /** 由外部滑块控制的浓度；色轮只负责色相。 */
    public void setSat(float v) {
        sat = Math.max(0.02f, Math.min(1f, v));
        invalidate();
    }

    public float getSat() { return sat; }

    public float getHue() { return curHue; }

    private void shiftHue(float delta) {
        curHue = (curHue + delta) % 360f;
        if (curHue < 0f) curHue += 360f;
        cur = ColorMap.hue(curHue, sat);
        invalidate();
        if (cb != null) cb.onHue(cur);
    }

    private void shiftSat(float delta) {
        sat = Math.max(0.02f, Math.min(1f, sat + delta));
        cur = ColorMap.hue(curHue, sat);
        invalidate();
        if (cb != null) cb.onHue(cur);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            shiftHue(-10f);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            shiftHue(10f);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            shiftSat(0.05f);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            shiftSat(-0.05f);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            shiftHue(10f);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            shiftHue(-10f);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (Build.VERSION.SDK_INT >= 30) {
            info.setStateDescription(Lang.tr("色相 ") + Math.round(curHue) + Lang.tr(" 度"));
        }
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, Lang.tr("色相增加 10 度")));
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, Lang.tr("色相减少 10 度")));
    }

    public void setColor(int c) {
        cur = c;
        Color.colorToHSV(c, hsvScratch);
        curHue = hsvScratch[0];
        sat = Math.max(CORE_SAT, Math.min(1f, hsvScratch[1]));
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        final int size = Math.min(w, h);
        if (size <= 8) return;
        wheelSize = size;
        final int generation = ++buildGeneration;
        final int target = Math.min(size, 512);
        Bitmap cached;
        synchronized (WHEEL_LOCK) {
            cached = (sWheelCache != null && sWheelCacheSize == target) ? sWheelCache : null;
        }
        if (cached != null) {
            bmp = cached;
            invalidate();
            return;
        }
        WHEEL_EXECUTOR.execute(new Runnable() {
            @Override public void run() {
                Bitmap result;
                synchronized (WHEEL_LOCK) {
                    if (sWheelCache != null && sWheelCacheSize == target) {
                        result = sWheelCache;
                    } else {
                        result = null;
                    }
                }
                if (result == null) {
                    final int[] px = new int[target * target];
                    float c = target / 2f;
                    float r = target * 0.46f;
                    for (int y = 0; y < target; y++) {
                        float dy = y - c;
                        for (int x = 0; x < target; x++) {
                            float dx = x - c;
                            float d = (float) Math.hypot(dx, dy);
                            int idx = y * target + x;
                            if (d > r) { px[idx] = 0; continue; }
                            float ang = (float) Math.toDegrees(Math.atan2(dy, dx));
                            if (ang < 0) ang += 360;
                            float t = d / r;
                            float s = CORE_SAT + (1f - CORE_SAT) * t;
                            px[idx] = ColorMap.hue(ang, s);
                        }
                    }
                    try {
                        Bitmap built = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888);
                        built.setPixels(px, 0, target, 0, 0, target, target);
                        synchronized (WHEEL_LOCK) {
                            if (sWheelCache == null || sWheelCacheSize != target) {
                                sWheelCache = built;
                                sWheelCacheSize = target;
                            }
                            result = sWheelCache;
                        }
                    } catch (Throwable ignored) {
                        return;
                    }
                }
                final Bitmap b = result;
                post(new Runnable() {
                    @Override public void run() {
                        if (generation != buildGeneration) return;
                        bmp = b;
                        invalidate();
                    }
                });
            }
        });
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        if (bmp != null) {
            float half = wheelSize / 2f;
            dst.set(cx - half, cy - half, cx + half, cy + half);
            cv.drawBitmap(bmp, null, dst, null);
        }

        float r = wheelSize * 0.46f;
        double rad = Math.toRadians(curHue);
        // 色轮内部饱和度是 0.45..1.0，光标必须按同一映射算半径。
        float rr = r * Math.max(0f, Math.min(1f, (sat - CORE_SAT) / (1f - CORE_SAT)));
        float px = (float) (cx + Math.cos(rad) * rr);
        float py = (float) (cy + Math.sin(rad) * rr);

        dot.setColor(0xFF000000);
        dot.setStrokeWidth(dp(4.5f));
        oval.set(px - dp(7f), py - dp(7f), px + dp(7f), py + dp(7f));
        cv.drawArc(oval, 0, 360, false, dot);
        dot.setColor(0xFFFFFFFF);
        dot.setStrokeWidth(dp(2.2f));
        oval.set(px - dp(7f), py - dp(7f), px + dp(7f), py + dp(7f));
        cv.drawArc(oval, 0, 360, false, dot);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            android.view.ViewParent vp = getParent();
            while (vp != null) {
                vp.requestDisallowInterceptTouchEvent(true);
                vp = vp.getParent();
            }
        }
        return super.dispatchTouchEvent(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
            if (act == MotionEvent.ACTION_DOWN) Haptics.tap(getContext(), Haptics.LIGHT);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float dx = e.getX() - cx, dy = e.getY() - cy;
            double ang = Math.toDegrees(Math.atan2(dy, dx));
            if (ang < 0) ang += 360;
            float rr = wheelSize * 0.46f;
            if (rr <= 0) rr = Math.min(getWidth(), getHeight()) * 0.46f;
            if (rr <= 0) rr = 1f;
            float t = (float) Math.hypot(dx, dy) / rr;
            if (t > 1f) t = 1f;
            if (t < 0f) t = 0f;
            sat = CORE_SAT + (1f - CORE_SAT) * t;
            curHue = (float) ang;
            int c = ColorMap.hue(curHue, sat);
            cur = c;
            postInvalidateOnAnimation();
            if (cb != null) cb.onHue(c);
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            android.view.ViewParent vp = getParent();
            while (vp != null) {
                vp.requestDisallowInterceptTouchEvent(false);
                vp = vp.getParent();
            }
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        buildGeneration++;
        super.onDetachedFromWindow();
    }
}
