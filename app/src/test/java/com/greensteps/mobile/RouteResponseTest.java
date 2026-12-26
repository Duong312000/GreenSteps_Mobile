package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels.RouteResponse;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteResponseTest {
    @Test public void readsBackendUnitsAndPolyline() {
        RouteResponse result = new Gson().fromJson("{\"distanceMeters\":1250,\"durationSeconds\":180,\"encodedPolyline\":\"_p~iF~ps|U_ulLnnqC_mqNvxq`@\"}", RouteResponse.class);
        assertEquals(1.25, result.kilometers(), .00001);
        assertEquals(3, result.minutes(), .00001);
        assertEquals(3, result.getBestPath().size());
        assertEquals(43.252, result.getBestPath().get(2).lat, .00001);
        assertEquals(-126.453, result.getBestPath().get(2).lng, .00001);
    }

    @Test public void rejectsIncompleteRoutes() {
        RouteResponse result = new RouteResponse();
        result.encodedPolyline = "????_";
        assertNull(result.getBestPath());
        result.encodedPolyline = "?????";
        assertNull(result.getBestPath());
    }
}