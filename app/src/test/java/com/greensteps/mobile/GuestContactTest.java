package com.greensteps.mobile;
import com.greensteps.mobile.data.model.GuestContact;import org.junit.Test;import static org.junit.Assert.*;
public class GuestContactTest{
 @Test public void acceptsGuestDetailsWithoutCredentials(){assertTrue(new GuestContact(" Khach Thu "," QA@EXAMPLE.TEST ","+84 900 000 000").valid());}
 @Test public void rejectsInvalidOrEmptyContact(){assertFalse(new GuestContact("","none","123").valid());assertFalse(new GuestContact("Guest","qa@example.test","123abc456789").valid());}
}
