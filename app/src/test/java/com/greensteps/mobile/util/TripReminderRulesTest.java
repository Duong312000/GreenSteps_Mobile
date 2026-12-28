package com.greensteps.mobile.util;
import com.greensteps.mobile.data.local.TripHubData;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;
public class TripReminderRulesTest {
    @Test public void itineraryUsesRealDayAndTimeAndLeadInVietnam(){
        var d=new TripHubData.Detail("Trip","VN","2027-01-03","2027-01-05",List.of(
            new TripHubData.Stop(2,"09:30","Museum","A"),
            new TripHubData.Stop(1,"07:00","Start","B"),
            new TripHubData.Stop(3,"25:00","Invalid","C")));
        var e=TripReminderRules.trip(d,30,0);
        assertEquals(2,e.size());assertEquals("06:30 03/01/2027",TripReminderRules.format(e.get(0).due()));
        assertEquals("09:00 04/01/2027",TripReminderRules.format(e.get(1).due()));
        assertEquals(30*60000L,e.get(1).eventAt()-e.get(1).due());
        assertEquals(1,TripReminderRules.trip(d,30,e.get(0).due()).size());
    }
    @Test public void invalidOrUndatedItineraryCannotInventReminder(){
        var stop=new TripHubData.Stop(1,"08:00","Start","");
        assertTrue(TripReminderRules.trip(new TripHubData.Detail("T","VN","","",List.of(stop)),30,0).isEmpty());
        assertTrue(TripReminderRules.trip(new TripHubData.Detail("T","VN","2027-02-30","",List.of(stop)),30,0).isEmpty());
        assertTrue(TripReminderRules.trip(new TripHubData.Detail("T","VN","2027-02-01","2027-02-01",List.of(new TripHubData.Stop(2,"08:00","Later",""))),30,0).isEmpty());
    }
    @Test public void bookingChoosesReminderNotFakeCheckinTime(){
        var o=new TripHubData.Order("test","Hotel","2027-01-03",2,100.0,"Đã xác nhận");
        assertEquals("18:00 02/01/2027",TripReminderRules.format(TripReminderRules.booking(o,0,0).get(0).due()));
        assertEquals("08:00 03/01/2027",TripReminderRules.format(TripReminderRules.booking(o,1,0).get(0).due()));
        assertTrue(TripReminderRules.booking(new TripHubData.Order("test","Hotel","2027-01-03",2,100.0,"Đã hủy"),0,0).isEmpty());
    }
    @Test public void smartNearUsesWindowAndAccurateFreshFixOnly() {
        var e=new TripReminderRules.Event(1_000_000L,2_000_000L,"Museum","date","stable-id",10.0,106.0);
        assertTrue(TripReminderRules.near(e,999_000L,10.0,106.0,20,1000));
        assertFalse(TripReminderRules.near(e,399_999L,10.0,106.0,20,1000));
        assertFalse(TripReminderRules.near(e,1_000_000L,10.0,106.0,20,1000));
        assertFalse(TripReminderRules.near(e,999_000L,10.0,106.0,101,1000));
        assertFalse(TripReminderRules.near(e,999_000L,10.0,106.0,20,90_001));
        assertFalse(TripReminderRules.near(e,999_000L,10.01,106.0,20,1000));
        assertFalse(TripReminderRules.near(e,999_000L,10.004,106.0,80,1000)); // uncertainty extends beyond 500m
        assertFalse(TripReminderRules.near(e,999_000L,Double.NaN,106.0,20,1000));
    }
    @Test public void noCoordinatesOrStableIdentityAlwaysFallsBackToTime() {
        var missing=new TripReminderRules.Event(1_000_000L,2_000_000L,"Museum","date","id",null,null);
        var legacy=new TripReminderRules.Event(1_000_000L,2_000_000L,"Museum","date");
        var unknown=new TripReminderRules.Event(1_000_000L,2_000_000L,"Museum","date",null,10.0,106.0);
        var zero=new TripReminderRules.Event(1_000_000L,2_000_000L,"Museum","date","id",0.0,0.0);
        for(var e:List.of(missing,legacy,unknown,zero))assertFalse(TripReminderRules.locationWindow(e,999_000L));
    }
    @Test public void stableEventIdentitySurvivesLeadAndTitleChangeButNotReschedule(){
        var a=new TripReminderRules.Event(1_000L,10_000L,"Museum","date","id",10.0,106.0);
        var b=new TripReminderRules.Event(2_000L,10_000L,"Renamed","date","id",10.0,106.0);
        var c=new TripReminderRules.Event(2_000L,20_000L,"Renamed","date","id",10.0,106.0);
        assertEquals(TripReminderRules.identity(a),TripReminderRules.identity(b));
        assertNotEquals(TripReminderRules.identity(a),TripReminderRules.identity(c));
    }
    @Test public void tripEventsKeepActualCoordinatesWithoutGuessingMissing(){
        var stops=List.of(new TripHubData.Stop(1,"09:00","Mapped","Address","id",10.0,106.0),
            new TripHubData.Stop(1,"10:00","Not mapped","Address","id2"));
        var d=new TripHubData.Detail("Trip","VN","2027-01-03","2027-01-03",stops);
        var events=TripReminderRules.trip(d,30,0);
        assertEquals(2,events.size());
        assertEquals(Double.valueOf(10.0),events.get(0).lat());assertEquals("id",events.get(0).stopId());
        assertNull(events.get(1).lat());assertNull(events.get(1).lng());
    }
}
