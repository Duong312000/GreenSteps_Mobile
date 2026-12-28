package com.greensteps.mobile.domain;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import com.greensteps.mobile.domain.TripExternalBooking.Record;
public class TripExternalBookingTest {
    private Record input(){Record r=new Record();r.category="flight";r.title="QA flight";r.provider="QA airline";r.reference="QA-REF-ONLY";return r;}
    @Test public void optionalDateAndTimeAndDefaultMask(){
        Record r=TripExternalBooking.validate(input());
        assertEquals("",r.date);assertEquals("",r.time);assertEquals("••••••",TripExternalBooking.maskedReference(r));assertFalse(TripExternalBooking.maskedReference(r).contains("REF"));
        r.date="2028-02-29";r.time="23:59";assertEquals("2028-02-29",TripExternalBooking.validate(r).date);
    }
    @Test public void invalidDateCategoryControlsAndOversizedFieldsFail(){
        Record r=input();r.date="2027-02-29";assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));
        r.date="";r.time="24:00";assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));
        r.time="";r.category="paid";assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));
        r.category="lodging";r.reference="a".repeat(81);assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));
        r.reference="QA";r.title="x\u202Ey";assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));r.title="";assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));
    }
    @Test public void api24GregorianValidationIncludesCenturyRules(){
        Record r=input();r.time="00:00";
        for(String d:new String[]{"1900-02-28","2000-02-29","2028-04-30","9999-12-31"}){r.date=d;assertEquals(d,TripExternalBooking.validate(r).date);}
        for(String d:new String[]{"1899-12-31","1900-02-29","2100-02-29","2028-04-31","2028-00-01","2028-01-00","2028-13-01"}){r.date=d;assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));}
        r.date="";for(String t:new String[]{"24:00","12:60","-1:00","1:05"}){r.time=t;assertThrows(IllegalArgumentException.class,()->TripExternalBooking.validate(r));}
        r.time="23:59";assertEquals("23:59",TripExternalBooking.validate(r).time);
    }
    @Test public void editKeepsIdentityAndDeclinesStale(){
        Record original=TripExternalBooking.newRecord(input(),1000);Record change=input();change.title="New name";
        Record edited=TripExternalBooking.edit(change,original,1000,900);assertEquals(original.id,edited.id);assertEquals(1000,edited.createdAt);assertEquals(1001,edited.updatedAt);
        assertThrows(IllegalArgumentException.class,()->TripExternalBooking.edit(change,edited,1000,1100));
    }
    @Test public void unknownSchemaAndDuplicateIdsNeverSilentlyReset(){
        var empty=TripExternalBooking.empty();assertEquals(0,TripExternalBooking.normalize(empty).records.size());
        var r=TripExternalBooking.newRecord(input(),100);empty.records.add(r);empty.records.add(r);
        assertThrows(IllegalArgumentException.class,()->TripExternalBooking.normalize(empty));
        empty.records.remove(1);empty.version=2;assertThrows(IllegalArgumentException.class,()->TripExternalBooking.normalize(empty));
    }
}
