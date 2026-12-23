package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivitySimpleListBinding;
import com.greensteps.mobile.databinding.ItemFavoriteCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FavoritesActivity extends AppCompatActivity {

    private ActivitySimpleListBinding binding;
    private final List<CustomerModels.FavoriteItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySimpleListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvScreenTitle.setText("Dịch vụ & Tour yêu thích");

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemFavoriteCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.FavoriteItem fav = items.get(position);
                holder.b.tvFavTitle.setText(fav.getDisplayTitle());
                holder.b.tvFavMeta.setText(FormatUtils.safeText(fav.destination, "GreenSteps")
                        + (fav.type != null && !fav.type.isEmpty() ? " • " + fav.type : ""));
                holder.b.tvFavPrice.setText(fav.cost != null && fav.cost > 0 ? FormatUtils.formatVnd(fav.cost) : "Xem chi tiết");
                String rawImg = (fav.image != null && !fav.image.isEmpty()) ? fav.image : fav.imageUrl;
                String url = AppConfig.resolveImageUrl(rawImg);
                Glide.with(FavoritesActivity.this)
                        .load(url.isEmpty() ? null : url)
                        .placeholder(R.color.gs_surface_subtle)
                        .error(R.color.gs_surface_subtle)
                        .centerCrop()
                        .transition(Motion.photoFade()).into(holder.b.ivFavThumb);
                holder.itemView.setOnClickListener(v -> openFavorite(fav));
                holder.b.btnFavRemove.setOnClickListener(v ->
                        new com.google.android.material.dialog.MaterialAlertDialogBuilder(FavoritesActivity.this)
                                .setTitle("Bỏ lưu trải nghiệm?")
                                .setMessage(fav.getDisplayTitle())
                                .setNegativeButton("Hủy", null)
                                .setPositiveButton("Bỏ lưu", (dialog, which) -> removeFav(fav)).show());
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvList.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvList.setAdapter(adapter);
    }

    @Override protected void onResume() {
        super.onResume();
        loadFavorites();
    }

    private void loadFavorites() {
        binding.pbLoading.setVisibility(View.VISIBLE);
        FavoriteCatalog.load(this, list -> {
            if (isDestroyed()) return;
            binding.pbLoading.setVisibility(View.GONE);
            items.clear();
            if (list != null) items.addAll(list);
            adapter.notifyDataSetChanged();
            binding.tvEmpty.setText(list == null ? "Không tải được. Chạm để thử lại." : "Bạn chưa lưu mục yêu thích nào.");
            binding.tvEmpty.setOnClickListener(list == null ? v -> loadFavorites() : null);
            binding.tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void openFavorite(CustomerModels.FavoriteItem fav) {
        String target = fav.targetId != null ? fav.targetId : fav.id;
        if (target == null || binding.pbLoading.getVisibility() == View.VISIBLE) return;
        boolean tour = "tour".equals(fav.type);
        Call<com.greensteps.mobile.data.model.CatalogItem> request = tour
                ? ApiClient.get(this).getTourById(target) : ApiClient.get(this).getServiceById(target);
        binding.pbLoading.setVisibility(View.VISIBLE);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> call,
                    @NonNull Response<com.greensteps.mobile.data.model.CatalogItem> response) {
                binding.pbLoading.setVisibility(View.GONE);
                if (!response.isSuccessful() || response.body() == null) {
                    showError();
                    return;
                }
                if (isFinishing() || isDestroyed()) return;
                response.body().isTour = tour;
                startActivity(new android.content.Intent(FavoritesActivity.this, ServiceDetailActivity.class)
                        .putExtra("item", response.body()));
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> call, @NonNull Throwable error) {
                binding.pbLoading.setVisibility(View.GONE);
                showError();
            }
        });
    }

    private void showError() {
        android.widget.Toast.makeText(this, "Không thể thực hiện. Vui lòng thử lại.", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void removeFav(CustomerModels.FavoriteItem fav) {
        String target = fav.targetId != null ? fav.targetId : fav.id;
        String type = fav.type != null ? fav.type : "service";
        ApiClient.get(this).removeFavorite(type, target).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                if (response.isSuccessful()) loadFavorites(); else showError();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { showError(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemFavoriteCardBinding b;

        VH(ItemFavoriteCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
