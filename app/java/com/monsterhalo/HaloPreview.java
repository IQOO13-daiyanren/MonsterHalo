package com.monsterhalo;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.io.InputStream;

/**
 * iQOO 13 后盖示意预览（不是硬件回读）；iQOO 15 理论适配版暂时沿用同一示意。
 *
 * 底图和光环遮罩全部从官方「气氛光效」页面截图里 1:1 抠出来：
 *   halo_phone.png        深色主题的机身 + 相机模组 + 四摄（官方原图，透明底）
 *   halo_phone_light.png  浅色主题的白色机身（同一张图重新着色）
 *   halo_ring0..3         光环按左上/右上/左下/右下四个灯位切开的遮罩
 *
 * 四颗灯分别位于环的四个角，颜色向环的两侧扩散；不是一条边只涂一种颜色。
 * 显示时前两颗互换：数据里的 0 号画右上、1 号画左上；3、4 号位置不变。
 * 四层遮罩在独立图层里相加后盖到底图上，相邻两个角的颜色才能自然过渡。
 */
public class HaloPreview extends View {

    public interface OnLamp {
        void onLamp(int index);
    }

    private static final float CARD_RATIO = 2.12f;   // 官方卡片 1028x485
    private static final float BODY_W = 0.4475f;     // 机身宽 / 卡片宽
    private static final float BODY_TOP = 0.105f;    // 机身顶 / 卡片高
    private static final float RING_CX = 180.5f;     // 环中心（遮罩图坐标）
    private static final float RING_CY = 182.0f;
    private static final float SRC_W = 460f;
    private static final float SRC_H = 434f;

    // 下标是角（0 左上、1 右上、2 左下、3 右下），值是颜色数据序号。
    private static final int[] LAMP_AT_CORNER = {1, 0, 2, 3};
    private final int[] cols = {0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
    private final int[] brights = {100, 100, 100, 100};
    private int mode = 0;
    private int periodMs = 2000;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();
    private final RectF ringBox = new RectF();
    private final PorterDuffXfermode addMode =
            new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private final PorterDuffColorFilter[] filters = new PorterDuffColorFilter[4];

    private Bitmap phone;
    private final Bitmap[] rings = new Bitmap[4];

    private float ringCx, ringCy, ringHalf;

    private ValueAnimator anim;
    private boolean hostResumed;
    private boolean loaded;
    private long t0 = System.nanoTime();

    private OnLamp cb;

    public HaloPreview(Context c) {
        super(c);
        setClickable(true);
        p.setFilterBitmap(true);
        p.setDither(true);
        load(c);
    }

    private void load(Context c) {
        releaseBitmaps();
        try {
            AssetManager am = c.getAssets();
            try (InputStream in = am.open(Ui.isDark() ? "halo_phone.png" : "halo_phone_light.png")) {
                phone = BitmapFactory.decodeStream(in);
            }
            for (int corner = 0; corner < 4; corner++) {
                int lamp = LAMP_AT_CORNER[corner];
                try (InputStream in = am.open("halo_ring" + corner + ".png")) {
                    rings[lamp] = BitmapFactory.decodeStream(in);
                }
            }
            loaded = true;
        } catch (Exception e) {
            phone = null;
            loaded = false;
        }
    }

    private void releaseBitmaps() {
        if (phone != null) {
            phone.recycle();
            phone = null;
        }
        for (int i = 0; i < rings.length; i++) {
            if (rings[i] != null) {
                rings[i].recycle();
                rings[i] = null;
            }
        }
        loaded = false;
    }

    public void setOnLamp(OnLamp c) {
        cb = c;
    }

    public void setState(int[] colors, int[] bright, int newMode, int period) {
        if (colors != null && colors.length >= 4) {
            for (int i = 0; i < 4; i++) {
                if (cols[i] != colors[i]) {
                    cols[i] = colors[i];
                    filters[i] = new PorterDuffColorFilter(
                            0xFF000000 | (colors[i] & 0xFFFFFF), PorterDuff.Mode.SRC_IN);
                }
            }
        }
        if (bright != null && bright.length >= 4) System.arraycopy(bright, 0, brights, 0, 4);
        boolean modeChanged = mode != newMode;
        mode = newMode;
        periodMs = period;
        if (modeChanged) t0 = System.nanoTime();
        updateAnimation();
        invalidate();
    }

    private boolean isDynamic() {
        return mode != 0 && mode != 11;
    }

    public void setHostResumed(boolean resumed) {
        hostResumed = resumed;
        updateAnimation();
    }

    private void updateAnimation() {
        if (hostResumed && isDynamic() && isAttachedToWindow() && getWindowVisibility() == VISIBLE) startAnim();
        else stopAnim();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!loaded) load(getContext());
        updateAnimation();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimation();
    }

