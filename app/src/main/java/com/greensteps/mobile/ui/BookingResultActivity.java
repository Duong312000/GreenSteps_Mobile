package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityBookingResultBinding;
import com.greensteps.mobile.domain.BookingStateMachine;
import com.greensteps.mobile.util.FormatUtils;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingResultActivity extends AppCompatActivity {

    private ActivityBookingResultBinding binding;
    private String bookingId,capability;
    private boolean guestCheckout;
    private boolean animateSuccess;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        bookingId = getIntent().getStringExtra("bookingId");
        capability=getIntent().getStringExtra("capability");
        guestCheckout=getIntent().getBooleanExtra("guest_checkout",!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn());
        if(guestCheckout&&capability==null){var receipt=new com.greensteps.mobile.data.local.GuestReceiptStore(this);if(bookingId!=null&&bookingId.equals(receipt.id()))capability=receipt.capability();}
        String status = getIntent().getStringExtra("status");

        animateSuccess = savedInstanceState == null;
        if ("EXPIRED".equals(status)) renderStatus(status,null);
        else {
            binding.tvResultBadge.setText("Đang kiểm tra");
            binding.tvResultTitle.setText("Đang xác nhận trạng thái đơn");
            binding.tvResultDetails.setText(bookingId == null ? "Thiếu mã đơn" : "Mã đơn: " + bookingId);
        }
        verifyBookingFromServer();

        if(guestCheckout){binding.btnGoBookings.setText("Sao chép mã đơn");binding.btnGoBookings.setOnClickListener(v->{if(bookingId!=null){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Mã đơn",bookingId));android.widget.Toast.makeText(this,"Đã sao chép mã đơn",android.widget.Toast.LENGTH_SHORT).show();}});}
        else binding.btnGoBookings.setOnClickListener(v -> {startActivity(new Intent(this, MyBookingsActivity.class));finish();});

        binding.btnBackHome.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
        });
    }

    private void renderStatus(String status, BookingModels.BookingItem b) {
        binding.successSeal.setVisibility("SUCCESS".equals(status) ? android.view.View.VISIBLE : android.view.View.GONE);
        String amountLine = (b != null && b.value != null) ? "\nSố tiền: " + FormatUtils.formatVnd(b.value) : "";
        String titleLine = (b != null) ? "\nDịch vụ: " + b.getDisplayTitle() : "";
        if ("SUCCESS".equals(status)) {
            if (animateSuccess) {
                animateSuccess = false;
                binding.successSeal.post(() -> Motion.acknowledge(binding.successSeal));
            }
            binding.tvResultBadge.setText("Đã xác nhận");
            binding.tvResultTitle.setText("Đặt chỗ thành công");
            binding.tvResultDetails.setText("Mã đơn: " + bookingId + titleLine + amountLine
                    + "\nTrạng thái đã được xác thực từ máy chủ.");
        } else if ("EXPIRED".equals(status)) {
            binding.tvResultBadge.setText("Hết hạn phiên QR");
            binding.tvResultTitle.setText("Phiên thanh toán đã hết hạn");
            binding.tvResultDetails.setText("Mã đơn: " + bookingId + titleLine
                    + "\nNếu đã chuyển tiền, kiểm tra đơn cũ trước khi thanh toán lại.");
        } else {
            binding.tvResultBadge.setText(b == null ? "Chưa hoàn tất" : b.displayStatus());
            binding.tvResultTitle.setText("Giao dịch chưa được xác nhận");
            binding.tvResultDetails.setText("Mã đơn: " + bookingId + titleLine + amountLine
                    + "\nKiểm tra trạng thái trong mục Chuyến đi của tôi.");
        }
    }

    private void showRetry() {
        if (isDestroyed()) return;
        renderStatus("PENDING", null);
        com.google.android.material.snackbar.Snackbar.make(binding.getRoot(), "Chưa kiểm tra được trạng thái đơn.",
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction("Kiểm tra", v -> verifyBookingFromServer()).show();
    }

    private void verifyBookingFromServer() {
        if (bookingId == null || bookingId.isEmpty()) return;
        if(guestCheckout){
            if(capability==null||capability.isBlank()){showRetry();return;}
            ApiClient.get(this).getSepayStatus(bookingId,capability).enqueue(new Callback<com.greensteps.mobile.data.model.SepayModels.SepayStatusResponse>(){
                @Override public void onResponse(Call<com.greensteps.mobile.data.model.SepayModels.SepayStatusResponse> call,Response<com.greensteps.mobile.data.model.SepayModels.SepayStatusResponse> response){if(isDestroyed()||isFinishing())return;var a=response.body();if(!response.isSuccessful()||a==null||!a.success){showRetry();return;}var st=BookingStateMachine.fromBackend(a.booking==null?null:a.booking.status,a.booking==null?null:a.booking.paymentStatus,a.payment==null?null:a.payment.status);new com.greensteps.mobile.data.local.GuestReceiptStore(BookingResultActivity.this)
                        .remember(bookingId,capability,null,null,a.payment==null?null:a.payment.amount,
                        "SUCCESS".equals(st.name())?"Đã xác nhận":"EXPIRED".equals(st.name())?"Phiên QR hết hạn":"Chưa xác nhận thanh toán");
                    for(var receipt:new com.greensteps.mobile.data.local.GuestReceiptStore(BookingResultActivity.this).list())
                        if(bookingId.equals(receipt.id())) {
                            com.greensteps.mobile.util.TripReminders.refreshOrder(BookingResultActivity.this,null,
                                new com.greensteps.mobile.data.local.TripHubData.Order(receipt.id(),receipt.title(),receipt.date(),null,receipt.amount(),receipt.status()));
                            if(!"SUCCESS".equals(st.name()))new com.greensteps.mobile.data.local.TripHubCache(BookingResultActivity.this)
                                .invalidateTicket("guest-management",bookingId);
                            break;
                        }
                    renderStatus(st.name(),null);}
                @Override public void onFailure(Call<com.greensteps.mobile.data.model.SepayModels.SepayStatusResponse> call,Throwable t){showRetry();}
            });return;
        }
        ApiClient.get(this).getBookingById(bookingId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.DetailResponse> call,
                                   @NonNull Response<BookingModels.DetailResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().success && response.body().booking != null) {
                    BookingModels.BookingItem b = response.body().booking;
                    BookingStateMachine.State st = BookingStateMachine.fromBackend(b.status, b.paymentStatus, null);
                    renderStatus(st.name(), b);
                } else showRetry();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.DetailResponse> call, @NonNull Throwable t) { showRetry(); }
        });
    }
}
