package com.greensteps.mobile.ui;

/** Opt-in scheduling policy only: motion phase is still absolute-time. */
final class EffectCadence {
    private EffectCadence(){}
    static final int BALANCED_INTERACTIVE_MS=33;
    static int ambientFloor(boolean balanced){return balanced?1:0;}
    static boolean requestDue(long now,long last,boolean balanced,boolean finalFrame){
        return !balanced||finalFrame||last<0||now-last>=BALANCED_INTERACTIVE_MS;
    }
    static long pendingUntil(long now,long pending,boolean balanced){
        if(!balanced)return 0L;
        return now>=pending?now+BALANCED_INTERACTIVE_MS:pending;
    }
}