package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityBookingDetailBinding;
import com.greensteps.mobile.domain.BookingStateMachine;
import com.greensteps.mobile.util.FormatUtils;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingDetailActivity extends AppCompatActivity {

    private ActivityBookingDetailBinding binding;
    private String bookingId;
    private BookingModels.BookingItem current;
    private boolean busy;
    private boolean refundSent;
    private boolean changeSent;

    private void refreshActions() {
        boolean enabled = !busy && current != null && current.editable();
        binding.btnSubmitChangeReq.setEnabled(enabled && !changeSent);
        binding.btnRequestRefund.setEnabled(enabled && !refundSent && "deposit".equals(current.status)
                && !"refund_pending".equals(current.escrowStatus));
        binding.btnCancelBookingDetail.setEnabled(enabled && !refundSent && current.canCancel());
    }

    private void confirm(String title, String message, Runnable submit) {
        if (busy || current == null) return;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title)
                .setMessage("Đơn " + bookingId + "\n" + current.getDisplayTitle() + "\n\n" + message)
                .setNegativeButton("Giữ đơn", null)
                .setPositiveButton("Hủy đơn", (d,w) -> {
                    if (busy) return;
                    busy = true;
                    refreshActions();
                    submit.run();
                }).show();
    }

    private void chooseDate() {
        java.util.Calendar now = java.util.Calendar.getInstance();
        android.app.DatePickerDialog dialog = new android.app.DatePickerDialog(this,
                (picker, y, m, d) -> {
                    binding.etNewChangeDate.setText(String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", y,m+1,d));
                    binding.etNewChangeDate.setError(null);
                }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.show();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        bookingId = getIntent().getStringExtra("bookingId");
        if(bookingId!=null&&(bookingId.startsWith("BKS-G-")||bookingId.startsWith("BKT-G-"))&&new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()){
            startActivity(new android.content.Intent(this,GuestOrderManagementActivity.class).putExtra("bookingId",bookingId).putExtra("account_order",true));
            finish();return;
        }
        binding.btnBack.setOnClickListener(v -> finish());

        refreshActions();
        binding.etNewChangeDate.setFocusable(false);
        binding.etNewChangeDate.setOnClickListener(v -> chooseDate());
        loadBookingDetail();
        loadChangeRequests();

        binding.btnSubmitChangeReq.setOnClickListener(v -> submitChangeRequest());
        binding.btnRequestRefund.setOnClickListener(v -> submitRefund());
        binding.btnCancelBookingDetail.setOnClickListener(v -> confirm("Hủy đơn đặt chỗ?", "Đơn sẽ bị hủy. Với đơn có cọc, hủy trước ít nhất 3 ngày được hoàn cọc về ví. Hủy muộn sẽ mất cọc.", this::submitCancel));
    }

    private void loadBookingDetail() {
        if (bookingId == null) return;
        ApiClient.get(this).getBookingById(bookingId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.DetailResponse> call,
                                   @NonNull Response<BookingModels.DetailResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().success && response.body().booking != null) {
                    BookingModels.BookingItem b = response.body().booking;
                    if (!bookingId.equals(b.id)) { detailError(); return; }
                    current = b;
                    var session=new com.greensteps.mobile.data.local.SessionManager(BookingDetailActivity.this);
                    if(session.isLoggedIn()&&com.greensteps.mobile.data.local.TripHubData.validId(session.getUserId())){
                        String scope="account:"+session.getUserId();
                        new com.greensteps.mobile.data.local.TripHubCache(BookingDetailActivity.this).updateTicket(scope,b);
                        var rows=com.greensteps.mobile.data.local.TripHubData.orders(java.util.List.of(b));
                        if(!rows.isEmpty())com.greensteps.mobile.util.TripReminders.refreshOrder(BookingDetailActivity.this,scope,rows.get(0));
                    }
                    refreshActions();
                    binding.tvBookingDetailSummary.setOnClickListener(null);
                    binding.tvBookingDetailSummary.setText(
                            b.getDisplayTitle()
                                    + "\nMã đơn: " + b.id
                                    + "\nTrạng thái: " + b.displayStatus()
                                    + "\nNgày khởi hành: " + FormatUtils.safeText(b.bookingDate, "Chưa rõ")
                                    + "\nTổng tiền: " + (b.value == null ? "Chưa có giá" : FormatUtils.money(b.value))
                    );
                } else detailError();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.DetailResponse> call, @NonNull Throwable t) { detailError(); }
        });
    }

    private void detailError() {
        current = null;
        refreshActions();
        binding.tvBookingDetailSummary.setText("Không tải được đơn. Chạm để thử lại.");
        binding.tvBookingDetailSummary.setOnClickListener(v -> loadBookingDetail());
    }

    private void loadChangeRequests() {
        ApiClient.get(this).getChangeRequests().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<Map<String, Object>>> call,
                                   @NonNull Response<List<Map<String, Object>>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    StringBuilder text = new StringBuilder();
                    for (Map<String,Object> row : response.body()) {
                        if (!bookingId.equals(row.get("booking_id")) || !"date_change".equals(row.get("type"))) continue;
                        Object content = row.get("new_content");
                        Object date = content instanceof Map ? ((Map<?,?>)content).get("date") : null;
                        String status = switch (String.valueOf(row.get("status"))) {
                            case "approved" -> "Đã duyệt";
                            case "rejected" -> "Từ chối";
                            case "pending" -> "Chờ duyệt";
                            case "proposed" -> "Có đề xuất mới";
                            default -> "Đang xử lý";
                        };
                        text.append(date == null ? "Đổi lịch" : date).append(" · ").append(status).append('\n');
                    }
                    binding.tvChangeReqHistory.setText(text.length() == 0 ? "Chưa có yêu cầu đổi lịch." : text.toString().trim());
                } else historyError();
            }

            @Override
            public void onFailure(@NonNull Call<List<Map<String, Object>>> call, @NonNull Throwable t) { historyError(); }
        });
    }

    private void historyError() {
        binding.tvChangeReqHistory.setText("Không tải được lịch sử. Chạm để thử lại.");
        binding.tvChangeReqHistory.setOnClickListener(v -> loadChangeRequests());
    }

    private void submitChangeRequest() {
        String date = binding.etNewChangeDate.getText() == null ? "" : binding.etNewChangeDate.getText().toString().trim();
        String reason = binding.etChangeReason.getText() == null ? "" : binding.etChangeReason.getText().toString().trim();
        if (current == null || date.isEmpty() || date.equals(current.bookingDate)) {
            binding.etNewChangeDate.setError("Chọn ngày khác ngày hiện tại của đơn.");
            chooseDate();
            return;
        }
        busy = true;
        refreshActions();
        invalidateSavedTicket();
        ApiClient.get(this).createChangeRequest(new FullApiModels.ChangeRequestCreate(current, date, reason))
                .enqueue(new SimpleToastCallback("Đã gửi yêu cầu đổi lịch!"));
    }

    private void submitRefund() {
        android.widget.EditText reason = new android.widget.EditText(this);
        reason.setHint("Lý do yêu cầu hoàn tiền");
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Yêu cầu hoàn tiền đơn " + bookingId)
                .setMessage("Số tiền hoàn phụ thuộc điều kiện của đơn. Yêu cầu cần được xét duyệt.")
                .setView(reason).setNegativeButton("Quay lại", null)
                .setPositiveButton("Gửi yêu cầu", (d,w) -> {
                    if (busy) return;
                    busy = true;
                    refreshActions();
                    invalidateSavedTicket();
                    ApiClient.get(this).requestBookingRefund(new FullApiModels.RefundRequestBody(bookingId,
                            reason.getText().toString().trim())).enqueue(new SimpleToastCallback("Đã gửi yêu cầu hoàn tiền."));
                }).show();
    }

    private void invalidateSavedTicket(){
        var session=new com.greensteps.mobile.data.local.SessionManager(this);
        if(session.isLoggedIn()&&com.greensteps.mobile.data.local.TripHubData.validId(session.getUserId()))
            new com.greensteps.mobile.data.local.TripHubCache(this).invalidateTicket("account:"+session.getUserId(),bookingId);
    }
    private void submitCancel() {
        if (bookingId == null) return;
        invalidateSavedTicket();
        ApiClient.get(this).cancelBooking(new BookingModels.CancelBookingRequest(bookingId, "Khách hủy đơn"))
                .enqueue(new SimpleToastCallback("Đã gửi yêu cầu hủy đơn!"));
    }

    private class SimpleToastCallback implements Callback<BookingModels.BasicResponse> {
        private final String ok;

        SimpleToastCallback(String ok) { this.ok = ok; }

        @Override
        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
            if (isDestroyed()) return;
            busy = false;
            boolean success = response.isSuccessful() && response.body() != null && response.body().success;
            if (response.code() >= 500 || response.isSuccessful() && response.body() == null) {
                uncertain();
                return;
            }
            Toast.makeText(BookingDetailActivity.this, success
                    ? FormatUtils.safeText(response.body().message, ok) : "Yêu cầu chưa được chấp nhận.", Toast.LENGTH_LONG).show();
            if (success) {
                String path = call.request().url().encodedPath();
                refundSent |= path.endsWith("/request-refund");
                changeSent |= path.endsWith("/change-requests");
                current = null;
            }
            refreshActions();
            if (success) {
                loadBookingDetail();
                loadChangeRequests();
            }
        }

        @Override
        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { uncertain(); }

        private void uncertain() {
            busy = false;
            current = null;
            refreshActions();
            binding.tvBookingDetailSummary.setText("Chưa rõ kết quả. Chạm để kiểm tra đơn trước khi gửi lại.");
            binding.tvBookingDetailSummary.setOnClickListener(v -> { loadBookingDetail(); loadChangeRequests(); });
        }
    }
}
