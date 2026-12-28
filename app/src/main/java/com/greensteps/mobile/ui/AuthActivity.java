package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.gson.Gson;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityAuthBinding;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthActivity extends AppCompatActivity {

    private enum Mode { LOGIN, REGISTER, OTP }

    private ActivityAuthBinding binding;
    private SessionManager sessionManager;
    private Mode currentMode = Mode.LOGIN;
    private String pendingEmail = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAuthBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        EnvironmentTheme current=EnvironmentVisuals.last(this);
        binding.authCover.showTheme(current);
        binding.btnAuthSubmit.setBackgroundTintList(android.content.res.ColorStateList.valueOf(EnvironmentVisuals.profile(current).accent()));
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(),binding.getRoot())
                .setAppearanceLightStatusBars(false);
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(),binding.getRoot())
                .setAppearanceLightNavigationBars(false);
        binding.authAura.play();
        if (Motion.ambientAllowed(binding.getRoot())) {
            binding.authBrand.setAlpha(.30f);
            binding.authBrand.setTranslationY(20f * getResources().getDisplayMetrics().density);
            binding.authBrand.animate().alpha(1f).translationY(0).setDuration(780)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        }
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        sessionManager = new SessionManager(this);

        binding.tvToggleMode.setOnClickListener(v -> {
            if (currentMode == Mode.LOGIN) {
                switchMode(Mode.REGISTER);
            } else {
                switchMode(Mode.LOGIN);
            }
        });

        binding.btnBrowseGuest.setOnClickListener(v -> {
            if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class));
            finish();
        });

        binding.tvForgotPass.setOnClickListener(v -> startActivity(new Intent(this, ForgotPasswordActivity.class)));
        binding.btnLookupGuest.setVisibility(android.view.View.GONE);
        if (getIntent().getBooleanExtra("lookupAfterLogin", false)) binding.tvAuthSubtitle.setText("Đăng nhập để tra cứu đơn của bạn.");
        binding.tvResendOtp.setOnClickListener(v -> resendOtp());

        binding.btnAuthSubmit.setOnClickListener(v -> handleSubmit());
        View.OnFocusChangeListener focus = (v,hasFocus) -> {
            boolean typing=binding.etIdentifier.hasFocus() || binding.etPassword.hasFocus()
                    || binding.etFullname.hasFocus() || binding.etOtp.hasFocus();
            binding.authCover.setActive(!typing);
        };
        binding.etIdentifier.setOnFocusChangeListener(focus);
        binding.etPassword.setOnFocusChangeListener(focus);
        binding.etFullname.setOnFocusChangeListener(focus);
        binding.etOtp.setOnFocusChangeListener(focus);
        binding.getRoot().setFocusableInTouchMode(true);
        binding.getRoot().requestFocus();
    }

    private void resendOtp() {
        if (pendingEmail.isEmpty()) return;
        ApiClient.get(this).resendRegisterOtp(new com.greensteps.mobile.data.model.FullApiModels.EmailRequest(pendingEmail))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call,
                                           @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> response) {
                        android.widget.Toast.makeText(AuthActivity.this,
                                response.isSuccessful() ? "Đã gửi lại mã OTP." : "Vui lòng đợi giây lát trước khi gửi lại.",
                                android.widget.Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call, @NonNull Throwable t) { showError("Không gửi được mã. Kiểm tra mạng rồi thử lại."); }
                });
    }

    private void switchMode(Mode mode) {
        currentMode = mode;
        Motion.rise(binding.tvAuthTitle);
        Motion.rise(binding.tvAuthSubtitle);
        binding.tvAuthError.setVisibility(View.GONE);
        if (mode == Mode.LOGIN) {
            binding.tvAuthTitle.setText("Đăng nhập");
            binding.tilFullname.setVisibility(View.GONE);
            binding.tilEmail.setVisibility(View.VISIBLE);
            binding.tilPassword.setVisibility(View.VISIBLE);
            binding.tilOtp.setVisibility(View.GONE);
            binding.btnAuthSubmit.setText("Đăng nhập");
            binding.tvToggleMode.setText("Chưa có tài khoản? Đăng ký ngay");
        } else if (mode == Mode.REGISTER) {
            binding.tvAuthTitle.setText("Tạo tài khoản GreenSteps");
            binding.tilFullname.setVisibility(View.VISIBLE);
            binding.tilEmail.setVisibility(View.VISIBLE);
            binding.tilPassword.setVisibility(View.VISIBLE);
            binding.tilOtp.setVisibility(View.GONE);
            binding.btnAuthSubmit.setText("Đăng ký");
            binding.tvToggleMode.setText("Đã có tài khoản? Đăng nhập");
        } else {
            binding.tvAuthTitle.setText("Xác thực OTP");
            binding.tilFullname.setVisibility(View.GONE);
            binding.tilEmail.setVisibility(View.GONE);
            binding.tilPassword.setVisibility(View.GONE);
            binding.tilOtp.setVisibility(View.VISIBLE);
            binding.tvResendOtp.setVisibility(View.VISIBLE);
            binding.btnAuthSubmit.setText("Xác nhận OTP");
            binding.tvToggleMode.setText("Quay lại đăng nhập");
        }
    }

    private void handleSubmit() {
        binding.tvAuthError.setVisibility(View.GONE);
        if (!com.greensteps.mobile.util.NetworkMonitorReceiver.isConnected(this)) {
            showError("Không có kết nối mạng. Vui lòng bật 4G hoặc Wi-Fi.");
            return;
        }
        if (currentMode == Mode.LOGIN) {
            String identifier = textOf(binding.etIdentifier);
            String password = textOf(binding.etPassword);
            if (identifier.isEmpty() || password.isEmpty()) {
                showError("Vui lòng nhập đầy đủ email/tên đăng nhập và mật khẩu.");
                return;
            }
            setLoading(true);
            ApiClient.get(this).login(new AuthModels.LoginRequest(identifier, password))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<AuthModels.AuthResponse> call,
                                               @NonNull Response<AuthModels.AuthResponse> response) {
                            setLoading(false);
                            if (response.isSuccessful() && response.body() != null && response.body().success) {
                                AuthModels.AuthResponse res = response.body();
                                if (res.verificationRequired) {
                                    pendingEmail = res.email != null ? res.email : identifier;
                                    switchMode(Mode.OTP);
                                    return;
                                }
                                saveAndProceed(res);
                            } else {
                                showError(extractError(response, "Đăng nhập thất bại."));
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<AuthModels.AuthResponse> call, @NonNull Throwable t) {
                            setLoading(false);
                            showError("Không thể kết nối máy chủ. Kiểm tra mạng và thử lại.");
                        }
                    });
        } else if (currentMode == Mode.REGISTER) {
            String fullname = textOf(binding.etFullname);
            String email = textOf(binding.etIdentifier);
            String password = textOf(binding.etPassword);
            if (fullname.isEmpty() || email.isEmpty() || password.length() < 6) {
                showError("Vui lòng nhập họ tên, email hợp lệ và mật khẩu tối thiểu 6 ký tự.");
                return;
            }
            String username = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            setLoading(true);
            ApiClient.get(this).register(new AuthModels.RegisterRequest(username, email, password, fullname, ""))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<AuthModels.AuthResponse> call,
                                               @NonNull Response<AuthModels.AuthResponse> response) {
                            setLoading(false);
                            if (response.isSuccessful() && response.body() != null && response.body().success) {
                                pendingEmail = email;
                                switchMode(Mode.OTP);
                            } else {
                                showError(extractError(response, "Đăng ký thất bại."));
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<AuthModels.AuthResponse> call, @NonNull Throwable t) {
                            setLoading(false);
                            showError("Lỗi kết nối mạng khi đăng ký.");
                        }
                    });
        } else {
            String otp = textOf(binding.etOtp);
            if (otp.length() != 6) {
                showError("Mã OTP phải gồm đúng 6 chữ số.");
                return;
            }
            setLoading(true);
            ApiClient.get(this).verifyOtp(new AuthModels.VerifyOtpRequest(pendingEmail, otp))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<AuthModels.AuthResponse> call,
                                               @NonNull Response<AuthModels.AuthResponse> response) {
                            setLoading(false);
                            if (response.isSuccessful() && response.body() != null && response.body().success) {
                                saveAndProceed(response.body());
                            } else {
                                showError(extractError(response, "Mã OTP không đúng hoặc đã hết hạn."));
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<AuthModels.AuthResponse> call, @NonNull Throwable t) {
                            setLoading(false);
                            showError("Lỗi kết nối khi xác thực OTP.");
                        }
                    });
        }
    }

    private void saveAndProceed(AuthModels.AuthResponse res) {
        String uid = res.user != null && res.user.id != null ? res.user.id : "";
        String name = res.user != null && res.user.fullname != null ? res.user.fullname : "Khách hàng";
        String email = res.user != null && res.user.email != null ? res.user.email : "";
        sessionManager.saveSession(res.token, uid, name, email);
        sessionManager.setRole(res.user==null?null:res.user.role);
        if("provider".equals(sessionManager.getRole())){
            Intent partner=new Intent(this,ProviderDashboardActivity.class);
            partner.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(partner);
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        setResult(RESULT_OK);
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class));
        if (getIntent().getBooleanExtra("lookupAfterLogin", false)) startActivity(new Intent(this, BookingLookupActivity.class));
        finish();
    }

    private String textOf(com.google.android.material.textfield.TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private void setLoading(boolean loading) {
        binding.pbAuth.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnAuthSubmit.setEnabled(!loading);
    }

    private void showError(String msg) {
        binding.tvAuthError.setText(msg);
        binding.tvAuthError.setVisibility(View.VISIBLE);
    }

    private String extractError(Response<?> response, String fallback) {
        try {
            if (response.errorBody() != null) {
                AuthModels.AuthResponse err = new Gson().fromJson(response.errorBody().string(), AuthModels.AuthResponse.class);
                if (err != null && err.message != null && !err.message.isEmpty()) return err.message;
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}
