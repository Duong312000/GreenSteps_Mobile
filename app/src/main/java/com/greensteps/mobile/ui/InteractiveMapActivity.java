package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityInteractiveMapBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.MapMarkerHelper;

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
    private final List<FullApiModels.MapPlaceItem> currentPlaces = new ArrayList<>();
    private FullApiModels.MapPlaceItem selectedPlace;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());

        binding = ActivityInteractiveMapBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopMarginInset(binding.topFloatingBar);
        InsetsHelper.applyBottomInset(binding.panelPlacePreview);

        binding.btnBack.setOnClickListener(v -> finish());
        mapView = binding.mapInteractive;
        mapView.setTileSource(EsriTileSource.create());
        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(12.5);
        mapView.getController().setCenter(new GeoPoint(11.9404, 108.4583));

        binding.etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etMapSearch.getText() == null ? "" : binding.etMapSearch.getText().toString().trim();
                if (!q.isEmpty()) searchPlaces(q);
                return true;
            }
            return false;
        });

        binding.btnDrawRoute.setEnabled(false);
        binding.btnDrawRoute.setOnClickListener(v -> drawRouteBetweenPlaces());
        binding.btnMapRouteToHere.setOnClickListener(v -> routeToSelectedPlace());
        binding.btnMapOpenItinerary.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("tab", R.id.nav_itinerary);
            startActivity(i);
            finish();
        });

        loadPopularPlaces();
    }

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

    private void searchPlaces(String q) {
        int version = ++placesVersion;
        ApiClient.get(this).searchMapPlaces(q).enqueue(new Callback<>() {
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

    private void renderMarkers(List<FullApiModels.MapPlaceItem> list) {
        if (list == null || list.isEmpty()) {
            routeVersion++;
            currentPlaces.clear();
            binding.mapInteractive.getOverlays().clear();
            binding.mapInteractive.invalidate();
            binding.btnDrawRoute.setEnabled(false);
            binding.btnDrawRoute.setText("Cần 2 điểm");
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
        if (count < 2) Toast.makeText(this, "Tìm khu vực có ít nhất hai địa điểm để vẽ tuyến.", Toast.LENGTH_LONG).show();
        selectedPlace = null;
        binding.panelPlacePreview.setVisibility(View.GONE);
        routeVersion++;
        currentPlaces.clear();
        currentPlaces.addAll(list);
        binding.mapInteractive.getOverlays().clear();
        binding.tvRouteSummary.setVisibility(View.GONE);

        GeoPoint firstPoint = null;
        int idx = 1;
        for (FullApiModels.MapPlaceItem p : list) {
            if (p.lat == null || p.lng == null) continue;
            final int pinIndex = idx++;
            GeoPoint gp = new GeoPoint(p.lat, p.lng);
            if (firstPoint == null) firstPoint = gp;

            Marker marker = new Marker(binding.mapInteractive);
            marker.setPosition(gp);
            marker.setTitle(p.getDisplayName());
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            marker.setIcon(MapMarkerHelper.createNumberedPin(this, pinIndex, p.getDisplayName()));
            marker.setOnMarkerClickListener((m, mapView) -> {
                showPlacePreview(p);
                return true;
            });
            binding.mapInteractive.getOverlays().add(marker);

            String imgUrl = p.getDisplayImage();
            if (!imgUrl.isEmpty()) {
                Glide.with(this)
                        .asBitmap()
                        .load(imgUrl)
                        .circleCrop()
                        .into(new CustomTarget<Bitmap>(96, 96) {
                            @Override
                            public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                                marker.setIcon(MapMarkerHelper.createPhotoPin(InteractiveMapActivity.this, resource, p.getDisplayName(), pinIndex));
                                binding.mapInteractive.invalidate();
                            }

                            @Override
                            public void onLoadCleared(@Nullable Drawable placeholder) {}
                        });
            }
        }
        if (firstPoint != null) {
            binding.mapInteractive.getController().animateTo(firstPoint);
        }
        binding.mapInteractive.invalidate();
    }

    private void showPlacePreview(FullApiModels.MapPlaceItem place) {
        int version = placesVersion;
        selectedPlace = place;
        binding.panelPlacePreview.setVisibility(View.VISIBLE);
        Motion.rise(binding.panelPlacePreview);
        binding.tvMapPlaceTitle.setText(place.getDisplayName());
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
                        String info = FormatUtils.safeText(det.address, "");
                        if (det.hours != null && !det.hours.isEmpty()) info += " • " + det.hours;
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

    private void routeToSelectedPlace() { pickRoute(selectedPlace); }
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
        List<FullApiModels.LatLngPoint> points = new ArrayList<>();
        for (var place : places) points.add(new FullApiModels.LatLngPoint(place.lat, place.lng));
        if (points.size() >= 2) requestAndDrawRoute(points.get(0), points.get(points.size() - 1),
                new ArrayList<>(points.subList(1,points.size() - 1)));
    }

    private int routeVersion;

    private void requestAndDrawRoute(FullApiModels.LatLngPoint origin,
                                     FullApiModels.LatLngPoint dest,
                                     List<FullApiModels.LatLngPoint> waypoints) {
        int version = ++routeVersion;
        ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(origin, dest, waypoints, "DRIVING"))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                           @NonNull Response<FullApiModels.RouteResponse> response) {
                        if (version != routeVersion || isDestroyed()) return;
                        List<GeoPoint> routeGeo = new ArrayList<>();
                        if (response.isSuccessful() && response.body() != null) {
                            FullApiModels.RouteResponse res = response.body();
                            List<FullApiModels.LatLngPoint> path = res.getBestPath();
                            if (path != null) {
                                for (FullApiModels.LatLngPoint gp : path) {
                                    routeGeo.add(new GeoPoint(gp.lat, gp.lng));
                                }
                            }
                            if (routeGeo.size() >= 2 && res.distanceKm > 0) {
                                binding.tvRouteSummary.setVisibility(View.VISIBLE);
        Motion.rise(binding.tvRouteSummary);
                                binding.tvRouteSummary.setText(String.format(Locale.US,
                                        "Lộ trình: %.1f km • %.0f phút", res.distanceKm, res.durationMin));
                            }
                        }
                        if (routeGeo.size() < 2) {
                            Toast.makeText(InteractiveMapActivity.this,"Không có dữ liệu tuyến đường.",Toast.LENGTH_SHORT).show();
                            return;
                        }
                        binding.mapInteractive.getOverlays().removeIf(o -> o instanceof Polyline);
                        if (response.body().distanceKm <= 0) binding.tvRouteSummary.setVisibility(View.GONE);
                        Polyline line = new Polyline();
                        line.setPoints(routeGeo);
                        line.getOutlinePaint().setColor(Color.parseColor("#055E44"));
                        line.getOutlinePaint().setStrokeWidth(8f);
                        binding.mapInteractive.getOverlays().add(line);
                        binding.mapInteractive.invalidate();
                    }

                    @Override
                    public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) {
                        if (version != routeVersion || isDestroyed()) return;
                        Toast.makeText(InteractiveMapActivity.this, "Không tính được tuyến đường.", Toast.LENGTH_SHORT).show();
                    }
                });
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
