package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaceHoursTest {
    @Test public void missingHoursAreNotInvented() {
        var p = new MapPlaceItem();
        p.weekdayText = Arrays.asList(null," ");
        assertTrue(PlaceHours.question(p).contains("chưa có giờ"));
    }

    @Test public void identicalWeekIsCompact() {
        var p = new MapPlaceItem();
        p.weekdayText = Arrays.asList("T2: 08:00–17:00","T3: 08:00–17:00","T4: 08:00–17:00",
                "T5: 08:00–17:00","T6: 08:00–17:00","T7: 08:00–17:00","CN: 08:00–17:00");
        assertTrue(PlaceHours.question(p).contains("mỗi ngày là 08:00–17:00"));
        p.weekdayText.set(6, "CN: Đóng cửa");
        assertTrue(PlaceHours.question(p).contains("CN: Đóng cửa"));
        assertFalse(PlaceHours.question(p).contains("mỗi ngày"));
    }
}
