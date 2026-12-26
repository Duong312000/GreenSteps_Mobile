package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteMetricsTest {
    @Test public void preciseWalkingDistance() {
        assertEquals("350 m  ·  5 phút", RouteMetrics.describe(.35, 5.2));
    }
    @Test public void localizedLongTrip() {
        assertEquals("37,5 km  ·  1 giờ 15 phút", RouteMetrics.describe(37.5,75));
    }
    @Test public void noInventedDuration() {
        assertEquals("1,1 km", RouteMetrics.describe(1.1,0));
    }
}
