package com.greensteps.mobile.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityHelpCenterBinding;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HelpCenterActivity extends AppCompatActivity {

    private ActivityHelpCenterBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHelpCenterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        binding.tvHelpContact.setOnClickListener(v -> {
            Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:19006868"));
            startActivity(dial);
        });

        binding.tvHelpCancellation.setOnClickListener(v -> {
            Intent lookup = new Intent(this, BookingLookupActivity.class);
            startActivity(lookup);
        });

        loadGstcCriteria();
        loadCommunityStandards();
    }

    private void loadGstcCriteria() {
        ApiClient.get(this).getEcoCriteria().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.EcoScoreResponse> call,
                                   @NonNull Response<FullApiModels.EcoScoreResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().criteria != null
                        && !response.body().criteria.isEmpty()) {
                    StringBuilder sb = new StringBuilder("Tiêu chuẩn Du lịch Bền vững (GSTC) & Về GreenSteps\n");
                    sb.append("GreenSteps kết nối du khách với tour, lưu trú, xe điện và ẩm thực bản địa đạt chuẩn bền vững.\n");
                    sb.append("Quy trình 3 bước: Chọn điểm đến/Lên lịch trình -> Đặt cọc SePay VietQR/Ví -> Nhận E-Ticket & Tích điểm xanh.\n");
                    for (String c : response.body().criteria) {
                        sb.append("- ").append(c).append("\n");
                    }
                    binding.tvHelpGstc.setText(sb.toString().trim());
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.EcoScoreResponse> call, @NonNull Throwable t) {
                Toast.makeText(HelpCenterActivity.this, "Đang hiển thị tài liệu ngoại tuyến.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadCommunityStandards() {
        ApiClient.get(this).getCommunityStandards().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<FullApiModels.StandardItem>> call,
                                   @NonNull Response<List<FullApiModels.StandardItem>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    StringBuilder sb = new StringBuilder("Quy tắc cộng đồng\n");
                    for (FullApiModels.StandardItem s : response.body()) {
                        if (s.title != null) sb.append("- ").append(s.title).append("\n");
                    }
                    binding.standards.setText(sb.toString().trim());
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<FullApiModels.StandardItem>> call, @NonNull Throwable t) { binding.standards.setText("Chạm để tải lại quy tắc cộng đồng."); binding.standards.setOnClickListener(v -> loadCommunityStandards()); }
        });
    }
}
