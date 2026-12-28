package com.greensteps.mobile.ui;

import android.Manifest;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.greensteps.mobile.R;
import com.greensteps.mobile.databinding.ActivityMainBinding;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import com.greensteps.mobile.util.NotificationHelper;

public class MainActivity extends AppCompatActivity implements NetworkMonitorReceiver.Listener {

    private ActivityMainBinding binding;
    private final java.util.List<com.greensteps.mobile.data.model.CatalogItem> recent = new java.util.ArrayList<>();

    void remember(com.greensteps.mobile.data.model.CatalogItem item) {
        if (item.id == null) return;
        recent.removeIf(previous -> previous.isTour == item.isTour && item.id.equals(previous.id));
        recent.add(0, item);
        if (recent.size() > 6) recent.remove(6);
    }

    java.util.List<com.greensteps.mobile.data.model.CatalogItem> recentItems() {
        return new java.util.ArrayList<>(recent);
    }

    void clearRecent() { recent.clear(); }
    private NetworkMonitorReceiver networkReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.beginResponsiveBoot();
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyBottomInset(binding.bottomNav);
        // Top protection belongs to the common root: the offline notice is just
        // above the viewport and must never enter the status bar/cutout.
        final View rootView=binding.getRoot(), viewport=binding.worldViewport, banner=binding.tvOfflineBanner;
        final int rootLeft=rootView.getPaddingLeft(),rootTop=rootView.getPaddingTop(),
                rootRight=rootView.getPaddingRight(),rootBottom=rootView.getPaddingBottom();
        final int viewportLeft=viewport.getPaddingLeft(),viewportTop=viewport.getPaddingTop(),
                viewportRight=viewport.getPaddingRight(),viewportBottom=viewport.getPaddingBottom();
        final int bannerLeft=banner.getPaddingLeft(),bannerTop=banner.getPaddingTop(),
                bannerRight=banner.getPaddingRight(),bannerBottom=banner.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootView,(root,insets)->{
            int safeType=androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    |androidx.core.view.WindowInsetsCompat.Type.displayCutout();
            androidx.core.graphics.Insets safe=insets.getInsets(safeType);
            int ime=androidx.core.view.WindowInsetsCompat.Type.ime();
            boolean typing=insets.isVisible(ime);
            binding.bottomNav.setVisibility(typing?View.GONE:View.VISIBLE);
            int bottom=typing?insets.getInsets(ime).bottom:0;
            padIfChanged(root,rootLeft,rootTop+safe.top,rootRight,rootBottom+bottom);
            // Side protection belongs to children independently; top is applied
            // only once by the root. Preserve the notice's intrinsic 16/8dp.
            padIfChanged(viewport,viewportLeft+safe.left,viewportTop,viewportRight+safe.right,viewportBottom);
            padIfChanged(banner,bannerLeft+safe.left,bannerTop,bannerRight+safe.right,bannerBottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(rootView);

        NotificationHelper.ensureChannel(this);
        if (new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) requestNotificationPermissionIfNeeded();

        networkReceiver = new NetworkMonitorReceiver(this);

        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_explore) {
                switchFragment(new HomeFragment());
                return true;
            } else if (id == R.id.nav_community) {
                switchFragment(new CommunityFragment());
                return true;
            } else if (id == R.id.nav_itinerary) {
                switchFragment(new ItineraryFragment());
                return true;
            } else if (id == R.id.nav_profile) {
                switchFragment(new ProfileFragment());
                return true;
            }
            return false;
        });

        int initialTab = getIntent().getIntExtra("tab", R.id.nav_explore);
        if (savedInstanceState == null) {
            binding.bottomNav.setSelectedItemId(initialTab);
        }
        Motion.releaseBootMotionWhenResponsive(binding.getRoot(),()->{
            Fragment active=getSupportFragmentManager().getPrimaryNavigationFragment();
            if(active instanceof HomeFragment)((HomeFragment)active).onBootMotionReady();
        });
        binding.bottomNav.setOnItemReselectedListener(item -> {
            Fragment tab = getSupportFragmentManager().getPrimaryNavigationFragment();
            if (tab == null || tab.getView() == null) return;
            View root = tab.getView();
            if (tab instanceof CommunityFragment) {
                androidx.recyclerview.widget.RecyclerView feed = root.findViewById(R.id.rvCommFeed);
                if (Motion.enabled()) feed.smoothScrollToPosition(0); else feed.scrollToPosition(0);
            } else if (tab instanceof HomeFragment || tab instanceof ProfileFragment) {
                View scroll = tab instanceof HomeFragment ? root.findViewById(R.id.homeScroll) : root;
                if (Motion.enabled() && scroll instanceof android.widget.ScrollView)
                    ((android.widget.ScrollView) scroll).smoothScrollTo(0,0);
                else if (Motion.enabled() && scroll instanceof androidx.core.widget.NestedScrollView)
                    ((androidx.core.widget.NestedScrollView) scroll).smoothScrollTo(0,0);
                else scroll.scrollTo(0,0);
            }
        });
    }

    private static void padIfChanged(View view,int left,int top,int right,int bottom){
        if(view.getPaddingLeft()!=left||view.getPaddingTop()!=top
                ||view.getPaddingRight()!=right||view.getPaddingBottom()!=bottom){
            view.setPadding(left,top,right,bottom);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        onNetworkChanged(NetworkMonitorReceiver.isConnected(this));
        registerReceiver(networkReceiver, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(networkReceiver);
        } catch (Exception ignored) {}
    }

    @Override
    public void onNetworkChanged(boolean isConnected) {
        binding.tvOfflineBanner.setVisibility(isConnected ? View.GONE : View.VISIBLE);
    }

    void alignHomeBackdrop(View banner,boolean animate){
        if(binding==null||banner==null||!(getSupportFragmentManager().getPrimaryNavigationFragment() instanceof HomeFragment))return;
        int[] a=new int[2],b=new int[2];banner.getLocationOnScreen(a);binding.mainWorldBackdrop.getLocationOnScreen(b);
        int fade=Math.min(banner.getHeight(),getResources().getDimensionPixelSize(R.dimen.gs_banner_blend_depth));
        binding.mainWorldBackdrop.setContentAnchor(a[1]+banner.getHeight()-b[1]-fade,animate);
    }
    void openNewTripFromExplore() {
        showPlanner();
        Fragment planner=getSupportFragmentManager().getPrimaryNavigationFragment();
        if (planner instanceof ItineraryFragment) ((ItineraryFragment)planner).openCreateDialog();
    }

    void showPlanner() {
        Fragment previous = getSupportFragmentManager().getPrimaryNavigationFragment();
        String destination = previous instanceof HomeFragment ? ((HomeFragment) previous).selectedDestination() : null;
        showPlanner(destination);
    }

    void showPlanner(String destination) {
        binding.bottomNav.setSelectedItemId(R.id.nav_itinerary);
        Fragment next = getSupportFragmentManager().getPrimaryNavigationFragment();
        if (next instanceof ItineraryFragment) ((ItineraryFragment) next).suggestDestination(destination);
    }

    void showStopPlanner(String city, String stop, String json) {
        showPlanner(city);
        Fragment next = getSupportFragmentManager().getPrimaryNavigationFragment();
        if (next instanceof ItineraryFragment) ((ItineraryFragment)next).suggestStop(stop,json);
    }

    void showFoodPlanner(String city, String stop, String json) {
        showPlanner(city);
        Fragment next = getSupportFragmentManager().getPrimaryNavigationFragment();
        if (next instanceof ItineraryFragment) ((ItineraryFragment)next).suggestMeal(stop,json);
    }

    void showChallenge() {
        binding.bottomNav.setSelectedItemId(R.id.nav_community);
        Fragment feed = getSupportFragmentManager().getPrimaryNavigationFragment();
        if (feed instanceof CommunityFragment) ((CommunityFragment) feed).showChallenge();
    }

    private void switchFragment(Fragment requested) {
        androidx.fragment.app.FragmentManager manager = getSupportFragmentManager();
        if (manager.isStateSaved()) return;
        String tag = requested.getClass().getName();
        Fragment next = manager.findFragmentByTag(tag);
        Fragment current = manager.getPrimaryNavigationFragment();
        if (next != null && next == current) return;
        if(current instanceof HomeFragment)EnvironmentVisuals.activateContext(this,((HomeFragment)current).consumeBrowseTheme());
        binding.fragmentContainer.finishReveal();
        View oldPage=current==null?null:current.getView();
        androidx.fragment.app.FragmentTransaction tx = manager.beginTransaction()
                .setReorderingAllowed(true);
        if (current != null) {
            tx.hide(current).setMaxLifecycle(current, androidx.lifecycle.Lifecycle.State.STARTED);
            android.view.View focus = getCurrentFocus();
            if (focus != null) {
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), focus)
                        .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
                focus.clearFocus();
            }
        }
        if (next == null) {
            next = requested;
            tx.add(R.id.fragmentContainer, next, tag);
        } else {
            tx.show(next);
        }
        tx.setMaxLifecycle(next, androidx.lifecycle.Lifecycle.State.RESUMED)
                .setPrimaryNavigationFragment(next).commitNow();
        if(!(next instanceof HomeFragment))binding.mainWorldBackdrop.setContentAnchor(0,true);
        else ((HomeFragment)next).alignBackdrop(true);
        if (current != null && Motion.interactionAllowed(binding.getRoot())) {
            binding.fragmentContainer.reveal(oldPage,next.getView(),tabOrder(next)>=tabOrder(current));
            View active=binding.bottomNav.findViewById(binding.bottomNav.getSelectedItemId());
            if(active!=null)CinematicEffects.pulse(active);
        }
    }

    private static int tabOrder(Fragment fragment) {
        if(fragment instanceof HomeFragment)return 0;
        if(fragment instanceof CommunityFragment)return 1;
        if(fragment instanceof ItineraryFragment)return 2;
        return 3;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }
}
