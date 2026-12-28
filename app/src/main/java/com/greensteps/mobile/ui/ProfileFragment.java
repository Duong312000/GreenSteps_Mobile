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
    private AuthModels.UserDto currentProfile;
    private final androidx.activity.result.ActivityResultLauncher<String> avatarPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(),
                    uri -> { if (uri != null && isAdded()) chooseAvatar(uri); });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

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
        binding.btnProviderWorkspace.setVisibility(renderedMember&&"provider".equals(sessionManager.getRole())?View.VISIBLE:View.GONE);
        binding.btnProviderWorkspace.setOnClickListener(v -> startActivity(new Intent(requireContext(),ProviderDashboardActivity.class)));

        if (!renderedMember) {
            binding.tvProfileName.setText("Khách tham quan");
            binding.tvProfileEmail.setText("Chưa đăng nhập");
            binding.btnEditProfile.setVisibility(View.GONE);
            binding.btnAuthOrLogout.setVisibility(View.GONE);
            binding.loginNow.setVisibility(View.VISIBLE);
            binding.rowMyBookings.setVisibility(View.GONE);
            binding.rowWallet.setVisibility(View.GONE);
            binding.rowVouchers.setVisibility(View.GONE);
            ((android.widget.LinearLayout)binding.rowWallet.getParent()).setWeightSum(1f);
            var favoriteContent = (android.widget.LinearLayout)binding.rowFavorites.getChildAt(0);
            favoriteContent.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            favoriteContent.setGravity(android.view.Gravity.CENTER_VERTICAL);
            var label = (android.widget.TextView)favoriteContent.getChildAt(1);
            var labelParams = (android.widget.LinearLayout.LayoutParams)label.getLayoutParams();
            labelParams.width = 0; labelParams.weight = 1f; labelParams.topMargin = 0;
            labelParams.setMarginStart(Math.round(12 * getResources().getDisplayMetrics().density));
            label.setLayoutParams(labelParams);
            label.setText("Yêu thích");
            label.setTextSize(15);
            ((android.widget.TextView)favoriteContent.getChildAt(2)).setText("Lưu trên máy");
            binding.rowSecurity.setVisibility(View.GONE);
            binding.weeklyChallenge.setVisibility(View.GONE);
            binding.loginNow.setOnClickListener(v -> startActivity(new Intent(requireContext(), AuthActivity.class)));
        } else {
            binding.tvProfileName.setText(sessionManager.getUserName());
            binding.tvProfileEmail.setText(sessionManager.getUserEmail());
            binding.btnEditProfile.setVisibility(View.VISIBLE);
            binding.btnEditProfile.setOnClickListener(v -> openEditProfileDialog());
            binding.profileAvatar.setOnClickListener(v -> {
                if (currentProfile == null) {
                    Toast.makeText(requireContext(), "Đang tải hồ sơ. Vui lòng thử lại.", Toast.LENGTH_SHORT).show();
                    refreshProfile();
                    return;
                }
                avatarPicker.launch("image/*");
            });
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

        binding.rowMyBookings.setOnClickListener(v -> startActivity(new Intent(requireContext(), "provider".equals(sessionManager.getRole())?ProviderDashboardActivity.class:MyBookingsActivity.class)));
        binding.rowWallet.setOnClickListener(v -> requireLoginOrOpen(WalletActivity.class));
        binding.rowFavorites.setOnClickListener(v -> startActivity(new Intent(requireContext(), FavoritesActivity.class)));
        binding.rowVouchers.setOnClickListener(v -> requireLoginOrOpen(VouchersActivity.class));
        android.content.SharedPreferences display = requireContext().getSharedPreferences("display", android.content.Context.MODE_PRIVATE);
        EnvironmentVisuals.initializeChoice(requireContext());
        refreshLandscapeLabel();
        binding.landscapeChoice.setOnClickListener(v -> chooseLandscape());
        binding.ambientSwitch.setChecked(display.getBoolean("ambient", true));
        binding.balancedEffectsSwitch.setChecked("balanced".equals(display.getString("effect_quality","full")));
        binding.balancedEffectsSwitch.setEnabled(binding.ambientSwitch.isChecked());
        binding.balancedEffectsSwitch.setOnCheckedChangeListener((control, enabled) ->
                display.edit().putString("effect_quality",enabled?"balanced":"full").apply());
        binding.ambientSwitch.setOnCheckedChangeListener((control, enabled) -> {
            display.edit().putBoolean("ambient", enabled).apply();
            binding.balancedEffectsSwitch.setEnabled(enabled);

        });
        binding.btnTravelPreferences.setOnClickListener(v -> showTravelPreferences());
        binding.rowTrips.setOnClickListener(v -> startActivity(new Intent(requireContext(),TripHubActivity.class)));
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
        refreshLandscapeLabel();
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
        boolean showIdeas = list.isEmpty() && !sessionManager.isLoggedIn();
        binding.guestIdeas.setVisibility(showIdeas ? View.VISIBLE : View.GONE);
        if (!sessionManager.isLoggedIn()) {
            com.bumptech.glide.Glide.with(this).load(R.drawable.gs_dalat).centerCrop().into(binding.guestPhoto0);
            com.bumptech.glide.Glide.with(this).load(R.drawable.gs_hoian).centerCrop().into(binding.guestPhoto1);
            binding.guestCity0.setOnClickListener(v -> startActivity(new Intent(host, GlobalSearchActivity.class).putExtra("query","Đà Lạt")));
            binding.guestCity1.setOnClickListener(v -> startActivity(new Intent(host, GlobalSearchActivity.class).putExtra("query","Hội An")));
        }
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
            if (!sessionManager.isLoggedIn()) binding.guestIdeas.setVisibility(View.VISIBLE);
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
                    stamp.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),R.color.gs_text_primary));
                    stamp.setTextSize(14);
                    stamp.setRotation(0f);
                    stamp.setMaxLines(3);
                    stamp.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    stamp.setGravity(android.view.Gravity.CENTER);
                    stamp.setPadding((int)(10*scale),(int)(8*scale),(int)(10*scale),(int)(8*scale));
                    android.widget.LinearLayout.LayoutParams size = new android.widget.LinearLayout.LayoutParams((int)(154*scale),(int)(72*scale));
                    size.setMarginEnd((int)(10*scale));
                    stamp.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(),BookingDetailActivity.class)
                            .putExtra("bookingId", trip.id)));
                    screen.stamps.addView(stamp,size);
                }
                boolean arriving = screen.passport.getVisibility() != View.VISIBLE;
                screen.passport.setVisibility(View.VISIBLE);
                if (arriving) Motion.rise(screen.passport);
                screen.passportCount.setText(ids.isEmpty() ? "Dấu hành trình đầu tiên" : getString(R.string.passport_count,ids.size()));
                screen.passportHint.setText(ids.isEmpty() ? "Hoàn thành một tour để nhận dấu." : "Xem lại những chuyến đi đã hoàn thành.");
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
        AuthModels.UserDto original = currentProfile;
        if (original == null) {
            Toast.makeText(requireContext(), "Cần tải hồ sơ trước khi chỉnh sửa.", Toast.LENGTH_SHORT).show();
            refreshProfile();
            return;
        }
        sb.etEditName.setText(original.fullname);
        sb.etEditPhone.setText(original.phone);
        sb.etEditAddress.setText(original.address);
        String[] dob = { original.dob == null ? "" : original.dob.substring(0, Math.min(10, original.dob.length())) };
        String[] gender = { original.gender };
        sb.btnEditDob.setText(dob[0].isEmpty() ? "Chọn ngày sinh" : "Ngày sinh: " + dob[0]);
        sb.btnEditGender.setText("Giới tính: " + FormatUtils.safeText(gender[0], "Chưa chọn"));
        sb.btnEditDob.setOnClickListener(v -> {
            java.util.Calendar now = java.util.Calendar.getInstance();
            try { String[] date = dob[0].split("-"); now.set(Integer.parseInt(date[0]), Integer.parseInt(date[1])-1, Integer.parseInt(date[2])); } catch (Exception ignored) {}
            android.app.DatePickerDialog picker = new android.app.DatePickerDialog(requireContext(), (dp,y,m,d) -> {
                dob[0] = String.format(java.util.Locale.US,"%04d-%02d-%02d",y,m+1,d);
                sb.btnEditDob.setText("Ngày sinh: " + dob[0]);
            }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        sb.btnEditGender.setOnClickListener(v -> {
            String[] choices = {"Nữ","Nam","Khác"};
            new AlertDialog.Builder(requireContext()).setTitle("Giới tính")
                    .setItems(choices,(d,i)->{gender[0]=choices[i]; sb.btnEditGender.setText("Giới tính: "+choices[i]);}).show();
        });

        sb.btnSaveProfileSheet.setOnClickListener(v -> {
            String name = sb.etEditName.getText() == null ? "" : sb.etEditName.getText().toString().trim();
            String phone = sb.etEditPhone.getText() == null ? "" : sb.etEditPhone.getText().toString().trim();
            if (name.isEmpty()) return;
            sb.btnSaveProfileSheet.setEnabled(false);
            CustomerModels.UpdateProfileRequest request = new CustomerModels.UpdateProfileRequest(name, phone);
            request.dob = dob[0];
            request.gender = gender[0];
            request.address = sb.etEditAddress.getText() == null ? "" : sb.etEditAddress.getText().toString().trim();
            ApiClient.get(requireContext()).updateProfile(request)
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<AuthModels.ProfileResponse> call,
                                               @NonNull Response<AuthModels.ProfileResponse> response) {
                            if (getContext() == null) return;
                            sb.btnSaveProfileSheet.setEnabled(true);
                            if (response.isSuccessful() && response.body() != null && response.body().success) {
                                sheet.dismiss();
                                currentProfile = response.body().user;
                                refreshProfile();
                                sessionManager.saveSession(sessionManager.getToken(),
                                        sessionManager.getUserId(), name, sessionManager.getUserEmail());
                                if (binding != null) binding.tvProfileName.setText(name);
                                Toast.makeText(requireContext(), "Đã cập nhật hồ sơ!", Toast.LENGTH_SHORT).show();
                            } else Toast.makeText(requireContext(), "Không lưu được hồ sơ.", Toast.LENGTH_SHORT).show();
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
        final String requestedUser=sessionManager.getUserId(), requestedToken=sessionManager.getToken();
        ApiClient.get(requireContext()).getProfile().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<AuthModels.ProfileResponse> call,
                                   @NonNull Response<AuthModels.ProfileResponse> response) {
                if (binding == null || !sessionManager.isLoggedIn() || !java.util.Objects.equals(requestedUser,sessionManager.getUserId()) || !java.util.Objects.equals(requestedToken,sessionManager.getToken()) || !response.isSuccessful() || response.body() == null || response.body().user == null) return;
                AuthModels.UserDto u = response.body().user;
                if(u.id!=null&&!java.util.Objects.equals(u.id,requestedUser))return;
                currentProfile = u;
                if (u.avatarUrl != null && !u.avatarUrl.trim().isEmpty()) {
                    binding.profileAvatar.setPadding(0,0,0,0);
                    com.bumptech.glide.Glide.with(ProfileFragment.this)
                        .load(com.greensteps.mobile.config.AppConfig.resolveImageUrl(u.avatarUrl))
                        .circleCrop().placeholder(R.drawable.ic_nav_profile).into(binding.profileAvatar);
                }
                String name = u.fullname != null && !u.fullname.isEmpty() ? u.fullname : sessionManager.getUserName();
                String email = u.email != null ? u.email : sessionManager.getUserEmail();
                sessionManager.saveSession(sessionManager.getToken(), u.id != null ? u.id : sessionManager.getUserId(), name, email);
                sessionManager.setRole(u.role);
                binding.btnProviderWorkspace.setVisibility("provider".equals(u.role)?View.VISIBLE:View.GONE);

                binding.tvProfileName.setText(name);
                binding.tvProfileEmail.setText(email);
            }

            @Override
            public void onFailure(@NonNull Call<AuthModels.ProfileResponse> call, @NonNull Throwable t) { if (binding != null) binding.tvProfileEmail.setText("Đang dùng hồ sơ đã lưu"); }
        });
    }

    private void refreshLandscapeLabel(){
        if(binding==null||!isAdded())return;
        binding.landscapeLabel.setText(EnvironmentVisuals.autoEnabled(requireContext())?"T\u1ef1 \u0111\u1ed9ng":EnvironmentVisuals.last(requireContext()).label);
    }
    private void chooseLandscape(){ThemePreviewPicker.show(requireContext(),this::refreshLandscapeLabel);}
    private void showTravelPreferences() {
        String uid = sessionManager.isLoggedIn() ? sessionManager.getUserId() : "guest";
        android.content.SharedPreferences prefs = requireContext().getSharedPreferences("travel_preferences_"+uid, android.content.Context.MODE_PRIVATE);
        String[] labels = {"Phong cách", "Ngân sách", "Bạn đồng hành", "Nơi lưu trú", "Nhịp độ", "Yêu cầu riêng"};
        String[] keys = {"travelStyle","budget","companion","accommodation","pace","mustHave"};
        String[][] options = {
            {"Trekking","Camping","Du lịch thiên nhiên","Food tour","Nghỉ dưỡng","Khám phá văn hóa"},
            {"Dưới 3 triệu","3 - 5 triệu","5 - 10 triệu","Trên 10 triệu"},
            {"Đi một mình","Đi cùng bạn bè","Đi cùng gia đình","Đi cùng người yêu","Đi theo nhóm công ty"},
            {"Homestay","Campsite","Resort xanh","Khách sạn trung tâm","Pet-friendly","Gần tuyến trekking"},
            {"Chậm rãi","Vừa phải","Nhiều hoạt động","Linh hoạt theo thời tiết"}
        };
        String[] rows = new String[labels.length];
        for (int i=0;i<labels.length;i++) {
            String value=prefs.getString(keys[i],"");
            rows[i]=labels[i]+": "+(value.isEmpty()?"Chưa chọn":value.replace("|",", "));
        }
        new AlertDialog.Builder(requireContext()).setTitle("Sở thích du lịch")
            .setItems(rows,(dialog,index)->{
                if (index==5) {
                    EditText input = new EditText(requireContext());
                    input.setHint("Ví dụ: ăn chay, tránh say xe");
                    input.setText(prefs.getString(keys[index],""));
                    new AlertDialog.Builder(requireContext()).setTitle(labels[index]).setView(input)
                        .setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{
                            prefs.edit().putString(keys[index],input.getText().toString().trim()).apply(); showTravelPreferences();
                        }).show(); return;
                }
                String[] choices = options[index];
                if (index==0 || index==3) {
                    boolean[] checked=new boolean[choices.length];
                    java.util.List<String> old=java.util.Arrays.asList(prefs.getString(keys[index],"").split("\\|"));
                    for(int i=0;i<choices.length;i++) checked[i]=old.contains(choices[i]);
                    new AlertDialog.Builder(requireContext()).setTitle(labels[index])
                        .setMultiChoiceItems(choices, checked, (d,i,on)->checked[i]=on)
                        .setPositiveButton("Lưu",(d,w)->{
                            java.util.List<String> selected=new java.util.ArrayList<>();
                            for(int i=0;i<choices.length;i++) if(checked[i]) selected.add(choices[i]);
                            prefs.edit().putString(keys[index],String.join("|",selected)).apply(); showTravelPreferences();
                        }).setNegativeButton("Hủy",null).show();
                } else {
                    new AlertDialog.Builder(requireContext()).setTitle(labels[index]).setItems(choices,(d,i)->{
                        prefs.edit().putString(keys[index],choices[i]).apply(); showTravelPreferences();
                    }).setNegativeButton("Hủy",null).show();
                }
            }).setPositiveButton("Xong",null).setNeutralButton("Lưu trên máy",null).show();
    }

    private void chooseAvatar(android.net.Uri uri) {
        // Preview a small square crop; upload only after the member explicitly taps Save.
        try {
            android.graphics.Bitmap bitmap;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                bitmap = android.graphics.ImageDecoder.decodeBitmap(
                    android.graphics.ImageDecoder.createSource(requireContext().getContentResolver(), uri),
                    (decoder, info, source) -> {
                        int max = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                        if (max > 1024) decoder.setTargetSampleSize(Math.max(1,max/1024));
                        decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
            } else {
                try (java.io.InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                    android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeStream(in,null,options);
                    options.inSampleSize = Math.max(1,Math.max(options.outWidth,options.outHeight)/1024);
                    options.inJustDecodeBounds = false;
                    try (java.io.InputStream data = requireContext().getContentResolver().openInputStream(uri)) {
                        bitmap = android.graphics.BitmapFactory.decodeStream(data,null,options);
                    }
                }
            }
            if (bitmap == null) throw new IllegalArgumentException("Invalid image");
            android.graphics.Bitmap square = android.media.ThumbnailUtils.extractThumbnail(bitmap,250,250);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            square.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out);
            android.widget.ImageView preview = new android.widget.ImageView(requireContext());
            preview.setImageBitmap(square); preview.setAdjustViewBounds(true);
            new AlertDialog.Builder(requireContext()).setTitle("Đổi ảnh đại diện").setView(preview)
                .setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->uploadAvatar(
                    "data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP))).show();
        } catch(Exception e) { Toast.makeText(requireContext(),"Không đọc được ảnh.",Toast.LENGTH_SHORT).show(); }
    }

    private void uploadAvatar(String encoded) {
        AuthModels.UserDto existing = currentProfile;
        if (existing == null || !sessionManager.isLoggedIn()) return;
        ApiClient.get(requireContext()).uploadBase64(new com.greensteps.mobile.data.model.FullApiModels.UploadBase64Request(encoded,"avatar"))
            .enqueue(new Callback<>() {
                @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.UploadBase64Response> c,
                    @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.UploadBase64Response> r) {
                    if (!isAdded() || !sessionManager.isLoggedIn() || !java.util.Objects.equals(existing.id,sessionManager.getUserId())) return;
                    if (!r.isSuccessful() || r.body()==null || !r.body().success || r.body().url==null) { avatarError(); return; }
                    CustomerModels.UpdateProfileRequest request = new CustomerModels.UpdateProfileRequest(existing.fullname,existing.phone);
                    request.dob=existing.dob;
                    request.gender=existing.gender;
                    request.address=existing.address;
                    request.avatarUrl=r.body().url;
                    ApiClient.get(requireContext()).updateProfile(request).enqueue(new Callback<>() {
                        @Override public void onResponse(@NonNull Call<AuthModels.ProfileResponse> c, @NonNull Response<AuthModels.ProfileResponse> response) {
                            if (!isAdded()) return;
                            if (response.isSuccessful() && response.body()!=null && response.body().success) refreshProfile();
                            else avatarError();
                        }
                        @Override public void onFailure(@NonNull Call<AuthModels.ProfileResponse> c,@NonNull Throwable t){ avatarError(); }
                    });
                }
                @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.UploadBase64Response> c,@NonNull Throwable t){ avatarError(); }
            });
    }

    private void avatarError(){ if(isAdded()) Toast.makeText(requireContext(),"Không lưu được ảnh đại diện.",Toast.LENGTH_SHORT).show(); }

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
