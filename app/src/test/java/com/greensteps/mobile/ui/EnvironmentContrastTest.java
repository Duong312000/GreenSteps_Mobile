package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class EnvironmentContrastTest {
    static double linear(int component){double x=component/255.0;return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    static double luminance(int color){return .2126*linear((color>>16)&255)+.7152*linear((color>>8)&255)+.0722*linear(color&255);}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return(Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    @Test public void everyThemeHasReadableActionColorInBothModes(){
        for(EnvironmentTheme t:EnvironmentTheme.values()){
            var p=EnvironmentVisuals.profile(t);
            assertTrue(t+" white on action",contrast(0xffffffff,p.ink())>=4.5);
            assertTrue(t+" dark on action",contrast(0xff172f21,p.accent())>=4.5);
            assertTrue(t+" selection",contrast(p.ink(),p.soft())>=4.5);
        }
    }
}
