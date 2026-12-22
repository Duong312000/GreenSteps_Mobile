package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingLookupBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) {
            startActivity(new Intent(this, AuthActivity.class).putExtra("lookupAfterLogin", true));
            finish();
            return;
        }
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
        ApiClient.get(this).lookupBookingsByPhone(q.contains("@") ? null : q, q.contains("@") ? q : null).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.LookupResponse> call,
                                   @NonNull Response<BookingModels.LookupResponse> response) {
                binding.btnDoLookup.setEnabled(true);
                binding.etLookupPhone.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && response.body().success && response.body().bookings != null) {
                    List<BookingModels.BookingItem> results = new java.util.ArrayList<>();
                    for (BookingModels.BookingItem b : response.body().bookings) if (b.matches(q)) results.add(b);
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
}
