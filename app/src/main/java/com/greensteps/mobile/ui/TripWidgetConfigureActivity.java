package com.greensteps.mobile.ui;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.greensteps.mobile.data.local.LocalTourDraftStore;
import com.greensteps.mobile.widget.TripWidgetProvider;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.R;
import java.util.List;

/** Invoked by the launcher to explicitly select an eligible guest-local itinerary. */
public final class TripWidgetConfigureActivity extends AppCompatActivity {
    private int widgetId;
    private LinearLayout body;
    private boolean busy;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        widgetId=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        setResult(RESULT_CANCELED);
        if(!TripWidgetProvider.validId(this,widgetId)){finish();return;}
        ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(18),dp(18),dp(24));body.setBackgroundColor(getColor(R.color.gs_bg_canvas));scroll.addView(body);setContentView(scroll);InsetsHelper.applyTopAndBottomInsets(scroll);
        message("Lịch trên màn hình chính",20,true);
        message("Chọn một chuyến đi khách đã lưu trên thiết bị. Widget chỉ hiện mốc giờ, ngày và thời điểm cập nhật. Không hiện tên chuyến, địa điểm, ghi chú hoặc vé. Không tự đồng bộ hay xin quyền.",14,false);
        message("Đang đọc lịch trên máy…",14,false);
        TripWidgetProvider.execute(()->{
            List<ItineraryModels.ItineraryItem> rows;
            try{rows=new LocalTourDraftStore(getApplicationContext()).listWidgetGuest();}catch(RuntimeException e){rows=java.util.Collections.emptyList();}
            final List<ItineraryModels.ItineraryItem> choices=rows;
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;showChoices(choices);});
        });
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void message(String text,int size,boolean bold){TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(getColor(R.color.gs_text_primary));if(bold)t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);t.setPadding(0,dp(8),0,dp(8));body.addView(t);}
    private void button(String label,Runnable run){MaterialButton b=new MaterialButton(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->run.run());body.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private void showChoices(List<ItineraryModels.ItineraryItem> choices){
        body.removeAllViews();message("Lịch trên màn hình chính",20,true);
        message("Mốc giờ chỉ hiển thị theo lần cập nhật, không theo dõi thời gian thực. Tắt hoặc xóa widget từ màn hình chính bất cứ lúc nào.",14,false);
        if(!TripWidgetProvider.guest(this)){message("Tính năng hiện chỉ dành cho lịch cá nhân của khách chưa đăng nhập.",14,false);}
        else if(choices.isEmpty())message("Chưa có lịch khách đang hoạt động trên máy. Tạo lịch trong ứng dụng trước.",14,false);
        else for(ItineraryModels.ItineraryItem choice:choices)button(choice.title==null||com.greensteps.mobile.util.CompatText.isBlank(choice.title)?"Lịch trên máy":choice.title,()->choose(choice.id));
        button("Hủy",this::finish);
    }
    private void choose(String tripId){
        if(busy)return;busy=true;
        TripWidgetProvider.execute(()->{
            boolean success=false;try{success=TripWidgetProvider.configure(getApplicationContext(),widgetId,tripId);}catch(RuntimeException ignored){}
            final boolean ok=success;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;
                if(ok){setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId));finish();}
                else Toast.makeText(this,"Không thể chọn lịch này. Kiểm tra lại lịch hoặc phiên khách.",Toast.LENGTH_LONG).show();
            });
        });
    }
}