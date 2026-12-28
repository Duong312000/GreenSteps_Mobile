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
    private android.widget.TextView resultsAction,routeExportAction;
    private com.google.android.material.bottomsheet.BottomSheetDialog resultsSheet;
    private GeoPoint locatedOrigin;
    private long locatedAt;
    private int radiusKm;
    private MapResultsLogic.Origin radiusOrigin;
    private final Runnable radiusExpiry=this::expireRadiusFilter;
    private int resultsGeneration;

    private boolean manualCamera;
    private boolean isOrigin(FullApiModels.MapPlaceItem place) {
        return MapPlaceIdentity.same(originPin,place);
    }

    private void pinOrigin() {
        if (selectedPlace == null) return;
        resetRadiusFilter();originPin = selectedPlace;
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
        installResultsAction();
        binding.startHere.setOnClickListener(v -> pinOrigin());
        binding.fromPlace.setOnClickListener(v -> {
            resetRadiusFilter();originPin = null;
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
        googleMaps.setGestureStarted(() -> manualCamera = true);
        var location = new com.greensteps.mobile.util.MapLocationAction(this, point -> {
            if(point!=null&&MapResultsLogic.coordinates(point.getLatitude(),point.getLongitude())){if(originPin==null){resetRadiusFilter();dismissResultsSheet();}locatedOrigin=point;locatedAt=android.os.SystemClock.elapsedRealtime();updateResultsAction();}
            manualCamera = true;
            googleMaps.showMyLocation();
            googleMaps.initialCamera(point,15.6f);
        });
        binding.btnLocateMe.setOnClickListener(v -> {
            manualCamera = true;
            location.locate();
        });
        googleMaps.setCameraIdle(this::schedulePinRefresh);
        googleMaps.setActivated(()->{schedulePinRefresh();updateResultsAction();});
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
            if (!nativeRoutePlaces.isEmpty() || binding.travelModes.isShown()) renderMarkers(new ArrayList<>(results));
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
        manualCamera = false;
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
        manualCamera = false;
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
                    if (valid.size() == 1 && !manualCamera) showPlacePreview(valid.get(0));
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
        dismissResultsSheet();resultsGeneration++;
        results.clear();
        lastPinGroups = java.util.Collections.emptyList();
        if (list != null) for (var place : list) {
            if (place != null && place.lat != null && place.lng != null
                    && Double.isFinite(place.lat) && Double.isFinite(place.lng)
                    && Math.abs(place.lat)<=90 && Math.abs(place.lng)<=180
                    && results.stream().noneMatch(existing->MapPlaceIdentity.same(existing,place))) results.add(place);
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
            updateResultsAction();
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

        updateResultsAction();
        for (int i = 0; i < list.size(); i++) addPlaceCard(list.get(i), i + 1);
        refreshPins();
        GeoPoint firstPoint = new GeoPoint(list.get(0).lat, list.get(0).lng);
        if (firstPoint != null) {
            binding.mapCards.setVisibility(View.VISIBLE);
            binding.mapCards.scrollTo(0,0);
            Motion.rise(binding.mapCards);
            if (manualCamera) { binding.mapInteractive.invalidate(); return; }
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
    private List<List<FullApiModels.MapPlaceItem>> lastPinGroups = java.util.Collections.emptyList();

    private void schedulePinRefresh() {
        if (!nativeRoutePlaces.isEmpty() || isDestroyed() || isFinishing()) return;
        mapView.removeCallbacks(updatePins);
        mapView.postDelayed(updatePins,140);
    }

    private void refreshPins() {
        if (isDestroyed() || isFinishing() || currentPlaces.isEmpty()
                || !nativeRoutePlaces.isEmpty() || binding.travelModes.getVisibility() == View.VISIBLE) return;
        // Each Maps SDK projection is a native call. Project each place only once per
        // camera update instead of repeating it for every pair of nearby places.
        int spacing = dp(42);
        var coords = new java.util.IdentityHashMap<FullApiModels.MapPlaceItem,android.graphics.Point>();
        var indices = new java.util.IdentityHashMap<FullApiModels.MapPlaceItem,Integer>();
        for(int i=0;i<currentPlaces.size();i++) {
            var place=currentPlaces.get(i);
            if(place.lat==null||place.lng==null) continue;
            coords.put(place,googleMaps.toPixels(new GeoPoint(place.lat,place.lng)));
            indices.put(place,i+1);
        }
        java.util.Set<FullApiModels.MapPlaceItem> grouped = new java.util.HashSet<>();
        var ordered = new ArrayList<>(currentPlaces);
        if (selectedPlace != null && ordered.remove(selectedPlace)) ordered.add(0, selectedPlace);
        List<List<FullApiModels.MapPlaceItem>> groups=new ArrayList<>();
        for(var place:ordered){
            if(!coords.containsKey(place)||!grouped.add(place))continue;
            var anchor=coords.get(place);
            var nearby=new ArrayList<FullApiModels.MapPlaceItem>();
            nearby.add(place);
            if(anchor!=null)for(var other:currentPlaces){
                if(grouped.contains(other))continue;
                var point=coords.get(other);if(point==null)continue;
                if(Math.abs((long)point.x-anchor.x)<spacing&&Math.abs((long)point.y-anchor.y)<spacing){
                    grouped.add(other);nearby.add(other);
                }
            }
            groups.add(nearby);
        }
        // No marker removal/bitmap generation/SDK redraw when group membership is unchanged.
        if(groups.equals(lastPinGroups))return;
        lastPinGroups=groups;
        List<GoogleMapsRenderer.Pin> nativePins=new ArrayList<>();
        for(var nearby:groups){
            var place=nearby.get(0);
            GeoPoint gp=new GeoPoint(place.lat,place.lng);
            var icon=nearby.size()>1?MapMarkerHelper.createGroupPin(this,nearby.size())
                    :MapMarkerHelper.createNumberedPin(this,indices.get(place),null);
            Runnable choose=()->{
                if(nearby.size()==1)showPlacePreview(place);
                else showNearby(nearby);
            };
            nativePins.add(new GoogleMapsRenderer.Pin(gp,place.getDisplayName(),icon,choose));
        }
        // The invisible fallback map never draws or downloads tiles.
        googleMaps.setPins(nativePins);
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
        if (Motion.enabled()) mapView.getController().animateTo(point);
        else mapView.getController().setCenter(point);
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
        if(googleMaps!=null) googleMaps.selectMarker(place!=null&&place.lat!=null&&place.lng!=null?new GeoPoint(place.lat,place.lng):null,
                place==null?null:place.getDisplayName());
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

    private void installResultsAction(){
        // Share the existing search-status row; no additional full-width strip over the map.
        var parent=binding.topFloatingBar;var status=binding.searchStatus;int index=parent.indexOfChild(status);
        if(index<0)return;
        parent.removeView(status);var row=new android.widget.LinearLayout(this);row.setOrientation(android.widget.LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL);
        var rowParams=new android.widget.LinearLayout.LayoutParams(-1,-2);rowParams.topMargin=dp(6);parent.addView(row,index,rowParams);
        boolean compact=getResources().getConfiguration().screenWidthDp<360||getResources().getConfiguration().fontScale>=1.3f;
        if(compact){
            // Keep the status readable without stealing the action targets' width.
            var statusParams=new android.widget.LinearLayout.LayoutParams(-1,-2);
            statusParams.topMargin=dp(6);status.setMaxLines(Integer.MAX_VALUE);parent.addView(status,index,statusParams);
        }else{
            var statusParams=new android.widget.LinearLayout.LayoutParams(0,-2,1);statusParams.setMarginEnd(dp(6));status.setMaxLines(2);row.addView(status,statusParams);
        }
        resultsAction=new android.widget.TextView(this);resultsAction.setTag("map_results_action");resultsAction.setTextColor(getColor(R.color.gs_primary));resultsAction.setTextSize(13);
        resultsAction.setTypeface(resultsAction.getTypeface(),android.graphics.Typeface.BOLD);resultsAction.setGravity(android.view.Gravity.CENTER);resultsAction.setMinHeight(dp(48));resultsAction.setMaxWidth(dp(164));resultsAction.setMaxLines(2);resultsAction.setPadding(dp(12),0,dp(12),0);
        resultsAction.setBackgroundResource(R.drawable.gs_paper);resultsAction.setFocusable(true);resultsAction.setClickable(true);resultsAction.setOnClickListener(v->showResultsSheet());
        if(compact){resultsAction.setMaxWidth(Integer.MAX_VALUE);resultsAction.setMaxLines(3);}
        row.addView(resultsAction,new android.widget.LinearLayout.LayoutParams(compact?0:-2,-2,compact?1:0));resultsAction.setVisibility(View.GONE);
        routeExportAction=resultsText("Mở tuyến trong Google Maps",13,R.color.gs_primary,true);routeExportAction.setTag("map_route_export");routeExportAction.setContentDescription("Mở tuyến đã chọn trong Google Maps");routeExportAction.setGravity(android.view.Gravity.CENTER);routeExportAction.setMinHeight(dp(48));routeExportAction.setMaxWidth(dp(168));routeExportAction.setMaxLines(2);routeExportAction.setPadding(dp(12),0,dp(12),0);routeExportAction.setBackgroundResource(R.drawable.gs_paper);routeExportAction.setFocusable(true);routeExportAction.setOnClickListener(v->chooseRouteExport());if(compact){routeExportAction.setMaxWidth(Integer.MAX_VALUE);routeExportAction.setMaxLines(3);}row.addView(routeExportAction,new android.widget.LinearLayout.LayoutParams(compact?0:-2,-2,compact?1:0));routeExportAction.setVisibility(View.GONE);
        var compass=resultsText(getString(R.string.compass_title),13,R.color.gs_primary,true);compass.setTag("map_compass_action");compass.setContentDescription(getString(R.string.compass_title));compass.setGravity(android.view.Gravity.CENTER);compass.setMinHeight(dp(48));compass.setMinWidth(dp(56));compass.setPadding(dp(8),0,dp(8),0);compass.setBackgroundResource(R.drawable.gs_paper);compass.setFocusable(true);compass.setOnClickListener(v->startActivity(new Intent(this,CompassActivity.class)));
        var compassParams=new android.widget.LinearLayout.LayoutParams(-2,-2);compassParams.setMarginStart(dp(6));row.addView(compass,compassParams);
    }
    private boolean routeOverlayActive(){return !nativeRoutePlaces.isEmpty()||binding.travelModes.getVisibility()==View.VISIBLE;}
    private void updateResultsAction(){
        if(resultsAction==null)return;
        syncRadiusOverlay();
        boolean available=!results.isEmpty()&&!routeOverlayActive();resultsAction.setVisibility(available?View.VISIBLE:View.GONE);
        if(routeExportAction!=null)routeExportAction.setVisibility(nativeRoutePlaces.size()>=2?View.VISIBLE:View.GONE);
        if(available){resultsAction.setText("Danh sách "+results.size()+" điểm"+(radiusKm>0?" · "+radiusKm+" km":""));resultsAction.setContentDescription("Mở danh sách "+results.size()+" địa điểm đã tải"+(radiusKm>0?", bán kính "+radiusKm+" km":""));}
    }
    private record RouteExportDraft(int routeVersion,int mode,List<RouteExportLogic.Point> points,List<String> names,List<RouteExportLogic.Segment> segments){}
    private RouteExportDraft routeExportDraft(){
        if(nativeRoutePlaces.size()<2||selectedMode<0||selectedMode>=MODES.length||RouteExportLogic.travelMode(MODES[selectedMode])==null)return null;
        List<RouteExportLogic.Point> points=new ArrayList<>();List<String> names=new ArrayList<>();
        // Do not re-use camera center or device location. Every point belongs to the chosen native route.
        for(var place:nativeRoutePlaces){if(place==null||!MapResultsLogic.coordinates(place.lat,place.lng))return null;points.add(new RouteExportLogic.Point(place.lat,place.lng));names.add(place.getDisplayName());}
        try{return new RouteExportDraft(routeVersion,selectedMode,java.util.Collections.unmodifiableList(new ArrayList<>(points)),java.util.Collections.unmodifiableList(new ArrayList<>(names)),RouteExportLogic.split(points));}catch(IllegalArgumentException invalid){return null;}
    }
    private boolean sameExportDraft(RouteExportDraft expected){
        if(isDestroyed()||isFinishing())return false;RouteExportDraft now=routeExportDraft();
        return now!=null&&now.routeVersion()==expected.routeVersion()&&now.mode()==expected.mode()&&now.points().equals(expected.points());
    }
    private void chooseRouteExport(){
        RouteExportDraft draft=routeExportDraft();
        if(draft==null){Toast.makeText(this,"Chọn tuyến có đủ tọa độ và phương tiện hợp lệ trước khi mở Google Maps.",Toast.LENGTH_LONG).show();return;}
        if(draft.segments().size()==1){confirmRouteExport(draft,0);return;}
        String[] labels=new String[draft.segments().size()];for(int i=0;i<labels.length;i++){
            var segment=draft.segments().get(i);labels[i]="Chặng "+(i+1)+" · Điểm "+(segment.startIndex()+1)+"–"+(segment.endIndex()+1)+"\n"+draft.names().get(segment.startIndex())+" → "+draft.names().get(segment.endIndex());
        }
        // Overlapping endpoints preserve all legs; user explicitly opens each segment in order.
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Tuyến có "+draft.segments().size()+" chặng · Mỗi chặng tối đa 5 điểm")
            .setItems(labels,(dialog,i)->confirmRouteExport(draft,i)).setNegativeButton("Hủy",null).show();
    }
    private void confirmRouteExport(RouteExportDraft draft,int index){
        if(!sameExportDraft(draft)){Toast.makeText(this,"Tuyến đã thay đổi. Hãy chọn lại trước khi mở Google Maps.",Toast.LENGTH_LONG).show();return;}
        RouteExportLogic.Segment segment=draft.segments().get(index);int total=draft.segments().size();
        String scope=total==1?"Toàn bộ "+segment.points().size()+" điểm đã chọn":"Chặng "+(index+1)+"/"+total+" (điểm "+(segment.startIndex()+1)+"–"+(segment.endIndex()+1)+")";
        StringBuilder message=new StringBuilder(scope+" · "+LABELS[draft.mode()]+"\n\nTọa độ các điểm theo đúng thứ tự sẽ được chuyển sang Google Maps. Không gửi tên điểm, ghi chú, mã lịch trình hay thông tin tài khoản. Google Maps sẽ tự tính tuyến mới, không phải sao chép đường đã vẽ trong ứng dụng.");
        if(total>1)message.append("\n\nTuyến dài được chia chặng để không bỏ điểm trung gian. Điểm cuối chặng trước là điểm đầu chặng sau. Hãy mở từng chặng theo thứ tự khi cần.");
        if("TWO_WHEELER".equals(MODES[draft.mode()]))message.append("\n\nGoogle Maps chỉ hỗ trợ xe máy ở một số khu vực. Kiểm tra lại phương tiện trong Google Maps.");
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Mở tuyến trong Google Maps?").setMessage(message.toString())
            .setNegativeButton("Hủy",null).setPositiveButton("Mở Google Maps",(dialog,w)->launchRouteExport(draft,index,false)).show();
    }
    private void launchRouteExport(RouteExportDraft draft,int index,boolean browser){
        if(!sameExportDraft(draft)){Toast.makeText(this,"Tuyến đã thay đổi. Chưa mở liên kết.",Toast.LENGTH_LONG).show();return;}
        try{
            // Construct only on this explicitly authorized tap. Never save or log the URL.
            String url=RouteExportLogic.url(draft.segments().get(index),MODES[draft.mode()]);
            Intent view=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url));view.addCategory(Intent.CATEGORY_BROWSABLE);
            if(browser){startActivity(Intent.createChooser(view,"Chọn trình duyệt để mở Google Maps"));}
            else{view.setPackage("com.google.android.apps.maps");startActivity(view);}
        }catch(IllegalArgumentException invalid){Toast.makeText(this,"Không tạo được liên kết tuyến hợp lệ. Giữ nguyên tuyến trong ứng dụng.",Toast.LENGTH_LONG).show();}
        catch(android.content.ActivityNotFoundException|SecurityException unavailable){
            if(browser){Toast.makeText(this,"Thiết bị chưa có trình duyệt hỗ trợ liên kết Google Maps.",Toast.LENGTH_LONG).show();return;}
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Không mở được ứng dụng Google Maps")
                .setMessage("Bạn có thể chọn mở liên kết trong trình duyệt. Tọa độ của đúng chặng vừa xác nhận sẽ được chuyển Google Maps. Không tự động mở trang web.")
                .setNegativeButton("Ở lại ứng dụng",null).setPositiveButton("Mở bằng trình duyệt",(dialog,w)->launchRouteExport(draft,index,true)).show();
        }
    }
    private void dismissResultsSheet(){var sheet=resultsSheet;resultsSheet=null;if(sheet!=null&&sheet.isShowing())sheet.dismiss();}
    private void resetRadiusFilter(){radiusKm=0;radiusOrigin=null;if(mapView!=null)mapView.removeCallbacks(radiusExpiry);if(googleMaps!=null)googleMaps.clearResultRadius();}
    private void expireRadiusFilter(){
        if(isDestroyed()||isFinishing())return;
        if(radiusKm>0&&!java.util.Objects.equals(radiusOrigin,resultsOrigin())){resetRadiusFilter();dismissResultsSheet();}
        updateResultsAction();
    }
    private void syncRadiusOverlay(){
        if(googleMaps==null)return;
        var origin=resultsOrigin();if(radiusKm>0&&!java.util.Objects.equals(radiusOrigin,origin)){resetRadiusFilter();dismissResultsSheet();}
        if(radiusKm>0&&origin!=null&&!results.isEmpty()&&!routeOverlayActive())googleMaps.setResultRadius(origin.lat(),origin.lng(),radiusKm*1000d);
        else googleMaps.clearResultRadius();
        if(mapView!=null){mapView.removeCallbacks(radiusExpiry);if(radiusKm>0&&originPin==null&&locatedOrigin!=null){long remaining=600000-(android.os.SystemClock.elapsedRealtime()-locatedAt);mapView.postDelayed(radiusExpiry,Math.max(1000,remaining+100));}}
    }
    private MapResultsLogic.Origin resultsOrigin(){
        if(originPin!=null&&MapResultsLogic.coordinates(originPin.lat,originPin.lng))return new MapResultsLogic.Origin(originPin.lat,originPin.lng,"Điểm xuất phát: "+originPin.getDisplayName());
        boolean permission=androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED||androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        if(permission&&locatedOrigin!=null&&android.os.SystemClock.elapsedRealtime()-locatedAt<=600000&&MapResultsLogic.coordinates(locatedOrigin.getLatitude(),locatedOrigin.getLongitude())){
            return new MapResultsLogic.Origin(locatedOrigin.getLatitude(),locatedOrigin.getLongitude(),"Vị trí thiết bị đã xác định trong 10 phút qua");
        }
        return null;
    }
    private void showResultsSheet(){
        if(routeOverlayActive()||results.isEmpty()||isFinishing()||isDestroyed())return;
        dismissResultsSheet();updateResultsAction();final int generation=resultsGeneration;final MapResultsLogic.Origin origin=resultsOrigin();
        List<MapResultsLogic.Entry<FullApiModels.MapPlaceItem>> entries=new ArrayList<>();java.util.EnumSet<MapResultsLogic.Category> present=java.util.EnumSet.noneOf(MapResultsLogic.Category.class);
        for(int i=0;i<results.size();i++){
            FullApiModels.MapPlaceItem p=results.get(i);if(!MapResultsLogic.coordinates(p.lat,p.lng))continue;
            entries.add(new MapResultsLogic.Entry<>(p,i,p.getDisplayName(),FormatUtils.safeText(p.address,p.destination),p.types,p.lat,p.lng));present.addAll(MapResultsLogic.categories(p.types));
        }
        if(entries.isEmpty())return;
        var dialog=new com.google.android.material.bottomsheet.BottomSheetDialog(this);resultsSheet=dialog;
        var root=new android.widget.LinearLayout(this);root.setOrientation(android.widget.LinearLayout.VERTICAL);root.setPadding(dp(16),dp(12),dp(16),dp(12));root.setBackgroundResource(R.drawable.gs_paper);
        var header=new android.widget.LinearLayout(this);header.setOrientation(android.widget.LinearLayout.HORIZONTAL);header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        var title=resultsText("Địa điểm đã tải",20,R.color.gs_text_primary,true);header.addView(title,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        var close=resultsText("Đóng",14,R.color.gs_primary,true);close.setMinHeight(dp(48));close.setMinWidth(dp(48));close.setGravity(android.view.Gravity.CENTER);close.setOnClickListener(v->dialog.dismiss());header.addView(close,new android.widget.LinearLayout.LayoutParams(-2,-2));root.addView(header);
        var note=resultsText("Chỉ gồm kết quả hiện có trên bản đồ, không phải toàn bộ địa điểm xung quanh.",12,R.color.gs_text_secondary,false);root.addView(note);
        var source=resultsText(origin==null?"Chưa có điểm xuất phát. Có thể ghim điểm hoặc dùng nút Vị trí của tôi để sắp theo khoảng cách.":origin.label()+" · Khoảng cách đường chim bay (ước tính), không phải đường đi.",12,R.color.gs_text_secondary,false);if(origin!=null&&!googleMaps.isActive())source.setText(source.getText()+"\nVòng tròn chỉ hiện khi Google Maps sẵn sàng; vẫn lọc được các điểm đã tải.");source.setPadding(0,dp(5),0,dp(7));root.addView(source);
        var query=new android.widget.EditText(this);query.setSingleLine(true);query.setInputType(android.text.InputType.TYPE_CLASS_TEXT);query.setImeOptions(EditorInfo.IME_ACTION_DONE);query.setTextSize(15);query.setHint("Tìm tên hoặc địa chỉ");query.setContentDescription("Lọc địa điểm theo tên hoặc địa chỉ");query.setMinHeight(dp(48));query.setPadding(dp(12),0,dp(12),0);query.setBackgroundResource(R.drawable.gs_mist);root.addView(query,new android.widget.LinearLayout.LayoutParams(-1,-2));
        var filters=new android.widget.LinearLayout(this);filters.setOrientation(android.widget.LinearLayout.HORIZONTAL);filters.setGravity(android.view.Gravity.CENTER_VERTICAL);
        List<MapResultsLogic.Category> categories=new ArrayList<>();categories.add(null);categories.addAll(present);List<String> catLabels=new ArrayList<>();catLabels.add("Tất cả loại");for(var category:present)catLabels.add(category.label);
        var categorySpinner=new android.widget.Spinner(this);categorySpinner.setContentDescription("Lọc theo loại địa điểm");categorySpinner.setMinimumHeight(dp(48));categorySpinner.setAdapter(resultsSpinner(catLabels));
        List<String> sortLabels=new ArrayList<>(java.util.Arrays.asList("Thứ tự kết quả","Tên A–Z"));if(origin!=null)sortLabels.add("Gần điểm xuất phát nhất");
        var sortSpinner=new android.widget.Spinner(this);sortSpinner.setContentDescription("Sắp xếp danh sách địa điểm");sortSpinner.setMinimumHeight(dp(48));sortSpinner.setAdapter(resultsSpinner(sortLabels));
        filters.addView(categorySpinner,new android.widget.LinearLayout.LayoutParams(0,-2,1));filters.addView(sortSpinner,new android.widget.LinearLayout.LayoutParams(0,-2,1));root.addView(filters);
        final android.widget.Spinner radiusSpinner;
        if(origin!=null){
            var radiusRow=new android.widget.LinearLayout(this);radiusRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);radiusRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            var label=resultsText("Bán kính đường chim bay",13,R.color.gs_text_secondary,true);radiusRow.addView(label,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            radiusSpinner=new android.widget.Spinner(this);radiusSpinner.setTag("map_radius_filter");radiusSpinner.setContentDescription("Bán kính quanh điểm xuất phát");radiusSpinner.setMinimumHeight(dp(48));radiusSpinner.setAdapter(resultsSpinner(java.util.Arrays.asList("Tất cả","1 km","3 km","5 km","10 km")));radiusSpinner.setSelection(MapResultsLogic.radiusIndex(radiusKm));radiusRow.addView(radiusSpinner,new android.widget.LinearLayout.LayoutParams(0,-2,1));root.addView(radiusRow);
        }else radiusSpinner=null;
        var count=resultsText("",13,R.color.gs_primary,true);count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);count.setPadding(0,dp(4),0,dp(4));root.addView(count);
        var empty=resultsText("Không có điểm khớp bộ lọc. Thử tên hoặc loại khác.",14,R.color.gs_text_secondary,false);empty.setGravity(android.view.Gravity.CENTER);empty.setPadding(dp(8),dp(18),dp(8),dp(18));empty.setVisibility(View.GONE);root.addView(empty);
        var recycler=new androidx.recyclerview.widget.RecyclerView(this);recycler.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));recycler.setClipToPadding(false);
        var rows=new ArrayList<MapResultsLogic.Row<FullApiModels.MapPlaceItem>>();
        var adapter=new androidx.recyclerview.widget.RecyclerView.Adapter<MapResultHolder>(){
            @NonNull @Override public MapResultHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent,int type){return new MapResultHolder();}
            @Override public void onBindViewHolder(@NonNull MapResultHolder holder,int position){
                var row=rows.get(position);holder.name.setText(row.entry().name());holder.address.setText(FormatUtils.safeText(row.entry().address(),"Chưa có địa chỉ"));holder.category.setText(MapResultsLogic.labels(row.categories()));
                holder.distance.setVisibility(row.distanceKm()==null?View.GONE:View.VISIBLE);if(row.distanceKm()!=null)holder.distance.setText(formatStraightDistance(row.distanceKm()));
                holder.itemView.setOnClickListener(v->{
                    if(generation!=resultsGeneration||routeOverlayActive()||!results.contains(row.entry().place())){dialog.dismiss();return;}
                    dialog.dismiss();showPlacePreview(row.entry().place());
                });
            }
            @Override public int getItemCount(){return rows.size();}
        };recycler.setAdapter(adapter);root.addView(recycler,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        Runnable update=()->{
            if(generation!=resultsGeneration)return;
            int index=categorySpinner.getSelectedItemPosition();MapResultsLogic.Category selected=index>=0&&index<categories.size()?categories.get(index):null;
            int order=sortSpinner.getSelectedItemPosition();MapResultsLogic.Sort sort=order==1?MapResultsLogic.Sort.NAME:order==2?MapResultsLogic.Sort.DISTANCE:MapResultsLogic.Sort.LOADED;
            if(!java.util.Objects.equals(origin,resultsOrigin())){resetRadiusFilter();dialog.dismiss();updateResultsAction();return;}
            int selectedRadius=radiusSpinner==null?0:MapResultsLogic.radiusForIndex(radiusSpinner.getSelectedItemPosition());
            if(radiusKm!=selectedRadius){radiusKm=selectedRadius;radiusOrigin=radiusKm>0?origin:null;updateResultsAction();}
            rows.clear();rows.addAll(MapResultsLogic.rows(entries,query.getText().toString(),selected,sort,origin,selectedRadius));
            count.setText(rows.size()+" / "+entries.size()+" điểm đã tải"+(selectedRadius>0?" · Bán kính "+selectedRadius+" km":""));empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);recycler.setVisibility(rows.isEmpty()?View.GONE:View.VISIBLE);adapter.notifyDataSetChanged();if(!rows.isEmpty())recycler.scrollToPosition(0);
        };
        query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}public void afterTextChanged(android.text.Editable e){}});
        var filterListener=new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){update.run();}public void onNothingSelected(android.widget.AdapterView<?> parent){}};
        categorySpinner.setOnItemSelectedListener(filterListener);sortSpinner.setOnItemSelectedListener(filterListener);if(radiusSpinner!=null)radiusSpinner.setOnItemSelectedListener(filterListener);
        dialog.setContentView(root);dialog.setOnDismissListener(d->{if(resultsSheet==dialog)resultsSheet=null;});
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        root.setFocusableInTouchMode(true);root.requestFocus();
        // Fixed viewport gives rows a bounded, recyclable region instead of building a long stack of cards.
        android.view.View sheet=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);if(sheet!=null){var lp=sheet.getLayoutParams();lp.height=-1;sheet.setLayoutParams(lp);dialog.getBehavior().setMaxHeight((int)(getResources().getDisplayMetrics().heightPixels*.84f));}
        dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);update.run();
    }
    private android.widget.ArrayAdapter<String> resultsSpinner(List<String> options){
        var adapter=new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_item,options);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);return adapter;
    }
    private android.widget.TextView resultsText(String label,int size,int color,boolean bold){
        var text=new android.widget.TextView(this);text.setText(label);text.setTextSize(size);text.setTextColor(getColor(color));if(bold)text.setTypeface(text.getTypeface(),android.graphics.Typeface.BOLD);return text;
    }
    private String formatStraightDistance(double km){return km<1?String.format(Locale.forLanguageTag("vi-VN"),"≈ %.0f m",km*1000):String.format(Locale.forLanguageTag("vi-VN"),"≈ %.1f km",km);}
    private final class MapResultHolder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
        final android.widget.TextView name,address,category,distance;
        MapResultHolder(){super(new android.widget.LinearLayout(InteractiveMapActivity.this));var row=(android.widget.LinearLayout)itemView;row.setOrientation(android.widget.LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(10),dp(12),dp(10));row.setMinimumHeight(dp(78));row.setBackgroundResource(R.drawable.gs_mist);row.setFocusable(true);
            var info=new android.widget.LinearLayout(InteractiveMapActivity.this);info.setOrientation(android.widget.LinearLayout.VERTICAL);row.addView(info,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            name=resultsText("",15,R.color.gs_text_primary,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(name);
            address=resultsText("",13,R.color.gs_text_secondary,false);address.setMaxLines(2);address.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(address);
            category=resultsText("",12,R.color.gs_primary,true);category.setMaxLines(2);info.addView(category);
            distance=resultsText("",13,R.color.gs_primary,true);distance.setPadding(dp(8),0,0,0);row.addView(distance,new android.widget.LinearLayout.LayoutParams(-2,-2));
            var lp=new androidx.recyclerview.widget.RecyclerView.LayoutParams(-1,-2);lp.bottomMargin=dp(6);row.setLayoutParams(lp);
        }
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
        EnvironmentTheme chosen=EnvironmentTheme.detect(place.getDisplayName());
        if(chosen==null&&!EnvironmentTheme.explicitAmbiguous(place.getDisplayName()))chosen=EnvironmentVisuals.destinationContext(place.destination);
        EnvironmentVisuals.activateContext(this,chosen);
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
            if (p != null && p.lat != null && p.lng != null && !MapPlaceIdentity.same(p,destination)) choices.add(p);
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
        manualCamera = false;
        binding.btnDrawRoute.setText("Xóa tuyến");
        binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Marker || o instanceof RoutePins);
        binding.mapRow.removeAllViews();
        var route = new ArrayList<>(places);
        nativeRoutePlaces = new ArrayList<>(route);
        dismissResultsSheet();updateResultsAction();
        lastPinGroups=java.util.Collections.emptyList();
        refreshNativeRoutePins();
        mapView.getOverlays().add(new RoutePins(mapView, route, index -> showPlacePreview(route.get(index))));
        for (int i = 0; i < route.size(); i++) addPlaceCard(route.get(i),i+1);
        mapView.invalidate();
        binding.mapCards.scrollTo(0, 0);
        closePreview();
        List<FullApiModels.LatLngPoint> points = MapPlaceIdentity.routePoints(places);
        if (points.size() >= 2) requestAndDrawRoute(points.get(0), points.get(points.size() - 1),
                new ArrayList<>(points.subList(1,points.size() - 1)));
        else {
            routeVersion++;
            if (routing != null) routing.cancel();
            binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Polyline);
            googleMaps.clearRoute();
            binding.travelModes.setVisibility(View.GONE);
            binding.tvRouteSummary.setText("Các điểm cùng vị trí · Không cần di chuyển");
            binding.tvRouteSummary.setVisibility(View.VISIBLE);
            binding.tvRouteSummary.setOnClickListener(null);
            if (!points.isEmpty()) centerOn(new GeoPoint(points.get(0).lat,points.get(0).lng));
            mapView.invalidate();
        }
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
                            if (!manualCamera) googleMaps.bounds(routeGeo, pad, Motion.enabled(), 16.3f);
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
        resetRadiusFilter();
        dismissResultsSheet();
        mapView.removeCallbacks(updatePins);
        routeVersion++;
        if (routing != null) routing.cancel();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        binding.mapInteractive.onResume();updateResultsAction();
    }

    @Override
    protected void onPause() {
        if(mapView!=null)mapView.removeCallbacks(radiusExpiry);
        super.onPause();
        binding.mapInteractive.onPause();
    }
}
