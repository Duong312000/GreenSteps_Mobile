package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class MapFramingTest {
    @Test public void preservesSmallSets() {
        assertTrue(MapFraming.focusRadius(new double[]{0,300,32000}) >= 32000);
    }

    @Test public void keepsLocalClusterAndDoesNotReorderResults() {
        double[] distances = {0, 32000, 110, 245, 680, 310};
        double radius = MapFraming.focusRadius(distances);
        assertTrue(radius >= 680 && radius < 32000);
        assertEquals(32000, distances[1], 0);
    }
}
