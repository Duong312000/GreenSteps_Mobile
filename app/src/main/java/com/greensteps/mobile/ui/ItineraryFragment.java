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
                EnvironmentVisuals.activateContext(requireContext(),EnvironmentVisuals.itineraryContext(item.title,item.destination));
                android.content.Intent i = new android.content.Intent(requireContext(), ScheduleEditorActivity.class);
                i.putExtra("id", item.id);
                i.putExtra("title", item.title);
                if (item.localOnly) {
                    i.putExtra("local_draft",true);
                    i.putExtra("source_tour_id",new com.greensteps.mobile.data.local.LocalTourDraftStore(requireContext()).sourceTourFor(item.id));
                }
                startActivity(i);
            }
        });

        binding.rvItineraries.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvItineraries.setAdapter(adapter);


        binding.chat.chatHeader.setVisibility(View.GONE);
        chat = new AiChatActivity.Panel((androidx.appcompat.app.AppCompatActivity) requireActivity(), binding.chat,
                () -> binding.welcome.setVisibility(View.GONE));
        com.bumptech.glide.Glide.with(this).load(com.greensteps.mobile.R.drawable.gs_danang)
                .centerCrop().transition(Motion.photoFade()).into(binding.plannerCover);
        chat.onRestart = () -> binding.welcome.setVisibility(View.VISIBLE);
        chat.savePlan = this::openCreateDialog;
        binding.startPlan.setOnClickListener(v -> openCreateDialog());
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view, (root, insets) -> {
            if (binding != null && chat != null) {
                boolean typing = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                binding.startPlan.setVisibility(typing || binding.plans.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                binding.welcome.setVisibility(typing || chat.hasMessages() ||
                        binding.plans.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
            return insets;
        });
        binding.togglePlans.setOnClickListener(v -> {
            boolean plans = binding.plans.getVisibility() != View.VISIBLE;
            binding.startPlan.setVisibility(plans ? View.GONE : View.VISIBLE);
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
        if (binding != null && binding.plans.getVisibility() == View.VISIBLE) loadItineraries();
        if (chat != null) chat.refreshLatestDraft();
    }

    void suggestDestination(String name) {
        if (chat == null || binding == null) return;
        if (binding.plans.getVisibility() == View.VISIBLE) binding.togglePlans.performClick();
        chat.suggestDestination(name);
    }

    void suggestStop(String name, String json) {
        if (chat != null) chat.suggestStop(name,json);
    }

    void suggestMeal(String name, String json) {
        if (chat != null) chat.suggestMeal(name,json);
    }

    private android.app.Dialog createSheet;

    void openCreateDialog() { if (createSheet == null || !createSheet.isShowing()) openCreateDialog(null); }

    private void openCreateDialog(ItineraryModels.Plan plan) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        com.greensteps.mobile.databinding.BottomSheetItineraryBinding sb =
                com.greensteps.mobile.databinding.BottomSheetItineraryBinding.inflate(getLayoutInflater());
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(requireContext());
        scroll.addView(sb.getRoot());
        createSheet = sheet;
        sheet.setOnDismissListener(d -> { if (createSheet == sheet) createSheet = null; });
        sheet.setContentView(scroll);
        sb.etItinDest.setText(chat.destination());
        sb.etItinDays.setText(String.valueOf(chat.tripDays()));
        sb.etItinTitle.setText(chat.destination() + " · " + chat.tripDays() + " ngày");
        sb.etItinTitle.setSelectAllOnFocus(true);
        sb.etItinDays.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (plan != null) {
            sb.etItinTitle.setText(plan.name == null || plan.name.trim().isEmpty() ? plan.destination + " · " + plan.days.size() + " ngày" : plan.name);
            sb.etItinDest.setText(plan.destination);
            sb.etItinDays.setText(String.valueOf(plan.days.size()));
            sb.placeField.setVisibility(View.GONE);
            sb.dayField.setVisibility(View.GONE);
            sb.sheetHeading.setText(plan.manualDraft ? "Lưu lịch trình riêng" : "Lưu bản sao lịch trình");
            int stops = 0;
            for (var day : plan.days) stops += day.size();
            sb.planSummary.setText(plan.destination + "  ·  " + plan.days.size() + " ngày  ·  " + stops + " hoạt động");
            if (plan.manualDraft && plan.startDate != null && plan.endDate != null)
                sb.planSummary.append("\n" + VisitHours.displayDate(plan.startDate) + "  →  " + VisitHours.displayDate(plan.endDate));
            if (stops == 1) {
                for (int i=0; i<plan.days.size(); i++) if (!plan.days.get(i).isEmpty()) {
                    var stop = plan.days.get(i).get(0);
                    sb.planSummary.append("\nNgày " + (i+1) + " · " + (stop.time == null ? "" : stop.time + " · ") + stop.name);
                }
            }
            sb.planSummary.setVisibility(View.VISIBLE);
        }
        Runnable syncButton = () -> sb.btnSaveItinSheet.setText(sessionManager.isLoggedIn()
                ? (plan == null ? "Tạo lịch trình" : plan.manualDraft ? "Lưu bản nháp" : "Lưu bản sao") : "Lưu trên máy");
        syncButton.run();
        sheet.setOnShowListener(dialog -> sheet.getBehavior().setState(
                com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED));
        sb.getRoot().getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused && sheet.isShowing()) syncButton.run();
        });

        sb.btnSaveItinSheet.setOnClickListener(v -> {
            String t = sb.etItinTitle.getText() == null ? "" : sb.etItinTitle.getText().toString().trim();
            String dest = sb.etItinDest.getText() == null ? "" : sb.etItinDest.getText().toString().trim();
            String days = sb.etItinDays.getText() == null ? "" : sb.etItinDays.getText().toString().trim();
            if (t.isEmpty()) { sb.etItinTitle.setError("Nhập tên lịch trình."); return; }
            if (dest.isEmpty()) { sb.etItinDest.setError("Nhập điểm đến."); return; }
            java.util.regex.Matcher count = java.util.regex.Pattern.compile("^[1-9][0-9]{0,2}(?=\\D|$)").matcher(days);
            if (!count.find()) { sb.etItinDays.setError("Nhập số ngày, ví dụ 3."); return; }
            days = count.group();
            if (Integer.parseInt(days) > 30) { sb.etItinDays.setError("Chọn từ 1 đến 30 ngày."); return; }
            if (!sessionManager.isLoggedIn()) {
                var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(requireContext());
                var draft = store.createManual(t,dest,Integer.parseInt(days),plan);
                if (draft == null) { sb.etItinTitle.setError("Chưa lưu được bản nháp trên máy."); return; }
                sheet.dismiss();
                startActivity(new android.content.Intent(requireContext(), ScheduleEditorActivity.class)
                        .putExtra("id",draft.id).putExtra("title",draft.name).putExtra("local_draft",true));
                return;
            }
            sb.btnSaveItinSheet.setEnabled(false);
            var payload = new com.greensteps.mobile.data.model.CustomerModels.CreateItineraryRequest(t, dest, days, "");
            if (plan != null) payload.attachPlan(plan);
            ApiClient.get(requireContext()).createItinerary(payload)
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call,
                                               @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> response) {
                            boolean created = response.isSuccessful() && response.body() != null && response.body().success;
                            if (createSheet != sheet || binding == null || !sheet.isShowing()) return;
                            boolean openEditor = created && isResumed() && isVisible()
                                    && sheet.getWindow() != null && sheet.getWindow().getDecorView().hasWindowFocus()
                                    && response.body().itineraryId != null && !response.body().itineraryId.trim().isEmpty();
                            if (created) sheet.dismiss();
                            else sb.btnSaveItinSheet.setEnabled(true);
                            if (getContext() != null) {
                                android.widget.Toast.makeText(requireContext(),
                                        created ? "Đã tạo lịch trình!" : "Không tạo được lịch trình.", android.widget.Toast.LENGTH_SHORT).show();
                                if (created && binding != null) {
                                    if (openEditor) {
                                        var editor = new android.content.Intent(requireContext(), ScheduleEditorActivity.class);
                                        editor.putExtra("id", response.body().itineraryId);
                                        editor.putExtra("title", t);
                                        startActivity(editor);
                                        return;
                                    }
                                    if (!isResumed() || !isVisible()) return;
                                    if (binding.plans.getVisibility() == View.VISIBLE) loadItineraries();
                                    else binding.togglePlans.performClick();
                                }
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
        var workspace=com.greensteps.mobile.data.local.TripWorkspace.open(requireContext(),
                com.greensteps.mobile.data.local.TripWorkspace.intent(requireContext(),TripOverviewActivity.class,item.id,item.localOnly));
        if(workspace!=null&&workspace.hasPrivateRecords()){
            if(item.localOnly)new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Lưu trữ chuyến đi?")
                    .setMessage("Chuyến đi có chi tiêu, checklist, tiến độ hoặc nhật ký đã lưu. Lưu trữ để bảo toàn toàn bộ dữ liệu; có thể khôi phục từ Chuyến đi của tôi.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Lưu trữ",(d,w)->{boolean ok=new com.greensteps.mobile.data.local.LocalTourDraftStore(requireContext()).setArchived(item.id,true);android.widget.Toast.makeText(requireContext(),ok?"Đã lưu trữ chuyến đi":"Chưa lưu trữ được",android.widget.Toast.LENGTH_SHORT).show();loadItineraries();}).show();
            else new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Chuyến đi có dữ liệu riêng trên máy")
                    .setMessage("Hãy xuất hoặc xử lý các dữ liệu riêng trước khi xóa lịch tài khoản. Chưa xóa để tránh mất quyền mở kỷ niệm và sổ chi tiêu.")
                    .setPositiveButton("Mở chuyến đi",(d,w)->startActivity(com.greensteps.mobile.data.local.TripWorkspace.intent(requireContext(),TripOverviewActivity.class,item.id,false)))
                    .setNegativeButton("Đóng",null).show();
            return;
        }
        if (item.localOnly) {
            boolean ok = new com.greensteps.mobile.data.local.LocalTourDraftStore(requireContext()).delete(item.id);
            android.widget.Toast.makeText(requireContext(),ok ? "Đã xóa bản nháp trên máy" : "Chưa xóa được bản nháp",android.widget.Toast.LENGTH_SHORT).show();
            loadItineraries();
            return;
        }
        ApiClient.get(requireContext()).deleteItinerary(item.id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call,
                                   @NonNull Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> response) {
                if (getContext() != null && response.isSuccessful()) {
                if(sessionManager.isLoggedIn())new com.greensteps.mobile.data.local.TripHubCache(requireContext()).invalidateTrip("account:"+sessionManager.getUserId(),item.id);
                    android.widget.Toast.makeText(requireContext(), "Đã xóa lịch trình", android.widget.Toast.LENGTH_SHORT).show();
                    loadItineraries();
                } else if (getContext() != null) {
                    String reason = response.code() == 409 ? "Kh\u00f4ng th\u1ec3 x\u00f3a chuy\u1ebfn c\u00f2n d\u1eef li\u1ec7u nh\u00f3m ho\u1eb7c \u0111\u01a1n \u0111\u1eb7t." : "Ch\u01b0a x\u00f3a \u0111\u01b0\u1ee3c l\u1ecbch tr\u00ecnh.";
                    android.widget.Toast.makeText(requireContext(), reason, android.widget.Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> call, @NonNull Throwable t) { if (binding != null) android.widget.Toast.makeText(requireContext(), "Chưa xóa được. Kiểm tra kết nối.", android.widget.Toast.LENGTH_SHORT).show(); }
        });
    }

    private List<ItineraryModels.ItineraryItem> combineLocal(List<ItineraryModels.ItineraryItem> remote) {
        List<ItineraryModels.ItineraryItem> combined = new com.greensteps.mobile.data.local.LocalTourDraftStore(requireContext()).list();
        if (remote != null) for (var item : remote) {
            boolean exists = false;
            for (var local : combined) if (java.util.Objects.equals(local.id,item.id)) {exists=true;break;}
            if (!exists) combined.add(item);
        }
        return combined;
    }
    private void showItineraries(List<ItineraryModels.ItineraryItem> remote) {
        var list = combineLocal(remote);
        adapter.submitList(list);
        binding.tvItineraryEmpty.setOnClickListener(null);
        binding.tvItineraryEmpty.setText(com.greensteps.mobile.R.string.plan_empty);
        binding.tvItineraryEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }
    private void loadItineraries() {
        binding.tvItineraryEmpty.setOnClickListener(null);
        binding.tvItineraryEmpty.setText(com.greensteps.mobile.R.string.plan_loading);
        binding.tvItineraryEmpty.setVisibility(View.VISIBLE);
        if (!sessionManager.isLoggedIn() || sessionManager.getUserId().isEmpty()) {
            showItineraries(null);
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
                            showItineraries(list);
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
                showItineraries(list);
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),com.greensteps.mobile.R.string.catalog_cached,com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction(com.greensteps.mobile.R.string.action_retry,v -> loadItineraries()).show();
                binding.tvItineraryEmpty.setVisibility(View.GONE);
                return;
            }
        }
        var local = combineLocal(null);
        adapter.submitList(local);
        if (!local.isEmpty()) {
            binding.tvItineraryEmpty.setVisibility(View.GONE);
            return;
        }
        binding.tvItineraryEmpty.setText(getString(com.greensteps.mobile.R.string.list_issue, "lịch trình"));
        binding.tvItineraryEmpty.setOnClickListener(v -> loadItineraries());
        binding.tvItineraryEmpty.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        if (createSheet != null) createSheet.dismiss();
        createSheet = null;
        chat.dispose();
        chat = null;
        super.onDestroyView();
        binding = null;
    }
}
