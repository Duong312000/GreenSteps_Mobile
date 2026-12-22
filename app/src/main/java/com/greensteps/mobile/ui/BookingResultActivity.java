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
    private String bookingId;
    private boolean animateSuccess;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingResultBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        bookingId = getIntent().getStringExtra("bookingId");
        String status = getIntent().getStringExtra("status");

        animateSuccess = savedInstanceState == null;
        if ("EXPIRED".equals(status)) renderStatus(status,null);
        else {
            binding.tvResultBadge.setText("Đang kiểm tra");
            binding.tvResultTitle.setText("Đang xác nhận trạng thái đơn");
            binding.tvResultDetails.setText(bookingId == null ? "Thiếu mã đơn" : "Mã đơn: " + bookingId);
        }
        verifyBookingFromServer();

        binding.btnGoBookings.setOnClickListener(v -> {
            startActivity(new Intent(this, MyBookingsActivity.class));
            finish();
        });

        binding.btnBackHome.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
        });
    }

    private void renderStatus(String status, BookingModels.BookingItem b) {
        String amountLine = (b != null && b.value != null) ? "\nSố tiền: " + FormatUtils.formatVnd(b.value) : "";
        String titleLine = (b != null) ? "\nDịch vụ: " + b.getDisplayTitle() : "";
        if ("SUCCESS".equals(status)) {
            if (animateSuccess) {
                animateSuccess = false;
                binding.tvResultBadge.setScaleX(.8f);
                binding.tvResultBadge.setScaleY(.8f);
                binding.tvResultBadge.animate().scaleX(1f).scaleY(1f).setDuration(250)
                        .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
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
