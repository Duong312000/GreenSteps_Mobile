package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.local.GuestFavorites;
import com.greensteps.mobile.data.model.CatalogItem;
import com.google.gson.Gson;
import com.google.gson.JsonPrimitive;
import org.junit.Test;
import static org.junit.Assert.*;
public class GuestFavoritesTest {
    @Test public void typesCannotCollide() {
        assertNotEquals(GuestFavorites.key("tour","1"),GuestFavorites.key("service","1"));
        assertNull(GuestFavorites.key("tour",""));
        assertNull(GuestFavorites.key("invalid","1"));
    }
    @Test public void snapshotPreservesCatalogMetadataThroughJson() {
        var item = new CatalogItem();
        item.id="tour-a"; item.isTour=true; item.title="Da Lat"; item.destination="Lam Dong";
        item.cost=new JsonPrimitive(123000); item.imageUrl="https://example.test/photo.png";
        var saved=GuestFavorites.snapshot(item);
        var loaded=new Gson().fromJson(new Gson().toJson(saved),com.greensteps.mobile.data.model.CustomerModels.FavoriteItem.class);
        assertEquals("tour",loaded.type); assertEquals("tour-a",loaded.targetId);
        assertEquals("Da Lat",loaded.title); assertEquals("Lam Dong",loaded.destination);
        assertEquals(123000,loaded.cost,0); assertEquals(item.imageUrl,loaded.imageUrl);
    }
}
