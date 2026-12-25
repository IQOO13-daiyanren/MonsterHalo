package com.monsterhalo;

/** 充电时，电量 start%–end% 使用 effect。end 最大 99；100% 由独立充满效果处理。 */
final class ChargeRule {
    int start;
    int end;
    ChargeEffect effect = ChargeEffect.defaults();

    ChargeRule copy() {
        ChargeRule r = new ChargeRule();
        r.start = start;
        r.end = end;
        r.effect = effect == null ? ChargeEffect.defaults() : effect.copy();
        return r;
    }
}
