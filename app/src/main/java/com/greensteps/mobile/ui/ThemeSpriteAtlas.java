package com.greensteps.mobile.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** A tiny original photographic alpha atlas; decoding is never performed in draw or touch. */
final class ThemeSpriteAtlas {
    private static final int[] IDS={R.drawable.gs_vfx_leaf_light,R.drawable.gs_vfx_leaf_dark,
            R.drawable.gs_vfx_petal_light,R.drawable.gs_vfx_petal_dark,R.drawable.gs_vfx_rice,R.drawable.gs_vfx_silk};
    private static final AtomicBoolean LOADING=new AtomicBoolean();
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final ArrayList<WeakReference<View>> WAITING=new ArrayList<>();
    private static volatile Bitmap[] sprites;
    private ThemeSpriteAtlas(){}
    static void request(View owner){
        if(sprites!=null)return;
        synchronized(WAITING){boolean seen=false;for(var ref:WAITING)if(ref.get()==owner){seen=true;break;}if(!seen)WAITING.add(new WeakReference<>(owner));}
        if(!LOADING.compareAndSet(false,true))return;
        Resources res=owner.getResources();
        Motion.VFX_IO.execute(()->{
            Bitmap[] ready=new Bitmap[IDS.length];
            try{for(int i=0;i<IDS.length;i++){BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;ready[i]=BitmapFactory.decodeResource(res,IDS[i],opts);}}
            catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsVFX","Using native fallback particles",e);}
            sprites=ready;LOADING.set(false);
            UI.post(()->{synchronized(WAITING){for(var ref:WAITING){View v=ref.get();if(v!=null&&v.isAttachedToWindow())v.invalidate();}WAITING.clear();}});
        });
    }
    @Nullable static Bitmap get(int kind,int variant){
        Bitmap[] a=sprites;if(a==null)return null;
        int index=switch(kind){case 2->variant%2==0?0:1;case 3->4;case 4->variant%2==0?2:3;case 5->5;default->-1;};
        return index<0?null:a[index];
    }
}
