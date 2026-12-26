package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels;
import org.junit.Test;
import static org.junit.Assert.*;

public class StopDraftTest {
    @Test public void onlySelectedDayHasStop() {
        var draft = new StopDraft("Đà Lạt","Chợ Đà Lạt",3);
        var plan = draft.create(2,9,5);
        assertTrue(plan.usable());
        assertTrue(plan.days.get(0).isEmpty());
        assertTrue(plan.days.get(2).isEmpty());
        assertEquals("09:05",plan.days.get(1).get(0).time);
        assertTrue(draft.includedIn(plan));
        var request = new CustomerModels.CreateItineraryRequest(plan.name,plan.destination,"3","");
        request.attachPlan(plan);
        assertEquals("Chợ Đà Lạt",request.daysData.get(1).get(0).name);
        assertFalse(new StopDraft("Đà Lạt","Chợ Đà Lạt",4).includedIn(plan));
        assertFalse(new StopDraft("Hội An","Chợ Đà Lạt",3).includedIn(plan));
    }

    @Test(expected=IllegalArgumentException.class) public void rejectsLongDraft() {
        new StopDraft("Đà Lạt","Chợ",15).create(1,8,0);
    }
}
