package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.FoodPlaceItem;
import org.junit.Test;
import static org.junit.Assert.*;

public class FoodCatalogTest {
    @Test public void searchCombinesCityAndWords() {
        var f = new FoodPlaceItem();
        f.name = "Nhà hàng Hoa Sen";
        f.category = "Quán chay";
        f.destination = "Đà Lạt";
        assertTrue(FoodCatalog.matches(f,"Da Lat","sen chay"));
        assertFalse(FoodCatalog.matches(f,"Hội An","sen"));
    }

    @Test public void estimatesOnlyPerPerson() {
        var f = new FoodPlaceItem();
        f.priceMin = 100000d;
        f.priceMax = 200000d;
        f.priceUnit = "người";
        assertTrue(FoodCatalog.estimate(f,3).contains("300.000–600.000"));
        f.priceUnit = "món";
        assertEquals("",FoodCatalog.estimate(f,3));
        assertEquals("Hỏi tại quán",FoodCatalog.price(new FoodPlaceItem()));
    }
}
