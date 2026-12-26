package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityInteractiveMapBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.MapMarkerHelper;
import com.greensteps.mobile.util.GoogleMapsRenderer;

import org.osmdroid.config.Configuration;
import com.greensteps.mobile.util.EsriTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class InteractiveMapActivity extends AppCompatActivity {

    private ActivityInteractiveMapBinding binding;
    private MapView mapView;
    private GoogleMapsRenderer googleMaps;
    private List<FullApiModels.MapPlaceItem> nativeRoutePlaces = new ArrayList<>();
    private final List<FullApiModels.MapPlaceItem> currentPlaces = new ArrayList<>();
    private FullApiModels.MapPlaceItem selectedPlace;
    private FullApiModels.MapPlaceItem originPin;
    private final List<FullApiModels.MapPlaceItem> results = new ArrayList<>();

    private boolean isOrigin(FullApiModels.MapPlaceItem place) {
        return originPin != null && place != null && (originPin == place
                || (originPin.id != null && !originPin.id.isEmpty() && originPin.id.equals(place.id))
                || (originPin.lat.equals(place.lat) && originPin.lng.equals(place.lng)));
    }

    private void pinOrigin() {
        if (selectedPlace == null) return;
        originPin = selectedPlace;
        binding.fromPlace.setText("Từ " + originPin.getDisplayName() + "   ×");
        binding.fromPlace.setContentDescription("Bỏ điểm xuất phát " + originPin.getDisplayName());
        binding.fromPlace.setVisibility(View.VISIBLE);
        renderMarkers(new ArrayList<>(results));
        binding.etMapSearch.setHint("Tìm điểm đến");
        binding.etMapSearch.requestFocus();
        binding.etMapSearch.selectAll();
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.etMapSearch)
                .show(androidx.core.view.WindowInsetsCompat.Type.ime());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());

        binding = ActivityInteractiveMapBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopMarginInset(binding.topFloatingBar);
        InsetsHelper.applyBottomInset(binding.panelPlacePreview);

        InsetsHelper.applyBottomInset(binding.mapCards);
        binding.startHere.setOnClickListener(v -> pinOrigin());
        binding.fromPlace.setOnClickListener(v -> {
            originPin = null;
            binding.fromPlace.setVisibility(View.GONE);
            binding.etMapSearch.setHint("Tìm địa điểm");
            renderMarkers(new ArrayList<>(results));
        });
        binding.backToPlaces.setOnClickListener(v -> closePreview());
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (binding.panelPlacePreview.isShown()) closePreview(); else finish();
            }
        });
        binding.btnBack.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        mapView = binding.mapInteractive;
        mapView.setTileSource(EsriTileSource.create());
        mapView.setMultiTouchControls(true);
        mapView.addMapListener(new org.osmdroid.events.MapListener() {
            @Override public boolean onScroll(org.osmdroid.events.ScrollEvent e) { return false; }
            @Override public boolean onZoom(org.osmdroid.events.ZoomEvent e) {
                mapView.removeCallbacks(updatePins);
                mapView.postDelayed(updatePins, 100);
                return false;
            }
        });
        mapView.getController().setZoom(15.6);
        mapView.getController().setCenter(new GeoPoint(11.9404, 108.4583));
        googleMaps = new GoogleMapsRenderer(this, mapView, 106, 108, 150);
        googleMaps.initialCamera(new GeoPoint(11.9404, 108.4583), 15.6f);
        googleMaps.setCameraIdle(() -> {
            if (!nativeRoutePlaces.isEmpty()) refreshNativeRoutePins();
            else refreshPins();
        });
        googleMaps.setActivated(() -> {
            if (!nativeRoutePlaces.isEmpty()) refreshNativeRoutePins();
            else refreshPins();
        });
        View.OnLayoutChangeListener paddingChanged = (v,l,t,r,b,ol,ot,or,ob) -> updateGoogleMapPadding();
        binding.topFloatingBar.addOnLayoutChangeListener(paddingChanged);
        binding.mapCards.addOnLayoutChangeListener(paddingChanged);
        binding.panelPlacePreview.addOnLayoutChangeListener(paddingChanged);
        mapView.addOnLayoutChangeListener(paddingChanged);
        googleMaps.start();
        mapView.post(this::updateGoogleMapPadding);

        binding.etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etMapSearch.getText() == null ? "" : binding.etMapSearch.getText().toString().trim();
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), v)
                        .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
                v.clearFocus();
                if (q.isEmpty()) resetSearch();
                else searchPlaces(q);
                return true;
            }
            return false;
        });

        binding.searchStatus.setOnClickListener(v -> resetSearch());
        binding.btnDrawRoute.setEnabled(false);
        binding.btnDrawRoute.setOnClickListener(v -> {
            if (binding.travelModes.isShown()) renderMarkers(new ArrayList<>(results));
            else drawRouteBetweenPlaces();
        });
        binding.btnMapRouteToHere.setOnClickListener(v -> routeToSelectedPlace());
        binding.btnMapOpenItinerary.setOnClickListener(v -> {
            if (selectedPlace == null) return;
            Intent result = new Intent().putExtra("destination", selectedPlace.getDisplayName())
                    .putExtra("placeAddress", selectedPlace.address)
                    .putExtra("chosenPlace",new com.google.gson.Gson().toJson(selectedPlace));
            String city = getIntent().getStringExtra("postCity");
            if (PostCity.matches(city,selectedPlace.address)) result.putExtra("postCity",city);
            setResult(RESULT_OK, result);
            finish();
        });

        String dayRoute = getIntent().getStringExtra("dayRoute");
        if (dayRoute != null) {
            FullApiModels.MapPlaceItem[] stops = new com.google.gson.Gson().fromJson(dayRoute, FullApiModels.MapPlaceItem[].class);
            if (stops != null && stops.length >= 2) {
                selectedMode = Math.max(0,java.util.Arrays.asList(MODES).indexOf(getIntent().getStringExtra("travelMode")));
                binding.btnMapOpenItinerary.setText("Trở về lịch trình");
                binding.btnMapOpenItinerary.setOnClickListener(v -> finish());
                binding.searchStatus.setText("Ngày " + getIntent().getIntExtra("tripDay",1) + "  ·  " + stops.length + " điểm   ·   Về lịch trình");
                binding.searchStatus.setOnClickListener(v -> finish());
                binding.searchStatus.setVisibility(View.VISIBLE);
                mapView.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    renderMarkers(java.util.Arrays.asList(stops));
                    drawSelected(new ArrayList<>(currentPlaces));
                });
                return;
            }
        }
        String initial = getIntent().getStringExtra("placeSearch");
        if (initial != null && !initial.trim().isEmpty() && initial.length() <= 200) {
            catalogAddress = getIntent().getStringExtra("foodAddress");
            binding.etMapSearch.setText(initial);
            searchPlaces(initial);
        } else loadPopularPlaces();
    }

    private String catalogAddress;
    private int placesVersion;
    private void loadPopularPlaces() {
        int version = ++placesVersion;
        ApiClient.get(this).getPopularPlaces().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (version != placesVersion || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null) {
                    List<FullApiModels.MapPlaceItem> list = response.body().places != null
                            ? response.body().places : response.body().data;
                    renderMarkers(list);
                } else onFailure(call,new java.io.IOException());
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (version == placesVersion && !isDestroyed()) Toast.makeText(InteractiveMapActivity.this, "Chưa tải được địa điểm. Bản đồ giữ kết quả trước.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void resetSearch() {
        catalogAddress = null;
        binding.etMapSearch.setText("");
        binding.searchStatus.setVisibility(View.GONE);
        loadPopularPlaces();
    }

    private void searchPlaces(String q) {
        binding.searchStatus.setOnClickListener(v -> resetSearch());
        if (!q.equals(getIntent().getStringExtra("placeSearch"))) catalogAddress = null;
        binding.searchStatus.setText("Đang tìm địa điểm…   ×");
        binding.searchStatus.setVisibility(View.VISIBLE);
        int version = ++placesVersion;
        ApiClient.get(this).searchMapPlaces(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (version != placesVersion || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null) {
                    List<FullApiModels.MapPlaceItem> list = response.body().places != null
                            ? response.body().places : response.body().data;
                    List<FullApiModels.MapPlaceItem> valid = new ArrayList<>();
                    if (list != null) for (var p : list) {
                        if (p != null && p.lat != null && p.lng != null) valid.add(p);
                    }
                    binding.searchStatus.setText(valid.isEmpty() ? "Không có kết quả  ·  Xóa tìm kiếm ×"
                            : valid.size() + " địa điểm  ·  Xóa tìm kiếm ×");
                    renderMarkers(valid);
                    if (valid.size() == 1) showPlacePreview(valid.get(0));
                } else onFailure(call,new java.io.IOException());
            }

            @Override public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) {
                if (version != placesVersion || isDestroyed()) return;
                binding.searchStatus.setText("Chưa tải được  ·  Thử lại");
                binding.searchStatus.setOnClickListener(v -> searchPlaces(q));
            }
        });
    }

    private void renderMarkers(List<FullApiModels.MapPlaceItem> list) {
        results.clear();
        if (list != null) for (var place : list) {
            if (place != null && place.lat != null && place.lng != null) results.add(place);
        }
        list = new ArrayList<>(results);
        if (originPin != null && list.stream().noneMatch(this::isOrigin)) list.add(originPin);
        binding.mapRow.removeAllViews();
        binding.mapCards.setVisibility(View.GONE);
        if (list.isEmpty()) {
            routeVersion++;
            currentPlaces.clear();
            binding.mapInteractive.getOverlays().clear();
            nativeRoutePlaces.clear();
            googleMaps.clear();
            binding.mapInteractive.invalidate();
            binding.btnDrawRoute.setEnabled(false);
            binding.btnDrawRoute.setText("Cần 2 điểm");
            binding.travelModes.setVisibility(View.GONE);
            binding.tvRouteSummary.setVisibility(View.GONE);
            binding.panelPlacePreview.setVisibility(View.GONE);
            selectedPlace = null;
            Toast.makeText(this,"Không tìm thấy địa điểm phù hợp.", Toast.LENGTH_SHORT).show();
            return;
        }
        int count = 0;
        for (FullApiModels.MapPlaceItem place : list) if (place.lat != null && place.lng != null) count++;
        binding.btnDrawRoute.setEnabled(count >= 2);
        binding.btnDrawRoute.setText(count < 2 ? "Cần 2 điểm" : "Chọn điểm");
        selectedPlace = null;
        binding.panelPlacePreview.setVisibility(View.GONE);
        routeVersion++;
        currentPlaces.clear();
        currentPlaces.addAll(list);
        binding.mapInteractive.getOverlays().clear();
        nativeRoutePlaces.clear();
        googleMaps.clear();
        binding.travelModes.setVisibility(View.GONE);
        binding.tvRouteSummary.setVisibility(View.GONE);

        for (int i = 0; i < list.size(); i++) addPlaceCard(list.get(i), i + 1);
        refreshPins();
        GeoPoint firstPoint = new GeoPoint(list.get(0).lat, list.get(0).lng);
        if (firstPoint != null) {
            binding.mapCards.setVisibility(View.VISIBLE);
            binding.mapCards.scrollTo(0,0);
            Motion.rise(binding.mapCards);
            if (results.size() > 1 && binding.searchStatus.isShown()) {
                List<GeoPoint> pins = new ArrayList<>();
                for (var place : results) pins.add(new GeoPoint(place.lat, place.lng));
                // Keep outliers in the card list without shrinking a dense group of local results.
                double[] distances = new double[pins.size()];
                for (int i = 0; i < pins.size(); i++) distances[i] = firstPoint.distanceToAsDouble(pins.get(i));
                double radius = MapFraming.focusRadius(distances);
                pins.removeIf(pin -> firstPoint.distanceToAsDouble(pin) > radius);
                var bounds = org.osmdroid.util.BoundingBox.fromGeoPoints(pins);
                if (bounds.getLatNorth() > bounds.getLatSouth() && bounds.getLonEast() > bounds.getLonWest()) {
                    int pad = Math.min(dp(96), mapView.getWidth()/4);
                    mapView.zoomToBoundingBox(bounds, Motion.enabled(), pad, 16.3, null);
                    googleMaps.bounds(pins, pad, Motion.enabled(), 16.3f);
                } else centerOn(firstPoint);
            } else centerOn(firstPoint);
        }
        binding.mapInteractive.invalidate();
    }

    private final Runnable updatePins = this::refreshPins;

    private void refreshPins() {
        if (isDestroyed() || isFinishing() || currentPlaces.isEmpty()
                || binding.travelModes.getVisibility() == View.VISIBLE) return;
        mapView.getOverlays().removeIf(o -> o instanceof Marker);
        List<GoogleMapsRenderer.Pin> nativePins = new ArrayList<>();
        int spacing = dp(42);
        java.util.Set<FullApiModels.MapPlaceItem> grouped = new java.util.HashSet<>();
        var ordered = new ArrayList<>(currentPlaces);
        if (selectedPlace != null && ordered.remove(selectedPlace)) ordered.add(0, selectedPlace);
        for (FullApiModels.MapPlaceItem p : ordered) {
            if (p.lat == null || p.lng == null) continue;
            final int pinIndex = currentPlaces.indexOf(p) + 1;
            GeoPoint gp = new GeoPoint(p.lat, p.lng);

            if (!grouped.add(p)) continue;
            var anchor = googleMaps.toPixels(gp);
            var nearby = new ArrayList<FullApiModels.MapPlaceItem>();
            nearby.add(p);
            for (var other : currentPlaces) {
                if (grouped.contains(other)) continue;
                var point = googleMaps.toPixels(new GeoPoint(other.lat, other.lng));
                if (Math.abs((long) point.x - anchor.x) < spacing && Math.abs((long) point.y - anchor.y) < spacing) {
                    grouped.add(other);
                    nearby.add(other);
                }
            }
            Marker marker = new Marker(binding.mapInteractive);
            marker.setPosition(gp);
            marker.setTitle(p.getDisplayName());
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            var icon = p != selectedPlace && nearby.size() > 1 ? MapMarkerHelper.createGroupPin(this, nearby.size())
                    : MapMarkerHelper.createNumberedPin(this, pinIndex, null);
            marker.setIcon(icon);
            Runnable choose = () -> {
                if (nearby.size() == 1) showPlacePreview(p);
                else showNearby(nearby);
            };
            marker.setOnMarkerClickListener((m, mapView) -> { choose.run(); return true; });
            binding.mapInteractive.getOverlays().add(marker);
            nativePins.add(new GoogleMapsRenderer.Pin(gp, p.getDisplayName(), icon, choose));
        }
        googleMaps.setPins(nativePins);
        mapView.invalidate();
    }

    private void updateGoogleMapPadding() {
        if (googleMaps == null || mapView.getHeight() <= 0) return;
        int height = mapView.getHeight();
        int top = Math.max(dp(64), binding.topFloatingBar.getBottom() + dp(6));
        int bottom = dp(30);
        if (binding.mapCards.isShown()) bottom = Math.max(bottom, height - binding.mapCards.getTop() + dp(8));
        if (binding.panelPlacePreview.isShown()) bottom = Math.max(bottom, height - binding.panelPlacePreview.getTop() + dp(8));
        // Keep a meaningful viewport even if a very large panel is shown.
        top = Math.min(top, height / 3);
        bottom = Math.min(bottom, Math.max(0, height - top - dp(50)));
        googleMaps.setPaddingPx(top, bottom);
    }

    private void centerOn(GeoPoint point) {
        mapView.getController().animateTo(point);
        googleMaps.center(point, Motion.enabled());
    }

    private void refreshNativeRoutePins() {
        if (googleMaps == null || nativeRoutePlaces.isEmpty()) return;
        List<GoogleMapsRenderer.Pin> pins = new ArrayList<>();
        for (int i = 0; i < nativeRoutePlaces.size(); i++) {
            var place = nativeRoutePlaces.get(i);
            if (place.lat == null || place.lng == null) continue;
            var icon = MapMarkerHelper.createNumberedPin(this, i + 1, null);
            pins.add(new GoogleMapsRenderer.Pin(new GeoPoint(place.lat, place.lng), place.getDisplayName(),
                    icon, () -> showPlacePreview(place)));
        }
        googleMaps.setPins(pins);
    }

    private void highlightRoutePin(FullApiModels.MapPlaceItem place) {
        for (var overlay : mapView.getOverlays())
            if (overlay instanceof RoutePins) ((RoutePins)overlay).highlight(place,mapView);
    }

    private void closePreview() {
        highlightRoutePin(null);
        selectedPlace = null;
        mapView.post(updatePins);
        binding.panelPlacePreview.setVisibility(View.GONE);
        binding.mapCards.setVisibility(View.VISIBLE);
        Motion.rise(binding.mapCards);
    }

    private int dp(int size) { return Math.round(getResources().getDisplayMetrics().density * size); }

    private void addPlaceCard(FullApiModels.MapPlaceItem place, int number) {
        var card = placeCard(place,number,false);
        var lp = new android.widget.LinearLayout.LayoutParams(dp(242),-2);
        lp.setMarginEnd(dp(10));
        binding.mapRow.addView(card,lp);
        card.setOnClickListener(v -> showPlacePreview(place));
    }

    private void showNearby(List<FullApiModels.MapPlaceItem> nearby) {
        var dialog = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        var scroll = new androidx.core.widget.NestedScrollView(this);
        scroll.setBackgroundResource(R.drawable.gs_mist);
        var rows = new android.widget.LinearLayout(this);
        rows.setOrientation(android.widget.LinearLayout.VERTICAL);
        rows.setPadding(dp(12),dp(18),dp(12),dp(24));
        var title = new android.widget.TextView(this);
        title.setText(nearby.size() + " địa điểm gần nhau");
        title.setTextSize(19);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(getColor(R.color.gs_text_primary));
        title.setPadding(dp(6),0,dp(6),dp(6));
        rows.addView(title);
        for (var entry : nearby) {
            var card = placeCard(entry,currentPlaces.indexOf(entry)+1,true);
            var lp = new android.widget.LinearLayout.LayoutParams(-1,-2);
            lp.topMargin = dp(9);
            rows.addView(card,lp);
            card.setOnClickListener(v -> {
                dialog.dismiss();
                if (currentPlaces.contains(entry)) showPlacePreview(entry);
            });
        }
        scroll.addView(rows);
        dialog.setContentView(scroll);
        dialog.show();
        dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
    }

    private View placeCard(FullApiModels.MapPlaceItem place, int number, boolean detailed) {
        android.widget.LinearLayout card = new android.widget.LinearLayout(this);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.gs_paper);
        card.setPadding(dp(9),dp(9),dp(9),dp(9));

        android.widget.ImageView photo = new android.widget.ImageView(this);
        card.addView(photo,dp(74),dp(74));
        Glide.with(this).load(place.getDisplayImage()).placeholder(R.drawable.gs_horizon)
                .error(R.drawable.gs_horizon).transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                        new com.bumptech.glide.load.resource.bitmap.RoundedCorners(dp(12))).into(photo);
        android.widget.TextView name = new android.widget.TextView(this);
        name.setPaddingRelative(dp(10),0,0,0);
        name.setText(number + "  /  " + place.getDisplayName());
        name.setTextSize(15);
        name.setTextColor(androidx.core.content.ContextCompat.getColor(this,R.color.gs_text_primary));
        name.setTypeface(name.getTypeface(),android.graphics.Typeface.BOLD);
        name.setMaxLines(3);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        var info = new android.widget.LinearLayout(this);
        info.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.addView(info,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        info.addView(name);
        if (detailed && place.address != null && !place.address.trim().isEmpty()) {
            var address = new android.widget.TextView(this);
            address.setText(place.address);
            address.setTextSize(13);
            address.setTextColor(getColor(R.color.gs_text_secondary));
            address.setPaddingRelative(dp(10),dp(4),0,0);
            info.addView(address);
        }
        return card;
    }

    private void compareAddress(String address) {
        boolean differs = catalogAddress != null && !catalogAddress.trim().isEmpty()
                && !ExploreFilters.normalize(address).contains(ExploreFilters.normalize(catalogAddress.split(",", -1)[0]));
        binding.addressWarning.setVisibility(differs ? View.VISIBLE : View.GONE);
        if (!differs) return;
        binding.addressWarning.setText("Địa chỉ cần đối chiếu\nGreenSteps · " + catalogAddress + "\nTìm theo địa chỉ này  ↗");
        binding.addressWarning.setOnClickListener(v -> {
            String query = catalogAddress;
            if (query == null) return;
            closePreview();
            binding.etMapSearch.setText(query);
            searchPlaces(query);
        });
    }

    private void showPlacePreview(FullApiModels.MapPlaceItem place) {
        binding.mapCards.setVisibility(View.GONE);
        boolean same = isOrigin(place);
        binding.startHere.setVisibility(same ? View.GONE : View.VISIBLE);
        binding.btnMapRouteToHere.setVisibility(currentPlaces.size() > 1 && !same ? View.VISIBLE : View.GONE);
        centerOn(new GeoPoint(place.lat,place.lng));
        int version = placesVersion;
        selectedPlace = place;
        highlightRoutePin(place);
        mapView.post(updatePins);
        binding.panelPlacePreview.setVisibility(View.VISIBLE);
        Motion.rise(binding.panelPlacePreview);
        binding.tvMapPlaceTitle.setText(place.getDisplayName());
        PlaceHours.bind(binding.placeHours, place);
        compareAddress(place.address);
        binding.tvMapPlaceInfo.setText(FormatUtils.safeText(place.address, FormatUtils.safeText(place.destination, "Việt Nam")));

        String imgUrl = place.getDisplayImage();
        Glide.with(this)
                .load(imgUrl.isEmpty() ? null : imgUrl)
                .placeholder(R.color.gs_surface_subtle)
                .error(R.color.gs_surface_subtle)
                .centerCrop()
                .into(binding.ivMapPlacePhoto);

        String pid = place.placeId != null ? place.placeId : place.id;
        if (pid != null && !pid.isEmpty()) {
            ApiClient.get(this).getMapPlaceDetails(pid).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                       @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (version != placesVersion || isDestroyed()) return;
                    if (response.isSuccessful() && response.body() != null && response.body().place != null) {
                        if (place != selectedPlace || isDestroyed()) return;
                        FullApiModels.MapPlaceItem det = response.body().place;
                        String info = FormatUtils.safeText(det.address, FormatUtils.safeText(place.address,""));
                        compareAddress(info);
                        if (!PlaceHours.schedule(det).isEmpty() || PlaceHours.schedule(place).isEmpty())
                            PlaceHours.bind(binding.placeHours, det);
                        if (det.rating != null && det.rating > 0) info += String.format(Locale.US, " • %.1f/5", det.rating);
                        binding.tvMapPlaceInfo.setText(info);
                        String detImg = det.getDisplayImage();
                        if (!detImg.isEmpty()) {
                            Glide.with(InteractiveMapActivity.this)
                                    .load(detImg)
                                    .placeholder(R.color.gs_surface_subtle)
                                    .centerCrop()
                                    .into(binding.ivMapPlacePhoto);
                        }
                    }
                }

                @Override
                public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (version == placesVersion && !isDestroyed()) Toast.makeText(InteractiveMapActivity.this, "Chưa tải được địa điểm. Bản đồ giữ kết quả trước.", Toast.LENGTH_SHORT).show(); }
            });
        }
    }

    private void routeToSelectedPlace() {
        if (originPin != null && selectedPlace != null && !isOrigin(selectedPlace))
            drawSelected(java.util.Arrays.asList(originPin, selectedPlace));
        else pickRoute(selectedPlace);
    }
    private void drawRouteBetweenPlaces() { pickRoute(null); }

    private void pickRoute(FullApiModels.MapPlaceItem destination) {
        List<FullApiModels.MapPlaceItem> choices = new ArrayList<>();
        for (var p : currentPlaces) {
            if (p != null && p.lat != null && p.lng != null && p != destination) choices.add(p);
        }
        if (choices.size() < (destination == null ? 2 : 1)) {
            Toast.makeText(this, "Cần hai địa điểm có tọa độ để vẽ tuyến.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) names[i] = choices.get(i).getDisplayName();
        var dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(destination == null ? "Chọn 2–5 điểm theo thứ tự đi" : "Đi đến " + destination.getDisplayName() + " từ đâu?")
                .setNegativeButton("Đóng", null);
        if (destination != null) {
            dialog.setItems(names, (d,i) -> drawSelected(java.util.Arrays.asList(choices.get(i), destination))).show();
            return;
        }
        List<FullApiModels.MapPlaceItem> picked = new ArrayList<>();
        int version = placesVersion;
        dialog.setMultiChoiceItems(names, null, (d,i,checked) -> {
            var sheet = (androidx.appcompat.app.AlertDialog)d;
            if (checked && picked.size() == 5) {
                sheet.getListView().setItemChecked(i,false);
                Toast.makeText(this,"Tối đa 5 điểm. Bỏ chọn một điểm để thay đổi.",Toast.LENGTH_SHORT).show();
                return;
            }
            if (checked) picked.add(choices.get(i)); else picked.remove(choices.get(i));
            List<String> order = new ArrayList<>();
            for (var place : picked) order.add(place.getDisplayName());
            sheet.setTitle(order.isEmpty() ? "Chọn 2–5 điểm theo thứ tự đi" : android.text.TextUtils.join(" → ", order));
            var button = sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
            button.setEnabled(picked.size() >= 2);
            button.setText(getString(R.string.route_count,picked.size()));
        });
        var sheet = dialog.setPositiveButton("Vẽ tuyến", (d,w) -> {
            if (version == placesVersion) drawSelected(picked);
        }).show();
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(false);
    }

    private void drawSelected(List<FullApiModels.MapPlaceItem> places) {
        if (places.size() < 2) return;
        binding.btnDrawRoute.setText("Xóa tuyến");
        binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Marker || o instanceof RoutePins);
        binding.mapRow.removeAllViews();
        var route = new ArrayList<>(places);
        nativeRoutePlaces = new ArrayList<>(route);
        refreshNativeRoutePins();
        mapView.getOverlays().add(new RoutePins(mapView, route, index -> showPlacePreview(route.get(index))));
        for (int i = 0; i < route.size(); i++) addPlaceCard(route.get(i),i+1);
        mapView.invalidate();
        binding.mapCards.scrollTo(0, 0);
        closePreview();
        List<FullApiModels.LatLngPoint> points = new ArrayList<>();
        for (var place : places) points.add(new FullApiModels.LatLngPoint(place.lat, place.lng));
        if (points.size() >= 2) requestAndDrawRoute(points.get(0), points.get(points.size() - 1),
                new ArrayList<>(points.subList(1,points.size() - 1)));
    }

    private int routeVersion;
    private int selectedMode;
    private Call<FullApiModels.RouteResponse> routing;
    private static final String[] MODES = {"DRIVE", "WALK", "TWO_WHEELER", "BICYCLE"};
    private static final String[] LABELS = {"Ô tô", "Đi bộ", "Xe máy", "Xe đạp"};

    private void requestAndDrawRoute(FullApiModels.LatLngPoint origin,
                                     FullApiModels.LatLngPoint dest,
                                     List<FullApiModels.LatLngPoint> waypoints) {
        binding.travelModes.setVisibility(View.VISIBLE);
        binding.modeRow.removeAllViews();
        for (int i = 0; i < MODES.length; i++) {
            int mode = i;
            var button = new android.widget.TextView(this);
            button.setText(LABELS[i]);
            button.setTextSize(14);
            button.setTypeface(button.getTypeface(), android.graphics.Typeface.BOLD);
            button.setGravity(android.view.Gravity.CENTER);
            button.setPadding(dp(14), 0, dp(14), 0);
            button.setMinHeight(dp(48));
            button.setOnClickListener(v -> {
                if (selectedMode == mode && routing != null) return;
                selectedMode = mode;
                if (getIntent().hasExtra("dayRoute")) {
                    setResult(RESULT_OK,new Intent().putExtra("tripDay",getIntent().getIntExtra("tripDay",1))
                            .putExtra("travelMode",MODES[mode]));
                }
                fetchRoute(origin, dest, waypoints);
            });
            binding.modeRow.addView(button);
        }
        fetchRoute(origin, dest, waypoints);
    }

    private void fetchRoute(FullApiModels.LatLngPoint origin, FullApiModels.LatLngPoint dest,
                            List<FullApiModels.LatLngPoint> waypoints) {
        int version = ++routeVersion;
        if (routing != null) routing.cancel();
        for (int i = 0; i < MODES.length; i++) {
            var button = (android.widget.TextView) binding.modeRow.getChildAt(i);
            boolean active = selectedMode == i;
            button.setSelected(active);
            button.setBackgroundResource(active ? R.drawable.gs_mist : 0);
            button.setTextColor(getColor(active ? R.color.gs_primary : R.color.gs_text_secondary));
        }
        final String mode = MODES[selectedMode];
        final String label = LABELS[selectedMode];
        binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Polyline);
        googleMaps.clearRoute();
        binding.mapInteractive.invalidate();
        binding.tvRouteSummary.setOnClickListener(null);
        binding.tvRouteSummary.setClickable(false);
        binding.tvRouteSummary.setText("Đang tìm đường…");
        binding.tvRouteSummary.setVisibility(View.VISIBLE);
        routing = ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(origin, dest, waypoints, mode));
        routing.enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                           @NonNull Response<FullApiModels.RouteResponse> response) {
                        if (version != routeVersion || isDestroyed()) return;
                        List<GeoPoint> routeGeo = new ArrayList<>();
                        if (response.isSuccessful() && response.body() != null) {
                            FullApiModels.RouteResponse res = response.body();
                            if (res.travelMode != null && !mode.equals(res.travelMode)) {
                                binding.tvRouteSummary.setText("Chưa hỗ trợ phương tiện này trên tuyến đã chọn.");
                                routing = null;
                                return;
                            }
                            List<FullApiModels.LatLngPoint> path = res.getBestPath();
                            if (path != null) {
                                for (FullApiModels.LatLngPoint gp : path) {
                                    routeGeo.add(new GeoPoint(gp.lat, gp.lng));
                                }
                            }
                            if (routeGeo.size() >= 2 && res.kilometers() > 0) {
                                binding.tvRouteSummary.setVisibility(View.VISIBLE);
                                Motion.rise(binding.tvRouteSummary);
                                String summary = label + "  ·  " + RouteMetrics.describe(res.kilometers(), res.minutes());
                                binding.tvRouteSummary.setText(summary);
                                if (res.steps != null && !res.steps.isEmpty()) {
                                    var guide = new android.text.SpannableStringBuilder();
                                    int number = 0;
                                    for (var step : res.steps) {
                                        if (step == null || step.instruction == null || step.instruction.trim().isEmpty()) continue;
                                        if (number > 0) guide.append("\n\n");
                                        int offset = guide.length();
                                        guide.append("Bước ").append(String.valueOf(++number));
                                        if (step.meters > 0) guide.append("  ·  ").append(RouteMetrics.describe(step.meters / 1000.0, 0));
                                        guide.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                                                offset, guide.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                        guide.append("\n").append(step.instruction.trim());
                                    }
                                    if (number > 0) {
                                        boolean firstLeg = !waypoints.isEmpty();
                                        binding.tvRouteSummary.setText(summary + (firstLeg ? "   Chặng đầu ›" : "   Các bước ›"));
                                        binding.tvRouteSummary.setOnClickListener(v ->
                                                new com.google.android.material.dialog.MaterialAlertDialogBuilder(InteractiveMapActivity.this)
                                                        .setTitle(firstLeg ? "Chỉ đường chặng đầu" : summary)
                                                        .setMessage(guide)
                                                        .setPositiveButton("Về bản đồ", null).show());
                                    }
                                }
                            }
                        }
                        if (routeGeo.size() < 2) {
                            routing = null;
                            binding.tvRouteSummary.setText(response.code() == 503 ? "Máy chủ chưa cấu hình chỉ đường."
                                    : response.code() == 404 ? "Chưa có tuyến phù hợp. Thử phương tiện khác."
                                    : "Chưa lấy được đường đi. Hãy chọn lại điểm.");
                            return;
                        }
                        binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Polyline);
                        if (response.body().kilometers() <= 0) binding.tvRouteSummary.setVisibility(View.GONE);
                        Polyline line = new Polyline();
                        line.setPoints(routeGeo);
                        line.getOutlinePaint().setColor(Color.parseColor("#055E44"));
                        line.getOutlinePaint().setStrokeWidth(8f);
                        binding.mapInteractive.getOverlays().add(0, line);
                        googleMaps.setRoute(routeGeo, Color.parseColor("#055E44"), 8f);
                        if (binding.panelPlacePreview.isShown()) closePreview();
                        org.osmdroid.util.BoundingBox bounds = org.osmdroid.util.BoundingBox.fromGeoPoints(routeGeo);
                        if (bounds.getLatNorth() > bounds.getLatSouth() && bounds.getLonEast() > bounds.getLonWest()) {
                            int pad = Math.min(dp(104), mapView.getWidth()/4);
                            mapView.zoomToBoundingBox(bounds, Motion.enabled(), pad, 16.3, null);
                            googleMaps.bounds(routeGeo, pad, Motion.enabled(), 16.3f);
                        }
                        binding.mapInteractive.invalidate();
                    }

                    @Override
                    public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) {
                        if (version != routeVersion || isDestroyed()) return;
                        routing = null;
                        binding.tvRouteSummary.setText("Mất kết nối. Hãy thử lại khi có mạng.");
                    }
                });
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (googleMaps != null) googleMaps.lowMemory();
    }

    @Override
    protected void onDestroy() {
        mapView.removeCallbacks(updatePins);
        routeVersion++;
        if (routing != null) routing.cancel();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        binding.mapInteractive.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        binding.mapInteractive.onPause();
    }
}
