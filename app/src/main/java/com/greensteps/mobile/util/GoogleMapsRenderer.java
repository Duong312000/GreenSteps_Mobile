package com.greensteps.mobile.util;

import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.maps.CameraUpdate;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Google Maps SDK renderer with an explicitly labeled, functioning Esri fallback. */
public final class GoogleMapsRenderer implements DefaultLifecycleObserver {
    public static final class Pin {
        public final GeoPoint point;
        public final String title;
        final Drawable icon;
        final Runnable click;
        public Pin(GeoPoint point, String title, Drawable icon, Runnable click) {
            this.point = point;
            this.title = title;
            this.icon = icon;
            this.click = click;
        }
    }

    private final AppCompatActivity activity;
    private final MapView fallback;
    private final FrameLayout parent;
    private final TextView source;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private com.google.android.gms.maps.MapView view;
    private GoogleMap map;
    private boolean active, destroyed, timedOut;
    private final List<Pin> pins = new ArrayList<>();
    private final List<Marker> renderedPins = new ArrayList<>();
    private com.google.android.gms.maps.model.Polyline renderedRoute;
    private List<GeoPoint> route = new ArrayList<>();
    private int routeColor = 0xff055e44;
    private float routeWidth = 8f;
    private Runnable cameraIdle, activated;
    private Consumer<GeoPoint> mapClick;
    private Consumer<GoogleMap> pendingCamera;
    private int paddingTop, paddingBottom;
    private float initialZoom = 13f;

