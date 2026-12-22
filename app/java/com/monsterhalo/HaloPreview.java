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
import android.view.ViewConfiguration;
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
    private final float[] ampBuf = new float[4];

    private Bitmap phone;
    private final Bitmap[] rings = new Bitmap[4];
    private static Bitmap cachedDarkPhone;
    private static Bitmap cachedLightPhone;
    private static final Bitmap[] cachedRings = new Bitmap[4];
    private static boolean ringsLoaded;

    private float ringCx, ringCy, ringHalf;

    private ValueAnimator anim;
    private boolean hostResumed;
    private boolean loaded;
    private double phase;
    private long lastPhaseNs;
    private int activeLamp = -1;
    private float downX, downY;
    private int touchSlop;

    private OnLamp cb;

    public HaloPreview(Context c) {
        super(c);
        setClickable(true);
        p.setFilterBitmap(true);
        p.setDither(true);
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        load(c);
    }

    private void load(Context c) {
        try {
            AssetManager am = c.getAssets();
            boolean dark = Ui.isDark();
            phone = dark ? cachedDarkPhone : cachedLightPhone;
            if (phone == null) {
                try (InputStream in = am.open(dark ? "halo_phone.png" : "halo_phone_light.png")) {
                    phone = BitmapFactory.decodeStream(in);
                }
                if (dark) cachedDarkPhone = phone;
                else cachedLightPhone = phone;
            }
            if (!ringsLoaded) {
                Bitmap[] decoded = new Bitmap[4];
                try {
                    for (int corner = 0; corner < 4; corner++) {
                        int lamp = LAMP_AT_CORNER[corner];
                        try (InputStream in = am.open("halo_ring" + corner + ".png")) {
                            decoded[lamp] = BitmapFactory.decodeStream(in);
                        }
                        if (decoded[lamp] == null) throw new IllegalStateException("ring decode");
                    }
                    System.arraycopy(decoded, 0, cachedRings, 0, 4);
                    ringsLoaded = true;
                } catch (Exception ignored) {
                    ringsLoaded = false;
                }
            }
            if (ringsLoaded) System.arraycopy(cachedRings, 0, rings, 0, 4);
            loaded = phone != null && ringsLoaded;
        } catch (Exception e) {
            phone = null;
            loaded = false;
        }
    }

    public void setOnLamp(OnLamp c) {
        cb = c;
    }

    public void setState(int[] colors, int[] bright, int newMode, int period) {
        boolean changed = false;
        if (colors != null && colors.length >= 4) {
            for (int i = 0; i < 4; i++) {
                if (cols[i] != colors[i]) {
                    cols[i] = colors[i];
                    filters[i] = new PorterDuffColorFilter(
                            0xFF000000 | (colors[i] & 0xFFFFFF), PorterDuff.Mode.SRC_IN);
                    changed = true;
                }
            }
        }
        if (bright != null && bright.length >= 4) {
            for (int i = 0; i < 4; i++) {
                if (brights[i] != bright[i]) {
                    brights[i] = bright[i];
                    changed = true;
                }
            }
        }
        if (mode != newMode) {
            mode = newMode;
            phase = 0;
            lastPhaseNs = 0;
            changed = true;
        }
        if (periodMs != period) {
            periodMs = period;
            changed = true;
        }
        if (!changed) return;
        updateAnimation();
        invalidate();
    }

    private boolean isDynamic() {
        return mode != 0 && mode != 11;
    }

    public void setHostResumed(boolean resumed) {
        if (hostResumed == resumed) return;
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
        lastPhaseNs = 0;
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
        lastPhaseNs = 0;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnim();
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

    private void advancePhase() {
        long now = System.nanoTime();
        if (lastPhaseNs == 0) {
            lastPhaseNs = now;
            return;
        }
        double dt = (now - lastPhaseNs) / 1e9;
        lastPhaseNs = now;
        float per = periodMs / 1000f;
        if (mode == 2) per = 1.2f;
        else if (mode == 3) per = 0.9f;
        else if (mode == 4) per = 0.5f;
        if (per < 0.35f) per = 0.35f;
        phase = (phase + dt / per) % 1.0;
    }

    private float[] amps() {
        float[] a = ampBuf;
        float ph = (float) phase;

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
        if (anim != null) advancePhase();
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

    private int hitCorner(float x, float y) {
        float dx = x - ringCx;
        float dy = y - ringCy;
        float d = (float) Math.hypot(dx, dy);
        if (d >= ringHalf * 1.20f) return -1;
        int corner = (dy < 0 ? 0 : 2) + (dx < 0 ? 0 : 1);
        return LAMP_AT_CORNER[corner];
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            activeLamp = hitCorner(e.getX(), e.getY());
            downX = e.getX();
            downY = e.getY();
            if (activeLamp >= 0) Haptics.tap(getContext(), Haptics.LIGHT);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (activeLamp >= 0 && Math.hypot(e.getX() - downX, e.getY() - downY) > touchSlop) {
                activeLamp = -1;
            }
        } else if (action == MotionEvent.ACTION_UP) {
            if (cb != null && activeLamp >= 0
                    && hitCorner(e.getX(), e.getY()) == activeLamp) {
                cb.onLamp(activeLamp);
                performClick();
            }
            activeLamp = -1;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            activeLamp = -1;
        }
        return true;
    }
}
