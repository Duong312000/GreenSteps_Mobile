package com.greensteps.mobile.ui;

/** Optical haze only where the banner and two high-contrast landscape textures meet. */
final class BannerSeamHaze {
    static final float[] STOPS={0f,.20f,.38f,.56f,.73f,.88f,1f};
    static int[] colors(int pattern,boolean night){
        if(pattern!=0&&pattern!=2)return null;
        boolean sea=pattern==0;
        int rgb=night?(sea?0x00275660:0x00384938):(sea?0x00e2f8f5:0x00eef4e6);
        int[] alpha=sea?new int[]{0,0,63,143,116,38,0}:new int[]{0,0,52,108,85,28,0};
        if(night)for(int i=0;i<alpha.length;i++)alpha[i]=Math.round(alpha[i]*.72f);
        int[] result=new int[alpha.length];
        for(int i=0;i<alpha.length;i++)result[i]=(alpha[i]<<24)|rgb;
        return result;
    }
}