    public GoogleMapsRenderer(AppCompatActivity activity, MapView fallback,
                              int labelTopDp, int topPaddingDp, int bottomPaddingDp) {
        this.activity = activity;
        this.fallback = fallback;
        parent = (FrameLayout) fallback.getParent();
        paddingTop = dp(topPaddingDp);
        paddingBottom = dp(bottomPaddingDp);
        source = new TextView(activity);
        source.setTextSize(11);
        source.setTextColor(0xff214a39);
        source.setPadding(dp(8), dp(4), dp(8), dp(4));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xeeffffff);
        bg.setCornerRadius(dp(8));
        source.setBackground(bg);
        FrameLayout.LayoutParams label = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        label.topMargin = dp(labelTopDp);
        label.setMarginEnd(dp(8));
        parent.addView(source, label);
        source.setText("Esri · Google Maps chưa được cấu hình");
        fallback.setContentDescription("Bản đồ Esri");
    }

    /** Start when the map surface is visible. A missing key never launches the SDK. */
    public void start() {
        if (destroyed || view != null || timedOut) return;
        String key;
        try {
            var info = activity.getPackageManager().getApplicationInfo(activity.getPackageName(), PackageManager.GET_META_DATA);
            key = info.metaData == null ? "" : info.metaData.getString("com.google.android.geo.API_KEY", "");
        } catch (PackageManager.NameNotFoundException ex) { key = ""; }
        if (key == null || key.trim().isEmpty()) return;
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity) != ConnectionResult.SUCCESS) {
            source.setText("Esri · Thiết bị chưa sẵn sàng cho Google Maps");
            return;
        }
        source.setText("Esri · Đang tải Google Maps…");
        try {
            view = new com.google.android.gms.maps.MapView(activity);
            view.setAlpha(0f);
            view.setVisibility(View.INVISIBLE);
            parent.addView(view, parent.indexOfChild(fallback) + 1,
                    new FrameLayout.LayoutParams(-1, -1));
            view.onCreate(null);
            // The map must be visible (but transparent) while loading tiles.
            view.setVisibility(View.VISIBLE);
            // Keep existing floating controls above the native map.
            activity.getLifecycle().addObserver(this);
            view.getMapAsync(google -> {
                if (destroyed || timedOut) return;
                map = google;
                map.getUiSettings().setMapToolbarEnabled(false);
                map.getUiSettings().setCompassEnabled(true);
                map.getUiSettings().setRotateGesturesEnabled(false);
                map.getUiSettings().setTiltGesturesEnabled(false);
                map.setPadding(0, paddingTop, 0, paddingBottom);
                map.setOnMarkerClickListener(marker -> {
                    Object tag = marker.getTag();
                    if (tag instanceof Runnable) { ((Runnable) tag).run(); return true; }
                    return false;
                });
                map.setOnMapClickListener(point -> {
                    if (mapClick != null) mapClick.accept(new GeoPoint(point.latitude, point.longitude));
                });
                map.setOnCameraIdleListener(() -> {
                    if (active && cameraIdle != null) cameraIdle.run();
                });
                if (pendingCamera != null) pendingCamera.accept(map);
                renderPins();
                renderRoute();
                map.setOnMapLoadedCallback(() -> {
                    if (destroyed || timedOut) return;
                    active = true;
                    view.setAlpha(1f);
                    fallback.setVisibility(View.INVISIBLE);
                    source.setVisibility(View.GONE);
                    if (activated != null) activated.run();
                });
            });
            handler.postDelayed(() -> {
                if (!active && !destroyed) {
                    timedOut = true;
                    if (view != null) view.setVisibility(View.GONE);
                    map = null;
                    fallback.setVisibility(View.VISIBLE);
                    source.setText("Esri · Google Maps chưa tải được");
                    Log.w("GreenStepsMaps", "Native map unavailable; check Android SDK key and network");
                }
            }, 15000);
        } catch (RuntimeException failure) {
            timedOut = true;
            if (view != null) view.setVisibility(View.GONE);
            map = null;
            fallback.setVisibility(View.VISIBLE);
            source.setText("Esri · Google Maps chưa tải được");
            Log.w("GreenStepsMaps", "Native map initialization failed");
        }
    }

    public boolean isActive() { return active; }

    /** Keep Google's logo and attribution above overlaid app cards and controls. */
    public void setPaddingPx(int top, int bottom) {
        int safeTop = Math.max(0, top), safeBottom = Math.max(0, bottom);
        if (paddingTop == safeTop && paddingBottom == safeBottom) return;
        paddingTop = safeTop;
        paddingBottom = safeBottom;
        if (map != null) map.setPadding(0, paddingTop, 0, paddingBottom);
    }
    public void setCameraIdle(Runnable runnable) { cameraIdle = runnable; }
    public void setActivated(Runnable runnable) { activated = runnable; }
    public void setMapClick(Consumer<GeoPoint> consumer) { mapClick = consumer; }

    public Point toPixels(GeoPoint point) {
        if (active && map != null) return map.getProjection().toScreenLocation(latLng(point));
        return fallback.getProjection().toPixels(point, null);
    }

    public void initialCamera(GeoPoint point, float zoom) {
        initialZoom = zoom;
        camera(google -> google.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng(point), zoom)));
    }

    private void camera(Consumer<GoogleMap> action) {
        pendingCamera = action;
        if (map != null) action.accept(map);
    }

    public void center(GeoPoint point, boolean animate) {
        camera(google -> {
            CameraUpdate update = active ? CameraUpdateFactory.newLatLng(latLng(point))
                    : CameraUpdateFactory.newLatLngZoom(latLng(point), initialZoom);
            if (animate && active) google.animateCamera(update); else google.moveCamera(update);
        });
    }

    public void bounds(List<GeoPoint> points, int paddingPx, boolean animate, float maxZoom) {
        if (points == null || points.isEmpty()) return;
        LatLngBounds.Builder bounds = LatLngBounds.builder();
        for (GeoPoint point : points) bounds.include(latLng(point));
        LatLngBounds value = bounds.build();
        camera(google -> {
            if (destroyed || timedOut || view == null) return;
            if (view.getWidth() <= 0 || view.getHeight() <= 0) {
                view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                            int oldL, int oldT, int oldR, int oldB) {
                        if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
                        v.removeOnLayoutChangeListener(this);
                        if (!destroyed && !timedOut) bounds(points, paddingPx, animate, maxZoom);
                    }
                });
                return;
            }
            int width = Math.max(1, view.getWidth() - 2 * paddingPx);
            int height = Math.max(1, view.getHeight() - paddingTop - paddingBottom - 2 * paddingPx);
            CameraUpdate update = CameraUpdateFactory.newLatLngBounds(value, width, height, 0);
            google.moveCamera(update);
            if (google.getCameraPosition().zoom > maxZoom) google.moveCamera(CameraUpdateFactory.zoomTo(maxZoom));
        });
    }

    public void setPins(List<Pin> values) {
        pins.clear();
        if (values != null) pins.addAll(values);
        renderPins();
    }

    public void clear() { setPins(null); clearRoute(); }

    public void clearRoute() {
        route.clear();
        renderRoute();
    }

    public void setRoute(List<GeoPoint> path, int color, float width) {
        route = new ArrayList<>(path);
        routeColor = color;
        routeWidth = width;
        renderRoute();
    }

    private void renderPins() {
        if (map == null) return;
        for (Marker marker : renderedPins) marker.remove();
        renderedPins.clear();
        for (Pin pin : pins) {
            if (pin == null || pin.point == null) continue;
            MarkerOptions options = new MarkerOptions().position(latLng(pin.point)).title(pin.title).anchor(.5f, 1f);
            if (pin.icon != null) options.icon(BitmapDescriptorFactory.fromBitmap(bitmap(pin.icon)));
            Marker marker = map.addMarker(options);
            if (marker != null) {
                marker.setTag(pin.click);
                renderedPins.add(marker);
            }
        }
    }

    private void renderRoute() {
        if (map == null) return;
        if (renderedRoute != null) { renderedRoute.remove(); renderedRoute = null; }
        if (route.size() < 2) return;
        ArrayList<LatLng> points = new ArrayList<>();
        for (GeoPoint point : route) points.add(latLng(point));
        renderedRoute = map.addPolyline(new PolylineOptions().addAll(points).color(routeColor).width(routeWidth));
    }

    private static Bitmap bitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable && ((BitmapDrawable)drawable).getBitmap() != null)
            return ((BitmapDrawable)drawable).getBitmap();
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, drawable.getIntrinsicWidth()),
                Math.max(1, drawable.getIntrinsicHeight()), Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static LatLng latLng(GeoPoint point) { return new LatLng(point.getLatitude(), point.getLongitude()); }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    @Override public void onStart(LifecycleOwner owner) { if (view != null) view.onStart(); }
    @Override public void onResume(LifecycleOwner owner) { if (view != null) view.onResume(); }
    @Override public void onPause(LifecycleOwner owner) { if (view != null) view.onPause(); }
    @Override public void onStop(LifecycleOwner owner) { if (view != null) view.onStop(); }
    @Override public void onDestroy(LifecycleOwner owner) {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        if (view != null) view.onDestroy();
        view = null;
        map = null;
    }
    public void lowMemory() { if (view != null && !destroyed) view.onLowMemory(); }
}
