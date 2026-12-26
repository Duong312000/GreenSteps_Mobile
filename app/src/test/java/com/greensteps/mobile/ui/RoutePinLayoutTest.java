package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class RoutePinLayoutTest {
    @Test public void coincidentStopsRemainSelectable() {
        float[] x={180,180,180,180,180},y={300,300,300,300,300};
        float[] a=new float[5],b=new float[5];
        RoutePinLayout.arrange(x,y,a,b,48);
        for(int i=0;i<5;i++){
            assertEquals(i,RoutePinLayout.hit(a[i],b[i],a,b,24));
            for(int j=0;j<i;j++) assertTrue(Math.hypot(a[i]-a[j],b[i]-b[j])>47.9);
        }
        assertEquals(-1,RoutePinLayout.hit(0,0,a,b,24));
    }
    @Test public void zoomRestoresOriginalAlignment() {
        float[] x={150,156,163},y={300,301,298};
        float[] a=new float[3],b=new float[3];
        RoutePinLayout.arrange(x,y,a,b,48);
        assertTrue(Math.hypot(a[1]-a[0],b[1]-b[0])>47.9);
        x[1]=220; x[2]=290;
        RoutePinLayout.arrange(x,y,a,b,48);
        assertArrayEquals(x,a,.01f);
    }
}
