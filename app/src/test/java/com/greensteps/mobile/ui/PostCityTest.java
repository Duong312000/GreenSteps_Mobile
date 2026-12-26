package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class PostCityTest {
    @Test public void matchesAddressAreasWithVariants() {
        assertTrue(PostCity.matches("Đà Lạt","24 Nguyễn Thị Minh Khai, Xuân Hương - Đà Lạt, Lâm Đồng"));
        assertTrue(PostCity.matches("Da Lat","Khu chợ, Thành phố Đà Lạt, Lâm Đồng"));
        assertTrue(PostCity.matches("Hội An","Chùa Cầu, Hội An, Quảng Nam"));
    }
    @Test public void doesNotMistakeANameForAnArea() {
        assertFalse(PostCity.matches("Đà Lạt","Quán Đà Lạt, Hội An, Quảng Nam"));
        assertFalse(PostCity.matches(null,"Phường 1, Đà Lạt"));
        assertFalse(PostCity.matches("Đà Lạt",null));
    }
}
