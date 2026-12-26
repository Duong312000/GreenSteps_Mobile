package com.greensteps.mobile.ui;

/** Positions labels in screen pixels without changing the geographic route. */
final class RoutePinLayout {
    private RoutePinLayout() {}

    static void arrange(float[] x, float[] y, float[] cx, float[] cy, float gap) {
        for (int i=0;i<x.length;i++) {
            cx[i] = x[i];
            cy[i] = y[i] - gap*.46f;
            if (free(i,cx[i],cy[i],cx,cy,gap)) continue;
            int close = 0;
            for (int j=1;j<i;j++) {
                if (distance(x[i],y[i],x[j],y[j]) < distance(x[i],y[i],x[close],y[close])) close=j;
            }
            double angle = Math.atan2(y[i]-y[close],x[i]-x[close]);
            double best = Double.MAX_VALUE;
            for (int ring=1;ring<=i+1;ring++) {
                for (int k=0;k<16;k++) {
                    double a = angle + k*Math.PI/8;
                    float px = (float)(x[i]+Math.cos(a)*gap*ring);
                    float py = (float)(y[i]+Math.sin(a)*gap*ring);
                    if (!free(i,px,py,cx,cy,gap)) continue;
                    double cost = ring + .35*Math.abs(Math.sin(a)) + .22*(1-Math.cos(angle-a));
                    for (int j=0;j<x.length;j++) if (j!=i && distance(px,py,x[j],y[j]) < gap*gap*.42f) cost+=1;
                    if (cost < best) { best=cost; cx[i]=px; cy[i]=py; }
                }
                if (best < ring+1) break;
            }
        }
    }

    private static float distance(float x,float y,float a,float b) {
        return (x-a)*(x-a)+(y-b)*(y-b);
    }

    private static boolean free(int n,float x,float y,float[] cx,float[] cy,float gap) {
        for (int i=0;i<n;i++) if (distance(x,y,cx[i],cy[i]) < gap*gap*.999f) return false;
        return true;
    }

    static int hit(float x,float y,float[] cx,float[] cy,float radius) {
        int index = -1;
        float best = radius*radius;
        for (int i=0;i<cx.length;i++) {
            float d = distance(x,y,cx[i],cy[i]);
            if (d < best) { best=d; index=i; }
        }
        return index;
    }
}
