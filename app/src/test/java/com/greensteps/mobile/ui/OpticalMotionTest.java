package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class OpticalMotionTest {
    @Test public void waterProjectionRemainsBoundedAndContinuous() {
        for(int seed=0;seed<8;seed++)for(int x=0;x<20;x++)for(int t=0;t<40;t++){
            float a=OpticalMotion.caustic(x/20f,seed,t*.6f);
            float b=OpticalMotion.caustic(x/20f,seed,t*.6f+.005f);
            assertTrue(Math.abs(a)<=.125f);
            assertTrue(Math.abs(a-b)<.005f);
        }
    }
    @Test public void lightBreathingHasNoHardCuts() {
        for(int layer=0;layer<6;layer++)for(int t=0;t<100;t++){
            float a=OpticalMotion.breathe(t*.2f,layer);
            float b=OpticalMotion.breathe(t*.2f+.01f,layer);
            assertTrue(a>=.18f&&a<=1f);
            assertTrue(Math.abs(a-b)<.003f);
        }
    }
    @Test public void edgeFalloffLeavesContentInteriorUntouched() {
        assertEquals(0f,OpticalMotion.edge(.5f,.05f),0f);
        assertEquals(0f,OpticalMotion.edge(.04f,.60f),0f);
        assertEquals(1f,OpticalMotion.edge(.01f,.10f),0f);
        assertEquals(OpticalMotion.edge(.12f,.15f),OpticalMotion.edge(.88f,.15f),.0001f);
    }

    @Test public void distinctAtmosphereVolumesStayNearEdgesAndAreContinuous(){
        java.util.Set<String> profiles=new java.util.HashSet<>();
        for(int k=1;k<6;k++){
            profiles.add(OpticalMotion.airScaleX(k,0)+"/"+OpticalMotion.airScaleY(k,0)+"/"+OpticalMotion.airAngle(k,0,0));
            assertTrue(OpticalMotion.airCount(k)<=3);
            for(int n=0;n<OpticalMotion.airCount(k);n++)for(int step=0;step<160;step++){
                float t=step*.34f,x=OpticalMotion.airX(k,n,t),y=OpticalMotion.airY(k,n,t);
                assertTrue(x>=0&&x<=1&&Math.min(x,1-x)<.15f);
                assertTrue(y>=0&&y<.5f);
                assertTrue(Math.abs(x-OpticalMotion.airX(k,n,t+.01f))<.001f);
                assertTrue(Math.abs(y-OpticalMotion.airY(k,n,t+.01f))<.001f);
                assertTrue(OpticalMotion.airPower(k,n,t)>0&&OpticalMotion.airPower(k,n,t)<=.16f);
                assertTrue(Math.abs(OpticalMotion.airAngle(k,n,t))<=35f);
            }
        }
        assertEquals(5,profiles.size());
    }

    @Test public void naturalDriftDiffersWithoutLeavingTheProtectedEdges(){
        for(int k=2;k<6;k++)for(int n=0;n<3;n++)for(int i=0;i<100;i++){
            float phase=i/100f,time=i*.23f;
            float x=OpticalMotion.spriteX(k,n,phase,time),y=OpticalMotion.spriteY(k,n,phase,time);
            assertTrue(x>=0&&x<=1&&Math.min(x,1-x)<.22f);
            assertTrue(y>0&&y<.50f);
            assertTrue(OpticalMotion.spriteTurn(k,n,phase,time)>=.55f&&OpticalMotion.spriteTurn(k,n,phase,time)<=1f);
            assertTrue(Math.abs(OpticalMotion.spriteAngle(k,n,phase,time))<=50f);
        }
        assertTrue(OpticalMotion.spriteY(3,0,.8f,0)<OpticalMotion.spriteY(3,0,.2f,0)); // grain in upward breeze
        assertTrue(OpticalMotion.spriteY(2,0,.8f,0)>OpticalMotion.spriteY(2,0,.2f,0)); // leaf falls
        assertNotEquals(OpticalMotion.spriteAngle(4,0,.5f,3f),OpticalMotion.spriteAngle(5,0,.5f,3f),.001f);
    }
}