package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityTransportDetailBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TransportDetailActivity extends AppCompatActivity {

    private ActivityTransportDetailBinding binding;
    private String id;
    private String kind;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTransportDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        id = getIntent().getStringExtra("id");
        kind = getIntent().getStringExtra("kind");
        String title = getIntent().getStringExtra("title");
        double price = getIntent().getDoubleExtra("price", 0);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvTransTitle.setText(FormatUtils.safeText(title, "Phương tiện xanh"));
        binding.tvTransMeta.setText(FormatUtils.formatVnd(price));

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, 1);
        binding.etTransDate.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime()));

        ReservationFields.photo(binding.reservationPhoto, getIntent().getStringExtra("image"));
        ReservationFields.date(binding.etTransDate, cal);
        
        loadDetail();


        binding.btnBookTransport.setOnClickListener(v -> submitBooking());
    }

    private void loadDetail() {
        if (id == null) return;
        Call<FullApiModels.TransportItem> call = "rental".equals(kind)
                ? ApiClient.get(this).getTransportRentalDetail(id)
                : ApiClient.get(this).getTransportTripDetail(id);
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.TransportItem> call,
                                   @NonNull Response<FullApiModels.TransportItem> response) {
                if (response.isSuccessful() && response.body() != null) {
                    FullApiModels.TransportItem t = response.body();
                    ReservationFields.photo(binding.reservationPhoto, t.getDisplayImage());
                    if (t.carbonSavedKg != null && t.carbonSavedKg > 0) {
                        binding.tvTransEmissions.setText("Ước tính giảm " + t.carbonSavedKg + " kg CO₂");
                        binding.tvTransEmissions.setVisibility(android.view.View.VISIBLE);
                    }
                    binding.tvTransTitle.setText(t.getDisplayTitle());
                    binding.tvTransMeta.setText(FormatUtils.formatVnd(t.getPriceValue())
                            + (t.departureTime != null ? " • Khởi hành: " + t.departureTime : ""));
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.TransportItem> call, @NonNull Throwable t) { Toast.makeText(TransportDetailActivity.this, "Chưa tải được thông tin mới nhất.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void submitBooking() {
        String date = binding.etTransDate.getText() == null ? "" : binding.etTransDate.getText().toString().trim();
        int seats = ReservationFields.quantity(binding.etTransSeats);
        if (seats == 0) return;

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Xác nhận đặt xe")
                .setMessage(binding.tvTransTitle.getText() + "\n" + binding.tvTransMeta.getText()
                        + "\n" + date + " · " + seats + " chỗ")
                .setNegativeButton("Chỉnh sửa", null)
                .setPositiveButton("Xác nhận", (d,w) -> sendReservation(date, seats)).show();
    }

    private void sendReservation(String date, int seats) {
        if (!binding.btnBookTransport.isEnabled()) return;
        binding.btnBookTransport.setEnabled(false);
        ApiClient.get(this).createTransportBooking(new FullApiModels.TransportBookingRequest(kind, id, date, seats))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                           @NonNull Response<BookingModels.BasicResponse> response) {
                        binding.btnBookTransport.setEnabled(true);
                        Toast.makeText(TransportDetailActivity.this,
                                response.isSuccessful() ? "Đặt phương tiện thành công!" : response.code() == 401 ? "Đăng nhập để đặt dịch vụ." : response.code() == 409 ? "Không còn chỗ vào thời gian này." : "Chưa đặt được. Kiểm tra thông tin và thử lại.",
                                Toast.LENGTH_LONG).show();
                        if (response.isSuccessful()) finish();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                        binding.btnBookTransport.setEnabled(true);
                        Toast.makeText(TransportDetailActivity.this, "Chưa rõ kết quả. Kiểm tra đơn trước khi đặt lại.", Toast.LENGTH_LONG).show();
                    }
                });
    }
}
