package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import com.greensteps.mobile.data.model.FullApiModels.LatLngPoint;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class MapPlaceIdentity {
    private MapPlaceIdentity() {}
    private static boolean has(String value) { return value != null && !value.isBlank(); }
    static boolean same(MapPlaceItem a, MapPlaceItem b) {
        if (a == null || b == null) return false;
        if (a == b) return true;
        if (has(a.id) && has(b.id)) return a.id.equals(b.id);
        if (has(a.placeId) && has(b.placeId)) return a.placeId.equals(b.placeId);
        // Coordinates identify a location, not every service at that location.
        return !has(a.id) && !has(b.id) && !has(a.placeId) && !has(b.placeId)
                && a.lat != null && a.lng != null && Objects.equals(a.lat,b.lat) && Objects.equals(a.lng,b.lng)
                && a.getDisplayName().equals(b.getDisplayName()) && Objects.equals(a.address,b.address);
    }
    static List<LatLngPoint> routePoints(List<MapPlaceItem> places) {
        List<LatLngPoint> points=new ArrayList<>();
        for (var place:places) {
            if (place == null || place.lat == null || place.lng == null
                    || !Double.isFinite(place.lat) || !Double.isFinite(place.lng)
                    || Math.abs(place.lat)>90 || Math.abs(place.lng)>180) continue;
            var next=new LatLngPoint(place.lat,place.lng);
            if (points.isEmpty() || points.get(points.size()-1).lat != next.lat || points.get(points.size()-1).lng != next.lng)
                points.add(next);
        }
        return points;
    }
}
