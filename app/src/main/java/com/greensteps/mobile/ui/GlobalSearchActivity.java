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

        adapter = new CatalogAdapter(item -> {
            Intent i = new Intent(this, ServiceDetailActivity.class);
            i.putExtra("item", item);
            startActivity(i);
        });
        binding.rvSearchResults.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvSearchResults.setAdapter(adapter);

        binding.filterType.setOnClickListener(v -> pick(true));
        binding.filterPrice.setOnClickListener(v -> pick(false));
        binding.searchWarning.setOnClickListener(v -> performSearch(lastQuery));
        binding.etGlobalSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etGlobalSearch.getText() == null ? "" : binding.etGlobalSearch.getText().toString().trim();
                if (!q.isEmpty()) performSearch(q);
                return true;
            }
            return false;
        });
    }

    @Override protected void onResume() {
        super.onResume();
        adapter.refreshFavorites(this);
    }

    private int searchVersion, type, price;
    private boolean partial;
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
            if (price == 1 && !(cost > 0 && cost < 1000000)
                    || price == 2 && !(cost >= 1000000 && cost <= 3000000)
                    || price == 3 && !(cost > 3000000)) continue;
            list.add(it);
        }
        adapter.submitList(list);
        binding.searchWarning.setVisibility(partial ? View.VISIBLE : View.GONE);
        binding.searchWarning.setText("Chưa tải đủ kết quả. Chạm để thử lại.");
        binding.tvSearchEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        binding.tvSearchEmpty.setText(partial ? "Kết quả có thể chưa đầy đủ." : results.isEmpty()
                ? "Không có kết quả cho “" + lastQuery + "”." : "Không có kết quả theo bộ lọc này.");
    }

    private void performSearch(String q) {
        lastQuery = q;
        partial = false;
        binding.searchWarning.setVisibility(View.GONE);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(),binding.etGlobalSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        int version = ++searchVersion;
        adapter.submitList(null);
        results.clear();
        binding.pbSearch.setVisibility(View.VISIBLE);
        binding.tvSearchEmpty.setVisibility(View.GONE);

        ApiClient.get(this).searchTours(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CatalogItem>> call, @NonNull Response<List<CatalogItem>> response) {
                if (version != searchVersion || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null) {
                    for (CatalogItem it : response.body()) {
                        it.isTour = true;
                        results.add(it);
                    }
                } else partial = true;
                searchServicesAlso(q, version);
            }

            @Override
            public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                if (version != searchVersion || isDestroyed()) return;
                partial = true;
                searchServicesAlso(q, version);
            }
        });
    }

    private void searchServicesAlso(String q, int version) {
        ApiClient.get(this).searchServices(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CatalogItem>> call, @NonNull Response<List<CatalogItem>> response) {
                if (version != searchVersion || isDestroyed()) return;
                binding.pbSearch.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    for (CatalogItem it : response.body()) {
                        it.isTour = false;
                        results.add(it);
                    }
                } else partial = true;
                render();
            }

            @Override
            public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                if (version != searchVersion || isDestroyed()) return;
                binding.pbSearch.setVisibility(View.GONE);
                partial = true;
                render();
            }
        });
    }
}
