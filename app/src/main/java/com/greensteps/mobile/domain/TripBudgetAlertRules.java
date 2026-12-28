package com.greensteps.mobile.domain;

/** Crossing rules only: the plan estimate is not a balance or a payment limit. */
public final class TripBudgetAlertRules {
    private TripBudgetAlertRules() {}
    public static int band(long planned,long net) {
        if(planned<=0||net<0)return -1;
        if(net>=planned)return 100;
        // ceil(4*planned/5) without multiplication overflow.
        long threshold=planned-planned/5;
        return net>=threshold?80:0;
    }
    public static int crossing(long baseline,long currentPlan,long oldNet,long newNet) {
        if(baseline!=currentPlan)return 0;
        int before=band(currentPlan,oldNet),after=band(currentPlan,newNet);
        return before>=0&&after>before?after:0;
    }
}