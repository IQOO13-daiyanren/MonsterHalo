package com.monsterhalo;

import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;

/**
 * 轻量物理动效：真的按阻尼弹簧方程积分（不用 androidx，也不靠 overshoot 插值硬凑）。
 * 加速度 = -k·位移 - c·速度，每帧积分，所以按下的回弹、落位的手感是真的。
 *
 * 所有动画都按真实帧间隔积分，不依赖刷新率；同一个 view 的新动画会
 * 继承旧动画的速度，不会出现“按一半松手时速度突然归零”的顿挫。
 */
public final class Fx {

    private Fx() {}

    private static final java.util.WeakHashMap<View, ValueAnimator> RUNNING =
            new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, float[]> STATE =
            new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, Boolean> LONG_PRESSED =
            new java.util.WeakHashMap<>();
    private static final long SPRING_DURATION_MS = 1000L;
    public static final int STYLE_BUTTON = 0;
    public static final int STYLE_CARD = 1;
    public static final int STYLE_SMALL = 2;
    public static final int STYLE_NONE = 3;
    // Visible but tasteful: a quick compress plus glass-background transparency breath.
    private static final float BUTTON_PRESS_SCALE = 0.87f;
    private static final float CARD_PRESS_SCALE = 0.93f;
    private static final float SMALL_PRESS_SCALE = 0.80f;
    private static final float MIN_SAFE_SCALE = 0.76f;
    private static final float MAX_SAFE_SCALE = 1.06f;
    private static final float PRESS_LIFT_Z = 8f;
    private static final java.util.WeakHashMap<View, Float> BASE_Z =
            new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, Runnable> Z_RESET =
            new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, Integer> BG_ALPHA =
            new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, ValueAnimator> BG_ANIM =
            new java.util.WeakHashMap<>();

