package com.greensteps.mobile;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;

import org.junit.Test;

import java.lang.reflect.Type;
import java.util.List;

import static org.junit.Assert.*;

public class LiveApiJsonContractTest {

    private final Gson gson = new Gson();

    @Test
    public void parseDestinations_dictWithItems() {
        String json = "{\"success\":true,\"items\":[{\"id\":\"dalat\",\"name\":\"Đà Lạt\",\"province\":\"Lâm Đồng\"}],\"total\":1}";
        FullApiModels.GeographyListResponse res = gson.fromJson(json, FullApiModels.GeographyListResponse.class);
        assertNotNull(res);
        assertTrue(res.success);
        assertNotNull(res.getList());
        assertEquals(1, res.getList().size());
        assertEquals("Đà Lạt", res.getList().get(0).name);
    }

    @Test
    public void parseFoodPlaces_rawList() {
        String json = "[{\"id\":\"f1\",\"name\":\"Bánh căn Nhà Chung\",\"category\":\"Đặc sản\",\"priceMin\":30000,\"priceMax\":60000,\"rating\":4.8}]";
        Type type = new TypeToken<List<FullApiModels.FoodPlaceItem>>() {}.getType();
        List<FullApiModels.FoodPlaceItem> list = gson.fromJson(json, type);
        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("Bánh căn Nhà Chung", list.get(0).getDisplayName());
        assertEquals("Đặc sản", list.get(0).getDisplayCategory());
        assertTrue(list.get(0).getDisplayPrice().contains("30.000"));
    }

    @Test
    public void parseCommunityPosts_rawListWithLiveFields() {
        String json = "[{\"id\":\"p1\",\"author\":\"Minh Anh\",\"avatar\":\"/img/a.jpg\",\"text\":\"Chuyến đi xanh tuyệt vời\",\"likes\":12,\"comments\":3,\"hashtags\":[\"dulichxanh\",\"dalat\"]}]";
        Type type = new TypeToken<List<CustomerModels.CommunityPost>>() {}.getType();
        List<CustomerModels.CommunityPost> list = gson.fromJson(json, type);
        assertNotNull(list);
        assertEquals(1, list.size());
        CustomerModels.CommunityPost p = list.get(0);
        assertEquals("Minh Anh", p.getAuthorName());
        assertEquals("Chuyến đi xanh tuyệt vời", p.getDisplayText());
        assertEquals(12, p.getLikesCount());
        assertEquals(3, p.getCommentsCount());
        assertTrue(p.getHashtagsText().contains("#dulichxanh"));
    }

    @Test
    public void parseTransportRentals_nestedVehicle() {
        String json = "{\"success\":true,\"data\":[{\"_id\":\"r1\",\"pickup_location\":\"Trung tâm Đà Lạt\",\"price_per_day\":350000,\"vehicle\":{\"name\":\"VinFast Klara S\",\"type\":\"Xe máy điện\"}}]}";
        FullApiModels.TransportListResponse res = gson.fromJson(json, FullApiModels.TransportListResponse.class);
        assertNotNull(res);
        assertNotNull(res.data);
        assertEquals(1, res.data.size());
        assertEquals("r1", res.data.get(0).getId());
        assertEquals("VinFast Klara S", res.data.get(0).getDisplayTitle());
        assertEquals(350000, res.data.get(0).getPriceValue(), 0.01);
    }

    @Test
    public void parseServiceDetail_nameServiceFallback() {
        String json = "{\"id\":\"s1\",\"name_service\":\"Homestay Rừng Thông\",\"cost\":850000}";
        CatalogItem item = gson.fromJson(json, CatalogItem.class);
        assertNotNull(item);
        assertEquals("Homestay Rừng Thông", item.getDisplayTitle());
        assertEquals(850000, item.getPriceValue(), 0.01);
    }

    @Test
    public void serializeRouteRequest_matchesWebContract() {
        FullApiModels.LatLngPoint o = new FullApiModels.LatLngPoint(11.94, 108.45);
        FullApiModels.LatLngPoint d = new FullApiModels.LatLngPoint(11.95, 108.46);
        FullApiModels.RouteRequest req = new FullApiModels.RouteRequest(o, d, java.util.Collections.emptyList(), "DRIVING");
        String json = gson.toJson(req);
        assertTrue(json.contains("\"origin\""));
        assertTrue(json.contains("\"destination\""));
        assertTrue(json.contains("\"travelMode\":\"DRIVING\""));
    }

    @Test
    public void parseItineraryDetail_daysDataNested() {
        String json = "{\"success\":true,\"id\":\"it1\",\"name\":\"Đà Lạt 3N2Đ\",\"days\":\"3\",\"totalCost\":1500000,\"daysData\":[[{\"name\":\"Hồ Xuân Hương\",\"time\":\"08:30\",\"cost\":0}]]}";
        FullApiModels.ItineraryDetailResponse res = gson.fromJson(json, FullApiModels.ItineraryDetailResponse.class);
        assertNotNull(res);
        assertEquals("Đà Lạt 3N2Đ", res.getDisplayTitle());
        assertNotNull(res.daysData);
        assertEquals(1, res.daysData.size());
        assertEquals(1, res.daysData.get(0).size());
    }

    @Test
    public void serializeCatalogItem_forIntentWithoutNotSerializableException() throws Exception {
        String json = "{\"id\":\"t1\",\"title\":\"Tour Đà Lạt Xanh\",\"cost\":2490000,\"carbon\":12.5,\"destination\":\"Đà Lạt\"}";
        CatalogItem original = gson.fromJson(json, CatalogItem.class);

        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.io.ObjectOutputStream oos = new java.io.ObjectOutputStream(baos)) {
            oos.writeObject(original);
        }
        CatalogItem restored;
        try (java.io.ObjectInputStream ois = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(baos.toByteArray()))) {
            restored = (CatalogItem) ois.readObject();
        }
        assertNotNull(restored);
        assertEquals("t1", restored.id);
        assertEquals("Tour Đà Lạt Xanh", restored.getDisplayTitle());
        assertEquals(2490000, restored.getPriceValue(), 0.01);
    }
}
