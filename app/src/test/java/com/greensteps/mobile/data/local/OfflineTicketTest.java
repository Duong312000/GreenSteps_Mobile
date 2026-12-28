package com.greensteps.mobile.data.local;
import com.greensteps.mobile.data.model.BookingModels;
import org.junit.Test;
import static org.junit.Assert.*;
public class OfflineTicketTest {
 private BookingModels.BookingItem eligible(){
  var b=new BookingModels.BookingItem();b.id="test-order";b.evoucherCode="EV-test";b.status="deposit";b.escrowStatus="holding";b.paymentStatus="paid";return b;
 }
 @Test public void usesRealServerCodeNotOrderCode(){var b=eligible();var t=TripHubData.ticket(b);assertEquals("EV-test",t.code());assertEquals("test-order",t.orderId());}
 @Test public void noCodeNoTicket(){var b=eligible();b.evoucherCode=null;assertNull(TripHubData.ticket(b));}
 @Test public void pendingOrCanceledIsNotATicket(){var b=eligible();b.status="pending";assertNull(TripHubData.ticket(b));b.status="cancelled";assertNull(TripHubData.ticket(b));}
 @Test public void refundOrReleasedTicketNotEligible(){var b=eligible();b.paymentStatus="refunded";assertNull(TripHubData.ticket(b));b.paymentStatus="paid";b.escrowStatus="released";assertNull(TripHubData.ticket(b));}
}
