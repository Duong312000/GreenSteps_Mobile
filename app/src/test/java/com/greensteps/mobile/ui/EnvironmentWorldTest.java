package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
public class EnvironmentWorldTest {
    static double luminance(int c){double[] q={(c>>16&255)/255.0,(c>>8&255)/255.0,(c&255)/255.0};for(int i=0;i<3;i++)q[i]=q[i]<=.04045?q[i]/12.92:Math.pow((q[i]+.055)/1.055,2.4);return .2126*q[0]+.7152*q[1]+.0722*q[2];}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    @Test public void palettesAreDistinctAndReadable(){
        HashSet<Integer> navs=new HashSet<>(),patterns=new HashSet<>(),paper=new HashSet<>();
        for(EnvironmentTheme t:EnvironmentTheme.values()){
            var p=EnvironmentVisuals.profile(t);var w=EnvironmentVisuals.world(p);
            assertTrue(navs.add(w.nav()));assertTrue(patterns.add(p.pattern()));assertTrue(paper.add(w.paper()));
            assertTrue(t+" inactive nav",contrast(w.nav(),w.muted())>=4.5);
            assertTrue(t+" selected nav",contrast(w.indicator(),w.text())>=4.5);
            assertTrue(t+" paper",contrast(w.paper(),p.ink())>=4.5);
        }
        assertEquals(6,patterns.size());
    }
}
