package com.greensteps.mobile.ui;

import com.greensteps.mobile.domain.WalletForm;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.WalletModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityWalletBinding;
import com.greensteps.mobile.databinding.BottomSheetWalletActionBinding;
import com.greensteps.mobile.databinding.ItemWalletTxBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class WalletActivity extends AppCompatActivity {

    private ActivityWalletBinding binding;
    private final List<CustomerModels.WalletTransactionItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hideAmount = getSharedPreferences("display", MODE_PRIVATE).getBoolean("balanceHidden", false);
        binding = ActivityWalletBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemWalletTxBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.WalletTransactionItem tx = items.get(position);
                holder.b.tvTxTitle.setText(FormatUtils.safeText(tx.description, FormatUtils.safeText(tx.type, "Giao dịch ví")));
                double amt = tx.amount != null ? tx.amount : 0;
                holder.b.tvTxAmount.setText(FormatUtils.money(amt));
                holder.b.tvTxMeta.setText(FormatUtils.safeText(tx.status, "Chưa rõ trạng thái")
                        + (tx.createdAt != null && !tx.createdAt.isEmpty() ? " • " + tx.createdAt : ""));
                holder.itemView.setOnClickListener(v -> {
                    if (tx.id != null) checkTxStatus(tx.id);
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvWalletTx.setLayoutManager(new LinearLayoutManager(this));
        binding.rvWalletTx.setAdapter(adapter);
        binding.rvWalletTx.setNestedScrollingEnabled(false);

        binding.btnActivateWallet.setOnClickListener(v ->
                ApiClient.get(this).activateWallet().enqueue(new WalletActionCallback("Đã kích hoạt Ví GreenSteps!")));
        binding.btnDeposit.setOnClickListener(v -> openWalletActionSheet("deposit", "Nạp tiền vào Ví", false));
        binding.btnWithdraw.setOnClickListener(v -> openWalletActionSheet("withdraw", "Rút tiền về ngân hàng", true));
        binding.btnTransfer.setOnClickListener(v -> openWalletActionSheet("transfer", "Chuyển tiền cho bạn bè", true));
        binding.btnRedeemPts.setOnClickListener(v -> openWalletActionSheet("redeem", "Đổi điểm lấy voucher", false));
        binding.btnTransferPts.setOnClickListener(v -> openWalletActionSheet("transfer_pts", "Chuyển điểm xanh", true));
        binding.btnAddBank.setOnClickListener(v -> openWalletActionSheet("add_bank", "Liên kết tài khoản ngân hàng", true));

        loadOverview();
        loadTransactions();
    }

    private void openWalletActionSheet(String action, String title, boolean needTarget) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        BottomSheetWalletActionBinding sb = BottomSheetWalletActionBinding.inflate(getLayoutInflater());
        sheet.setContentView(sb.getRoot());

        sb.tvWalletSheetTitle.setText(title);
        sb.tilSheetTarget.setVisibility(needTarget ? View.VISIBLE : View.GONE);

        boolean bank = action.equals("add_bank") || action.equals("withdraw");
        boolean points = action.equals("redeem") || action.equals("transfer_pts");
        sb.bank.setVisibility(bank ? View.VISIBLE : View.GONE);
        sb.holder.setVisibility(bank ? View.VISIBLE : View.GONE);
        sb.amountBox.setVisibility(action.equals("add_bank") ? View.GONE : View.VISIBLE);
        sb.amountBox.setHint(points ? "Số điểm xanh" : "Số tiền (₫)");
        sb.tilSheetTarget.setHint(bank ? "Số tài khoản" : "Email người nhận");
        sb.etSheetTarget.setInputType(bank ? android.text.InputType.TYPE_CLASS_NUMBER :
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        sb.btnSheetConfirm.setText("Xem lại");
        sb.btnSheetConfirm.setOnClickListener(v -> {
            FullApiModels.WalletActionRequest req;
            try {
                req = WalletForm.parse(action, sb.etSheetAmount.getText().toString(),
                        sb.etSheetTarget.getText().toString(), sb.bank.getText().toString(), sb.holder.getText().toString());
            } catch (IllegalArgumentException e) {
                sb.formError.setText(e.getMessage());
                return;
            }
            sb.formError.setText("");
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(title).setMessage(WalletForm.review(req))
                    .setNegativeButton("Chỉnh sửa", null)
                    .setPositiveButton("Xác nhận", (dialog, which) -> {
                        if (!sb.btnSheetConfirm.isEnabled()) return;
                        sb.btnSheetConfirm.setEnabled(false);
                        sheet.setCancelable(false);
                        sb.formError.setText("Đang gửi yêu cầu…");
                        var api = ApiClient.get(this);
                        Call<BookingModels.BasicResponse> call = switch (action) {
                            case "deposit" -> api.depositWallet(req);
                            case "withdraw" -> api.withdrawWallet(req);
                            case "transfer" -> api.transferWallet(req);
                            case "redeem" -> api.redeemPoints(req);
                            case "transfer_pts" -> api.transferPoints(req);
                            case "add_bank" -> api.addWalletMethod(req);
                            default -> throw new IllegalArgumentException(action);
                        };
                        call.enqueue(new WalletActionCallback(switch (action) {
                            case "deposit", "withdraw" -> "Đã gửi yêu cầu. Đang chờ đối soát.";
                            case "redeem" -> "Đã đổi điểm. Xem mã trong Kho voucher.";
                            default -> title + " thành công.";
                        }, sheet, sb));
                    }).show();
        });
        sheet.show();
    }

    private android.animation.ValueAnimator pointsAnimation;
    private int overviewVersion;

    private void displayPoints(long points) {
        if (pointsAnimation != null) pointsAnimation.cancel();
        binding.pointsSummary.setText(getString(com.greensteps.mobile.R.string.wallet_points,points));
        if (!Motion.enabled() || points <= 0 || points > Integer.MAX_VALUE) return;
        pointsAnimation = android.animation.ValueAnimator.ofInt(0,(int)points);
        pointsAnimation.setDuration(420);
        pointsAnimation.addUpdateListener(anim -> binding.pointsSummary.setText(
                getString(com.greensteps.mobile.R.string.wallet_points,(Integer)anim.getAnimatedValue())));
        pointsAnimation.start();
    }

    @Override protected void onDestroy() {
        overviewVersion++;
        if (pointsAnimation != null) pointsAnimation.cancel();
        super.onDestroy();
    }

    private boolean hideAmount;

    private void renderBalance(Double value) {
        binding.tvWalletSummary.setText(value == null ? "Chưa có số dư" :
                hideAmount ? "•••••• ₫" : FormatUtils.money(value));
        binding.toggleBalance.setText(hideAmount ? "Hiện số dư" : "Ẩn số dư");
    }

    private void loadOverview() {
        int version = ++overviewVersion;
        ApiClient.get(this).getWalletOverview().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<WalletModels.WalletOverviewResponse> call,
                                   @NonNull Response<WalletModels.WalletOverviewResponse> response) {
                if (version != overviewVersion || isFinishing()) return;
                if (response.isSuccessful() && response.body() != null) {
                    WalletModels.WalletOverviewResponse res = response.body();
                    Double bal = res.wallet != null && res.wallet.balance != null
                            ? res.wallet.balance : res.balance;
                    Double pts = res.wallet != null && res.wallet.greenPoints != null
                            ? res.wallet.greenPoints : res.points;
                    if (res.wallet != null && res.wallet.availableBalance != null) bal = res.wallet.availableBalance;
                    binding.btnActivateWallet.setVisibility(res.wallet != null && Boolean.TRUE.equals(res.wallet.registered) ? View.GONE : View.VISIBLE);
                    binding.tvWalletSummary.setOnClickListener(null);
                    final Double amount = bal;
                    renderBalance(amount);
                    binding.toggleBalance.setVisibility(amount == null ? View.GONE : View.VISIBLE);
                    binding.toggleBalance.setOnClickListener(v -> {
                        hideAmount = !hideAmount;
                        getSharedPreferences("display", MODE_PRIVATE).edit().putBoolean("balanceHidden", hideAmount).apply();
                        renderBalance(amount);
                        Motion.rise(binding.tvWalletSummary);
                    });
                    binding.pointsSummary.setVisibility(pts == null ? View.GONE : View.VISIBLE);
                    if (pts != null) displayPoints(Math.round(pts));
                } else {
                    binding.pointsSummary.setVisibility(View.GONE);
                    binding.toggleBalance.setVisibility(View.GONE);
                    binding.tvWalletSummary.setText("Chưa tải được số dư. Chạm để thử lại.");
                    binding.tvWalletSummary.setOnClickListener(v -> loadOverview());
                }
            }

            @Override
            public void onFailure(@NonNull Call<WalletModels.WalletOverviewResponse> call, @NonNull Throwable t) {
                if (version != overviewVersion || isFinishing()) return;
                binding.pointsSummary.setVisibility(View.GONE);
                    binding.toggleBalance.setVisibility(View.GONE);
                    binding.tvWalletSummary.setText("Chưa tải được số dư. Chạm để thử lại.");
                binding.tvWalletSummary.setOnClickListener(v -> loadOverview());
            }
        });
    }

    private void loadTransactions() {
        ApiClient.get(this).getWalletTransactions().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<CustomerModels.WalletTransactionsResponse> call,
                                   @NonNull Response<CustomerModels.WalletTransactionsResponse> response) {
                items.clear();
                if (response.isSuccessful() && response.body() != null && response.body().getList() != null) {
                    items.addAll(response.body().getList());
                } else transactionError();
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onFailure(@NonNull Call<CustomerModels.WalletTransactionsResponse> call, @NonNull Throwable t) { transactionError(); }
        });
    }

    private void transactionError() {
        if (isDestroyed()) return;
        com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),"Không tải được lịch sử giao dịch.",
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction("Thử lại", v -> loadTransactions()).show();
    }

    private void checkTxStatus(String txId) {
        ApiClient.get(this).getWalletTransactionStatus(txId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<Map<String, Object>> call, @NonNull Response<Map<String, Object>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Toast.makeText(WalletActivity.this, "Trạng thái GD: " + response.body().get("status"), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<Map<String, Object>> call, @NonNull Throwable t) { transactionError(); }
        });
    }

    private class WalletActionCallback implements Callback<BookingModels.BasicResponse> {
        private final String okMsg;

        private final BottomSheetDialog sheet;
        private final BottomSheetWalletActionBinding form;
        WalletActionCallback(String message) { this(message, null, null); }
        WalletActionCallback(String message, BottomSheetDialog sheet, BottomSheetWalletActionBinding form) {
            this.okMsg = message;
            this.sheet = sheet;
            this.form = form;
        }

        @Override
        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
            if (isFinishing() || isDestroyed()) return;
            if (response.code() >= 500 || (response.isSuccessful() && response.body() == null)) {
                uncertain();
                return;
            }
            if (!response.isSuccessful() || !response.body().success) {
                String msg = "Yêu cầu chưa được chấp nhận. Kiểm tra lại thông tin và số dư.";
                if (form != null) {
                    sheet.setCancelable(true);
                    form.btnSheetConfirm.setEnabled(true);
                    form.formError.setText(msg);
                } else Toast.makeText(WalletActivity.this, msg, Toast.LENGTH_LONG).show();
                return;
            }
            if (sheet != null) sheet.dismiss();
            Toast.makeText(WalletActivity.this, okMsg, Toast.LENGTH_LONG).show();
            loadOverview();
            loadTransactions();
        }

        @Override
        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { uncertain(); }

        private void uncertain() {
            if (isFinishing() || isDestroyed()) return;
            if (sheet != null) sheet.dismiss();
            new androidx.appcompat.app.AlertDialog.Builder(WalletActivity.this)
                    .setTitle("Chưa rõ kết quả")
                    .setMessage("Kiểm tra ví và lịch sử giao dịch trước khi gửi lại yêu cầu.")
                    .setPositiveButton("Kiểm tra ví", (d, w) -> { loadOverview(); loadTransactions(); }).show();
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemWalletTxBinding b;

        VH(ItemWalletTxBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