    private void startAnim() {
        if (anim != null) return;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(1000);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setRepeatMode(ValueAnimator.RESTART);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                invalidate();
            }
        });
        anim.start();
    }

    private void stopAnim() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnim();
        releaseBitmaps();
        super.onDetachedFromWindow();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        setMeasuredDimension(w, (int) (w / CARD_RATIO));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float bw = w * BODY_W;
        float bh = bw * (SRC_H / SRC_W);
        float bx = (w - bw) / 2f;
        float by = h * BODY_TOP;
        dst.set(bx, by, bx + bw, by + bh);

        float sx = bw / SRC_W;
        float sy = bh / SRC_H;
        ringCx = bx + RING_CX * sx;
        ringCy = by + RING_CY * sy;
        ringHalf = 146f * sx;
        float pad = ringHalf * 1.25f;
        ringBox.set(ringCx - pad, ringCy - pad, ringCx + pad, ringCy + pad);
    }

    // ---------------- 节奏 ----------------

    private float[] amps() {
        double t = (System.nanoTime() - t0) / 1e9;
        float[] a = new float[4];

        float per = periodMs / 1000f;
        if (mode == 2) per = 1.2f;
        else if (mode == 3) per = 0.9f;
        else if (mode == 4) per = 0.5f;
        if (per < 0.35f) per = 0.35f;
        float ph = (float) ((t % per) / per);

        // 只画执行器真正下发的模板：1-4 都是 type 3 渐变（只是周期不同），
        // 5/6 都是 type 5 流光。这里不是硬件回读，避免演示动画误导。
        switch (mode) {
            case 0:
                for (int i = 0; i < 4; i++) a[i] = 1f;
                break;
            case 1:
            case 2:
            case 3:
            case 4: {
                float v = 0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI);
                for (int i = 0; i < 4; i++) a[i] = 0.16f + 0.84f * v;
                break;
            }
            case 5:
            case 6: {
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.25f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos((x - 0.5f) * 2 * Math.PI);
                    a[i] = 0.12f + 0.88f * (float) Math.pow(v, 1.4);
                }
                break;
            }
            default:
                for (int i = 0; i < 4; i++) a[i] = 0f;
        }

        for (int i = 0; i < 4; i++) {
            a[i] *= brights[i] / 100f;
            if (a[i] < 0f) a[i] = 0f;
            if (a[i] > 1f) a[i] = 1f;
        }
        return a;
    }

    // ---------------- 绘制 ----------------

    @Override
    protected void onDraw(Canvas c) {
        if (phone == null) {
            p.setColor(Ui.PREVIEW_BEZEL);
            c.drawRoundRect(dst, dp(18), dp(18), p);
            return;
        }
        c.drawBitmap(phone, null, dst, p);

        float[] amp = amps();
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            if (amp[i] > 0.004f && rings[i] != null) any = true;
        }
        if (any) {
            // 四个角各是一层带权重的颜色。先在透明图层里用 ADD 相加，
            // 再整体盖到机身上，这样重叠处是两色混合，不会互相盖黑。
            int layer = c.saveLayer(ringBox, null);
            p.setXfermode(addMode);
            for (int i = 0; i < 4; i++) {
                float a = amp[i];
                if (a <= 0.004f || rings[i] == null) continue;
                if (filters[i] == null) {
                    filters[i] = new PorterDuffColorFilter(
                            0xFF000000 | (cols[i] & 0xFFFFFF), PorterDuff.Mode.SRC_IN);
                }
                p.setColorFilter(filters[i]);
                p.setAlpha((int) (255 * a));
                c.drawBitmap(rings[i], null, dst, p);
            }
            p.setXfermode(null);
            p.setColorFilter(null);
            p.setAlpha(255);
            c.restoreToCount(layer);
        }
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && cb != null) {
            float dx = e.getX() - ringCx;
            float dy = e.getY() - ringCy;
            float d = (float) Math.hypot(dx, dy);
            if (d < ringHalf * 1.20f) {
                int corner = (dy < 0 ? 0 : 2) + (dx < 0 ? 0 : 1);
                cb.onLamp(LAMP_AT_CORNER[corner]);
                performClick();
                return true;
            }
        }
        return true;
    }
}
