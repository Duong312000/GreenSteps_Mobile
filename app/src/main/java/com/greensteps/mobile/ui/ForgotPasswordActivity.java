package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityForgotPasswordBinding;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ForgotPasswordActivity extends AppCompatActivity {

    private enum Step { REQUEST_OTP, VERIFY_OTP, RESET_PASSWORD }

    private ActivityForgotPasswordBinding binding;
    private Step step = Step.REQUEST_OTP;
    private String email = "";
    private String resetToken = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.resetEmail.setOnClickListener(v -> {
            if (!binding.btnForgotSubmit.isEnabled()) return;
            step = Step.REQUEST_OTP;
            binding.stepLabel.setText("1 / 3   Email");
            binding.resetProgress.setProgress(1, Motion.enabled());
            Motion.rise(binding.tvStepDesc);
            binding.tilForgotEmail.setVisibility(View.VISIBLE);
            binding.tilForgotOtp.setVisibility(View.GONE);
            binding.tvForgotError.setVisibility(View.GONE);
            binding.resetEmail.setVisibility(View.GONE);
            binding.etForgotOtp.setText("");
            binding.tvStepDesc.setText("Kiểm tra email trước khi nhận mã mới.");
            binding.btnForgotSubmit.setText("Gửi mã");
        });
        binding.btnForgotSubmit.setOnClickListener(v -> handleNext());
    }

    private void handleNext() {
        binding.tvForgotError.setVisibility(View.GONE);
        if (step == Step.REQUEST_OTP) {
            email = binding.etForgotEmail.getText() == null ? "" : binding.etForgotEmail.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                showError("Vui lòng nhập email.");
                return;
            }
            binding.btnForgotSubmit.setEnabled(false);
            ApiClient.get(this).requestForgotOtp(new FullApiModels.EmailRequest(email))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                               @NonNull Response<BookingModels.BasicResponse> response) {
                            binding.btnForgotSubmit.setEnabled(true);
                            if (response.isSuccessful()) {
                                step = Step.VERIFY_OTP;
                                binding.stepLabel.setText("2 / 3   Mã xác thực");
                                binding.resetProgress.setProgress(2, Motion.enabled());
                                Motion.rise(binding.tvStepDesc);
                                binding.resetEmail.setVisibility(View.VISIBLE);
                                binding.tilForgotEmail.setVisibility(View.GONE);
                                binding.tilForgotOtp.setVisibility(View.VISIBLE);
                                binding.tvStepDesc.setText("Nhập mã OTP 6 chữ số đã gửi về " + email);
                                binding.btnForgotSubmit.setText("Xác thực OTP");
                            } else {
                                showError("Không gửi được OTP. Kiểm tra lại email.");
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                            binding.btnForgotSubmit.setEnabled(true);
                            showError("Lỗi kết nối máy chủ.");
                        }
                    });
        } else if (step == Step.VERIFY_OTP) {
            String otp = binding.etForgotOtp.getText() == null ? "" : binding.etForgotOtp.getText().toString().trim();
            if (otp.length() != 6) {
                showError("Mã OTP phải gồm 6 chữ số.");
                return;
            }
            binding.btnForgotSubmit.setEnabled(false);
            ApiClient.get(this).verifyForgotOtp(new AuthModels.VerifyOtpRequest(email, otp))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<FullApiModels.ResetOtpResponse> call,
                                               @NonNull Response<FullApiModels.ResetOtpResponse> response) {
                            binding.btnForgotSubmit.setEnabled(true);
                            if (response.isSuccessful() && response.body() != null && response.body().resetToken != null) {
                                resetToken = response.body().resetToken;
                                step = Step.RESET_PASSWORD;
                                binding.stepLabel.setText("3 / 3   Mật khẩu mới");
                                binding.resetProgress.setProgress(3, Motion.enabled());
                                Motion.rise(binding.tvStepDesc);
                                binding.tilForgotOtp.setVisibility(View.GONE);
                                binding.resetEmail.setVisibility(View.GONE);
                                binding.tilNewPassword.setVisibility(View.VISIBLE);
                                binding.tvStepDesc.setText("Nhập mật khẩu mới cho tài khoản của bạn.");
                                binding.btnForgotSubmit.setText("Đặt lại mật khẩu");
                            } else {
                                showError("Mã OTP không hợp lệ hoặc đã hết hạn.");
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<FullApiModels.ResetOtpResponse> call, @NonNull Throwable t) {
                            binding.btnForgotSubmit.setEnabled(true);
                            showError("Lỗi kết nối máy chủ.");
                        }
                    });
        } else {
            String newPass = binding.etNewPassword.getText() == null ? "" : binding.etNewPassword.getText().toString().trim();
            if (newPass.length() < 6) {
                showError("Mật khẩu mới tối thiểu 6 ký tự.");
                return;
            }
            binding.btnForgotSubmit.setEnabled(false);
            ApiClient.get(this).resetPassword(new FullApiModels.ResetPasswordRequest(resetToken, newPass))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                               @NonNull Response<BookingModels.BasicResponse> response) {
                            binding.btnForgotSubmit.setEnabled(true);
                            if (response.isSuccessful()) {
                                Toast.makeText(ForgotPasswordActivity.this, "Đặt lại mật khẩu thành công!", Toast.LENGTH_LONG).show();
                                finish();
                            } else {
                                showError("Không thể đặt lại mật khẩu.");
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                            binding.btnForgotSubmit.setEnabled(true);
                            showError("Lỗi kết nối máy chủ.");
                        }
                    });
        }
    }

    private void showError(String msg) {
        binding.tvForgotError.setText(msg);
        binding.tvForgotError.setVisibility(View.VISIBLE);
    }
}
