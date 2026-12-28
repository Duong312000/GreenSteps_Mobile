package com.greensteps.mobile.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.greensteps.mobile.R;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BannerThemeMatrixTest {
    @Test public void capturesAllBannerThemeSeams() throws Exception {
        var device=InstrumentationRegistry.getInstrumentation();
        Context context=device.getTargetContext();
        SharedPreferences prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        String savedMode=prefs.getString("landscape_mode",null);
        String savedTheme=prefs.getString("landscape_theme",null);
        File out=new File(context.getExternalFilesDir(null),"qa-banner-matrix-haze-1658");
        assertTrue(out.exists()||out.mkdirs());
        Activity activity=null;
        String[] titles={"Ph\u00fa Y\u00ean","H\u1ed9i An","\u0110\u00e0 L\u1ea1t","\u0110\u00e0 N\u1eb5ng"};
        try {
            device.runOnMainSync(()->EnvironmentVisuals.choose(context,EnvironmentTheme.SEA));
            activity=device.startActivitySync(new Intent(context,MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",R.id.nav_explore));
            final Activity screen=activity;
            SystemClock.sleep(2000);
            device.runOnMainSync(()->{
                View caption=screen.findViewById(R.id.heroCaption);
                assertNotNull(caption);
                caption.performClick(); // pause rotation; actual banner still changes through its pager
            });
            for(EnvironmentTheme theme:EnvironmentTheme.values()){
                device.runOnMainSync(()->{
                    EnvironmentVisuals.choose(context,theme);
                    BottomNavigationView nav=screen.findViewById(R.id.bottomNav);
                    nav.setSelectedItemId(R.id.nav_profile);
                    nav.setSelectedItemId(R.id.nav_explore);
                });
                SystemClock.sleep(1500);
                for(int i=0;i<titles.length;i++){
                    final int page=i;
                    device.runOnMainSync(()->{
                        ViewPager2 pager=screen.findViewById(R.id.heroPhoto);
                        assertNotNull(pager);pager.setCurrentItem(page,false);
                    });
                    SystemClock.sleep(1450);
                    int[] region=new int[2];
                    device.runOnMainSync(()->{
                        assertEquals(theme,EnvironmentVisuals.last(context));
                        TextView name=screen.findViewById(R.id.heroTitle);
                        assertEquals(titles[page],name.getText().toString());
                        View lobby=screen.findViewById(R.id.lobbySection);
                        int[] xy=new int[2];lobby.getLocationOnScreen(xy);
                        int base=xy[1]+lobby.getHeight();
                        float dp=screen.getResources().getDisplayMetrics().density;
                        region[0]=base-Math.round(135*dp);
                        region[1]=base+Math.round(95*dp);
                    });
                    Bitmap frame=device.getUiAutomation().takeScreenshot();
                    assertNotNull(frame);
                    int top=Math.max(0,region[0]);int bottom=Math.min(frame.getHeight(),region[1]);
                    assertTrue(bottom-top>100);
                    Bitmap crop=Bitmap.createBitmap(frame,0,top,frame.getWidth(),bottom-top);
                    File dest=new File(out,theme.name()+"_"+page+".png");
                    try(FileOutputStream stream=new FileOutputStream(dest)){assertTrue(crop.compress(Bitmap.CompressFormat.PNG,100,stream));}
                    crop.recycle();frame.recycle();
                    android.util.Log.i("BannerMatrix","Captured "+theme.name()+" "+titles[page]);
                }
            }
        } finally {
            device.runOnMainSync(()->{
                SharedPreferences.Editor editor=prefs.edit();
                if(savedMode==null)editor.remove("landscape_mode");else editor.putString("landscape_mode",savedMode);
                if(savedTheme==null)editor.remove("landscape_theme");else editor.putString("landscape_theme",savedTheme);
                editor.commit();
            });
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
        }
    }
}