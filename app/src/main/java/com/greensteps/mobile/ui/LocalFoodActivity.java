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
    private final List<FullApiModels.FoodPlaceItem> catalog = new ArrayList<>();
    private String city = "";
    private final androidx.activity.result.ActivityResultLauncher<Intent> foodPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    String address = ExploreFilters.normalize(data.getStringExtra("placeAddress"));
                    if (!city.isEmpty() && address.contains(ExploreFilters.normalize(city))) data.putExtra("foodCity",city);
                    setResult(RESULT_OK,data);
                    finish();
                }
            });

    private void filterFood() {
        String query = binding.foodQuery.getText().toString().trim();
        items.clear();
        for (var place : catalog) if (FoodCatalog.matches(place,city,query)) items.add(place);
        binding.foodMap.setVisibility(city.isEmpty() ? View.GONE : View.VISIBLE);
        binding.foodMap.setText("Tìm thêm quán ở " + city + " trên bản đồ  ↗");
        binding.clearFood.setVisibility(binding.foodQuery.length() == 0 ? View.GONE : View.VISIBLE);
        adapter.notifyDataSetChanged();
        binding.rvFood.scrollToPosition(0);
        binding.tvFoodEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        binding.tvFoodEmpty.setText(catalog.isEmpty() ? "Chưa có quán ăn trong danh sách."
                : "Không có quán phù hợp.\nChạm để xem tất cả quán");
        binding.tvFoodEmpty.setOnClickListener(catalog.isEmpty() ? null : v -> {
            binding.foodQuery.setText("");
            binding.foodCities.check(binding.foodCities.getChildAt(0).getId());
        });
    }

    private void bindCities() {
        var cities = new java.util.LinkedHashSet<String>();
        cities.add("");
        for (var place : catalog) if (place.destination != null && !place.destination.trim().isEmpty())
            cities.add(place.destination.trim());
        String requested = ExploreFilters.normalize(getIntent().getStringExtra("destination"));
        for (String name : cities) if (ExploreFilters.normalize(name).equals(requested)) city = name;
        if (!requested.isEmpty() && city.isEmpty()) binding.foodQuery.setText(getIntent().getStringExtra("destination"));
        binding.foodCities.removeAllViews();
        binding.foodCities.setSingleSelection(true);
        binding.foodCities.setSelectionRequired(true);
        for (String name : cities) {
            var chip = new com.google.android.material.chip.Chip(this);
            chip.setId(View.generateViewId());
            chip.setTextStartPadding(0);
            chip.setTextEndPadding(0);
            chip.setText(name.isEmpty() ? "Tất cả" : name);
            chip.setCheckable(true);
            binding.foodCities.addView(chip);
            chip.setChecked(name.equals(city));
            chip.setOnCheckedChangeListener((v,checked) -> {
                if (!checked) return;
                city = name;
                filterFood();
                Motion.rise(binding.rvFood);
            });
        }
        binding.foodTools.setVisibility(catalog.isEmpty() ? View.GONE : View.VISIBLE);
        filterFood();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLocalFoodBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.foodMap.setOnClickListener(v -> {
            String q = binding.foodQuery.getText().toString().trim();
            foodPicker.launch(new Intent(this, InteractiveMapActivity.class)
                    .putExtra("placeSearch", (q.isEmpty() ? "Quán ăn" : q) + " tại " + city));
        });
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
                holder.b.tvFoodPrice.setText(FoodCatalog.price(f));
                double rating = f.rating != null ? f.rating : 0;
                holder.b.tvFoodRating.setVisibility(rating > 0 && rating <= 5 ? View.VISIBLE : View.GONE);
                holder.b.tvFoodRating.setText(String.format(Locale.US, "%.1f", rating));
                holder.b.tvFoodRating.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_star, 0, 0, 0);
                holder.b.tvFoodRating.setCompoundDrawablePadding(4);

                String img = f.getDisplayImage();
                holder.b.foodIllustration.setVisibility(View.GONE);
                int illustration;
                switch (ExploreFilters.normalize(f.destination)) {
                    case "hoi an": illustration = R.drawable.gs_hoian; break;
                    case "da lat": illustration = R.drawable.gs_dalat; break;
                    case "da nang": illustration = R.drawable.gs_danang; break;
                    case "phu yen": illustration = R.drawable.gs_coast; break;
                    default: illustration = R.drawable.gs_horizon;
                }
                Glide.with(LocalFoodActivity.this)
                        .load(img.isEmpty() ? null : img)
                        .placeholder(R.color.gs_surface_subtle)
                        .error(Glide.with(LocalFoodActivity.this).load(illustration).centerCrop())
                        .listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>() {
                            @Override public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException e, Object model,
                                    com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, boolean first) {
                                if (illustration != R.drawable.gs_horizon) holder.b.foodIllustration.setVisibility(View.VISIBLE);
                                return false;
                            }
                            @Override public boolean onResourceReady(android.graphics.drawable.Drawable image, Object model,
                                    com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,
                                    com.bumptech.glide.load.DataSource source, boolean first) {
                                holder.b.foodIllustration.setVisibility(View.GONE);
                                return false;
                            }
                        })
                        .centerCrop()
                        .transition(Motion.photoFade()).into(holder.b.ivFoodThumb);

                holder.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(LocalFoodActivity.this, FoodDetailActivity.class);
                    i.putExtra("image", img);
                    i.putExtra("foodPrice", new com.google.gson.Gson().toJson(f));
                    i.putExtra("id", f.id);
                    i.putExtra("name", f.getDisplayName());
                    foodPicker.launch(i);
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        var grid = new androidx.recyclerview.widget.GridLayoutManager(this, 2);
        grid.setSpanSizeLookup(new androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) { return items.size() == 1 ? 2 : 1; }
        });
        binding.rvFood.setLayoutManager(grid);
        binding.rvFood.setAdapter(adapter);
        binding.clearFood.setOnClickListener(v -> binding.foodQuery.setText(""));
        binding.foodQuery.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { filterFood(); }
            public void afterTextChanged(android.text.Editable value) {}
        });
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
                catalog.clear();
                for (var place : response.body()) if (place != null) catalog.add(place);
                bindCities();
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
