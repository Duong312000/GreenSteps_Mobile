package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.OpenMeteoWeatherClient;
import com.greensteps.mobile.data.network.WeatherTransport;
import com.greensteps.mobile.domain.TripWeatherForecast;
import com.greensteps.mobile.domain.TripWeatherForecast.Point;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import retrofit2.*;
import java.util.*;

/** A forecast for exactly one itinerary stop; no GPS, background refresh, cache or itinerary mutation. */
public final class TripWeatherActivity extends AppCompatActivity {
    private static volatile WeatherTransport stagingFixture;
    /** A deterministic test seam is restricted to diagnostic staging builds. */
    public static void installStagingFixture(WeatherTransport fixture){
        if(!BuildConfig.STAGING||!BuildConfig.DEBUG||!BuildConfig.LOCAL_DIAGNOSTICS)throw new SecurityException("Staging fixture only");
        stagingFixture=fixture;
    }
    private static boolean demoEnabled(){return BuildConfig.DEBUG||BuildConfig.STAGING;}
    private static boolean fixtureEnabled(){return BuildConfig.STAGING&&BuildConfig.DEBUG&&BuildConfig.LOCAL_DIAGNOSTICS&&stagingFixture!=null;}
    private TripWorkspace workspace;
    private TripHubData.Stop stop;
    private Point point;
    private TextView title,status;
    private LinearLayout results;
    private MaterialButton fetchButton;
    private boolean active,busy;
    private int generation;
    private long lastRequest;
    private WeatherTransport.Cancelable request;
    private Call<FullApiModels.ItineraryDetailResponse> access;
    private AlertDialog consent;
    private String selectedId;
    public static TripHubData.Stop findStop(List<TripHubData.Stop> stops,String id){
        if(stops==null||id==null||id.isEmpty())return null;TripHubData.Stop found=null;
        for(TripHubData.Stop s:stops)if(s!=null&&id.equals(s.id())){if(found!=null)return null;found=s;}return found;
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);selectedId=getIntent().getStringExtra("stop_id");workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null){finish();return;}stop=findStop(workspace.stops,selectedId);point=stop==null?null:Point.from(stop.lat(),stop.lng());build();
    }
    @Override protected void onStart(){
        active=true;super.onStart();
        if(workspace==null||!workspace.isCurrent(this)){finish();return;}
        refreshPoint();idleLabel();
    }
    @Override protected void onStop(){
        active=false;++generation;busy=false;
        if(access!=null){access.cancel();access=null;}if(request!=null){request.cancel();request=null;}
        if(consent!=null){consent.dismiss();consent=null;}
        if(results!=null)results.removeAllViews();
        super.onStop();
    }
    private void refreshPoint(){
        TripWorkspace fresh=TripWorkspace.open(this,getIntent());
        if(fresh==null||workspace==null||!workspace.id.equals(fresh.id)||!workspace.scope.equals(fresh.scope)){finish();return;}
        workspace=fresh;stop=findStop(workspace.stops,selectedId);point=stop==null?null:Point.from(stop.lat(),stop.lng());
        title.setText(stop==null?"Điểm dừng không còn trong lịch":stop.name());
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(getColor(R.color.gs_text_primary));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;}
    private TextView small(String s){TextView t=text(s,13,false);t.setTextColor(getColor(R.color.gs_text_secondary));return t;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout p,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);p.addView(v,lp);}
    private void build(){
        LinearLayout root=col();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(8),0,dp(12),0);head.setBackgroundColor(getColor(R.color.gs_bg_primary));
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setContentDescription("Quay lại");android.util.TypedValue ripple=new android.util.TypedValue();getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true);if(ripple.resourceId!=0)back.setBackgroundResource(ripple.resourceId);
        back.setOnClickListener(v->finish());head.addView(back,new LinearLayout.LayoutParams(dp(48),dp(52)));head.addView(text("Thời tiết tại điểm dừng",20,true),new LinearLayout.LayoutParams(0,-2,1));root.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout content=col();content.setPadding(dp(16),dp(14),dp(16),dp(20));scroll.addView(content);
        title=text(stop==null?"Điểm dừng không còn trong lịch":stop.name(),23,true);add(content,title,0);
        add(content,small("Dự báo tại tọa độ của điểm trong lịch trình, không phải vị trí GPS của bạn. Xem hiện tại và tối đa 3 ngày theo giờ địa phương."),8);
        add(content,small("Dữ liệu mô hình dự báo, không phải cảnh báo an toàn chính thức. Nếu chuyến đi xa hơn 3 ngày, hãy xem lại gần ngày đi."),6);
        fetchButton=new CinematicButton(this);fetchButton.setAllCaps(false);fetchButton.setMinimumHeight(dp(48));fetchButton.setText("Xem dự báo");fetchButton.setOnClickListener(v->ask());add(content,fetchButton,12);
        status=small("");status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(content,status,8);
        results=col();add(content,results,8);
        String attribution="Nguồn dữ liệu: Open-Meteo • CC BY 4.0";
        SpannableString links=new SpannableString(attribution);int met=attribution.indexOf("Open-Meteo"),license=attribution.indexOf("CC BY 4.0");
        links.setSpan(new URLSpan("https://open-meteo.com/"),met,met+"Open-Meteo".length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        links.setSpan(new URLSpan("https://creativecommons.org/licenses/by/4.0/"),license,attribution.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView source=small("");source.setText(links);source.setMovementMethod(LinkMovementMethod.getInstance());add(content,source,12);
        add(content,small("API miễn phí chỉ dùng cho bản thử nghiệm học tập phi thương mại. Không lưu dự báo hoặc tọa độ riêng vào kho thời tiết."),4);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private boolean online(){return fixtureEnabled()||NetworkMonitorReceiver.isConnected(this);}
    private boolean current(int token){return active&&generation==token&&!isFinishing()&&!isDestroyed()&&workspace!=null&&workspace.isCurrent(this);}
    private void idleLabel(){
        if(isFinishing()||status==null)return;
        fetchButton.setText("Xem dự báo");fetchButton.setEnabled(!busy&&demoEnabled()&&point!=null);
        if(!demoEnabled())status.setText("Bản phát hành thương mại chưa cấu hình dịch vụ thời tiết phù hợp. Không gửi yêu cầu.");
        else if(point==null)status.setText("Điểm này chưa có tọa độ hợp lệ. Hãy thêm hoặc chọn lại điểm trên lịch trình.");
        else if(!online())status.setText("Bạn đang ngoại tuyến. Dự báo không được lưu hoặc tạo giả; kết nối mạng rồi nhấn xem.");
        else status.setText("Chưa gửi yêu cầu. Chỉ tải khi bạn chấp thuận.");
    }
    private void ask(){
        if(!active||busy||!demoEnabled()||workspace==null||!workspace.isCurrent(this)){if(workspace!=null&&!workspace.isCurrent(this))finish();return;}
        refreshPoint();if(isFinishing()||point==null){idleLabel();return;}if(!online()){idleLabel();return;}
        if(lastRequest!=0&&SystemClock.elapsedRealtime()-lastRequest<3000){Toast.makeText(this,"Chờ vài giây trước khi thử lại.",Toast.LENGTH_SHORT).show();return;}
        Point approved=point;String name=stop.name();
        consent=new MaterialAlertDialogBuilder(this).setTitle("Gửi tọa độ để xem thời tiết?")
            .setMessage("Chỉ gửi tọa độ gần đúng (làm tròn 3 chữ số) của “"+name+"” đến Open-Meteo để nhận dự báo. Không gửi tên điểm, tài khoản, lịch trình hay GPS. Dịch vụ có thể ghi địa chỉ IP và tọa độ trong nhật ký kỹ thuật tối đa 90 ngày. API miễn phí dùng cho thử nghiệm học tập, phi thương mại.")
            .setNegativeButton("Hủy",null).setPositiveButton("Đồng ý xem dự báo",(d,w)->start(approved)).create();
        consent.setOnDismissListener(d->consent=null);consent.show();
    }
    private void start(Point approved){
        if(!active||busy||!demoEnabled()||!online()||workspace==null||!workspace.isCurrent(this))return;
        refreshPoint();if(!approved.equals(point)){idleLabel();status.setText("Tọa độ điểm đã thay đổi. Hãy xác nhận lại trước khi gửi.");return;}
        int token=++generation;busy=true;results.removeAllViews();fetchButton.setEnabled(false);status.setText("Đang kiểm tra điểm dừng…");
        if(workspace.local){send(token,approved);return;}
        // Recheck authoritative trip access and exactly the chosen approximate point;
        // do not store returned coordinates in this feature.
        access=ApiClient.get(this).getItineraryDetail(workspace.id);
        access.enqueue(new Callback<>(){
            @Override public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(!current(token))return;access=null;
                if(r.code()==401||r.code()==403||r.code()==404){finish();return;}
                if(!r.isSuccessful()||r.body()==null||!workspace.id.equals(r.body().id)){failure("Không xác minh được quyền của chuyến đi. Chưa gửi tọa độ.");return;}
                TripHubData.Detail detail=TripHubData.remote(r.body());TripHubData.Stop fresh=detail==null?null:findStop(detail.stops(),selectedId);
                Point received=fresh==null?null:Point.from(fresh.lat(),fresh.lng());
                if(!approved.equals(received)){failure("Điểm dừng đã thay đổi. Mở lại lịch để chọn điểm mới; chưa gửi tọa độ.");return;}
                send(token,approved);
            }
            @Override public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable e){if(current(token)&&!c.isCanceled()){access=null;failure("Không xác minh được quyền chuyến đi. Chưa gửi tọa độ.");}}
        });
    }
    private void send(int token,Point approved){
        if(!current(token)||!online()){if(current(token))failure("Mất mạng. Chưa tải được dự báo.");return;}
        lastRequest=SystemClock.elapsedRealtime();status.setText("Đang tải dự báo từ Open-Meteo…");
        WeatherTransport transport=fixtureEnabled()?stagingFixture:new OpenMeteoWeatherClient();
        try{
            request=transport.request(approved,new WeatherTransport.Listener(){
                @Override public void success(TripWeatherForecast.Forecast f){runOnUiThread(()->{if(current(token)){request=null;if(f==null)failure("Dữ liệu dự báo không hợp lệ.");else if(!stillSelected(approved))failure("Điểm dừng đã thay đổi. Chọn lại để xem dự báo.");else show(f);}});}
                @Override public void error(WeatherTransport.ErrorKind e){runOnUiThread(()->{if(current(token)){request=null;failure(e==WeatherTransport.ErrorKind.RATE_LIMIT?"Dịch vụ đang giới hạn yêu cầu. Thử lại sau.":e==WeatherTransport.ErrorKind.INVALID_DATA?"Dữ liệu dự báo không hợp lệ hoặc chưa có.":"Không kết nối được dịch vụ dự báo. Thử lại khi có mạng.");}});}
            });
        }catch(RuntimeException e){failure("Không thể tải dự báo. Hãy thử lại.");}
    }
    private boolean stillSelected(Point approved){
        if(!workspace.local)return true; // cloud point verified just before sending
        TripWorkspace latest=TripWorkspace.open(this,getIntent());
        TripHubData.Stop chosen=latest==null?null:findStop(latest.stops,selectedId);
        return chosen!=null&&approved.equals(Point.from(chosen.lat(),chosen.lng()));
    }
    private void failure(String message){busy=false;results.removeAllViews();status.setText(message);fetchButton.setText("Thử lại");fetchButton.setEnabled(demoEnabled()&&point!=null);}
    private static String metric(Double n,String unit){return n==null?"Chưa có dữ liệu":String.format(Locale.getDefault(),"%.1f %s",n,unit);}
    private LinearLayout card(){LinearLayout l=col();l.setBackgroundResource(R.drawable.gs_paper);l.setPadding(dp(14),dp(12),dp(14),dp(12));add(results,l,10);return l;}
    private void show(TripWeatherForecast.Forecast forecast){
        busy=false;results.removeAllViews();status.setText("Giờ địa phương tại điểm: "+forecast.timezone+" • Dự báo mô hình");
        fetchButton.setText("Cập nhật dự báo");fetchButton.setEnabled(true);
        TripWeatherForecast.Current c=forecast.current;LinearLayout now=card();
        add(now,text("Hiện tại • "+c.time.replace('T',' '),16,true),0);add(now,text(metric(c.temperature,"°C"),28,true),5);
        add(now,text(TripWeatherForecast.describe(c.code),16,true),3);
        String period=c.interval!=null&&c.interval%60==0?" ("+(c.interval/60)+" phút)":" (thời đoạn mô hình)";
        add(now,small("Lượng giáng thủy"+period+": "+metric(c.precipitation,"mm")),6);add(now,small("Gió: "+metric(c.wind,"km/h")),3);
        for(TripWeatherForecast.Day d:forecast.days){
            LinearLayout day=card();add(day,text(d.date+" • "+TripWeatherForecast.describe(d.code),16,true),0);
            add(day,text("Thấp: "+metric(d.low,"°C")+"  /  Cao: "+metric(d.high,"°C"),15,true),6);
            add(day,small("Xác suất giáng thủy cao nhất: "+metric(d.rainProbability,"%")),4);
            add(day,small("Tổng giáng thủy: "+metric(d.rain,"mm")),4);add(day,small("Gió mạnh nhất: "+metric(d.wind,"km/h")),4);
        }
    }
}
