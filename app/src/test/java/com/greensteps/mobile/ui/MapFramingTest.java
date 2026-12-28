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

    @Test public void measuredControlsAndSheetLeaveUsableMap() {
        assertArrayEquals(new int[]{140,300}, MapFraming.sheetPadding(800,500,140,90));
        assertArrayEquals(new int[]{100,610}, MapFraming.sheetPadding(800,190,140,90));
    }

    @Test public void fullyExpandedAndSmallWindowNeverProduceInvalidPadding() {
        int[] expanded = MapFraming.sheetPadding(800,0,140,90);
        assertArrayEquals(new int[]{0,710}, expanded);
        int[] tiny = MapFraming.sheetPadding(55,0,140,90);
        assertArrayEquals(new int[]{0,0}, tiny);
    }
}
