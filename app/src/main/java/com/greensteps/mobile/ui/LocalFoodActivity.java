package com.greensteps.mobile.ui;

import android.content.Intent;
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
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityLocalFoodBinding;
import com.greensteps.mobile.databinding.ItemFoodCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LocalFoodActivity extends AppCompatActivity {

    private ActivityLocalFoodBinding binding;
    private final List<FullApiModels.FoodPlaceItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLocalFoodBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemFoodCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                FullApiModels.FoodPlaceItem f = items.get(position);
                holder.b.tvFoodName.setText(f.getDisplayName());
                holder.b.tvFoodCategory.setText(f.getDisplayCategory());
                holder.b.tvFoodAddress.setText(FormatUtils.safeText(f.address, FormatUtils.safeText(f.destination, "Địa phương")));
                holder.b.tvFoodPrice.setText(f.getDisplayPrice());
                double rating = f.rating != null ? f.rating : 0;
                holder.b.tvFoodRating.setVisibility(rating > 0 && rating <= 5 ? View.VISIBLE : View.GONE);
                holder.b.tvFoodRating.setText(String.format(Locale.US, "%.1f", rating));
                holder.b.tvFoodRating.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_star, 0, 0, 0);
                holder.b.tvFoodRating.setCompoundDrawablePadding(4);

                String img = f.getDisplayImage();
                Glide.with(LocalFoodActivity.this)
                        .load(img.isEmpty() ? null : img)
                        .placeholder(R.color.gs_surface_subtle)
                        .error(R.color.gs_surface_subtle)
                        .centerCrop()
                        .transition(Motion.photoFade()).into(holder.b.ivFoodThumb);

                holder.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(LocalFoodActivity.this, FoodDetailActivity.class);
                    i.putExtra("image", img);
                    i.putExtra("id", f.id);
                    i.putExtra("name", f.getDisplayName());
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvFood.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvFood.setAdapter(adapter);
        loadFoodPlaces();
    }

    private void loadFoodPlaces() {
        ListFeedback.loading(binding.tvFoodEmpty, binding.pbFood);
        ApiClient.get(this).getFoodPlaces().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<FullApiModels.FoodPlaceItem>> call,
                                   @NonNull Response<List<FullApiModels.FoodPlaceItem>> response) {
                binding.pbFood.setVisibility(View.GONE);
                if (!(response.isSuccessful() && response.body() != null)) {
                    ListFeedback.retry(binding.tvFoodEmpty, binding.pbFood, "danh sách quán ăn", LocalFoodActivity.this::loadFoodPlaces);
                    return;
                }
                items.clear();
                items.addAll(response.body());
                adapter.notifyDataSetChanged();
                binding.tvFoodEmpty.setText("Chưa có quán ăn trong danh sách.");
                binding.tvFoodEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<FullApiModels.FoodPlaceItem>> call, @NonNull Throwable t) {
                ListFeedback.retry(binding.tvFoodEmpty, binding.pbFood, "danh sách quán ăn", LocalFoodActivity.this::loadFoodPlaces);
            }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemFoodCardBinding b;

        VH(ItemFoodCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
