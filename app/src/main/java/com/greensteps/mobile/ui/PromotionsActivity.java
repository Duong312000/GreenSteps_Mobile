package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityPromotionsBinding;
import com.greensteps.mobile.databinding.ItemCouponCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class PromotionsActivity extends AppCompatActivity {

    private ActivityPromotionsBinding binding;
    private final List<CustomerModels.VoucherItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPromotionsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRedeemPoints.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Đổi 1.000 điểm lấy voucher?")
                .setMessage("Điểm sẽ được trừ khi đổi thành công.")
                .setNegativeButton("Quay lại", null).setPositiveButton("Đổi điểm", (d,w) -> redeemPoints()).show());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemCouponCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.VoucherItem p = items.get(position);
                holder.b.tvCouponCode.setText(FormatUtils.safeText(p.code, "Ưu đãi"));
                holder.b.tvCouponTitle.setText(FormatUtils.safeText(p.title, FormatUtils.safeText(p.code, "Ưu đãi GreenSteps")));
                holder.b.tvCouponDesc.setText(FormatUtils.safeText(p.description, "Nhấn Nhận mã để lưu vào Kho Voucher."));
                holder.b.btnCouponClaim.setOnClickListener(v -> claimCampaign(p.id));
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvPromotions.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvPromotions.setAdapter(adapter);
        loadSavedPromotions();
    }

    private void loadSavedPromotions() {
        ListFeedback.loading(binding.tvPromoEmpty, binding.pbPromo);
        ApiClient.get(this).getSavedPromotions().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<CustomerModels.VouchersResponse> call,
                                   @NonNull Response<CustomerModels.VouchersResponse> response) {
                binding.pbPromo.setVisibility(View.GONE);
                if (!(response.isSuccessful() && response.body() != null && response.body().getList() != null)) {
                    ListFeedback.retry(binding.tvPromoEmpty, binding.pbPromo, "ưu đãi", PromotionsActivity.this::loadSavedPromotions);
                    return;
                }
                items.clear();
                items.addAll(response.body().getList());
                adapter.notifyDataSetChanged();
                binding.tvPromoEmpty.setText("Chưa có ưu đãi trong danh sách.");
                binding.tvPromoEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<CustomerModels.VouchersResponse> call, @NonNull Throwable t) {
                ListFeedback.retry(binding.tvPromoEmpty, binding.pbPromo, "ưu đãi", PromotionsActivity.this::loadSavedPromotions);
            }
        });
    }

    private void claimCampaign(String id) {
        if (id == null) return;
        ApiClient.get(this).claimPromotion(id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                Toast.makeText(PromotionsActivity.this,
                        response.isSuccessful() ? "Đã nhận mã ưu đãi!" : "Không nhận được mã.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { Toast.makeText(PromotionsActivity.this,"Kiểm tra kho mã trước khi nhận lại.", Toast.LENGTH_LONG).show(); }
        });
    }

    private void redeemPoints() {
        binding.btnRedeemPoints.setEnabled(false);
        ApiClient.get(this).redeemVoucher(new FullApiModels.RedeemVoucherRequest(1000)).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                binding.btnRedeemPoints.setEnabled(true);
                Toast.makeText(PromotionsActivity.this,
                        response.isSuccessful() ? "Đã đổi điểm thành Voucher!" : "Điểm xanh chưa đủ để đổi.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { binding.btnRedeemPoints.setEnabled(true); Toast.makeText(PromotionsActivity.this,"Chưa rõ kết quả. Kiểm tra kho voucher trước khi đổi lại.", Toast.LENGTH_LONG).show(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCouponCardBinding b;

        VH(ItemCouponCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
