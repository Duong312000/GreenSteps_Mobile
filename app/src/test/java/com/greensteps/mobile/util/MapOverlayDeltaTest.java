package com.greensteps.mobile.util;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.greensteps.mobile.util.MapOverlayDelta.*;

public class MapOverlayDeltaTest {
    @Test public void unchangedVisualAndEqualCacheKeyRequireNoNativeSetter(){
        var previous=new MarkerState(10,106,"A",new String("number:1"),1,0);
        var refreshed=new MarkerState(10,106,"A",new String("number:1"),1,0);
        assertEquals(0,changed(previous,refreshed));
    }
    @Test public void identifiesExactPositionTitleAndIconChangesEvenWithinSameCoordinateBucket(){
        var old=new MarkerState(10,106,"A","number:1",1,0);
        assertEquals(POSITION,changed(old,new MarkerState(10.0000001,106,"A","number:1",1,0)));
        assertEquals(TITLE|ICON,changed(old,new MarkerState(10,106,"B","group:2",1,0)));
        assertEquals(ICON,changed(old,new MarkerState(10,106,"A",null,1,0)));
    }
    @Test public void selectionAndFocusedLegOnlyUpdateTheirNativeProperties(){
        var old=new MarkerState(10,106,"A","number:1",1,0);
        assertEquals(Z,changed(old,new MarkerState(10,106,"A","number:1",1,10)));
        assertEquals(ALPHA,changed(old,new MarkerState(10,106,"A","number:1",.35f,0)));
        assertEquals(ALPHA|Z,changed(old,new MarkerState(10,106,"A","number:1",.35f,10)));
    }
    @Test public void routeRequiresExactOrderCoordinatesColorAndWidth(){
        double[] route={10,106,11,107};
        assertTrue(sameRoute(route,route.clone(),1,1,8f,8f));
        assertFalse(sameRoute(route,new double[]{11,107,10,106},1,1,8f,8f));
        assertFalse(sameRoute(route,new double[]{10,106,11.001,107},1,1,8f,8f));
        assertFalse(sameRoute(route,new double[]{10,106},1,1,8f,8f));
        assertFalse(sameRoute(route,route.clone(),1,2,8f,8f));
        assertFalse(sameRoute(route,route.clone(),1,1,8f,9f));
    }
    @Test public void synthetic146PinsRefreshHasZeroVisualSettersAndOnlyTwoForSelection(){
        int setters=0,selection=0;
        for(int i=0;i<146;i++){
            var old=new MarkerState(10+i*.001,106,"Place "+i,"suggestion",1,i==0?10:0);
            var same=new MarkerState(old.lat(),old.lng(),new String(old.title()),new String("suggestion"),1,old.z());
            setters+=Integer.bitCount(changed(old,same));
            var selected=new MarkerState(old.lat(),old.lng(),old.title(),old.icon(),1,i==145?10:0);
            selection+=Integer.bitCount(changed(old,selected));
        }
        assertEquals(0,setters);assertEquals(2,selection);
    }
}
