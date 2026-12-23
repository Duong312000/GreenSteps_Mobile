package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityGlobalSearchBinding;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class GlobalSearchActivity extends AppCompatActivity {

    private ActivityGlobalSearchBinding binding;
    private CatalogAdapter adapter;
    private final List<CatalogItem> results = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGlobalSearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new CatalogAdapter((item, photo) -> {
            Motion.openDetail(this, item, photo);
        });
        binding.rvSearchResults.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvSearchResults.setAdapter(adapter);

        binding.filterType.setOnClickListener(v -> pick(true));
        binding.filterPrice.setOnClickListener(v -> pick(false));
        binding.searchWarning.setOnClickListener(v -> performSearch(lastQuery));
        String initial = savedInstanceState == null ? getIntent().getStringExtra("query") : savedInstanceState.getString("query");
        if (initial != null && !initial.trim().isEmpty()) {
            binding.etGlobalSearch.setText(initial);
            binding.etGlobalSearch.setSelection(initial.length());
            performSearch(initial);
        }
        if (initial == null || initial.trim().isEmpty()) {
            binding.etGlobalSearch.requestFocus();
            binding.etGlobalSearch.post(() -> androidx.core.view.WindowCompat.getInsetsController(getWindow(),binding.etGlobalSearch)
                    .show(androidx.core.view.WindowInsetsCompat.Type.ime()));
        }
        binding.etGlobalSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etGlobalSearch.getText() == null ? "" : binding.etGlobalSearch.getText().toString().trim();
                if (!q.isEmpty()) performSearch(q);
                return true;
            }
            return false;
        });
    }

    @Override protected void onSaveInstanceState(@NonNull android.os.Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("query", lastQuery);
    }

    @Override protected void onResume() {
        super.onResume();
        adapter.refreshFavorites(this);
    }

    private int searchVersion, type, price;
    private int failures;
    private String lastQuery = "";

    private void pick(boolean byType) {
        String[] options = byType ? new String[]{"Tất cả", "Tour", "Dịch vụ"}
                : new String[]{"Mọi mức giá","Dưới 1 triệu","1–3 triệu","Trên 3 triệu"};
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(byType ? "Loại trải nghiệm" : "Giá mỗi khách")
                .setNegativeButton("Đóng",null)
                .setSingleChoiceItems(options, byType ? type : price, (d,index) -> {
                    if (byType) { type = index; binding.filterType.setText(options[index]); }
                    else { price = index; binding.filterPrice.setText(options[index]); }
                    d.dismiss();
                    if (!lastQuery.isEmpty() && binding.pbSearch.getVisibility() != View.VISIBLE) render();
                }).show();
    }

    private void render() {
        List<CatalogItem> list = new ArrayList<>();
        for (CatalogItem it : results) {
            if (type == 1 && !it.isTour || type == 2 && it.isTour) continue;
            double cost = it.getPriceValue();
            if (!ExploreFilters.withinBudget(cost, price)) continue;
            list.add(it);
        }
        adapter.submitList(list);
        binding.searchWarning.setVisibility(failures > 0 && pending == 0 ? View.VISIBLE : View.GONE);
        binding.searchWarning.setText(failures == 2 ? "Tìm lại" : "Chưa tải đủ kết quả. Chạm để thử lại.");
        binding.tvSearchEmpty.setVisibility(pending == 0 && list.isEmpty() ? View.VISIBLE : View.GONE);
        binding.tvSearchEmpty.setText(failures == 2 ? "Không tải được kết quả. Kiểm tra kết nối của bạn." : failures > 0 ? "Chưa có kết quả từ nguồn đã tải." : results.isEmpty()
                ? "Không có kết quả cho “" + lastQuery + "”." : "Không có kết quả theo bộ lọc này.");
    }

    private void performSearch(String q) {
        lastQuery = q;
        failures = 0;
        binding.searchWarning.setVisibility(View.GONE);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(),binding.etGlobalSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        int version = ++searchVersion;
        adapter.submitList(null);
        results.clear();
        binding.pbSearch.setVisibility(View.VISIBLE);
        binding.tvSearchEmpty.setVisibility(View.GONE);

        cancelSearch();
        pending = 2;
        tours = ApiClient.get(this).searchTours(q);
        services = ApiClient.get(this).searchServices(q);
        fetch(tours, true, version);
        fetch(services, false, version);
    }

    private Call<List<CatalogItem>> tours, services;
    private int pending;

    private void fetch(Call<List<CatalogItem>> request, boolean tour, int version) {
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<List<CatalogItem>> call,
                    @NonNull Response<List<CatalogItem>> response) {
                finishSource(response.isSuccessful() ? response.body() : null);
            }
            @Override public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                finishSource(null);
            }
            private void finishSource(List<CatalogItem> rows) {
                if (version != searchVersion || request.isCanceled() || isDestroyed() || isFinishing()) return;
                if (rows == null) failures++;
                else for (CatalogItem row : rows) {
                    if (row == null || row.id == null) continue;
                    row.isTour = tour;
                    results.add(row);
                }
                if (--pending == 0) binding.pbSearch.setVisibility(View.GONE);
                render();
            }
        });
    }

    private void cancelSearch() {
        if (tours != null) tours.cancel();
        if (services != null) services.cancel();
    }

    @Override protected void onDestroy() {
        cancelSearch();
        super.onDestroy();
    }
}
