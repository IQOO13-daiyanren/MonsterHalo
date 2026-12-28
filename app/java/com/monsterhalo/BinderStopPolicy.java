package com.monsterhalo;

/** Binder 停灯判定的纯逻辑：必须 stopAll 与黑帧都成功才清 pending。 */
final class BinderStopPolicy {

    static final int MAX_RETRIES = 10;

    private BinderStopPolicy() {
    }

    static boolean cleaned(boolean stoppedAll, boolean blackFrameAccepted) {
        return stoppedAll && blackFrameAccepted;
    }

    static boolean retryAllowed(int attempts) {
        return attempts < MAX_RETRIES;
    }
}
