package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import android.graphics.Typeface;
import android.text.InputFilter;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.GuestOrderModels;
import com.greensteps.mobile.data.local.TripHubCache;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import java.time.LocalDate;
import java.util.Locale;
import retrofit2.*;

public final class GuestOrderManagementActivity extends AppCompatActivity {
    private LinearLayout root,body;
    private TextView status;
    private String id,capability;
    private boolean busy;
    private String scope="guest-management";
    private boolean accountMode;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private boolean active(){return !isFinishing()&&!isDestroyed();}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        id=getIntent().getStringExtra("bookingId");capability=getIntent().getStringExtra("managementCapability");
        var account=new com.greensteps.mobile.data.local.SessionManager(this);
        accountMode=getIntent().getBooleanExtra("account_order",false)&&account.isLoggedIn()&&com.greensteps.mobile.data.local.TripHubData.validId(account.getUserId());
        if(accountMode)scope="account:"+account.getUserId();
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        var bar=new LinearLayout(this);bar.setGravity(android.view.Gravity.CENTER_VERTICAL);bar.setPadding(dp(12),dp(6),dp(12),dp(6));
        var back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setContentDescription("Quay lại");back.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        bar.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->finish());
        var title=label("Quản lý đơn khách",20,true);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);
        status=label("Đang kiểm tra trạng thái…",14,false);status.setPadding(dp(16),dp(12),dp(16),dp(12));root.addView(status);
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),0,dp(16),dp(16));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
        if(id==null||(!accountMode&&(capability==null||!capability.matches("[A-Za-z0-9_-]{43}")))){status.setText("Thiếu mã quản lý đơn. Vui lòng dùng mã đơn đã lưu hoặc liên hệ hỗ trợ.");return;}
        load();
    }
    private TextView label(String text,int size,boolean bold){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(getColor(R.color.gs_text_primary));
        if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);return v;
    }
    private void row(String text){
        var v=label(text,14,false);v.setPadding(dp(12),dp(10),dp(12),dp(10));v.setBackgroundResource(R.drawable.gs_paper);
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(v,lp);
    }
    private void button(String text,Runnable action){
        var btn=new com.google.android.material.button.MaterialButton(this);btn.setText(text);btn.setOnClickListener(v->action.run());
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(btn,lp);
    }
    private void error(String message){
        if(!active())return;busy=false;status.setText(message);body.removeAllViews();button("Thử lại",this::load);
    }
    private void load(){
        if(busy)return;
        busy=true;body.removeAllViews();status.setText("Đang kiểm tra máy chủ…");
        ApiClient.get(this).getGuestOrder(id,capability).enqueue(new Callback<GuestOrderModels.Detail>(){
            public void onResponse(Call<GuestOrderModels.Detail> call,Response<GuestOrderModels.Detail> response){
                if(!active())return;busy=false;var value=response.body();
                if(!response.isSuccessful()||value==null||!value.success||value.booking==null||!id.equals(value.booking.id)){
                    if(response.code()==401||response.code()==403||response.code()==404)new TripHubCache(GuestOrderManagementActivity.this).invalidateTicket(scope,id);
                    error("Không xác nhận được quyền quản lý đơn hoặc kết nối máy chủ.");return;
                }
                if(GuestOrderModels.blocksTicket(value.requests))
                    new TripHubCache(GuestOrderManagementActivity.this).invalidateTicket(scope,id);
                else new TripHubCache(GuestOrderManagementActivity.this).updateTicket(scope,value.booking);
                boolean pending=value.requests!=null&&value.requests.stream().anyMatch(q->q!=null
                        && ("pending".equals(q.status)||"checking".equals(q.status)||"pending_refund".equals(q.status)));
                var receiptStore=new com.greensteps.mobile.data.local.GuestReceiptStore(GuestOrderManagementActivity.this);
                for(var receipt:receiptStore.list())if(id.equals(receipt.id())){
                    var b=value.booking;
                    String displayed=pending?"Đang chờ rà soát":b.displayStatus();
                    receiptStore.remember(id,receipt.capability(),b.getDisplayTitle(),b.bookingDate,b.value,displayed,capability);
                    com.greensteps.mobile.util.TripReminders.refreshOrder(GuestOrderManagementActivity.this,null,
                        new com.greensteps.mobile.data.local.TripHubData.Order(id,b.getDisplayTitle(),b.bookingDate,b.guests,b.value,displayed));
                    break;
                }
                show(value);
            }
            public void onFailure(Call<GuestOrderModels.Detail> call,Throwable error){error("Không có kết nối. Mở Chuyến đi để xem bản lưu gần nhất.");}
        });
    }
    private void show(GuestOrderModels.Detail value){
        status.setText("Trạng thái mới từ máy chủ · "+value.booking.displayStatus());body.removeAllViews();
        var booking=value.booking;
        row(booking.getDisplayTitle()+"\nMã đơn: "+booking.id+"\nNgày: "+FormatUtils.safeText(booking.bookingDate,"Chưa xác định")+
                (booking.guests==null?"":"\nSố khách: "+booking.guests)+(booking.value==null?"":"\nSố tiền ghi nhận: "+FormatUtils.money(booking.value)));
        row("Yêu cầu đổi ngày, hủy hoặc hoàn tiền cần nhân viên rà soát. Gửi yêu cầu không đồng nghĩa đơn đã thay đổi hoặc tiền đã được hoàn.");
        if(value.requests!=null&&!value.requests.isEmpty()){
            body.addView(label("Yêu cầu đã gửi",17,true));
            for(var r:value.requests) if(r!=null)row(GuestOrderModels.actionName(r.type)+" · "+GuestOrderModels.statusName(r.status)
                    +(r.requestedDate==null?"":"\nNgày mong muốn: "+r.requestedDate)+(r.nextStep==null?"":"\n"+r.nextStep)+(r.rejectionReason==null?"":"\nLý do từ chối: "+r.rejectionReason));
        }
        if(value.allowedActions!=null)for(String action:value.allowedActions){
            if(!java.util.Arrays.asList("date_change","cancel_booking","refund").contains(action))continue;
            boolean exists=value.requests!=null&&value.requests.stream().anyMatch(q->q!=null&&action.equals(q.type)&&!("date_change".equals(action)&&"completed".equals(q.status)));
            if(!exists)button(GuestOrderModels.actionName(action),()->ask(action));
        }
        button("Cập nhật trạng thái",this::load);
    }
    private void ask(String action){
        if(busy)return;
        if("date_change".equals(action)){
            var d=LocalDate.now();
            new DatePickerDialog(this,(view,y,m,day)->confirm(action,String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,day)),d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();
        }else confirm(action,null);
    }
    private void confirm(String action,String date){
        var input=new EditText(this);input.setHint("Ghi chú (không bắt buộc)");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        var container=new LinearLayout(this);container.setOrientation(LinearLayout.VERTICAL);container.setPadding(dp(18),dp(12),dp(18),dp(12));
        container.addView(label("Nhân viên sẽ xem xét yêu cầu."+(date==null?"":"\nNgày mong muốn: "+date)+"\nĐơn và tiền thanh toán chưa thay đổi ngay.",14,false));container.addView(input);
        new MaterialAlertDialogBuilder(this).setTitle(GuestOrderModels.actionName(action)).setView(container).setNegativeButton("Quay lại",null)
                .setPositiveButton("Gửi yêu cầu",(d,w)->submit(action,date,input.getText().toString())).show();
    }
    private void submit(String action,String date,String reason){
        if(busy)return;busy=true;status.setText("Đang gửi yêu cầu…");body.removeAllViews();
        if("cancel_booking".equals(action)||"refund".equals(action))new TripHubCache(this).invalidateTicket(scope,id);
        com.greensteps.mobile.util.TripReminders.refreshOrder(this,accountMode?scope:null,
            new com.greensteps.mobile.data.local.TripHubData.Order(id,null,null,null,null,"Chưa xác nhận yêu cầu"));
        ApiClient.get(this).submitGuestOrderRequest(id,capability,new GuestOrderModels.Request(action,date,reason)).enqueue(new Callback<GuestOrderModels.SubmitResponse>(){
            public void onResponse(Call<GuestOrderModels.SubmitResponse> call,Response<GuestOrderModels.SubmitResponse> r){
                if(!active())return;busy=false;
                if(!r.isSuccessful()||r.body()==null||!r.body().success){error("Chưa tiếp nhận yêu cầu. Kiểm tra trạng thái trước khi thử lại.");return;}
                if("cancel_booking".equals(action)||"refund".equals(action))new TripHubCache(GuestOrderManagementActivity.this).invalidateTicket(scope,id);
                Toast.makeText(GuestOrderManagementActivity.this,"Đã gửi yêu cầu rà soát, chưa thay đổi đơn.",Toast.LENGTH_LONG).show();
                load();
            }
            public void onFailure(Call<GuestOrderModels.SubmitResponse> call,Throwable t){error("Chưa nhận được xác nhận. Cập nhật trạng thái trước khi thử lại.");}
        });
    }
}
