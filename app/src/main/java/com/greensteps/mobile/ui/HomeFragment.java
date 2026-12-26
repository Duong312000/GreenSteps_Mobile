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
    private int budget;
    private static final int PAGE_SIZE = 12;
    private int limit = PAGE_SIZE;
    private String currentFilter = "";
    private String selectedPlace;
    private String[] destinationNames = {};

    String selectedDestination() {
        if (binding == null) return null;
        String query = ExploreFilters.normalize(binding.etSearch.getText().toString());
        if (query.isEmpty()) return null;
        if (query.equals(ExploreFilters.normalize(selectedPlace))) return selectedPlace;
        for (String name : destinationNames)
            if (ExploreFilters.normalize(name).equals(query)) return name;
        return null;
    }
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

        adapter = new CatalogAdapter((item, photo) -> {
            if (requireActivity() instanceof MainActivity) ((MainActivity) requireActivity()).remember(item);
            Motion.openDetail(requireActivity(), item, photo);
        });

        binding.rvCatalog.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 2));
        binding.rvCatalog.setAdapter(adapter);
        binding.loadMore.setOnClickListener(v -> {
            limit += PAGE_SIZE;
            applyCategoryAndSearch(binding.etSearch.getText().toString());
        });
        String[] options = {"Mặc định", "Giá thấp trước", "Giá cao trước", "Đánh giá cao"};
        View.OnClickListener clearBudget = v -> {
            budget = 0;
            binding.budget.setText(R.string.cover_budget);
            applyCategoryAndSearch(binding.etSearch.getText().toString());
        };
        View.OnClickListener clearSort = v -> {
            sortMode = 0;
            binding.sortCatalog.setText(R.string.ui_sort_catalog);
            applyCategoryAndSearch(binding.etSearch.getText().toString());
        };
        binding.removeBudget.setOnClickListener(clearBudget);
        binding.removeBudget.setOnCloseIconClickListener(clearBudget);
        binding.removeSort.setOnClickListener(clearSort);
        binding.removeSort.setOnCloseIconClickListener(clearSort);
        binding.refine.setOnClickListener(v -> {
            boolean opening = binding.filterBar.getVisibility() != View.VISIBLE;
            if (Motion.enabled()) android.transition.TransitionManager.beginDelayedTransition(
                    (android.view.ViewGroup) binding.filterBar.getParent(),
                    new android.transition.AutoTransition().setDuration(125));
            binding.filterBar.setVisibility(opening ? View.VISIBLE : View.GONE);
            updateFilterSummary();
        });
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
        binding.btnGlobalSearch.setOnClickListener(v -> binding.etSearch.setText(""));
        binding.expandSearch.setOnClickListener(v -> openSearch(binding.etSearch.getText().toString().trim()));
        binding.btnNotifications.setOnClickListener(v -> startActivity(new Intent(requireContext(), NotificationsActivity.class)));

        binding.chipTransport.setOnClickListener(v -> startActivity(new Intent(requireContext(), TransportActivity.class)));
        binding.chipFood.setOnClickListener(v -> mapPicker.launch(new Intent(requireContext(), LocalFoodActivity.class).putExtra("destination", selectedDestination())));
        binding.chipPromo.setOnClickListener(v -> startActivity(new Intent(requireContext(), PromotionsActivity.class)));
        binding.chipMap.setOnClickListener(v -> mapPicker.launch(new Intent(requireContext(), InteractiveMapActivity.class)));

        binding.btnHomeOpenAi.setOnClickListener(v -> ((MainActivity) requireActivity()).showPlanner());

        setupHighlights();
        renderLocations();
        binding.resetFilters.setOnClickListener(v -> clearFilters());
        binding.planPlace.setOnClickListener(v -> ((MainActivity)requireActivity()).showPlanner());
        String[] prices = {"Mọi mức giá", "Dưới 1 triệu", "1–3 triệu", "Trên 3 triệu"};
        binding.budget.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Giá mỗi khách")
                .setSingleChoiceItems(prices, budget, (d, index) -> {
                    d.dismiss();
                    if (binding == null) return;
                    budget = index;
                    binding.budget.setText(index == 0 ? getString(R.string.cover_budget) : prices[index] + " ▾");
                    applyCategoryAndSearch(binding.etSearch.getText().toString());
                }).show());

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
                if (!q.isEmpty()) selectPlace(q);
                else binding.allPlaces.performClick();
                return true;
            }
            return false;
        });

        binding.etSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleRotation();
                boolean typed = s != null && s.length() > 0;
                binding.btnGlobalSearch.setVisibility(typed ? View.VISIBLE : View.GONE);
                binding.btnGlobalSearch.setContentDescription(getString(R.string.clear_query));
                applyLocalFilter(s == null ? "" : s.toString().trim());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        loadData();
    }

    private final int[] covers = {R.drawable.gs_coast, R.drawable.gs_hoian, R.drawable.gs_dalat, R.drawable.gs_danang};
    private final String[] places = {"Phú Yên", "Hội An", "Đà Lạt", "Đà Nẵng"};
    private static final long COVER_DURATION = 7200L;
    private boolean pausedCover;
    private boolean coverOutside;
    private final android.view.ViewTreeObserver.OnWindowFocusChangeListener coverFocus = focused -> {
        if (binding != null) scheduleRotation();
    };

    private boolean canRotate() {
        return binding != null && isResumed() && !isHidden() && !pausedCover && !coverOutside
                && binding.heroPhoto.hasWindowFocus() && binding.etSearch.length() == 0
                && binding.heroPhoto.getScrollState() == androidx.viewpager2.widget.ViewPager2.SCROLL_STATE_IDLE
                && Motion.ambientAllowed(binding.heroPhoto);
    }

    private final Runnable rotateHighlight = () -> {
        if (!canRotate()) return;
        int page = (binding.heroPhoto.getCurrentItem() + 1) % covers.length;
        binding.heroPhoto.setCurrentItem(page, page != 0);
    };

    private void setCoverMotion(boolean active) {
        binding.heroPhoto.removeCallbacks(rotateHighlight);
        binding.coverTrack.countdown(active ? COVER_DURATION : 0);
        if (active) binding.heroPhoto.postDelayed(rotateHighlight, COVER_DURATION);
        var pages = (androidx.recyclerview.widget.RecyclerView) binding.heroPhoto.getChildAt(0);
        for (int i = 0; i < pages.getChildCount(); i++) {
            var child = pages.getChildAt(i);
            if (child instanceof LivingPhoto)
                ((LivingPhoto)child).setActive(active && pages.getChildAdapterPosition(child) == binding.heroPhoto.getCurrentItem());
        }
    }

    private void scheduleRotation() {
        boolean available = Motion.ambientAllowed(binding.heroPhoto) && binding.etSearch.length() == 0;
        binding.heroCaption.setEnabled(available);
        binding.heroCaption.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,available
                ? (pausedCover ? R.drawable.ic_cover_play : R.drawable.ic_cover_pause) : 0,0);
        binding.heroCaption.setContentDescription(binding.heroCaption.getText() + (available
                ? (pausedCover ? ", tiếp tục chuyển ảnh" : ", tạm dừng chuyển ảnh") : ""));
        setCoverMotion(canRotate());
    }

    @Override public void onResume() {
        super.onResume();
        adapter.refreshFavorites(requireContext());
        showLoading(binding.viewLoading.getVisibility() == View.VISIBLE);
        scheduleRotation();
    }

    @Override public void onPause() {
        setCoverMotion(false);
        stopPulse();
        super.onPause();
    }

    private void openSearch(String query) {
        startActivity(new Intent(requireContext(), GlobalSearchActivity.class).putExtra("query", query));
    }

    private void updateFilterSummary() {
        boolean open = binding.filterBar.getVisibility() == View.VISIBLE;
        binding.refine.setText(open ? "Thu gọn" : "Bộ lọc");
        binding.activeFilters.setVisibility(!open && (budget != 0 || sortMode != 0) ? View.VISIBLE : View.GONE);
        binding.removeBudget.setVisibility(budget != 0 ? View.VISIBLE : View.GONE);
        binding.removeSort.setVisibility(sortMode != 0 ? View.VISIBLE : View.GONE);
        binding.removeBudget.setText(binding.budget.getText().toString().replace(" ▾", ""));
        binding.removeSort.setText(binding.sortCatalog.getText().toString().replace(" ↓", ""));
        binding.removeBudget.setCloseIconContentDescription("Bỏ mức giá");
        binding.removeSort.setCloseIconContentDescription("Bỏ sắp xếp");
    }

    private void clearFilters() {
        budget = 0;
        sortMode = 0;
        binding.sortCatalog.setText(R.string.ui_sort_catalog);
        binding.budget.setText(R.string.cover_budget);
        selectedPlace = null;
        binding.etSearch.setText("");
    }

    private void selectPlace(String name) {
        binding.etSearch.clearFocus();
        androidx.core.view.WindowCompat.getInsetsController(requireActivity().getWindow(), binding.getRoot())
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        if (java.util.Arrays.asList(destinationNames).contains(name)) selectedPlace = name;
        binding.etSearch.setText(name);
        setCoverMotion(false);
        binding.homeScroll.post(() -> {
            if (binding == null) return;
            android.graphics.Rect target = new android.graphics.Rect();
            binding.chipGroupFilter.getDrawingRect(target);
            binding.homeScroll.offsetDescendantRectToMyCoords(binding.chipGroupFilter, target);
            binding.homeScroll.smoothScrollTo(0, Math.max(0, target.top - 8));
        });
    }

    private void updateCover(int position) {
        String[] captions = {"BÌNH MINH TRÊN BIỂN", "ĐÊM PHỐ CỔ", "GIỮA ĐỒI THÔNG", "TRÊN TẦNG MÂY"};
        if (!places[position].contentEquals(binding.heroTitle.getText())) {
            Motion.rise(binding.heroTitle);
            Motion.rise(binding.heroSubtitle);
        }
        binding.heroTitle.setText(places[position]);
        binding.heroSubtitle.setText(captions[position]);
        binding.heroCaption.setText(getString(R.string.cover_position, position + 1, places.length));
        binding.exploreCover.setContentDescription("Khám phá " + places[position]);
    }

    private final androidx.activity.result.ActivityResultLauncher<Intent> mapPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == android.app.Activity.RESULT_OK && result.getData() != null && getActivity() instanceof MainActivity) {
                    String foodCity = result.getData().getStringExtra("foodCity");
                    String name = result.getData().getStringExtra("destination");
                    if (foodCity != null) ((MainActivity) getActivity()).showFoodPlanner(foodCity, name, result.getData().getStringExtra("chosenPlace"));
                    else ((MainActivity) getActivity()).showPlanner(name);
                }
            });

    private void setupHighlights() {
        coverOutside = false;
        updateCover(0);
        binding.coverTrack.show(0, covers.length);
        binding.heroCaption.setOnClickListener(v -> {
            pausedCover = !pausedCover;
            scheduleRotation();
        });
        binding.heroPhoto.getViewTreeObserver().addOnWindowFocusChangeListener(coverFocus);
        binding.homeScroll.setOnScrollChangeListener(
                (androidx.core.widget.NestedScrollView.OnScrollChangeListener) (view, x, y, oldX, oldY) -> {
                    int height = binding.heroPhoto.getHeight();
                    if (Motion.enabled()) binding.heroPhoto.setTranslationY(Math.min(y, height) * .22f);
                    boolean outside = height > 0 && y >= height;
                    if (outside != coverOutside) {
                        coverOutside = outside;
                        scheduleRotation();
                    }
                });
        binding.exploreCover.setOnClickListener(v -> selectPlace(places[binding.heroPhoto.getCurrentItem()]));
        binding.heroPhoto.setOffscreenPageLimit(1);
        if (Motion.enabled()) binding.heroPhoto.setPageTransformer((page, offset) -> {
            // Keep each page inside its own bounds at rest.
            float scale = 1f + .055f * (float) Math.sin(Math.PI * Math.min(1f, Math.abs(offset)));
            page.setPivotX(offset > 0 ? 0f : page.getWidth());
            page.setScaleX(scale);
            page.setScaleY(scale);
        });
        binding.heroPhoto.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            @NonNull @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
                android.widget.ImageView image = new LivingPhoto(parent.getContext());
                image.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
                image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                return new androidx.recyclerview.widget.RecyclerView.ViewHolder(image) {};
            }

            @Override public void onBindViewHolder(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                android.widget.ImageView image = (android.widget.ImageView) holder.itemView;
                ((LivingPhoto)image).setActive(canRotate() && position == binding.heroPhoto.getCurrentItem());
                image.setContentDescription("Xem trải nghiệm tại " + places[position]);
                image.setOnClickListener(v -> selectPlace(places[position]));
                image.setBackgroundColor(0xff124637);
                com.bumptech.glide.Glide.with(image).load(covers[position]).centerCrop().into(image);
            }

            @Override public int getItemCount() { return covers.length; }
        });
        binding.heroPhoto.registerOnPageChangeCallback(new androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            @Override public void onPageScrolled(int position, float offset, int pixels) {
                if (binding != null) binding.coverTrack.show(position + offset, covers.length);
            }
            @Override public void onPageSelected(int position) {
                if (binding == null) return;
                updateCover(position);
                scheduleRotation();
            }
            @Override public void onPageScrollStateChanged(int state) {
                if (binding == null) return;
                if (state == 0) scheduleRotation();
                else setCoverMotion(false);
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
        for (String place : places) available.putIfAbsent(place, null);
        final String[] names = available.keySet().toArray(new String[0]);
        destinationNames = names;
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

    private android.animation.ObjectAnimator pulse;
    private void stopPulse() {
        if (pulse != null) pulse.cancel();
        pulse = null;
        if (binding != null) binding.viewLoading.setAlpha(1f);
    }

    private void showLoading(boolean visible) {
        stopPulse();
        binding.viewLoading.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible || !isResumed() || !Motion.enabled()) return;
        pulse = android.animation.ObjectAnimator.ofFloat(binding.viewLoading,"alpha",1f,.48f);
        pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pulse.setDuration(720);
        pulse.start();
    }

    private void loadData() {
        if (binding == null) return;
        catalogGeneration++;
        if (pendingCatalog != null) pendingCatalog.cancel();
        if (loadedTours != showingTours) {
            loadedItems.clear();
            adapter.submitList(loadedItems);
            binding.loadMore.setVisibility(View.GONE);
            loadedTours = showingTours;
        }
        showLoading(loadedItems.isEmpty());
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
                showLoading(false);

                if (response.isSuccessful() && response.body() != null) {
                    loadedItems.clear();
                    for (CatalogItem it : response.body()) {
                        if (it == null || it.id == null) continue;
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
                showLoading(false);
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
                if (list != null) for (CatalogItem row : list) if (row != null && row.id != null) items.add(row);
            } catch (android.database.sqlite.SQLiteException | com.google.gson.JsonParseException e) {
                android.util.Log.w("Home", "Cannot read catalog cache", e);
            }
            main.post(() -> {
                if (binding == null || generation != catalogGeneration) return;
                binding.swipeRefresh.setRefreshing(false);
                showLoading(false);
                if (items.isEmpty() && loadedItems.isEmpty()) {
                    binding.btnRetry.setText(R.string.action_retry);
                    binding.btnRetry.setOnClickListener(v -> loadData());
                    renderList(items, fallbackMsg);
                    return;
                }
                if (loadedItems.isEmpty()) loadedItems.addAll(items);
                com.google.android.material.snackbar.Snackbar.make(binding.getRoot(), R.string.catalog_cached, com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction(R.string.action_retry, v -> loadData()).show();
                renderLocations();
                applyCategoryAndSearch(binding.etSearch.getText().toString());
            });
        });
    }

    private void applyLocalFilter(String keyword) {
        applyCategoryAndSearch(keyword);
    }

    private void applyCategoryAndSearch(String keyword) {
        String k = ExploreFilters.normalize(keyword);
        String filter = showingTours + ":" + selectedServiceType + ":" + budget + ":" + sortMode + ":" + k;
        if (!currentFilter.equals(filter)) limit = PAGE_SIZE;
        currentFilter = filter;
        List<CatalogItem> filtered = new ArrayList<>();
        for (CatalogItem it : loadedItems) {
            if (!showingTours && selectedServiceType != null) {
                String t = it.type == null ? "" : it.type.trim().toLowerCase(Locale.ROOT);
                if (!t.equals(selectedServiceType)) continue;
            }
            if (!ExploreFilters.withinBudget(it.getPriceValue(), budget)) continue;
            if (!k.isEmpty()) {
                String title = ExploreFilters.normalize(it.getDisplayTitle());
                String dest = ExploreFilters.normalize(it.destination);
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
        boolean filters = !k.isEmpty() || budget != 0 || sortMode != 0;
        updateFilterSummary();
        binding.resetFilters.setVisibility(filters ? View.VISIBLE : View.GONE);
        String title = showingTours ? "Tour xanh" : selectedServiceType == null ? "Dịch vụ" : "Lưu trú";
        if (!k.isEmpty()) title = keyword.trim();
        binding.resultTitle.setText(getString(R.string.results_count, title, filtered.size()));
        binding.expandSearch.setVisibility(!k.isEmpty() && !filtered.isEmpty() ? View.VISIBLE : View.GONE);
        String tripPlace = selectedDestination();
        binding.planPlace.setVisibility(tripPlace != null ? View.VISIBLE : View.GONE);
        if (tripPlace != null) binding.planPlace.setText("Lên lịch đi " + tripPlace + " cùng AI");
        if (budget != 0 && filtered.isEmpty()) emptyMsg = "Không có kết quả trong mức giá này.";
        binding.btnRetry.setText(!k.isEmpty() ? R.string.expand_search : budget != 0 ? R.string.clear_filters : R.string.action_retry);
        binding.btnRetry.setOnClickListener(v -> {
            if (!k.isEmpty()) openSearch(keyword);
            else if (budget != 0) clearFilters();
            else loadData();
        });
        renderList(filtered, emptyMsg);
    }

    private void renderList(List<CatalogItem> list, String emptyMsg) {
        adapter.submitList(list.subList(0, Math.min(limit, list.size())));
        binding.loadMore.setVisibility(list.size() > limit ? View.VISIBLE : View.GONE);
        if (list.size() > limit) binding.loadMore.setText(getString(R.string.catalog_more, Math.min(PAGE_SIZE, list.size() - limit), list.size() - limit));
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
        stopPulse();
        binding.heroPhoto.getViewTreeObserver().removeOnWindowFocusChangeListener(coverFocus);
        setCoverMotion(false);
        binding.homeScroll.setOnScrollChangeListener((androidx.core.widget.NestedScrollView.OnScrollChangeListener) null);
        super.onDestroyView();
        binding = null;
    }
}
