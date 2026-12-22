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
}
