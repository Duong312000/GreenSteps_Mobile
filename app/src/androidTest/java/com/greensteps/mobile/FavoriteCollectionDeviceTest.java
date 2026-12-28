package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.JsonPrimitive;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.ui.FavoritesActivity;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class FavoriteCollectionDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View root,String value,boolean hint){
        if(root instanceof TextView&&root.isShown()){
            CharSequence s=hint&&root instanceof EditText?((EditText)root).getHint():hint?null:((TextView)root).getText();
            if(s!=null&&s.toString().equals(value))return root;
        }
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),value,hint);if(v!=null)return v;}return null;
    }
    private View waitText(String value,boolean hint){
        View[] hit={null};long deadline=SystemClock.elapsedRealtime()+10000;
        do{device.runOnMainSync(()->{List<View> roots=WindowInspector.getGlobalWindowViews();for(int i=roots.size()-1;i>=0;i--){View v=find(roots.get(i),value,hint);if(v!=null){hit[0]=v;break;}}});if(hit[0]!=null)return hit[0];SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Missing "+value);
    }
        private View findAction(View root,String text,boolean checkbox){
        if(root instanceof android.widget.Button&&root.isShown()&&root.isEnabled()&&root.isClickable()
                &&((TextView)root).getText().toString().equals(text)&&checkbox==(root instanceof android.widget.CheckBox))return root;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View v=findAction(g.getChildAt(i),text,checkbox);if(v!=null)return v;}
        return null;
    }
    private View waitAction(String label,boolean checkbox){
        View[] result={null};long deadline=SystemClock.elapsedRealtime()+10000;
        do{
            device.runOnMainSync(()->{List<View> roots=WindowInspector.getGlobalWindowViews();for(int i=roots.size()-1;i>=0;i--){View v=findAction(roots.get(i),label,checkbox);if(v!=null){result[0]=v;break;}}});
            if(result[0]!=null)return result[0];SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Missing enabled clickable "+(checkbox?"checkbox":"button")+": "+label);
    }
    private void tap(String label){
        View v=waitAction(label,false);device.runOnMainSync(()->{
            assertTrue("Disabled button: "+label,v.isEnabled());assertTrue("Non-clickable button: "+label,v.isClickable());
            assertTrue("Button handler failed: "+label+" ("+v.getClass().getName()+")",v.performClick());
        });device.waitForIdleSync();
    }
    private void select(String label){
        android.widget.CheckBox choice=(android.widget.CheckBox)waitAction(label,true);
        device.runOnMainSync(()->{
            assertFalse("Unexpected checked fixture: "+label,choice.isChecked());
            // CompoundButton performs its toggle even when View.performClick returns false
            // because no separate OnClickListener was registered.
            choice.performClick();assertTrue("Checkbox did not toggle: "+label,choice.isChecked());
        });device.waitForIdleSync();
    }
    private void fill(String value){View v=waitText("Tên bộ sưu tập",true);device.runOnMainSync(()->((EditText)v).setText(value));}
    private CatalogItem fixture(String id,String title){CatalogItem item=new CatalogItem();item.id=id;item.title=title;item.isTour=true;item.cost=new JsonPrimitive(120000);return item;}
    @Test public void addAssignRenameDeleteCollectionLeavesFavoritesIntact(){
        var c=device.getTargetContext();org.junit.Assume.assumeTrue(c.getPackageName().endsWith(".staging"));org.junit.Assume.assumeFalse(new SessionManager(c).isLoggedIn());
        String suffix=UUID.randomUUID().toString(),aId="qa_collection_a_"+suffix,bId="qa_collection_b_"+suffix;
        String aTitle="QA collection A "+suffix,bTitle="QA collection B "+suffix;
        String name="QA "+suffix,renamed="QA renamed "+suffix;
        GuestFavorites favorites=new GuestFavorites(c);FavoriteCollectionStore store=new FavoriteCollectionStore(c,"guest",true);
        CatalogItem first=fixture(aId,aTitle),second=fixture(bId,bTitle);assertTrue(favorites.save(first));assertTrue(favorites.save(second));
        Activity a=null;
        try{
            a=device.startActivitySync(new Intent(c,FavoritesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            tap("Bộ sưu tập");tap("+ Tạo bộ sưu tập");fill(name);tap("Lưu");select(aTitle);tap("Lưu");
            var saved=store.read().collections.stream().filter(x->name.equals(x.name)).findFirst().orElseThrow();
            assertEquals(List.of("tour:"+aId),saved.refs);
            assertTrue(favorites.contains(first));assertTrue(favorites.contains(second));
            final Activity page=a;device.runOnMainSync(()->assertEquals(1,((RecyclerView)page.findViewById(R.id.rvList)).getAdapter().getItemCount()));
            tap("Đổi tên");fill(renamed);tap("Lưu");assertEquals(renamed,store.read().find(saved.id).name);
            tap("Xóa bộ sưu tập");waitText("Xóa bộ sưu tập?",false);tap("Xóa nhóm");assertNull(store.read().find(saved.id));assertTrue(favorites.contains(first));assertTrue(favorites.contains(second));
            tap("Đóng");device.runOnMainSync(()->assertTrue(((RecyclerView)page.findViewById(R.id.rvList)).getAdapter().getItemCount()>=2));
        }finally{
            if(a!=null){final Activity screen=a;device.runOnMainSync(screen::finish);device.waitForIdleSync();}
            // Remove only this fixture's named collection, if an assertion stopped the flow.
            store.update(b->{for(var x:new ArrayList<>(b.collections))if(name.equals(x.name)||renamed.equals(x.name))b.delete(x.id);});
            favorites.remove("tour",aId);favorites.remove("tour",bId);
        }
    }
}