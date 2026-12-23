package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityAccountSecurityBinding;
import com.greensteps.mobile.databinding.ItemSessionBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AccountSecurityActivity extends AppCompatActivity {

    private ActivityAccountSecurityBinding binding;
    private final List<FullApiModels.SessionItem> sessions = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountSecurityBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemSessionBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                FullApiModels.SessionItem s = sessions.get(position);
                String dev = FormatUtils.safeText(s.device, FormatUtils.safeText(s.userAgent, "Thiết bị đăng nhập"));
                holder.b.tvSessionDevice.setText(s.current ? dev + " (Hiện tại)" : dev);
                holder.b.tvSessionMeta.setText("IP: " + FormatUtils.safeText(s.ip, "Ẩn") + " • " + FormatUtils.safeText(s.lastActiveAt, ""));
            }

            @Override
            public int getItemCount() {
                return sessions.size();
            }
        };

        binding.rvSessions.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSessions.setAdapter(adapter);

        binding.passwordHeading.setOnClickListener(v -> togglePanel(binding.passwordHeading, binding.passwordPanel,
                binding.emailHeading, binding.emailPanel));
        binding.emailHeading.setOnClickListener(v -> togglePanel(binding.emailHeading, binding.emailPanel,
                binding.passwordHeading, binding.passwordPanel));
        binding.btnChangePass.setOnClickListener(v -> changePassword());
        binding.btnRequestEmailOtp.setOnClickListener(v -> requestEmailChange());
        binding.btnConfirmEmailChange.setOnClickListener(v -> confirmEmailChange());
        binding.btnRevokeOthers.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Đăng xuất các thiết bị khác?")
                .setMessage("Thiết bị này vẫn đăng nhập. Các thiết bị còn lại sẽ cần đăng nhập lại.")
                .setNegativeButton("Giữ nguyên", null)
                .setPositiveButton("Đăng xuất", (d,w) -> revokeOtherSessions()).show());

        loadSecurityData();
    }

    private void togglePanel(android.widget.TextView heading, android.view.View panel,
                             android.widget.TextView other, android.view.View otherPanel) {
        boolean open = panel.getVisibility() != android.view.View.VISIBLE;
        otherPanel.setVisibility(android.view.View.GONE);
        other.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,android.R.drawable.arrow_down_float,0);
        panel.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
        if (open) Motion.rise(panel);
        heading.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,
                open ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float,0);
        androidx.core.view.ViewCompat.setStateDescription(heading, open ? "Đã mở" : "Đã thu gọn");
        androidx.core.view.ViewCompat.setStateDescription(other, "Đã thu gọn");
        androidx.core.view.WindowCompat.getInsetsController(getWindow(),heading)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
    }

    private void connectionError() {
        if (isDestroyed()) return;
        com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),
                "Không thể xác minh kết quả. Kiểm tra kết nối.", com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                .setAction("Tải lại", v -> loadSecurityData()).show();
    }

    private void loadSecurityData() {
        ApiClient.get(this).getSecurityOverview().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.SecurityOverviewResponse> call,
                                   @NonNull Response<FullApiModels.SecurityOverviewResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    FullApiModels.SecurityOverviewResponse ov = response.body();
                    binding.tvSecurityOverview.setText("Email: " + FormatUtils.safeText(ov.email, "Chưa rõ")
                            + "\nTrạng thái xác thực: " + (ov.emailVerified ? "Đã xác thực" : "Chưa xác thực")
                            + "\nSố phiên đang hoạt động: " + ov.activeSessionsCount);
                } else connectionError();
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.SecurityOverviewResponse> call, @NonNull Throwable t) { connectionError(); }
        });

        ApiClient.get(this).getSecuritySessions().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.SessionsResponse> call,
                                   @NonNull Response<FullApiModels.SessionsResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().sessions != null) {
                    sessions.clear();
                    sessions.addAll(response.body().sessions);
                    adapter.notifyDataSetChanged();
                } else connectionError();
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.SessionsResponse> call, @NonNull Throwable t) { connectionError(); }
        });
    }

    private void changePassword() {
        String oldP = binding.etOldPass.getText() == null ? "" : binding.etOldPass.getText().toString().trim();
        String newP = binding.etNewPass.getText() == null ? "" : binding.etNewPass.getText().toString().trim();
        if (oldP.isEmpty() || newP.length() < 6) {
            Toast.makeText(this, "Nhập mật khẩu cũ và mật khẩu mới tối thiểu 6 ký tự.", Toast.LENGTH_SHORT).show();
            return;
        }
        ApiClient.get(this).changePassword(new FullApiModels.ChangePasswordRequest(oldP, newP))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                           @NonNull Response<BookingModels.BasicResponse> response) {
                        Toast.makeText(AccountSecurityActivity.this,
                                response.isSuccessful() ? "Đổi mật khẩu thành công!" : "Mật khẩu cũ không đúng.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { connectionError(); }
                });
    }

    private void requestEmailChange() {
        String email = binding.etNewEmail.getText() == null ? "" : binding.etNewEmail.getText().toString().trim();
        String pass = binding.etOldPass.getText() == null ? "" : binding.etOldPass.getText().toString().trim();
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etNewEmail.setError("Nhập địa chỉ email hợp lệ.");
            return;
        }
        ApiClient.get(this).requestEmailChange(new FullApiModels.EmailChangeRequest(email, pass))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                           @NonNull Response<BookingModels.BasicResponse> response) {
                        Toast.makeText(AccountSecurityActivity.this,
                                response.isSuccessful() ? "Đã gửi OTP tới email mới." : "Không gửi được OTP.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { connectionError(); }
                });
    }

    private void confirmEmailChange() {
        String otp = binding.etEmailOtp.getText() == null ? "" : binding.etEmailOtp.getText().toString().trim();
        if (!otp.matches("[0-9]{6}")) {
            binding.etEmailOtp.setError("Nhập mã gồm 6 chữ số.");
            return;
        }
        ApiClient.get(this).confirmEmailChange(new FullApiModels.EmailChangeConfirmRequest(otp))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                           @NonNull Response<BookingModels.BasicResponse> response) {
                        Toast.makeText(AccountSecurityActivity.this,
                                response.isSuccessful() ? "Đổi email thành công!" : "Mã OTP không đúng.", Toast.LENGTH_SHORT).show();
                        if (response.isSuccessful()) loadSecurityData();
                    }

                    @Override
                    public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { connectionError(); }
                });
    }

    private void revokeOtherSessions() {
        ApiClient.get(this).revokeOtherSessions().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                   @NonNull Response<BookingModels.BasicResponse> response) {
                Toast.makeText(AccountSecurityActivity.this,
                        response.isSuccessful() ? "Đã đăng xuất toàn bộ thiết bị khác." : "Thao tác thất bại.", Toast.LENGTH_SHORT).show();
                if (response.isSuccessful()) loadSecurityData();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { connectionError(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemSessionBinding b;

        VH(ItemSessionBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
