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

/** Native Google Maps SDK renderer. Never silently switches to a different provider. */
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
    private boolean lifecycleAttached, locationVisible;
    private int loadGeneration;
    private final List<Pin> pins = new ArrayList<>();
    // One native marker per coordinate bucket. Callback is mutable Java state, not an
    // expensive marker recreation or SDK tag update on every autosave/search refresh.
    private static final class RenderedPin {
        final String key;
        final Marker marker;
        MapOverlayDelta.MarkerState state;
        List<Pin> group;
        RenderedPin(String key,Marker marker,MapOverlayDelta.MarkerState state,List<Pin> group){
            this.key=key;this.marker=marker;this.state=state;this.group=group;
        }
    }
    private final java.util.LinkedHashMap<String,RenderedPin> renderedPins = new java.util.LinkedHashMap<>();
    private com.google.android.gms.maps.model.Polyline renderedRoute, routeHalo;
    private com.google.android.gms.maps.model.Circle resultRadiusCircle;
    private LatLng resultRadiusCenter;
    private double resultRadiusMeters;
    private android.animation.ValueAnimator routeFade;
    private int cameraVersion;
    private LatLng selectedPoint;
    private GeoPoint legFrom,legTo;
    private String selectedTitle;
    private boolean gestureMoving;
    private List<GeoPoint> route = new ArrayList<>();
    private double[] routeCoordinates=new double[0];
    private int routeColor = 0xff055e44;
    private float routeWidth = 8f;
    private Runnable cameraIdle, activated, gestureStarted;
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
        fallback.setUseDataConnection(false);
        fallback.setVisibility(View.INVISIBLE);
        parent.setBackgroundColor(androidx.core.content.ContextCompat.getColor(activity,com.greensteps.mobile.R.color.gs_bg_canvas));
        fallback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        source.setText("Google Maps \u00b7 \u0110ang t\u1ea3i b\u1ea3n \u0111\u1ed3\u2026");
        source.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        source.setElevation(dp(2));
    }

    private void showFailure(String message, boolean retry) {
        active=false;timedOut=true;
        if(view!=null){view.animate().cancel();view.setAlpha(0f);view.setVisibility(View.INVISIBLE);}
        fallback.setVisibility(View.INVISIBLE);
        source.setVisibility(View.VISIBLE);source.setText(message+(retry?" \u00b7 Th\u1eed l\u1ea1i":""));
        source.setClickable(retry);source.setFocusable(retry);
        source.setOnClickListener(retry?v->retry():null);
    }

    private void retry(){
        if(destroyed)return;
        ++loadGeneration;handler.removeCallbacksAndMessages(null);
        finishRouteFade();removeResultRadiusCircle();forgetPins();renderedRoute=null;routeHalo=null;map=null;
        if(view!=null){
            if(activity.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))view.onPause();
            if(activity.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))view.onStop();
            view.onDestroy();parent.removeView(view);view=null;
        }
        timedOut=false;active=false;start();
    }

    /** Start when the map surface is visible. A missing key never launches the SDK. */
    public void start() {
        if (destroyed || view != null || timedOut) return;
        final int attempt=++loadGeneration;
        String key;
        try {
            var info = activity.getPackageManager().getApplicationInfo(activity.getPackageName(), PackageManager.GET_META_DATA);
            key = info.metaData == null ? "" : info.metaData.getString("com.google.android.geo.API_KEY", "");
        } catch (PackageManager.NameNotFoundException ex) { key = ""; }
        if (key == null || key.trim().isEmpty()) {showFailure("Google Maps ch\u01b0a \u0111\u01b0\u1ee3c c\u1ea5u h\u00ecnh",false);return;}
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity) != ConnectionResult.SUCCESS) {
            showFailure("Thi\u1ebft b\u1ecb ch\u01b0a s\u1eb5n s\u00e0ng cho Google Maps",true);return;
        }
        source.setVisibility(View.VISIBLE);source.setText("Google Maps \u00b7 \u0110ang t\u1ea3i b\u1ea3n \u0111\u1ed3\u2026");source.setOnClickListener(null);source.setClickable(false);
        fallback.setVisibility(View.INVISIBLE);
        try {
            view = new com.google.android.gms.maps.MapView(activity);
            view.setAlpha(0f);view.setVisibility(View.VISIBLE);
            parent.addView(view, parent.indexOfChild(fallback) + 1,new FrameLayout.LayoutParams(-1, -1));
            view.onCreate(null);
            if(!lifecycleAttached){activity.getLifecycle().addObserver(this);lifecycleAttached=true;}
            else {if(activity.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))view.onStart();if(activity.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))view.onResume();}
            view.getMapAsync(google -> {
                if(destroyed||timedOut||attempt!=loadGeneration)return;
                map = google;
                // Let the native surface render tiles progressively; keep the loading label until complete.
                view.setAlpha(1f);
                map.getUiSettings().setMapToolbarEnabled(false);
                map.getUiSettings().setCompassEnabled(true);
                map.getUiSettings().setRotateGesturesEnabled(false);
                map.getUiSettings().setTiltGesturesEnabled(false);
                map.setPadding(0, paddingTop, 0, paddingBottom);
                if(locationVisible)showMyLocation();
                map.setOnMarkerClickListener(marker -> {
                    if(destroyed||timedOut||attempt!=loadGeneration)return true;
                    Object tag=marker.getTag();
                    if(!(tag instanceof RenderedPin))return false;
                    RenderedPin pin=(RenderedPin)tag;
                    // Ignore a queued callback from a removed/retried bucket. Read
                    // current Java metadata, not a stale Marker position/title.
                    if(pin.group==null||renderedPins.get(pin.key)!=pin)return true;
                    selectMarker(new LatLng(pin.state.lat(),pin.state.lng()),pin.state.title());
                    if(legFrom!=null&&legTo!=null)return true; // Keep the leg panel stable during route review.
                    if(pin.group.size()>1){choosePin(pin,pin.group);return true;}
                    Runnable click=pin.group.get(0).click;
                    if(click!=null){click.run();return true;}
                    return false;
                });
                map.setOnMapClickListener(point -> { if(mapClick!=null)mapClick.accept(new GeoPoint(point.latitude,point.longitude)); });
                map.setOnCameraMoveStartedListener(reason -> {
                    gestureMoving=reason==GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE;
                    if(gestureMoving){++cameraVersion;pendingCamera=null;if(gestureStarted!=null)gestureStarted.run();}
                });
                map.setOnCameraIdleListener(()->{gestureMoving=false;if(active&&cameraIdle!=null)cameraIdle.run();});
                if(pendingCamera!=null)pendingCamera.accept(map);
                renderPins();renderRoute();renderResultRadius();
                map.setOnMapLoadedCallback(()->{
                    if(destroyed||timedOut||attempt!=loadGeneration)return;
                    active=true;view.setAlpha(1f);fallback.setVisibility(View.INVISIBLE);source.setVisibility(View.GONE);
                    if(activated!=null)activated.run();
                });
            });
            handler.postDelayed(()->{
                if(!active&&!destroyed&&attempt==loadGeneration){
                    // Slow devices or connections can finish loading after 25s.
                    // Offer a retry without invalidating an in-progress successful load.
                    source.setText("Google Maps tải chậm · Thử lại");
                    source.setClickable(true);source.setFocusable(true);source.setOnClickListener(v->retry());
                    Log.w("GreenStepsMaps","Native map still loading");
                }
            },25000);
            handler.postDelayed(()->{
                if(!active&&!destroyed&&attempt==loadGeneration){
                    showFailure("Chưa tải được Google Maps",true);
                    Log.w("GreenStepsMaps","Native map unavailable after extended timeout");
                }
            },90000);
        }catch(RuntimeException failure){showFailure("Ch\u01b0a t\u1ea3i \u0111\u01b0\u1ee3c Google Maps",true);Log.w("GreenStepsMaps","Native map initialization failed");}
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
    public void setGestureStarted(Runnable runnable) { gestureStarted = runnable; }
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
        ++cameraVersion;
        pendingCamera = action;
        if (map != null) action.accept(map);
    }

    public void center(GeoPoint point, boolean animate) {
        camera(google -> {
            CameraUpdate update = active ? CameraUpdateFactory.newLatLng(latLng(point))
                    : CameraUpdateFactory.newLatLngZoom(latLng(point), initialZoom);
            applyCamera(google, update, animate, 350);
        });
    }

    public void bounds(List<GeoPoint> points, int paddingPx, boolean animate, float maxZoom) {
        if (points == null || points.isEmpty()) return;
        LatLngBounds.Builder bounds = LatLngBounds.builder();
        for (GeoPoint point : points) bounds.include(latLng(point));
        LatLngBounds value = bounds.build();
        camera(google -> {
            if (destroyed || timedOut || view == null) return;
            final int request = cameraVersion;
            if (view.getWidth() <= 0 || view.getHeight() <= 0) {
                view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                            int oldL, int oldT, int oldR, int oldB) {
                        if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
                        v.removeOnLayoutChangeListener(this);
                        if (!destroyed && !timedOut && request == cameraVersion && !gestureMoving) bounds(points, paddingPx, animate, maxZoom);
                    }
                });
                return;
            }
            int width = Math.max(1, view.getWidth() - 2 * paddingPx);
            int height = Math.max(1, view.getHeight() - paddingTop - paddingBottom - 2 * paddingPx);
            float density = activity.getResources().getDisplayMetrics().density;
            double dx = Math.abs(value.northeast.longitude - value.southwest.longitude) / 360d;
            dx = Math.min(dx, 1d - dx);
            double dy = Math.abs(mercator(value.northeast.latitude) - mercator(value.southwest.latitude));
            double capScale = 256d * Math.pow(2d, maxZoom) * density;
            // For short/single-point routes avoid a native zoom-in then zoom-out snap.
            CameraUpdate update = dx * capScale <= width && dy * capScale <= height
                    ? CameraUpdateFactory.newLatLngZoom(value.getCenter(), maxZoom)
                    : CameraUpdateFactory.newLatLngBounds(value, paddingPx);
            applyCamera(google, update, animate, 480);
        });
    }

    private static double mercator(double latitude) {
        double sin = Math.sin(Math.toRadians(Math.max(-85.05112878, Math.min(85.05112878, latitude))));
        return .5 - Math.log((1+sin)/(1-sin))/(4*Math.PI);
    }
    private boolean motionEnabled() {
        android.os.PowerManager power = (android.os.PowerManager) activity.getSystemService(android.content.Context.POWER_SERVICE);
        return (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled()) && (power == null || !power.isPowerSaveMode());
    }
    private void applyCamera(GoogleMap google, CameraUpdate update, boolean animate, int duration) {
        if (gestureMoving) return;
        if (animate && active && motionEnabled()) google.animateCamera(update,duration,null);
        else google.moveCamera(update);
    }
    public void selectMarker(GeoPoint point, String title) {
        selectMarker(point == null ? null : latLng(point), title);
    }
    private static String key(LatLng point){return point==null?null:MapPinGroups.key(point.latitude,point.longitude);}
    private static String key(GeoPoint point){return point==null?null:MapPinGroups.key(point.getLatitude(),point.getLongitude());}
    private void selectMarker(LatLng point, String title) {
        String old=key(selectedPoint),next=key(point);
        selectedPoint=point; selectedTitle=title;
        if(java.util.Objects.equals(old,next))return;
        updateZ(old,0f);updateZ(next,10f);
    }
    private void updateZ(String key,float z){
        RenderedPin p=renderedPins.get(key);if(p==null||p.state.z()==z)return;
        p.marker.setZIndex(z);var old=p.state;
        p.state=new MapOverlayDelta.MarkerState(old.lat(),old.lng(),old.title(),old.icon(),old.alpha(),z);
    }

    public void setPins(List<Pin> values) {
        pins.clear();
        if (values != null) pins.addAll(values);
        renderPins();
    }

    public void clear() { setPins(null); clearRoute(); selectedPoint=null;selectedTitle=null; }

    public void clearRoute() {
        if(routeCoordinates.length==0&&renderedRoute==null&&routeHalo==null)return;
        route.clear();routeCoordinates=new double[0];
        renderRoute();
    }

    public void setRoute(List<GeoPoint> path, int color, float width) {
        if(path==null){clearRoute();return;}
        double[] coordinates=new double[path.size()*2];int n=0;
        for(GeoPoint point:path){coordinates[n++]=point.getLatitude();coordinates[n++]=point.getLongitude();}
        if(MapOverlayDelta.sameRoute(routeCoordinates,coordinates,routeColor,color,routeWidth,width))return;
        // Snapshot coordinates so a caller mutating a GeoPoint cannot invalidate equality.
        route=new ArrayList<>(path.size());
        for(int i=0;i<coordinates.length;i+=2)route.add(new GeoPoint(coordinates[i],coordinates[i+1]));
        routeCoordinates=coordinates;routeColor=color;routeWidth=width;
        renderRoute();
    }

    /** Independent, non-interactive filter overlay; never clear pins/routes or move the camera. */
    public void setResultRadius(double lat,double lng,double meters){
        if(!Double.isFinite(lat)||!Double.isFinite(lng)||Math.abs(lat)>90||Math.abs(lng)>180||!Double.isFinite(meters)||meters<=0||meters>10000){clearResultRadius();return;}
        LatLng center=new LatLng(lat,lng);if(center.equals(resultRadiusCenter)&&Double.compare(meters,resultRadiusMeters)==0&&resultRadiusCircle!=null)return;
        resultRadiusCenter=center;resultRadiusMeters=meters;renderResultRadius();
    }
    public void clearResultRadius(){resultRadiusCenter=null;resultRadiusMeters=0;removeResultRadiusCircle();}
    private void removeResultRadiusCircle(){if(resultRadiusCircle!=null){try{resultRadiusCircle.remove();}catch(RuntimeException ignored){}resultRadiusCircle=null;}}
    private void renderResultRadius(){
        if(map==null||destroyed)return;
        if(resultRadiusCenter==null||resultRadiusMeters<=0){removeResultRadiusCircle();return;}
        try{
            int color=activity.getColor(com.greensteps.mobile.R.color.gs_primary);int fill=(color&0x00ffffff)|0x18000000;
            if(resultRadiusCircle==null)resultRadiusCircle=map.addCircle(new com.google.android.gms.maps.model.CircleOptions().center(resultRadiusCenter).radius(resultRadiusMeters).strokeColor(color).strokeWidth(dp(2)).fillColor(fill).zIndex(.2f).clickable(false));
            else{resultRadiusCircle.setCenter(resultRadiusCenter);resultRadiusCircle.setRadius(resultRadiusMeters);resultRadiusCircle.setStrokeColor(color);resultRadiusCircle.setFillColor(fill);}
        }catch(RuntimeException unavailable){removeResultRadiusCircle();}
    }
    private void renderPins() {
        if (map == null || destroyed) return;
        java.util.LinkedHashMap<String,List<Pin>> groups=new java.util.LinkedHashMap<>();
        for(Pin pin:pins){if(pin==null||pin.point==null)continue;groups.computeIfAbsent(key(pin.point),k->new ArrayList<>()).add(pin);}
        // Remove only vanished buckets. Never clear the whole map, which also flickers
        // during background data refresh. Updates retain the current camera/route.
        var it=renderedPins.entrySet().iterator();
        while(it.hasNext()){
            var existing=it.next();
            if(!groups.containsKey(existing.getKey())){existing.getValue().group=null;existing.getValue().marker.remove();it.remove();}
        }
        String selected=key(selectedPoint);
        for(var entry:groups.entrySet()){
            String key=entry.getKey();List<Pin> group=entry.getValue();
            Pin first=group.get(0);boolean multiple=group.size()>1;
            String title=multiple?group.size()+" \u0111i\u1ec3m c\u00f9ng v\u1ecb tr\u00ed":first.title;
            Drawable icon=multiple?MapMarkerHelper.createGroupPin(activity,group.size()):first.icon;
            var next=new MapOverlayDelta.MarkerState(first.point.getLatitude(),first.point.getLongitude(),title,
                    MapMarkerHelper.visualIdentity(icon),legAlpha(key),key.equals(selected)?10f:0f);
            RenderedPin existing=renderedPins.get(key);
            if(existing==null){
                MarkerOptions options=new MarkerOptions().position(latLng(first.point)).title(title).anchor(.5f,1f)
                        .zIndex(next.z()).alpha(next.alpha());
                if(icon!=null)options.icon(BitmapDescriptorFactory.fromBitmap(bitmap(icon)));
                Marker marker=map.addMarker(options);
                if(marker!=null){
                    RenderedPin added=new RenderedPin(key,marker,next,group);marker.setTag(added);renderedPins.put(key,added);
                }
                continue;
            }
            // Always rebind click, including an unchanged icon/title/position whose
            // selected result data was replaced by a fresher response.
            existing.group=group;
            int changes=MapOverlayDelta.changed(existing.state,next);
            Marker marker=existing.marker;
            if((changes&MapOverlayDelta.POSITION)!=0)marker.setPosition(latLng(first.point));
            if((changes&MapOverlayDelta.TITLE)!=0)marker.setTitle(title);
            if((changes&MapOverlayDelta.ICON)!=0)marker.setIcon(icon==null?null:BitmapDescriptorFactory.fromBitmap(bitmap(icon)));
            if((changes&MapOverlayDelta.ALPHA)!=0)marker.setAlpha(next.alpha());
            if((changes&MapOverlayDelta.Z)!=0)marker.setZIndex(next.z());
            existing.state=next;
        }
    }

    private void forgetPins(){
        for(RenderedPin pin:renderedPins.values())pin.group=null;
        renderedPins.clear();
    }
    private void choosePin(RenderedPin owner,List<Pin> group){
        if(activity.isFinishing()||activity.isDestroyed())return;
        String[] names=new String[group.size()];for(int i=0;i<names.length;i++)names[i]=group.get(i).title==null?"\u0110i\u1ec3m "+(i+1):group.get(i).title;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Ch\u1ecdn \u0111i\u1ec3m t\u1ea1i v\u1ecb tr\u00ed n\u00e0y")
            .setItems(names,(d,index)->{
                // Same-position results may have identical titles but different IDs;
                // never guess which new member equals the old dialog row.
                if(destroyed||timedOut||legFrom!=null&&legTo!=null||renderedPins.get(owner.key)!=owner||owner.group!=group){
                    android.widget.Toast.makeText(activity,"Danh s\u00e1ch \u0111i\u1ec3m \u0111\u00e3 c\u1eadp nh\u1eadt, vui l\u00f2ng ch\u1ecdn l\u1ea1i.",android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                Pin pin=group.get(index);selectMarker(pin.point,pin.title);if(pin.click!=null)pin.click.run();
            }).setNegativeButton("\u0110\u00f3ng",null).show();
    }

    public void setFocusedLeg(GeoPoint from,GeoPoint to){
        boolean same=java.util.Objects.equals(key(legFrom),key(from))&&java.util.Objects.equals(key(legTo),key(to));
        legFrom=from;legTo=to;
        if(same)return;
        for(var entry:renderedPins.entrySet()){
            RenderedPin p=entry.getValue();float alpha=legAlpha(entry.getKey());var old=p.state;
            if(old.alpha()!=alpha){p.marker.setAlpha(alpha);p.state=new MapOverlayDelta.MarkerState(old.lat(),old.lng(),old.title(),old.icon(),alpha,old.z());}
        }
    }
    private float legAlpha(String key){return legFrom==null||legTo==null||key.equals(key(legFrom))||key.equals(key(legTo))?1f:.35f;}
    public void showMyLocation(){
        locationVisible=true;
        if(map!=null&&(androidx.core.content.ContextCompat.checkSelfPermission(activity,android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||androidx.core.content.ContextCompat.checkSelfPermission(activity,android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)){
            try{map.setMyLocationEnabled(true);map.getUiSettings().setMyLocationButtonEnabled(false);}catch(SecurityException ignored){}
        }
    }

    private void finishRouteFade() {
        if(routeFade!=null){routeFade.cancel();routeFade=null;}
        if(renderedRoute!=null)renderedRoute.setColor(routeColor);
    }
    private void renderRoute() {
        finishRouteFade();
        if (map == null) return;
        if (renderedRoute != null) { renderedRoute.remove(); renderedRoute = null; }
        if (routeHalo != null) { routeHalo.remove(); routeHalo = null; }
        if (route.size() < 2) return;
        ArrayList<LatLng> points = new ArrayList<>();
        for (GeoPoint point : route) points.add(latLng(point));
        // A high contrast casing improves visibility on both streets and satellite imagery.
        routeHalo = map.addPolyline(new PolylineOptions().addAll(points).color(0xeaffffff)
                .width(routeWidth + dp(3)).zIndex(1f).jointType(com.google.android.gms.maps.model.JointType.ROUND));
        renderedRoute = map.addPolyline(new PolylineOptions().addAll(points).color(routeColor).width(routeWidth)
                .zIndex(2f).jointType(com.google.android.gms.maps.model.JointType.ROUND)
                .startCap(new com.google.android.gms.maps.model.RoundCap()).endCap(new com.google.android.gms.maps.model.RoundCap()));
        if(active && motionEnabled() && points.size() <= 2000){
            final var line = renderedRoute;
            final int color = routeColor;
            routeFade = android.animation.ValueAnimator.ofInt(80,255);
            routeFade.setDuration(240);
            routeFade.setInterpolator(new android.view.animation.DecelerateInterpolator());
            routeFade.addUpdateListener(a -> { if (renderedRoute == line && map != null)
                line.setColor((color & 0x00ffffff) | (((Integer)a.getAnimatedValue()) << 24)); });
            routeFade.start();
        }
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
    @Override public void onPause(LifecycleOwner owner) { finishRouteFade(); if (map!=null) map.stopAnimation(); if (view != null) view.onPause(); }
    @Override public void onStop(LifecycleOwner owner) { if (view != null) view.onStop(); }
    @Override public void onDestroy(LifecycleOwner owner) {
        destroyed = true;
        clearResultRadius();finishRouteFade();
        handler.removeCallbacksAndMessages(null);
        if (view != null) view.onDestroy();
        view = null;
        map = null;
        forgetPins();pins.clear();
    }
    public void lowMemory() { if (view != null && !destroyed) view.onLowMemory(); }
}
