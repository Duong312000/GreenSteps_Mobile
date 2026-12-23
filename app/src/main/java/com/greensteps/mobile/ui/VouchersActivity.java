package com.greensteps.mobile.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivitySimpleListBinding;
import com.greensteps.mobile.databinding.ItemCouponCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class VouchersActivity extends AppCompatActivity {

    private ActivitySimpleListBinding binding;
    private final List<CustomerModels.VoucherItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySimpleListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvScreenTitle.setText("Ưu đãi & Voucher của tôi");

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemCouponCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.VoucherItem v = items.get(position);
                String code = FormatUtils.safeText(v.code, "");
                holder.b.btnCouponClaim.setEnabled(!code.isEmpty());
                holder.b.tvCouponCode.setText(code.isEmpty() ? "Chưa có mã" : code);
                holder.b.tvCouponTitle.setText(FormatUtils.safeText(v.title, "Ưu đãi du lịch xanh"));
                holder.b.tvCouponDesc.setText(FormatUtils.safeText(v.description, "Áp dụng khi đặt chỗ trên GreenSteps"));
                boolean selecting = getIntent().getBooleanExtra("selectVoucher", false);
                holder.b.btnCouponClaim.setText(selecting ? "Áp dụng" : "Sao chép");
                holder.b.btnCouponClaim.setOnClickListener(view -> {
                    if (selecting) {
                        setResult(RESULT_OK, new android.content.Intent().putExtra("voucherCode", code));
                        finish();
                        return;
                    }
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("voucher", code));
                        Toast.makeText(VouchersActivity.this, "Đã sao chép mã " + code, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvList.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvList.setAdapter(adapter);
        loadVouchers();
    }

    private void loadVouchers() {
        ListFeedback.loading(binding.tvEmpty, binding.pbLoading);
        ApiClient.get(this).getMyVouchers().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<CustomerModels.VouchersResponse> call,
                                   @NonNull Response<CustomerModels.VouchersResponse> response) {
                binding.pbLoading.setVisibility(View.GONE);
                if (!(response.isSuccessful() && response.body() != null && response.body().getList() != null)) {
                    ListFeedback.retry(binding.tvEmpty, binding.pbLoading, "kho mã", VouchersActivity.this::loadVouchers);
                    return;
                }
                items.clear();
                items.addAll(response.body().getList());
                adapter.notifyDataSetChanged();
                binding.tvEmpty.setText("Bạn chưa có mã ưu đãi.");
                binding.tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<CustomerModels.VouchersResponse> call, @NonNull Throwable t) {
                ListFeedback.retry(binding.tvEmpty, binding.pbLoading, "kho mã", VouchersActivity.this::loadVouchers);
            }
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
