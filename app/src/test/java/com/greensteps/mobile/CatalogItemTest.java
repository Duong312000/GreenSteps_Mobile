package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.util.FormatUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CatalogItemTest {

    @Test
    public void resolveImageUrl_handlesRelativeAndAbsolutePaths() {
        assertEquals(
                "https://greensteps-backend.vercel.app/image/greensteps/da-lat/01.jpg",
                AppConfig.resolveImageUrl("image/greensteps/da-lat/01.jpg")
        );
        assertEquals(
                "https://cdn.example.com/photo.jpg",
                AppConfig.resolveImageUrl("https://cdn.example.com/photo.jpg")
        );
    }

    @Test
    public void catalogItem_parsesTourAndServiceJsonSafely() {
        String tourJson = "{\"id\":\"SCHDL006\",\"title\":\"Langbiang\",\"destination\":\"Đà Lạt\",\"days\":\"2 ngày\",\"cost\":2490000,\"image\":\"image/greensteps/da-lat/01.jpg\"}";
        CatalogItem item = new Gson().fromJson(tourJson, CatalogItem.class);
        assertEquals("Langbiang", item.getDisplayTitle());
        assertEquals(2490000, item.getPriceValue(), 0.01);
        assertEquals("https://greensteps-backend.vercel.app/image/greensteps/da-lat/01.jpg", item.getDisplayImage());
    }

    @Test
    public void formatVnd_formatsCleanly() {
        assertEquals("2.490.000 ₫", FormatUtils.formatVnd(2490000));
        assertEquals("Liên hệ", FormatUtils.formatVnd(0));
        assertEquals("0 ₫", FormatUtils.money(0));
        assertEquals("-25.000 ₫", FormatUtils.money(-25000));
    }

    @Test public void missingCertificationHasNoDefaultBadge() {
        assertEquals("", new CatalogItem().getGstcBadgeText());
    }

    @Test public void durationDoesNotRepeatUnits() {
        CatalogItem item = new CatalogItem();
        item.destination = "Đà Lạt";
        item.days = "3";
        assertEquals("Đà Lạt • 3 ngày", item.getMetaLine());
        item.days = "3 ngày 2 đêm";
        assertEquals("Đà Lạt • 3 ngày 2 đêm", item.getMetaLine());
    }

    @Test public void groupedDongValuesAreParsedAsWholePrices() {
        CatalogItem item = new CatalogItem();
        for (String value : new String[]{"790.000 đ", "790,000", "790000.00"}) {
            item.cost = new com.google.gson.JsonPrimitive(value);
            assertEquals(790000, item.getPriceValue(), 0.01);
        }
    }

    @Test public void unpricedItemsSortLastInBothDirections() {
        CatalogItem priced = new CatalogItem();
        priced.cost = new com.google.gson.JsonPrimitive(250000);
        for (boolean reverse : new boolean[]{true, false}) {
            org.junit.Assert.assertTrue(priced.getSortPrice(reverse) < new CatalogItem().getSortPrice(reverse));
        }
    }

    @Test public void validateEveryRetrofitMethod() {
        new retrofit2.Retrofit.Builder().baseUrl(AppConfig.API_BASE_URL)
                .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
                .validateEagerly(true).build()
                .create(com.greensteps.mobile.data.network.GreenStepsApi.class);
    }

    @Test public void lengthyDescriptionSurvivesTransport() throws Exception {
        CatalogItem item = new CatalogItem();
        item.description = new String(new char[35000]).replace('\0', 'ộ');
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (var out = new java.io.ObjectOutputStream(bytes)) { out.writeObject(item); }
        try (var in = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            assertEquals(item.description, ((CatalogItem) in.readObject()).description);
        }
    }

    @Test public void rejectInvalidPrice() {
        CatalogItem item = new CatalogItem();
        item.cost = new com.google.gson.JsonPrimitive("-100000 đ");
        assertEquals(0, item.getPriceValue(), 0);
        item.cost = new com.google.gson.JsonPrimitive(Double.POSITIVE_INFINITY);
        assertEquals(0, item.getPriceValue(), 0);
    }

    @Test public void tourPhotosAndDayNumbers() {
        var detail = new Gson().fromJson("{'image':'one.jpg','gallery':['one.jpg',null,'two.jpg'],"
                + "'data':[[],[{'time':'08:00','title':'Đi bộ'},null,{'name':'Ăn sáng'}]]}",
                com.greensteps.mobile.data.model.TourDetail.class);
        assertEquals(2,detail.photos().size());
        assertEquals("08:00    Đi bộ",detail.schedule().get(2).get(0));
        assertEquals("Ăn sáng",detail.schedule().get(2).get(1));
    }

    @Test public void onlyCompletedToursEarnStamps() {
        var trip = new com.greensteps.mobile.data.model.BookingModels.BookingItem();
        trip.type = "tour";
        trip.status = "completed";
        org.junit.Assert.assertTrue(trip.completedTour());
        trip.escrowStatus = "refund_pending";
        org.junit.Assert.assertFalse(trip.completedTour());
        trip.escrowStatus = null;
        trip.operationStatus = "completed";
        trip.status = "cancelled";
        org.junit.Assert.assertFalse(trip.completedTour());
        trip.status = "completed";
        trip.type = "service";
        org.junit.Assert.assertFalse(trip.completedTour());
    }
}
