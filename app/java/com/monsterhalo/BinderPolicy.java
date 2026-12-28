package com.monsterhalo;

/** Binder 路线可直接测试的纯策略：真永久、有限次数、续播收尾。 */
final class BinderPolicy {

    private BinderPolicy() {
    }

    static int repeat(boolean forever) {
        // 持续与有限都让 HAL 自己按 count 播放；count=0 才是无限。
        return -1;
    }

    static int totalTimeOverride(boolean forever) {
        return 0;
    }

    static int countOverride(boolean forever) {
        return forever ? 0 : -1;
    }

    /** 单段持续循环交给 HAL，不再由服务定时续播。 */
    static boolean systemLoopsSingle(boolean forever, int segmentCount) {
        return forever && segmentCount == 1;
    }

    /** 有限次数播完当前段后收尾；持续循环永不收尾。 */
    static boolean finishAfterSegment(boolean forever, int index, int segmentCount) {
        return !forever && index + 1 >= segmentCount;
    }

    static long nextDelay(boolean forever, long durationMs, long gapMs) {
        if (!forever) {
            return durationMs + gapMs;
        }
        long lead = Math.min(250L, Math.max(40L, durationMs / 4L));
        return Math.max(50L, durationMs - lead);
    }
}
