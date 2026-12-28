package com.monsterhalo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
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
 * iQOO 13 后盖示意预览（不是硬件回读）。
 *
 * 底图和光环遮罩原始素材从官方「气氛光效」页面截图里 1:1 抠出（460×434），
 * v24.7 起以预乘 alpha 做 2 倍 Lanczos 清晰化输出（920×868）：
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
    private static final float RING_CX = 361.0f;     // 环中心（2 倍遮罩图坐标）
    private static final float RING_CY = 364.0f;
    private static final float RING_RADIUS = 292f;
    private static final float SRC_W = 920f;
    private static final float SRC_H = 868f;

    // 下标是角（0 左上、1 右上、2 左下、3 右下），值是颜色数据序号。
    private static final int[] LAMP_AT_CORNER = {1, 0, 2, 3};
    private final int[] cols = {0xFFFF2979, 0xFFFF0000, 0xFFFFD400, 0xFF9C27FF};
    private final int[] brights = {100, 100, 100, 100};
    private int mode = 0;
    private int periodMs = 2000;
    private int lampOffMask = 0;
    private int[][] customShape;
    private int[][] rawTl;
    private int[] rawUl;
    private int rawType = 4;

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
    private ValueAnimator lightsAnim;
    private long lightsStartNs;
    private boolean lightsIntro;
    private static final int[] ENTRANCE_LAMP_ORDER = {1, 0, 3, 2};
    private static final long ENTRANCE_STAGGER_MS = 150L;
    private static final long ENTRANCE_RAMP_MS = 420L;
    private static final long ENTRANCE_BREATH_MS = 420L;
    private static final long ENTRANCE_HOLD_MS = 1300L;
    private static final long ENTRANCE_FADE_MS = 660L;
    private static final long ENTRANCE_TOTAL_MS = ENTRANCE_HOLD_MS + ENTRANCE_FADE_MS;
    private static final long ENTRANCE_ALL_LIT_MS =
            3L * ENTRANCE_STAGGER_MS + ENTRANCE_RAMP_MS;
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

    /** 自定义 Plus 的逐灯毫秒时序；null=不使用。 */
    public void setRawPattern(int[][] tl, int[] ul, int type) {
        if (tl == null || ul == null || tl.length < 4 || ul.length < 4) {
            rawTl = null;
            rawUl = null;
            invalidate();
            return;
        }
        int[][] nt = new int[4][4];
        int[] nu = new int[4];
        for (int i = 0; i < 4; i++) {
            if (tl[i] == null || tl[i].length < 4) { rawTl = null; rawUl = null; invalidate(); return; }
            System.arraycopy(tl[i], 0, nt[i], 0, 4);
            nu[i] = ul[i];
        }
        rawTl = nt;
        rawUl = nu;
        rawType = type;
        invalidate();
    }

    /** 自定义光效的四灯 [亮起,保持,熄灭,等待,相位偏移] 百分比；null=不使用。 */
    public void setCustomShape(int[][] shape) {
        if (shape == null || shape.length < 4) {
            customShape = null;
            invalidate();
            return;
        }
        int[][] copy = new int[4][5];
        boolean ok = true;
        for (int i = 0; i < 4; i++) {
            if (shape[i] == null || shape[i].length < 5) { ok = false; break; }
            System.arraycopy(shape[i], 0, copy[i], 0, 5);
        }
        customShape = ok ? copy : null;
        invalidate();
    }

    public void setState(int[] colors, int[] bright, int newMode, int period,
                         int newLampOffMask) {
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
        if (lampOffMask != newLampOffMask) {
            lampOffMask = newLampOffMask;
            changed = true;
        }
        if (!changed) return;
        updateAnimation();
        invalidate();
    }

    /** 冷启动入场：四颗灯按显示顺序依次点亮，再过渡到正常状态。 */
    public void playLightsEntrance() {
        playLightsEntrance(0L);
    }

    public void playLightsEntrance(long delayMs) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        if (lightsAnim != null) {
            ValueAnimator old = lightsAnim;
            lightsAnim = null;
            old.cancel();
        }
        long delay = Math.max(0L, delayMs);
        lightsIntro = true;
        lightsStartNs = System.nanoTime() + delay * 1_000_000L;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ENTRANCE_TOTAL_MS + delay);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (lightsAnim == a) {
                    lightsAnim = null;
                    lightsIntro = false;
                    invalidate();
                }
            }
        });
        lightsAnim = a;
        a.start();
    }

    /** 页面提前暂停/切换主题时直接结束点亮，恢复正常绘制。 */
    public void finishLightsEntrance() {
        if (lightsAnim != null) {
            ValueAnimator old = lightsAnim;
            lightsAnim = null;
            old.cancel();
        }
        lightsIntro = false;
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
        finishLightsEntrance();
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
        ringHalf = RING_RADIUS * sx;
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
        // mode 2 只用于 Binder 路线的「双闪」示意预览，不再是 Root 预设。
        if (mode == 2) per = 1.2f;
        else if (mode == 3) per = 0.9f;
        else if (mode == 4) per = 0.5f;
        if (per < 0.35f) per = 0.35f;
        phase = (phase + dt / per) % 1.0;
    }

    private float[] amps() {
        float[] a = ampBuf;
        float ph = (float) phase;

        // 只做示意：1-4 是 type 3 渐变（Binder 路线预览也复用），5/6/12 是 type 5/6 流光；
        // 14/16 与 1（官方同款）走脉冲示意，13/17/18 走流动示意，
        // 20/21 与 22–30 是自研图案的近似预览；32–39 使用用户自制光效参数。
        // Ultra 的 T1/T2 硬件只读第 1 颗灯，预览也只亮第 1 颗；其余按四灯包络示意。
        if (mode >= 40 && mode < 48 && rawTl != null) {
            int cycle = Math.max(300, periodMs);
            for (int i = 0; i < 4; i++) {
                if (rawType == 0) { a[i] = 1f; continue; }
                if (!StageCodec.isWorkTypeUsable(rawType)) { a[i] = 0f; continue; }
                if ((rawType == 1 || rawType == 2) && i > 0) { a[i] = 0f; continue; }
                int sum = rawTl[i][0] + rawTl[i][1] + rawTl[i][2] + rawTl[i][3];
                if (sum <= 0) { a[i] = 0f; continue; }
                float ms = (ph * cycle - rawUl[i]) % cycle;
                if (ms < 0f) ms += cycle;
                if (ms >= sum) { a[i] = 0f; continue; }
                int t1 = rawTl[i][0], t2 = rawTl[i][1], t3 = rawTl[i][2];
                float v;
                if (ms < t1) v = t1 > 0 ? ms / t1 : 1f;
                else if (ms < t1 + t2) v = 1f;
                else if (ms < t1 + t2 + t3) v = t3 > 0 ? 1f - (ms - t1 - t2) / t3 : 0f;
                else v = 0f;
                a[i] = Math.max(0f, Math.min(1f, v));
            }
        } else if (mode >= 32 && mode < 40 && customShape != null) {
            for (int i = 0; i < 4; i++) {
                int r = customShape[i][0], h = customShape[i][1];
                int f = customShape[i][2], c = customShape[i][3];
                int sum = r + h + f + c;
                if (sum <= 0) { a[i] = 0f; continue; }
                float x = (ph - customShape[i][4] / 100f) % 1f;
                if (x < 0f) x += 1f;
                float pos = x * sum;
                float v;
                if (pos < r) v = r > 0 ? pos / r : 1f;
                else if (pos < r + h) v = 1f;
                else if (pos < r + h + f) v = f > 0 ? 1f - (pos - r - h) / f : 0f;
                else v = 0f;
                a[i] = Math.max(0f, Math.min(1f, v));
            }
        } else {
        switch (mode) {
            case 0:
                for (int i = 0; i < 4; i++) a[i] = 1f;
                break;
            case 1:
            case 2:
            case 3:
            case 4:
            case 14:
            case 16: {
                float v = 0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI);
                for (int i = 0; i < 4; i++) a[i] = 0.16f + 0.84f * v;
                break;
            }
            case 5:
            case 6:
            case 12:
            case 13:
            case 17:
            case 18:
            case 20:
            case 21: {
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.25f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos((x - 0.5f) * 2 * Math.PI);
                    a[i] = 0.12f + 0.88f * (float) Math.pow(v, 1.4);
                }
                break;
            }
            case 22: { // 涟漪：窄脉冲逐灯错开
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.125f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos(x * 2 * Math.PI);
                    a[i] = 0.06f + 0.94f * (float) Math.pow(Math.max(0f, v), 6);
                }
                break;
            }
            case 23: { // 萤火：不规则短闪
                float[] offs = {0f, 0.375f, 0.625f, 0.875f};
                for (int i = 0; i < 4; i++) {
                    float x = (ph - offs[i] + 1f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos(x * 2 * Math.PI);
                    a[i] = 0.04f + 0.96f * (float) Math.pow(Math.max(0f, v), 18);
                }
                break;
            }
            case 24: { // 极光：慢速柔波
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.125f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos((x - 0.5f) * 2 * Math.PI);
                    a[i] = 0.18f + 0.82f * v;
                }
                break;
            }
            case 25: { // 星环：两组交替
                float v = 0.5f - 0.5f * (float) Math.cos(ph * 2 * Math.PI);
                for (int i = 0; i < 4; i++) {
                    float p2 = (ph + ((i == 1 || i == 3) ? 0.5f : 0f)) % 1f;
                    float vv = 0.5f - 0.5f * (float) Math.cos(p2 * 2 * Math.PI);
                    a[i] = 0.1f + 0.9f * (i == 0 || i == 2 ? v : vv);
                }
                break;
            }
            case 26: { // 月相：长平台
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.25f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos((x - 0.5f) * 2 * Math.PI);
                    a[i] = 0.16f + 0.84f * (float) Math.pow(Math.max(0f, v), 0.35);
                }
                break;
            }
            case 27: { // 旋涡：反向传播
                for (int i = 0; i < 4; i++) {
                    float x = (ph - i * 0.25f + 1f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos((x - 0.5f) * 2 * Math.PI);
                    a[i] = 0.10f + 0.90f * (float) Math.pow(Math.max(0f, v), 1.4);
                }
                break;
            }
            case 28: { // 浪涌：三角波
                for (int i = 0; i < 4; i++) {
                    float x = (ph + i * 0.25f) % 1f;
                    float v = 1f - Math.abs(2f * x - 1f);
                    a[i] = 0.08f + 0.92f * v;
                }
                break;
            }
            case 29: { // 幻影：成对回声
                float[] offs = {0f, 0.125f, 0.5f, 0.625f};
                for (int i = 0; i < 4; i++) {
                    float x = (ph - offs[i] + 1f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos(x * 2 * Math.PI);
                    a[i] = 0.05f + 0.95f * (float) Math.pow(Math.max(0f, v), 8);
                }
                break;
            }
            case 30: { // 风铃：零散轻响
                float[] offs = {0f, 2f / 7f, 4f / 7f, 5f / 7f};
                for (int i = 0; i < 4; i++) {
                    float x = (ph - offs[i] + 1f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos(x * 2 * Math.PI);
                    a[i] = 0.03f + 0.97f * (float) Math.pow(Math.max(0f, v), 12);
                }
                break;
            }
            case 31: { // 阶梯：逐灯加宽
                float[] offs = {0f, 0.25f, 0.5f, 0.75f};
                for (int i = 0; i < 4; i++) {
                    float x = (ph - offs[i] + 1f) % 1f;
                    float v = 0.5f + 0.5f * (float) Math.cos(x * 2 * Math.PI);
                    float duty = 0.55f + 0.15f * i;
                    a[i] = 0.06f + 0.94f * (float) Math.pow(Math.max(0f, v), 2f + duty * 4f);
                }
                break;
            }
            default:
                for (int i = 0; i < 4; i++) a[i] = 0f;
        }
        }

        for (int i = 0; i < 4; i++) {
            a[i] *= brights[i] / 100f;
            if (a[i] < 0f) a[i] = 0f;
            if (a[i] > 1f) a[i] = 1f;
        }
        if (lightsIntro) applyLightsIntro(a);
        for (int i = 0; i < 4; i++) {
            if ((lampOffMask & (1 << i)) != 0) a[i] = 0f;
        }
        return a;
    }

    private void applyLightsIntro(float[] a) {
        float elapsed = (System.nanoTime() - lightsStartNs) / 1_000_000f;
        if (elapsed < 0f) {
            for (int i = 0; i < 4; i++) a[i] = 0f;
            return;
        }
        if (elapsed >= ENTRANCE_TOTAL_MS) {
            lightsIntro = false;
            return;
        }
        float normalBlend = 0f;
        if (elapsed > ENTRANCE_HOLD_MS) {
            normalBlend = (elapsed - ENTRANCE_HOLD_MS) / (float) ENTRANCE_FADE_MS;
            if (normalBlend > 1f) normalBlend = 1f;
        }
        // 四颗灯都亮后轻轻呼吸一次，再从入场亮度交还给当前灯效。
        float breath = 1f;
        if (elapsed > ENTRANCE_ALL_LIT_MS) {
            float b = (elapsed - ENTRANCE_ALL_LIT_MS) / (float) ENTRANCE_BREATH_MS;
            if (b > 1f) b = 1f;
            breath = 1f - 0.22f * (float) Math.sin(b * Math.PI);
        }
        for (int pos = 0; pos < 4; pos++) {
            int lamp = ENTRANCE_LAMP_ORDER[pos];
            float t = (elapsed - pos * ENTRANCE_STAGGER_MS) / (float) ENTRANCE_RAMP_MS;
            if (t < 0f) t = 0f;
            else if (t > 1f) t = 1f;
            t = t * t * (3f - 2f * t);
            float b = brights[lamp] / 100f;
            // 只推进亮度，不叠加任何色光/白闪；灯色与正常灯效完全一致，且不会超过 100%。
            float intro = t * breath * b;
            a[lamp] = a[lamp] * normalBlend + intro * (1f - normalBlend);
            if (a[lamp] < 0f) a[lamp] = 0f;
            else if (a[lamp] > 1f) a[lamp] = 1f;
        }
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
