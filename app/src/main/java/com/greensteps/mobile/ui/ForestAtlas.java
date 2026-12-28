package com.greensteps.mobile.ui;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import com.greensteps.mobile.R;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Single atlas for both the continuous foliage and one-shot reveal; never decode on a draw/input callback. */
final class ForestAtlas {
    private static final Executor IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ArrayList<Runnable> waiting=new ArrayList<>();
    private static volatile Bitmap bitmap;
    private static boolean loading,failed;
    private ForestAtlas(){}
    static Bitmap get(){return bitmap;}
    // All calls originate on the UI thread. No View is retained by the worker.
    static void request(View view,Runnable ready){
        if(bitmap!=null){if(ready!=null)ready.run();return;}
        if(failed)return;
        if(ready!=null)waiting.add(ready);
        if(loading)return;
        loading=true;
        Resources resources=view.getResources();
        IO.execute(()->{
            Bitmap decoded=null;
            try{decoded=BitmapFactory.decodeResource(resources,R.drawable.gs_forest_ornament);}
            catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsWorld","Forest atlas unavailable",e);}
            Bitmap result=decoded;
            MAIN.post(()->{
                bitmap=result;loading=false;failed=result==null;
                ArrayList<Runnable> callbacks=new ArrayList<>(waiting);waiting.clear();
                if(result!=null)for(Runnable callback:callbacks)callback.run();
            });
        });
    }
}
