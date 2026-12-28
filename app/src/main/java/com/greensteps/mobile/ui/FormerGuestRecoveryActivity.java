package com.greensteps.mobile.ui;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.google.android.material.button.MaterialButton;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.local.FormerGuestRecoveryStore.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import retrofit2.*;
import java.io.IOException;
import java.util.concurrent.*;

/** Extra read-only recovery, separate from the existing account vault and offline booking records. */
public final class FormerGuestRecoveryActivity extends AppCompatActivity {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"former-guest-recovery");t.setDaemon(true);return t;});
    private TripWorkspace workspace;
    private FormerGuestRecoveryStore store;
    private LinearLayout body;
    private volatile boolean active;
    private volatile int generation;
    private volatile String requestEpoch;
    private Call<FullApiModels.ItineraryDetailResponse> fetch;
    private Future<?> job;
    private Bitmap displayed;
    private ImageView displayedView;
    private NetworkMonitorReceiver network;
    private boolean receiverRegistered;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        workspace=TripWorkspace.open(this,getIntent());
        if(workspace==null||!workspace.formerGuestAuthorized(this)){finish();return;}
        store=new FormerGuestRecoveryStore(this,workspace);build();
        network=new NetworkMonitorReceiver(connected->{if(active&&!connected){invalidate();hidden("Cần kết nối và xác minh lại quyền trước khi xem dữ liệu đã lưu khi là khách.");}});
    }
    @Override protected void onResume(){
        super.onResume();if(workspace==null||isFinishing())return;active=true;
        try{ContextCompat.registerReceiver(this,network,new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION),ContextCompat.RECEIVER_NOT_EXPORTED);receiverRegistered=true;}catch(RuntimeException ignored){}
        refresh();
    }
    @Override protected void onPause(){
        active=false;invalidate();
        if(receiverRegistered){try{unregisterReceiver(network);}catch(RuntimeException ignored){}receiverRegistered=false;}
        if(body!=null)clear();
        super.onPause();
    }
    @Override protected void onDestroy(){invalidate();if(body!=null)clear();super.onDestroy();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String value,int size,boolean bold,int color){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(getColor(color));if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);
        v.setPadding(0,dp(5),0,dp(5));v.setTextIsSelectable(false);return v;
    }
    private void label(LinearLayout p,String s){p.addView(text(s,14,false,R.color.gs_text_secondary));}
    private void heading(LinearLayout p,String s){p.addView(text(s,18,true,R.color.gs_text_primary));}
    private MaterialButton action(LinearLayout p,String title,Runnable run,boolean primary){
        MaterialButton b=primary?new MaterialButton(this):new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->run.run());p.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void build(){
        LinearLayout root=col();root.setBackgroundColor(getColor(R.color.gs_bg_canvas));LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),0,dp(12),0);
        MaterialButton back=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);back.setText("‹");back.setContentDescription("Quay lại");back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text("Dữ liệu đã lưu khi là khách",18,true,R.color.gs_text_primary);title.setPadding(dp(8),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        ScrollView scroll=new ScrollView(this);body=col();body.setPadding(dp(16),dp(12),dp(16),dp(24));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
    }
    private void invalidate(){
        generation++;requestEpoch=null;if(fetch!=null){fetch.cancel();fetch=null;}if(job!=null){job.cancel(true);job=null;}
    }
    private void clear(){
        if(displayedView!=null){displayedView.setImageDrawable(null);displayedView=null;}body.removeAllViews();if(displayed!=null){displayed.recycle();displayed=null;}
    }
    private boolean current(int token){String epoch=requestEpoch;return active&&token==generation&&!isFinishing()&&!isDestroyed()&&workspace!=null&&workspace.formerGuestAuthorized(this)&&epoch!=null&&epoch.equals(new SessionManager(this).widgetGuestEpoch())&&NetworkMonitorReceiver.isConnected(this);}
    private void hidden(String reason){
        if(body==null)return;clear();heading(body,"Chưa hiển thị dữ liệu cũ");label(body,reason);label(body,"Các bản lưu gốc vẫn ở trên thiết bị. Tài liệu và đặt chỗ của tài khoản hiện tại vẫn nằm trong phần riêng.");
        action(body,"Xác minh lại",this::refresh,true);
    }
    private interface Verified {void run(Access access,int token);}
    private void verify(Verified work){
        if(!active||workspace==null||isFinishing())return;invalidate();int token=generation;String epoch=new SessionManager(this).widgetGuestEpoch();requestEpoch=epoch;clear();
        if(!workspace.formerGuestAuthorized(this)){hidden("Không có bằng chứng liên kết khách với tài khoản hiện tại.");return;}
        if(!NetworkMonitorReceiver.isConnected(this)){hidden("Đang ngoại tuyến. Cần xác minh trực tuyến quyền chủ chuyến đi để mở dữ liệu cũ.");return;}
        heading(body,"Đang xác minh quyền");label(body,"Chỉ xác minh quyền chuyến đi; không tải lên tài liệu hay mã đặt chỗ.");
        fetch=ApiClient.get(this).getItineraryDetail(workspace.id);
        fetch.enqueue(new Callback<>(){
            @Override public void onResponse(Call<FullApiModels.ItineraryDetailResponse> call,Response<FullApiModels.ItineraryDetailResponse> response){
                if(token!=generation||!active||isFinishing()||isDestroyed()||call.isCanceled())return;fetch=null;
                if(!current(token)){hidden("Phiên hoặc kết nối đã thay đổi. Hãy xác minh lại.");return;}
                Access access=response.isSuccessful()?FormerGuestRecoveryStore.authorize(FormerGuestRecoveryActivity.this,workspace,response.body(),epoch):null;
                if(access==null){hidden("Không xác minh được tài khoản liên kết là chủ chuyến đi.");return;}
                work.run(access,token);
            }
            @Override public void onFailure(Call<FullApiModels.ItineraryDetailResponse> call,Throwable e){if(token==generation&&active&&!call.isCanceled()){fetch=null;hidden("Không xác minh được quyền qua mạng. Dữ liệu cũ chưa được hiển thị.");}}
        });
    }
    private void refresh(){
        verify((access,token)->job=IO.submit(()->{
            try{Records records=store.list(access,()->current(token));runOnUiThread(()->{if(current(token))render(records);});}
            catch(IOException|RuntimeException e){runOnUiThread(()->{if(token==generation&&active)hidden("Không đọc được dữ liệu cũ. Các bản gốc được giữ nguyên.");});}
        }));
    }
    private void render(Records records){
        clear();heading(body,"Dữ liệu gốc trên máy");label(body,"Đây là bản lưu trước khi liên kết tài khoản. Chỉ xem; không chuyển, đồng bộ, sao chép, sửa hoặc xóa.");
        heading(body,"Tài liệu ("+records.documents().size()+")");
        if(records.documents().isEmpty())label(body,"Không có tài liệu cũ.");
        for(Document d:records.documents()){
            heading(body,d.title());label(body,d.mime()+" · "+String.format(java.util.Locale.getDefault(),"%.0f KB",d.size()/1024.0));
            action(body,"Xem tài liệu",()->view(d,0),false).setContentDescription("Xem tài liệu "+d.title());
        }
        heading(body,"Đặt chỗ bên ngoài ("+records.bookings().size()+")");
        if(records.bookings().isEmpty())label(body,"Không có đặt chỗ cũ.");
        for(External r:records.bookings()){
            heading(body,r.title());label(body,"Tự nhập · Không phải đơn chính thức");
            if(!r.provider().isEmpty())label(body,r.provider());if(!r.date().isEmpty()||!r.time().isEmpty())label(body,r.date()+" "+r.time());
            if(!r.address().isEmpty())label(body,r.address());if(!r.notes().isEmpty())label(body,r.notes());
            label(body,r.hasReference()?"Mã đặt chỗ: ••••••":"Không có mã đặt chỗ");
            if(r.hasReference())action(body,"Hiện mã",()->reveal(r),false).setContentDescription("Hiện mã "+r.title());
        }
        action(body,"Xác minh lại",this::refresh,false);
    }
    private void reveal(External row){
        verify((access,token)->job=IO.submit(()->{
            try{String code=store.reveal(access,row,()->current(token));runOnUiThread(()->{
                if(!current(token))return;clear();heading(body,row.title());label(body,"Mã đặt chỗ riêng trên máy");body.addView(text(code,20,true,R.color.gs_text_primary));label(body,"Chỉ hiển thị tạm thời. Không sao chép hoặc chia sẻ.");
                action(body,"Ẩn mã và quay lại",this::refresh,true);
            });}catch(IOException|RuntimeException e){runOnUiThread(()->{if(token==generation&&active)hidden("Không thể mở mã đặt chỗ; dữ liệu được giữ nguyên.");});}
        }));
    }
    private void view(Document doc,int page){
        verify((access,token)->job=IO.submit(()->{
            try{Preview preview=store.preview(access,doc,page,()->current(token));runOnUiThread(()->{
                if(!current(token)){preview.image().recycle();return;}
                clear();displayed=preview.image();heading(body,doc.title());label(body,"Bản xem trong ứng dụng · Trang "+(preview.page()+1)+"/"+preview.pages());
                ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setAdjustViewBounds(true);image.setImageBitmap(displayed);displayedView=image;image.setContentDescription("Bản xem tài liệu");body.addView(image,new LinearLayout.LayoutParams(-1,-2));
                if(preview.page()>0)action(body,"Trang trước",()->view(doc,preview.page()-1),false);
                if(preview.page()+1<preview.pages())action(body,"Trang sau",()->view(doc,preview.page()+1),false);
                action(body,"Quay lại danh sách",this::refresh,true);
            });}catch(IOException|RuntimeException e){runOnUiThread(()->{if(token==generation&&active)hidden("Không xem được định dạng hoặc trang tài liệu này. Bản gốc vẫn được giữ nguyên.");});}
        }));
    }
}
