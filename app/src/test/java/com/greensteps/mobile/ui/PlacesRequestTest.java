package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.network.GreenStepsApi;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlacesRequestTest {
    @Test public void sendsVietnameseTextAsQueryParameter() {
        var service = new Retrofit.Builder().baseUrl("https://example.invalid/api/")
                .addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        var url = service.searchMapPlaces("Ga Đà Lạt & café").request().url();
        assertEquals("/api/maps/places/search", url.encodedPath());
        assertEquals("Ga Đà Lạt & café", url.queryParameter("query"));
    }
}
