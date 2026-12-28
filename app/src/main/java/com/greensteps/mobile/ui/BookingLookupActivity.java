package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.GuestReceiptStore;
import com.greensteps.mobile.data.model.GuestOrderModels;
import com.greensteps.mobile.util.InsetsHelper;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityBookingLookupBinding;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingLookupActivity extends AppCompatActivity {

    private ActivityBookingLookupBinding binding;
    private BookingAdapter adapter;
    private LinearLayout guestBody;
    private EditText orderCode, email, otp;
    private TextView feedback;
    private Button send,verify,reset;
    private String challengedId,nonce;
    private boolean busy;
    private long canResendAt;
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn() || getIntent().getBooleanExtra("guestRecovery",false)) {
            showGuest();
            return;
        }
        binding = ActivityBookingLookupBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        adapter = new BookingAdapter(new BookingAdapter.OnBookingActionListener() {
            @Override
            public void onResumeSepay(BookingModels.BookingItem item) {
                Intent i = new Intent(BookingLookupActivity.this, SepayPaymentActivity.class);
                i.putExtra("bookingId", item.id);
                startActivity(i);
            }

            @Override public void onOpenDetail(BookingModels.BookingItem item) {
                Intent i = new Intent(BookingLookupActivity.this, BookingDetailActivity.class);
                i.putExtra("bookingId", item.id);
                startActivity(i);
            }
        });
        binding.rvLookupResults.setLayoutManager(new LinearLayoutManager(this));
        binding.rvLookupResults.setAdapter(adapter);

        binding.btnDoLookup.setOnClickListener(v -> doLookup());
        var guestButton=new com.google.android.material.button.MaterialButton(this);
        guestButton.setText("Tra cứu đơn khách chưa đăng nhập");
        guestButton.setOnClickListener(v->startActivity(new Intent(this,BookingLookupActivity.class).putExtra("guestRecovery",true)));
        ((LinearLayout)binding.getRoot()).addView(guestButton,2);
    }

    private void doLookup() {
        String q = binding.etLookupPhone.getText() == null ? "" : binding.etLookupPhone.getText().toString().trim();
        adapter.submitList(java.util.Collections.emptyList());
        binding.tvLookupEmpty.setVisibility(View.GONE);
        if (q.isEmpty()) {
            binding.etLookupPhone.setError("Nhập mã đơn, số điện thoại hoặc email.");
            return;
        }
        binding.etLookupPhone.setEnabled(false);
        binding.btnDoLookup.setEnabled(false);
        boolean isEmail=q.contains("@");
        boolean isPhone=!isEmail && q.matches("[+0-9 ()-]+");
        ApiClient.get(this).lookupOwnBookings(isPhone?q:null,isEmail?q:null,!isEmail&&!isPhone?q:null).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.LookupResponse> call,
                                   @NonNull Response<BookingModels.LookupResponse> response) {
                binding.btnDoLookup.setEnabled(true);
                binding.etLookupPhone.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && response.body().success && response.body().bookings != null) {
                    List<BookingModels.BookingItem> results = new java.util.ArrayList<>();
                    results.addAll(response.body().bookings);
                    adapter.submitList(results);
                    binding.tvLookupEmpty.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
                    binding.tvLookupEmpty.setText("Không tìm thấy đơn đặt chỗ nào.");
                } else {
                    binding.tvLookupEmpty.setText("Không tra cứu được (vui lòng kiểm tra SĐT/Email).");
                    binding.tvLookupEmpty.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.LookupResponse> call, @NonNull Throwable t) {
                binding.btnDoLookup.setEnabled(true);
                binding.etLookupPhone.setEnabled(true);
                binding.tvLookupEmpty.setVisibility(View.VISIBLE);
                binding.tvLookupEmpty.setText("Không kết nối được. Kiểm tra mạng và thử lại.");
            }
        });
    }

    private TextView text(String value,int size){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(R.color.gs_text_primary));
        t.setPadding(0,dp(8),0,dp(8));return t;
    }
    private EditText field(String hint,int type){
        EditText e=new EditText(this);e.setHint(hint);e.setSingleLine();e.setInputType(type);
        e.setTextColor(getColor(R.color.gs_text_primary));e.setPadding(dp(12),dp(8),dp(12),dp(8));
        e.setBackgroundResource(R.drawable.gs_field);
        var lp=new LinearLayout.LayoutParams(-1,dp(52));lp.bottomMargin=dp(10);guestBody.addView(e,lp);return e;
    }
    private Button action(String label,Runnable f){
        var b=new com.google.android.material.button.MaterialButton(this);b.setText(label);
        b.setOnClickListener(v->f.run());guestBody.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void showGuest(){
        ScrollView scroll=new ScrollView(this);guestBody=new LinearLayout(this);guestBody.setOrientation(LinearLayout.VERTICAL);
        guestBody.setPadding(dp(16),dp(10),dp(16),dp(18));guestBody.setBackgroundColor(getColor(R.color.gs_bg_canvas));
        scroll.addView(guestBody);setContentView(scroll);InsetsHelper.applyTopAndBottomInsets(scroll);
        action("Quay lại",this::finish);
        guestBody.addView(text("Đơn đã lưu trên máy",20));
        var receipts=new GuestReceiptStore(this).list();
        if(receipts.isEmpty())guestBody.addView(text("Chưa có đơn nào được lưu trên thiết bị này.",14));
        for(var r:receipts){
            action((r.title()==null?"Đơn của khách":r.title())+" • "+r.id(),()->{
                if(r.managementCapability()!=null){
                    openManagement(r.id(),r.managementCapability());
                }else if(r.capability()!=null){
                    startActivity(new Intent(this,BookingResultActivity.class).putExtra("bookingId",r.id()).putExtra("capability",r.capability()).putExtra("guest_checkout",true));
                }
            });
        }
        guestBody.addView(text("Tra cứu đơn trên thiết bị khác",20));
        guestBody.addView(text("Nhập mã đơn và email đã dùng khi đặt. Nếu thông tin phù hợp, mã xác minh sẽ được gửi đến email đó. Không cần tài khoản.",14));
        orderCode=field("Mã đơn đặt chỗ",android.text.InputType.TYPE_CLASS_TEXT);
        email=field("Email đặt chỗ",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        send=action("Gửi mã xác minh",this::sendCode);
        otp=field("Mã xác minh 6 số",android.text.InputType.TYPE_CLASS_NUMBER);
        otp.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        verify=action("Xác minh và mở đơn",this::verifyCode);
        reset=action("Đổi mã đơn/email",()->{
            if(busy)return;nonce=null;challengedId=null;orderCode.setEnabled(true);email.setEnabled(true);
            otp.setText("");otp.setVisibility(View.GONE);verify.setVisibility(View.GONE);reset.setVisibility(View.GONE);
            feedback.setText("Nhập lại thông tin đơn đặt chỗ.");
        });
        reset.setVisibility(View.GONE);otp.setVisibility(View.GONE);verify.setVisibility(View.GONE);
        feedback=text("",14);guestBody.addView(feedback);
        guestBody.addView(text("Không có email đặt chỗ hoặc đơn cũ chưa hỗ trợ xác minh? Liên hệ hỗ trợ với mã đơn; tuyệt đối không gửi mã OTP cho người khác.",13));
        action("Trung tâm hỗ trợ",()->startActivity(new Intent(this,HelpCenterActivity.class)));
    }
    private void openManagement(String id,String capability){
        startActivity(new Intent(this,GuestOrderManagementActivity.class).putExtra("bookingId",id).putExtra("managementCapability",capability));
    }
    private String string(EditText e){return e.getText().toString().trim();}
    private void setBusy(boolean value){busy=value;send.setEnabled(!value&&android.os.SystemClock.elapsedRealtime()>=canResendAt);verify.setEnabled(!value);}
    private void sendCode(){
        if(busy||android.os.SystemClock.elapsedRealtime()<canResendAt)return;
        String id=string(orderCode),mail=string(email);
        if(!id.matches("[A-Za-z0-9_-]{4,96}")||!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()){
            feedback.setText("Kiểm tra mã đơn và email.");return;
        }
        setBusy(true);feedback.setText("Đang gửi yêu cầu…");nonce=null;
        ApiClient.get(this).startGuestRecovery(new GuestOrderModels.RecoveryStart(id,mail)).enqueue(new Callback<>(){
            public void onResponse(Call<GuestOrderModels.RecoveryResponse> call,Response<GuestOrderModels.RecoveryResponse> response){
                if(!alive())return;setBusy(false);
                var result=response.body();
                if(!response.isSuccessful()||result==null||!result.success||result.challenge==null){
                    feedback.setText(response.code()==429?"Vui lòng đợi trước khi thử lại.":response.code()==404||response.code()==503?"Máy chủ hiện chưa hỗ trợ tra cứu đơn khách. Vui lòng thử lại khi dịch vụ khả dụng hoặc liên hệ hỗ trợ.":"Không thể gửi yêu cầu. Vui lòng thử lại.");return;
                }
                nonce=result.challenge;challengedId=id;canResendAt=android.os.SystemClock.elapsedRealtime()+60000;
                orderCode.setEnabled(false);email.setEnabled(false);
                otp.setText("");otp.setVisibility(View.VISIBLE);verify.setVisibility(View.VISIBLE);reset.setVisibility(View.VISIBLE);
                feedback.setText("Nếu đơn và email hợp lệ, hãy kiểm tra hộp thư. Mã có hiệu lực trong 5 phút. Có thể gửi lại sau 60 giây.");
                send.setEnabled(false);
                send.postDelayed(()->{if(alive()&&!busy)send.setEnabled(true);},60000);
            }
            public void onFailure(Call<GuestOrderModels.RecoveryResponse> call,Throwable t){if(alive()){setBusy(false);feedback.setText("Không kết nối được. Thử lại sau.");}}
        });
    }
    private void verifyCode(){
        if(busy||nonce==null)return;
        String code=string(otp);
        if(!code.matches("[0-9]{6}")){feedback.setText("Nhập đủ 6 chữ số.");return;}
        setBusy(true);
        ApiClient.get(this).verifyGuestRecovery(new GuestOrderModels.RecoveryVerify(challengedId,nonce,code)).enqueue(new Callback<>(){
            public void onResponse(Call<GuestOrderModels.RecoveryResponse> call,Response<GuestOrderModels.RecoveryResponse> response){
                if(!alive())return;setBusy(false);
                var r=response.body();
                if(!response.isSuccessful()||r==null||!r.success||!challengedId.equals(r.bookingId)||r.managementCapability==null||!r.managementCapability.matches("[A-Za-z0-9_-]{43}")){
                    feedback.setText("Mã không hợp lệ, đã hết hạn hoặc đã dùng. Kiểm tra email hoặc gửi lại.");return;
                }
                if("transport".equals(r.kind)){var o=new com.greensteps.mobile.data.network.TransportPilotApi.Order();o.id=challengedId;o.managementCapability=r.managementCapability;o.sepayPaymentCapability=r.sepayPaymentCapability;if(!new com.greensteps.mobile.data.local.TransportPilotStore(BookingLookupActivity.this,null).remember(o)){feedback.setText("Chưa lưu được mã đơn. Vui lòng thử lại.");return;}startActivity(new Intent(BookingLookupActivity.this,TransportActivity.class).putExtra("orders",true).putExtra("guest_mode",true));finish();return;}
                if("bundle".equals(r.kind)){var o=new com.greensteps.mobile.data.network.BundlePilotApi.Order();o.bookingId=challengedId;o.guestManagementCapability=r.managementCapability;o.sepayPaymentCapability=r.sepayPaymentCapability;if(!new com.greensteps.mobile.data.local.BundleCartStore(BookingLookupActivity.this,null).saveOrder(o,false)){feedback.setText("Chưa lưu được mã đơn. Vui lòng thử lại.");return;}startActivity(new Intent(BookingLookupActivity.this,BundleCartActivity.class).putExtra("bundleId",challengedId).putExtra("guest_mode",true));finish();return;}
                new GuestReceiptStore(BookingLookupActivity.this).remember(challengedId,null,null,null,null,null,r.managementCapability);
                openManagement(challengedId,r.managementCapability);finish();
            }
            public void onFailure(Call<GuestOrderModels.RecoveryResponse> call,Throwable t){if(alive()){setBusy(false);feedback.setText("Không kết nối được. Thử lại sau.");}}
        });
    }
}
