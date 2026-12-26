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
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopInset(binding.fragmentContainer);
        com.greensteps.mobile.util.InsetsHelper.applyBottomInset(binding.bottomNav);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (root, insets) -> {
            int ime = androidx.core.view.WindowInsetsCompat.Type.ime();
            boolean typing = insets.isVisible(ime);
            binding.bottomNav.setVisibility(typing ? View.GONE : View.VISIBLE);
            int bottom = typing ? insets.getInsets(ime).bottom : 0;
            if (root.getPaddingBottom() != bottom) root.setPadding(0, 0, 0, bottom);
            return insets;
        });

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
        androidx.fragment.app.FragmentTransaction tx = manager.beginTransaction()
                .setReorderingAllowed(true)
                .setCustomAnimations(Motion.enabled() ? R.anim.gs_tab_in : 0, Motion.enabled() ? R.anim.gs_tab_out : 0);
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
