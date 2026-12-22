package com.monsterhalo;

import android.animation.ValueAnimator;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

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
    private static final java.util.WeakHashMap<View, Long> LONG_PRESSED =
            new java.util.WeakHashMap<>();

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
        a.setDuration(700);
        a.addUpdateListener(an -> {
            long now = SystemClock.uptimeMillis();
            float dt = state[2] == 0f ? 1f / 60f
                    : Math.min(0.05f, (now - state[2]) / 1000f);
            state[2] = now;
            for (int i = 0; i < 2; i++) {
                float acc = -k * (state[0] - to) - c * state[1];
                state[1] += acc * dt;
                state[0] += state[1] * dt;
            }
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

    /** 按下：快速收缩（硬弹簧、强阻尼）。 */
    public static void press(final View v) {
        springScale(v, v.getScaleX(), 0.93f, 900f, 46f);
    }

    /** 松手：回弹（弹簧略软，有轻微过冲）。 */
    public static void release(final View v) {
        springScale(v, v.getScaleX(), 1f, 520f, 28f);
    }

    /** 给一个可点击 View 接上按压回弹 + 触觉反馈；自己实现 OnTouch，返回 false 不抢点击。 */
    public static void pressable(final View v, final int hapticLevel) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    LONG_PRESSED.remove(view);
                    if (view.isEnabled()) press(view);
                } else if (a == MotionEvent.ACTION_UP) {
                    release(view);
                    if (view.isEnabled()) {
                        Long lastLong = LONG_PRESSED.remove(view);
                        long now = SystemClock.uptimeMillis();
                        float x = e.getX(), y = e.getY();
                        boolean inside = x >= 0 && y >= 0
                                && x <= view.getWidth() && y <= view.getHeight();
                        if (inside && (lastLong == null || now - lastLong > 600L)) {
                            Haptics.tap(view.getContext(), hapticLevel);
                        }
                    }
                } else if (a == MotionEvent.ACTION_CANCEL) {
                    release(view);
                }
                return false;
            }
        });
    }

    /** 长按弹窗等场景记一下，避免松手时再补一次轻触震动。 */
    public static void noteLongPress(View v) {
        LONG_PRESSED.put(v, SystemClock.uptimeMillis());
    }

    /** 点一下的「弹跳」反馈。 */
    public static void pop(final View v) {
        springScale(v, v.getScaleX(), 1.14f, 640f, 21f);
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
