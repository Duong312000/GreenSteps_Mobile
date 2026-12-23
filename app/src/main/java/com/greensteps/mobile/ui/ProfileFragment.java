package com.greensteps.mobile.ui;

import com.greensteps.mobile.R;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.WalletModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.FragmentProfileBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.NetworkMonitorReceiver;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private SessionManager sessionManager;
    private boolean renderedMember;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        com.bumptech.glide.Glide.with(this).load(com.greensteps.mobile.R.drawable.gs_coast)
                .centerCrop().into(binding.profileCover);
        sessionManager = new SessionManager(requireContext());
        com.greensteps.mobile.GreenStepsApplication app = (com.greensteps.mobile.GreenStepsApplication) requireActivity().getApplication();
        int[] modes = {androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO, androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES};
        String[] labels = {"Theo hệ thống", "Sáng", "Tối"};
        int selected = app.themeMode() == modes[1] ? 1 : app.themeMode() == modes[2] ? 2 : 0;
        binding.appearanceLabel.setText(labels[selected]);
        binding.appearance.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Giao diện")
                .setSingleChoiceItems(labels, app.themeMode() == modes[1] ? 1 : app.themeMode() == modes[2] ? 2 : 0, (dialog, index) -> {
                    dialog.dismiss();
                    binding.appearanceLabel.setText(labels[index]);
                    app.setThemeMode(modes[index]);
                }).show());

        renderedMember = sessionManager.isLoggedIn();
        if (!renderedMember) {
            binding.tvProfileName.setText("Khách tham quan");
            binding.tvProfileEmail.setText("Chưa đăng nhập");
            binding.btnEditProfile.setVisibility(View.GONE);
            binding.btnAuthOrLogout.setVisibility(View.GONE);
            binding.loginNow.setVisibility(View.VISIBLE);
            binding.rowMyBookings.setVisibility(View.GONE);
            ((View) binding.rowWallet.getParent()).setVisibility(View.GONE);
            binding.rowSecurity.setVisibility(View.GONE);
            binding.weeklyChallenge.setVisibility(View.GONE);
            binding.loginNow.setOnClickListener(v -> startActivity(new Intent(requireContext(), AuthActivity.class)));
        } else {
            binding.tvProfileName.setText(sessionManager.getUserName());
            binding.tvProfileEmail.setText(sessionManager.getUserEmail());
            binding.btnEditProfile.setVisibility(View.VISIBLE);
            binding.btnEditProfile.setOnClickListener(v -> openEditProfileDialog());
            binding.btnAuthOrLogout.setText("Đăng xuất");
            binding.btnAuthOrLogout.setOnClickListener(v -> {
                ApiClient.get(requireContext()).logout().enqueue(new Callback<>() {
                    @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> c, @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> r) {}
                    @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> c, @NonNull Throwable t) {}
                });
                sessionManager.clearSession();
                Intent i = new Intent(requireContext(), AuthActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                requireActivity().finish();
            });
            refreshProfile();
        }

        binding.rowMyBookings.setOnClickListener(v -> startActivity(new Intent(requireContext(), MyBookingsActivity.class)));
        binding.rowWallet.setOnClickListener(v -> requireLoginOrOpen(WalletActivity.class));
        binding.rowFavorites.setOnClickListener(v -> requireLoginOrOpen(FavoritesActivity.class));
        binding.rowVouchers.setOnClickListener(v -> requireLoginOrOpen(VouchersActivity.class));
        binding.rowLookup.setOnClickListener(v -> startActivity(new Intent(requireContext(), BookingLookupActivity.class)));
        binding.rowSecurity.setOnClickListener(v -> requireLoginOrOpen(AccountSecurityActivity.class));
        binding.rowHelpCenter.setOnClickListener(v -> startActivity(new Intent(requireContext(), HelpCenterActivity.class)));

        String pendingId = sessionManager.getPendingBookingId();
        if (pendingId != null && !pendingId.isEmpty()) {
            binding.btnResumePending.setVisibility(View.VISIBLE);
            binding.btnResumePending.setOnClickListener(v -> {
                Intent i = new Intent(requireContext(), SepayPaymentActivity.class);
                i.putExtra("bookingId", pendingId);
                i.putExtra("capability", sessionManager.getPendingCapability());
                startActivity(i);
            });
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (!(requireActivity() instanceof MainActivity)) return;
        if (renderedMember != sessionManager.isLoggedIn()) {
            renderedMember = sessionManager.isLoggedIn();
            requireActivity().recreate();
            return;
        }
        MainActivity host = (MainActivity) requireActivity();
        binding.weeklyChallenge.setOnClickListener(v -> host.showChallenge());
        if (sessionManager.isLoggedIn()) { loadWalletBalance(); refreshChallenge(); refreshPassport(); }
        java.util.List<com.greensteps.mobile.data.model.CatalogItem> list = host.recentItems();
        binding.recentSection.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
        if (list.isEmpty()) return;
        CatalogAdapter cards = new CatalogAdapter((item, photo) -> {
            host.remember(item);
            Motion.openDetail(host, item, photo);
        });
        binding.recentGrid.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(host, 2));
        binding.recentGrid.setAdapter(cards);
        cards.refreshFavorites(requireContext());
        cards.submitList(list);
        binding.clearRecent.setOnClickListener(v -> {
            host.clearRecent();
            cards.submitList(null);
            binding.recentSection.setVisibility(View.GONE);
        });
    }

    private int passportVersion;
    private void refreshPassport() {
        int version = ++passportVersion;
        FragmentProfileBinding screen = binding;
        ApiClient.get(requireContext()).getBookings().enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<java.util.List<com.greensteps.mobile.data.model.BookingModels.BookingItem>> c,
                    @NonNull Response<java.util.List<com.greensteps.mobile.data.model.BookingModels.BookingItem>> r) {
                if (binding != screen || version != passportVersion || !sessionManager.isLoggedIn()) return;
                if (!r.isSuccessful() || r.body() == null) { screen.passport.setVisibility(View.GONE); return; }
                screen.stamps.removeAllViews();
                java.util.Set<String> ids = new java.util.LinkedHashSet<>();
                float scale = getResources().getDisplayMetrics().density;
                for (var trip : r.body()) {
                    if (trip == null || trip.id == null || !trip.completedTour() || !ids.add(trip.id)) continue;
                    android.widget.TextView stamp = new android.widget.TextView(requireContext());
                    stamp.setBackgroundResource(R.drawable.gs_stamp);
                    stamp.setText(trip.getDisplayTitle());
                    stamp.setTextColor(android.graphics.Color.WHITE);
                    stamp.setTextSize(14);
                    stamp.setRotation(screen.stamps.getChildCount() % 2 == 0 ? -3f : 3f);
                    stamp.setMaxLines(3);
                    stamp.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    stamp.setGravity(android.view.Gravity.CENTER);
                    stamp.setPadding((int)(10*scale),(int)(8*scale),(int)(10*scale),(int)(8*scale));
                    android.widget.LinearLayout.LayoutParams size = new android.widget.LinearLayout.LayoutParams((int)(154*scale),(int)(92*scale));
                    size.setMarginEnd((int)(10*scale));
                    stamp.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(),BookingDetailActivity.class)
                            .putExtra("bookingId", trip.id)));
                    screen.stamps.addView(stamp,size);
                }
                boolean arriving = screen.passport.getVisibility() != View.VISIBLE;
                screen.passport.setVisibility(View.VISIBLE);
                if (arriving) Motion.rise(screen.passport);
                screen.passportCount.setText(ids.isEmpty() ? getString(R.string.passport_empty) : getString(R.string.passport_count,ids.size()));
                screen.stampScroll.setVisibility(ids.isEmpty() ? View.GONE : View.VISIBLE);
                screen.passport.setOnClickListener(v -> screen.rowMyBookings.performClick());
            }

            @Override public void onFailure(@NonNull Call<java.util.List<com.greensteps.mobile.data.model.BookingModels.BookingItem>> c,
                    @NonNull Throwable t) {
                if (binding == screen && version == passportVersion) screen.passport.setVisibility(View.GONE);
            }
        });
    }

    private void refreshChallenge() {
        FragmentProfileBinding current = binding;
        ApiClient.get(requireContext()).getCurrentChallenge().enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.ChallengeResponse> call,
                    @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.ChallengeResponse> response) {
                if (binding != current || !response.isSuccessful() || response.body() == null) return;
                com.greensteps.mobile.data.model.FullApiModels.ChallengeResponse task = response.body();
                current.challengeStatus.setText(task.joined ? "Thành tích tuần này" : "Thử thách tuần này");
                String title = task.title == null ? "" : task.title;
                String reward = task.reward();
                current.challengeSummary.setText(title + (reward.isEmpty() ? "" : "\n"
                        + (task.joined ? "Đã nhận " : "Phần thưởng: ") + reward) + "\nXem bảng xếp hạng →");
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.ChallengeResponse> call,
                    @NonNull Throwable error) { /* Keep the link to the challenge page available. */ }
        });
    }

    private void requireLoginOrOpen(Class<?> cls) {
        if (!sessionManager.isLoggedIn()) {
            startActivity(new Intent(requireContext(), AuthActivity.class));
            return;
        }
        startActivity(new Intent(requireContext(), cls));
    }

    private void openEditProfileDialog() {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        com.greensteps.mobile.databinding.BottomSheetEditProfileBinding sb =
                com.greensteps.mobile.databinding.BottomSheetEditProfileBinding.inflate(getLayoutInflater());
        sheet.setContentView(sb.getRoot());
        sb.etEditName.setText(sessionManager.getUserName());

        sb.btnSaveProfileSheet.setOnClickListener(v -> {
            String name = sb.etEditName.getText() == null ? "" : sb.etEditName.getText().toString().trim();
            String phone = sb.etEditPhone.getText() == null ? "" : sb.etEditPhone.getText().toString().trim();
            if (name.isEmpty()) return;
            sb.btnSaveProfileSheet.setEnabled(false);
            ApiClient.get(requireContext()).updateProfile(new CustomerModels.UpdateProfileRequest(name, phone))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<AuthModels.ProfileResponse> call,
                                               @NonNull Response<AuthModels.ProfileResponse> response) {
                            sheet.dismiss();
                            if (getContext() == null) return;
                            if (response.isSuccessful()) {
                                sessionManager.saveSession(sessionManager.getToken(),
                                        sessionManager.getUserId(), name, sessionManager.getUserEmail());
                                if (binding != null) binding.tvProfileName.setText(name);
                                Toast.makeText(requireContext(), "Đã cập nhật hồ sơ!", Toast.LENGTH_SHORT).show();
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<AuthModels.ProfileResponse> call, @NonNull Throwable t) {
                            sb.btnSaveProfileSheet.setEnabled(true);
                        }
                    });
        });
        sheet.show();
    }

    private void refreshProfile() {
        if (!NetworkMonitorReceiver.isConnected(requireContext())) return;
        ApiClient.get(requireContext()).getProfile().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<AuthModels.ProfileResponse> call,
                                   @NonNull Response<AuthModels.ProfileResponse> response) {
                if (binding == null || !response.isSuccessful() || response.body() == null || response.body().user == null) return;
                AuthModels.UserDto u = response.body().user;
                String name = u.fullname != null && !u.fullname.isEmpty() ? u.fullname : sessionManager.getUserName();
                String email = u.email != null ? u.email : sessionManager.getUserEmail();
                sessionManager.saveSession(sessionManager.getToken(), u.id != null ? u.id : sessionManager.getUserId(), name, email);
                binding.tvProfileName.setText(name);
                binding.tvProfileEmail.setText(email);
            }

            @Override
            public void onFailure(@NonNull Call<AuthModels.ProfileResponse> call, @NonNull Throwable t) { if (binding != null) binding.tvProfileEmail.setText("Đang dùng hồ sơ đã lưu"); }
        });
    }

    private boolean balanceHidden() {
        return requireContext().getSharedPreferences("display", android.content.Context.MODE_PRIVATE)
                .getBoolean("balanceHidden", false);
    }

    private void loadWalletBalance() {
        if (balanceHidden()) { binding.tvWalletBalance.setText("•••••• ₫"); return; }
        if (!NetworkMonitorReceiver.isConnected(requireContext())) { binding.tvWalletBalance.setText("Ngoại tuyến"); return; }
        ApiClient.get(requireContext()).getWalletOverview().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<WalletModels.WalletOverviewResponse> call,
                                   @NonNull Response<WalletModels.WalletOverviewResponse> response) {
                if (binding == null) return;
                if (response.isSuccessful() && response.body() != null) {
                    WalletModels.WalletOverviewResponse res = response.body();
                    Double bal = res.wallet != null && res.wallet.balance != null
                            ? res.wallet.balance
                            : res.balance;
                    if (res.wallet != null && res.wallet.availableBalance != null) bal = res.wallet.availableBalance;
                    binding.tvWalletBalance.setText(balanceHidden() ? "•••••• ₫" : bal == null ? "Xem ví" : FormatUtils.money(bal));
                } else binding.tvWalletBalance.setText("Xem ví");
            }

            @Override
            public void onFailure(@NonNull Call<WalletModels.WalletOverviewResponse> call, @NonNull Throwable t) { if (binding != null) binding.tvWalletBalance.setText("Xem ví"); }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
