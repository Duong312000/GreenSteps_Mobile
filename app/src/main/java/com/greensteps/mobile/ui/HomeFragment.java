package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.GreenStepsDbHelper;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.FullApiModels.GeographyItem;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.FragmentHomeBinding;
import com.greensteps.mobile.util.NetworkMonitorReceiver;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private CatalogAdapter adapter;
    private DestinationCarouselAdapter destinationAdapter;
    private static final java.util.concurrent.Executor CACHE_IO = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int catalogGeneration;
    private GreenStepsDbHelper dbHelper;
    private final Gson gson = new Gson();
    private final List<CatalogItem> loadedItems = new ArrayList<>();
    private boolean showingTours = true;
    private String selectedServiceType = null; // null = all, or stay/transport/food/attraction

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = new GreenStepsDbHelper(requireContext().getApplicationContext());

        adapter = new CatalogAdapter(item -> {
            if (requireActivity() instanceof MainActivity) ((MainActivity) requireActivity()).remember(item);
            Intent intent = new Intent(requireContext(), ServiceDetailActivity.class);
            intent.putExtra("item", item);
            startActivity(intent);
        });

        binding.rvCatalog.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 2));
        binding.rvCatalog.setAdapter(adapter);
        String[] options = {"Mặc định", "Giá thấp trước", "Giá cao trước", "Đánh giá cao"};
        binding.sortCatalog.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sắp xếp trải nghiệm")
                .setSingleChoiceItems(options, sortMode, (dialog, which) -> {
                    sortMode = which;
                    binding.sortCatalog.setText(which == 0 ? "Sắp xếp ↓" : options[which] + " ↓");
                    applyCategoryAndSearch(binding.etSearch.getText().toString());
                    dialog.dismiss();
                }).show());
        binding.rvCatalog.setNestedScrollingEnabled(false);

        binding.swipeRefresh.setOnRefreshListener(this::loadData);
        binding.btnRetry.setOnClickListener(v -> loadData());
        binding.btnGlobalSearch.setOnClickListener(v -> startActivity(new Intent(requireContext(), GlobalSearchActivity.class)));
        binding.btnNotifications.setOnClickListener(v -> startActivity(new Intent(requireContext(), NotificationsActivity.class)));

        binding.chipTransport.setOnClickListener(v -> startActivity(new Intent(requireContext(), TransportActivity.class)));
        binding.chipFood.setOnClickListener(v -> startActivity(new Intent(requireContext(), LocalFoodActivity.class)));
        binding.chipPromo.setOnClickListener(v -> startActivity(new Intent(requireContext(), PromotionsActivity.class)));
        binding.chipMap.setOnClickListener(v -> startActivity(new Intent(requireContext(), InteractiveMapActivity.class)));

        binding.btnHomeOpenAi.setOnClickListener(v -> ((MainActivity) requireActivity()).showPlanner());

        setupHighlights();
        destinationAdapter = new DestinationCarouselAdapter(dest -> {
            String q = dest != null && dest.name != null ? dest.name : "";
            selectPlace(q);
        });
        binding.rvDestinations.setLayoutManager(new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvDestinations.setAdapter(destinationAdapter);

        loadGeographySummary();

        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipTours) {
                showingTours = true;
                selectedServiceType = null;
                loadData();
            } else if (id == R.id.chipStay) {
                selectServiceCategory("stay");
            } else if (id == R.id.chipServices) {
                selectServiceCategory(null);
            }
        });

        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etSearch.getText() == null ? "" : binding.etSearch.getText().toString().trim();
                applyLocalFilter(q);
                return true;
            }
            return false;
        });

        binding.etSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyLocalFilter(s == null ? "" : s.toString().trim());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        loadData();
    }

    private final int[] covers = {R.drawable.gs_coast, R.drawable.gs_hoian, R.drawable.gs_dalat, R.drawable.gs_danang};
    private final String[] places = {"Phú Yên", "Hội An", "Đà Lạt", "Đà Nẵng"};
    private final Runnable rotateHighlight = () -> {
        if (binding == null || !isResumed() || isHidden()) return;
        int page = (binding.heroPhoto.getCurrentItem() + 1) % covers.length;
        binding.heroPhoto.setCurrentItem(page, page != 0);
    };

    private void scheduleRotation() {
        binding.heroPhoto.removeCallbacks(rotateHighlight);
        android.view.accessibility.AccessibilityManager access =
                requireContext().getSystemService(android.view.accessibility.AccessibilityManager.class);
        if (isResumed() && !isHidden() && !access.isTouchExplorationEnabled()
                && (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())) {
            binding.heroPhoto.postDelayed(rotateHighlight, 5000);
        }
    }

    @Override public void onResume() {
        super.onResume();
        adapter.refreshFavorites(requireContext());
        scheduleRotation();
    }

    @Override public void onPause() {
        binding.heroPhoto.removeCallbacks(rotateHighlight);
        super.onPause();
    }

    private void selectPlace(String name) {
        binding.etSearch.setText(name);
        binding.homeScroll.post(() -> {
            if (binding == null) return;
            android.graphics.Rect target = new android.graphics.Rect();
            binding.sortCatalog.getDrawingRect(target);
            binding.homeScroll.offsetDescendantRectToMyCoords(binding.sortCatalog, target);
            binding.homeScroll.smoothScrollTo(0, target.top);
        });
    }

    private void setupHighlights() {
        binding.heroTitle.setText(places[0]);
        binding.heroCaption.setText("GREENSTEPS  ● ○ ○ ○");
        binding.heroPhoto.setOffscreenPageLimit(1);
        binding.heroPhoto.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            @NonNull @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
                android.widget.ImageView image = new android.widget.ImageView(parent.getContext());
                image.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
                image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                return new androidx.recyclerview.widget.RecyclerView.ViewHolder(image) {};
            }

            @Override public void onBindViewHolder(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                android.widget.ImageView image = (android.widget.ImageView) holder.itemView;
                image.setContentDescription("Xem trải nghiệm tại " + places[position]);
                image.setOnClickListener(v -> selectPlace(places[position]));
                image.setBackgroundColor(0xff124637);
                com.bumptech.glide.Glide.with(image).load(covers[position]).centerCrop().into(image);
            }

            @Override public int getItemCount() { return covers.length; }
        });
        binding.heroPhoto.registerOnPageChangeCallback(new androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                if (binding == null) return;
                binding.heroTitle.setText(places[position]);
                binding.heroCaption.setText("GREENSTEPS  " + "○ ○ ○ ○".substring(0, position * 2) + "●" + "○ ○ ○ ○".substring(position * 2 + 1));
                scheduleRotation();
            }
            @Override public void onPageScrollStateChanged(int state) {
                if (binding == null) return;
                if (state == 0) scheduleRotation();
                else binding.heroPhoto.removeCallbacks(rotateHighlight);
            }
        });
    }

    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (binding != null) scheduleRotation();
    }

    private final java.util.Map<String, GeographyItem> locations = new java.util.TreeMap<>();

    private void loadGeographySummary() {
        ApiClient.get(requireContext()).getDestinations().enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.GeographyListResponse> call,
                    @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.GeographyListResponse> response) {
                if (binding == null || !response.isSuccessful() || response.body() == null) return;
                List<GeographyItem> list = response.body().getList();
                if (list == null) return;
                for (GeographyItem location : list) {
                    if (location != null && location.name != null && !location.name.trim().isEmpty()) {
                        locations.put(location.name.trim(), location);
                    }
                }
                renderLocations();
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.GeographyListResponse> call,
                    @NonNull Throwable error) { /* Local catalogue supplies destinations offline. */ }
        });
    }

    private void renderLocations() {
        java.util.Map<String, GeographyItem> available = new java.util.LinkedHashMap<>();
        for (String place : places) {
            for (CatalogItem row : loadedItems) {
                String label = row.getDisplayTitle() + " " + (row.destination == null ? "" : row.destination);
                if (label.toLowerCase(Locale.ROOT).contains(place.toLowerCase(Locale.ROOT))) {
                    GeographyItem location = locations.get(place);
                    if (location == null) {
                        location = new GeographyItem();
                        location.name = place;
                    }
                    available.put(place, location);
                    break;
                }
            }
        }
        available.putAll(locations);
        destinationAdapter.submitList(new ArrayList<>(available.values()));
        binding.sectionDestinations.setVisibility(available.isEmpty() ? View.GONE : View.VISIBLE);
        final String[] names = available.keySet().toArray(new String[0]);
        binding.allPlaces.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chọn điểm đến")
                .setItems(names, (dialog, index) -> {
                    if (binding != null) selectPlace(names[index]);
                }).show());
    }

    private void selectServiceCategory(String type) {
        selectedServiceType = type;
        if (!showingTours && !loadedItems.isEmpty()) {
            applyCategoryAndSearch(binding.etSearch.getText().toString());
        } else {
            showingTours = false;
            loadData();
        }
    }

    private Call<List<CatalogItem>> pendingCatalog;
    private int sortMode;
    private boolean loadedTours = true;

    private void loadData() {
        if (binding == null) return;
        catalogGeneration++;
        if (pendingCatalog != null) pendingCatalog.cancel();
        if (loadedTours != showingTours) {
            loadedItems.clear();
            adapter.submitList(loadedItems);
            loadedTours = showingTours;
        }
        binding.viewLoading.setVisibility(loadedItems.isEmpty() ? View.VISIBLE : View.GONE);
        binding.viewEmpty.setVisibility(View.GONE);

        if (!NetworkMonitorReceiver.isConnected(requireContext())) {
            loadFromCache("Không có mạng và chưa có dữ liệu lưu đệm.");
            return;
        }

        Call<List<CatalogItem>> call = showingTours
                ? ApiClient.get(requireContext()).getTours()
                : ApiClient.get(requireContext()).getServices();

        pendingCatalog = call;
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CatalogItem>> call, @NonNull Response<List<CatalogItem>> response) {
                if (binding == null || call != pendingCatalog || call.isCanceled()) return;
                binding.swipeRefresh.setRefreshing(false);
                binding.viewLoading.setVisibility(View.GONE);

                if (response.isSuccessful() && response.body() != null) {
                    loadedItems.clear();
                    for (CatalogItem it : response.body()) {
                        it.isTour = showingTours;
                        loadedItems.add(it);
                    }
                    String key = showingTours ? GreenStepsDbHelper.KEY_TOURS : GreenStepsDbHelper.KEY_SERVICES;
                    List<CatalogItem> snapshot = new ArrayList<>(loadedItems);
                    GreenStepsDbHelper cache = dbHelper;
                    CACHE_IO.execute(() -> {
                        try {
                            cache.putJson(key, gson.toJson(snapshot));
                        } catch (android.database.sqlite.SQLiteException e) {
                            android.util.Log.w("Home", "Catalog cache unavailable", e);
                        }
                    });
                    renderLocations();
                    applyCategoryAndSearch(binding.etSearch.getText().toString());
                } else {
                    loadFromCache("Không tải được dữ liệu từ máy chủ.");
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                if (binding == null || call != pendingCatalog || call.isCanceled()) return;
                binding.swipeRefresh.setRefreshing(false);
                binding.viewLoading.setVisibility(View.GONE);
                loadFromCache("Lỗi kết nối máy chủ. Chạm Thử lại.");
            }
        });
    }

    private void loadFromCache(String fallbackMsg) {
        if (binding == null) return;
        int generation = catalogGeneration;
        String key = showingTours ? GreenStepsDbHelper.KEY_TOURS : GreenStepsDbHelper.KEY_SERVICES;
        GreenStepsDbHelper cache = dbHelper;
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        CACHE_IO.execute(() -> {
            List<CatalogItem> items = new ArrayList<>();
            try {
                Type type = new TypeToken<List<CatalogItem>>() {}.getType();
                List<CatalogItem> list = gson.fromJson(cache.getJson(key), type);
                if (list != null) items.addAll(list);
            } catch (android.database.sqlite.SQLiteException | com.google.gson.JsonParseException e) {
                android.util.Log.w("Home", "Cannot read catalog cache", e);
            }
            main.post(() -> {
                if (binding == null || generation != catalogGeneration) return;
                binding.swipeRefresh.setRefreshing(false);
                binding.viewLoading.setVisibility(View.GONE);
                if (items.isEmpty()) {
                    renderList(items, fallbackMsg);
                    return;
                }
                loadedItems.clear();
                loadedItems.addAll(items);
                renderLocations();
                applyCategoryAndSearch(binding.etSearch.getText().toString());
            });
        });
    }

    private void applyLocalFilter(String keyword) {
        applyCategoryAndSearch(keyword);
    }

    private void applyCategoryAndSearch(String keyword) {
        String k = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<CatalogItem> filtered = new ArrayList<>();
        for (CatalogItem it : loadedItems) {
            if (!showingTours && selectedServiceType != null) {
                String t = it.type == null ? "" : it.type.trim().toLowerCase(Locale.ROOT);
                if (!t.equals(selectedServiceType)) continue;
            }
            if (!k.isEmpty()) {
                String title = it.getDisplayTitle().toLowerCase(Locale.ROOT);
                String dest = it.destination == null ? "" : it.destination.toLowerCase(Locale.ROOT);
                if (!title.contains(k) && !dest.contains(k)) continue;
            }
            filtered.add(it);
        }
        if (sortMode == 1 || sortMode == 2) {
            filtered.sort(java.util.Comparator.comparingDouble(row -> row.getSortPrice(sortMode == 2)));
        }
        if (sortMode == 3) filtered.sort(java.util.Comparator.comparingDouble(
                (CatalogItem row) -> row.rating == null ? -1 : row.rating).reversed());
        String emptyMsg = k.isEmpty()
                ? "Không có dịch vụ phù hợp trong mục này."
                : "Không tìm thấy kết quả cho \"" + keyword + "\".";
        renderList(filtered, emptyMsg);
    }

    private void renderList(List<CatalogItem> list, String emptyMsg) {
        adapter.submitList(list);
        if (list.isEmpty()) {
            binding.tvEmptyMsg.setText(emptyMsg);
            binding.viewEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.viewEmpty.setVisibility(View.GONE);
        }
    }

    @Override
    public void onDestroyView() {
        catalogGeneration++;
        if (pendingCatalog != null) pendingCatalog.cancel();
        super.onDestroyView();
        binding = null;
    }
}
