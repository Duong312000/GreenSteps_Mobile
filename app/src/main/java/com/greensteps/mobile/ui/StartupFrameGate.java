package com.greensteps.mobile.ui;
/** Only schedules decorative launch work after a sustained sequence of responsive frames. */
final class StartupFrameGate {
    private long first=-1,last=-1;
    private int healthy, observed;
    boolean ready(long now){
        if(first<0){first=last=now;return false;}
        long delta=now-last;last=now;observed++;
        if(delta>0&&delta<=100)healthy++;
        else healthy=0;
        return (healthy>=12&&now-first>=350)||(observed>=3&&now-first>=4500);
    }
}