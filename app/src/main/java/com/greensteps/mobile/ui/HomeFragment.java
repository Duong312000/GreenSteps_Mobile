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
    private final java.util.Map<Boolean,List<CatalogItem>> warmCatalog = new java.util.HashMap<>();
    private boolean cachedPreview;
    private int restoreY = -1;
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
        if (savedInstanceState != null) {
            budget=savedInstanceState.getInt("catalogBudget"); sortMode=savedInstanceState.getInt("catalogSort");
            showingTours=savedInstanceState.getBoolean("catalogTours",true);
            selectedServiceType=savedInstanceState.getString("catalogType");
            selectedPlace=savedInstanceState.getString("catalogPlace");
            restoreY=savedInstanceState.getInt("catalogScroll",-1);
            String query=savedInstanceState.getString("catalogQuery", "");
            binding.etSearch.setText(query);
            binding.chipGroupFilter.check(showingTours?R.id.chipTours:"stay".equals(selectedServiceType)?R.id.chipStay:R.id.chipServices);
            binding.filterBar.setVisibility(savedInstanceState.getBoolean("catalogFilters")?View.VISIBLE:View.GONE);
            currentFilter=showingTours+":"+selectedServiceType+":"+budget+":"+sortMode+":"+ExploreFilters.normalize(query);
            limit=savedInstanceState.getInt("catalogLimit", PAGE_SIZE);
        }

        adapter = new CatalogAdapter((item, photo) -> {
            EnvironmentTheme associated=EnvironmentVisuals.resolveItem(requireContext(),item);
            if(associated!=null){
                applyTheme(associated,true);
                viewedTheme=associated;viewedAt=android.os.SystemClock.elapsedRealtime();
            }
            if (requireActivity() instanceof MainActivity) ((MainActivity) requireActivity()).remember(item);
            Motion.openDetail(requireActivity(), item, photo);
        });

        binding.rvCatalog.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 2));
        binding.rvCatalog.setAdapter(adapter);
        // The card photo and reveal animations already supply motion; avoid a second grid reflow animation.
        binding.rvCatalog.setItemAnimator(null);
        binding.browseCatalog.setOnClickListener(v -> openFullCatalog());
        binding.catalogNotice.setOnClickListener(v->{if(!catalogLoading)loadData();});
        binding.loadMore.setOnClickListener(v -> {
            limit += PAGE_SIZE;
            applyCategoryAndSearch(binding.etSearch.getText().toString());
        });
        String[] options = {"Mặc định", "Giá thấp trước", "Giá cao trước", "Đánh giá cao"};
        if(sortMode>0&&sortMode<options.length)binding.sortCatalog.setText(options[sortMode]);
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
        binding.btnNewTripExplore.setOnClickListener(v -> ((MainActivity) requireActivity()).openNewTripFromExplore());

        setupHighlights();
        renderLocations();
        binding.resetFilters.setOnClickListener(v -> clearFilters());
        binding.planPlace.setOnClickListener(v -> ((MainActivity)requireActivity()).showPlanner());
        String[] prices = {"Mọi mức giá", "Dưới 1 triệu", "1–3 triệu", "Trên 3 triệu"};
        if(budget>0&&budget<prices.length)binding.budget.setText(prices[budget]);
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
                if (!q.isEmpty()) {
                    binding.heroPhoto.removeCallbacks(resolveSearchTheme);
                    resolveSearchTheme.run();
                    selectPlace(q);
                }
                else binding.allPlaces.performClick();
                return true;
            }
            return false;
        });

        setupStickySearch();
        syncStickyQuery(binding.etSearch.getText().toString());
        binding.etSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                syncStickyQuery(s==null?"":s.toString());
                lastResolvedQuery="";
                binding.heroPhoto.removeCallbacks(resolveSearchTheme);
                binding.heroPhoto.postDelayed(resolveSearchTheme,900L);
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

    private boolean syncingSticky,stickyShown,catalogLoading;
    private void setupStickySearch(){
        binding.etStickySearch.setText(binding.etSearch.getText());
        binding.etStickySearch.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                if(binding==null||syncingSticky)return;
                String q=s==null?"":s.toString();binding.stickyClear.setVisibility(q.isEmpty()?View.GONE:View.VISIBLE);
                if(!q.contentEquals(binding.etSearch.getText())){syncingSticky=true;binding.etSearch.setText(q);syncingSticky=false;}
            }
            @Override public void afterTextChanged(android.text.Editable s){}
        });
        binding.stickyClear.setOnClickListener(v->binding.etStickySearch.setText(""));
        binding.etStickySearch.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH)return false;
            String q=binding.etStickySearch.getText().toString().trim();
            binding.heroPhoto.removeCallbacks(resolveSearchTheme);resolveSearchTheme.run();
            selectPlace(q);binding.etStickySearch.clearFocus();scrollCatalog(binding.chipGroupFilter);return true;
        });
        binding.stickyFilter.setOnClickListener(v->{
            binding.etStickySearch.clearFocus();androidx.core.view.WindowCompat.getInsetsController(requireActivity().getWindow(),binding.getRoot()).hide(androidx.core.view.WindowInsetsCompat.Type.ime());
            if(binding.filterBar.getVisibility()!=View.VISIBLE)binding.refine.performClick();
            binding.homeScroll.post(()->{if(binding!=null)scrollCatalog(binding.filterBar);});
        });
        binding.etStickySearch.setOnFocusChangeListener((v,focused)->{if(!focused)updateStickySearch();});
        updateStickySearch();
    }
    private void syncStickyQuery(String q){
        if(binding==null||syncingSticky)return;
        syncingSticky=true;if(!q.contentEquals(binding.etStickySearch.getText())){binding.etStickySearch.setText(q);binding.etStickySearch.setSelection(q.length());}binding.stickyClear.setVisibility(q.isEmpty()?View.GONE:View.VISIBLE);syncingSticky=false;
    }
    private int stickyClearance(){return Math.max(binding.stickySearchBar.getHeight(),Math.round(58*getResources().getDisplayMetrics().density))+Math.round(8*getResources().getDisplayMetrics().density);}
    private void scrollCatalog(View target){if(binding==null||target==null)return;android.graphics.Rect area=new android.graphics.Rect();target.getDrawingRect(area);binding.homeScroll.offsetDescendantRectToMyCoords(target,area);int y=Math.max(0,area.top-stickyClearance());if(Motion.enabled())binding.homeScroll.smoothScrollTo(0,y);else binding.homeScroll.scrollTo(0,y);}
    private void updateStickySearch(){
        if(binding==null||!isAdded()||binding.etSearch.getHeight()==0)return;
        int[] field=new int[2],root=new int[2];binding.etSearch.getLocationOnScreen(field);binding.getRoot().getLocationOnScreen(root);
        boolean before=field[1]<=root[1]+Math.round(6*getResources().getDisplayMetrics().density);
        var wi=androidx.core.view.ViewCompat.getRootWindowInsets(binding.getRoot());boolean keyboard=wi!=null&&wi.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
        if(!before&&binding.etStickySearch.hasFocus()&&!keyboard)binding.etStickySearch.clearFocus();
        boolean show=(before&&!(keyboard&&binding.etSearch.hasFocus()))||(keyboard&&binding.etStickySearch.hasFocus());if(show==stickyShown)return;
        stickyShown=show;View bar=binding.stickySearchBar;bar.animate().cancel();
        if(show){bar.setVisibility(View.VISIBLE);bar.setAlpha(1f);bar.setTranslationY(0);if(Motion.enabled()){bar.setAlpha(0);bar.setTranslationY(-8*getResources().getDisplayMetrics().density);bar.animate().alpha(1).translationY(0).setDuration(175).start();}}
        else if(Motion.enabled()){bar.animate().alpha(0).translationY(-8*getResources().getDisplayMetrics().density).setDuration(140).withEndAction(()->{if(binding!=null&&!stickyShown){bar.setVisibility(View.GONE);bar.setAlpha(1);bar.setTranslationY(0);}}).start();}else bar.setVisibility(View.GONE);
    }
    private final int[] covers={R.drawable.gs_coast,R.drawable.gs_hoian,R.drawable.gs_dalat,R.drawable.gs_danang};
    private final String[] places={"Phú Yên","Hội An","Đà Lạt","Đà Nẵng"};
    private static final long BANNER_DURATION=7200L; // banner only, never a theme timer
    private EnvironmentTheme displayedTheme;
    private EnvironmentTheme pendingBrowseTheme,viewedTheme;
    private java.util.List<CatalogItem> lastSearchResults=java.util.Collections.emptyList();
    private EnvironmentVisuals.Profile appliedPalette;
    private EnvironmentWorldDrawable worldHeader;
    private int compositionKind=-1;
    private long forestRevealUntil;
    private final Runnable showForestReveal=new Runnable(){
        @Override public void run(){
            if(binding==null||displayedTheme!=EnvironmentTheme.FOREST||!isResumed()||android.os.SystemClock.elapsedRealtime()>forestRevealUntil)return;
            var insets=androidx.core.view.ViewCompat.getRootWindowInsets(binding.getRoot());
            android.graphics.Rect visible=new android.graphics.Rect();
            if((insets==null||!insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()))&&binding.editorialFeed.getLocalVisibleRect(visible)&&visible.height()>=96*getResources().getDisplayMetrics().density){
                ForestReveal.play(binding.editorialFeed);return;
            }
            binding.editorialFeed.postDelayed(this,130);
        }
    };
    private String lastFilteredQuery="";
    private String lastResolvedQuery="";
    private final java.util.HashSet<String> browseEvidence=new java.util.HashSet<>();
    private android.animation.ValueAnimator paletteAnimator;
    private final Runnable resolveSearchTheme=()->{
        if(binding==null||!isResumed()||isHidden())return;
        String query=binding.etSearch.getText().toString().trim();
        if(query.isEmpty()){lastResolvedQuery="";return;}
        if(!query.equals(lastFilteredQuery)||query.equals(lastResolvedQuery))return;
        if(lastSearchResults.isEmpty())return;
        lastResolvedQuery=query;
        EnvironmentTheme resolved=EnvironmentVisuals.searchTheme(requireContext(),query,lastSearchResults);
        if(resolved!=null)applyTheme(resolved,true);
    };
    private long viewedAt;
    private final Runnable inferVisibleTheme=()->{
        if(binding==null||!isResumed()||isHidden()||!EnvironmentVisuals.autoEnabled(requireContext())||!this.coverOutside||EnvironmentTheme.detect(binding.etSearch.getText().toString())!=null)return;
        android.graphics.Rect visible=new android.graphics.Rect();
        if(!binding.homeScroll.getGlobalVisibleRect(visible))return;
        java.util.ArrayList<CatalogItem> candidates=new java.util.ArrayList<>();
        java.util.HashSet<Integer> positions=new java.util.HashSet<>();
        for(int i=0;i<binding.rvCatalog.getChildCount();i++){
            View child=binding.rvCatalog.getChildAt(i);
            android.graphics.Rect bounds=new android.graphics.Rect();
            if(!child.getGlobalVisibleRect(bounds)||!android.graphics.Rect.intersects(visible,bounds)
                    ||bounds.height()<Math.max(60,child.getHeight()/3))continue;
            int position=binding.rvCatalog.getChildAdapterPosition(child);
            CatalogItem item=adapter.itemAt(position);
            if(item!=null&&positions.add(position))candidates.add(item);
        }
        EnvironmentTheme likely=EnvironmentVisuals.dominant(candidates);
        if(likely==null){pendingBrowseTheme=null;browseEvidence.clear();return;}
        if(pendingBrowseTheme!=likely){pendingBrowseTheme=likely;browseEvidence.clear();}
        int before=browseEvidence.size();
        for(CatalogItem candidate:candidates)if(EnvironmentVisuals.ofItem(candidate)==likely&&candidate.id!=null)browseEvidence.add(candidate.id.toString());
        if(browseEvidence.size()>before)EnvironmentVisuals.recordInterest(requireContext(),likely,1,false);
        // Only a deliberate subsequent navigation action consumes accumulated browsing evidence.
        if(before<3&&browseEvidence.size()>=3)EnvironmentVisuals.recordInterest(requireContext(),likely,2,false);
    };
    /** Browsing itself never changes the environment; a subsequent deliberate navigation may consume enough evidence. */
    EnvironmentTheme consumeBrowseTheme(){
        EnvironmentTheme next=binding!=null&&binding.etSearch.length()==0&&browseEvidence.size()>=3?pendingBrowseTheme:null;
        pendingBrowseTheme=null;browseEvidence.clear();return next;
    }
    private boolean pausedCover;
    private boolean coverOutside;
    private final android.view.ViewTreeObserver.OnWindowFocusChangeListener coverFocus = focused -> {
        if (binding != null) scheduleRotation();
    };

    private boolean canAnimateBackdrop() {
        return binding != null && isResumed() && !isHidden() && !pausedCover && !coverOutside
                && binding.heroPhoto.hasWindowFocus() && Motion.ambientAllowed(binding.heroPhoto);
    }
    private boolean canRotateBanner(){return canAnimateBackdrop() && binding.homeScroll.getScrollY()==0 && binding.etSearch.length()==0
            && binding.heroPhoto.getScrollState()==androidx.viewpager2.widget.ViewPager2.SCROLL_STATE_IDLE;}
    private final Runnable rotateBanner=()->{
        if(!canRotateBanner())return;
        int page=(binding.heroPhoto.getCurrentItem()+1)%covers.length;
        binding.heroPhoto.setCurrentItem(page,page!=0);
    };
    private void setCoverMotion(boolean active) {
        if(binding==null)return;
        binding.heroPhoto.removeCallbacks(rotateBanner);
        binding.coverTrack.countdown(active&&canRotateBanner()?BANNER_DURATION:0);
        if(active&&canRotateBanner())binding.heroPhoto.postDelayed(rotateBanner,BANNER_DURATION);
        binding.lobbyBackdrop.setActive(active&&!coverOutside);
    }
    void onBootMotionReady(){if(binding!=null)scheduleRotation();}

    private void scheduleRotation() {
        if(binding==null)return;
        boolean available=Motion.ambientAllowed(binding.heroPhoto);
        binding.heroCaption.setEnabled(available);
        binding.heroCaption.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,available
                ?(pausedCover?R.drawable.ic_cover_play:R.drawable.ic_cover_pause):0,0);
        binding.heroCaption.setContentDescription(binding.heroCaption.getText()+(available
                ?(pausedCover?", tiếp tục banner":", tạm dừng banner"):""));
        setCoverMotion(canAnimateBackdrop());
    }

    /** Explicit environment context is independent from the destination banner. */
    private void applyTheme(EnvironmentTheme theme,boolean intentional){
        if(theme==null||binding==null||(intentional&&!EnvironmentVisuals.autoEnabled(requireContext())))return;
        if(intentional)EnvironmentVisuals.interest(requireContext(),theme);
        if(displayedTheme==theme)return;
        EnvironmentVisuals.Profile palette=EnvironmentVisuals.profile(theme);
        displayedTheme=theme;
        EnvironmentVisuals.observed(requireContext(),theme);
        binding.environmentIndicator.setText("Không gian · "+theme.label);
        EnvironmentVisuals.Profile before=appliedPalette;
        appliedPalette=palette;
        // Only texture and colors transition; never translate or relayout the catalog.
        if(paletteAnimator!=null)paletteAnimator.cancel();
        if(before!=null&&before!=palette&&Motion.ambientAllowed(binding.getRoot())){
            paletteAnimator=android.animation.ValueAnimator.ofFloat(0f,1f);
            paletteAnimator.setDuration(700);
            paletteAnimator.setInterpolator(new android.view.animation.DecelerateInterpolator());
            paletteAnimator.addUpdateListener(a->{if(binding!=null)drawThemePalette(before,palette,(float)a.getAnimatedValue());});
            paletteAnimator.start();
        }else drawThemePalette(palette,palette,1f);
    }

    @Override public void onResume() {
        super.onResume();
        if(viewedTheme!=null&&viewedAt>0){
            if(android.os.SystemClock.elapsedRealtime()-viewedAt>=7000L)
                EnvironmentVisuals.recordInterest(requireContext(),viewedTheme,2,true);
            viewedTheme=null;viewedAt=0;
        }
        if(displayedTheme!=EnvironmentVisuals.last(requireContext()))applyTheme(EnvironmentVisuals.last(requireContext()),false);
        adapter.refreshFavorites(requireContext());
        showLoading(binding.viewLoading.getVisibility() == View.VISIBLE);
        scheduleRotation();
    }

    @Override public void onPause() {
        setCoverMotion(false);
        stopPulse();
        super.onPause();
    }

    private void openFullCatalog() {
        int category=showingTours?1:"stay".equals(selectedServiceType)?3:2;
        startActivity(new Intent(requireContext(),GlobalSearchActivity.class)
                .putExtra("browse_catalog",true).putExtra("catalog_type",category)
                .putExtra("catalog_price",budget).putExtra("catalog_sort",sortMode)
                .putExtra("query",binding.etSearch.getText().toString().trim()));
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
        binding.etSearch.clearFocus();binding.etStickySearch.clearFocus();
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
            binding.homeScroll.smoothScrollTo(0, Math.max(0, target.top - stickyClearance()));
        });
    }

    private void updateCover(int position) {
        if(position<0||position>=covers.length)return;
        String[] captions={"BÌNH MINH TRÊN BIỂN","ĐÊM PHỐ CỔ","GIỮA ĐỒI THÔNG","TRÊN TẦNG MÂY"};
        if(!places[position].contentEquals(binding.heroTitle.getText())){
            Motion.rise(binding.heroTitle);Motion.rise(binding.heroSubtitle);
        }
        // Preserve the original, independently swipable destination photographs.
        // Crucially this never reads, writes, or changes the active environment.
        binding.lobbyBackdrop.setBannerScene(covers[position]);
        binding.heroTitle.setText(places[position]);
        binding.heroSubtitle.setText(captions[position]);
        binding.heroCaption.setText(getString(R.string.cover_position,position+1,covers.length));
        binding.exploreCover.setContentDescription("Khám phá "+places[position]);
    }

    private int nightSafeInk(int ink,int accent){
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return night?accent:ink;
    }
    private void drawThemePalette(EnvironmentVisuals.Profile previous,EnvironmentVisuals.Profile next,float f){
        if(binding!=null)binding.lobbySection.setSeamBlend(previous.pattern(),next.pattern(),f);
        if(binding==null)return;
        int accent=androidx.core.graphics.ColorUtils.blendARGB(previous.accent(),next.accent(),f);
        int ink=androidx.core.graphics.ColorUtils.blendARGB(previous.ink(),next.ink(),f);
        int soft=androidx.core.graphics.ColorUtils.blendARGB(previous.soft(),next.soft(),f);
        EnvironmentVisuals.World world=EnvironmentVisuals.world(next);
        EnvironmentVisuals.Composition design=EnvironmentVisuals.composition(next);
        if(compositionKind!=next.pattern()){
            compositionKind=next.pattern();float dp=getResources().getDisplayMetrics().density;
            binding.environmentHeaderFrame.setVisibility(design.headerDp()>0?View.VISIBLE:View.GONE); binding.environmentHeaderFrame.setMinimumHeight(Math.round(design.headerDp()*dp));
            binding.forestFoliage.setVisibility(compositionKind==2?View.VISIBLE:View.GONE);
            // Sea is an ambient surface, never a separate ornamental header.
            binding.oceanWave.setVisibility(design.seamDp()>0?View.VISIBLE:View.GONE);
            if(design.seamDp()>0){ViewGroup.LayoutParams lp=binding.oceanWave.getLayoutParams();lp.height=Math.round(design.seamDp()*dp);binding.oceanWave.setLayoutParams(lp);}
            binding.oceanWave.theme(next);
            int gravity=design.centered()?android.view.Gravity.CENTER:android.view.Gravity.START;
            binding.environmentHeading.setGravity(gravity);binding.environmentIndicator.setGravity(gravity);
            binding.environmentHeading.setTextSize(compositionKind==2?24f:22f);
            binding.environmentHeader.setPaddingRelative(0,Math.round(16*dp),Math.round(design.rightInsetDp()*dp),Math.round(10*dp));
            binding.editorialFeed.setPadding(binding.editorialFeed.getPaddingLeft(),0,binding.editorialFeed.getPaddingRight(),binding.editorialFeed.getPaddingBottom());
        }
        if(worldHeader==null){worldHeader=new EnvironmentWorldDrawable(binding.environmentHeaderFrame,true,true,previous);binding.environmentHeaderFrame.setBackground(worldHeader);}
        worldHeader.change(next,f);
        binding.environmentHeading.setTextColor(0xfff4fcfb);
        binding.environmentIndicator.setTextColor(world.text());
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        binding.refine.setTextColor(night?accent:ink);
        int[][] state={{android.R.attr.state_checked},{}};
        int off=night?world.darkPaper():world.paper();
        int text=night?0xffe8eee9:requireContext().getColor(com.greensteps.mobile.R.color.gs_text_primary);
        for(int i=0;i<binding.chipGroupFilter.getChildCount();i++) {
            View child=binding.chipGroupFilter.getChildAt(i);
            if(child instanceof com.google.android.material.chip.Chip){
                var chip=(com.google.android.material.chip.Chip)child;
                chip.setChipBackgroundColor(new android.content.res.ColorStateList(state,new int[]{night?world.darkOutline():soft,off}));
                chip.setTextColor(new android.content.res.ColorStateList(state,new int[]{night?accent:ink,text}));
            }
        }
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

    void alignBackdrop(boolean animate){
        if(binding==null||!isAdded()||isHidden())return;
        if(getActivity() instanceof MainActivity host)host.alignHomeBackdrop(binding.lobbySection,animate);
    }
    private void setupHighlights() {
        coverOutside = false;
        EnvironmentTheme initialTheme=EnvironmentVisuals.entry(requireContext());
        applyTheme(initialTheme,false);
        int initial=0;
        // The banner surface now scrolls inside its own measured container.
        binding.coverTrack.show(initial, covers.length);
        binding.heroCaption.setOnClickListener(v -> {
            pausedCover = !pausedCover;
            scheduleRotation();
        });
        binding.heroPhoto.getViewTreeObserver().addOnWindowFocusChangeListener(coverFocus);
        binding.lobbySection.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->alignBackdrop(false));
        binding.lobbySection.post(()->{alignBackdrop(false);updateStickySearch();});
        binding.homeScroll.setOnScrollChangeListener(
                (androidx.core.widget.NestedScrollView.OnScrollChangeListener) (view, x, y, oldX, oldY) -> {
                    alignBackdrop(false);updateStickySearch();
                    int height = binding.heroPhoto.getHeight();
                    binding.lobbyBackdrop.setScrollDepth(0f); if((y==0)!=(oldY==0))scheduleRotation();
                    // The scroll viewport clips the anchored banner naturally.
                    view.removeCallbacks(inferVisibleTheme);
                    if(Math.abs(y-oldY)>4)view.postDelayed(inferVisibleTheme,750L);
                    boolean outside = height > 0 && y >= height;
                    if (outside != coverOutside) {
                        coverOutside = outside;
                        if(!outside) pendingBrowseTheme=null;
                        scheduleRotation();
                    }
                });
        binding.exploreCover.setOnClickListener(v -> selectPlace(places[binding.heroPhoto.getCurrentItem()]));
        binding.heroPhoto.setOffscreenPageLimit(1);
        binding.heroPhoto.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        // ViewPager is only the gesture layer; an anchored GPU scene
        // behind the entire lobby cross-fades to the selected real photograph.
        binding.heroPhoto.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            @NonNull @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
                View surface = new View(parent.getContext());
                surface.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
                surface.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                return new androidx.recyclerview.widget.RecyclerView.ViewHolder(surface) {};
            }

            @Override public void onBindViewHolder(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                holder.itemView.setContentDescription("Xem trải nghiệm tại " + places[position]);
                holder.itemView.setOnClickListener(v -> selectPlace(places[position]));
            }

            @Override public int getItemCount() { return covers.length; }
        });
        binding.heroPhoto.setCurrentItem(initial,false);
        updateCover(initial);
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
        if (binding != null) {scheduleRotation();if(!hidden)binding.lobbySection.post(()->alignBackdrop(true));}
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
        // Each CatalogSkeleton renders its own gentle shimmer; no competing list-wide alpha pulse.
    }

    private void loadData() {
        if (binding == null) return;
        catalogGeneration++;catalogLoading=true;cachedPreview=false;
        binding.catalogNotice.setVisibility(View.GONE);
        if (pendingCatalog != null) pendingCatalog.cancel();
        if (loadedTours != showingTours) {
            loadedItems.clear();
            List<CatalogItem> warm=warmCatalog.get(showingTours);
            if(warm!=null)loadedItems.addAll(warm);
            if(loadedItems.isEmpty())adapter.submitList(loadedItems);
            binding.loadMore.setVisibility(View.GONE);
            loadedTours = showingTours;
        }
        showLoading(loadedItems.isEmpty());
        binding.viewEmpty.setVisibility(View.GONE);
        if(!loadedItems.isEmpty())applyCategoryAndSearch(binding.etSearch.getText().toString());

        if (!NetworkMonitorReceiver.isConnected(requireContext())) {
            loadFromCache("Không có mạng và chưa có dữ liệu lưu đệm.");
            return;
        }

        if(loadedItems.isEmpty()) loadCachePreview(catalogGeneration,showingTours);
        Call<List<CatalogItem>> call = showingTours
                ? ApiClient.get(requireContext()).getTours()
                : ApiClient.get(requireContext()).getServices();

        pendingCatalog = call;
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CatalogItem>> call, @NonNull Response<List<CatalogItem>> response) {
                if (binding == null || call != pendingCatalog || call.isCanceled()) return;
                binding.swipeRefresh.setRefreshing(false);
                if (response.isSuccessful() && response.body() != null) { catalogLoading=false;
                    loadedItems.clear();
                    for (CatalogItem it : response.body()) {
                        if (it == null || it.id == null) continue;
                        it.isTour = showingTours;
                        loadedItems.add(it);
                    }
                    android.util.Log.i("GreenStepsCatalog","Public catalog loaded count="+loadedItems.size()+" tours="+showingTours);
                    cachedPreview=false; binding.catalogNotice.setVisibility(View.GONE);
                    warmCatalog.put(showingTours,new ArrayList<>(loadedItems));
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
                    android.util.Log.w("GreenStepsCatalog","Catalog HTTP "+response.code());
                    loadFromCache("Không tải được dữ liệu từ máy chủ.");
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<CatalogItem>> call, @NonNull Throwable t) {
                if (binding == null || call != pendingCatalog || call.isCanceled()) return;
                binding.swipeRefresh.setRefreshing(false);
                android.util.Log.w("GreenStepsCatalog","Catalog fetch failed: "+t.getClass().getSimpleName());
                loadFromCache("Lỗi kết nối máy chủ. Chạm Thử lại.");
            }
        });
    }

    /** Show local results immediately, without replacing an already completed network response. */
    private void loadCachePreview(int generation, boolean tours) {
        GreenStepsDbHelper cache=dbHelper;
        CACHE_IO.execute(()->{
            List<CatalogItem> items=readCatalogCache(cache,tours);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                if(binding==null||generation!=catalogGeneration||!catalogLoading||!loadedItems.isEmpty()||items.isEmpty())return;
                loadedItems.addAll(items); warmCatalog.put(tours,new ArrayList<>(items)); cachedPreview=true;
                binding.catalogNotice.setText(R.string.catalog_updating);
                binding.catalogNotice.setVisibility(View.VISIBLE);
                renderLocations();applyCategoryAndSearch(binding.etSearch.getText().toString());
            });
        });
    }

    private List<CatalogItem> readCatalogCache(GreenStepsDbHelper cache,boolean tours) {
        List<CatalogItem> items=new ArrayList<>();
        try {
            Type type=new TypeToken<List<CatalogItem>>(){}.getType();
            List<CatalogItem> list=gson.fromJson(cache.getJson(tours?GreenStepsDbHelper.KEY_TOURS:GreenStepsDbHelper.KEY_SERVICES),type);
            if(list!=null)for(CatalogItem row:list)if(row!=null&&row.id!=null){row.isTour=tours;items.add(row);}
        }catch(android.database.sqlite.SQLiteException|com.google.gson.JsonParseException e){android.util.Log.w("Home","Cannot read catalog cache",e);}
        return items;
    }

    private void loadFromCache(String fallbackMsg) {
        if (binding == null) return;
        int generation = catalogGeneration;
        boolean tours=showingTours;
        GreenStepsDbHelper cache = dbHelper;
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        CACHE_IO.execute(() -> {
            List<CatalogItem> items=readCatalogCache(cache,tours);
            main.post(() -> {
                if (binding == null || generation != catalogGeneration) return;
                binding.swipeRefresh.setRefreshing(false);
                catalogLoading=false;
                if (items.isEmpty() && loadedItems.isEmpty()) {
                    binding.emptyTitle.setText(NetworkMonitorReceiver.isConnected(requireContext())?R.string.catalog_unavailable:R.string.catalog_offline);
                    binding.catalogNotice.setVisibility(View.GONE);
                    binding.btnRetry.setText(R.string.action_retry);
                    binding.btnRetry.setOnClickListener(v -> loadData());
                    renderList(items, fallbackMsg);
                    return;
                }
                if (loadedItems.isEmpty()) loadedItems.addAll(items);
                warmCatalog.put(tours,new ArrayList<>(loadedItems)); cachedPreview=true;
                binding.catalogNotice.setText("Đang xem dữ liệu đã lưu. Chạm để tải lại.");
                binding.catalogNotice.setVisibility(View.VISIBLE);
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
                if(!EnvironmentVisuals.matches(it,keyword))continue;
            }
            filtered.add(it);
        }
        lastSearchResults=new ArrayList<>(filtered);
        lastFilteredQuery=keyword.trim();
        if(!lastFilteredQuery.isEmpty()&&!lastSearchResults.isEmpty()&&!lastFilteredQuery.equals(lastResolvedQuery)){binding.heroPhoto.removeCallbacks(resolveSearchTheme);binding.heroPhoto.postDelayed(resolveSearchTheme,900L);}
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
        binding.emptyTitle.setText(R.string.catalog_no_matches);
        renderList(filtered, emptyMsg);
    }

    private void renderList(List<CatalogItem> list, String emptyMsg) {
        if(catalogLoading&&loadedItems.isEmpty()){binding.viewEmpty.setVisibility(View.GONE);return;}
        adapter.submitList(list.subList(0, Math.min(limit, list.size())));
        if(restoreY>=0 && !list.isEmpty()){
            int y=restoreY;restoreY=-1;
            binding.homeScroll.post(()->{if(binding!=null)binding.homeScroll.scrollTo(0,y);});
        }
        // Warm only the next two images, not the entire catalog.
        if(!cachedPreview&&isResumed()&&!list.isEmpty()){
            int size=(int)(getResources().getDisplayMetrics().widthPixels*.44f);
            for(int i=Math.min(limit,list.size());i<Math.min(limit+2,list.size());i++){
                String image=list.get(i).getDisplayImage();
                if(image!=null&&!image.isEmpty())com.bumptech.glide.Glide.with(this).load(image).centerCrop().preload(size,size);
            }
        }
        showLoading(false);
        binding.browseCatalog.setVisibility(list.isEmpty()?View.GONE:View.VISIBLE);
        binding.browseCatalog.setText("Tất cả");
        binding.browseCatalog.setContentDescription("Xem danh sách sản phẩm đầy đủ");
        binding.loadMore.setVisibility(list.size() > limit ? View.VISIBLE : View.GONE);
        if (list.size() > limit) binding.loadMore.setText(getString(R.string.catalog_more, Math.min(PAGE_SIZE, list.size() - limit), list.size() - limit));
        if (list.isEmpty()) {
            binding.tvEmptyMsg.setText(emptyMsg);
            boolean wasHidden=binding.viewEmpty.getVisibility()!=View.VISIBLE;
            binding.viewEmpty.setVisibility(View.VISIBLE);
            if(wasHidden)Motion.rise(binding.viewEmpty);
        } else {
            binding.viewEmpty.setVisibility(View.GONE);
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("catalogBudget",budget);out.putInt("catalogSort",sortMode);out.putBoolean("catalogTours",showingTours);
        out.putString("catalogType",selectedServiceType);out.putString("catalogPlace",selectedPlace);out.putInt("catalogLimit",limit);
        if(binding!=null){out.putString("catalogQuery",binding.etSearch.getText().toString());out.putInt("catalogScroll",binding.homeScroll.getScrollY());out.putBoolean("catalogFilters",binding.filterBar.getVisibility()==View.VISIBLE);}
    }

    @Override
    public void onDestroyView() {
        catalogGeneration++;
        if (pendingCatalog != null) pendingCatalog.cancel();
        stopPulse();
        binding.heroPhoto.getViewTreeObserver().removeOnWindowFocusChangeListener(coverFocus);
        setCoverMotion(false);
        binding.homeScroll.removeCallbacks(inferVisibleTheme);
        binding.heroPhoto.removeCallbacks(resolveSearchTheme);
        if(paletteAnimator!=null)paletteAnimator.cancel();
        binding.homeScroll.setOnScrollChangeListener((androidx.core.widget.NestedScrollView.OnScrollChangeListener) null);
        super.onDestroyView();
        binding.editorialFeed.removeCallbacks(showForestReveal);
        worldHeader=null;compositionKind=-1;
        binding = null;
    }
}
