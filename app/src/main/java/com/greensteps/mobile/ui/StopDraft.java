package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.ItineraryModels;
import java.util.ArrayList;
import java.util.Locale;

final class StopDraft {
    final String city, stop;
    final int days;
    PlaceSchedule preview;
    com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem chosen;

    StopDraft withPlace(String json) {
        if (stop != null && json != null) {
            var place = new com.google.gson.Gson().fromJson(json,com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem.class);
            if (place != null && stop.equals(place.getDisplayName())) chosen = place;
        }
        return this;
    }

    StopDraft(String city, String stop, int days) {
        this.city = city;
        this.stop = stop;
        this.days = days;
    }

    boolean includedIn(ItineraryModels.Plan plan) {
        if (plan == null || !plan.usable() || plan.days.size() != days ||
                !ExploreFilters.normalize(city).equals(ExploreFilters.normalize(plan.destination))) return false;
        if (stop == null) return true;
        for (var day : plan.days) for (var item : day)
            if (ExploreFilters.normalize(item.name).equals(ExploreFilters.normalize(stop))) return true;
        return false;
    }

    ItineraryModels.Plan create(int day, int hour, int minute) {
        if (stop == null || days < 1 || days > 14 || day < 1 || day > days || hour < 0 || hour > 23 || minute < 0 || minute > 59)
            throw new IllegalArgumentException("Invalid stop time");
        var plan = new ItineraryModels.Plan();
        plan.manualDraft = true;
        plan.name = city + " · " + days + " ngày";
        plan.destination = city;
        plan.days = new ArrayList<>();
        for (int i=0; i<days; i++) plan.days.add(new ArrayList<>());
        var item = new ItineraryModels.Stop();
        item.name = stop;
        item.time = String.format(Locale.US,"%02d:%02d",hour,minute);
        plan.days.get(day-1).add(item);
        return plan;
    }
}
