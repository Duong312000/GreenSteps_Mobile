package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class ExploreFiltersTest {
    @Test public void vietnameseSearch() {
        assertEquals("da lat", ExploreFilters.normalize("  ĐÀ   Lạt "));
        assertEquals("phu yen", ExploreFilters.normalize("Phú Yên"));
        assertEquals("", ExploreFilters.normalize(null));
    }
    @Test public void priceEdges() {
        assertTrue(ExploreFilters.withinBudget(0, 0));
        assertFalse(ExploreFilters.withinBudget(0, 1));
        assertTrue(ExploreFilters.withinBudget(999999, 1));
        assertFalse(ExploreFilters.withinBudget(1000000, 1));
        assertTrue(ExploreFilters.withinBudget(1000000, 2));
        assertTrue(ExploreFilters.withinBudget(3000000, 2));
        assertFalse(ExploreFilters.withinBudget(3000000, 3));
        assertTrue(ExploreFilters.withinBudget(3000001, 3));
    }
}
