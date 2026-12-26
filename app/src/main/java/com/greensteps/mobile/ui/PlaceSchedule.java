package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import com.greensteps.mobile.data.model.ItineraryModels;
import java.util.*;

final class PlaceSchedule {
    static class Visit {
        final int day;
        String time;
        final MapPlaceItem place;
        final boolean pinned;
        boolean selected = true;
        Visit(int day, String time, MapPlaceItem place, boolean pinned) {
            this.day = day;
            this.time = time;
            this.place = place;
            this.pinned = pinned;
        }
    }

    private final StopDraft draft;
    boolean partial;
    Calendar departure;
    final Map<Integer,String> modes = new HashMap<>();
    final List<Visit> visits = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();

    PlaceSchedule(StopDraft draft, List<MapPlaceItem> focus, List<MapPlaceItem> other, boolean food) {
        this.draft = draft;
        if (draft.days < 1 || draft.days > 14) throw new IllegalArgumentException();
        if (draft.stop != null) {
            MapPlaceItem pin = draft.chosen == null ? new MapPlaceItem() : draft.chosen;
            if (draft.chosen == null) pin.name = draft.stop;
            visits.add(new Visit(0,"08:00",pin,true));
            seen.add(key(draft.stop));
        }
        List<MapPlaceItem> first = candidates(focus), second = candidates(other);
        List<MapPlaceItem> sights = food ? second : first, meals = food ? first : second;
        for (int day=0;day<draft.days;day++) {
            MapPlaceItem start = null;
            if (day != 0 || draft.stop == null) start = add(sights,day,"09:00",null);
            MapPlaceItem lunch = add(meals,day,"12:00",start);
            if (sights.size() > draft.days-day-1) add(sights,day,"15:00",lunch != null ? lunch : start);
        }
    }

    private String key(String name) {
        return ExploreFilters.normalize(name).replaceAll("[^a-z0-9]","");
    }

    private List<MapPlaceItem> candidates(List<MapPlaceItem> source) {
        List<MapPlaceItem> result = new ArrayList<>();
        if (source != null) for (MapPlaceItem p : source) {
            if (p == null || (p.title == null && p.name == null) || !PostCity.matches(draft.city,p.address)) continue;
            String name = key(p.getDisplayName());
            if (name.isEmpty() || name.equals(key(draft.city)) || !seen.add(name)) continue;
            result.add(p);
        }
        return result;
    }

    private MapPlaceItem add(List<MapPlaceItem> options, int day, String time, MapPlaceItem previous) {
        if (options.isEmpty()) return null;
        if (previous != null && previous.lat != null && previous.lng != null)
            options.sort(Comparator.comparingDouble(p -> p.lat == null || p.lng == null ? Double.MAX_VALUE :
                    Math.hypot(p.lat-previous.lat,(p.lng-previous.lng)*Math.cos(Math.toRadians(previous.lat)))));
        MapPlaceItem choice = options.remove(0);
        visits.add(new Visit(day,time,choice,false));
        return choice;
    }

    List<MapPlaceItem> route(int day) {
        List<MapPlaceItem> points = new ArrayList<>();
        for (var visit : visits) if (visit.selected && visit.day == day) {
            var place = visit.place;
            if (place.lat == null || place.lng == null || !Double.isFinite(place.lat) || !Double.isFinite(place.lng)
                    || Math.abs(place.lat)>90 || Math.abs(place.lng)>180) return Collections.emptyList();
            points.add(place);
        }
        return points;
    }

    boolean retime(Visit visit, String time) {
        if (!visits.contains(visit) || time == null || !time.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) return false;
        for (Visit existing : visits) {
            if (existing != visit && existing.day == visit.day && existing.time.equals(time)) return false;
        }
        visit.time = time;
        visits.sort(Comparator.comparingInt((Visit v) -> v.day).thenComparing(v -> v.time));
        return true;
    }

    ItineraryModels.Plan plan() {
        var plan = new ItineraryModels.Plan();
        plan.manualDraft = true;
        if (departure != null) {
            plan.startDate = VisitHours.format(departure,"yyyy-MM-dd");
            plan.endDate = VisitHours.format(VisitHours.date(departure,draft.days-1),"yyyy-MM-dd");
        }
        plan.destination = draft.city;
        plan.name = draft.city + " · " + draft.days + " ngày";
        plan.days = new ArrayList<>();
        for (int day=0;day<draft.days;day++) plan.days.add(new ArrayList<>());
        for (var visit : visits) if (visit.selected) {
            var item = new ItineraryModels.Stop();
            item.time = visit.time;
            item.name = visit.place.getDisplayName();
            plan.days.get(visit.day).add(item);
        }
        return plan;
    }
}
