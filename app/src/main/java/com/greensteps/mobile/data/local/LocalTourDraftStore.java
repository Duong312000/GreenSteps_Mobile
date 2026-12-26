package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.model.TourDetail;

/** Private, device-local itinerary drafts; no account required. */
public final class LocalTourDraftStore {
    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public LocalTourDraftStore(Context context) {
        prefs = context.getSharedPreferences("greensteps_local_tour_drafts", Context.MODE_PRIVATE);
    }

    public FullApiModels.SaveItineraryRequest load(String id) {
        if (id == null) return null;
        String json = prefs.getString("draft:" + id, null);
        if (json == null) return null;
        try { return gson.fromJson(json, FullApiModels.SaveItineraryRequest.class); }
        catch (RuntimeException error) { return null; }
    }

    public FullApiModels.SaveItineraryRequest forTour(String tourId) {
        if (tourId == null) return null;
        return load(prefs.getString("tour:" + tourId, null));
    }

    public FullApiModels.SaveItineraryRequest create(String tourId, TourDetail tour) {
        FullApiModels.SaveItineraryRequest request = tour.editableCopy("iti_" + java.util.UUID.randomUUID());
        if (!prefs.edit().putString("draft:" + request.id, gson.toJson(request))
                .putString("tour:" + tourId, request.id).putLong("updated:" + request.id,System.currentTimeMillis()).commit()) return null;
        return request;
    }

    public boolean save(FullApiModels.SaveItineraryRequest request) {
        return prefs.edit().putString("draft:" + request.id, gson.toJson(request))
                .putLong("updated:" + request.id,System.currentTimeMillis()).commit();
    }

    public String sourceTourFor(String id) {
        if (id == null) return null;
        for (var entry : prefs.getAll().entrySet())
            if (entry.getKey().startsWith("tour:") && id.equals(entry.getValue())) return entry.getKey().substring(5);
        return null;
    }
    public void detachTour(String tourId, String id) {
        var editor = prefs.edit().putBoolean("synced:" + id,true);
        String source = tourId != null ? tourId : sourceTourFor(id);
        if (source != null && id.equals(prefs.getString("tour:" + source,null))) editor.remove("tour:" + source);
        editor.commit();
    }
    public boolean delete(String id) {
        var editor = prefs.edit().remove("draft:" + id).remove("updated:" + id).remove("synced:" + id);
        String source = sourceTourFor(id);
        if (source != null) editor.remove("tour:" + source);
        return editor.commit();
    }
    public java.util.List<ItineraryModels.ItineraryItem> list() {
        java.util.List<ItineraryModels.ItineraryItem> result = new java.util.ArrayList<>();
        for (String key : prefs.getAll().keySet()) {
            if (!key.startsWith("draft:")) continue;
            String id = key.substring(6);
            if (prefs.getBoolean("synced:" + id,false)) continue;
            var draft = load(id);
            if (draft == null) continue;
            var item = new ItineraryModels.ItineraryItem();
            item.id = id; item.title = draft.name; item.destination = draft.destination;
            item.days = String.valueOf(draft.days); item.status = "draft";
            item.cost = new com.google.gson.JsonPrimitive(draft.totalCost); item.localOnly = true;
            result.add(item);
        }
        result.sort((a,b) -> Long.compare(prefs.getLong("updated:" + b.id,0),prefs.getLong("updated:" + a.id,0)));
        return result;
    }
    public FullApiModels.SaveItineraryRequest createManual(String name, String destination, int days, ItineraryModels.Plan plan) {
        java.util.List<java.util.List<java.util.Map<String,Object>>> data = new java.util.ArrayList<>();
        for (int d=0; d<days; d++) {
            java.util.List<java.util.Map<String,Object>> rows = new java.util.ArrayList<>();
            if (plan != null && plan.days != null && d < plan.days.size() && plan.days.get(d) != null) {
                for (var stop : plan.days.get(d)) {
                    if (stop == null) continue;
                    java.util.Map<String,Object> row = new java.util.LinkedHashMap<>();
                    row.put("title",stop.name); row.put("name",stop.name); row.put("time",stop.time);
                    row.put("serviceId",stop.serviceId); row.put("type",stop.type); row.put("verified",stop.verified);
                    row.put("day",d+1); rows.add(row);
                }
            }
            data.add(rows);
        }
        var request = new FullApiModels.SaveItineraryRequest("iti_" + java.util.UUID.randomUUID(),name,destination,days,0,0,data);
        if (plan != null) { request.startDate = plan.startDate; request.endDate = plan.endDate; }
        return save(request) ? request : null;
    }
}
