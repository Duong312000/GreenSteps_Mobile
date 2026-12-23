package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.greensteps.mobile.data.local.GreenStepsDbHelper;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.FragmentItineraryBinding;
import com.greensteps.mobile.util.NetworkMonitorReceiver;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ItineraryFragment extends Fragment {

    private FragmentItineraryBinding binding;
    private AiChatActivity.Panel chat;
    private ItineraryAdapter adapter;
    private SessionManager sessionManager;
    private GreenStepsDbHelper dbHelper;
    private final Gson gson = new Gson();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentItineraryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        dbHelper = new GreenStepsDbHelper(requireContext());
        adapter = new ItineraryAdapter(new ItineraryAdapter.OnDeleteListener() {
            @Override
            public void onDelete(ItineraryModels.ItineraryItem item) {
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Xóa lịch trình này?")
                        .setMessage(item.title)
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Xóa", (dialog, which) -> deleteItinerary(item)).show();
            }

            @Override
            public void onOpenDetail(ItineraryModels.ItineraryItem item) {
                android.content.Intent i = new android.content.Intent(requireContext(), ScheduleEditorActivity.class);
                i.putExtra("id", item.id);
                i.putExtra("title", item.title);
                startActivity(i);
            }
        });

        binding.rvItineraries.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 2));
        binding.rvItineraries.setAdapter(adapter);

        binding.chat.chatHeader.setVisibility(View.GONE);
        chat = new AiChatActivity.Panel((androidx.appcompat.app.AppCompatActivity) requireActivity(), binding.chat,
                () -> binding.welcome.setVisibility(View.GONE));
        binding.togglePlans.setOnClickListener(v -> {
            boolean plans = binding.plans.getVisibility() != View.VISIBLE;
            binding.plans.setVisibility(plans ? View.VISIBLE : View.GONE);
            binding.chat.getRoot().setVisibility(plans ? View.GONE : View.VISIBLE);
            Motion.rise(plans ? binding.plans : binding.chat.getRoot());
            binding.welcome.setVisibility(plans || chat.hasMessages() ? View.GONE : View.VISIBLE);
            binding.togglePlans.setText(plans ? "Trở về chat" : "Lịch trình đã lưu");
            if (plans) {
                androidx.core.view.WindowCompat.getInsetsController(requireActivity().getWindow(), view)
                        .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
                loadItineraries();
            }
        });
        binding.btnCreateItinerary.setOnClickListener(v -> openCreateDialog());
    }

    @Override public void onResume() {
        super.onResume();
        if (binding.plans.getVisibility() == View.VISIBLE) loadItineraries();
    }

    void suggestDestination(String name) {
        if (chat == null || binding == null) return;
        if (binding.plans.getVisibility() == View.VISIBLE) binding.togglePlans.performClick();
        chat.suggestDestination(name);
    }

    private void openCreateDialog() {
        if (!sessionManager.isLoggedIn()) {
            startActivity(new android.content.Intent(requireContext(), AuthActivity.class));
            return;
        }
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        com.greensteps.mobile.databinding.BottomSheetItineraryBinding sb =
                com.greensteps.mobile.databinding.BottomSheetItineraryBinding.inflate(getLayoutInflater());
        sheet.setContentView(sb.getRoot());

        sb.btnSaveItinSheet.setOnClickListener(v -> {
            String t = sb.etItinTitle.getText() == null ? "" : sb.etItinTitle.getText().toString().trim();
            String dest = sb.etItinDest.getText() == null ? "" : sb.etItinDest.getText().toString().trim();
            String days = sb.etItinDays.getText() == null ? "" : sb.etItinDays.getText().toString().trim();
            if (t.isEmpty()) { sb.etItinTitle.setError("Nhập tên lịch trình."); return; }
            if (dest.isEmpty()) { sb.etItinDest.setError("Nhập điểm đến."); return; }
            java.util.regex.Matcher count = java.util.regex.Pattern.compile("^[1-9][0-9]{0,2}(?=\\D|$)").matcher(days);
            if (!count.find()) { sb.etItinDays.setError("Nhập số ngày, ví dụ 3."); return; }
            days = count.group();
            sb.btnSaveItinSheet.setEnabled(false);
            ApiClient.get(requireContext()).createItinerary(
                    new com.greensteps.mobile.data.model.CustomerModels.CreateItineraryRequest(t, dest, days, ""))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call,
                                               @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> response) {
                            if (response.isSuccessful()) sheet.dismiss();
                            else sb.btnSaveItinSheet.setEnabled(true);
                            if (getContext() != null) {
                                android.widget.Toast.makeText(requireContext(),
                                        response.isSuccessful() ? "Đã tạo lịch trình!" : "Không tạo được lịch trình.", android.widget.Toast.LENGTH_SHORT).show();
                                if (response.isSuccessful()) loadItineraries();
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call, @NonNull Throwable t1) {
                            sb.btnSaveItinSheet.setEnabled(true);
                            sb.etItinTitle.setError("Chưa xác nhận được. Kiểm tra danh sách trước khi tạo lại.");
                        }
                    });
        });
        sheet.show();
    }

    private void deleteItinerary(ItineraryModels.ItineraryItem item) {
        if (item.id == null) return;
        ApiClient.get(requireContext()).deleteItinerary(item.id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call,
                                   @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> response) {
                if (getContext() != null && response.isSuccessful()) {
                    android.widget.Toast.makeText(requireContext(), "Đã xóa lịch trình", android.widget.Toast.LENGTH_SHORT).show();
                    loadItineraries();
                }
            }

            @Override
            public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call, @NonNull Throwable t) { if (binding != null) android.widget.Toast.makeText(requireContext(), "Chưa xóa được. Kiểm tra kết nối.", android.widget.Toast.LENGTH_SHORT).show(); }
        });
    }

    private void loadItineraries() {
        binding.tvItineraryEmpty.setOnClickListener(null);
        binding.tvItineraryEmpty.setText(com.greensteps.mobile.R.string.plan_loading);
        binding.tvItineraryEmpty.setVisibility(View.VISIBLE);
        if (!sessionManager.isLoggedIn() || sessionManager.getUserId().isEmpty()) {
            binding.tvItineraryEmpty.setText("Lưu lại hành trình yêu thích\n\nĐăng nhập để xem lịch trình của bạn →");
            binding.tvItineraryEmpty.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(), AuthActivity.class)));
            binding.tvItineraryEmpty.setVisibility(View.VISIBLE);
            return;
        }
        if (!NetworkMonitorReceiver.isConnected(requireContext())) {
            loadCachedItineraries();
            return;
        }
        ApiClient.get(requireContext()).getUserItineraries(sessionManager.getUserId())
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<List<ItineraryModels.ItineraryItem>> call,
                                           @NonNull Response<List<ItineraryModels.ItineraryItem>> response) {
                        if (binding == null) return;
                        if (response.isSuccessful() && response.body() != null) {
                            List<ItineraryModels.ItineraryItem> list = response.body();
                            dbHelper.putJson(GreenStepsDbHelper.KEY_ITINERARIES + ":" + sessionManager.getUserId(), gson.toJson(list));
                            adapter.submitList(list);
                            binding.tvItineraryEmpty.setText(com.greensteps.mobile.R.string.plan_empty);
                            binding.tvItineraryEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                        } else {
                            loadCachedItineraries();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<List<ItineraryModels.ItineraryItem>> call, @NonNull Throwable t) {
                        if (binding == null) return;
                        loadCachedItineraries();
                    }
                });
    }

    private void loadCachedItineraries() {
        String cached = dbHelper.getJson(GreenStepsDbHelper.KEY_ITINERARIES + ":" + sessionManager.getUserId());
        if (cached != null) {
            Type t = new TypeToken<List<ItineraryModels.ItineraryItem>>() {}.getType();
            List<ItineraryModels.ItineraryItem> list = gson.fromJson(cached, t);
            if (list != null && !list.isEmpty()) {
                adapter.submitList(list);
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),com.greensteps.mobile.R.string.catalog_cached,com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction(com.greensteps.mobile.R.string.action_retry,v -> loadItineraries()).show();
                binding.tvItineraryEmpty.setVisibility(View.GONE);
                return;
            }
        }
        adapter.submitList(new ArrayList<>());
        binding.tvItineraryEmpty.setText(getString(com.greensteps.mobile.R.string.list_issue, "lịch trình"));
        binding.tvItineraryEmpty.setOnClickListener(v -> loadItineraries());
        binding.tvItineraryEmpty.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        chat.dispose();
        chat = null;
        super.onDestroyView();
        binding = null;
    }
}
