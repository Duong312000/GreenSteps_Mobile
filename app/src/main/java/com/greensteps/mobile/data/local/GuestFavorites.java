package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.CustomerModels;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Device-only favorites. Never uploaded or mixed into an authenticated account. */
public final class GuestFavorites {
    private final SharedPreferences prefs;
    private static final Gson GSON = new Gson();
    public GuestFavorites(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("guest_favorites_v1", Context.MODE_PRIVATE);
    }
    public static String key(String type, String id) {
        if (id == null || id.isBlank() || !("tour".equals(type) || "service".equals(type))) return null;
        return type + ":" + id;
    }
    public static String typeOf(CatalogItem item) { return item.isTour ? "tour" : "service"; }
    public boolean contains(CatalogItem item) {
        String key = key(typeOf(item), item.id);
        return key != null && prefs.contains("item:" + key);
    }
    public static CustomerModels.FavoriteItem snapshot(CatalogItem item) {
        if (key(typeOf(item), item.id) == null) return null;
        var result = new CustomerModels.FavoriteItem();
        result.id = item.id; result.targetId = item.id; result.type = typeOf(item);
        result.title = item.getDisplayTitle(); result.destination = item.destination;
        result.cost = item.getPriceValue(); result.imageUrl = item.getDisplayImage();
        return result;
    }
    public boolean save(CatalogItem item) {
        var entry = snapshot(item);
        if (entry == null) return false;
        String key = key(entry.type, entry.targetId);
        return prefs.edit().putString("item:" + key, GSON.toJson(entry))
                .putLong("time:" + key, System.currentTimeMillis()).commit();
    }
    public boolean remove(String type, String id) {
        String key = key(type, id);
        return key != null && prefs.edit().remove("item:" + key).remove("time:" + key).commit();
    }
    public List<CustomerModels.FavoriteItem> list() {
        List<CustomerModels.FavoriteItem> result = new ArrayList<>();
        for (var e : prefs.getAll().entrySet()) {
            if (!e.getKey().startsWith("item:") || !(e.getValue() instanceof String)) continue;
            try {
                var item = GSON.fromJson((String)e.getValue(),CustomerModels.FavoriteItem.class);
                if (item != null && e.getKey().equals("item:" + key(item.type,item.targetId))) result.add(item);
            } catch (RuntimeException ignored) { /* retain other valid entries */ }
        }
        result.sort(Comparator.comparingLong((CustomerModels.FavoriteItem i) ->
                prefs.getLong("time:" + key(i.type,i.targetId),0)).reversed());
        return result;
    }
}
