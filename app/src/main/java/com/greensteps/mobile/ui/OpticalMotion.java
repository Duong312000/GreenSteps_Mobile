package com.greensteps.mobile.ui;

/** Continuous, deterministic atmospheric motion; no device, bitmap or UI state. */
final class OpticalMotion {
    private OpticalMotion() {}
    static float sin(float x){return (float)Math.sin(x);}
    static float smooth(float a,float b,float x){
        float t=Math.max(0f,Math.min(1f,(x-a)/(b-a)));return t*t*(3f-2f*t);
    }
    static float breathe(float t,int layer){
        return .18f+.82f*smooth(.05f,.95f,.5f+.5f*sin(t*.27f+layer*1.97f));
    }
    /** Bending of projected light by overlapping slow water waves. */
    static float caustic(float x,float seed,float t){
        return .075f*sin(x*8.3f+seed*1.17f+t*.48f)
                +.034f*sin(x*18.7f-seed*.83f-t*.37f)
                +.015f*sin(x*37.3f+seed*2.37f+t*.31f);
    }
    /** White-dominant composition: softening toward the interior. */
    static float edge(float x,float y){
        float side=1f-smooth(.11f,.28f,Math.min(x,1f-x));
        float top=1f-smooth(.30f,.57f,y);
        return side*top;
    }

    // Distinct slow optical volumes, all outside or near the composition edge.
    static int airCount(int kind){return kind==1?2:3;}
    static float airX(int kind,int n,float t){
        float sway=.024f*sin(t*(kind==1?.11f:kind==4?.20f:.16f)+n*2.9f);
        float position=.026f+(kind==4?.031f:kind==3?.010f:.018f)*n+sway;
        return n%2==0?1f-position:position;
    }
    static float airY(int kind,int n,float t){
        float base=switch(kind){case 1->.15f+.14f*n;case 2->.045f+.09f*n;case 3->.10f+.076f*n;case 4->.12f+.10f*n;default->.085f+.115f*n;};
        return base+.025f*sin(t*.24f+n*1.72f);
    }
    static float airScaleX(int kind,int n){
        return switch(kind){case 1->.31f;case 2->.12f+.015f*n;case 3->.19f;case 4->.10f+.032f*n;default->.15f+.018f*n;};
    }
    static float airScaleY(int kind,int n){
        return switch(kind){case 1->.055f+.012f*n;case 2->.19f;case 3->.16f+.015f*n;case 4->.095f+.016f*n;default->.10f+.02f*n;};
    }
    static float airAngle(int kind,int n,float t){
        float angle=switch(kind){case 1->-8f;case 2->n%2==0?26f:-26f;case 3->n%2==0?-22f:22f;case 4->-10f+8f*n;default->0f;};
        return angle+(kind==1?2f:5f)*sin(t*.19f+n);
    }
    static float airPower(int kind,int n,float t){
        return breathe(t,n+kind)*(kind==1?.13f:kind==2?.145f:kind==3?.15f:kind==4?.14f:.135f);
    }

    // Airborne photographic detail has its own natural motion: a tumbling
    // leaf, drifting grain, floating petal, and slowly turning silk fold.
    static float spriteX(int kind,int n,float phase,float t){
        float side=n%2==0?1f:-1f;
        float inward=switch(kind){case 3->.07f+.11f*phase;case 4->.075f+.075f*phase;case 5->.085f+.05f*phase;default->.08f+.09f*phase;};
        float sway=(kind==4?.021f:kind==5?.01f:.016f)*sin(t*(kind==5?.44f:.68f)+n*3.1f+phase*2.5f);
        return side>0?1f-inward+sway:inward+sway;
    }
    static float spriteY(int kind,int n,float phase,float t){
        float base=switch(kind){case 3->.34f-.21f*phase+n*.018f;case 4->.07f+.31f*phase+n*.025f;case 5->.13f+.17f*phase;default->.08f+.29f*phase+n*.035f;};
        return base+(kind==5?.012f:.018f)*sin(t*.63f+n*2.1f);
    }
    static float spriteAngle(int kind,int n,float phase,float t){
        float side=n%2==0?1f:-1f;
        return side*switch(kind){
            case 2->12f+35f*sin(t*.55f+n+phase*2f);
            case 3->18f+22f*sin(t*.49f+n+phase*1.4f);
            case 4->10f+31f*sin(t*.43f+n+phase*2.9f);
            default->10f+14f*sin(t*.39f+n+phase);
        };
    }
    static float spriteTurn(int kind,int n,float phase,float t){
        return kind==5?.78f+.22f*Math.abs(sin(t*.36f+n+phase)):.55f+.45f*Math.abs(sin(t*.51f+n+phase));
    }
}