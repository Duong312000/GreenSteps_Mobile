package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.model.TourDetail;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class TourMatches {
    private TourMatches() {}

    private static String key(String text) {
        return ExploreFilters.normalize(text).replaceAll("[^a-z0-9]+", " ").trim();
    }

    // Link only complete catalog titles present in the response. Never infer a product ID from chat text.
    static List<ItineraryModels.Trip> matching(String reply, List<CatalogItem> catalog) {
        String body = " " + key(reply) + " ";
        List<ItineraryModels.Trip> matches = new ArrayList<>();
        for (CatalogItem item : catalog) {
            if (item == null || item.id == null || item.id.trim().isEmpty()) continue;
            String title = key(item.getDisplayTitle());
            if (title.length() < 8 || !body.contains(" " + title + " ")) continue;
            ItineraryModels.Trip tour = new ItineraryModels.Trip();
            tour.name = item.getDisplayTitle();
            tour.id = item.id;
            tour.imageUrl = item.getDisplayImage();
            tour.rating = item.rating;
            tour.destination = item.destination;
            tour.price = item.getPriceValue();
            if (item.days != null && item.days.trim().matches("[1-9][0-9]{0,2}"))
                tour.durationDays = Integer.valueOf(item.days.trim());
            tour.bookingAvailable = item.bookingEnabled;
            matches.add(tour);
        }
        matches.sort(Comparator.comparingInt(t -> body.indexOf(key(t.name))));
        return matches;
    }

    static ItineraryModels.Plan fromTour(TourDetail tour) {
        ItineraryModels.Plan plan = new ItineraryModels.Plan();
        plan.name = tour.getDisplayTitle();
        plan.destination = tour.destination;
        plan.days = new ArrayList<>();
        for (var entry : tour.schedule().entrySet()) {
            if (entry.getKey() != plan.days.size() + 1) return null;
            List<ItineraryModels.Stop> day = new ArrayList<>();
            for (String row : entry.getValue()) {
                if (!row.matches("([01][0-9]|2[0-3]):[0-5][0-9] +.+")) return null;
                ItineraryModels.Stop stop = new ItineraryModels.Stop();
                stop.time = row.substring(0,5);
                stop.name = row.substring(5).trim();
                day.add(stop);
            }
            plan.days.add(day);
        }
        return plan.usable() ? plan : null;
    }
}