package com.greensteps.mobile.ui;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.widget.TripWidgetProvider;

/** Internal pending-intent router. Never trusts a trip ID supplied from the launcher. */
public final class TripWidgetOpenActivity extends ComponentActivity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        int id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        if(!TripWidgetProvider.validId(this,id)){finish();return;}
        TripWidgetProvider.execute(()->{
            String trip;
            try{trip=TripWidgetProvider.selected(getApplicationContext(),id);}catch(RuntimeException e){trip=null;}
            final String selected=trip;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;
                var drafts=new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
                if(selected!=null&&TripWidgetProvider.guest(this)&&drafts.privateOwner(selected)==null&&!drafts.isArchived(selected)&&drafts.workspaceAccessible(selected,null))
                    startActivity(TripWorkspace.intent(this,TripTodayActivity.class,selected,true));
                else {Toast.makeText(this,"Hãy chọn lại lịch khách trên máy.",Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(this,TripWidgetConfigureActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));}
                finish();
            });
        });
    }
}