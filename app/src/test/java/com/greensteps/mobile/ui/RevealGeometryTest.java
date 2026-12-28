package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class RevealGeometryTest {
 @Test public void startsWithOldPageAndEndsWithNewPageForEveryTheme(){
    for(int k=0;k<6;k++)for(boolean direction:new boolean[]{true,false})for(int y=0;y<=100;y+=10){
      assertFalse(RevealGeometry.incomingHit(k,0,0,y,100,100,direction));
      assertFalse(RevealGeometry.incomingHit(k,0,100,y,100,100,direction));
      assertTrue(RevealGeometry.incomingHit(k,1,0,y,100,100,direction));
      assertTrue(RevealGeometry.incomingHit(k,1,100,y,100,100,direction));
    }
 }
 @Test public void touchOnlyActivatesVisibleNewPage(){
    for(int k=0;k<6;k++){
      assertTrue(RevealGeometry.incomingHit(k,.5f,4,50,100,100,true));
      assertFalse(RevealGeometry.incomingHit(k,.5f,96,50,100,100,true));
      assertTrue(RevealGeometry.incomingHit(k,.5f,96,50,100,100,false));
      assertFalse(RevealGeometry.incomingHit(k,.5f,4,50,100,100,false));
    }
 }
 @Test public void rectangularCoverageAndBandAlwaysContainTheTrueSampledFront(){
   int w=720;
   for(int k=0;k<6;k++)for(boolean forward:new boolean[]{true,false})for(int step=0;step<=100;step++){
      float p=step/100f,min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
      for(int i=0;i<=72;i++){float x=RevealGeometry.front(k,p,i/72f,w,forward);min=Math.min(min,x);max=Math.max(max,x);}
      int l=RevealGeometry.bandLeft(min,w),r=RevealGeometry.bandRight(max,w);
      assertTrue(l>=0&&r<=w&&l<=r);
      for(boolean left:new boolean[]{true,false}){
        int state=RevealGeometry.maskCoverage(left,min,max,w);
        if(state>0)assertTrue(left?min>=w:max<=0);
        if(state<0)assertTrue(left?max<=0:min>=w);
      }
      if(max>0&&min<w){
        for(int i=0;i<=72;i++){float x=RevealGeometry.front(k,p,i/72f,w,forward);if(x>=0&&x<=w)assertTrue(x>=l&&x<=r);}
      }
   }
 }}