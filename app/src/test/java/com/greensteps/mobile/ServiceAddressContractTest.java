package com.greensteps.mobile;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.CatalogItem;
import org.junit.Test;
import static org.junit.Assert.*;
public class ServiceAddressContractTest {
    @Test public void parsesAddressObjectFromPublishedDetail() {
        CatalogItem item=new Gson().fromJson("{\"id\":\"stay1\",\"address\":{\"full\":\"Tuyen Lam\"},\"current_data\":{\"lat\":11.9,\"lng\":108.4}}",CatalogItem.class);
        assertEquals("Tuyen Lam",item.address);
        assertEquals(11.9,item.actualLatitude(),0.001);
    }
    @Test public void acceptsCatalogStringAndRoundTrip() {
        Gson gson=new Gson();
        CatalogItem item=gson.fromJson("{\"address\":\"Da Lat\"}",CatalogItem.class);
        assertEquals("Da Lat",gson.fromJson(gson.toJson(item),CatalogItem.class).address);
    }
}