    /** 松手回弹会略微超过 1；父容器不能再把超出部分裁回圆角方框。 */
    private static void allowOverflow(View v) {
        ViewParent p = v.getParent();
        while (p != null) {
            if (p instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) p;
                // ScrollView 自己必须继续裁剪；否则滚动后的内容会画到顶栏/状态栏上。
                if (g instanceof ScrollView) break;
                if (g.getClipChildren() || g.getClipToPadding()) {
                    g.setClipChildren(false);
                    g.setClipToPadding(false);
                }
            }
            p = p.getParent();
        }
    }

    /** 按下的按钮临时抬高，避免被同排后绘制的邻居盖住边缘。 */
    private static void liftForPress(View v) {
        Runnable old = Z_RESET.remove(v);
        if (old != null) v.removeCallbacks(old);
        Float base = BASE_Z.get(v);
        if (base == null) {
            base = v.getTranslationZ();
            BASE_Z.put(v, base);
        }
        v.setTranslationZ(base + PRESS_LIFT_Z);
    }

    private static void settleAfterRelease(View v) {
        if (!BASE_Z.containsKey(v)) return;
        Runnable old = Z_RESET.remove(v);
        if (old != null) v.removeCallbacks(old);
        final float base = BASE_Z.get(v);
        Runnable r = new Runnable() {
            @Override public void run() {
                v.setTranslationZ(base);
                BASE_Z.remove(v);
                if (Z_RESET.get(v) == this) Z_RESET.remove(v);
            }
        };
        Z_RESET.put(v, r);
        v.postDelayed(r, 700L);
    }

    private static void cancelOnDetach(final View v, final ValueAnimator a) {
        final View.OnAttachStateChangeListener l = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
            }
            @Override public void onViewDetachedFromWindow(View view) {
                a.cancel();
                view.removeOnAttachStateChangeListener(this);
            }
        };
        v.addOnAttachStateChangeListener(l);
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                v.removeOnAttachStateChangeListener(l);
            }
        });
    }

    /** 阻尼弹簧：把 view 的缩放从当前值弹到 to。同一个 view 的新动画会取消旧动画，绝不叠加。 */
    public static void springScale(final View v, float from, float to, float k, float c) {
        ValueAnimator old = RUNNING.get(v);
        float[] st = STATE.get(v);
        if (st == null) {
            st = new float[]{v.getScaleX(), 0f, 0f};
            STATE.put(v, st);
        }
        // 中断时保留旧速度和当前缩放；旧动画的 cancel 不会清掉 STATE。
        st[0] = v.getScaleX();
        st[2] = 0f;
        if (old != null) old.cancel();

        if (!ValueAnimator.areAnimatorsEnabled()) {
            v.setScaleX(to);
            v.setScaleY(to);
            STATE.remove(v);
            RUNNING.remove(v);
            return;
        }

        final float[] state = st;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(SPRING_DURATION_MS);
        a.addUpdateListener(an -> {
            long now = SystemClock.uptimeMillis();
            float dt = state[2] == 0f ? 1f / 60f
                    : Math.min(0.05f, (now - state[2]) / 1000f);
            state[2] = now;
            // 硬弹簧在低帧率下大步长会数值发散；拆成 <=8ms 的小步再积分。
            if (dt <= 0f || Float.isNaN(dt) || Float.isInfinite(dt)) dt = 1f / 60f;
            int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
            float h = dt / steps;
            for (int s = 0; s < steps; s++) {
                for (int i = 0; i < 2; i++) {
                    float acc = -k * (state[0] - to) - c * state[1];
                    state[1] += acc * h;
                    state[0] += state[1] * h;
                }
            }
            if (Float.isNaN(state[0]) || Float.isInfinite(state[0])) state[0] = to;
            if (Float.isNaN(state[1]) || Float.isInfinite(state[1])) state[1] = 0f;
            state[0] = Math.max(MIN_SAFE_SCALE, Math.min(MAX_SAFE_SCALE, state[0]));
            v.setScaleX(state[0]);
            v.setScaleY(state[0]);
            if (Math.abs(state[0] - to) < 0.001f && Math.abs(state[1]) < 0.02f) {
                state[0] = to;
                state[1] = 0f;
                v.setScaleX(to);
                v.setScaleY(to);
                STATE.remove(v);
                a.cancel();
            }
        });
        final boolean[] cancelled = {false};
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(android.animation.Animator animator) {
                cancelled[0] = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animator) {
                if (!cancelled[0] && RUNNING.get(v) == a) {
                    // 结束时精确落到目标值，避免动画被系统缩短或跳帧时停在中间。
                    v.setScaleX(to);
                    v.setScaleY(to);
                    STATE.remove(v);
                }
                if (RUNNING.get(v) == a) RUNNING.remove(v);
            }
        });
        cancelOnDetach(v, a);
        RUNNING.put(v, a);
        a.start();
    }

    /** 按下：Apple 式轻微压缩，松手带一点阻尼回弹。 */
    public static void press(final View v) {
        press(v, STYLE_BUTTON);
    }

    public static void press(final View v, final int style) {
        if (style == STYLE_NONE) return;
        // 按下和松手的弹簧会缩/弹到边界外；先放开所有祖先的裁剪并抬高当前按钮，
        // 否则圆角边缘会被卡片/相邻按钮的矩形边界遮住。
        allowOverflow(v);
        liftForPress(v);
        if (style == STYLE_CARD) {
            springScale(v, v.getScaleX(), CARD_PRESS_SCALE, 820f, 36f);
            animateBackground(v, 0.78f);
        } else if (style == STYLE_SMALL) {
            springScale(v, v.getScaleX(), SMALL_PRESS_SCALE, 820f, 36f);
            animateBackground(v, 0.50f);
        } else {
            springScale(v, v.getScaleX(), BUTTON_PRESS_SCALE, 820f, 36f);
            animateBackground(v, 0.54f);
        }
    }

    /** 松手：快速回到原大小，玻璃按钮只轻轻描一下边就稳住。 */
    public static void release(final View v) {
        release(v, STYLE_BUTTON);
    }

    public static void release(final View v, final int style) {
        if (style == STYLE_NONE) return;
        springScale(v, v.getScaleX(), 1f, 310f, 14f);
        restoreBackground(v);
        settleAfterRelease(v);
    }

    /** Short glass "breath": fade the background slightly while the button is held. */
    private static void animateBackground(final View v, float factor) {
        Drawable d = v.getBackground();
        if (d == null) return;
        ValueAnimator old = BG_ANIM.remove(v);
        if (old != null) old.cancel();
        Integer base = BG_ALPHA.get(v);
        if (base == null) {
            base = d.getAlpha();
            BG_ALPHA.put(v, base);
        }
        int target = Math.max(0, Math.min(255, Math.round(base * factor)));
        if (!ValueAnimator.areAnimatorsEnabled()) {
            d.setAlpha(target);
            return;
        }
        final ValueAnimator a = ValueAnimator.ofInt(d.getAlpha(), target);
        a.setDuration(90L);
        a.setInterpolator(new DecelerateInterpolator(2f));
        a.addUpdateListener(animation -> d.setAlpha((Integer) animation.getAnimatedValue()));
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (BG_ANIM.get(v) == a) BG_ANIM.remove(v);
            }
        });
        BG_ANIM.put(v, a);
        a.start();
    }

    private static void restoreBackground(final View v) {
        final Drawable d = v.getBackground();
        final Integer base = BG_ALPHA.get(v);
        if (d == null || base == null) return;
        ValueAnimator old = BG_ANIM.remove(v);
        if (old != null) old.cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            d.setAlpha(base);
            BG_ALPHA.remove(v);
            return;
        }
        final ValueAnimator a = ValueAnimator.ofInt(d.getAlpha(), base);
        a.setDuration(200L);
        a.setInterpolator(new DecelerateInterpolator(1.8f));
        a.addUpdateListener(animation -> d.setAlpha((Integer) animation.getAnimatedValue()));
        final boolean[] cancelled = {false};
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(android.animation.Animator animation) {
                cancelled[0] = true;
            }
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled[0] && BG_ANIM.get(v) == a) {
                    if (v.getBackground() == d) d.setAlpha(base);
                    BG_ANIM.remove(v);
                    BG_ALPHA.remove(v);
                }
            }
        });
        BG_ANIM.put(v, a);
        a.start();
    }

    /** 给一个可点击 View 接上按压回弹 + 触觉反馈；自己实现 OnTouch，返回 false 不抢点击。 */
    public static void pressable(final View v, final int hapticLevel) {
        pressable(v, hapticLevel, STYLE_BUTTON);
    }

    public static void pressable(final View v, final int hapticLevel, final int style) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    LONG_PRESSED.remove(view);
                    if (view.isEnabled()) {
                        press(view, style);
                    }
                } else if (a == MotionEvent.ACTION_UP) {
                    release(view, style);
                    Boolean longPressed = LONG_PRESSED.remove(view);
                    if (view.isEnabled()) {
                        float x = e.getX(), y = e.getY();
                        boolean inside = x >= 0 && y >= 0
                                && x <= view.getWidth() && y <= view.getHeight();
                        if (inside && longPressed == null) {
                            Haptics.tap(view.getContext(), hapticLevel);
                        }
                    }
                } else if (a == MotionEvent.ACTION_CANCEL) {
                    release(view, style);
                    LONG_PRESSED.remove(view);
                }
                return false;
            }
        });
    }

    /** 长按弹窗等场景记一下，避免松手时再补一次轻触震动。 */
    public static void noteLongPress(View v) {
        LONG_PRESSED.put(v, Boolean.TRUE);
    }

    /** 点一下的轻微「弹跳」反馈。 */
    public static void pop(final View v) {
        springScale(v, v.getScaleX(), 1.04f, 640f, 21f);
        v.postDelayed(() -> {
            if (v.isAttachedToWindow() && RUNNING.get(v) != null) {
                springScale(v, v.getScaleX(), 1f, 430f, 25f);
            }
        }, 120);
    }

    /** 进场：淡入 + 从下方弹性落位。 */
    public static void enter(final View v, long delay, float rise) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
            return;
        }
        v.setAlpha(0f);
        v.setTranslationY(rise);
        v.postDelayed(() -> {
            if (!v.isAttachedToWindow()) return;
            v.animate().alpha(1f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            final float[] pos = {rise};
            final float[] vel = {0f};
            final long[] last = {0};
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(620);
            a.addUpdateListener(an -> {
                long now = SystemClock.uptimeMillis();
                float dt = last[0] == 0 ? 1f / 60f : Math.min(0.05f, (now - last[0]) / 1000f);
                last[0] = now;
                for (int i = 0; i < 2; i++) {
                    float acc = -260f * pos[0] - 26f * vel[0];
                    vel[0] += acc * dt;
                    pos[0] += vel[0] * dt;
                }
                v.setTranslationY(pos[0]);
            });
            cancelOnDetach(v, a);
            a.start();
        }, Math.max(0L, delay));
    }

    /** 文字/内容切换时的淡入淡出，避免生硬跳变。 */
    public static void fadeSwap(final View v, final Runnable change) {
        v.animate().cancel();
        v.animate().alpha(0f).setDuration(80).withEndAction(() -> {
            change.run();
            if (v.isAttachedToWindow()) {
                v.animate().alpha(1f).setDuration(170).start();
            } else {
                v.setAlpha(1f);
            }
        }).start();
    }

    /** 带一点落位感的横向冲量（给选中指示）。 */
    public static void nudge(final View v, float dx) {
        final float[] pos = {dx};
        final float[] vel = {0f};
        final long[] last = {0};
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(760);
        a.addUpdateListener(an -> {
            long now = SystemClock.uptimeMillis();
            float dt = last[0] == 0 ? 1f / 60f : Math.min(0.05f, (now - last[0]) / 1000f);
            last[0] = now;
            for (int i = 0; i < 2; i++) {
                float acc = -420f * pos[0] - 30f * vel[0];
                vel[0] += acc * dt;
                pos[0] += vel[0] * dt;
            }
            v.setTranslationX(pos[0]);
        });
        cancelOnDetach(v, a);
        a.start();
    }
}
