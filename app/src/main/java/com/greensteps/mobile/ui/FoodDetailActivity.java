package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityFoodDetailBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FoodDetailActivity extends AppCompatActivity {

    private ActivityFoodDetailBinding binding;
    private String id;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityFoodDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        id = getIntent().getStringExtra("id");
        String name = getIntent().getStringExtra("name");

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvFoodName.setText(FormatUtils.safeText(name, "Quán ăn địa phương"));

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, 1);
        binding.etFoodDate.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime()));

        ReservationFields.photo(binding.reservationPhoto, getIntent().getStringExtra("image"));
        ReservationFields.date(binding.etFoodDate, cal);
        binding.etFoodTime.setFocusable(false);
        binding.etFoodTime.setOnClickListener(v -> {
            String[] parts = binding.etFoodTime.getText().toString().split(":");
            new android.app.TimePickerDialog(this, (view, hour, minute) ->
                    binding.etFoodTime.setText(String.format(Locale.US, "%02d:%02d", hour, minute)),
                    Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), true).show();
        });
        loadDetail();
        binding.btnReserveFood.setOnClickListener(v -> reserveTable());
    }

    private void loadDetail() {
        if (id == null) return;
        ApiClient.get(this).getFoodPlaceDetail(id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.FoodPlaceItem> call,
                                   @NonNull Response<FullApiModels.FoodPlaceItem> response) {
                if (response.isSuccessful() && response.body() != null) {
                    FullApiModels.FoodPlaceItem p = response.body();
                    ReservationFields.photo(binding.reservationPhoto, p.getDisplayImage());
                    binding.tvFoodName.setText(p.getDisplayName());
                    binding.tvFoodMeta.setText(FormatUtils.safeText(p.address, FormatUtils.safeText(p.destination, "")));
                    binding.tvFoodDesc.setText(FormatUtils.safeText(p.description, "Chưa có mô tả chi tiết."));
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.FoodPlaceItem> call, @NonNull Throwable t) { Toast.makeText(FoodDetailActivity.this, "Chưa tải được thông tin mới nhất.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void reserveTable() {
        if (id == null) return;
        String date = binding.etFoodDate.getText() == null ? "" : binding.etFoodDate.getText().toString().trim();
        String time = binding.etFoodTime.getText() == null ? "18:30" : binding.etFoodTime.getText().toString().trim();
        int guests = ReservationFields.quantity(binding.etFoodGuests);
        if (guests == 0) return;

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Xác nhận đặt bàn")
                .setMessage(binding.tvFoodName.getText() + "\n" + binding.tvFoodMeta.getText()
                        + "\n" + date + " · " + time + " · " + guests + " khách")
                .setNegativeButton("Chỉnh sửa", null)
                .setPositiveButton("Xác nhận", (d,w) -> sendReservation(date, time, guests)).show();
    }

    private void sendReservation(String date, String time, int guests) {
        if (!binding.btnReserveFood.isEnabled()) return;
        binding.btnReserveFood.setEnabled(false);
        ApiClient.get(this).reserveFoodPlace(id, new FullApiModels.FoodReservationRequest(date, time, guests, ""))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                           @NonNull Response<BookingModels.BasicResponse> response) {
                        binding.btnReserveFood.setEnabled(true);
                        Toast.makeText(FoodDetailActivity.this,
                                response.isSuccessful() ? "Đặt bàn thành công!" : response.code() == 401 ? "Đăng nhập để đặt dịch vụ." : response.code() == 409 ? "Không còn chỗ vào thời gian này." : "Chưa đặt được. Kiểm tra thông tin và thử lại.", Toast.LENGTH_LONG).show();
                        if (response.isSuccessful()) finish();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                        binding.btnReserveFood.setEnabled(true);
                        Toast.makeText(FoodDetailActivity.this, "Chưa rõ kết quả. Kiểm tra đơn trước khi đặt lại.", Toast.LENGTH_LONG).show();
                    }
                });
    }
}
