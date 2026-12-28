package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class BannerSeamHazeTest {
    @Test public void onlySeaAndForestNeedHaze(){
        assertNotNull(BannerSeamHaze.colors(0,false));assertNotNull(BannerSeamHaze.colors(2,false));
        for(int theme:new int[]{1,3,4,5,-1})assertNull(BannerSeamHaze.colors(theme,false));
    }
    @Test public void bothEndsAreTransparentAndOnlyMiddleIsSoftened(){
        for(int theme:new int[]{0,2}){
            int[] colors=BannerSeamHaze.colors(theme,false);
            assertEquals(BannerSeamHaze.STOPS.length,colors.length);
            assertEquals(0,colors[0]>>>24);assertEquals(0,colors[1]>>>24);assertEquals(0,colors[6]>>>24);
            assertTrue((colors[3]>>>24)>(colors[2]>>>24));
            assertTrue((colors[3]>>>24)>(colors[4]>>>24));
            assertTrue((colors[4]>>>24)>(colors[5]>>>24));
        }
    }
    @Test public void seaHasStrongerAndDarkModeHasGentlerTreatment(){
        assertTrue((BannerSeamHaze.colors(0,false)[3]>>>24)>(BannerSeamHaze.colors(2,false)[3]>>>24));
        for(int theme:new int[]{0,2})assertTrue((BannerSeamHaze.colors(theme,true)[3]>>>24)<(BannerSeamHaze.colors(theme,false)[3]>>>24));
    }
}